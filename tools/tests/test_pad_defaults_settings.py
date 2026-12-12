from pathlib import Path
import json
import subprocess
import sys
import tempfile
import unittest
from typing import Any


SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"
FLATPAK_RUN = "/usr/local/bin/droiddeck-flatpak-run"
RETROARCH = ["/usr/bin/retroarch", "-f", "-L"]


def script():
    ns: dict[str, Any] = {"__name__": "pad_defaults"}
    exec(compile(SCRIPT.read_text().split("sys.stdout.reconfigure", 1)[0], str(SCRIPT), "exec"), ns)
    return ns


NS = script()


def ini(section, key):
    return lambda p: NS["ini_get"](str(p), section, key)


def cfg(key):
    return lambda p: NS["cfg_get"](str(p), key)


def toml(table, key):
    return lambda p: NS["toml_file_get"](str(p), table, key)


def yaml(*keys):
    return lambda p: NS["yaml_get"](str(p), keys)


def json_value(key):
    return lambda p: json.loads(p.read_text()).get(key)


# (launch, file under HOME, what it holds before, how its key reads, value for DROIDDECK_RESOLUTION=4)
RESOLUTION = [
    (["/opt/appimages/duckstation.AppImage"], ".config/duckstation/settings.ini", "[GPU]\nResolutionScale = 3\n",
     ini("GPU", "ResolutionScale"), "4"),
    (["/opt/appimages/armsx2.AppImage"], ".config/ARMSX2/inis/PCSX2.ini", "[EmuCore/GS]\nupscale_multiplier = 2\n",
     ini("EmuCore/GS", "upscale_multiplier"), "4"),
    (["/usr/local/bin/PPSSPPSDL"], ".config/ppsspp/PSP/SYSTEM/ppsspp.ini", "﻿[General]\nCurrentDirectory = /root/ROMs/psp\n\n[Graphics]\nInternalResolution = 3\n",
     ini("Graphics", "InternalResolution"), "4"),
    ([FLATPAK_RUN, "org.flycast.Flycast"], ".var/app/org.flycast.Flycast/config/flycast/emu.cfg", "[config]\nrend.Resolution = 960\n",
     ini("config", "rend.Resolution"), "1920"),
    (["/opt/appimages/dolphin.AppImage"], ".config/dolphin-emu/GFX.ini", "[Settings]\nInternalResolution = 2\n",
     ini("Settings", "InternalResolution"), "4"),
    (["/opt/appimages/rpcs3.AppImage"], ".config/rpcs3/config.yml", "Core:\n  PPU Threads: 2\nVideo:\n  Renderer: Vulkan\n  Resolution Scale: 150\nAudio:\n  Renderer: Cubeb\n",
     yaml("Video", "Resolution Scale"), "400"),
    ([FLATPAK_RUN, "app.xemu.xemu"], ".var/app/app.xemu.xemu/data/xemu/xemu/xemu.toml", "[display.quality]\nsurface_scale = 2\n",
     toml("display.quality", "surface_scale"), "4"),
    ([FLATPAK_RUN, "org.azahar_emu.Azahar"], ".var/app/org.azahar_emu.Azahar/config/azahar-emu/qt-config.ini",
     "[Renderer]\nresolution_factor\\default=false\nresolution_factor=2\n", ini("Renderer", "resolution_factor"), "4"),
    ([FLATPAK_RUN, "io.github.ryubing.Ryujinx"], ".var/app/io.github.ryubing.Ryujinx/config/Ryujinx/Config.json", '{"res_scale": 2, "docked_mode": true}\n',
     json_value("res_scale"), 4),
    ([FLATPAK_RUN, "dev.eden_emu.eden"], ".var/app/dev.eden_emu.eden/config/eden/qt-config.ini",
     "[Renderer]\nresolution_setup\\default=false\nresolution_setup=6\n", ini("Renderer", "resolution_setup"), "8"),
    ([FLATPAK_RUN, "io.github.simple64.simple64"], ".var/app/io.github.simple64.simple64/config/mupen64plus/mupen64plus.cfg",
     "[CoreEvents]\nVersion = 1\n\n[Video-Parallel]\nUpscaling = 2\n", ini("Video-Parallel", "Upscaling"), "4"),
    (RETROARCH + ["/usr/lib/libretro/mednafen_psx_libretro.so"], ".config/retroarch/config/Beetle PSX/Beetle PSX.opt",
     'beetle_psx_internal_resolution = "2x"\n', cfg("beetle_psx_internal_resolution"), "4x"),
    (RETROARCH + ["/root/.config/retroarch/cores/mupen64plus_next_libretro.so"], ".config/retroarch/config/Mupen64Plus-Next/Mupen64Plus-Next.opt",
     'mupen64plus-rdp-plugin = "parallel"\nmupen64plus-parallel-rdp-upscaling = "2x"\n', cfg("mupen64plus-parallel-rdp-upscaling"), "4x"),
]


