package com.droiddeck.launcher.ui

import kotlinx.coroutines.launch
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.droiddeck.launcher.files.InAppFilePicker
import com.droiddeck.launcher.frontend.EmulatorFiles
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.droiddeck.launcher.R
import com.droiddeck.launcher.frontend.Library
import com.droiddeck.launcher.runtime.UserApps
import com.droiddeck.launcher.store.UserAppsState

@Composable
internal fun AppPlaysRow(app: UserApps.App) {
    val ctx = LocalContext.current
    val host = rememberMenuHost()
    val current = remember(app) { Library.appEmulators(listOf(app)).firstOrNull()?.system?.folders?.first() }
    val options = listOf<Pair<String?, String>>(null to stringResource(R.string.emu_app_none)) +
        Library.systems.sortedBy { it.name.lowercase() }.map { it.folders.first() to it.name }
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = 12.dp)) {
        SettingsGroup(stringResource(R.string.emu_app_use)) {
            ChoiceRow(
                host, "app-emulator-system", stringResource(R.string.emu_app_plays), stringResource(R.string.emu_app_use_hint),
                options, current, enabled = UserAppsState.working == null,
            ) { folder -> UserAppsState.setPlays(ctx, app, folder ?: UserApps.PLAYS_NONE) }
        }
    }
}

internal fun getFlathubEmulator(context: android.content.Context, e: Library.Emulator) {
    val id = e.flatpak ?: return
    UserAppsState.add(context, UserApps.Request(UserApps.Source.Flatpak(id), null, com.droiddeck.launcher.store.FlathubApi.iconUrl(id)), e.name)
}

@Composable
internal fun FlathubEmulatorGet(e: Library.Emulator, s: FrontEndState) {
    val ctx = LocalContext.current
    val busy = UserAppsState.working == e.name
    Rise(2) {
        Actions {
            PrimaryButton(
                if (busy) stringResource(R.string.store_installing) else stringResource(R.string.content_install_named, e.name),
                enabled = !s.busy && s.ready && UserAppsState.working == null && !s.sessionRunning,
            ) { getFlathubEmulator(ctx, e) }
            if (s.sessionRunning) ActionChip(stringResource(R.string.content_stop_to_install), ok = false)
            else if (!s.ready) ActionChip(stringResource(R.string.content_runtime_required), ok = false)
        }
    }
    val entry = remember(e.id) { com.droiddeck.launcher.frontend.EmulatorCatalog.all.firstOrNull { "flathub-${it.id}" == e.id } }
    val waiting by androidx.compose.runtime.produceState<Pair<String, Int>?>(null, entry, s.romsDir) {
        value = entry?.let { en ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                s.romsDir?.let { java.io.File(it) }?.listFiles { f -> f.isDirectory && f.name.lowercase() in en.folders }.orEmpty()
                    .map { dir -> dir.name to (dir.listFiles { f -> f.extension.lowercase() in en.exts }?.size ?: 0) }.maxByOrNull { it.second }
            }
        }?.takeIf { it.second > 0 }
    }
    Rise(3) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
            Note(waiting?.let { (folder, n) -> androidx.compose.ui.res.pluralStringResource(R.plurals.emu_store_waiting, n, n, "ROMs/$folder", e.system) }
                ?: stringResource(R.string.emu_store_note, e.system))
        }
    }
    if (UserAppsState.working != null || UserAppsState.lastError != null) Rise(4) { UserAppsProgress() }
}

// Counted per window: a settings link opens a second launcher activity while the first can still show a game page.
object RomPage {
    private val open = androidx.compose.runtime.mutableStateMapOf<android.view.View, Int>()

    fun isOpen(window: android.view.View): Boolean = (open[window] ?: 0) > 0

    @Composable
    fun Mark() {
        val window = androidx.compose.ui.platform.LocalView.current.rootView
        androidx.compose.runtime.DisposableEffect(window) {
            open[window] = (open[window] ?: 0) + 1
            onDispose { (open[window] ?: 1).minus(1).let { if (it > 0) open[window] = it else open.remove(window) } }
        }
    }
}

@Composable
internal fun EmulatorSystemsGroup(e: Library.Emulator, a: FrontEndActions) {
    val ctx = LocalContext.current
    val host = rememberMenuHost()
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = 8.dp)) {
        SettingsGroup(stringResource(R.string.emu_page_systems)) {
            e.plays.filter { it.runners.size > 1 }.forEach { play ->
                ChoiceRow(
                    host, "emu-system-${play.key}", play.name, stringResource(R.string.emu_system_hint),
                    play.runners.map { it.key to it.name }, play.chosen,
                ) { key ->
                    Library.chooseForSystem(ctx, play.key, key)
                    a.onEmulatorsChanged()
                }
            }
        }
    }
}

