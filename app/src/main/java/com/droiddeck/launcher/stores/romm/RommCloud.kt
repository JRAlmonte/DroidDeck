package com.droiddeck.launcher.stores.romm

import com.droiddeck.launcher.stores.CloudChanged
import com.droiddeck.launcher.stores.CloudFile
import com.droiddeck.launcher.stores.CloudPut
import com.droiddeck.launcher.stores.CloudTransport
import com.droiddeck.launcher.stores.isoDate
import java.io.IOException
import org.json.JSONObject

internal class RommCloud(
    private val server: String,
    private val token: String,
    private val romId: String,
    private val deviceId: String?,
    private val layout: RommSaves.Layout,
    private val onDenied: (scope: String) -> Unit = {},
    gone: Set<Pair<String, String>> = emptySet(),
    private val onSent: (kind: String, file: String) -> Unit = { _, _ -> },
) : CloudTransport {
    private val ids = HashMap<String, String>()
    private val sent = HashMap<String, CloudFile>()
    // The files deleted on the server from the game's Sync tab ([RommAssets.gone]), under the names they have here.
    private val gone = gone.associateTo(HashMap()) { (kind, file) -> layout.local(kind, file) to (kind to file) }
    private val dead = HashSet<String>()

    /** A file deleted on the server from here that the server still does not list: one left as it was is not sent back. */
    override fun deleted(file: CloudFile): Boolean = file.name in dead

    override val folders: List<String>? get() = layout.folders

    /** A file larger than RomM's saves may come back as is left on the device, here and on the server. */
    override fun wants(name: String): Boolean = layout.kind(name) != null && java.io.File(layout.root, name).length() <= RommApi.MOST_SAVE

    override val putsOneByOne: Boolean get() = true

    override fun committed(name: String): CloudFile? = sent[name]

    private fun text(o: JSONObject, key: String): String? = if (o.isNull(key)) null else o.optString(key).ifEmpty { null }

    private fun file(name: String, o: JSONObject) =
        CloudFile(name, isoDate(text(o, "updated_at")), text(o, "content_hash"))

    private fun failure(step: String, name: String, code: Int): IOException {
        if (code == 401 || code == 403) onDenied(if (step == "put") "assets.write" else "assets.read")
        return IOException("RomM $step $name HTTP $code")
    }

    private fun device(kind: String, first: Boolean): String =
        if (kind == RommSaves.SAVES && deviceId != null) (if (first) "?" else "&") + "device_id=" + RommApi.encode(deviceId) else ""

    override fun list(): List<CloudFile> {
        val found = LinkedHashMap<String, CloudFile>()
        for (kind in layout.kinds) {
            val answer = RommApi.call(server, "/api/$kind?rom_id=${RommApi.encode(romId)}", token)
            if (!answer.ok) throw failure("list", kind, answer.code)
            val items = answer.array ?: answer.json?.optJSONArray("items") ?: continue
            for (i in 0 until items.length()) {
                val o = items.optJSONObject(i) ?: continue
                if (o.optString("emulator") != layout.emulator) continue
                val name = layout.local(kind, o.optString("file_name"))
                if (layout.kind(name) != kind || !wants(name) || o.optLong("file_size_bytes") > RommApi.MOST_SAVE) continue
                val next = file(name, o)
                if (found[name]?.let { it.modifiedMs >= next.modifiedMs } == true) continue
                found[name] = next
                ids[name] = o.optLong("id").toString()
            }
        }
        dead.clear()
        for ((name, was) in gone) if (name !in found && layout.kind(name) == was.first) {
            found[name] = CloudFile(name, 0L)
            dead += name
        }
        return found.values.toList()
    }

    override fun get(file: CloudFile): Pair<ByteArray, Long> {
        val kind = layout.kind(file.name) ?: throw IOException("RomM get ${file.name} is not a save")
        val id = ids[file.name] ?: run { list(); ids[file.name] } ?: throw IOException("RomM get ${file.name} is gone")
        val answer = RommApi.bytes(server, "/api/$kind/$id/content${device(kind, first = true)}", token, RommApi.MOST_SAVE)
        val data = answer.second ?: throw failure("get", file.name, answer.first)
        return data to file.modifiedMs
    }

    override fun fetch(file: CloudFile, into: java.io.File): Long {
        val kind = layout.kind(file.name) ?: throw IOException("RomM get ${file.name} is not a save")
        val id = ids[file.name] ?: run { list(); ids[file.name] } ?: throw IOException("RomM get ${file.name} is gone")
        val code = RommApi.save(server, "/api/$kind/$id/content${device(kind, first = true)}", token, RommApi.MOST_SAVE.toLong(), into)
        if (code !in 200..299) throw failure("get", file.name, code)
        return file.modifiedMs
    }

    /** Sends one file: what the server stored, or null when it refused the file as changed there. */
    private fun send(name: String, upload: (path: String, method: String, field: String) -> RommAnswer): CloudFile? {
        val kind = layout.kind(name) ?: return null
        val field = if (kind == RommSaves.SAVES) "saveFile" else "stateFile"
        val id = ids[name]
        val answer =
            if (id != null) upload("/api/$kind/$id${device(kind, first = true)}", "PUT", field)
            else upload("/api/$kind?rom_id=${RommApi.encode(romId)}&emulator=${RommApi.encode(layout.emulator)}${device(kind, first = false)}", "POST", field)
        if (answer.code == 409) return null
        val o = answer.takeIf { it.ok }?.json ?: throw failure("put", name, answer.code)
        val stored = file(name, o)
        sent[name] = stored
        if (o.has("id")) ids[name] = o.optLong("id").toString()
        gone.remove(name)?.let { (was, file) -> dead -= name; onSent(was, file) }
        return stored
    }

    override fun put(files: Map<String, ByteArray>, modifiedMs: Map<String, Long>): Map<String, Long> {
        val done = LinkedHashMap<String, Long>()
        val refused = ArrayList<String>()
        for ((name, data) in files) {
            if (layout.kind(name) == null) continue
            val stored = send(name) { path, method, field -> RommApi.upload(server, path, token, method, field, name.substringAfterLast('/'), data) }
            if (stored == null) refused += name else done[name] = stored.modifiedMs
        }
        if (refused.isNotEmpty()) throw CloudChanged(done, refused)
        return done
    }

    override fun putFiles(files: Map<String, java.io.File>, modifiedMs: Map<String, Long>): Map<String, CloudPut> {
        val done = LinkedHashMap<String, CloudPut>()
        val refused = ArrayList<String>()
        for ((name, local) in files) {
            if (layout.kind(name) == null) continue
            var md5: String? = null
            val stored = send(name) { path, method, field ->
                RommApi.upload(server, path, token, method, field, name.substringAfterLast('/'), local).let { (answer, digest) -> md5 = digest; answer }
            }
            if (stored == null) refused += name else done[name] = CloudPut(stored.modifiedMs, md5)
        }
        if (refused.isNotEmpty()) throw CloudChanged(done.mapValues { it.value.modifiedMs }, refused)
        return done
    }
}