def xml(*tags):
    return lambda p: NS["xml_get"](str(p), tags)


# (launch, file under HOME, what it holds before, how its key reads, value for DROIDDECK_SHOW_FPS=true)
SHOW_FPS = [
    (["/opt/appimages/duckstation.AppImage"], ".config/duckstation/settings.ini", "[Display]\nShowFPS = false\n", ini("Display", "ShowFPS"), "true"),
    (["/opt/appimages/armsx2.AppImage"], ".config/ARMSX2/inis/PCSX2.ini", "[EmuCore/GS]\nOsdShowFPS = false\n", ini("EmuCore/GS", "OsdShowFPS"), "true"),
    (["/usr/local/bin/PPSSPPSDL"], ".config/ppsspp/PSP/SYSTEM/ppsspp.ini", "[Graphics]\niShowStatusFlags = 8\n", ini("Graphics", "iShowStatusFlags"), "10"),
    ([FLATPAK_RUN, "org.flycast.Flycast"], ".var/app/org.flycast.Flycast/config/flycast/emu.cfg", "[config]\nrend.ShowFPS = no\n",
     ini("config", "rend.ShowFPS"), "yes"),
    (["/opt/appimages/dolphin.AppImage"], ".config/dolphin-emu/GFX.ini", "[Settings]\nShowFPS = False\n", ini("Settings", "ShowFPS"), "True"),
    (["/opt/appimages/rpcs3.AppImage"], ".config/rpcs3/config.yml", "Video:\n  Renderer: Vulkan\n  Performance Overlay:\n    Enabled: false\n    Detail level: Medium\nAudio:\n  Renderer: Cubeb\n",
     yaml("Video", "Performance Overlay", "Enabled"), "true"),
    (["/opt/appimages/cemu.AppImage"], ".config/Cemu/settings.xml",
     '<?xml version="1.0" encoding="UTF-8"?>\n<content>\n    <Graphic>\n        <api>1</api>\n        <Overlay>\n            <Position>0</Position>\n            <FPS>true</FPS>\n        </Overlay>\n    </Graphic>\n</content>\n',
     xml("Graphic", "Overlay", "Position"), "1"),
    ([FLATPAK_RUN, "dev.eden_emu.eden"], ".var/app/dev.eden_emu.eden/config/eden/qt-config.ini",
     "[UI]\nUIGameList\\show_perf_overlay\\default=true\nUIGameList\\show_perf_overlay=false\n", ini("UI", "UIGameList\\show_perf_overlay"), "true"),
    ([FLATPAK_RUN, "com.github.Rosalie241.RMG"], ".var/app/com.github.Rosalie241.RMG/config/RMG/mupen64plus.cfg",
     "[Video-GLideN64]\nShowFPS = False\n", ini("Video-GLideN64", "ShowFPS"), "True"),
    ([FLATPAK_RUN, "com.github.Rosalie241.RMG"], ".var/app/com.github.Rosalie241.RMG/config/RMG/GLideN64.ini",
     "[General]\nprofile=User\n\n[User]\nonScreenDisplay\\showFPS=0\n", ini("User", "onScreenDisplay\\showFPS"), "1"),
    (RETROARCH + ["/usr/lib/libretro/snes9x_libretro.so"], ".config/retroarch/retroarch.cfg", 'fps_show = "false"\n', cfg("fps_show"), "true"),
]


