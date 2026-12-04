# Emulators

Emulators stay where upstream puts them: the Desktop page's row, each emulator's page (`emu:`), a game's page (`rom:`)
and an app's page (`user:`). There is no setup page or Settings section of their own. The extra rows are in
`ui/EmulatorRows.kt` and `ui/RomSettingsRows.kt`.

## What plays a system

`Library.emulators` walks the top-level folders of the ROMs folder once. For each folder it lists the runners that can
play that system (`Library.runners`), in this order:

1. DroidDeck's own packages (`Library.specs`), when installed.
2. RetroArch with the system's core (`RetroArchCores.systems`, see `retroarch-cores.md`).
3. Apps that play the system (below).
4. RetroArch's second cores (`RetroArchCores.alternatives`).

The folder's games go to the runner picked for the system (`RomPrefs` setting `emulator` at `system:<key>`), else the
first runner. A game can have its own pick (`emulator` at `rom:<path below ROMs>`), set on its page when more than one
runner takes its file type. The emulator page's **Systems** group shows the pick wherever a system has a choice. With
nothing picked and nothing extra installed, the result is upstream's.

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
| `simple64` | N64 | `n64` | `io.github.simple64.simple64` | `--nogui` |
| `rpcs3-flatpak` | PS3 | `ps3` | `net.rpcs3.RPCS3` | `--no-gui` |
| `xemu` | Xbox | `xbox` | `app.xemu.xemu` | `-dvd_path` |

The arguments are those of ES-DE's Linux system list. Such an app shows as an emulator card (id `app-<key>`) and leaves
the apps list. A catalog entry that is not installed is a Get card (`flathub-<id>`); Get installs it through
`UserAppsState`, as the Store does. `droiddeck-flatpak-run` adds `--filesystem=/root/ROMs` when an argument is under
`/root/ROMs/`, so the sandbox can read the game.

## Keys, firmware and BIOS

Before every Run launch `droiddeck-pad-defaults` copies files from the system's `bios`, `BIOS` or `firmware` folder:

- `prod.keys` and `title.keys` from `ROMs/switch/bios` into Ryujinx's `system` and each Eden fork's `keys` (native and
  Flatpak), when missing or different.
- The first firmware zip holding an NCA (names with "firmware" first) into an empty firmware folder: Ryujinx's
  `bis/system/Contents/registered` as `<id>.nca/00` without `.cnmt` (Ryubing `ContentManager.InstallFromZip`), Eden's
  `nand/system/Contents/registered` as each `<id>.nca` (Eden `InstallFirmware`). It unpacks beside the target and is
  renamed into place once whole. Firmware installed from inside the emulator is never replaced.
- `keys.txt` from `ROMs/wiiu/bios` into `~/.local/share/Cemu`, and the Sega CD, PC Engine CD and PS1 BIOS into
  RetroArch's system folder.

An emulator's page lists what it needs (`EmulatorFiles`): in the emulator, found in the BIOS folder, or where to put it.
RPCS3's firmware is installed from inside RPCS3.

## Settings per system and per game

The emulator page sets them for a system (with a chooser when it plays more than one) and a game's page for that game,
which shows what it inherits. All are in `RomPrefs` (preferences file `roms`, keys `<setting>.<scope>`), which "Reset
all settings" clears with the game profiles.

- **Controller**: the profile, kept as a `scoped` selection in the controller library (`InputLibrary.forScope`), which
  a Run session uses for its game. **Button mapping** and **On-screen buttons** edit a copy made for the scope
  (`ownScopedProfile`), dropped again when nothing changed. The in-game Controller page has an **Applies to** row.
- **In the emulator** and **Screen**: `RomPrefs.Setting`. A Run session passes the game's values as
  `DROIDDECK_*` variables; `droiddeck-pad-defaults` writes them into the emulator's file for that game and puts the
  user's value back at the next start that asks for none.

| Emulator | Setting | Where |
|---|---|---|
| DuckStation | PlayStation controller, aspect ratio | `settings.ini` `[Pad1] Type`, `[Display] AspectRatio` |
| RetroArch | Stick as D-pad, integer scaling | `retroarch.cfg` `input_player1_analog_dpad_mode`, `video_scale_integer` |
| melonDS | Screen layout, sizes, swap | `melonDS.toml` `[Instance0.Window0]` |
| Azahar | Screen layout, swap, screens arranged by hand | `qt-config.ini` `[Layout]`, `custom_*`, `[UI] fullscreen` |

**Arrange screens** (Azahar) drags and resizes the two 3DS screens over the faded on-screen buttons and saves
`ScreenRects` in display pixels; `droiddeck-pad-defaults` fits them into `DD_WIDTH` x `DD_HEIGHT`.

- **Picture position**: game, then system, then the Run default (`picturePosition.run`). Set on the pages above or in
  the in-game Display page with **Applies to**.

## Screen shape

A game of a one-screen system gets an output of its picture's shape, 1080 lines tall (`SessionDisplay.gameSize`), unless
a resolution was chosen: 16:9 for Switch, PS3, Wii U and PSP, 4:3 for the home consoles, 3:2 for the GBA, 10:9 for the
Game Boy and Game Gear. The emulator's window keeps that shape when the phone folds, and the picture position can place
it. On a narrow screen (smallest width under `SessionDisplay.UNFOLDED_MIN_DP`) such a session is landscape whatever the
orientation setting says.

## First settings for the chip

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
| Eden family | 1x / 1x / 0.75x | `[Renderer] resolution_setup` |
| Flycast | Vulkan, 1440 / 960 / 720 lines | `pvr.rend`, `rend.Resolution` |
| xemu | Vulkan, 2x / 1x / 1x | `[display.quality] surface_scale` |
| RPCS3 | 150% / 100% / 100% | `config.yml Resolution Scale` |

Ryujinx gets Player 1 on the session's pad (its SDL id worked out from `/sys/class/input`) and "Software page table" on
a 39-bit address space.

Rosalie's Mupen GUI maps no controller by itself, so a game shows "NO CONTROLLER" until a profile exists. It gets
Player 1 on the first gamepad (`[Rosalie's Mupen GUI - Input Plugin Profile 0]`, device "Automatic"): A and X are A and
B, the right stick and B/Y are the C buttons, the left trigger is Z. A profile with a device already chosen is left
alone, and it is written once.

## Tests

`RomScopeTest`, `RomPrefsTest`, `LibraryRomScanTest`, `LibraryRunnersTest`, `EmulatorCatalogTest`, `UserAppsPlaysTest`,
`EmulatorFilesTest`, `RetroArchCoresTest`, `CoverArtKeyTest`, `ScreenRectsTest`, `InputLibraryTest`,
`SessionDisplayTest`, `OrientationTest`, `PreviewRenderTest`, and `tools/tests/test_pad_defaults_{tuning,ryujinx,
switch_files,screen,retroarch,rmg}.py`, `test_flatpak_run_roms.py`. Launching an app emulator has been checked through its
arguments and the files written, not on a device.
