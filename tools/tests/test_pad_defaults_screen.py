from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"


class PadDefaultsScreenTest(unittest.TestCase):
    def run_script(self, home, **env):
        full = {"PATH": "/usr/bin:/bin", "HOME": str(home), **env}
        return subprocess.run([sys.executable, str(SCRIPT)], env=full, capture_output=True, text=True, timeout=60)

    def section(self, path, name):
        lines = path.read_text().splitlines()
        start = lines.index(f"[{name}]") + 1
        out = {}
        for line in lines[start:]:
            if line.startswith("["):
                break
            if "=" in line:
                k, v = line.split("=", 1)
                out[k.strip()] = v.strip()
        return out

    def test_a_ds_layout_is_written_for_the_game_and_put_back_after(self):
        with tempfile.TemporaryDirectory() as home:
            toml = Path(home) / ".config/melonDS/melonDS.toml"
            self.run_script(home)
            before = self.section(toml, "Instance0.Window0")
            self.run_script(home, DROIDDECK_DS_LAYOUT="1", DROIDDECK_DS_SIZING="4", DROIDDECK_DS_SWAP="true")
            during = self.section(toml, "Instance0.Window0")
            self.run_script(home)
            after = self.section(toml, "Instance0.Window0")
        self.assertEqual(("1", "4", "true"), (during["ScreenLayout"], during["ScreenSizing"], during["ScreenSwap"]))
        self.assertEqual(before["ScreenLayout"], after["ScreenLayout"])
        self.assertEqual(before["ScreenSizing"], after["ScreenSizing"])
        self.assertEqual("false", after["ScreenSwap"])

    def test_bytes_that_are_not_utf8_stay_as_they_were(self):
        with tempfile.TemporaryDirectory() as home:
            toml = Path(home) / ".config/melonDS/melonDS.toml"
            self.run_script(home)
            name = b'LastROMFolder = "/root/ROMs/nds/Pok\xe9mon"\n'
            toml.write_bytes(toml.read_bytes() + name)
            out = self.run_script(home, DROIDDECK_DS_LAYOUT="1")
            self.assertIn("melonDS screen layout: 1", out.stdout)
            self.assertIn(name, toml.read_bytes())

    def test_a_value_melonds_does_not_have_is_ignored(self):
        with tempfile.TemporaryDirectory() as home:
            toml = Path(home) / ".config/melonDS/melonDS.toml"
            self.run_script(home)
            before = self.section(toml, "Instance0.Window0")["ScreenSizing"]
            self.run_script(home, DROIDDECK_DS_SIZING="3")
            self.assertEqual(before, self.section(toml, "Instance0.Window0")["ScreenSizing"])

    def test_azahar_gets_the_layout_with_its_default_flag_and_loses_it_again(self):
        with tempfile.TemporaryDirectory() as home:
            qt = Path(home) / ".var/app/org.azahar_emu.Azahar/config/azahar-emu/qt-config.ini"
            qt.parent.mkdir(parents=True)
            qt.write_text("[Layout]\nlayout_option\\default=true\nlayout_option=0\nswap_screen\\default=true\nswap_screen=false\n\n[Renderer]\nresolution_factor=2\n")
            self.run_script(home, DROIDDECK_3DS_LAYOUT="3", DROIDDECK_3DS_SWAP="true")
            during = self.section(qt, "Layout")
            renderer = self.section(qt, "Renderer")
            self.run_script(home)
            after = self.section(qt, "Layout")
        self.assertEqual({"layout_option\\default": "false", "layout_option": "3", "swap_screen\\default": "false", "swap_screen": "true"}, during)
        self.assertEqual("2", renderer["resolution_factor"])
        self.assertEqual({"layout_option\\default": "true", "layout_option": "0", "swap_screen\\default": "true", "swap_screen": "false"}, after)

    def test_an_arranged_3ds_screen_is_fitted_to_the_session_in_full_screen_and_put_back_after(self):
        with tempfile.TemporaryDirectory() as home:
            qt = Path(home) / ".config/azahar-emu/qt-config.ini"
            qt.parent.mkdir(parents=True)
            qt.write_text("[Layout]\nlayout_option\\default=true\nlayout_option=0\n\n[UI]\nfullscreen\\default=true\nfullscreen=false\n")
            self.run_script(home, DD_WIDTH="1920", DD_HEIGHT="1080", DROIDDECK_3DS_LAYOUT="6",
                            DROIDDECK_3DS_CUSTOM="2400,1080,0,0,1500,900,1600,540,720,540")
            during = self.section(qt, "Layout")
            ui = self.section(qt, "UI")
            self.run_script(home)
            after = self.section(qt, "Layout")
            ui_after = self.section(qt, "UI")
        self.assertEqual("6", during["layout_option"])
        self.assertEqual(("0", "108", "1200", "720"), tuple(during[f"custom_top_{k}"] for k in ("x", "y", "width", "height")))
        self.assertEqual(("1280", "540", "576", "432"), tuple(during[f"custom_bottom_{k}"] for k in ("x", "y", "width", "height")))
        self.assertEqual("true", ui["fullscreen"])
        self.assertEqual(("0", "true"), (after["layout_option"], after["layout_option\\default"]))
        self.assertEqual(("800", "true"), (after["custom_top_width"], after["custom_top_width\\default"]))
        self.assertEqual(("false", "true"), (ui_after["fullscreen"], ui_after["fullscreen\\default"]))

    def test_a_3ds_game_plays_in_full_screen_and_azahar_opened_alone_keeps_its_window(self):
        with tempfile.TemporaryDirectory() as home:
            qt = Path(home) / ".var/app/org.azahar_emu.Azahar/config/azahar-emu/qt-config.ini"
            qt.parent.mkdir(parents=True)
            qt.write_text("[UI]\nfullscreen\\default=true\nfullscreen=false\n")
            run = lambda *args: subprocess.run([sys.executable, str(SCRIPT), "--launch", *args],
                                               env={"PATH": "/usr/bin:/bin", "HOME": home}, capture_output=True, text=True, timeout=60)
            run("/usr/local/bin/droiddeck-flatpak-run", "org.azahar_emu.Azahar", "/root/ROMs/3ds/game.3ds")
            during = self.section(qt, "UI")
            run("/usr/local/bin/droiddeck-flatpak-run", "org.azahar_emu.Azahar")
            alone = self.section(qt, "UI")
        self.assertEqual("true", during["fullscreen"])
        self.assertEqual(("false", "true"), (alone["fullscreen"], alone["fullscreen\\default"]))

    def test_a_custom_3ds_layout_without_its_screens_is_not_written(self):
        with tempfile.TemporaryDirectory() as home:
            qt = Path(home) / ".config/azahar-emu/qt-config.ini"
            qt.parent.mkdir(parents=True)
            qt.write_text("[Layout]\nlayout_option\\default=true\nlayout_option=0\n")
            self.run_script(home, DD_WIDTH="1920", DD_HEIGHT="1080", DROIDDECK_3DS_LAYOUT="6", DROIDDECK_3DS_CUSTOM="2400,1080,0,0")
            self.assertEqual("0", self.section(qt, "Layout")["layout_option"])

    def test_azahar_that_never_ran_is_left_alone(self):
        with tempfile.TemporaryDirectory() as home:
            self.run_script(home, DROIDDECK_3DS_LAYOUT="3")
            self.assertFalse((Path(home) / ".config/azahar-emu/qt-config.ini").exists())

    def test_duckstation_aspect_and_retroarch_integer_scaling_follow_the_game(self):
        with tempfile.TemporaryDirectory() as home:
            self.run_script(home)
            ini = Path(home) / ".config/duckstation/settings.ini"
            cfg = Path(home) / ".config/retroarch/retroarch.cfg"
            self.run_script(home, DROIDDECK_PS1_ASPECT="16:9", DROIDDECK_RA_INTEGER="true")
            aspect = self.section(ini, "Display").get("AspectRatio")
            integer = [l for l in cfg.read_text().splitlines() if l.startswith("video_scale_integer")]
            self.run_script(home)
            after = self.section(ini, "Display").get("AspectRatio")
            integer_after = [l for l in cfg.read_text().splitlines() if l.startswith("video_scale_integer")]
        self.assertEqual("16:9", aspect)
        self.assertEqual(['video_scale_integer = "true"'], integer)
        self.assertEqual("Auto (Game Native)", after)
        self.assertEqual(['video_scale_integer = "false"'], integer_after)

    def test_the_ps1_pad_and_retroarch_stick_follow_the_game(self):
        with tempfile.TemporaryDirectory() as home:
            self.run_script(home)
            ini = Path(home) / ".config/duckstation/settings.ini"
            cfg = Path(home) / ".config/retroarch/retroarch.cfg"
            before = self.section(ini, "Pad1")["Type"]
            self.run_script(home, DROIDDECK_PS1_PAD="DigitalController", DROIDDECK_RA_ANALOG_DPAD="1")
            during = self.section(ini, "Pad1")["Type"]
            stick = [l for l in cfg.read_text().splitlines() if l.startswith("input_player1_analog_dpad_mode")]
            self.run_script(home)
            after = self.section(ini, "Pad1")["Type"]
            stick_after = [l for l in cfg.read_text().splitlines() if l.startswith("input_player1_analog_dpad_mode")]
        self.assertEqual("DigitalController", during)
        self.assertEqual(['input_player1_analog_dpad_mode = "1"'], stick)
        self.assertEqual(before, after)
        self.assertEqual(['input_player1_analog_dpad_mode = "0"'], stick_after)


    def test_a_games_setting_is_not_taken_back_under_a_running_emulator(self):
        source = SCRIPT.read_text().split("sys.stdout.reconfigure", 1)[0]
        with tempfile.TemporaryDirectory() as home:
            ns = {"__name__": "pad_defaults"}
            exec(compile(source, str(SCRIPT), "exec"), ns)
            cfg = Path(home) / "retroarch.cfg"
            cfg.write_text('video_scale_integer = "false"\n')
            def step(wanted, up):
                ns["running"] = lambda program: up and program == "retroarch"
                ns["chosen"](str(cfg), "integer-scale", ns["cfg_get"](str(cfg), "video_scale_integer"), wanted, "false",
                             lambda v: ns["cfg_set"](str(cfg), "video_scale_integer", v), "RetroArch integer scaling", ("retroarch",))
                return ns["cfg_get"](str(cfg), "video_scale_integer")
            self.assertEqual("true", step("true", False))
            self.assertEqual("true", step("", True))
            self.assertEqual("false", step("", False))

if __name__ == "__main__":
    unittest.main()
