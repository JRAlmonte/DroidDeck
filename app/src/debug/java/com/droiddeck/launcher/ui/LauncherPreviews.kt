package com.droiddeck.launcher.ui

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import com.droiddeck.launcher.R
import com.droiddeck.launcher.input.SecondScreenMode

/** The launcher as a whole: rail and page, opened on each tab through FrontEndState.navigate. */
@Composable
private fun Launcher(tab: String, games: List<com.droiddeck.launcher.frontend.Library.SteamGame> = sampleGames, ready: Boolean = true) =
    PreviewHost { FrontEndScreen(sampleState(games = games, navigate = tab, ready = ready), sampleActions) }

/** The launcher at a folded phone's width (360 dp), where rows short of room show their buttons as icons. */
@Composable
private fun LauncherFolded(tab: String, ready: Boolean = true) = PreviewHost {
    Box(Modifier.width(360.dp)) { FrontEndScreen(sampleState(navigate = tab, ready = ready), sampleActions) }
}

@DroidDeckPreviews @Composable private fun SteamTabPreview() = Launcher("steam")
@DroidDeckPreviews @Composable private fun SteamEmptyPreview() = Launcher("steam", games = emptyList())
@DroidDeckPreviews @Composable private fun LibraryPreview() = Launcher("games")
@DroidDeckPreviews @Composable private fun LibraryEmptyPreview() = Launcher("games", games = emptyList())
@DroidDeckPreviews @Composable private fun StoresPreview() = Launcher("stores")
@DroidDeckPreviews @Composable private fun DownloadsPreview() = Launcher("downloads")
@DroidDeckPreviews @Composable private fun SettingsPreview() = Launcher("setup")
@DroidDeckPreviews @Composable private fun RuntimeMissingPreview() = Launcher("setup", ready = false)

/** [content] over a stand-in wallpaper as the frost shows it, with see-through [cards] or solid ones. */
@Composable
private fun Frosted(transparency: Int = FROST_WALLPAPER_DEFAULT, cards: Boolean = false, cardTransparency: Int = FROST_DEFAULT, content: @Composable () -> Unit) =
    DroidDeckTheme(frost = FrostChoice(transparency, cards, cardTransparency)) {
        val wallpaper = Brush.linearGradient(listOf(Color(0xFFE2725B), Color(0xFF7A4BC2), Color(0xFF2A9D8F)))
        Box(Modifier.fillMaxSize().background(wallpaper).background(LocalFrost.current ?: Color.Transparent)) { content() }
    }

@Composable
private fun FrostedLauncher(tab: String, transparency: Int = FROST_WALLPAPER_DEFAULT, cards: Boolean = false, cardTransparency: Int = FROST_DEFAULT) =
    Frosted(transparency, cards, cardTransparency) { FrontEndScreen(sampleState(navigate = tab), sampleActions) }

/** A settings step opened over frosted page text with see-through cards: the step is solid, so none of the text shows through it. */
@Composable
private fun FrostedStepOut() = Frosted(cards = true) {
    val text: @Composable (Int) -> String = { androidx.compose.ui.res.stringResource(it) }
    Column(Modifier.padding(24.dp)) {
        val line = List(8) { text(R.string.stores_shelf_new) }.joinToString("  ")
        repeat(14) { androidx.compose.material3.Text(line, fontSize = 24.sp, color = LocalPalette.current.onBackground, maxLines = 1, softWrap = false) }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val pill = with(androidx.compose.ui.platform.LocalDensity.current) {
            androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset((maxWidth - 68.dp).toPx(), 16.dp.toPx()), androidx.compose.ui.geometry.Size(44.dp.toPx(), 44.dp.toPx()))
        }
        val accent = LocalPalette.current.signal
        StepOut(
            open = true, pill = pill, preferredSide = StepSide.Left, accent = accent, onDismiss = {}, onClosed = {}, items = 2, maxWidth = 440.dp,
            handle = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Settings, null, tint = accent, modifier = Modifier.size(20.dp)) },
        ) {
            StepTitle(text(R.string.stores_settings_eyebrow))
            Column(Modifier.stepItem(1)) {
                SettingsRow(text(R.string.stores_show_mature), null) { ToggleSwitch(true, label = text(R.string.stores_show_mature)) {} }
                SettingsRow(text(R.string.gog_achievements), text(R.string.gog_achievements_hint)) { ToggleSwitch(false, label = text(R.string.gog_achievements)) {} }
            }
        }
    }
}

@DroidDeckPreviews @Composable private fun FrostedSteamTabPreview() = FrostedLauncher("steam")
@DroidDeckPreviews @Composable private fun FrostedLibraryPreview() = FrostedLauncher("games")
@DroidDeckPreviews @Composable private fun FrostedSettingsCardsPreview() = FrostedLauncher("setup", cards = true)
@DroidDeckPreviews @Composable private fun FrostedSettingsClearestPreview() = FrostedLauncher("setup", transparency = FROST_MAX, cards = true, cardTransparency = FROST_MAX)
@DroidDeckPreviews @Composable private fun FrostedStepOutPreview() = FrostedStepOut()

/** The in-game menu on one page, as a session shows it. */
@Composable
private fun SessionMenu(page: SessionDrawerPage, steam: Boolean = true, desktop: Boolean = false, saveStates: Boolean = false) = PreviewHost {
    SessionDrawer(true, page, controllerActive = true, onPageChange = {}, a = sampleDrawerActions(steam, desktop, snapshotsOn = saveStates))
}

@DroidDeckPreviews @Composable private fun SessionMenuControllerPreview() = SessionMenu(SessionDrawerPage.CONTROLLER)
@DroidDeckPreviews @Composable private fun SessionMenuDisplayPreview() = SessionMenu(SessionDrawerPage.DISPLAY)
@DroidDeckPreviews @Composable private fun SessionMenuHudPreview() = SessionMenu(SessionDrawerPage.HUD)
@DroidDeckPreviews @Composable private fun SessionMenuSessionPreview() = SessionMenu(SessionDrawerPage.SESSION)
@DroidDeckPreviews @Composable private fun SessionMenuSaveStatePreview() = SessionMenu(SessionDrawerPage.SESSION, saveStates = true)
@DroidDeckPreviews @Composable private fun SessionMenuDesktopPreview() = SessionMenu(SessionDrawerPage.CONTROLLER, steam = false, desktop = true)

/** The in-game menu docked on the bottom screen, with the screen picker in its header. */
@Composable
private fun DockedMenu(page: SessionDrawerPage) = PreviewHost {
    SessionDrawer(true, page, controllerActive = false, onPageChange = {},
        a = sampleDrawerActions(secondScreen = SecondScreenMode.KEYBOARD_TRACKPAD), docked = true)
}

/** The bottom screen's bar on a panel: the panel's name is the screen picker. */
@Composable
private fun BottomPanelBar() = PreviewHost {
    val modes = secondScreenModes(false, deckPad = false, sessionPanels = true, desktop = false)
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        BottomScreenBar(BottomBarModel("Keyboard + trackpad", {}, {}, {}, {},
            listOf(BarExtra("Keyboard", icon = R.drawable.ic_bottom_keyboard) {}),
            picker = ScreenPicker(modes, SecondScreenMode.KEYBOARD_TRACKPAD, {}, onMenu = {})))
    }
}

