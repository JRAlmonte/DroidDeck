from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"
AZAHAR = "org.azahar_emu.Azahar"
PAD = "api:controller,engine:sdl,maptype:all,"


def section(path, name):
    lines = Path(path).read_text().splitlines()
    out = {}
    for line in lines[lines.index(f"[{name}]") + 1:]:
        if line.startswith("["):
            break
        if "=" in line:
            k, v = line.split("=", 1)
            out[k.strip()] = v.strip()
    return out


class PadDefaultsAzaharTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.home = Path(self.temp.name)
        (self.home / ".local/share/flatpak/app" / AZAHAR).mkdir(parents=True)
        self.qt = self.home / ".var/app" / AZAHAR / "config/azahar-emu/qt-config.ini"

    def run_script(self):
        env = {"PATH": "/usr/bin:/bin", "HOME": str(self.home)}
        out = subprocess.run([sys.executable, str(SCRIPT)], env=env, capture_output=True, text=True, timeout=60)
        self.assertEqual(0, out.returncode, out.stderr)
        self.assertNotIn("azahar_pad:", out.stdout)
        self.assertNotIn("keys_azahar:", out.stdout)
        return out.stdout

    def write(self, text):
        self.qt.parent.mkdir(parents=True, exist_ok=True)
        self.qt.write_text(text)

    def test_a_first_run_puts_player_one_on_the_controller(self):
        out = self.run_script()
        self.assertIn("Azahar: Player 1 on the controller", out)
        controls = section(self.qt, "Controls")
        self.assertEqual(f'"{PAD}button:1"', controls["profiles\\1\\button_a"])
        self.assertEqual(f'"{PAD}button:0"', controls["profiles\\1\\button_b"])
        self.assertEqual(f'"{PAD}button:11"', controls["profiles\\1\\button_up"])
        self.assertEqual(f'"{PAD}axis:4,direction:+,threshold:0.5"', controls["profiles\\1\\button_zl"])
        self.assertEqual(f'"{PAD}axis_x:0,axis_y:1,deadzone:0.1"', controls["profiles\\1\\circle_pad"])
        self.assertEqual(f'"{PAD}axis_x:2,axis_y:3,deadzone:0.1"', controls["profiles\\1\\c_stick"])
        self.assertEqual("false", controls["profiles\\1\\button_a\\default"])
        self.assertEqual("Default", controls["profiles\\1\\name"])
        self.assertEqual("1", controls["profiles\\size"])
        before = self.qt.read_text()
        self.assertNotIn("Azahar: Player 1", self.run_script())
        self.assertEqual(before, self.qt.read_text())

    def test_azahars_keyboard_default_is_replaced_and_its_other_settings_kept(self):
        self.write("[Controls]\nprofile=0\nprofile\\default=true\nprofiles\\1\\name=Default\n"
                   'profiles\\1\\button_a="code:65,engine:keyboard"\nprofiles\\1\\button_a\\default=true\n'
                   'profiles\\1\\motion_device="engine:motion_emu,update_period:100"\nprofiles\\size=1\n\n'
                   "[Layout]\nlayout_option=0\n")
        self.run_script()
        controls = section(self.qt, "Controls")
        self.assertEqual(f'"{PAD}button:1"', controls["profiles\\1\\button_a"])
        self.assertEqual("false", controls["profiles\\1\\button_a\\default"])
        self.assertEqual('"engine:motion_emu,update_period:100"', controls["profiles\\1\\motion_device"])
        self.assertEqual("1", controls["profiles\\size"])
        self.assertEqual(1, self.qt.read_text().count("profiles\\1\\button_a="))
        self.assertEqual("0", section(self.qt, "Layout")["layout_option"])

    def test_the_profile_azahar_plays_is_the_one_set_up(self):
        self.write("[Controls]\nprofile=1\nprofiles\\1\\name=Mine\n"
                   'profiles\\1\\button_a="button:3,engine:sdl,guid:abc,port:0"\nprofiles\\2\\name=Spare\nprofiles\\size=2\n')
        self.run_script()
        controls = section(self.qt, "Controls")
        self.assertEqual('"button:3,engine:sdl,guid:abc,port:0"', controls["profiles\\1\\button_a"])
        self.assertEqual(f'"{PAD}button:1"', controls["profiles\\2\\button_a"])
        self.assertEqual("Spare", controls["profiles\\2\\name"])
        self.assertEqual("2", controls["profiles\\size"])

    def test_a_pad_the_user_mapped_is_left_alone(self):
        text = ("[Controls]\nprofile=0\nprofiles\\1\\name=Default\n"
                'profiles\\1\\button_a="button:1,engine:sdl,guid:0300abc,port:0"\nprofiles\\1\\button_a\\default=false\nprofiles\\size=1\n')
        self.write(text)
        self.assertNotIn("Azahar: Player 1", self.run_script())
        self.assertEqual({"profile": "0", "profiles\\1\\name": "Default",
                          "profiles\\1\\button_a": '"button:1,engine:sdl,guid:0300abc,port:0"',
                          "profiles\\1\\button_a\\default": "false", "profiles\\size": "1"}, section(self.qt, "Controls"))
        self.assertTrue((self.qt.parent / ".droiddeck-pad").exists())

    def test_quick_save_quick_load_and_turbo_get_the_keys_the_3ds_preset_presses(self):
        out = self.run_script()
        self.assertIn("Azahar: keys for Quick Save, Quick Load, Toggle Turbo Mode", out)
        ui = section(self.qt, "UI")
        self.assertEqual("F1", ui["Shortcuts\\Main%20Window\\Quick%20Save\\KeySeq"])
        self.assertEqual("false", ui["Shortcuts\\Main%20Window\\Quick%20Save\\KeySeq\\default"])
        self.assertEqual("F12", ui["Shortcuts\\Main%20Window\\Quick%20Load\\KeySeq"])
        self.assertEqual("Tab", ui["Shortcuts\\Main%20Window\\Toggle%20Turbo%20Mode\\KeySeq"])
        self.assertNotIn("Shortcuts\\Main%20Window\\Capture%20Screenshot\\KeySeq", ui)

    def test_keys_of_the_user_are_kept_and_a_taken_key_is_not_bound_twice(self):
        self.write("[UI]\nShortcuts\\Main%20Window\\Quick%20Save\\KeySeq\\default=false\n"
                   "Shortcuts\\Main%20Window\\Quick%20Save\\KeySeq=F7\n"
                   "Shortcuts\\Main%20Window\\Fullscreen\\KeySeq\\default=false\n"
                   "Shortcuts\\Main%20Window\\Fullscreen\\KeySeq=F12\n")
        self.run_script()
        ui = section(self.qt, "UI")
        self.assertEqual("F7", ui["Shortcuts\\Main%20Window\\Quick%20Save\\KeySeq"])
        self.assertNotIn("Shortcuts\\Main%20Window\\Quick%20Load\\KeySeq", ui)
        self.assertEqual("Tab", ui["Shortcuts\\Main%20Window\\Toggle%20Turbo%20Mode\\KeySeq"])


if __name__ == "__main__":
    unittest.main()