# (launch, file under HOME, what it holds before, how its keys read, values for DROIDDECK_WIDESCREEN=true)
WIDESCREEN = [
    (["/opt/appimages/armsx2.AppImage"], ".config/ARMSX2/inis/PCSX2.ini", "[EmuCore]\nEnableWideScreenPatches = false\n\n[EmuCore/GS]\nAspectRatio = Auto 4:3/3:2\n",
     [ini("EmuCore", "EnableWideScreenPatches"), ini("EmuCore/GS", "AspectRatio")], ["true", "16:9"]),
    ([FLATPAK_RUN, "org.flycast.Flycast"], ".var/app/org.flycast.Flycast/config/flycast/emu.cfg", "[config]\nrend.WideScreen = no\nrend.WidescreenGameHacks = yes\n",
     [ini("config", "rend.WidescreenGameHacks"), ini("config", "rend.WideScreen"), ini("window", "width")], ["no", "yes", "853"]),
    (["/opt/appimages/dolphin.AppImage"], ".config/dolphin-emu/GFX.ini", "[Settings]\nAspectRatio = 2\n",
     [ini("Settings", "wideScreenHack"), ini("Settings", "AspectRatio")], ["True", "1"]),
    ([FLATPAK_RUN, "com.github.Rosalie241.RMG"], ".var/app/com.github.Rosalie241.RMG/config/RMG/mupen64plus.cfg", "[Video-GLideN64]\nAspectRatio = 1\n",
     [ini("Video-GLideN64", "AspectRatio")], ["4"]),
    ([FLATPAK_RUN, "com.github.Rosalie241.RMG"], ".var/app/com.github.Rosalie241.RMG/config/RMG/GLideN64.ini",
     "[General]\nprofile=User\n\n[User]\nframeBufferEmulation\\aspect=1\nvideo\\windowedHeight=480\nvideo\\windowedWidth=640\n",
     [ini("User", "frameBufferEmulation\\aspect"), ini("User", "video\\windowedWidth")], ["4", "853"]),
    (RETROARCH + ["/usr/lib/libretro/mednafen_psx_libretro.so"], ".config/retroarch/config/Beetle PSX/Beetle PSX.opt", 'beetle_psx_widescreen_hack = "disabled"\n',
     [cfg("beetle_psx_widescreen_hack"), cfg("beetle_psx_widescreen_hack_aspect_ratio")], ["enabled", "16:9"]),
]