/** Settings › Performance as the launcher embeds it, with the Steam interface choices on Auto. */
@Composable
private fun Performance() = PreviewHost {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState())) {
        PerformancePage(
            cores = (0..7).map { CoreRow(it, "cpu$it") }, clientOverride = false, clientCores = emptySet(), gameCores = setOf(4, 5, 6, 7),
            paceCores = true, tuSysmem = false, zinkLazy = false, glThread = false, noGlError = false, noXalia = false, fastSync = true,
            syncFallback = false, fsyncFirst = false, gamescopeRealtime = false, gpuClockPin = false,
            steamUiLite = com.droiddeck.launcher.session.SessionPrefs.STEAM_UI_AUTO,
            steamDownloadPause = com.droiddeck.launcher.session.SessionPrefs.STEAM_UI_AUTO,
            nativeDesktopAvailable = false, desktopAsUser = false, cursorComposite = false, guestHostname = "droiddeck", phantomWarning = null,
            onClientOverride = {}, onPaceCores = {}, onTuSysmem = {}, onZinkLazy = {}, onGlThread = {}, onNoGlError = {}, onNoXalia = {},
            onFastSync = {}, onSyncFallback = {}, onFsyncFirst = {}, onGamescopeRealtime = {}, onGpuClockPin = {}, onSteamUiLite = {},
            onSteamDownloadPause = {}, onDesktopAsUser = {}, onCursorComposite = {}, onGuestHostname = {}, onClientCore = { _, _ -> },
            onGameCore = { _, _ -> }, onDismiss = {}, embedded = true,
        )
    }
}

@DroidDeckPreviews @Composable private fun PerformancePreview() = Performance()
@DroidDeckPreviews @Composable private fun SessionMenuDockedPreview() = DockedMenu(SessionDrawerPage.CONTROLLER)
@DroidDeckPreviews @Composable private fun SessionMenuDockedDisplayPreview() = DockedMenu(SessionDrawerPage.DISPLAY)
@DroidDeckPreviews @Composable private fun BottomPanelBarPreview() = BottomPanelBar()

/** A RomM game's action row before it is installed: [slug] and [file] as the server names them. */
@Composable
private fun RommGameRow(slug: String, file: String, sha1: String) = PreviewHost {
    val extra = with(com.droiddeck.launcher.stores.romm.RommCatalog) { mapOf(PLATFORM to slug, FILE to file, SINGLE to "1", SHA1 to sha1) }
    val item = com.droiddeck.launcher.stores.CatalogItem(com.droiddeck.launcher.stores.Store.ROMM, "1", "Sample Game", null, owned = true, sizeBytes = 32L shl 20, extra = extra)
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        RommGameActions("1", item, sampleState(), sampleActions, Modifier)
    }
}

@DroidDeckPreviews @Composable private fun RommGameNothingPlaysPreview() = RommGameRow("switch", "Sample Game.nsp", "cd".repeat(20))

/** The Details rows of a RomM game's page, once with words and once with icons. */
@Composable
private fun RommGameFactRows() = PreviewHost {
    val extra = with(com.droiddeck.launcher.stores.romm.RommCatalog) {
        mapOf(
            PLATFORM to "snes", FILE to "Sample Game (USA) (Beta) (Unl).sfc", SINGLE to "1", RATING to "84.5", GENRES to "[\"Platform\",\"Adventure\"]",
            REGIONS to "[\"USA\"]", LANGUAGES to "[\"En\"]", REVISION to "1", TAGS to "[\"Beta\",\"Unl\"]", PLAYERS to "1-2",
        )
    }
    val item = com.droiddeck.launcher.stores.CatalogItem(com.droiddeck.launcher.stores.Store.ROMM, "1", "Sample Game", null, owned = true, sizeBytes = 2L shl 20, extra = extra)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        for (icons in listOf(false, true)) rommFacts(item, icons).forEach { FactRow(it.label, it.value, labelWidth = 96.dp, icon = it.icon) }
    }
}

@DroidDeckPreviews @Composable private fun RommGameFactRowsPreview() = RommGameFactRows()

private val sampleRyujinx = com.droiddeck.launcher.frontend.EmulatorLinks.Link(
    "ryujinx", "Ryujinx", "Switch", listOf("switch"), setOf("nsp", "xci"), "flatpak:io.github.ryubing.Ryujinx",
    com.droiddeck.launcher.runtime.FlatpakManager.LAUNCHER, listOf("io.github.ryubing.Ryujinx"), listOf("--fullscreen"), null,
)

private val sampleEmulators = listOf(
    com.droiddeck.launcher.frontend.Library.Emulator("retroarch", "RetroArch", "many systems", "/usr/bin/retroarch", true, emptyList()),
    com.droiddeck.launcher.frontend.Library.Emulator("duckstation", "DuckStation", "PS1", "/opt/appimages/duckstation.AppImage", false, emptyList()),
    com.droiddeck.launcher.frontend.Library.Emulator(
        "ryujinx", "Ryujinx", "Switch", sampleRyujinx.program, true, emptyList(), sampleRyujinx.baseArgs, appKey = sampleRyujinx.appKey,
    ),
)

/** An inventory with one of each state: ready, core missing, not installed, BIOS needed and nothing to play it. */
@Composable
private fun sampleInventory(): com.droiddeck.launcher.frontend.EmulatorInventory.Result {
    val cache = androidx.compose.ui.platform.LocalContext.current.cacheDir
    return androidx.compose.runtime.remember {
        val rootfs = java.io.File(cache, "preview-rootfs")
        listOf("nestopia", "snes9x", "gambatte", "sameboy", "genesis_plus_gx", "mednafen_pce_fast").forEach {
            java.io.File(rootfs, "usr/lib/aarch64-linux-gnu/libretro/${it}_libretro.so").apply { parentFile?.mkdirs(); writeText("") }
        }
        com.droiddeck.launcher.frontend.EmulatorInventory.build(com.droiddeck.launcher.frontend.EmulatorInventory.Input(
            packages = setOf("emulators"), rootfs = rootfs, romsRoot = null,
            games = mapOf("snes" to 42, "gb" to 12, "gba" to 9, "psx" to 6, "nds" to 5, "switch" to 3, "segacd" to 2),
            platforms = listOf(
                com.droiddeck.launcher.frontend.EmulatorInventory.Platform("snes", "Super Nintendo", 310),
                com.droiddeck.launcher.frontend.EmulatorInventory.Platform("n64", "Nintendo 64", 88),
                com.droiddeck.launcher.frontend.EmulatorInventory.Platform("saturn", "Sega Saturn", 40),
            ),
            links = listOf(sampleRyujinx), choices = emptyMap(),
        ))
    }
}

@Composable
private fun EmulatorSettings() = PreviewHost {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        EmulatorsPanel(sampleInventory(), sampleState(emulators = sampleEmulators), sampleActions)
    }
}

@Composable
private fun EmulatorSetup() = PreviewHost {
    EmulatorSetupPage(sampleInventory(), sampleState(emulators = sampleEmulators), sampleActions) {}
}

