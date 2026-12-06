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
| Saturn | `saturn` | `yabasanshiro` |

Only cores the Emulators package installs are listed. Most come from Ubuntu. Ubuntu has no libretro build of FBNeo,
Stella, ProSystem, atari800, Virtual Jaguar, YabaSanshiro or Beetle Saturn, so `droiddeck-emulators` downloads their aarch64 builds from the libretro buildbot
(`nightly/linux/aarch64/latest/<core>_libretro.so.zip`). It checks that each is an aarch64 ELF library, installs it into
`CORES_DIR` and fails the install if one is missing. An install from before these cores were added gets them when the
Emulators package is installed again. `alternatives` adds `sameboy` (Game Boy, Game Boy
Color), `desmume` (DS), `mednafen_psx` (PS1) and `mednafen_saturn` (Saturn); RetroArch lists those systems' games too, and where it has two cores
for a system its page picks one (see `emulator-setup.md`), stored as `retroarch:<core>`. Ubuntu's `bsnes_mercury_performance` is not installed: it
stops with an illegal instruction at its first frame on a Snapdragon 8 Elite Gen 5.

RetroArch lists games only from these folders, each with its own file types, `.zip` and `.7z` included (not for the CD
systems). An archive that holds several games (a GoodTools set) launches as `archive#member`: `RomArchive` picks the member named
like the archive, without bad-dump or hack codes, verified, US before Europe before Japan. A game launches with
`-f -L <CORES_DIR>/<core>_libretro.so <path>`. Its cover key starts with the system's first folder (`snes~`), so two
systems with one file name keep their own covers. `droiddeck-pad-defaults` pins RetroArch's `system_directory` to
`~/.config/retroarch/system`, where the Sega CD, PC Engine CD, PS1 and Atari 5200 BIOS and the Neo Geo's `neogeo.zip` are copied from the system's BIOS folder.
It also sets an unset `cache_directory` to `~/.cache/retroarch`: without one RetroArch unpacks an archived game beside the
archive for a core that needs a real file, and a copy left by a run that was killed lists as a second game. Copies a
killed run left in that folder are removed at the next launch while no RetroArch is running.

FBNeo plays MAME-named zips (`mslug.zip`), so arcade covers are looked up by the game's title in FBNeo's arcade DAT,
fetched once and kept for two weeks as `index-fbneo-titles.txt`. The library names an arcade game by that title once a cover pass has kept it (`CoverArt.knownArcadeTitles`; a scan does not go to the network). FBNeo finds `neogeo.zip` beside the games or in the
system folder. A Neo Geo set renamed to its title (`metalslug.zip`) is not one FBNeo knows and does not start. Its
BIOS sets (`neogeo`, `pgm` and the others its DAT marks as BIOS) are not listed as games. Arcade games keep the
session's own picture shape, since some are upright. Saturn plays in YabaSanshiro, which has an ARM recompiler; Beetle Saturn is
more exact and much slower. The two put C and Z on opposite shoulders, and the Saturn preset follows YabaSanshiro.
YabaSanshiro reads `saturn_bios.bin`, Beetle Saturn `mpr-17933.bin` (US/EU) and `sega_101.bin` (Japan). A Saturn BIOS
in the system's BIOS folder is recognised by its MD5 under any name (`RetroArchCores.heldAs`, and the copy in
`droiddeck-pad-defaults`); `saturn_bios.bin` is the Japanese v1.00 dump, or the US one when that is all there is.
Virtual Jaguar needs no BIOS. The atari800 core starts 5200 games with Atari's `5200.rom` when
it is in the system folder and with its built-in AltirraOS otherwise.

To add a system, add a row here and its core's package to `cores` in `droiddeck-emulators`, or its name to `buildbot_cores` when Ubuntu
has no aarch64 build. No folder may appear twice
(`RetroArchCoresTest`).