@Composable
internal fun EmulatorFilesGroup(e: Library.Emulator, s: FrontEndState, a: FrontEndActions, game: Library.Rom? = null) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val scan by androidx.compose.runtime.produceState<Pair<java.io.File?, List<EmulatorFiles.Status>>?>(null, e, game, s.romsDir, s.sessionRunning, tick) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val romsRoot = s.romsDir?.let { java.io.File(it) }?.takeIf { it.isDirectory }
            romsRoot to EmulatorFiles.status(com.droiddeck.launcher.runtime.LinuxRuntime.rootDir(ctx), romsRoot, e).let { all ->
                if (game == null) all
                else {
                    val folder = romsRoot?.let { game.hostPath.relativeToOrNull(it)?.invariantSeparatorsPath?.substringBefore('/')?.lowercase() }
                    all.filter { it.missing && (folder in it.need.folders || e.id != "retroarch" && all.none { st -> folder in st.need.folders }) }
                }
            }
        }
    }
    val romsRoot = scan?.first
    val statuses = scan?.second
    val pickTitle = stringResource(R.string.emu_files_find)
    val list = statuses?.takeIf { game == null || it.isNotEmpty() } ?: return
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = 8.dp)) {
        SettingsGroup(stringResource(R.string.emu_files)) {
            list.forEach { st ->
                val folder = "ROMs/${st.folder}"
                val file = st.need.files.firstOrNull()
                SettingsRow(
                    when (st.need.xemuKey) {
                        "flashrom_path" -> stringResource(R.string.emu_files_xbox_bios)
                        "bootrom_path" -> stringResource(R.string.emu_files_xbox_mcpx)
                        "hdd_path" -> stringResource(R.string.emu_files_xbox_hdd)
                        else -> st.need.name?.let { if (st.need.bios) stringResource(R.string.emu_files_bios, it) else it } ?: stringResource(R.string.emu_files_firmware)
                    },
                    when {
                        st.installed -> stringResource(R.string.emu_files_installed, e.name)
                        st.need.inApp -> stringResource(R.string.emu_files_in_app, e.name)
                        st.found && st.need.target.isEmpty() -> stringResource(R.string.emu_files_found_in_place, folder)
                        st.found -> stringResource(R.string.emu_files_found, folder)
                        st.need.match != null -> stringResource(R.string.emu_files_missing_bios, st.need.name.orEmpty(), folder)
                        file == null -> stringResource(R.string.emu_files_missing_firmware, folder)
                        else -> stringResource(R.string.emu_files_missing, file, folder)
                    },
                ) {
                    if (st.missing && romsRoot != null) FindFile(e, st, romsRoot, pickTitle, enabled = !s.sessionRunning) { tick++ }
                    else ActionChip(
                        stringResource(if (st.installed) R.string.emu_files_ok else if (st.found) R.string.emu_files_ready else R.string.emu_files_needed),
                        ok = st.installed || st.found,
                    )
                }
            }
        }
        if (romsRoot != null) SettingsGroup(stringResource(R.string.emu_files_more)) {
            if (list.any { it.missing && it.need.files.isNotEmpty() }) SettingsRow(stringResource(R.string.emu_files_from_folder), stringResource(R.string.emu_files_from_folder_hint)) {
                FindInFolder(e, list, romsRoot, enabled = !s.sessionRunning) { tick++ }
            }
            val shown = java.io.File(romsRoot, list.firstOrNull { it.missing }?.folder ?: list.first().folder)
            ActionRow(stringResource(R.string.emu_files_open_folder), "ROMs/${shown.relativeTo(romsRoot).invariantSeparatorsPath}",
                stringResource(R.string.emu_files_open), onClick = { shown.mkdirs(); a.onBrowseFiles(shown) })
            ActionRow(stringResource(R.string.emu_files_check_again), stringResource(R.string.emu_files_check_again_hint), stringResource(R.string.emu_files_check),
                onClick = { tick++; a.onEmulatorsChanged() })
        }
        if (list.any { it.missing }) Box(Modifier.padding(top = 8.dp)) {
            Note(stringResource(if (romsRoot == null) R.string.content_choose_roms else R.string.emu_files_not_included))
        }
    }
}

private val fileCopies = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

private class SharedPick {
    var launcher: androidx.activity.result.ActivityResultLauncher<android.content.Intent>? = null
    val handlers = mutableListOf<(androidx.activity.result.ActivityResult) -> Unit>()
}

private val sharedPicks = java.util.WeakHashMap<androidx.activity.result.ActivityResultRegistry, MutableMap<String, SharedPick>>()

// Android may close the app while the picker is open. What a page remembers does not come back with it, so each missing
// file asks under a name of its own, which the activity keeps with the answer until a row with that name is on screen again.
// Two pages can show the same row while one replaces the other, so they share the name and the newest one gets the answer.
@Composable
private fun rememberPick(key: String, onResult: (androidx.activity.result.ActivityResult) -> Unit): androidx.activity.result.ActivityResultLauncher<android.content.Intent>? {
    val registry = androidx.activity.compose.LocalActivityResultRegistryOwner.current?.activityResultRegistry
    val handler = androidx.compose.runtime.rememberUpdatedState(onResult)
    var launcher by remember { mutableStateOf<androidx.activity.result.ActivityResultLauncher<android.content.Intent>?>(null) }
    androidx.compose.runtime.DisposableEffect(registry, key) {
        if (registry == null) return@DisposableEffect onDispose {}
        val picks = sharedPicks.getOrPut(registry) { HashMap() }
        val shared = picks.getOrPut(key) { SharedPick() }
        val mine: (androidx.activity.result.ActivityResult) -> Unit = { handler.value(it) }
        shared.handlers += mine
        val made = shared.launcher ?: registry.register(key, ActivityResultContracts.StartActivityForResult()) { r -> shared.handlers.lastOrNull()?.invoke(r) }
            .also { shared.launcher = it }
        launcher = made
        onDispose {
            shared.handlers -= mine
            if (shared.handlers.isEmpty()) {
                made.unregister()
                picks.remove(key)
            }
            launcher = null
        }
    }
    return launcher
}