/** Ryujinx with its keys in the BIOS folder and no firmware: the keys go in place when a game starts. */
@Composable
private fun EmulatorSetupSwitch() = PreviewHost {
    val cache = androidx.compose.ui.platform.LocalContext.current.cacheDir
    val result = androidx.compose.runtime.remember {
        val rootfs = java.io.File(cache, "preview-switch-rootfs").apply { mkdirs() }
        val roms = java.io.File(cache, "preview-switch-roms")
        java.io.File(roms, "switch/bios/prod.keys").apply { parentFile?.mkdirs(); writeText("") }
        val profile = com.droiddeck.launcher.frontend.EmulatorProfiles.of("ryujinx")!!
        val ryujinx = com.droiddeck.launcher.frontend.EmulatorLinks.Link(
            "ryujinx", "Ryujinx", "Switch", listOf("switch"), setOf("nsp", "xci"), "flatpak:io.github.ryubing.Ryujinx",
            com.droiddeck.launcher.runtime.FlatpakManager.LAUNCHER, listOf("io.github.ryubing.Ryujinx"), listOf("--fullscreen"), null, profile.config, profile.needs,
        )
        com.droiddeck.launcher.frontend.EmulatorInventory.build(com.droiddeck.launcher.frontend.EmulatorInventory.Input(
            packages = setOf("emulators"), rootfs = rootfs, romsRoot = roms, games = mapOf("switch" to 3), links = listOf(ryujinx), choices = emptyMap(),
        ))
    }
    EmulatorSetupPage(result, sampleState(emulators = sampleEmulators), sampleActions) {}
}

/** The DS row's own page from the setup page: melonDS, the controller, and its screen layout, sizes and swap. */
@Composable
private fun EmulatorSystemDs() = PreviewHost {
    EmulatorSetupPage(sampleInventory(), sampleState(emulators = sampleEmulators), sampleActions, opened = "ds") {}
}

/** The setup check rows at a folded phone's width: a row with buttons puts them under its text, the others stay as they are. */
@Composable
private fun CheckRowsNarrow() = PreviewHost {
    val text: @Composable (Int) -> String = { androidx.compose.ui.res.stringResource(it) }
    Column(Modifier.padding(16.dp).width(328.dp)) {
        CheckRow(CheckState.WARN, text(R.string.setup_gpu_bridged), androidx.compose.ui.res.stringResource(R.string.setup_gpu_bridge_detail, "Mali-G720")) {
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                SecondaryButton(text(R.string.setup_gpu_venus_off), compact = true) {}
                SecondaryButton(text(R.string.setup_gpu_bridge_on), compact = true) {}
            }
        }
        CheckRow(CheckState.OK, text(R.string.setup_bridge_safe), text(R.string.setup_bridge_safe_on_detail)) {
            SecondaryButton(text(R.string.setup_bridge_safe_on), compact = true) {}
        }
        CheckRow(CheckState.WARN, text(R.string.setup_tool_roms), text(R.string.emu_step_roms_hint)) {
            PrimaryButton(text(R.string.emu_step_roms_default), compact = true) {}
            SecondaryButton(text(R.string.roms_choose), compact = true, icon = androidx.compose.material.icons.Icons.Filled.FolderOpen) {}
        }
        CheckRow(CheckState.OK, text(R.string.emu_step_runtime), text(R.string.emu_step_runtime_ready)) {}
        CheckRow(CheckState.OK, text(R.string.agent_voice_setup_app_mic), null)
        CheckRow(CheckState.WARN, text(R.string.setup_account), text(R.string.setup_sign_in), divider = false)
    }
}

/** A system row with an install button, an emulator choice and its settings, at a folded phone's width and a wider one. */
@Composable
private fun SystemRowsChooser() = PreviewHost {
    val cache = androidx.compose.ui.platform.LocalContext.current.cacheDir
    val ds = androidx.compose.runtime.remember {
        val rootfs = java.io.File(cache, "preview-chooser-rootfs")
        java.io.File(rootfs, "usr/lib/aarch64-linux-gnu/libretro/desmume_libretro.so").apply { parentFile?.mkdirs(); writeText("") }
        com.droiddeck.launcher.frontend.EmulatorInventory.build(com.droiddeck.launcher.frontend.EmulatorInventory.Input(
            packages = emptySet(), rootfs = rootfs, romsRoot = null, games = mapOf("nds" to 5), links = emptyList(), choices = emptyMap(),
        )).systems.first { it.name == "DS" }
    }
    val host = rememberMenuHost()
    val state = sampleState(emulators = sampleEmulators)
    Column(Modifier.padding(16.dp)) {
        Column(Modifier.width(328.dp)) { SystemRow(ds, state, sampleActions, host, divider = false) {} }
        Column(Modifier.padding(top = 24.dp).widthIn(max = 680.dp)) { SystemRow(ds, state, sampleActions, host, divider = false) {} }
    }
}

/** Buttons with an icon: with their words, as the icon alone, as the icon and a name, and on a game page's pill style. */
@Composable
private fun IconButtons() = PreviewHost {
    val text: @Composable (Int) -> String = { androidx.compose.ui.res.stringResource(it) }
    val row: @Composable (@Composable () -> Unit) -> Unit = { content ->
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) { content() }
    }
    val icons = androidx.compose.material.icons.Icons.Filled
    Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        row {
            SecondaryButton(text(R.string.emu_found_stop), compact = true, icon = icons.LinkOff) {}
            SecondaryButton(text(R.string.emu_system_settings), compact = true, icon = icons.Tune) {}
            PrimaryButton(text(R.string.stores_install), compact = true, icon = icons.Download) {}
        }
        CompositionLocalProvider(LocalIconLabels provides true) {
            row {
                SecondaryButton(text(R.string.emu_found_stop), compact = true, icon = icons.LinkOff) {}
                SecondaryButton(text(R.string.emu_system_settings), compact = true, icon = icons.Tune) {}
                SecondaryButton(androidx.compose.ui.res.stringResource(R.string.emu_action_get, "Dolphin"), compact = true, icon = icons.Download, short = "Dolphin") {}
                SecondaryButton(text(R.string.emu_step_roms_default), compact = true) {}
                PrimaryButton(text(R.string.stores_install), compact = true, icon = icons.Download) {}
                PrimaryButton(androidx.compose.ui.res.stringResource(R.string.stores_romm_bios_get, 3), compact = true, icon = icons.Download, short = "3") {}
            }
            CompositionLocalProvider(LocalPillButtons provides true) {
                row {
                    SecondaryButton(text(R.string.stores_dl_pause), icon = icons.Pause) {}
                    SecondaryButton(text(R.string.common_hide), icon = icons.VisibilityOff) {}
                    SecondaryButton(text(R.string.game_more), icon = icons.MoreHoriz) {}
                }
            }
        }
    }
}

