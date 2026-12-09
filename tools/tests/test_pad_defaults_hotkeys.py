from pathlib import Path
import subprocess
import sys
import tempfile
import tomllib
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"
SIMPLE64 = "io.github.simple64.simple64"
PPSSPP = "org.ppsspp.PPSSPP"
FLYCAST = "org.flycast.Flycast"
XEMU = "app.xemu.xemu"


def section(path, name):
    lines = Path(path).read_text().splitlines()
    out = {}
    for line in lines[lines.index(f"[{name}]") + 1:]:
        if line.startswith("["):
            break
        if "=" in line:
            k, v = line.split("=", 1)
            out.setdefault(k.strip(), []).append(v.strip())
    return out


class PadDefaultsHotkeysTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.home = Path(self.temp.name)

    def run_script(self):
        env = {"PATH": "/usr/bin:/bin", "HOME": str(self.home)}
        out = subprocess.run([sys.executable, str(SCRIPT)], env=env, capture_output=True, text=True, timeout=60)
        self.assertEqual(0, out.returncode, out.stderr)
        self.assertNotIn("keys_", out.stdout)
        return out.stdout

    def write(self, relative, text):
        path = self.home / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text)
        return path

    def flatpak(self, app_id, relative, data=False):
        (self.home / ".local/share/flatpak/app" / app_id).mkdir(parents=True, exist_ok=True)
        return self.home / ".var/app" / app_id / ("data" if data else "config") / relative

    def test_duckstation_and_armsx2_first_setup_binds_the_preset_keys(self):
        self.run_script()
        duck = section(self.home / ".config/duckstation/settings.ini", "Hotkeys")
        self.assertEqual(["Keyboard/Escape", "SDL-0/Guide"], duck["OpenPauseMenu"])
        self.assertEqual({"SaveSelectedSaveState": ["Keyboard/F2"], "LoadSelectedSaveState": ["Keyboard/F1"],
                          "FastForward": ["Keyboard/Tab"], "Screenshot": ["Keyboard/F10"]},
                         {k: v for k, v in duck.items() if k != "OpenPauseMenu"})
        ps2 = section(self.home / ".config/ARMSX2/inis/PCSX2.ini", "Hotkeys")
        self.assertEqual({"SaveStateToSlot": ["Keyboard/F1"], "LoadStateFromSlot": ["Keyboard/F3"],
                          "ToggleTurbo": ["Keyboard/Tab"], "Screenshot": ["Keyboard/F8"]},
                         {k: v for k, v in ps2.items() if k != "OpenPauseMenu"})

    def test_a_key_the_user_bound_is_kept_and_a_taken_key_is_not_bound_twice(self):
        ini = self.write(".config/duckstation/settings.ini",
                         "[Main]\nSetupWizardIncomplete = false\nInhibitScreensaver = false\n\n"
                         "[Hotkeys]\nFastForward = Keyboard/Backspace\nTogglePause = Keyboard/F2\n\n"
                         "[Pad1]\nType = AnalogController\nUp = SDL-0/DPadUp\n")
        self.run_script()
        keys = section(ini, "Hotkeys")
        self.assertEqual(["Keyboard/Backspace"], keys["FastForward"])
        self.assertEqual(["Keyboard/F2"], keys["TogglePause"])
        self.assertNotIn("SaveSelectedSaveState", keys)
        self.assertEqual((["Keyboard/F1"], ["Keyboard/F10"]), (keys["LoadSelectedSaveState"], keys["Screenshot"]))

    def test_a_key_the_user_cleared_later_stays_cleared(self):
        self.run_script()
        ini = self.home / ".config/duckstation/settings.ini"
        ini.write_text("\n".join(l for l in ini.read_text().splitlines() if not l.startswith("Screenshot")) + "\n")
        before = ini.read_text()
        self.run_script()
        self.assertEqual(before, ini.read_text())

    def test_melonds_holds_fast_forward_on_space_unless_a_key_is_set(self):
        self.run_script()
        toml = self.home / ".config/melonDS/melonDS.toml"
        self.assertEqual(32, tomllib.loads(toml.read_text())["Instance0"]["Keyboard"]["HK_FastForward"])

        (toml.parent / ".droiddeck-tuned-hotkeys").unlink()
        toml.write_text(toml.read_text().replace("HK_FastForward = 32", "HK_FastForward = 65"))
        self.run_script()
        self.assertEqual(65, tomllib.loads(toml.read_text())["Instance0"]["Keyboard"]["HK_FastForward"])

        (toml.parent / ".droiddeck-tuned-hotkeys").unlink()
        toml.write_text(toml.read_text().replace("HK_FastForward = 65", "HK_FastForward = -1\nA = 32"))
        self.run_script()
        self.assertEqual(-1, tomllib.loads(toml.read_text())["Instance0"]["Keyboard"]["HK_FastForward"])

    def test_simple64_gets_f3_for_screenshot_and_f4_for_the_speed_limiter(self):
        cfg = self.flatpak(SIMPLE64, "mupen64plus/mupen64plus.cfg")
        out = self.run_script()
        self.assertIn("simple64", out)
        self.assertEqual({"Version": ["1"], "Kbd Mapping Screenshot": ["284"], "Kbd Mapping Speed Limiter Toggle": ["285"]},
                         section(cfg, "CoreEvents"))

        cfg.write_text("[CoreEvents]\n\nVersion = 1\nKbd Mapping Stop = 27\nKbd Mapping Screenshot = 293\n"
                       "Kbd Mapping Speed Limiter Toggle = 121\n\n[Core]\nVersion = 1.01\n")
        self.run_script()
        keys = section(cfg, "CoreEvents")
        self.assertEqual((["284"], ["285"], ["27"]),
                         (keys["Kbd Mapping Screenshot"], keys["Kbd Mapping Speed Limiter Toggle"], keys["Kbd Mapping Stop"]))
        self.assertEqual(["1.01"], section(cfg, "Core")["Version"])

    def test_simple64_keys_the_user_changed_are_kept(self):
        cfg = self.flatpak(SIMPLE64, "mupen64plus/mupen64plus.cfg")
        self.write(cfg.relative_to(self.home), "[CoreEvents]\n\nVersion = 1\nKbd Mapping Screenshot = 112\n"
                                               "Kbd Mapping Speed Limiter Toggle = 121\nKbd Mapping Fullscreen = 285\n")
        self.run_script()
        keys = section(cfg, "CoreEvents")
        self.assertEqual((["112"], ["121"]), (keys["Kbd Mapping Screenshot"], keys["Kbd Mapping Speed Limiter Toggle"]))

    def test_ppsspp_flatpak_gets_the_pad_and_the_keys(self):
        ini = self.flatpak(PPSSPP, "ppsspp/PSP/SYSTEM/controls.ini")
        self.run_script()
        for path in (ini, self.home / ".config/ppsspp/PSP/SYSTEM/controls.ini"):
            keys = section(path, "ControlMapping")
            self.assertEqual((["1-132"], ["1-134"], ["1-61"], ["1-138"]),
                             (keys["Save State"], keys["Load State"], keys["Fast-forward"], keys["Screenshot"]), path)
            self.assertEqual(["1-54,10-189"], keys["Cross"])

    def test_ppsspp_fills_only_the_controls_the_user_left_empty(self):
        ini = self.write(".config/ppsspp/PSP/SYSTEM/controls.ini",
                         "[ControlMapping]\nCross = 1-54\nSave State = \nLoad State = 1-140\nRewind = 1-61,10-190\nScreenshot = \n")
        self.run_script()
        keys = section(ini, "ControlMapping")
        self.assertEqual((["1-132"], ["1-140"], ["1-138"], ["1-61,10-190"]),
                         (keys["Save State"], keys["Load State"], keys["Screenshot"], keys["Rewind"]))
        self.assertNotIn("Fast-forward", keys)

    def test_ppsspp_file_with_a_byte_order_mark_gains_the_keys_in_its_own_section(self):
        ini = self.flatpak(PPSSPP, "ppsspp/PSP/SYSTEM/controls.ini")
        ini.parent.mkdir(parents=True)
        ini.write_bytes("\ufeff[ControlMapping]\nCross = 1-54,10-189\nPause = 1-111,10-4\n".encode())
        self.run_script()
        text = ini.read_text()
        self.assertTrue(text.startswith("\ufeff[ControlMapping]\n"), text[:30])
        self.assertEqual(1, text.count("[ControlMapping]"))
        keys = section(self.write("copy.ini", text.removeprefix("\ufeff")), "ControlMapping")
        self.assertEqual((["1-132"], ["1-134"], ["1-61"], ["1-138"], ["1-54,10-189"]),
                         (keys["Save State"], keys["Load State"], keys["Fast-forward"], keys["Screenshot"], keys["Cross"]))
        self.run_script()
        self.assertEqual(text, ini.read_text())

    def test_flycast_keeps_its_keyboard_and_gains_save_and_load(self):
        emu = self.flatpak(FLYCAST, "flycast/emu.cfg")
        self.run_script()
        cfg = emu.parent / "mappings/SDL_Keyboard.cfg"
        binds = section(cfg, "digital")
        self.assertEqual([f"bind{i}" for i in range(21)], list(binds))
        values = [v[0] for v in binds.values()]
        for expected in ("44:btn_fforward", "69:btn_screenshot", "43:btn_menu", "59:btn_quick_save", "61:btn_jump_state"):
            self.assertIn(expected, values)
        self.assertEqual(["4"], section(cfg, "emulator")["version"])

    def test_flycast_keyboard_file_the_user_removed_comes_back(self):
        emu = self.flatpak(FLYCAST, "flycast/emu.cfg")
        self.run_script()
        cfg = emu.parent / "mappings/SDL_Keyboard.cfg"
        cfg.unlink()
        self.run_script()
        self.assertIn("59:btn_quick_save", [v[0] for v in section(cfg, "digital").values()])

    def test_flycast_flatpak_keeps_its_screenshots(self):
        dirs = self.flatpak(FLYCAST, "user-dirs.dirs")
        self.assertIn("screenshots go to", self.run_script())
        self.assertEqual('XDG_PICTURES_DIR="$HOME/.var/app/org.flycast.Flycast/data/flycast/screenshots"\n', dirs.read_text())
        self.assertTrue((self.home / ".var/app" / FLYCAST / "data/flycast/screenshots").is_dir())
        dirs.write_text('XDG_PICTURES_DIR="$HOME/Pictures"\n')
        self.assertNotIn("screenshots go to", self.run_script())
        self.assertEqual('XDG_PICTURES_DIR="$HOME/Pictures"\n', dirs.read_text())

    def test_flycast_flatpak_keeps_pictures_when_the_desktop_made_the_hosts_folder_file(self):
        self.flatpak(FLYCAST, "flycast/emu.cfg")
        overrides = self.home / ".local/share/flatpak/overrides" / FLYCAST
        overrides.parent.mkdir(parents=True)
        overrides.write_text("[Context]\nfilesystems=xdg-download;\npersistent=.mydata;\n\n[Environment]\nA=1\n")
        self.assertIn("screenshots in the desktop's Pictures folder", self.run_script())
        text = overrides.read_text()
        self.assertIn("filesystems=xdg-download;xdg-pictures;\n", text)
        self.assertIn("persistent=.mydata;\n", text)
        self.assertIn("[Environment]\nA=1\n", text)
        self.assertNotIn("screenshots in the desktop's Pictures folder", self.run_script())
        self.assertEqual(text, overrides.read_text())

    def test_flycast_without_its_flatpak_gets_no_folder_file(self):
        self.write(".config/flycast/emu.cfg", "")
        self.run_script()
        self.assertFalse((self.home / ".var/app" / FLYCAST).exists())

    def test_flycast_file_of_the_user_gains_only_free_keys(self):
        emu = self.flatpak(FLYCAST, "flycast/emu.cfg")
        cfg = self.write((emu.parent / "mappings/SDL_Keyboard.cfg").relative_to(self.home),
                         "[digital]\nbind0 = 27:btn_a\nbind1 = 59:btn_b\n\n[emulator]\nmapping_name = Keyboard\nversion = 4\n")
        self.run_script()
        self.assertEqual({"bind0": ["27:btn_a"], "bind1": ["59:btn_b"], "bind2": ["61:btn_jump_state"]}, section(cfg, "digital"))
        before = cfg.read_text()
        self.run_script()
        self.assertEqual(before, cfg.read_text())

    def test_dolphin_saves_on_insert_beside_its_own_key(self):
        ini = self.write(".config/dolphin-emu/Hotkeys.ini",
                         "[Hotkeys]\nLoad State/Load State Slot 1 = F1\nSave State/Save State Slot 1 = @(Shift+F1)\n")
        self.run_script()
        keys = section(ini, "Hotkeys")
        self.assertEqual(["@(Shift+F1) | Insert"], keys["Save State/Save State Slot 1"])
        self.assertEqual(["F1"], keys["Load State/Load State Slot 1"])

    def test_dolphin_keeps_a_save_key_of_the_user_and_an_insert_already_in_use(self):
        ini = self.write(".config/dolphin-emu/Hotkeys.ini", "[Hotkeys]\nSave State/Save State Slot 1 = F6\n")
        self.run_script()
        self.assertEqual(["F6"], section(ini, "Hotkeys")["Save State/Save State Slot 1"])

        (ini.parent / ".droiddeck-tuned-hotkeys").unlink()
        ini.write_text("[Hotkeys]\nGeneral/Toggle Pause = Insert\nSave State/Save State Slot 1 = @(Shift+F1)\n")
        self.run_script()
        self.assertEqual(["@(Shift+F1)"], section(ini, "Hotkeys")["Save State/Save State Slot 1"])

    def test_xemu_names_the_snapshot_f5_loads(self):
        toml = self.flatpak(XEMU, "xemu/xemu/xemu.toml", data=True)
        self.run_script()
        general = tomllib.loads(toml.read_text())["general"]
        self.assertEqual("quick", general["snapshots"]["shortcuts"]["f5"])
        self.assertFalse(general["show_welcome"])
        self.assertEqual(str(toml.parent / "screenshots"), general["screenshot_dir"])
        self.assertTrue((toml.parent / "screenshots").is_dir())

    def test_xemu_keeps_a_snapshot_the_user_named(self):
        toml = self.flatpak(XEMU, "xemu/xemu/xemu.toml", data=True)
        self.write(toml.relative_to(self.home), "[general]\nshow_welcome = false\n\n[general.snapshots.shortcuts]\nf5 = 'boss'\nf6 = 'town'\n")
        self.run_script()
        general = tomllib.loads(toml.read_text())["general"]
        self.assertEqual({"f5": "boss", "f6": "town"}, general["snapshots"]["shortcuts"])
        self.assertEqual(str(toml.parent / "screenshots"), general["screenshot_dir"])

    def test_xemu_keeps_the_screenshot_folder_the_user_chose(self):
        toml = self.flatpak(XEMU, "xemu/xemu/xemu.toml", data=True)
        self.write(toml.relative_to(self.home), "[general]\nscreenshot_dir = '/root/Pictures'\n")
        self.run_script()
        self.assertEqual("/root/Pictures", tomllib.loads(toml.read_text())["general"]["screenshot_dir"])
        self.assertFalse((toml.parent / "screenshots").exists())


    def test_flycast_pictures_permission_the_user_took_away_stays_away(self):
        self.flatpak(FLYCAST, "flycast/emu.cfg")
        overrides = self.home / ".local/share/flatpak/overrides" / FLYCAST
        overrides.parent.mkdir(parents=True)
        overrides.write_text("[Context]\nfilesystems=!xdg-pictures;\n")
        self.assertNotIn("Pictures folder", self.run_script())
        self.assertEqual("[Context]\nfilesystems=!xdg-pictures;\n", overrides.read_text())

    def test_a_key_held_in_a_chord_is_not_bound_again(self):
        ini = self.home / "settings.ini"
        ini.write_text("[Hotkeys]\nOpenPauseMenu = Keyboard/Control & Keyboard/F2\n")
        source = SCRIPT.read_text().split("sys.stdout.reconfigure", 1)[0]
        ns = {"__name__": "pad_defaults"}
        exec(compile(source, str(SCRIPT), "exec"), ns)
        ns["bind_free"](str(ini), "Hotkeys", (("SaveSelectedSaveState", "Keyboard/F2"), ("LoadSelectedSaveState", "Keyboard/F1")), "DuckStation")
        text = ini.read_text()
        self.assertNotIn("SaveSelectedSaveState", text)
        self.assertIn("LoadSelectedSaveState = Keyboard/F1", text)

if __name__ == "__main__":
    unittest.main()