private const val PICK_PREFS = "emulator-files"
private const val LAST_DIR = "lastDir"

private fun startDir(ctx: android.content.Context): String =
    ctx.getSharedPreferences(PICK_PREFS, android.content.Context.MODE_PRIVATE).getString(LAST_DIR, null)?.takeIf { java.io.File(it).isDirectory }
        ?: android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS).path

private fun keepDir(ctx: android.content.Context, dir: java.io.File?) {
    dir?.path?.let { ctx.getSharedPreferences(PICK_PREFS, android.content.Context.MODE_PRIVATE).edit().putString(LAST_DIR, it).apply() }
}

private fun copyFailure(failed: Throwable): Int {
    val text = generateSequence(failed) { it.cause }.mapNotNull { it.message }.joinToString(" ")
    return when {
        failed is EmulatorFiles.Unfit -> if (failed.tooLarge) R.string.emu_files_too_large else R.string.emu_files_wrong_file
        "ENOSPC" in text -> R.string.emu_files_no_space
        failed is SecurityException || "EACCES" in text || "EPERM" in text -> R.string.emu_files_no_access
        else -> R.string.emu_files_copy_failed
    }
}

@Composable
private fun FindFile(e: Library.Emulator, st: EmulatorFiles.Status, romsRoot: java.io.File, title: String, enabled: Boolean, onCopied: () -> Unit) {
    val ctx = LocalContext.current
    var copying by remember { mutableStateOf(false) }
    val copied = androidx.compose.runtime.rememberUpdatedState(onCopied)
    val target = androidx.compose.runtime.rememberUpdatedState(romsRoot to st)
    val pick = rememberPick("emulator-file:${e.id}:${st.need.id.hashCode()}") { r ->
        val file = InAppFilePicker.pickedFile(r.data)?.takeIf { r.resultCode == android.app.Activity.RESULT_OK } ?: return@rememberPick
        val (root, status) = target.value
        val app = ctx.applicationContext
        keepDir(app, file.parentFile)
        copying = true
        fileCopies.launch {
            val failed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { EmulatorFiles.place(root, status, file) }.exceptionOrNull() }
            if (failed != null) android.widget.Toast.makeText(app, app.getString(copyFailure(failed)), android.widget.Toast.LENGTH_LONG).show()
            copying = false
            copied.value()
        }
    }
    if (copying) ActionChip(stringResource(R.string.fm_op_copying), ok = true)
    else SecondaryButton(stringResource(R.string.emu_files_find), compact = true, enabled = enabled && pick != null) {
        pick?.launch(InAppFilePicker.buildIntent(ctx, title = title, initialDir = startDir(ctx)))
    }
}

@Composable
private fun FindInFolder(e: Library.Emulator, statuses: List<EmulatorFiles.Status>, romsRoot: java.io.File, enabled: Boolean, onCopied: () -> Unit) {
    val ctx = LocalContext.current
    var copying by remember { mutableStateOf(false) }
    val copied = androidx.compose.runtime.rememberUpdatedState(onCopied)
    val target = androidx.compose.runtime.rememberUpdatedState(romsRoot to statuses)
    val title = stringResource(R.string.emu_files_from_folder)
    val pick = rememberPick("emulator-folder:${e.id}") { r ->
        val dir = InAppFilePicker.pickedFile(r.data)?.takeIf { r.resultCode == android.app.Activity.RESULT_OK && it.isDirectory } ?: return@rememberPick
        val (root, list) = target.value
        val app = ctx.applicationContext
        keepDir(app, dir)
        copying = true
        fileCopies.launch {
            val placed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { EmulatorFiles.placeFrom(root, list, dir) }.getOrDefault(0) }
            val missing = list.count { it.missing }
            android.widget.Toast.makeText(app, app.resources.getQuantityString(R.plurals.emu_files_copied_from_folder, missing, placed, missing),
                android.widget.Toast.LENGTH_LONG).show()
            copying = false
            copied.value()
        }
    }
    if (copying) ActionChip(stringResource(R.string.fm_op_copying), ok = true)
    else SecondaryButton(stringResource(R.string.emu_files_choose_folder), compact = true, enabled = enabled && pick != null) {
        pick?.launch(InAppFilePicker.buildDirIntent(ctx, title = title, initialDir = startDir(ctx)))
    }
}