/** A Steam game's secondary actions on a folded phone (More, as an icon) and with room (Shortcut, Hide). */
@Composable
private fun GameActionsNarrow() = PreviewHost {
    val game = sampleGames.first()
    val state = sampleState()
    CompositionLocalProvider(LocalPillButtons provides true) {
        Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
            Column(Modifier.width(328.dp)) { IconLabels(narrow = true) {
                GameActions(null, null, game, null, null, state, sampleActions, Modifier, compactMenu = true, part = ActionPart.REST)
            } }
            Column(Modifier.widthIn(max = 680.dp)) { IconLabels(narrow = false) {
                GameActions(null, null, game, null, null, state, sampleActions, Modifier, compactMenu = false, part = ActionPart.REST)
            } }
        }
    }
}

/** Arranging the 3DS screens over the faded on-screen buttons, started from a large top screen. */
@Composable
private fun ScreenArrange() = PreviewHost {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val buttons = androidx.compose.runtime.remember {
        com.droiddeck.launcher.input.InputLibraries.read(ctx).layout("game", com.droiddeck.launcher.input.InputRole.PRIMARY)
    }
    ScreenArrangeContent(com.droiddeck.launcher.frontend.ScreenRects.preset(2400, 1080, com.droiddeck.launcher.frontend.ScreenRects.Preset.LARGE_TOP),
        buttons, onDismiss = {}, onSave = {})
}

@DroidDeckPreviews @Composable private fun EmulatorSettingsPreview() = EmulatorSettings()
/** A DS game's Launch tab settings: one Applies to choice, then one row per setting for this game. */
@Composable
private fun RomLaunchDs() = PreviewHost {
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(16.dp)) {
        RomScopeSettings(rememberMenuHost(), "retroarch", listOf("rom:nds/Rocket Slime.nds", "system:ds")) { _, _ -> }
    }
}

@DroidDeckPreviews @Composable private fun ScreenArrangePreview() = ScreenArrange()
@DroidDeckPreviews @Composable private fun RomLaunchDsPreview() = RomLaunchDs()
@DroidDeckPreviews @Composable private fun EmulatorSystemDsPreview() = EmulatorSystemDs()
@DroidDeckPreviews @Composable private fun EmulatorSetupPreview() = EmulatorSetup()
@DroidDeckPreviews @Composable private fun CheckRowsNarrowPreview() = CheckRowsNarrow()
@DroidDeckPreviews @Composable private fun SystemRowsChooserPreview() = SystemRowsChooser()
@DroidDeckPreviews @Composable private fun IconButtonsPreview() = IconButtons()

/** A browse bar's dropdown open on [rows] values with one of them picked. */
@Composable
private fun BrowseMenu(rows: Int) = PreviewHost {
    androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
        ValueChip("Company", true) {}
        AnchoredListMenu(true, onDismiss = {}, count = rows, start = rows - 3, minWidth = 160.dp) { index, first ->
            MenuItem(if (index == 0) "Any company" else "Company number $index", index == rows - 3, focusRequester = first) {}
        }
    }
}

/** The RomM store's Sort menu, open on the order by when the server last changed a game. */
@Composable
private fun RommSortMenu() = PreviewHost {
    androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
        ValueChip("Sort: Recently updated", true) {}
        AnchoredMenu(true, onDismiss = {}, compact = true, minWidth = 160.dp) { first ->
            RommSortRows(com.droiddeck.launcher.stores.romm.RommSort.UPDATED, first) {}
        }
    }
}

/** The RomM store's browse bar while Installed is chosen, with words and with icons: the tag filter stays beside it. */
@Composable
private fun RommBrowseBarInstalled() = PreviewHost {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.remember {
        com.droiddeck.launcher.stores.romm.RommBrowseState.narrow(ctx, com.droiddeck.launcher.stores.romm.RommFilter(installed = true, tags = setOf("Beta", "Unl")))
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { com.droiddeck.launcher.stores.romm.RommBrowseState.reset() } }
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        RommBrowseBar(icons = false)
        RommBrowseBar(icons = true)
    }
}

/** The far end of the RomM store's browse bar, with words and with icons: English games, and More filters counting a language and a tag chosen in it. */
@Composable
private fun RommBrowseBarServerFilters() = PreviewHost {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.remember {
        com.droiddeck.launcher.stores.romm.RommBrowseState.narrow(ctx, com.droiddeck.launcher.stores.romm.RommFilter(english = true, languages = setOf("English"), tags = setOf("Beta")))
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { com.droiddeck.launcher.stores.romm.RommBrowseState.reset() } }
    Column(Modifier.fillMaxSize().padding(24.dp).clipToBounds()) {
        for ((icons, width) in listOf(false to 1700.dp, true to 1100.dp)) {
            androidx.compose.foundation.layout.Box(Modifier.wrapContentWidth(androidx.compose.ui.Alignment.End, unbounded = true).width(width)) { RommBrowseBar(icons) }
        }
    }
}

private val sampleExtras = listOf(
    com.droiddeck.launcher.stores.romm.RommFile("21", "Sample Game [UPD] (v1.1).nsp", 310L shl 20, category = "update"),
    com.droiddeck.launcher.stores.romm.RommFile("22", "dlc/Season Pass.nsp", 1200L shl 20, category = "dlc"),
    com.droiddeck.launcher.stores.romm.RommFile("23", "manual/Booklet.pdf", 18L shl 20, category = "manual"),
)

/** A RomM game's action row before it is installed, with the extra files the server keeps with it and one of them chosen. */
@Composable
private fun RommGameExtraFiles() = PreviewHost {
    val details = com.droiddeck.launcher.stores.romm.RommDetails
    androidx.compose.runtime.remember { details.offered["1"] = sampleExtras; details.chosen["1"] = setOf("22") }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { details.offered.remove("1"); details.chosen.remove("1") } }
    val extra = with(com.droiddeck.launcher.stores.romm.RommCatalog) { mapOf(PLATFORM to "switch", FILE to "Sample Game [0100]", SINGLE to "0") }
    val item = com.droiddeck.launcher.stores.CatalogItem(com.droiddeck.launcher.stores.Store.ROMM, "1", "Sample Game", null, owned = true, sizeBytes = 4L shl 30, extra = extra)
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        RommGameActions("1", item, sampleState(), sampleActions, Modifier)
    }
}

private val sampleGameFiles = listOf(
    com.droiddeck.launcher.stores.romm.RommFile("11", "Sample Game.xci", 7800L shl 20, category = "game"),
    com.droiddeck.launcher.stores.romm.RommFile("12", "Sample Game DLC.nsp", 110L shl 10, category = "game"),
    com.droiddeck.launcher.stores.romm.RommFile("13", "Sample Game Updates/Sample Game Upd v1.1.nsp", 310L shl 20),
    com.droiddeck.launcher.stores.romm.RommFile("14", "Sample Game Updates/Sample Game Upd v1.2.nsp", 1200L shl 20),
)

/** A RomM game's action row before it is installed, for a game of several files of its own with two of them left on the server. */
@Composable
private fun RommGameOwnFiles() = PreviewHost {
    val details = com.droiddeck.launcher.stores.romm.RommDetails
    androidx.compose.runtime.remember { details.gameFiles["2"] = sampleGameFiles; details.leftOut["2"] = setOf(sampleGameFiles[0].path, sampleGameFiles[3].path) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { details.gameFiles.remove("2"); details.leftOut.remove("2") } }
    val extra = with(com.droiddeck.launcher.stores.romm.RommCatalog) { mapOf(PLATFORM to "switch", FILE to "Sample Game", SINGLE to "0") }
    val item = com.droiddeck.launcher.stores.CatalogItem(com.droiddeck.launcher.stores.Store.ROMM, "2", "Sample Game", null, owned = true, sizeBytes = 9L shl 30, extra = extra)
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        RommGameActions("2", item, sampleState(), sampleActions, Modifier)
    }
}

