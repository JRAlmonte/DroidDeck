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

Only cores the Emulators package installs are listed; `droiddeck-emulators` installs them from Ubuntu's packages
(`cores`). `alternatives` adds `sameboy` (Game Boy, Game Boy Color) and `mednafen_psx` (PS1); RetroArch lists the PS1's
games too, and where it has two cores for a system its page picks one (see `emulator-setup.md`), stored as
`retroarch:<core>`. A stored core that is no longer in the lists counts as no choice. Ubuntu's
`bsnes_mercury_performance` is not installed: it stops with an illegal instruction at its first frame on a CPU with
branch target identification.

RetroArch lists games only from these folders, each with its own file types, `.zip` and `.7z` included (not for the CD
systems). An archive that holds several games (a GoodTools set) launches as `archive#member`: `RomArchive` picks the member named
like the archive, without bad-dump or hack codes, verified, US before Europe before Japan. A game launches with
`-f -L <CORES_DIR>/<core>_libretro.so <path>`. Its cover key starts with the system's first folder (`snes~`), so two
systems with one file name keep their own covers. `droiddeck-pad-defaults` pins RetroArch's `system_directory` to
`~/.config/retroarch/system`, where the Sega CD, PC Engine CD and PS1 BIOS are copied from the system's BIOS folder.
It also sets an unset `cache_directory` to `~/.cache/retroarch`: without one RetroArch unpacks an archived game beside the
archive for a core that needs a real file, and a copy left by a run that was killed lists as a second game. Copies a
killed run left in that folder are removed when RetroArch is next started, while none is running and it still uses that
folder.

To add a system, add a row here and its core's package to `cores` in `droiddeck-emulators`. No folder may
appear twice in `systems` (`RetroArchCoresTest`); a folder in `alternatives` names a second core for a system that already has an emulator.
