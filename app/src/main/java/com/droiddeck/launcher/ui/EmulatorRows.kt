package com.droiddeck.launcher.ui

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
            ) { folder ->
                val main = android.os.Handler(android.os.Looper.getMainLooper())
                Thread({
                    UserApps.setPlays(ctx, app, folder ?: UserApps.PLAYS_NONE)
                    main.post { UserAppsState.refresh(ctx) }
                }, "app-plays").start()
            }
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
internal fun EmulatorSystemsGroup(e: Library.Emulator, a: FrontEndActions, onSelect: (String) -> Unit) {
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
                    val to = play.runners.firstOrNull { it.key == key }?.emulatorId
                    if (to != null && to != e.id) onSelect("emu:$to")
                }
            }
        }
    }
}

@Composable
internal fun RomEmulatorRow(e: Library.Emulator, g: Library.Rom, s: FrontEndState, a: FrontEndActions, onSelect: (String) -> Unit) {
    val ctx = LocalContext.current
    val host = rememberMenuHost()
    val folder = g.guestPath.removePrefix(com.droiddeck.launcher.frontend.RomScope.ROMS).substringBefore('/', "")
    if (folder.isEmpty() || !g.guestPath.startsWith(com.droiddeck.launcher.frontend.RomScope.ROMS)) return
    val key = Library.systemKey(folder)
    val play = s.emulators.flatMap { it.plays }.firstOrNull { it.key == key } ?: return
    val ext = g.hostPath.extension.lowercase()
    val runners = play.runners.filter { ext in it.exts }
    if (runners.size < 2) return
    val chosen = remember(g.guestPath, s.emulators) { Library.gameChoice(ctx, g) }?.takeIf { k -> runners.any { it.key == k } }
    val owner = play.runners.firstOrNull { it.key == play.chosen }?.name ?: e.name
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = 12.dp)) {
        SettingsGroup(stringResource(R.string.rom_settings)) {
            ChoiceRow(
                host, "rom-emulator", stringResource(R.string.rom_emulator), stringResource(R.string.rom_emulator_hint),
                listOf<Pair<String?, String>>(null to stringResource(R.string.rom_emulator_default, owner)) + runners.map { it.key to it.name }, chosen,
            ) { picked ->
                Library.chooseForGame(ctx, g, picked)
                a.onEmulatorsChanged()
                val to = picked?.let { k -> runners.firstOrNull { it.key == k }?.emulatorId } ?: play.runners.firstOrNull { it.key == play.chosen }?.emulatorId
                if (to != null && to != e.id) onSelect("emu:$to")
            }
        }
    }
}

@Composable
internal fun EmulatorFilesGroup(e: Library.Emulator, s: FrontEndState) {
    val ctx = LocalContext.current
    val statuses by androidx.compose.runtime.produceState<List<com.droiddeck.launcher.frontend.EmulatorFiles.Status>?>(null, e, s.romsDir, s.sessionRunning) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.droiddeck.launcher.frontend.EmulatorFiles.status(
                com.droiddeck.launcher.runtime.LinuxRuntime.rootDir(ctx), s.romsDir?.let { java.io.File(it) }?.takeIf { it.isDirectory }, e,
            )
        }
    }
    val list = statuses ?: return
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = 8.dp)) {
        SettingsGroup(stringResource(R.string.emu_files)) {
            list.forEach { st ->
                val folder = "ROMs/${st.folder}/bios"
                val file = st.need.files.firstOrNull() ?: stringResource(R.string.emu_files_firmware_zip)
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
                        st.found -> stringResource(R.string.emu_files_found, folder)
                        else -> stringResource(R.string.emu_files_missing, file, folder)
                    },
                ) {
                    ActionChip(
                        stringResource(if (st.installed) R.string.emu_files_ok else if (st.found) R.string.emu_files_ready else R.string.emu_files_needed),
                        ok = st.installed || st.found,
                    )
                }
            }
        }
    }
}