/** The game-files menu of a RomM game's page before it is installed, open with the base game and the large update unticked. */
@Composable
private fun RommGameFilesMenu() = PreviewHost {
    androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
        val kept = sampleGameFiles.filter { it.id == "12" || it.id == "13" }
        ValueChip(rommGameFilesLabel(kept.size, sampleGameFiles.size, kept.sumOf { it.size }), true) {}
        AnchoredMenu(true, onDismiss = {}, compact = true, minWidth = 160.dp) { first ->
            sampleGameFiles.forEachIndexed { index, file -> RommGameFileRow(file, file in kept, first.takeIf { index == 0 }) {} }
        }
    }
}

/**
 * The game-files menu of an installed RomM game: the file Play starts, a file it has that was chosen once and asks before
 * it is deleted, another it has, and one left on the server.
 */
@Composable
private fun RommInstalledGameFilesMenu() = PreviewHost {
    androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
        ValueChip(rommGameFilesLabel(3, sampleGameFiles.size), true) {}
        AnchoredMenu(true, onDismiss = {}, compact = true, minWidth = 160.dp) { first ->
            sampleGameFiles.forEachIndexed { index, file ->
                val there = file.id != "14"
                val asking = androidx.compose.ui.res.stringResource(R.string.stores_romm_extra_remove_confirm).takeIf { file.id == "13" }
                RommGameFileRow(file, there, first.takeIf { index == 0 }, rommKeptFile(file, there, sampleGameFiles[0].path, 3), asking) {}
            }
        }
    }
}

/** The extra-files menu of a RomM game's page, open with one file chosen. */
@Composable
private fun RommExtraFilesMenu() = PreviewHost {
    androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
        ValueChip("Extra files: 1 of 3", true) {}
        AnchoredMenu(true, onDismiss = {}, compact = true, minWidth = 160.dp) { first ->
            sampleExtras.forEachIndexed { index, file -> RommExtraFileRow(file, file.id == "22", first.takeIf { index == 0 }) {} }
        }
    }
}

/** What an installed RomM game's action row adds for extra files: the menu, the note for a game kept as one file, and a failed fetch. */
@Composable
private fun RommInstalledExtraFilesRow() = PreviewHost {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        RommInstalledExtraFiles(sampleExtras, setOf("21"), add = {}, remove = {})
        ActionChip(androidx.compose.ui.res.stringResource(R.string.stores_romm_extras_reinstall), ok = false)
        ActionChip(androidx.compose.ui.res.stringResource(R.string.stores_romm_extras_failed, "RomM download failed (404)"), ok = false)
    }
}

/** The extra-files menu of an installed RomM game: one file it has, and one it has that was chosen once and asks before it is deleted. */
@Composable
private fun RommInstalledExtraFilesMenu() = PreviewHost {
    androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
        ValueChip("Extra files: 2 of 3", true) {}
        AnchoredMenu(true, onDismiss = {}, compact = true, minWidth = 160.dp) { first ->
            sampleExtras.forEachIndexed { index, file ->
                val note = androidx.compose.ui.res.stringResource(R.string.stores_romm_extra_remove_confirm).takeIf { file.id == "22" }
                RommExtraFileRow(file, file.id != "23", first.takeIf { index == 0 }, note) {}
            }
        }
    }
}

/** The versions menu of a RomM game's page: the version shown, and another the account marked as the main one on RomM. */
@Composable
private fun RommVersionMenu() = PreviewHost {
    androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
        ValueChip("(USA)", true) {}
        AnchoredMenu(true, onDismiss = {}, compact = true, minWidth = 160.dp) { first ->
            RommVersionRow("(USA)", picked = true, main = false, first = first) {}
            RommVersionRow("(Europe) (Rev 1)", picked = false, main = true, first = null) {}
            RommVersionRow("(Japan)", picked = false, main = false, first = null) {}
        }
    }
}

@DroidDeckPreviews @Composable private fun RommSortMenuPreview() = RommSortMenu()
@DroidDeckPreviews @Composable private fun RommVersionMenuPreview() = RommVersionMenu()
@DroidDeckPreviews @Composable private fun RommInstalledExtraFilesRowPreview() = RommInstalledExtraFilesRow()
@DroidDeckPreviews @Composable private fun RommInstalledExtraFilesMenuPreview() = RommInstalledExtraFilesMenu()
@DroidDeckPreviews @Composable private fun RommGameExtraFilesPreview() = RommGameExtraFiles()
@DroidDeckPreviews @Composable private fun RommExtraFilesMenuPreview() = RommExtraFilesMenu()
@DroidDeckPreviews @Composable private fun RommGameOwnFilesPreview() = RommGameOwnFiles()
@DroidDeckPreviews @Composable private fun RommGameFilesMenuPreview() = RommGameFilesMenu()
@DroidDeckPreviews @Composable private fun RommInstalledGameFilesMenuPreview() = RommInstalledGameFilesMenu()
@DroidDeckPreviews @Composable private fun RommBrowseBarInstalledPreview() = RommBrowseBarInstalled()
@DroidDeckPreviews @Composable private fun RommBrowseBarServerFiltersPreview() = RommBrowseBarServerFilters()
@DroidDeckPreviews @Composable private fun RommRegionMenuPreview() = RommRegionMenu()
private val samplePlatforms = listOf(
    com.droiddeck.launcher.stores.romm.RommPlatform("1", "switch", "Nintendo Switch", 212, family = "Nintendo", generation = 8, bytes = 1_900L shl 30),
    com.droiddeck.launcher.stores.romm.RommPlatform("2", "psx", "PlayStation", 148, family = "Sony", generation = 5, bytes = 96L shl 30),
    com.droiddeck.launcher.stores.romm.RommPlatform("3", "gba", "Game Boy Advance", 310, family = "Nintendo", generation = 6, bytes = 2_400L shl 20),
    com.droiddeck.launcher.stores.romm.RommPlatform("4", "snes", "Super Nintendo Entertainment System", 420, bytes = 760L shl 20),
    com.droiddeck.launcher.stores.romm.RommPlatform("5", "dos", "DOS", 12),
)

/** The RomM store's region menu, each region with its flag and USA ticked; a region that is no place keeps the flag's room empty. */
@Composable
private fun RommRegionMenu() = PreviewHost {
    Column(Modifier.width(260.dp).padding(16.dp)) {
        RommValueRow(androidx.compose.ui.res.stringResource(R.string.stores_romm_filter_region), false, null, flagged = true) {}
        for (region in listOf("USA", "Europe", "Japan", "World", "England", "Korea", "Brazil", "Unlicensed")) {
            RommValueRow(region, region == "USA", com.droiddeck.launcher.stores.romm.RommRegions.flag(region), flagged = true) {}
        }
    }
}