class PadDefaultsSettingsTest(unittest.TestCase):
    def run_script(self, home, launch=None, **env):
        full = {"PATH": "/usr/bin:/bin", "HOME": str(home), **env}
        args = ["--launch", *launch, "/root/ROMs/game.iso"] if launch else []
        out = subprocess.run([sys.executable, str(SCRIPT), *args], env=full, capture_output=True, text=True, timeout=60)
        self.assertNotIn("Traceback", out.stdout + out.stderr)
        return out

    def place(self, home, path, text):
        file = Path(home) / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text)
        return file

    def test_each_emulator_plays_the_game_at_its_resolution_and_gets_its_own_back(self):
        for launch, path, text, read, wanted in RESOLUTION:
            with self.subTest(path), tempfile.TemporaryDirectory() as home:
                file = self.place(home, path, text)
                before = read(file)
                self.run_script(home, launch, DROIDDECK_RESOLUTION="4")
                during = read(file)
                self.run_script(home)
                self.assertEqual((wanted, before), (during, read(file)))

    def test_each_emulator_shows_the_frame_rate_for_the_game_and_gets_its_own_back(self):
        for launch, path, text, read, wanted in SHOW_FPS:
            with self.subTest(path), tempfile.TemporaryDirectory() as home:
                file = self.place(home, path, text)
                before = read(file)
                self.run_script(home, launch, DROIDDECK_SHOW_FPS="true")
                during = read(file)
                self.run_script(home)
                self.assertEqual((wanted, before), (during, read(file)))

    def test_each_emulator_draws_the_game_wide_and_gets_its_own_back(self):
        for launch, path, text, reads, wanted in WIDESCREEN:
            with self.subTest(path), tempfile.TemporaryDirectory() as home:
                file = self.place(home, path, text)
                before = [read(file) for read in reads]
                self.run_script(home, launch, DROIDDECK_WIDESCREEN="true")
                during = [read(file) for read in reads]
                self.run_script(home)
                after = [read(file) for read in reads]
                self.assertEqual(wanted, during)
                self.assertEqual([b for b in before if b is not None], [a for a, b in zip(after, before) if b is not None])

    def test_duckstations_widescreen_hack_comes_with_a_16_9_picture_and_goes_with_it(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".config/duckstation/settings.ini", "[GPU]\nWidescreenHack = false\n\n[Display]\nAspectRatio = 4:3\n")
            self.run_script(home, ["/opt/appimages/duckstation.AppImage"], DROIDDECK_PS1_ASPECT="widescreen")
            during = (ini("Display", "AspectRatio")(file), ini("GPU", "WidescreenHack")(file))
            self.run_script(home, ["/opt/appimages/duckstation.AppImage"], DROIDDECK_PS1_ASPECT="16:9")
            stretched = (ini("Display", "AspectRatio")(file), ini("GPU", "WidescreenHack")(file))
            self.run_script(home)
            after = (ini("Display", "AspectRatio")(file), ini("GPU", "WidescreenHack")(file))
        self.assertEqual(("16:9", "true"), during)
        self.assertEqual(("16:9", "false"), stretched)
        self.assertEqual(("4:3", "false"), after)

    def test_a_ps1_game_retroarch_plays_leaves_duckstation_alone(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".config/duckstation/settings.ini", "[Display]\nAspectRatio = 4:3\n")
            self.run_script(home, RETROARCH + ["/usr/lib/libretro/mednafen_psx_libretro.so"], DROIDDECK_PS1_ASPECT="widescreen")
            self.assertEqual(("4:3", None), (ini("Display", "AspectRatio")(file), ini("GPU", "WidescreenHack")(file)))

    def test_a_switch_game_plays_handheld_and_the_emulator_gets_docked_back(self):
        with tempfile.TemporaryDirectory() as home:
            main = self.place(home, ".var/app/io.github.ryubing.Ryujinx/config/Ryujinx/Config.json", '{"docked_mode": true, "res_scale": 1}\n')
            game = self.place(home, ".var/app/io.github.ryubing.Ryujinx/config/Ryujinx/games/0100f2c0115b6000/Config.json", '{"docked_mode": true}\n')
            eden = self.place(home, ".config/eden/qt-config.ini", "[System]\nuse_docked_mode\\default=true\nuse_docked_mode=1\n")
            self.run_script(home, [FLATPAK_RUN, "io.github.ryubing.Ryujinx"], DROIDDECK_CONSOLE_MODE="handheld")
            ryujinx = (json_value("docked_mode")(main), json_value("docked_mode")(game), ini("System", "use_docked_mode")(eden))
            self.run_script(home, ["/usr/bin/eden"], DROIDDECK_CONSOLE_MODE="handheld")
            during = (json_value("docked_mode")(main), ini("System", "use_docked_mode")(eden), ini("System", "use_docked_mode\\default")(eden))
            self.run_script(home)
            after = (json_value("docked_mode")(main), json_value("docked_mode")(game), ini("System", "use_docked_mode")(eden))
        self.assertEqual((False, False, "1"), ryujinx)
        self.assertEqual((True, "0", "false"), during)
        self.assertEqual((True, True, "1"), after)

    def test_hiding_the_frame_rate_keeps_ppsspps_other_counters(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".config/ppsspp/PSP/SYSTEM/ppsspp.ini", "[Graphics]\niShowStatusFlags = 6\n")
            self.run_script(home, ["/usr/local/bin/PPSSPPSDL"], DROIDDECK_SHOW_FPS="false")
            self.assertEqual("4", ini("Graphics", "iShowStatusFlags")(file))

    def test_cemu_without_an_overlay_gets_one_and_then_cemus_own_off(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".config/Cemu/settings.xml", '<?xml version="1.0" encoding="UTF-8"?>\n<content>\n    <Graphic>\n        <api>1</api>\n    </Graphic>\n</content>\n')
            self.run_script(home, ["/opt/appimages/cemu.AppImage"], DROIDDECK_SHOW_FPS="true")
            self.assertEqual(("1", "1"), (xml("Graphic", "Overlay", "Position")(file), xml("Graphic", "api")(file)))
            self.run_script(home)
            self.assertEqual("0", xml("Graphic", "Overlay", "Position")(file))

    def test_eden_is_told_the_overlay_is_not_its_default(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".config/eden/qt-config.ini", "[UI]\nUIGameList\\show_perf_overlay\\default=true\nUIGameList\\show_perf_overlay=false\n")
            self.run_script(home, ["/usr/bin/eden"], DROIDDECK_SHOW_FPS="true")
            self.assertEqual("false", ini("UI", "UIGameList\\show_perf_overlay\\default")(file))

    def test_only_the_emulator_starting_takes_the_games_resolution(self):
        with tempfile.TemporaryDirectory() as home:
            duck = self.place(home, ".config/duckstation/settings.ini", "[GPU]\nResolutionScale = 3\n")
            dolphin = self.place(home, ".config/dolphin-emu/GFX.ini", "[Settings]\nInternalResolution = 2\n")
            self.run_script(home, ["/opt/appimages/duckstation.AppImage"], DROIDDECK_RESOLUTION="4")
            self.assertEqual(("4", "2"), (ini("GPU", "ResolutionScale")(duck), ini("Settings", "InternalResolution")(dolphin)))

    def test_steps_an_emulator_lacks_go_down_to_the_one_below(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".var/app/io.github.simple64.simple64/config/mupen64plus/mupen64plus.cfg", "[Video-Parallel]\nUpscaling = 1\n")
            self.run_script(home, [FLATPAK_RUN, "io.github.simple64.simple64"], DROIDDECK_RESOLUTION="3")
            self.assertEqual("2", ini("Video-Parallel", "Upscaling")(file))

    def test_a_key_the_file_lacks_is_added_and_then_set_to_the_emulators_default(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".config/rpcs3/config.yml", "Video:\n  Renderer: Vulkan\nAudio:\n  Renderer: Cubeb\n")
            self.run_script(home, ["/opt/appimages/rpcs3.AppImage"], DROIDDECK_RESOLUTION="2")
            self.assertEqual("Video:\n  Renderer: Vulkan\n  Resolution Scale: 200\nAudio:\n  Renderer: Cubeb\n", file.read_text())
            self.run_script(home)
            self.assertEqual("100", yaml("Video", "Resolution Scale")(file))

    def test_eden_and_azahar_keep_the_flag_that_says_the_value_is_their_own(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".config/azahar-emu/qt-config.ini", "[Renderer]\nresolution_factor\\default=true\nresolution_factor=1\n")
            self.run_script(home, ["/usr/bin/azahar"], DROIDDECK_RESOLUTION="3")
            self.assertEqual(("3", "false"), (ini("Renderer", "resolution_factor")(file), ini("Renderer", "resolution_factor\\default")(file)))
            self.run_script(home)
            self.assertEqual(("1", "true"), (ini("Renderer", "resolution_factor")(file), ini("Renderer", "resolution_factor\\default")(file)))

    def test_a_ryujinx_game_with_its_own_config_gets_the_value_there_too(self):
        with tempfile.TemporaryDirectory() as home:
            main = self.place(home, ".config/Ryujinx/Config.json", '{"res_scale": 1}\n')
            game = self.place(home, ".config/Ryujinx/games/0100f2c0115b6000/Config.json", '{"res_scale": 2, "game_dirs": []}\n')
            self.run_script(home, ["/usr/bin/Ryujinx"], DROIDDECK_RESOLUTION="3")
            self.assertEqual((3, 3), (json_value("res_scale")(main), json_value("res_scale")(game)))
            self.run_script(home)
            self.assertEqual((1, 2), (json_value("res_scale")(main), json_value("res_scale")(game)))
            self.assertEqual([], json.loads(game.read_text())["game_dirs"])

    def test_a_retroarch_core_without_an_options_file_gets_one_and_the_default_after(self):
        with tempfile.TemporaryDirectory() as home:
            folder = Path(home) / ".config/retroarch/config/Beetle PSX"
            folder.mkdir(parents=True)
            self.run_script(home, RETROARCH + ["/usr/lib/libretro/mednafen_psx_libretro.so"], DROIDDECK_RESOLUTION="2")
            opt = folder / "Beetle PSX.opt"
            self.assertEqual("2x", cfg("beetle_psx_internal_resolution")(opt))
            self.run_script(home)
            self.assertEqual("1x(native)", cfg("beetle_psx_internal_resolution")(opt))
            self.assertEqual([], list(folder.glob("*.opt.droiddeck-*")))

    def test_a_games_choice_beats_the_tier_tuning_and_the_tuning_comes_back(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".config/dolphin-emu/GFX.ini", "[Settings]\nInternalResolution = 1\n")
            self.run_script(home, ["/opt/appimages/dolphin.AppImage"], DROIDDECK_RESOLUTION="3", DD_SOC_NAME="Snapdragon 8 Elite (SM8750)")
            self.assertEqual("3", ini("Settings", "InternalResolution")(file))
            self.run_script(home, DD_SOC_NAME="Snapdragon 8 Elite (SM8750)")
            self.assertEqual("2", ini("Settings", "InternalResolution")(file))

    def test_the_value_is_not_taken_back_while_the_emulator_runs_under_another_name(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".var/app/org.flycast.Flycast/config/flycast/emu.cfg", "[config]\nrend.Resolution = 960\n")
            proc = Path(home) / "proc/4242"
            proc.mkdir(parents=True)
            (proc / "cmdline").write_bytes(b"/app/bin/flycast\0/root/ROMs/dc/game.chd\0")
            self.run_script(home, [FLATPAK_RUN, "org.flycast.Flycast"], DROIDDECK_RESOLUTION="4")
            self.run_script(home, DROIDDECK_PROC=str(Path(home) / "proc"))
            held = ini("config", "rend.Resolution")(file)
            (proc / "cmdline").write_bytes(b"/usr/bin/bash\0")
            self.run_script(home, DROIDDECK_PROC=str(Path(home) / "proc"))
            self.assertEqual(("1920", "960"), (held, ini("config", "rend.Resolution")(file)))

    def test_rmg_keeps_its_resolution_and_gets_back_one_set_before(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".config/RMG/mupen64plus.cfg", "[Video-GLideN64]\nUseNativeResolutionFactor = 4\n")
            Path(str(file) + ".droiddeck-resolution").write_text("0")
            self.run_script(home, ["/usr/bin/RMG"], DROIDDECK_RESOLUTION="2")
            self.assertEqual("0", ini("Video-GLideN64", "UseNativeResolutionFactor")(file))
            self.assertFalse(Path(str(file) + ".droiddeck-resolution").exists())
            self.run_script(home, ["/usr/bin/RMG"], DROIDDECK_RESOLUTION="3")
            self.assertEqual("0", ini("Video-GLideN64", "UseNativeResolutionFactor")(file))

    def test_a_yuzu_numbered_fork_gets_its_own_resolution_steps_and_no_overlay(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".config/yuzu/qt-config.ini", "[Renderer]\nresolution_setup\\default=true\nresolution_setup=2\n\n[UI]\n")
            self.place(home, ".config/yuzu/.droiddeck-tuned-yuzu", "")
            self.run_script(home, ["/usr/bin/yuzu"], DROIDDECK_RESOLUTION="2", DROIDDECK_SHOW_FPS="true")
            during = (ini("Renderer", "resolution_setup")(file), ini("UI", "UIGameList\\show_perf_overlay")(file))
            self.run_script(home)
            self.assertEqual(("4", None), during)
            self.assertEqual(("2", "true"), (ini("Renderer", "resolution_setup")(file), ini("Renderer", "resolution_setup\\default")(file)))

    def test_an_overlay_set_on_another_fork_before_is_taken_back(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, ".config/citron/qt-config.ini", "[UI]\nUIGameList\\show_perf_overlay\\default=false\nUIGameList\\show_perf_overlay=true\n")
            Path(str(file) + ".droiddeck-show-fps").write_text("false")
            self.run_script(home)
            self.assertEqual("false", ini("UI", "UIGameList\\show_perf_overlay")(file))

    def test_an_eden_game_that_overrides_the_setting_gets_the_value_in_its_own_file_and_its_own_back(self):
        with tempfile.TemporaryDirectory() as home:
            main = self.place(home, ".config/eden/qt-config.ini", "[System]\nuse_docked_mode\\default=true\nuse_docked_mode=1\n")
            game = self.place(home, ".config/eden/custom/0100F2C0115B6000.ini",
                              "[System]\nuse_docked_mode\\use_global=false\nuse_docked_mode\\default=false\nuse_docked_mode=1\n")
            other = self.place(home, ".config/eden/custom/01006A800016E000.ini", "[Renderer]\nresolution_setup\\use_global=true\n")
            before = other.read_text()
            self.run_script(home, ["/usr/bin/eden"], DROIDDECK_CONSOLE_MODE="handheld")
            during = (ini("System", "use_docked_mode")(main), ini("System", "use_docked_mode")(game), ini("System", "use_docked_mode\\use_global")(game))
            self.run_script(home)
            after = (ini("System", "use_docked_mode")(main), ini("System", "use_docked_mode")(game))
            self.assertEqual(before, other.read_text())
        self.assertEqual(("0", "0", "false"), during)
        self.assertEqual(("1", "1"), after)

    def test_a_file_that_cannot_take_the_value_leaves_the_next_ones_to_get_it(self):
        with tempfile.TemporaryDirectory() as home:
            self.place(home, ".config/Ryujinx/Config.json", "[]\n")
            game = self.place(home, ".config/Ryujinx/games/0100f2c0115b6000/Config.json", '{"res_scale": 1}\n')
            out = self.run_script(home, ["/usr/bin/Ryujinx"], DROIDDECK_RESOLUTION="3")
            self.assertEqual(3, json_value("res_scale")(game))
            self.assertIn("left alone: TypeError", out.stdout)

    def test_a_value_that_could_not_be_put_back_is_tried_again(self):
        with tempfile.TemporaryDirectory() as home:
            file = self.place(home, "game.ini", "[GPU]\nResolutionScale = 4\n")
            marker = Path(str(file) + ".droiddeck-test")
            marker.write_text("2")
            def fail(_):
                raise OSError("disk full")
            with self.assertRaises(OSError):
                NS["chosen"](str(file), "test", "4", "", "1", fail, "test")
            self.assertTrue(marker.exists())
            NS["chosen"](str(file), "test", "4", "", "1", lambda v: NS["ini_set"](str(file), "GPU", "ResolutionScale", v), "test")
            self.assertEqual(("2", False), (ini("GPU", "ResolutionScale")(file), marker.exists()))


if __name__ == "__main__":
    unittest.main()
