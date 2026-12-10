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
    Rise(3) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
            Note(stringResource(R.string.emu_store_note, e.system))
        }
    }
    if (UserAppsState.working != null || UserAppsState.lastError != null) Rise(4) { UserAppsProgress() }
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
                    play.runners.map { it.key to (it.core ?: it.key) }, play.chosen,
                ) { key ->
                    Library.chooseForSystem(ctx, play.key, key)
                    a.onEmulatorsChanged()
                }
            }
        }
    }
}

@Composable
internal fun EmulatorFilesGroup(e: Library.Emulator, s: FrontEndState, game: Library.Rom? = null) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val scan by androidx.compose.runtime.produceState<Pair<java.io.File?, List<EmulatorFiles.Status>>?>(null, e, game, s.romsDir, s.sessionRunning, tick) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val romsRoot = s.romsDir?.let { java.io.File(it) }?.takeIf { it.isDirectory }
            romsRoot to EmulatorFiles.status(com.droiddeck.launcher.runtime.LinuxRuntime.rootDir(ctx), romsRoot, e).let { all ->
                if (game == null) all
                else {
                    val folder = romsRoot?.let { game.hostPath.relativeToOrNull(it)?.invariantSeparatorsPath?.substringBefore('/')?.lowercase() }
                    all.filter { folder in it.need.folders && it.missing }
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
        if (list.any { it.missing }) Box(Modifier.padding(top = 8.dp)) {
            Note(stringResource(if (romsRoot == null) R.string.content_choose_roms else R.string.emu_files_not_included))
        }
    }
}

private val fileCopies = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

// Android may close the app while the picker is open. What a page remembers does not come back with it, so each missing
// file asks under a name of its own, which the activity keeps with the answer until this row is on screen again.
@Composable
private fun FindFile(e: Library.Emulator, st: EmulatorFiles.Status, romsRoot: java.io.File, title: String, enabled: Boolean, onCopied: () -> Unit) {
    val ctx = LocalContext.current
    val registry = androidx.activity.compose.LocalActivityResultRegistryOwner.current?.activityResultRegistry
    var copying by remember { mutableStateOf(false) }
    val copied = androidx.compose.runtime.rememberUpdatedState(onCopied)
    val target = androidx.compose.runtime.rememberUpdatedState(romsRoot to st)
    val key = "emulator-file:${e.id}:${st.need.id.hashCode()}"
    var pick by remember { mutableStateOf<androidx.activity.result.ActivityResultLauncher<android.content.Intent>?>(null) }
    androidx.compose.runtime.DisposableEffect(registry, key) {
        val launcher = registry?.register(key, ActivityResultContracts.StartActivityForResult()) { r ->
            val file = InAppFilePicker.pickedFile(r.data)?.takeIf { r.resultCode == android.app.Activity.RESULT_OK } ?: return@register
            val (root, status) = target.value
            val app = ctx.applicationContext
            copying = true
            fileCopies.launch {
                val failed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { EmulatorFiles.place(root, status, file) }.exceptionOrNull() }
                if (failed != null) android.widget.Toast.makeText(app, app.getString(when ((failed as? EmulatorFiles.Unfit)?.tooLarge) {
                    true -> R.string.emu_files_too_large
                    false -> R.string.emu_files_wrong_file
                    null -> R.string.emu_files_copy_failed
                }), android.widget.Toast.LENGTH_LONG).show()
                copying = false
                copied.value()
            }
        }
        pick = launcher
        onDispose { launcher?.unregister() }
    }
    if (copying) ActionChip(stringResource(R.string.fm_op_copying), ok = true)
    else SecondaryButton(stringResource(R.string.emu_files_find), compact = true, enabled = enabled && pick != null) {
        pick?.launch(InAppFilePicker.buildIntent(ctx, title = title, initialDir = android.os.Environment.getExternalStorageDirectory().path))
    }
}