/** The RomM store's browse bar with three platforms chosen, with words and with icons. */
@Composable
private fun RommBrowseBarPlatforms() = PreviewHost {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.remember { com.droiddeck.launcher.stores.romm.RommBrowseState.choose(ctx, samplePlatforms.take(3)) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { com.droiddeck.launcher.stores.romm.RommBrowseState.reset() } }
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        RommBrowseBar(icons = false)
        RommBrowseBar(icons = true)
    }
}

/**
 * The RomM store's platform menu with two platforms ticked, and under each name what the server says of the platform: all
 * of it, its size alone, and nothing. With [icons] each row leaves room for the platform's picture.
 */
@Composable
private fun RommPlatformMenu(icons: Boolean = false) = PreviewHost {
    androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
        ValueChip("PlayStation, Game Boy Advance", true) {}
        AnchoredListMenu(true, onDismiss = {}, count = samplePlatforms.size + 1, start = 2, minWidth = 160.dp) { index, first ->
            RommPlatformRow(index, samplePlatforms, samplePlatforms.subList(1, 3), icons = icons, first = first) {}
        }
    }
}

/** The saves and states RomM holds for a game, as its Sync tab lists them: a save in a slot, a state with its picture, one about to be deleted, and one a sign-in may not delete. */
@Composable
private fun RommAssetList() = PreviewHost {
    val shot = androidx.compose.runtime.remember {
        android.graphics.Bitmap.createBitmap(64, 40, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF2E6F95.toInt()) }.asImageBitmap()
    }
    fun asset(kind: String, id: String, name: String, slot: String, size: Long) =
        com.droiddeck.launcher.stores.romm.RommAsset(kind, id, name, "retroarch", slot, size, 0, "")
    Column(Modifier.padding(24.dp).width(420.dp)) {
        SectionLabel(androidx.compose.ui.res.stringResource(R.string.romm_assets))
        RommAssetRow(asset("saves", "1", "Sample Game.srm", "2", 32L shl 10), null, armed = false) {}
        RommAssetRow(asset("states", "2", "Sample Game.state1", "", 3L shl 20), shot, armed = false) {}
        RommAssetRow(asset("states", "3", "Sample Game.state.auto", "", 3L shl 20), shot, armed = true) {}
        RommAssetRow(asset("saves", "4", "Sample Game (web).srm", "", 8L shl 10), null, armed = false, enabled = false) {}
    }
}

/** A game's Sync tab where the server refused the sign-in: the list of saves says so, and the notes and collections are not offered. */
@Composable
private fun RommSyncRefused() = PreviewHost {
    val again = androidx.compose.ui.res.stringResource(R.string.romm_sync_no_access)
    Column(Modifier.padding(24.dp).width(420.dp)) {
        SectionLabel(androidx.compose.ui.res.stringResource(R.string.romm_assets))
        RommAssetsRefused()
        SectionLabel(androidx.compose.ui.res.stringResource(R.string.romm_fact_collections))
        MenuItem("Couch co-op", checked = true, enabled = false, detail = again) {}
        MenuItem("To try", checked = false, enabled = false) {}
        SectionLabel(androidx.compose.ui.res.stringResource(R.string.romm_notes))
        MenuItem("Stuck in the well", checked = false, enabled = false, detail = "The key is behind the waterfall.") {}
        MenuItem(androidx.compose.ui.res.stringResource(R.string.romm_note_add), checked = false, enabled = false, detail = again) {}
    }
}

/** The notes of a RomM game's Sync tab: one of the account's own that is public, opened with one press, and its Delete chosen once. */
@Composable
private fun RommNoteList() = PreviewHost {
    Column(Modifier.padding(24.dp).width(420.dp)) {
        SectionLabel(androidx.compose.ui.res.stringResource(R.string.romm_notes))
        MenuItem("Stuck in the well", checked = false, detail = "The key is behind the waterfall. · " + androidx.compose.ui.res.stringResource(R.string.romm_note_shared)) {}
        RommNoteActions(public = true, armed = true, edit = {}, share = {}, delete = {})
        MenuItem("Speedrun route", checked = false, enabled = false, detail = "Skip the second dungeon. · another player") {}
        MenuItem(androidx.compose.ui.res.stringResource(R.string.romm_note_add), checked = false) {}
    }
}

/** "More like this" on a RomM game's page: each game with the reason the server gave for it, a long one, and a game with none. */
@Composable
private fun RommSimilarGames() = PreviewHost {
    fun game(id: String, title: String) = com.droiddeck.launcher.stores.CatalogItem(
        com.droiddeck.launcher.stores.Store.ROMM, id, title, null, owned = true,
        extra = with(com.droiddeck.launcher.stores.romm.RommCatalog) { mapOf(PLATFORM to "snes", FILE to "$title.sfc", SINGLE to "1", RATING to "84.5") },
    )
    fun why(facet: String, value: String) = com.droiddeck.launcher.stores.romm.RommReason(facet, value)
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        RommSimilarShelf(
            listOf(game("1", "Sample Quest II"), game("2", "Other Quest"), game("3", "Sample Kart"), game("4", "Far Away"), game("5", "Unexplained")),
            mapOf("1" to why("franchise", "Sample Quest"), "2" to why("developer", "A Studio With A Rather Long Name"), "3" to why("igdb", "similar"), "4" to why("decade", "1990")),
            icons = false, onOpen = {},
        )
    }
}

/** The account's RetroAchievements line of the RomM profile strip, at the width the strip gives it beside the search and with room to spare. */
@Composable
private fun RommProgressLines() = PreviewHost {
    Column(Modifier.padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        Column(Modifier.width(220.dp)) { RommProgressLine(com.droiddeck.launcher.stores.romm.RommProgress(137, 2412, 13870)) }
        RommProgressLine(com.droiddeck.launcher.stores.romm.RommProgress(1, 3, 12))
    }
}

/** The size line of the RomM profile strip at the width the strip gives it beside the search and with room to spare: with saves and states, with too many to fit, and with none. */
@Composable
private fun RommSizeLines() = PreviewHost {
    val totals = listOf(
        com.droiddeck.launcher.stores.romm.RommTotals(12345, 48, 1_500_000_000_000L, 312, 45),
        com.droiddeck.launcher.stores.romm.RommTotals(12345, 48, 1_500_000_000_000L, 1, 0),
        com.droiddeck.launcher.stores.romm.RommTotals(12345, 48, 1_500_000_000_000L, 1_234_567, 2_345_678),
        com.droiddeck.launcher.stores.romm.RommTotals(12345, 48, 1_500_000_000_000L),
    )
    Column(Modifier.padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        for (held in totals) {
            Column(Modifier.width(220.dp)) { RommSizeLine(held) }
            RommSizeLine(held)
        }
    }
}

/**
 * The RomM profile strip at a folded phone's width and with room to spare, or with [largeFont], at an unfolded phone's
 * width with its font a step larger and at a wide pane too tight for one line: the buttons sit beside the lines only when
 * the lines fit there whole.
 */
