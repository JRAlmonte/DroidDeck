# Emulators

Emulators are on the launcher's own screens: the Desktop page's row, each emulator's page (`emu:`), a game's page (`rom:`)
and an app's page (`user:`). There is no setup page or Settings section of their own. The extra rows are in
`ui/EmulatorRows.kt` and `ui/RomSettingsRows.kt`.

## What plays a system

`Library.emulators` walks the top-level folders of the ROMs folder once. For each folder it lists the runners that can
play that system (`Library.runners`), in this order:

1. DroidDeck's own packages (`Library.specs`), when installed.
2. RetroArch with the system's core (`RetroArchCores.systems`, see `retroarch-cores.md`).
3. Apps that play the system (below).
4. RetroArch's second cores (`RetroArchCores.alternatives`).

Every emulator with a runner lists the folder's games of its file types, so a game shows on the page of each emulator
that can play it and launches in the one it was opened from. Nothing picks one emulator over another. Only RetroArch
can have two runners for a system: its page's **Cores** group picks the core (`RomPrefs` setting `emulator` at
`system:<key>`, value `retroarch:<core>`), else the first. While none of a folder's runners is installed, its games
stay with DroidDeck's own emulator for the system.

## Apps as emulators

An installed AppImage or Flatpak plays a system when its `plays` file (beside the app's `meta`, written by
`UserApps.setPlays`) names one, or, without that file, when `EmulatorCatalog` knows it by Flatpak id or name. `plays`
set to `none` turns a known one off. The app's page has **Plays games of** for both.

| Catalog id | System | Folders | Flathub id | Arguments before the ROM |
|---|---|---|---|---|
| `ryujinx` | Switch | `switch` | `io.github.ryubing.Ryujinx` | `--fullscreen` |
| `eden` (also Citron, Sudachi, Suyu, yuzu) | Switch | `switch` | `dev.eden_emu.eden` | `-f -g` |
| `azahar` | 3DS | `3ds`, `n3ds`, `new-nintendo-3ds` | `org.azahar_emu.Azahar` | none |
| `flycast` | Dreamcast | `dreamcast`, `dc` | `org.flycast.Flycast` | none |
| `rmg` | N64 | `n64` | `com.github.Rosalie241.RMG` | `--nogui -q` |
| `simple64` (no Get card: end-of-life on Flathub) | N64 | `n64` | `io.github.simple64.simple64` | `--nogui` |
| `rpcs3-flatpak` | PS3 | `ps3` | `net.rpcs3.RPCS3` | `--no-gui` |
| `xemu` | Xbox | `xbox` | `app.xemu.xemu` | `-dvd_path` |

The arguments are those of ES-DE's Linux system list. Such an app shows as an emulator card (id `app-<key>`) and leaves
the apps list. A catalog entry that is not installed is a Get card (`flathub-<id>`); Get installs it through
`UserAppsState`, as the Store does. `droiddeck-flatpak-run` adds `--filesystem=/root/ROMs` when an argument is under
`/root/ROMs/`, so the sandbox can read the game.

## Keys, firmware and BIOS

Before every Run launch, and every 30 seconds while the desktop runs, `droiddeck-pad-defaults` copies files from the
system's `bios` or `firmware` folder (in any capitals):

- `prod.keys` and `title.keys` from `ROMs/switch/bios` into Ryujinx's `system` and each Eden fork's `keys` (native and
  Flatpak).
- The first firmware zip holding an NCA (names with "firmware" first) into an empty firmware folder: Ryujinx's
  `bis/system/Contents/registered` as `<id>.nca/00` without `.cnmt` (Ryubing `ContentManager.InstallFromZip`), Eden's
  `nand/system/Contents/registered` as each `<id>.nca` (Eden `InstallFirmware`). It unpacks beside the target and is
  renamed into place once whole. Firmware installed from inside the emulator is never replaced. A Run launch unpacks
  it only when that emulator is the program being started.
