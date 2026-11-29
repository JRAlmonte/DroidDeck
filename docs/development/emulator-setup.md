# Emulator setup

Everything about emulators is on one page, **Set up emulators** (`EmulatorSetupPage`): per system, what plays it,
whether that is installed, what is still missing, and the system's own controller and screen settings. It opens from
**Emulators** on the RomM store's server card, from Settings › Emulators (`droiddeck://settings/emulators`, which shows
only how many systems are ready and the button), from the Desktop page and from a RomM game nothing plays.

## What plays a system

Three kinds of emulator can own a ROM folder, and `Library.romSystems()` lists them in this order:

1. **DroidDeck's own packages**: the table `Library.specs` (RPCS3, ARMSX2, Dolphin, DuckStation, melonDS, Cemu,
   PPSSPP). Installed means the package marker exists (`DesktopCatalog.installed`).
2. **RetroArch cores**: `RetroArchCores.systems`, one default core per system (see `retroarch-cores.md`).
3. **Linked apps**: an emulator the user installed as a Flatpak (the Linux store) or an AppImage.
   `EmulatorProfiles` is the table of those DroidDeck knows by name:

| Emulator | System | Folders | Flathub id | Arguments before the ROM |
|---|---|---|---|---|
| Ryujinx (Ryubing) | Switch | `switch` | `io.github.ryubing.Ryujinx` | `--fullscreen` |
| Eden, Citron, Sudachi, Suyu, yuzu | Switch | `switch` | `dev.eden_emu.eden` | `-f -g` |
| Azahar | 3DS | `3ds`, `n3ds`, `new-nintendo-3ds` | `org.azahar_emu.Azahar` | none |
| Flycast | Dreamcast | `dreamcast`, `dc` | `org.flycast.Flycast` | none |
| Rosalie's Mupen GUI | N64 | `n64` | `com.github.Rosalie241.RMG` | `--nogui -q` |
| simple64 | N64 | `n64` | `io.github.simple64.simple64` | `--nogui` |
| xemu | Xbox | `xbox` | `app.xemu.xemu` | `-dvd_path` |
| RPCS3 | PS3 | `ps3` | `net.rpcs3.RPCS3` | `--no-gui` |

A linked app comes before a DroidDeck package for the same system that is not installed (`Library.packageInstalled`,
from the package markers read when `Library.emulators` last listed them; before that every package counts as installed),
so a Flatpak RPCS3 plays `ps3` while the RPCS3 package is missing, and an installed game recorded for the missing package
moves to it (`RommPlatforms.runner`). The Set up page chooses the same way. RetroArch cores keep their place: only a
linked app moves ahead.

The arguments are the ones ES-DE's Linux system list uses, and Ryujinx's `--fullscreen` is from its
`CommandLineState`. The file types are that list's, without archives and launcher files. RPCS3's profile has the id
`rpcs3-app` (`EmulatorProfiles.RPCS3`), since `rpcs3` is DroidDeck's own AppImage package, which stays first for `ps3`
while it is installed, until the user picks the other; it gets `--no-gui` like the package does, and its folder games
(`PS3_GAME`) and their icons are found the same way. `droiddeck-pad-defaults` sets up the Flatpak's settings folder
(`~/.var/app/net.rpcs3.RPCS3/config/rpcs3`) as it does the package's, once the Flatpak is installed: Player 1 on the
controller, the shader mode, the resolution for the chip and `vfs.yml`'s `/games/` as the `ps3` folder.

`EmulatorLinks.refresh` matches `UserApps.list` (imported AppImages and every installed Flatpak) against the
table by Flatpak id or app name, on the library scan and whenever the list of installed apps changes. A match
becomes an `EmulatorLinks.Link`, and from there the rest follows without special cases: `Library.emulators`
lists the link as an emulator with the games of its folders, `Library.launchRom` starts
`droiddeck-flatpak-run <id> <arguments> <rom>` (or `droiddeck-appimage-run <dir> ...`), and
`RommPlatforms.target` makes the platform installable and playable in the RomM store. A Flatpak link gets
`filesystems=/root/ROMs;` in `~/.local/share/flatpak/overrides/<id>`, so its sandbox can read the game.

