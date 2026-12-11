# RetroArch cores

`RetroArchCores` (`frontend/RetroArchCores.kt`) says which ROMs folder is which system, the file types it lists, the
core that plays it and the libretro-thumbnails collection its covers come from.

| System | Folders | Core |
|---|---|---|
| NES | `nes`, `famicom` | `nestopia` |
| SNES | `snes`, `sfc` | `snes9x` |
| Game Boy | `gb` | `gambatte` |
| Game Boy Color | `gbc` | `gambatte` |
| Game Boy Advance | `gba` | `mgba` |
| Genesis | `genesis`, `megadrive`, `md` | `genesis_plus_gx` |
| Master System | `mastersystem`, `sms` | `genesis_plus_gx` |
| Game Gear | `gamegear`, `gg` | `genesis_plus_gx` |
| SG-1000 | `sg1000` | `genesis_plus_gx` |
| PC Engine | `pcengine`, `pce`, `tg16` | `mednafen_pce_fast` |
| Sega CD | `segacd`, `megacd` | `genesis_plus_gx` |
| PC Engine CD | `pcenginecd`, `pcecd`, `tgcd` | `mednafen_pce_fast` |
| Virtual Boy | `virtualboy`, `vb` | `mednafen_vb` |
| WonderSwan | `wonderswan`, `wswan` | `mednafen_wswan` |
| WonderSwan Color | `wonderswancolor`, `wsc` | `mednafen_wswan` |
| Arcade | `arcade`, `fbneo` | `fbneo` |
| Neo Geo | `neogeomvs`, `neogeoaes`, `neogeo` | `fbneo` |
| Atari 2600 | `atari2600` | `stella` |
| Atari 5200 | `atari5200` | `atari800` |
| Atari 7800 | `atari7800` | `prosystem` |
| Jaguar | `jaguar`, `atarijaguar` | `virtualjaguar` |
| N64 | `n64` | `mupen64plus_next` |
| Saturn | `saturn` | `mednafen_saturn` |
| 32X | `sega32x`, `32x`, `sega32` | `picodrive` |
| Lynx | `atarilynx`, `lynx` | `handy` |
| MSX | `msx`, `msx1`, `msx2` | `fmsx` |

Only cores the Emulators package installs are listed. Most come from Ubuntu. Ubuntu has no libretro build of FBNeo,
Stella, ProSystem, atari800, Virtual Jaguar, Beetle Saturn, Mupen64Plus-Next, melonDS DS, PicoDrive, Handy or fMSX, so `droiddeck-emulators` downloads their aarch64 builds.
The libretro buildbot publishes aarch64 cores only as a rolling nightly (`nightly/linux/aarch64/latest/`), with no dated
or released copy, so the script takes fixed copies of one nightly from a GitHub release (`cores_url`) and holds each to
the SHA-256 in `pinned_cores`. It also checks that each is an aarch64 ELF library, installs it into `CORES_DIR` and fails
the install if one is missing or differs. Each core goes in under a temporary name and is then renamed, so a cut-short install leaves the old file or none, and `.<core>_libretro.so.sha256` beside it records the pin it came from: a core whose recorded pin matches is not fetched again. To move to newer cores, upload the new files as a new release and change the
address and every sum together. An install from before a core was added runs the script again the next time the app
starts (`DesktopCatalog.completeEmulators`). `alternatives` adds `sameboy` (Game Boy, Game Boy
Color), `melondsds` (DS), and `mednafen_psx` (PS1); RetroArch lists those systems' games too, and where it has two cores
for a system its page picks one (see `emulator-setup.md`), stored as `retroarch:<core>`. Ubuntu's `bsnes_mercury_performance` is not installed: it
stops with an illegal instruction at its first frame on a CPU with branch target identification.

RetroArch lists games only from these folders, each with its own file types, `.zip` and `.7z` included (not for the CD
systems or the DS). An archive that holds several games (a GoodTools set) launches as `archive#member`: `RomArchive` picks the member named
like the archive, without bad-dump or hack codes, verified, US before Europe before Japan. A game launches with
`-f -L <CORES_DIR>/<core>_libretro.so <path>`. Its cover key starts with the system's first folder (`snes~`), so two
systems with one file name keep their own covers. `droiddeck-pad-defaults` pins RetroArch's `system_directory` to
`~/.config/retroarch/system`, where the Sega CD, PC Engine CD, PS1, Saturn and Atari 5200 BIOS and the Neo Geo's `neogeo.zip` are copied from the system's BIOS folder.
It also sets an unset `cache_directory` to `~/.cache/retroarch`: without one RetroArch unpacks an archived game beside the
archive for a core that needs a real file, and a copy left by a run that was killed lists as a second game. Copies a
killed run left in that folder are removed when RetroArch is next started, while none is running and it still uses that
folder.

FBNeo plays MAME-named zips (`mslug.zip`), so arcade covers are looked up by the game's title in FBNeo's arcade DAT,
fetched once and kept for two weeks as `index-fbneo-titles.txt`. The library names an arcade game by that title once a cover pass has kept it (`CoverArt.knownArcadeTitles`; a scan does not go to the network). FBNeo finds `neogeo.zip` beside the games or in the
system folder. A Neo Geo set renamed to its title (`metalslug.zip`) is not one FBNeo knows and does not start. Its
BIOS sets (`neogeo`, `pgm` and the others its DAT marks as BIOS) are not listed as games. Arcade games keep the
session's own picture shape, since some are upright. Saturn plays in Beetle Saturn, which draws in software. The buildbot's YabaSanshiro asks for a desktop OpenGL context, which Ubuntu's RetroArch (built for OpenGL ES)
refuses, so it is not installed. Beetle Saturn reads `mpr-17933.bin` (US/EU) and `sega_101.bin` (Japan); a Saturn BIOS
in the system's BIOS folder is recognised by its MD5 under any name (`RetroArchCores.heldAs`, and the copy in
`droiddeck-pad-defaults`).
Mupen64Plus-Next asks for desktop OpenGL in its default renderer, so `droiddeck-pad-defaults` gives it a core override
with `video_driver = "vulkan"` and, once, its paraLLEl RDP and RSP (`retroarch_n64`); a renderer chosen later in the
core's options is kept. The same override gives the core the keys the N64 preset presses (see `emulator-setup.md`). melonDS DS draws in software and needs no change.
PicoDrive plays the 32X without its BIOS. Handy plays the Lynx without `lynxboot.img`, and uses it when it is in the Lynx's BIOS folder. fMSX starts as an MSX2+ and shows nothing without an MSX2+ BIOS, so `droiddeck-pad-defaults` sets its model to MSX2 once (`retroarch_msx`; a model picked other than the default stays). An MSX2 plays MSX and MSX2 games from `MSX2.ROM` and `MSX2EXT.ROM`, which the emulator page asks for. The script copies those, and the MSX, MSX2+, disk, FM-PAC, Kanji, MSX-DOS 2 and Painter ROMs fMSX also reads, from the MSX's BIOS folder. The European MSX2+ BIOS some sets carry (`msx2pe.rom`) leaves fMSX on a black screen. Virtual Jaguar needs no BIOS. The atari800 core starts 5200 games with Atari's `5200.rom` when
it is in the system folder and with its built-in AltirraOS otherwise.

To add a system, add a row here and its core's package to `cores` in `droiddeck-emulators`, or its name to `buildbot_cores` when Ubuntu
has no aarch64 build. No folder may appear twice in `systems`
(`RetroArchCoresTest`); a folder in `alternatives` names a second core for a system that already has an emulator.