- `keys.txt` from `ROMs/wiiu/bios` into `~/.local/share/Cemu`.
- The Sega CD, PC Engine CD, PS1, Saturn and Atari 5200 BIOS and the Neo Geo's `neogeo.zip` into RetroArch's system
  folder (`RETROARCH_BIOS`; a Saturn BIOS is known by its MD5 under any name).
- xemu's flash ROM, MCPX boot ROM and hard disk are not copied: `xemu.toml` is pointed at them in `ROMs/xbox/bios`.
- `PS3UPDAT.PUP` from `ROMs/ps3/bios` into DroidDeck's RPCS3 while it has no firmware, with RPCS3's own
  `--headless --installfw` (about 15 seconds). A Run launch does this only when RPCS3 is the program being started
  (`--launch`), so no other game waits for it. A file RPCS3 refused is not tried again until it changes; an install
  that did not finish (10 minutes, after which RPCS3 and its children are stopped) is tried at the next launch.

A file is copied when the emulator has none, and again when the BIOS folder's file changes. One the emulator already
had, or one changed in the emulator's folder since, is kept (`put_file`; what was copied is recorded under
`~/.cache/droiddeck-bios-sources`). The ROMs folder is shared storage, so a key or BIOS file over 64 MB is not copied
and a firmware zip is unpacked only up to 1024 files and 2 GB; one file that cannot be read or copied does not stop
the others. A name xemu's settings cannot hold on one line is passed over, and the rest are written escaped.

