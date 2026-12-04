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

Only cores the Emulators package installs from Ubuntu are listed. `alternatives` adds `sameboy` (Game Boy, Game Boy
Color), `desmume` (DS) and `mednafen_psx` (PS1); they are runners after the system's own (see `emulator-setup.md`),
and a pick is stored as `retroarch:<core>`. Ubuntu's `bsnes_mercury_performance` is installed too but not offered: it
stops with an illegal instruction at its first frame on a Snapdragon 8 Elite Gen 5.

RetroArch lists games only from these folders, each with its own file types, zips included. A game launches with
`-f -L <CORES_DIR>/<core>_libretro.so <path>`. Its cover key starts with the system's first folder (`snes~`), so two
systems with one file name keep their own covers. `droiddeck-pad-defaults` pins RetroArch's `system_directory` to
`~/.config/retroarch/system`, where the Sega CD, PC Engine CD and PS1 BIOS are copied from the system's BIOS folder.

To add a system, add a row here and its core's package to `cores` in `droiddeck-emulators`. No folder may appear twice
(`RetroArchCoresTest`).
