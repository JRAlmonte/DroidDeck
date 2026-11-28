package com.droiddeck.launcher.stores.romm

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.droiddeck.launcher.R
import com.droiddeck.launcher.runtime.LinuxRuntime
import com.droiddeck.launcher.stores.StoresState

internal object RommFirmwareState {
    class Status(val held: Int, val missing: Int, val listed: Int = held)

    val status = mutableStateMapOf<String, Status>()
    var working by mutableStateOf<String?>(null)
        private set
    private val problems = mutableStateMapOf<String, String>()
    var done by mutableStateOf(0)
        private set

    fun problemOf(platformId: String): String? = problems[platformId]

    private val checking = HashSet<String>()
    private val looked: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val writing = Any()

    fun reset() {
        status.clear()
        problems.clear()
        looked.clear()
    }

    /** Whether [ensure] has read the platform's files in this run of the app. */
    fun looked(platformId: String): Boolean = platformId in looked

    private fun read(app: Context, slug: String, platformId: String): Pair<List<Pair<RommFirmwareFile, java.io.File>>, Status>? {
        val (server, token) = RommAuth.both(app)
        if (server.isEmpty() || token.isEmpty()) return null
        val answer = RommApi.firmware(server, token, platformId)
        val files = RommFirmware.files(answer.array)
        StoresState.logLine("RomM BIOS: platform $platformId answered ${answer.code} with ${files.size} of ${answer.array?.length() ?: 0} files")
        if (!answer.ok) return null
        val root = RommInstalls.romsRoot(app) ?: java.io.File("/nonexistent")
        val rootfs = LinuxRuntime.rootDir(app)
        val placed = files.filter { RommFirmware.directory(root, rootfs, slug) != null }
        val missing = RommFirmware.missing(placed, root, rootfs, slug)
        return missing to Status(placed.size, missing.size, files.size)
    }

    private fun take(app: Context, server: String, token: String, wanted: List<Pair<RommFirmwareFile, java.io.File>>): String? {
        var failure: String? = null
        synchronized(writing) {
            for ((file, to) in wanted) {
                if (to.startsWith(LinuxRuntime.rootDir(app)) && !LinuxRuntime.isInstalled(app)) { failure = app.getString(R.string.stores_romm_bios_runtime); continue }
                when (RommFirmware.fetch(server, token, file, to)) {
                    null -> StoresState.logLine("RomM BIOS: ${file.name} placed in ${to.parentFile?.name}")
                    RommFirmware.Problem.WRITE -> failure = app.getString(R.string.stores_romm_no_write)
                    RommFirmware.Problem.MISMATCH -> failure = app.getString(R.string.stores_romm_bios_mismatch, file.name)
                    RommFirmware.Problem.DOWNLOAD -> failure = app.getString(R.string.stores_romm_bios_failed, file.name)
                }
            }
        }
        placed(app)
        return failure
    }

    /** Puts what an emulator takes only from its own folders, such as Switch keys, where it reads them. */
    private fun placed(app: Context) {
        runCatching { com.droiddeck.launcher.frontend.EmulatorFiles.place(app) }.getOrDefault(emptyList()).forEach { StoresState.logLine("RomM BIOS: $it") }
    }

    /**
     * Fetches the files of the platform that are not on the device, unasked, for a game being installed or started. The
     * server is read once per platform in a run of the app, and again while nothing here could place its files.
     * Not for the main thread.
     */
    fun ensure(context: Context, slug: String, platformId: String) {
        if (platformId.isEmpty() || !looked.add(platformId)) return
        val app = context.applicationContext
        val (server, token) = RommAuth.both(app)
        val found = read(app, slug, platformId)
        if (found == null || (found.second.held == 0 && found.second.listed > 0) || RommInstalls.romsRoot(app) == null) {
            looked.remove(platformId)
            return
        }
        val failure = if (found.first.isEmpty()) null.also { placed(app) } else take(app, server, token, found.first)
        if (failure != null) looked.remove(platformId)
        val after = if (found.first.isEmpty()) found.second else read(app, slug, platformId)?.second
        StoresState.logLine("RomM BIOS: platform $platformId had ${found.first.size} missing, ${after?.missing ?: "?"} still missing")
        StoresState.post {
            if (after != null) status[platformId] = after
            if (found.first.isNotEmpty()) done++
        }
    }

    /** [ensure] on a thread of its own. */
    fun ensureLater(context: Context, slug: String, platformId: String) {
        if (platformId.isEmpty() || platformId in looked) return
        val app = context.applicationContext
        Thread({ runCatching { ensure(app, slug, platformId) } }, "romm-bios-auto").start()
    }

    fun check(context: Context, slug: String, platformId: String) {
        if (platformId.isEmpty() || !checking.add(platformId)) return
        val app = context.applicationContext
        Thread({
            val found = read(app, slug, platformId)
            StoresState.post {
                checking.remove(platformId)
                if (found != null) status[platformId] = found.second
            }
        }, "romm-bios-check").start()
    }

    fun fetch(context: Context, slug: String, platformId: String) {
        if (working != null) return
        val app = context.applicationContext
        working = platformId
        problems.remove(platformId)
        Thread({
            val (server, token) = RommAuth.both(app)
            val wanted = read(app, slug, platformId)?.first
            val failure = when {
                wanted == null -> app.getString(R.string.romm_status_unreachable)
                RommInstalls.romsRoot(app) == null -> app.getString(R.string.content_choose_roms)
                else -> take(app, server, token, wanted)
            }
            val after = read(app, slug, platformId)?.second
            StoresState.post {
                working = null
                if (failure != null) problems[platformId] = failure
                if (after != null) status[platformId] = after
                done++
            }
        }, "romm-bios").start()
    }
}