An emulator's page lists what it needs (`EmulatorFiles`): in the emulator, found in the BIOS folder, or where to put it.
DuckStation and ARMSX2 read their BIOS straight from `ROMs/psx/bios` and `ROMs/ps2/bios` and count any file of a BIOS's
size; FBNeo looks for `neogeo.zip` beside the games. A missing file has **Find on phone**, which copies the picked file
into that folder, renamed to the first name the emulator reads unless it already has one of them. A file too large for the need, of the wrong size for a BIOS
known by its size, or of another kind (keys are text, firmware and `neogeo.zip` are zips, a PS3 update starts with
`SCEUF`, xemu's disk is a qcow2) is refused. One copy runs at a time, and a part file a cut-off copy left goes with the next. DroidDeck ships none of these files, and
the page says so. A game's page shows only what its own system is missing.
An RPCS3 from the Linux store installs its firmware from inside RPCS3.

## Settings per system and per game

The emulator page sets them for a system (with a chooser when it plays more than one) and a game's page for that game,
which shows what it inherits. All are in `RomPrefs` (preferences file `roms`, keys `<setting>.<scope>`), which "Reset
all settings" clears with the game profiles.

- **Controller**: the profile, kept as one of the controller library's games under the scope's key
  (`games["rom:<path>"]`, `games["system:<key>"]`; `frontend/InputScopes.kt`). A Run session uses the first of its
  game and system that has an entry (`InputScopes.sessionKey`), else what every game uses. **Button mapping** and
  **On-screen buttons** open the per-game editors, which copy a part for the scope only when something changes. The
  in-game Controller page has an **Applies to** row. Libraries saved with the older `scoped` table are converted when
  read (`LegacyInputScopes`), and the stored text is kept once as `library-before-scope-merge`.
- **In the emulator** and **Screen**: `RomPrefs.Setting`. A Run session passes the game's values as
  `DROIDDECK_*` variables; `droiddeck-pad-defaults` writes them into the emulator's file for that game and puts the
  user's value back at the next start that asks for none.

| Emulator | Setting | Where |
|---|---|---|
| DuckStation | PlayStation controller, aspect ratio | `settings.ini` `[Pad1] Type`, `[Display] AspectRatio` |
| RetroArch | Stick as D-pad, integer scaling | `retroarch.cfg` `input_player1_analog_dpad_mode`, `video_scale_integer` |
| melonDS | Screen layout, sizes, swap | `melonDS.toml` `[Instance0.Window0]` |
| Azahar | Screen layout, swap, screens arranged by hand, full screen for a game | `qt-config.ini` `[Layout]`, `custom_*`, `[UI] fullscreen` |

**Resolution** (1x to 4x the console's picture) is offered by each emulator that has a key for it, and is written only
when that emulator is the one starting; a game's value goes before the tier tuning and the tuned value comes back after.
simple64 and the RetroArch cores step 1x, 2x, 4x (a 3x becomes 2x). RetroArch offers it for PS1 and N64 only. A RetroArch
core's own `.opt` is written, because a game's `.opt` would replace every option of the core's; Ryujinx's
`games/<id>/Config.json` files are written beside `Config.json`, because a game with one plays with it in its place. An
Eden-family `custom/<title id>.ini` is written beside `qt-config.ini` where it carries `<key>\use_global=false`, because
that key overrides the main file's. A file that cannot be read or written is named in the log, and the rows after it
still run. A value is not put back while its emulator runs. So at a game launch, any emulator that started before the
session is stopped first (SIGTERM, then SIGKILL after five seconds). Such an emulator hung on its way out, and its
sandbox outlived the session cleanup.

A program started as the app's user (Ryujinx's games, `DDNATV_BECOME=app`) needs Gamescope's Xwayland, which lets in
only root. The launch step runs `xhost +local:` first.

| Emulator | Resolution key |
|---|---|
| DuckStation | `settings.ini` `[GPU] ResolutionScale` |
| ARMSX2 | `PCSX2.ini` `[EmuCore/GS] upscale_multiplier` |
| PPSSPP | `ppsspp.ini` `[Graphics] InternalResolution` |
| Flycast | `emu.cfg` `[config] rend.Resolution` (480 lines a step) |
| Dolphin | `GFX.ini` `[Settings] InternalResolution` |
| RPCS3 | `config.yml` `Video: Resolution Scale` (100 % a step) |
| xemu | `xemu.toml` `[display.quality] surface_scale` |
| Azahar | `qt-config.ini` `[Renderer] resolution_factor` |
| Ryujinx | `Config.json` `res_scale` |
| Eden | `qt-config.ini` `[Renderer] resolution_setup` (3, 6, 7, 8 for 1x to 4x) |
| yuzu, Suyu, Sudachi, Citron | `qt-config.ini` `[Renderer] resolution_setup` (2, 4, 5, 6: yuzu's `ResolutionSetup`) |
| simple64 | `mupen64plus.cfg` `[Video-Parallel] Upscaling` |
| RetroArch PS1 | `Beetle PSX.opt` `beetle_psx_internal_resolution` |
| RetroArch N64 | `Mupen64Plus-Next.opt` `mupen64plus-parallel-rdp-upscaling` |

RMG has no resolution row: GLideN64's `UseNativeResolutionFactor` 0 draws at the window's size, which steps 1x to 4x of
320 lines never beat. A value written for a game before is still put back.

**Show FPS** turns on each emulator's own frame counter. xemu, melonDS, Azahar, Ryujinx and simple64 have none that a
file sets, so they do not offer it. Of the yuzu forks only Eden has the overlay.

| Emulator | Show FPS key |
|---|---|
| DuckStation | `settings.ini` `[Display] ShowFPS` |
| ARMSX2 | `PCSX2.ini` `[EmuCore/GS] OsdShowFPS` |
| PPSSPP | `ppsspp.ini` `[Graphics] iShowStatusFlags` (bit 2; its other counters stay) |
| Flycast | `emu.cfg` `[config] rend.ShowFPS` (`yes`/`no`) |
| Dolphin | `GFX.ini` `[Settings] ShowFPS` |
| RPCS3 | `config.yml` `Video: Performance Overlay: Enabled` |
| Cemu | `settings.xml` `content/Graphic/Overlay/Position` (1, top left) |
| Eden | `qt-config.ini` `[UI] UIGameList\show_perf_overlay` (a window of its own beside the game's) |
| RMG | `mupen64plus.cfg` `[Video-GLideN64] ShowFPS`; `GLideN64.ini` `onScreenDisplay\showFPS` in its profile once RMG's video settings have saved that file, which GLideN64 then reads instead |
| RetroArch | `retroarch.cfg` `fps_show` |

**Widescreen** turns on the emulator's widescreen hack together with a 16:9 picture for it to draw into; Off turns the
hack off and gives the console's own shape back. DuckStation has it as a third **Aspect ratio**, "16:9 widescreen hack".
PPSSPP, xemu, melonDS, Azahar, Cemu, Beetle Saturn and simple64 (whose paraLLEl renderer only stretches) have no such key.

| Emulator | Widescreen keys |
|---|---|
| DuckStation | `settings.ini` `[GPU] WidescreenHack`, `[Display] AspectRatio = 16:9` |
| ARMSX2 | `PCSX2.ini` `[EmuCore] EnableWideScreenPatches`, `[EmuCore/GS] AspectRatio = 16:9` |
| Flycast | `emu.cfg` `[config] rend.WideScreen`, with `rend.WidescreenGameHacks` off (its cheat stretches the picture itself), and a 16:9 `[window] width`, since Flycast fits the picture to its window |
| Dolphin | `GFX.ini` `[Settings] wideScreenHack`, `AspectRatio = 1` |
| RMG | `mupen64plus.cfg` `[Video-GLideN64] AspectRatio = 4` (adjust to 16:9); in `GLideN64.ini` `frameBufferEmulation\aspect = 4` and a 16:9 `video\windowedWidth`, since GLideN64 fits the picture to its window |
| RetroArch PS1 | `Beetle PSX.opt` `beetle_psx_widescreen_hack`, `beetle_psx_widescreen_hack_aspect_ratio` |

**Console mode** (In the emulator) plays a Switch game docked or handheld: Ryujinx `Config.json` `docked_mode` (and each
`games/<id>/Config.json`), Eden `qt-config.ini` `[System] use_docked_mode` (1 docked, 0 handheld).

**Arrange screens** (Azahar) drags and resizes the two 3DS screens over the faded on-screen buttons and saves
`ScreenRects` in display pixels; `droiddeck-pad-defaults` fits them into `DD_WIDTH` x `DD_HEIGHT`.

- **Picture position**: game, then system, then the Run default (`picturePosition.run`). Set on the pages above or in
  the in-game Display page with **Applies to**.

## Screen shape

A game of a one-screen system gets an output of its picture's shape, 1080 lines tall (`SessionDisplay.gameSize`), unless
a resolution was chosen: 16:9 for Switch, PS3, Wii, Wii U and PSP, 4:3 for the other home consoles, 3:2 for the GBA,
10:9 for the Game Boy and Game Gear, 14:9 for the WonderSwan and 12:7 for the Virtual Boy (`GAME_ASPECTS`). A 4:3 game
the emulator draws wide (DuckStation's 16:9 aspect ratios, or Widescreen on an emulator that has it) gets a 16:9 output
(`RomPrefs.wide`). Arcade games
keep the session's own shape. The emulator's window keeps that shape when the phone folds, and the picture position can place
it. The session follows the orientation setting like any other: sideways until one is chosen, and with Portrait or
Follow rotation the picture is full width at the top of an upright phone, above the preset's upright controls.

The DS gets such an output when its two screens are the same size: 2:3 for **Top above bottom** and 8:3 for
**Side by side** (`SessionDisplay.DsPair`). Until a layout is chosen, a phone stacks them and an unfolded foldable puts
them side by side (`RomPrefs.default`): upright the picture sits above the controls, and on a phone held sideways the
stacked pair sits between the left and right controls, where two screens side by side would run under them.

melonDS reads its arrangement when it starts, so a game keeps it when the phone folds or unfolds
(`SessionActivity.dsPair`) while the controls change to the new posture's. Until the game is started again its picture
is drawn in the largest space those controls leave free, above them or between them (`OnScreenLayout.clear`).

## On-screen console presets

Each console has its own on-screen controls: its buttons in their colours, and save state, load state, fast-forward
and screenshot buttons where the emulator has the hotkey. `tools/console-presets/generate.py` writes them to
`app/src/main/assets/console-presets` (`presets.json` in the controller library's storage format, the button pictures
in `keys/`, and `revision`, a hash of both); run it again after changing it and commit what it writes. Every preset has a sideways
arrangement and an upright one, drawn on a 3:5 frame with the controls in its bottom 31%. The app ties each control
to a third of the screen by its centre, so a cluster stays inside one third, and the bottom-left corner is left to the
hide button (`ConsolePresetsTest` checks both on several screens). A screen held sideways but narrower than 4:3, such
as an open foldable, has no room beside a 4:3 picture, so a layout whose sideways arrangement was drawn for a wider
screen shows its upright arrangement there (`OnScreenLayout.upright`); a layout edited on that screen keeps its own.

`ConsolePresets.ensure` adds the presets of the systems that have games, not all of them: the launcher's scan
(`scanEmulators`) names the systems of the games it found, an emulator or game page names its own when it shows its
controller rows, and so does a game that starts. A system that gets its first game later gets its preset then
(`consolePresetsChecked` in `input-profiles` holds the systems looked at for this revision). It appends each preset's profile, layout and
bindings and points `games["system:<key>"]` at it, once: an id or a system choice the user already has is left as it
is, and what has been offered (`consolePresetsOffered` in `input-profiles`) is not offered again, so an edited, removed
or replaced preset stays that way. A preset that does not fit a full library waits for the next revision. Pictures are
copied to `files/screenkeys` where no file of that name exists. A new revision updates what the user has not changed:
`consolePresetsShipped` records a fingerprint of each preset's layout and bindings and of each picture as the app last
wrote them, and only a preset or picture that still matches its fingerprint is replaced by the shipped one. Anything
the user edited, and anything the app did not write, stays as it is. A saved library the app cannot read is not touched;
once `InputLibraries` has replaced it (it keeps a recovery copy), the presets are offered again.

The arcade, Neo Geo and Atari presets follow their cores' RetroPad mapping: FBNeo's classic panel (buttons 1 to 6 in
two rows of three, coin on Select), the Neo Geo's A, B, C and D on the RetroPad's B, A, Y and X, Stella's single Fire
with Select and Reset, atari800's two fire buttons with keypad `*` and `#`, ProSystem's two buttons with Reset and
Pause, Virtual Jaguar's C, B and A with keypad 1, 2 and 0, Pause and Option, and Beetle Saturn's six Saturn buttons
with L and R on the triggers. The 32X shares the Genesis preset: PicoDrive puts the six buttons where Genesis Plus GX does. The Lynx preset has Handy's A and B, Option 1 and 2 on the shoulders and Pause on Start; the MSX preset has fMSX's fire A and B, Space, and F1 and F2 on Start and Select. They press RetroArch's own state, fast-forward and screenshot keys.

The extra buttons press keys, and `droiddeck-pad-defaults` (`hotkeys`) binds those keys in each emulator's settings
file, once per file, only where the action has no key and the key has no other action:

| Emulator | File | Keys |
|---|---|---|
| DuckStation | `settings.ini` `[Hotkeys]` | F2 save, F1 load, Tab fast-forward, F10 screenshot |
| ARMSX2 | `PCSX2.ini` `[Hotkeys]` | F1 save, F3 load, Tab turbo, F8 screenshot |
| melonDS | `melonDS.toml` `[Instance0.Keyboard]` | `HK_FastForward` Space |
| simple64 (installed copies) | `mupen64plus.cfg` `[CoreEvents]` | F3 screenshot, F4 speed limiter, as Rosalie's Mupen GUI has them |
| RetroArch, N64 core | `config/Mupen64Plus-Next/Mupen64Plus-Next.cfg` | F5 save, F7 load, F4 fast-forward, F3 screenshot; RetroArch's own uses of F3, F5 and F7 are cleared for this core |
| RetroArch, PS1 core | `config/Beetle PSX/Beetle PSX.cfg` | F2 save, F1 load, Tab held for fast-forward, F10 screenshot; RetroArch's menu moves from F1 to F4 for this core |
| RetroArch, DS core | `config/melonDS DS/melonDS DS.cfg` | Insert save, End load, Space held for fast-forward; RetroArch's menu moves from F1 to F4 for this core |
| PPSSPP (Linux store) | `controls.ini` `[ControlMapping]` | F2 save, F4 load, Tab fast-forward, F8 screenshot |
| Flycast | `mappings/SDL_Keyboard.cfg`; the Flatpak's `config/user-dirs.dirs` | F2 save, F4 load; `XDG_PICTURES_DIR` set to `data/flycast/screenshots`, because Flycast saves a screenshot where `xdg-user-dir PICTURES` points and the Flatpak's home goes with the sandbox; an `xdg-pictures` filesystem override for when a desktop session has made the host's `user-dirs.dirs`, which Flatpak binds over the app's, and the Flatpak's `host:ro` would leave that folder read-only (`persistent` does nothing for an app that sees home) |
| Dolphin | `Hotkeys.ini` | Insert added to save state slot 1 |
| Azahar | `qt-config.ini` `[UI]` `Shortcuts\Main%20Window\<action>\KeySeq` | F1 Quick Save, F12 Quick Load, Tab Toggle Turbo Mode; Ctrl+P screenshot is Azahar's own, and `Paths\screenshotPath` is set to its data folder's `screenshots/` when empty, because with none Azahar writes the picture to `/` and fails without a word; `saveStateWarning` set to false, because the first Quick Load opens a warning over the game whose OK button the pad cannot reach |
| xemu | `xemu.toml` `[general.snapshots.shortcuts]`, `[general]` | `f5 = 'quick'`; `screenshot_dir` set to a `screenshots` folder beside the file, because a Flatpak run throws away xemu's working folder |

`tools/tests/test_console_presets.py` checks that the keys a preset presses are the keys the script binds.

A preset belongs to a system, and its keys to the emulator the system usually plays in. The N64 preset presses the
keys Rosalie's Mupen GUI reads by default (F5, F7, F4, F3); RetroArch's N64 core is given the same keys, because F4 is
RetroArch's load-state key. The PS1 preset presses DuckStation's keys, and RetroArch's second PS1 core is given them;
F1, DuckStation's load key, is RetroArch's menu key, so the menu moves to F4 for that core. melonDS's state keys are
fixed at Shift+F1 and F1, and RetroArch cannot tell the two apart, so the DS preset's save button presses Shift, F1 and
Insert and its load button F1 and End: melonDS acts on the first keys and RetroArch's second DS core on the last.

## First settings for the chip

The desktop's repeating run leaves an emulator that is open for a later pass (`open_now` reads each process's command
line): an emulator writes its settings again when it closes, which would undo the change with its marker already set.
The repeating run and a session's launch run take `~/.cache/droiddeck-pad-defaults.lock`: the repeating run skips a pass
the other holds, and a launch waits for it up to 60 s. A failing step is logged with its exception type and path, once
while it keeps failing.

DuckStation, ARMSX2 and Dolphin get their pads, guide-button hotkeys, game folders and first-time settings once per
settings file (marker `.droiddeck-setup`, and `.droiddeck-setup-wii` and `.droiddeck-setup-hotkeys` for Dolphin's
`WiimoteNew.ini` and `Hotkeys.ini`), so a change the user makes later stays. Dolphin lists only the GameCube and Wii
folders that exist. When Dolphin's data cannot be unpacked from its AppImage, the unpack is tried again when the
AppImage changes or after 30 minutes.

Once per settings file (marker `.droiddeck-tuned-<emulator>`), `droiddeck-pad-defaults` sets each emulator's game folder,
BIOS folder, Vulkan and a resolution for the chip, only where the file has none or the emulator's default. The chip is
`DD_SOC_NAME`, sorted by `SOC_TIERS`.

| Emulator | High / mid / low | Key |
|---|---|---|
| DuckStation | 4x / 3x / 2x | `[GPU] ResolutionScale` |
| ARMSX2 | 2x / 1x / 1x | `[EmuCore/GS] upscale_multiplier` |
| Dolphin | 2x / 1x / 1x, asynchronous shaders | `GFX.ini InternalResolution`, `ShaderCompilationMode` |
| PPSSPP | Vulkan, 4x / 3x / 2x | `[Graphics] GraphicsBackend`, `InternalResolution` |
| Azahar | Vulkan, 3x / 2x / 1x | `[Renderer] graphics_api`, `resolution_factor` |
| Eden family | 1x / 1x / 0.75x (in each fork's own numbers) | `[Renderer] resolution_setup` |
| Flycast | Vulkan, 1440 / 960 / 720 lines | `pvr.rend`, `rend.Resolution` |
| xemu | 2x / 1x / 1x, its own OpenGL renderer | `[display.quality] surface_scale` |
| RPCS3 | 150% / 100% / 100% | `config.yml Resolution Scale` |

xemu keeps OpenGL: its Vulkan renderer loses the device on Adreno (Turnip). A file that an earlier build set to
Vulkan goes back to OpenGL once (marker `.droiddeck-tuned-xemu-opengl`).

Ryujinx gets Player 1 on the session's pad (its SDL id worked out from `/sys/class/input`) and "Software page table" on
a 39-bit address space. Its startup update check is turned off once (`update_checker_type` `Off`, and the older
`check_updates_on_start`): the prompt opens over the game out of the pad's reach, and the update rewrites the Flatpak's
own files.

Eden and the other yuzu forks start with Player 1 on the keyboard. Their `qt-config.ini`, in `~/.config/<name>` or a
Flatpak's `~/.var/app/<id>/config/<name>`, gets Player 1 on the pad once, while it still shows the keyboard.

RPCS3's LLVM memory manager (`MemoryManager1` in `Utilities/JITLLVM.cpp`) reserves each block at a hint from 512 GB up
and retries until the kernel returns that address, which a 39-bit kernel never does: games stay on "Compiling PPU
Modules". On such a kernel RPCS3 gets the static PPU interpreter and the dynamic SPU interpreter once, where its
`config.yml` still has the LLVM recompilers. The static SPU interpreter breaks games that use EDGE zlib ("inflate error
(-3)"), so the SPU decoder is the dynamic one.

Rosalie's Mupen GUI maps no controller by itself, so a game shows "NO CONTROLLER" until a profile exists. It gets
Player 1 on the first gamepad (`[Rosalie's Mupen GUI - Input Plugin Profile 0]`, device "Automatic"): A and X are A and
B, the right stick and B/Y are the C buttons, the left trigger is Z. A profile with a device already chosen is left
alone, and it is written once.

Azahar starts with Player 1 on the keyboard. The input profile its `qt-config.ini` `[Controls]` `profile` names gets the
pad once, while its 3DS A is still a keyboard key: each binding is `api:controller,engine:sdl,maptype:all`, which
answers to any SDL game controller without a GUID (Azahar 2126.2, `input_common/sdl/sdl_impl.cpp`). 3DS A, B, X and Y
are the east, south, north and west buttons, ZL and ZR the triggers, the Circle Pad and C-Stick the two sticks. Azahar
does not boot a `.cia`: it offers to install it, and the installed game plays from Azahar's own list.

## Tests

`RomScopeTest`, `RomPrefsTest`, `LibraryRomScanTest`, `LibraryRunnersTest`, `EmulatorCatalogTest`, `UserAppsPlaysTest`,
`EmulatorFilesTest`, `RetroArchCoresTest`, `CoverArtKeyTest`, `ScreenRectsTest`, `InputLibraryTest`,
`SessionDisplayTest`, `OrientationTest`, `ConsolePresetsTest`, `PreviewRenderTest`, and
`tools/tests/test_pad_defaults_{tuning,settings,setup,ryujinx,switch_files,switch_pad,screen,retroarch,rmg,hotkeys,azahar}.py`,
`test_console_presets.py`, `test_emulators_install.py`, `test_flatpak_run_roms.py`, `test_native_hook_dlopen_libc.py`. Launching an app emulator has been checked through its
arguments and the files written, not on a device.