@Composable
private fun RommProfileStrips(largeFont: Boolean = false) = PreviewHost {
    val accounts = com.droiddeck.launcher.stores.StoresState.accounts
    androidx.compose.runtime.remember { accounts[com.droiddeck.launcher.stores.Store.ROMM] = "jose" }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { accounts.remove(com.droiddeck.launcher.stores.Store.ROMM) } }
    val held = com.droiddeck.launcher.stores.romm.RommTotals(19335, 26, 5_000_000_000_000L)
    val earned = com.droiddeck.launcher.stores.romm.RommProgress(12, 240, 1310)
    val state = sampleState()
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val search: @Composable () -> Unit = { ModeHeader("", "", {}, placeholder = "Search RomM", inlineWhenStacked = true, bare = true) { DisplayButton() } }
    val strips = if (largeFont) listOf(650.dp to 1.15f, 560.dp to 1.3f) else listOf(332.dp to 1f, 700.dp to 1f)
    Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
        for ((width, fontScale) in strips) CompositionLocalProvider(
            LocalNarrowPane provides (width < NarrowPaneWidth),
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density, fontScale),
        ) {
            Box(Modifier.width(width)) {
                ProfileStrip(com.droiddeck.launcher.stores.Store.ROMM, 7, true, state, sampleActions, search = if (width < NarrowPaneWidth) null else search, held = held, earned = earned)
            }
        }
    }
}

private val sampleCollections = listOf(
    com.droiddeck.launcher.stores.romm.RommCollection(com.droiddeck.launcher.stores.romm.RommCollection.Kind.REGULAR, "1", "Favourites", 12, "5", favorite = true),
    com.droiddeck.launcher.stores.romm.RommCollection(com.droiddeck.launcher.stores.romm.RommCollection.Kind.REGULAR, "2", "Couch co-op", 7, "5"),
    com.droiddeck.launcher.stores.romm.RommCollection(com.droiddeck.launcher.stores.romm.RommCollection.Kind.REGULAR, "3", "To try", 0, "5"),
    com.droiddeck.launcher.stores.romm.RommCollection(com.droiddeck.launcher.stores.romm.RommCollection.Kind.SMART, "1", "Short games", 31, "5", about = "Under five hours"),
)

/** What the RomM store's browse bar adds for a chosen collection of the account's own: with words, with Delete chosen once, and with icons. */
@Composable
private fun RommCollectionChipRows() = PreviewHost {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        for ((icons, armed) in listOf(false to false, false to true, true to false)) ChipRow {
            ValueChip("Couch co-op", false) {}
            RommCollectionChips(icons, armed, rename = {}, delete = {})
        }
    }
}

/** The RomM store's collection menu: an empty collection of the account's own, and the row that makes a new one. */
@Composable
private fun RommCollectionMenu() = PreviewHost {
    androidx.compose.foundation.layout.Box(Modifier.padding(24.dp)) {
        ValueChip("Couch co-op", true) {}
        AnchoredListMenu(true, onDismiss = {}, count = sampleCollections.size + 2, start = 2, minWidth = 160.dp) { index, first ->
            RommCollectionRow(index, sampleCollections, sampleCollections[1], first, create = {}) {}
        }
    }
}

@DroidDeckPreviews @Composable private fun RommCollectionChipRowsPreview() = RommCollectionChipRows()
@DroidDeckPreviews @Composable private fun RommCollectionMenuPreview() = RommCollectionMenu()
@DroidDeckPreviews @Composable private fun RommNoteListPreview() = RommNoteList()
@DroidDeckPreviews @Composable private fun RommAssetListPreview() = RommAssetList()
@DroidDeckPreviews @Composable private fun RommProgressLinesPreview() = RommProgressLines()
@DroidDeckPreviews @Composable private fun RommSizeLinesPreview() = RommSizeLines()
@DroidDeckPreviews @Composable private fun RommProfileStripsPreview() = RommProfileStrips()
@DroidDeckPreviews @Composable private fun RommProfileStripsLargeFontPreview() = RommProfileStrips(largeFont = true)
@DroidDeckPreviews @Composable private fun RommSimilarGamesPreview() = RommSimilarGames()
@DroidDeckPreviews @Composable private fun RommSyncRefusedPreview() = RommSyncRefused()
@DroidDeckPreviews @Composable private fun RommBrowseBarPlatformsPreview() = RommBrowseBarPlatforms()
@DroidDeckPreviews @Composable private fun RommPlatformMenuPreview() = RommPlatformMenu()
@DroidDeckPreviews @Composable private fun RommPlatformMenuIconsPreview() = RommPlatformMenu(icons = true)
@DroidDeckPreviews @Composable private fun BrowseMenuShortPreview() = BrowseMenu(8)
@DroidDeckPreviews @Composable private fun BrowseMenuLongPreview() = BrowseMenu(300)

/** Controller settings as the launcher opens them: profiles, what they are used for, and touch control size. */
@Composable
private fun ControllerSettings() = PreviewHost { InputSettingsPage(onBack = {}) }

/** Buttons and sticks: the controller drawing with A picked, and what it does. */
@Composable
private fun ControllerButtons() = PreviewHost {
    val context = androidx.compose.ui.platform.LocalContext.current
    val library = androidx.compose.runtime.remember { com.droiddeck.launcher.input.InputLibraries.read(context) }
    InputButtonsPane(library.profile(com.droiddeck.launcher.input.InputProfile.GAME).binding(com.droiddeck.launcher.input.InputRole.PHYSICAL),
        profileLabel(context, library.profile(com.droiddeck.launcher.input.InputProfile.GAME)), null, {}, {})
}

/** The on-screen layout editor with the D-pad's down arm picked, its panel docked away from it. */
@Composable
private fun LayoutEditorSelected() = PreviewHost {
    val context = androidx.compose.ui.platform.LocalContext.current
    val library = androidx.compose.runtime.remember { com.droiddeck.launcher.input.InputLibraries.read(context) }
    val game = library.profile(com.droiddeck.launcher.input.InputProfile.GAME)
    InputSurfaceDialog(game.id, {}, {}, role = com.droiddeck.launcher.input.InputRole.PRIMARY,
        layoutId = game.parts.getValue(com.droiddeck.launcher.input.InputRole.PRIMARY).layout,
        bindingsId = game.binding(com.droiddeck.launcher.input.InputRole.PRIMARY), initialSelection = "legacy:down")
}

@DroidDeckPreviews @Composable private fun LayoutEditorSelectedPreview() = LayoutEditorSelected()
@DroidDeckPreviews @Composable private fun ControllerSettingsPreview() = ControllerSettings()
@DroidDeckPreviews @Composable private fun ControllerButtonsPreview() = ControllerButtons()
@Composable private fun FrozenTab() = PreviewHost { FrontEndScreen(sampleState(navigate = "frozen", frozen = samplePicture()), sampleActions) }
@Composable private fun FrostMoment(lift: Float, frost: Float, shatter: Float = 0f) = PreviewHost { FrostStill(samplePicture(), lift = lift, frost = frost, shatter = shatter) }

@DroidDeckPreviews @Composable private fun FrozenTabPreview() = FrozenTab()
@DroidDeckPreviews @Composable private fun FrostGrowingPreview() = FrostMoment(1f, 0.5f)
@DroidDeckPreviews @Composable private fun FrostFrozenPreview() = FrostMoment(1f, 1f)
@DroidDeckPreviews @Composable private fun FrostBreakingPreview() = FrostMoment(0.5f, 0.62f, 0.45f)