A link can be turned off (**Don't use**), and any other installed app can be assigned to a system by hand
(**Use another app as an emulator**): it then gets the system's known file types and the game's path as its
only argument. Both are kept in the `emulators` preferences, which "Reset all settings" clears.

## Picking the emulator for a system

Where more than one emulator can play a system, its row has a chooser. The pick is stored per ROM folder
(`choice:<folder>` holds an emulator id, or `retroarch:<core>` for a core) and `Library.romSystems()` puts the
picked emulator first for that folder, which is all `RommPlatforms`, `RomScope` and the scan look at. A folder's
games are listed under the emulator that owns it only. A RomM game follows the pick too: `RommPlatforms.runner`
prefers it over the emulator recorded when the game was installed, and re-resolves a game whose emulator is
gone.

One game can have an emulator of its own. Its page (the ROM's page on the Desktop side, the Launch tab of a RomM
game) has **Emulator for this game** whenever more than one installed emulator or core takes its file. The pick
is stored by the game's path below the ROMs folder (`game:<path>`) and `Library.gamePick` reads it: the scan
lists the game under the picked emulator, `RetroArchCores.forGuestPath` uses a picked core, and
`RommPlatforms.runner` puts it before everything else. A pick whose emulator is gone or does not take the file
is ignored.

Second cores (`RetroArchCores.alternatives`) are the ones the Emulators package installs and no system uses by
default: `bsnes_mercury_performance` (SNES), `sameboy` (Game Boy, Game Boy Color), `desmume` (DS) and
`mednafen_psx` (PS1, which needs `scph5501.bin`, `scph5500.bin` or `scph5502.bin`). One is offered once its file
is on disk.

## A system's own page

**Controls & screen** on a system's row opens that system's page (`SystemSettingsPage`): the emulator in use, with the
chooser when more than one can play it, the controller profile (`InputQuickSettings`), and the emulator's own settings
DroidDeck can set (`RomSettingsGroup`, the table `RomControls.Setting`). All of them are kept under the system's key
(`RomScope.system`, `system:<first folder>`), which a game's own choice on its page comes before. The same groups show on
an installed RomM game's Launch tab (`RomScopeSettings`), under one **Applies to** choice of this game or its system: every
row below sets the scope chosen there, once. It starts on the first of the two that has anything of its own. With this game
chosen, a setting the game leaves unset shows what it inherits from the system, as "Inherit (…)".

The screen settings, written into the emulator's own file by `droiddeck-pad-defaults` before the game starts and put
back at the next start that asks for none (as the controller ones are):

| System | Emulator | Setting | Where | Values |
|---|---|---|---|---|
| DS | melonDS | Screen layout, sizes, swap | `melonDS.toml`, `[Instance0.Window0]` `ScreenLayout`, `ScreenSizing`, `ScreenSwap` | natural, top above bottom, side by side, hybrid (0 to 3); even, bigger top, bigger bottom, top only, bottom only (0, 1, 2, 4, 5); swap |
| 3DS | Azahar | Screen layout, swap, arranged screens | `azahar-emu/qt-config.ini` (native or Flatpak), `[Layout]` `layout_option`, `swap_screen`, each with its `\default` | top above bottom, one screen, large top, side by side, hybrid, arranged by you (0, 1, 2, 3, 5, 6); swap; `custom_top_*`, `custom_bottom_*`, `[UI] fullscreen` |
| PS1 | DuckStation | Aspect ratio | `settings.ini`, `[Display]` `AspectRatio` | 4:3, 16:9; back to `Auto (Game Native)` |
| RetroArch systems | RetroArch | Integer scaling | `retroarch.cfg`, `video_scale_integer` | on, off |

**Arrange screens** (Azahar only) opens `ScreenArrangeDialog`: the two 3DS screens over the faded on-screen buttons of
the profile the scope starts with, moved by dragging, resized from the corner, each kept in its own shape (5:3 and 4:3),
and started from side by side, top above bottom or a large top screen. With a controller the D-pad moves the picked screen,
L1 and R1 resize it and Y picks the other. Saving stores `ScreenRects` (`3dsScreens.<scope>`: the display's width and height
in pixels, then each screen's x, y, width and height) and sets the scope's layout to **Arranged by you** (`6`). Before the
game starts `droiddeck-pad-defaults` fits that into `DD_WIDTH` x `DD_HEIGHT` keeping its shape and writes Azahar's
`layout_option=6`, `custom_top_*` and `custom_bottom_*` (window pixels, read by `CustomFrameLayout` in
`core/frontend/framebuffer_layout.cpp`), and `[UI] fullscreen=true`, so the window is the size the rectangles were fitted
to. All of them go back at the next start that asks for none. A layout of `6` without saved screens writes nothing.

**On-screen buttons** on a system's page and a game's Launch tab opens the touch layout editor (`InputSurfaceDialog`) on
the profile that scope starts with, and **Button mapping** opens the controller page (`InputSettingsPage` with an
`InputSettingsStart`) on that profile's physical controls, through `ControllerActions.onMappingFor`; backing out of it
returns to the game or system. When that profile is shared with the game mode or another scope, or its touch layout or
button actions with another profile, it is first copied for the scope (`InputLibrary.ownScopedProfile`, named
"<system or game> controls"), so a change never reaches another game or the defaults. A copy closed without a change is
removed again with its own layouts and bindings (`discardScopedProfile`).

The values are those of melonDS's `ScreenLayout.h` and `Config.cpp`, Azahar's `LayoutOption` (`common/settings.h`, the
desktop numbering, where 4 is separate windows) and `QtConfig::ReadLayoutValues`, and DuckStation's `settings.cpp`.
Azahar is set only once it has written its own `qt-config.ini`, after its first start. A system whose emulator has none
of these says so on its page. Putting the DS bottom screen on a second display is not done here: melonDS draws both
screens in one window. melonDS has no free placement of its screens (only the layouts and sizes above), so DS screens
cannot be arranged by hand.

## Inventory

`EmulatorInventory.build` is a pure function of the installed packages, the runtime folder, the ROMs folder,
the game counts, the RomM server's platforms and the links and picks. It returns:

- one row per system: everything a package, a core or a profile covers, plus each folder in the ROMs folder and
  each platform the server holds that nothing covers. A row has the emulators that could play it, the one in
  use, the games on the device and on the server, and a state: `READY`, `NOT_INSTALLED` (package missing),
  `CORE_MISSING` (the `.so` is not in `/usr/lib/aarch64-linux-gnu/libretro`), `NEEDS_FILES` or `NOTHING`;
- one row per core: those the tables use, present or not, then any other core found on disk, named from its
  `.info` file.

`NEEDS_FILES` covers a RetroArch BIOS (`RetroArchCores.firmware`) and what a profile lists in `needs`. Ryujinx
needs `prod.keys` in its `system` folder and installed firmware. Eden and its forks need `prod.keys` in `keys`
of their data folder (`~/.local/share/eden`, the Flatpak's `~/.var/app/dev.eden_emu.eden/data/eden`, or the fork's
own name), which is where Eden's `GetEdenPath(KeysDir)` points. Both need firmware: Ryujinx in
`bis/system/Contents/registered` of its settings folder, Eden in `nand/system/Contents/registered` of its data folder.
Without a firmware zip in the BIOS folder that row opens the emulator to install it from there.

`EmulatorFiles.place` puts the keys there by itself: `prod.keys` and `title.keys` from `ROMs/switch/bios` (where
the user's RomM server's BIOS files go) into Ryujinx and every linked Eden fork, and Cemu's `keys.txt` from
`ROMs/wiiu/bios` into `~/.local/share/Cemu`, each when it is missing or not the same file (MD5). It runs after
every BIOS fetch from RomM, by hand or not, and before every game of those emulators starts, from RomM or not
(`RommSync.beforeLaunch`, inside its wait). `title.keys` alone is not placed. The copy button stays for keys put
in the BIOS folder by hand while no game has started. Such a row says the file is in the BIOS folder and goes in place when a game
starts (`emu_need_supplied`); one whose files are still only on the RomM server says they come when a game is installed
or started (`emu_need_on_server`) and offers **Get BIOS files** before "Open <emulator>".

Firmware is unpacked the same way from the first `.zip` in the BIOS folder that holds an NCA (one with "firmware" in
its name first), only while the emulator's firmware folder is empty or missing, so firmware installed from inside the
emulator is never replaced. Both emulators' own "install from ZIP" only place files: Ryubing's
`ContentManager.InstallFromZip` writes each entry named `<id>.nca` or `<id>.nca/00` as `registered/<id>.nca/00`
(dropping `.cnmt`) and `LoadEntries` reads that folder at start; Eden's `InstallFirmware` copies each `<id>.nca` as it
is into `registered` and rescans, and its `RegisteredCache` takes both forms. DroidDeck does the same, into a hidden
folder beside `registered` that takes its place once whole. Entries whose name is not a 32-digit NCA id are skipped. A linked RPCS3 needs its firmware, found by
`dev_flash/vsh/etc/version.txt` (what RPCS3's `utils::get_firmware_version` reads), installed from inside RPCS3 too.

A system nothing plays offers **Get <emulator>**, which opens that emulator's page in the Linux store. Nothing
is installed without the user doing it there.

## Where the games are

DroidDeck starts a game by handing the emulator its path, so no emulator has to be told where the ROMs are for
that. An emulator's own game list is another matter: `droiddeck-pad-defaults` points DuckStation, ARMSX2, Dolphin
and the others at their system folder, and does the same for Ryujinx by putting `/root/ROMs/switch` in an empty
`game_dirs`, once (marker `.droiddeck-games`). The emulators from the Linux store get theirs from the tuning below.

## Paths and settings for the device

`droiddeck-pad-defaults` also writes, one time per settings file (marker `.droiddeck-tuned-<emulator>` beside it), each
emulator's game folder, BIOS folder, Vulkan and a rendering resolution picked for the chip. A value is written only where
the file has none or the emulator's own default, so what the user set in the emulator stays. Native files are changed
where their folder exists; a Flatpak's are written under `~/.var/app/<id>` once the app is installed, before its first
start. The chip comes from `DD_SOC_NAME` (`SocNames.plainName`), sorted by its model in `SOC_TIERS`: high is the
Snapdragon 8 Gen 3 and the 8 Elite family, mid the 8 Gen 1 to 8 Gen 2, the 8s parts, the 7+ Gen 3, the G3 Gen 3 and the
Q-7790, and low everything else, unknown chips included.

| Emulator | Paths | Renderer and resolution (high / mid / low) | Keys |
|---|---|---|---|
| DuckStation | already set at first start | 4x / 3x / 2x | `[GPU] ResolutionScale` |
| ARMSX2 | already set at first start | 2x / 1x / 1x | `[EmuCore/GS] upscale_multiplier` |
| Dolphin | already set at first start | 2x / 1x / 1x, shaders asynchronous with ubershaders / skipping drawing | `GFX.ini [Settings] InternalResolution`, `ShaderCompilationMode` 2 / 3 |
| PPSSPP | `ROMs/psp` as the browser's folder | Vulkan, 4x / 3x / 2x | `[General] CurrentDirectory`, `[Graphics] GraphicsBackend = 3 (VULKAN)`, `InternalResolution` |
| Azahar | `ROMs/3ds`, after its own INSTALLED and SYSTEM entries | Vulkan, asynchronous shaders, 3x / 2x / 1x | `[UI] Paths\gamedirs\N\…`, `[Renderer] graphics_api = 2`, `async_shader_compilation`, `resolution_factor` |
| Eden | `ROMs/switch`, after SDMC, UserNAND and SysNAND | asynchronous shaders, 1x / 1x / 0.75x | `[UI] Paths\gamedirs\N\…`, `[Renderer] use_asynchronous_shaders`, `resolution_setup` 3 / 3 / 2, each with `\default=false` |
| Citron, Sudachi, Suyu, yuzu | as Eden, only once they wrote their own `qt-config.ini` | as Eden | as Eden |
| Flycast | `ROMs/dreamcast`, its BIOS folder | Vulkan, 1440 / 960 / 720 lines | `[config] Dreamcast.ContentPath`, `Dreamcast.BiosPath`, `pvr.rend = 4`, `rend.Resolution` |
| RMG | `ROMs/n64` | (its video plugin's own) | `[Rosalie's Mupen GUI RomBrowser] Directory`, `Recursive` |
| xemu | `ROMs/xbox`, and the MCPX boot ROM, flash and hard disk image found in its BIOS folder | Vulkan, 2x / 1x / 1x | `[general] games_dir`, `show_welcome`, `[sys.files] bootrom_path`, `flashrom_path`, `hdd_path`, `[display] renderer`, `[display.quality] surface_scale` |
| RPCS3 | `ROMs/ps3` as `/games/` in a new `vfs.yml` | 150% / 100% / 100% | `config.yml Video: Resolution Scale` |

The keys were read off each emulator's source (PPSSPP `Core/Config.cpp`, DuckStation `src/core/settings.cpp`, PCSX2
`Pcsx2Config.cpp`, Dolphin `GraphicsSettings.cpp` and `VideoConfig.h`, Azahar `citra_qt/configuration/config.cpp` and
`common/settings.h`, Eden `qt_common/config/qt_config.cpp` and `common/settings.h`, Flycast `option.cpp`, RMG
`RMG-Core/Settings.cpp`, xemu `config_spec.yml`, RPCS3 `system_config.h` and `vfs_config.h`). Azahar and Eden list
their own entries only while the game list is empty, so those are written with the folder. Eden resets a setting
without its `\default=false` line. Ryujinx's `Config.json` is changed only once Ryujinx wrote a whole one (a missing
field loads as zero), and its resolution is left at 1x. melonDS keeps its software renderer: its OpenGL one is the
only one that scales, and was not tried here. Cemu has no resolution setting of its own (graphic packs set it).

## Screen

A game of a one-screen system runs on an X screen and output of its picture's shape, 1080 lines tall
(`SessionDisplay.gameSize`, by the `system:` scope `RomScope` gives the game): 16:9 for Switch, PS3, Wii U and PSP,
4:3 for PS1, PS2, GameCube/Wii, N64, Dreamcast, Xbox and the 8- and 16-bit consoles, 3:2 for the GBA, 10:9 for the
Game Boy, Game Boy Color and Game Gear, 14:9 for the WonderSwan and 12:7 for the Virtual Boy. The DS, the 3DS and any
system not listed keep the session's own output. A resolution chosen in the session settings still wins, for the output
and, for a game with its own resolution, the X screen.

The session's Picture position (session settings) then places that picture in the window,
which is what makes "top" work: with an output the panel's size, gamescope centred the game inside it and the setting
had nothing to move. On an unfolded Honor PNM-N49 (2172x2352, portrait) a Switch game is 2172x1222 at the top, leaving
the rest of the screen to the on-screen controls; folded (2420x1080, landscape) it is 1920x1080.

The X screen's shape matters because the emulator draws into a window the X screen's size, and the X screen keeps its
first shape when the phone folds or unfolds: a Switch game started unfolded on a 2172x2352 X screen was a 997x560 box
once folded.

On a narrow screen (smallest width under `SessionDisplay.UNFOLDED_MIN_DP`, a folded phone) such a session is landscape
whatever the orientation setting says; a portrait one showed a Switch game as a band across a 720x1280 screen. An
unfolded inner screen keeps the setting: it is nearly square, Android letterboxes a landscape request there instead of
rotating (`letterboxReason=FIXED_ORIENTATION`), and the picture is as wide in portrait. The setting itself is left as it
was, for every other session.

## Controller

`droiddeck-pad-defaults` binds Player 1 in the yuzu family's `qt-config.ini` as before, and now in Ryujinx's
`Config.json` (native and Flatpak): when Player 1 is still the stock keyboard it becomes the virtual pad. Ryujinx
names a pad by SDL's GUID with the CRC-16 of the device name zeroed (`0-00000003-045e-0000-8e02-000010010000` for
the session's Xbox 360 pad), so the id is worked out from the bus, vendor, product and version of the pad in
`/sys/class/input` and follows it if they change; a controller the user set up is left alone. The session's pad
appears on the first input, after the script has run, so with no pad listed yet Player 1 gets the id that pad will
have. An id that kept the CRC (written before this was found) matched nothing: Ryujinx found no controller and the
game opened its Controller Applet. It is replaced like any id the script wrote.

On a kernel with a 39-bit address space (Android's usual, read from the top of `/proc/self/maps`), Ryujinx's
"Host mapped" memory modes become "Software page table": host mapping reserves more address space than such a
process has, and every game stopped in `LoadNsos` with "Cannot allocate memory".

## Limits

- RomM save sync covers every linked emulator but xemu, whose saves are inside its disk image (see the RomM store doc).
- Launching a linked emulator and the Flatpak permission are covered by unit tests of the arguments and files
  written, and have not been run on a device. The Ryujinx pad id was proven on a phone (Ikaruga took a uinput pad).
- An app assigned by hand gets no arguments but the game's path.
- The screen settings and the tuning are covered by `tools/tests/test_pad_defaults_screen.py` and
  `test_pad_defaults_tuning.py` on the files written; no emulator was started with them here, so how each tier plays
  is still to be seen on a device.

## Tests

`EmulatorLinksTest`, `EmulatorInventoryTest`, `EmulatorFilesTest` (keys and firmware put where each emulator reads them), `LibraryRomScanTest`, `RetroArchCoresTest`, `RommPlatformsTest`,
`RomControlsTest`, `ScreenRectsTest`, `InputLibraryTest`, `SettingsMapTest`, `PreviewRenderTest` (`emulator-settings`, `emulator-setup`, `emulator-setup-switch`,
`emulator-system-ds`, `screen-arrange`),
`tools/tests/test_pad_defaults_ryujinx.py`, `test_pad_defaults_screen.py` and `test_pad_defaults_tuning.py`.
