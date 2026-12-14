package com.droiddeck.launcher.frontend

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import com.droiddeck.launcher.core.DownloadSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object CoverArt {
    private const val TAG = "CoverArt"
    private const val MISS_RETRY_MS = 3L * 24 * 3600 * 1000
    private const val INDEX_TTL_MS = 14L * 24 * 3600 * 1000
    private const val BATCH = 40
    // Each try costs up to eight requests; the rest wait for the next library refresh.
    private const val MAX_PER_PASS = 400
    private val fetching = java.util.concurrent.atomic.AtomicBoolean(false)

    // Tried before the name list, which costs GitHub API calls (60 an hour for each network address).
    private val REGIONS = listOf("USA", "USA, Europe", "World", "Europe", "Japan", "Japan, USA")

    private val collections = mapOf(
        "rpcs3" to listOf("Sony_-_PlayStation_3"),
        "armsx2" to listOf("Sony_-_PlayStation_2"),
        "duckstation" to listOf("Sony_-_PlayStation"),
        "ppsspp" to listOf("Sony_-_PlayStation_Portable"),
        "dolphin" to listOf("Nintendo_-_GameCube", "Nintendo_-_Wii"),
        "melonds" to listOf("Nintendo_-_Nintendo_DS"),
        "cemu" to listOf("Nintendo_-_Wii_U"),
    )

    private fun root(context: Context) = File(context.filesDir, "covers")

    private fun keyOf(rom: Library.Rom): String = keyOf(rom.emulatorId, rom.guestPath, rom.hostPath.name)

    internal fun keyOf(emulatorId: String, guestPath: String, fileName: String): String {
        val folder = if (emulatorId == "retroarch") retroArchSystem(guestPath)?.folders?.first() else null
        return ((folder?.let { "$it~" } ?: "") + fileName).replace(UNSAFE, "_").take(150)
    }

    private val UNSAFE = Regex("[^A-Za-z0-9._() ~-]")

    private fun retroArchSystem(guestPath: String) =
        RetroArchCores.listed(guestPath.removePrefix(RomScope.ROMS).substringBefore('/', ""))

    internal fun collectionsOf(rom: Library.Rom): List<String> = when (rom.emulatorId) {
        "retroarch" -> listOfNotNull(retroArchSystem(rom.guestPath)?.covers)
        in collections -> collections.getValue(rom.emulatorId)
        else -> rom.guestPath.removePrefix(RomScope.ROMS).substringBefore('/', "").lowercase()
            .let { folder -> EmulatorCatalog.all.firstOrNull { folder in it.folders }?.covers.orEmpty() }
    }

    private fun coverFile(context: Context, rom: Library.Rom) = File(root(context), "${rom.emulatorId}/${keyOf(rom)}.img")
    private fun missFile(context: Context, rom: Library.Rom) = File(root(context), "${rom.emulatorId}/${keyOf(rom)}.miss")

    fun cached(context: Context, rom: Library.Rom): File? = coverFile(context, rom).takeIf { it.isFile && it.length() > 0 }

    private fun wanted(context: Context, rom: Library.Rom): Boolean {
        if (rom.art != null || cached(context, rom) != null || collectionsOf(rom).isEmpty()) return false
        val miss = missFile(context, rom)
        if (rom.emulatorId == "retroarch" && miss.isFile && miss.lastModified() < updatedAt(context)) return true
        return !(miss.isFile && System.currentTimeMillis() - miss.lastModified() < MISS_RETRY_MS)
    }

    @Volatile private var updated: Long? = null

    private fun updatedAt(context: Context): Long = updated ?: runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    }.getOrDefault(0L).also { updated = it }

    fun fetchMissing(context: Context, roms: List<Library.Rom>, onBatch: () -> Unit = {}): Boolean {
        if (!fetching.compareAndSet(false, true)) return false
        try {
            return fetchPass(context, roms, onBatch)
        } finally {
            fetching.set(false)
        }
    }

    private fun fetchPass(context: Context, roms: List<Library.Rom>, onBatch: () -> Unit): Boolean {
        var found = false
        var unshown = false
        var tries = 0
        for (rom in roms) {
            if (!wanted(context, rom)) continue
            if (++tries > MAX_PER_PASS) break
            if (tries % BATCH == 0 && unshown) { onBatch(); unshown = false }
            val target = coverFile(context, rom)
            if (rom.emulatorId == "rpcs3" && try { copyPs3Icon(rom.hostPath, target) } catch (e: Exception) { false }) {
                Log.i(TAG, "${rom.name}: ICON0.PNG from the disc")
                missFile(context, rom).delete()
                found = true
                unshown = true
                continue
            }
            val url = try { findUrl(context, rom) } catch (e: Exception) { Log.w(TAG, "${rom.name}: $e"); null }
            if (url != null && download(url, target)) {
                Log.i(TAG, "${rom.name}: $url")
                missFile(context, rom).delete()
                found = true
                unshown = true
            } else {
                runCatching { missFile(context, rom).apply { parentFile?.mkdirs(); writeText(url ?: "") } }
                    .onFailure { Log.w(TAG, "${rom.name}: miss marker not written: $it") }
            }
        }
        return found
    }

    private fun findUrl(context: Context, rom: Library.Rom): String? {
        val file = rom.hostPath.nameWithoutExtension.removeSuffix(".dec")
        val arcade = rom.emulatorId == "retroarch" && retroArchSystem(rom.guestPath)?.arcadeNames == true
        val name = if (arcade) arcadeTitles(context)[file.lowercase()] ?: file else file
        for (collection in collectionsOf(rom)) {
            val exact = thumbnailUrl(collection, name)
            if (exists(exact)) return exact
            if (rom.emulatorId == "retroarch" && !arcade && tags(name).isEmpty())
                REGIONS.firstNotNullOfOrNull { thumbnailUrl(collection, "$name ($it)").takeIf(::exists) }?.let { return it }
            nearest(name, names(context, collection))?.let { return thumbnailUrl(collection, it) }
        }
        return when (rom.emulatorId) {
            "armsx2" -> ps2Serial(rom.hostPath)?.let { "https://raw.githubusercontent.com/xlenore/ps2-covers/main/covers/default/$it.jpg" }
            "dolphin" -> nintendoDiscId(rom.hostPath)?.let { id ->
                val region = when (id.getOrNull(3)) { 'P' -> "EN"; 'J' -> "JA"; 'K' -> "KO"; else -> "US" }
                "https://art.gametdb.com/wii/cover/$region/$id.png"
            }
            else -> null
        }?.takeIf { exists(it) }
    }

    private fun thumbName(title: String) = title.replace(Regex("[&*/:`<>?\\\\|\"]"), "_")

    private fun thumbnailUrl(collection: String, title: String) =
        "https://raw.githubusercontent.com/libretro-thumbnails/$collection/master/Named_Boxarts/" +
            URLEncoder.encode("${thumbName(title)}.png", "UTF-8").replace("+", "%20")


    private fun tags(name: String): List<String> = Regex("[(\\[]([^)\\]]*)[)\\]]").findAll(name).map { it.groupValues[1].lowercase() }.toList()

    private fun base(name: String): String = name
        .replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), " ")
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .split(' ').filter { it.isNotEmpty() && it != "the" && it != "a" }
        .joinToString(" ")

    private fun nearest(name: String, candidates: List<String>): String? {
        if (candidates.isEmpty()) return null
        val want = base(name)
        if (want.isEmpty()) return null
        val same = candidates.filter { base(it) == want }
        if (same.isEmpty()) return null
        val region = tags(name).firstOrNull { it in setOf("usa", "europe", "japan", "world", "korea") } ?: "usa"
        return same.firstOrNull { region in tags(it) } ?: same.firstOrNull { "usa" in tags(it) } ?: same.first()
    }

    private val nameLists = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<String>>>()

    private fun names(context: Context, collection: String): List<String> {
        val cache = File(root(context), "index-$collection.txt")
        if (cache.isFile && System.currentTimeMillis() - cache.lastModified() < INDEX_TTL_MS) {
            nameLists[collection]?.takeIf { it.first == cache.lastModified() }?.let { return it.second }
            return cache.readLines().also { nameLists[collection] = cache.lastModified() to it }
        }
        val list = try {
            val top = JSONArray(get("https://api.github.com/repos/libretro-thumbnails/$collection/contents/") ?: return cachedOr(cache))
            val sha = (0 until top.length()).map { top.getJSONObject(it) }.firstOrNull { it.optString("name") == "Named_Boxarts" }
                ?.optString("sha") ?: return cachedOr(cache)
            val tree = JSONObject(get("https://api.github.com/repos/libretro-thumbnails/$collection/git/trees/$sha") ?: return cachedOr(cache))
                .getJSONArray("tree")
            (0 until tree.length()).map { tree.getJSONObject(it).optString("path") }
                .filter { it.endsWith(".png") }.map { it.removeSuffix(".png") }
        } catch (e: Exception) {
            Log.w(TAG, "index $collection: $e"); return cachedOr(cache)
        }
        cache.parentFile?.mkdirs()
        val part = File(cache.path + ".part")
        part.writeText(list.joinToString("\n"))
        if (!part.renameTo(cache)) part.delete()
        return list
    }

    private fun cachedOr(cache: File): List<String> = if (cache.isFile) cache.readLines() else emptyList()

    // Arcade games are named by MAME's short set names; the thumbnails are named by FBNeo's game titles.
    private const val FBNEO_DAT = "https://raw.githubusercontent.com/libretro/FBNeo/master/dats/" +
        "FinalBurn%20Neo%20(ClrMame%20Pro%20XML%2C%20Arcade%20only).dat"
    @Volatile private var arcadeTitleCache: Map<String, String>? = null
    @Volatile private var keptArcadeTitles: Map<String, String>? = null
    @Volatile private var arcadeTitlesMissedAt = 0L
    private const val ARCADE_RETRY_MS = 10 * 60 * 1000L
    private const val DAT_LIMIT = 96L shl 20
    private val DAT_GAME = Regex("<game name=\"([^\"]+)\"")

    private class Capped(input: java.io.InputStream, private var left: Long) : java.io.FilterInputStream(input) {
        override fun read(): Int = if (left <= 0) -1 else super.read().also { if (it >= 0) left-- }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            return super.read(b, off, minOf(len.toLong(), left).toInt()).also { if (it > 0) left -= it }
        }
    }
    private val DAT_DESCRIPTION = Regex("<description>([^<]*)</description>")

    private fun arcadeTitles(context: Context): Map<String, String> {
        arcadeTitleCache?.let { return it }
        val cache = File(root(context), "index-fbneo-titles.txt")
        val now = System.currentTimeMillis()
        val fresh = cache.isFile && now - cache.lastModified() < INDEX_TTL_MS || now - arcadeTitlesMissedAt < ARCADE_RETRY_MS
        val titles = (if (fresh) null else through(FBNEO_DAT) { source, _ ->
            try {
                val c = open(source)
                if (c.responseCode == 200) Capped(c.inputStream, DAT_LIMIT).bufferedReader().useLines(::arcadeTitles).takeIf { it.isNotEmpty() }
                else { c.disconnect(); null }
            } catch (e: Exception) { Log.w(TAG, "$source: $e"); null }
        })?.also { map ->
            cache.parentFile?.mkdirs()
            val part = File(cache.path + ".part")
            part.writeText(map.entries.joinToString("\n") { "${it.key}\t${it.value}" })
            if (!part.renameTo(cache)) part.delete()
        } ?: keptTitles(cache)
        if (titles.isEmpty()) arcadeTitlesMissedAt = now else arcadeTitleCache = titles
        return titles
    }

    fun knownArcadeTitles(context: Context): Map<String, String> =
        arcadeTitleCache ?: keptArcadeTitles ?: keptTitles(File(root(context), "index-fbneo-titles.txt")).also { if (it.isNotEmpty()) keptArcadeTitles = it }

    private fun keptTitles(cache: File): Map<String, String> =
        cachedOr(cache).mapNotNull { line -> line.split('\t', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()

    internal fun arcadeTitles(dat: Sequence<String>): Map<String, String> {
        val titles = HashMap<String, String>()
        var game: String? = null
        for (line in dat) {
            DAT_GAME.find(line)?.let { game = it.groupValues[1].lowercase() }
            val description = DAT_DESCRIPTION.find(line)?.groupValues?.get(1) ?: continue
            game?.let { titles[it] = unescape(description) }
            game = null
        }
        return titles
    }

    private fun unescape(text: String) = text.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&apos;", "'").replace("&amp;", "&")


    private fun isoFile(file: File, path: String, maxSize: Int): ByteArray? {
        if (!file.name.endsWith(".iso", ignoreCase = true)) return null
        RandomAccessFile(file, "r").use { f ->
            fun read(lba: Long, length: Int): ByteArray = ByteArray(length).also { f.seek(lba * 2048); f.readFully(it) }
            fun le32(b: ByteArray, at: Int) = (b[at].toLong() and 0xff) or ((b[at + 1].toLong() and 0xff) shl 8) or
                ((b[at + 2].toLong() and 0xff) shl 16) or ((b[at + 3].toLong() and 0xff) shl 24)
            val pvd = read(16, 2048)
            if (String(pvd, 1, 5, Charsets.US_ASCII) != "CD001") return null
            var lba = le32(pvd, 156 + 2)
            var size = le32(pvd, 156 + 10)
            val parts = path.split('/')
            for ((i, part) in parts.withIndex()) {
                val dir = read(lba, size.toInt().coerceAtMost(256 * 1024))
                var at = 0
                var hit = false
                while (at < dir.size) {
                    val len = dir[at].toInt() and 0xff
                    if (len == 0) { at = (at / 2048 + 1) * 2048; continue }
                    val name = String(dir, at + 33, dir[at + 32].toInt() and 0xff, Charsets.US_ASCII).substringBefore(';')
                    if (name.equals(part, ignoreCase = true)) {
                        lba = le32(dir, at + 2); size = le32(dir, at + 10); hit = true; break
                    }
                    at += len
                }
                if (!hit) return null
                if (i == parts.lastIndex) return if (size in 1..maxSize) read(lba, size.toInt()) else null
            }
        }
        return null
    }

    private fun copyPs3Icon(file: File, target: File): Boolean {
        val png = isoFile(file, "PS3_GAME/ICON0.PNG", 4 * 1024 * 1024) ?: return false
        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".part")
        tmp.writeBytes(png)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tmp.path, bounds)
        return if (bounds.outWidth > 0 && tmp.renameTo(target)) true else { tmp.delete(); false }
    }

    private fun ps2Serial(file: File): String? {
        val cnf = String(isoFile(file, "SYSTEM.CNF", 4096) ?: return null, Charsets.US_ASCII)
        val m = Regex("BOOT2\\s*=\\s*cdrom0:\\\\?([A-Z]{4})_(\\d{3})\\.(\\d{2})").find(cnf) ?: return null
        return "${m.groupValues[1]}-${m.groupValues[2]}${m.groupValues[3]}"
    }

    private fun nintendoDiscId(file: File): String? {
        val offset = when (file.extension.lowercase()) { "iso", "gcm" -> 0L; "wbfs" -> 0x200L; else -> return null }
        RandomAccessFile(file, "r").use { f ->
            val b = ByteArray(6); f.seek(offset); f.readFully(b)
            val id = String(b, Charsets.US_ASCII)
            return id.takeIf { it.all { c -> c.isLetterOrDigit() } }
        }
    }


    private fun open(url: String, method: String = "GET"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "DroidDeck")
        }

    private fun <T> through(url: String, attempt: (String, Boolean) -> T?): T? {
        for (source in DownloadSource.candidates(url)) {
            val result = attempt(source, source == url)
            if (result != null) {
                DownloadSource.succeeded(source)
                return result
            }
        }
        DownloadSource.failed()
        return null
    }

    private fun exists(url: String): Boolean = through(url) { source, original -> head(source, original) } ?: false

    private fun head(url: String, original: Boolean): Boolean? = try {
        val c = open(url, "HEAD")
        val code = c.responseCode
        c.disconnect()
        when {
            code == 200 -> true
            code == 404 || code == 410 -> if (original) false else null
            else -> null
        }
    } catch (e: Exception) { null }

    private fun get(url: String): String? = through(url) { source, original -> text(source, original) }

    private fun text(url: String, original: Boolean): String? = try {
        val c = open(url)
        val code = c.responseCode
        when {
            code == 200 -> c.inputStream.bufferedReader().use { it.readText() }.takeIf { it.isNotEmpty() }
            code == 404 || code == 410 -> { c.disconnect(); if (original) "" else null }
            else -> { c.disconnect(); null }
        }
    } catch (e: Exception) { Log.w(TAG, "$url: $e"); null }

    private fun download(url: String, target: File): Boolean = through(url) { source, original -> fetch(source, target, original) } ?: false

    private fun fetch(url: String, target: File, original: Boolean): Boolean? = try {
        val c = open(url)
        when (val code = c.responseCode) {
            200 -> {
                target.parentFile?.mkdirs()
                val tmp = File(target.path + ".part")
                c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(tmp.path, bounds)
                when {
                    bounds.outWidth > 0 && tmp.renameTo(target) -> true
                    original -> { tmp.delete(); false }
                    else -> { tmp.delete(); null }
                }
            }
            404, 410 -> { c.disconnect(); if (original) false else null }
            else -> { c.disconnect(); null }
        }
    } catch (e: Exception) { Log.w(TAG, "$url: $e"); null }
}