/** The Library and Stores tabs read store accounts, which load on a background thread. */
private val storesLoaded = { com.droiddeck.launcher.stores.StoresState.accountsLoaded }

/** Every preview above, for the render test. Add a case when adding a preview. */
internal val previewCases: List<PreviewCase> = portsPreviewCases + listOf(
    PreviewCase("steam-tab") { Launcher("steam") },
    PreviewCase("library", storesLoaded) { Launcher("games") },
    PreviewCase("library-empty", storesLoaded) { Launcher("games", games = emptyList()) },
    PreviewCase("stores", storesLoaded) { Launcher("stores") },
    PreviewCase("downloads") { Launcher("downloads") },
    PreviewCase("settings") { Launcher("setup") },
    PreviewCase("runtime-missing") { Launcher("setup", ready = false) },
    PreviewCase("settings-folded") { LauncherFolded("setup") },
    PreviewCase("frosted-steam-tab") { FrostedLauncher("steam") },
    PreviewCase("frosted-library", storesLoaded) { FrostedLauncher("games") },
    PreviewCase("frosted-settings-cards") { FrostedLauncher("setup", cards = true) },
    PreviewCase("frosted-settings-clearest") { FrostedLauncher("setup", transparency = FROST_MAX, cards = true, cardTransparency = FROST_MAX) },
    PreviewCase("frosted-step-out") { FrostedStepOut() },
    PreviewCase("session-menu-controller") { SessionMenu(SessionDrawerPage.CONTROLLER) },
    PreviewCase("session-menu-display") { SessionMenu(SessionDrawerPage.DISPLAY) },
    PreviewCase("session-menu-hud") { SessionMenu(SessionDrawerPage.HUD) },
    PreviewCase("session-menu-session") { SessionMenu(SessionDrawerPage.SESSION) },
    PreviewCase("session-menu-save-state") { SessionMenu(SessionDrawerPage.SESSION, saveStates = true) },
    PreviewCase("session-menu-desktop") { SessionMenu(SessionDrawerPage.CONTROLLER, steam = false, desktop = true) },
    PreviewCase("session-menu-docked") { DockedMenu(SessionDrawerPage.CONTROLLER) },
    PreviewCase("session-menu-docked-display") { DockedMenu(SessionDrawerPage.DISPLAY) },
    PreviewCase("bottom-panel-bar") { BottomPanelBar() },
    PreviewCase("romm-game-nothing-plays") { RommGameRow("switch", "Sample Game.nsp", "cd".repeat(20)) },
    PreviewCase("romm-game-facts") { RommGameFactRows() },
    PreviewCase("romm-sort-menu") { RommSortMenu() },
    PreviewCase("romm-browse-installed") { RommBrowseBarInstalled() },
    PreviewCase("romm-browse-server-filters") { RommBrowseBarServerFilters() },
    PreviewCase("romm-region-menu") { RommRegionMenu() },
    PreviewCase("romm-browse-platforms") { RommBrowseBarPlatforms() },
    PreviewCase("romm-platform-menu") { RommPlatformMenu() },
    PreviewCase("romm-platform-menu-icons") { RommPlatformMenu(icons = true) },
    PreviewCase("romm-sync-assets") { RommAssetList() },
    PreviewCase("romm-progress") { RommProgressLines() },
    PreviewCase("romm-server-size") { RommSizeLines() },
    PreviewCase("romm-profile") { RommProfileStrips() },
    PreviewCase("romm-profile-large-font") { RommProfileStrips(largeFont = true) },
    PreviewCase("romm-similar") { RommSimilarGames() },
    PreviewCase("romm-sync-refused") { RommSyncRefused() },
    PreviewCase("romm-sync-notes") { RommNoteList() },
    PreviewCase("romm-collection-chips") { RommCollectionChipRows() },
    PreviewCase("romm-collection-menu") { RommCollectionMenu() },
    PreviewCase("romm-game-extra-files") { RommGameExtraFiles() },
    PreviewCase("romm-extra-files-menu") { RommExtraFilesMenu() },
    PreviewCase("romm-game-files") { RommGameOwnFiles() },
    PreviewCase("romm-game-files-menu") { RommGameFilesMenu() },
    PreviewCase("romm-installed-game-files-menu") { RommInstalledGameFilesMenu() },
    PreviewCase("romm-version-menu") { RommVersionMenu() },
    PreviewCase("romm-installed-extra-files") { RommInstalledExtraFilesRow() },
    PreviewCase("romm-installed-extra-files-menu") { RommInstalledExtraFilesMenu() },
    PreviewCase("emulator-settings") { EmulatorSettings() },
    PreviewCase("emulator-setup") { EmulatorSetup() },
    PreviewCase("emulator-setup-switch") { EmulatorSetupSwitch() },
    PreviewCase("emulator-system-ds") { EmulatorSystemDs() },
    PreviewCase("check-rows-narrow") { CheckRowsNarrow() },
    PreviewCase("system-rows-chooser") { SystemRowsChooser() },
    PreviewCase("icon-buttons") { IconButtons() },
    PreviewCase("game-actions-narrow") { GameActionsNarrow() },
    PreviewCase("screen-arrange") { ScreenArrange() },
    PreviewCase("rom-launch-ds") { RomLaunchDs() },
    PreviewCase("browse-menu-short") { BrowseMenu(8) },
    PreviewCase("browse-menu-long") { BrowseMenu(300) },
    PreviewCase("controller-settings") { ControllerSettings() },
    PreviewCase("controller-buttons") { ControllerButtons() },
    PreviewCase("layout-editor-selected") { LayoutEditorSelected() },
    PreviewCase("frozen-tab") { FrozenTab() },
    PreviewCase("frost-growing") { FrostMoment(1f, 0.5f) },
    PreviewCase("frost-frozen") { FrostMoment(1f, 1f) },
    PreviewCase("frost-breaking") { FrostMoment(0.5f, 0.62f, 0.45f) },
    PreviewCase("performance") { Performance() },
) + powerPreviewCases

/** A stand-in for a game's picture: sky, hills and a sun. */
private fun samplePicture(): androidx.compose.ui.graphics.ImageBitmap {
    val bitmap = android.graphics.Bitmap.createBitmap(960, 540, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    paint.shader = android.graphics.LinearGradient(0f, 0f, 0f, 540f, 0xFF2E6BD6.toInt(), 0xFFF2A65A.toInt(), android.graphics.Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, 960f, 540f, paint)
    paint.shader = null
    paint.color = 0xFFFFE08A.toInt()
    canvas.drawCircle(700f, 190f, 70f, paint)
    paint.color = 0xFF2F8F4E.toInt()
    canvas.drawOval(-200f, 360f, 620f, 760f, paint)
    paint.color = 0xFF1F6B3A.toInt()
    canvas.drawOval(380f, 400f, 1200f, 800f, paint)
    paint.color = 0xFFE03A3A.toInt()
    canvas.drawRect(430f, 300f, 500f, 400f, paint)
    return bitmap.asImageBitmap()
}
