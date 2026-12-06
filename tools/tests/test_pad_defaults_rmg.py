from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"
APP = "com.github.Rosalie241.RMG"
PROFILE = "Rosalie's Mupen GUI - Input Plugin Profile 0"
UNSET = f"""[Rosalie's Mupen GUI - Input Plugin]

Profiles = ""

[{PROFILE}]

PluggedIn = False
DeviceName = "None"
DeviceType = 0
A_InputType = "5"
A_Name = ""
A_Data = "0"
A_ExtraData = "0"

[Rsp-HLE]

Version = 1
"""


class PadDefaultsRmgTest(unittest.TestCase):
    def run_script(self, home):
        env = {"PATH": "/usr/bin:/bin", "HOME": str(home)}
        return subprocess.run([sys.executable, str(SCRIPT)], env=env, capture_output=True, text=True, timeout=60)

    def cfg(self, home):
        (Path(home) / ".local/share/flatpak/app" / APP).mkdir(parents=True, exist_ok=True)
        return Path(home) / ".var/app" / APP / "config/RMG/mupen64plus.cfg"

    def section(self, path, name):
        lines = path.read_text().splitlines()
        self.assertEqual(1, lines.count(f"[{name}]"))
        out = {}
        for line in lines[lines.index(f"[{name}]") + 1:]:
            if line.startswith("["):
                break
            if "=" in line:
                k, v = line.split("=", 1)
                out[k.strip()] = v.strip()
        return out

    def test_a_new_install_gets_player_1_on_the_first_gamepad(self):
        with tempfile.TemporaryDirectory() as home:
            cfg = self.cfg(home)
            out = self.run_script(home)
            pad = self.section(cfg, PROFILE)
        self.assertIn("RMG: Player 1 on the controller", out.stdout)
        self.assertEqual(("True", "2"), (pad["PluggedIn"], pad["DeviceType"]))
        self.assertEqual(('"0"', '"0"'), (pad["A_InputType"], pad["A_Data"]))
        self.assertEqual(('"1"', '"4"', '"1"'), (pad["ZTrigger_InputType"], pad["ZTrigger_Data"], pad["ZTrigger_ExtraData"]))
        self.assertEqual(('"1"', '"1"', '"0"'), (pad["AnalogStickUp_InputType"], pad["AnalogStickUp_Data"], pad["AnalogStickUp_ExtraData"]))
        self.assertEqual(('"1;0"', '"righty+;b"', '"3;1"', '"1;0"'),
                         tuple(pad[f"CButtonDown_{k}"] for k in ("InputType", "Name", "Data", "ExtraData")))
        self.assertEqual(('"1;1"', '"righty-;righttrigger+"', '"3;5"', '"0;1"'),
                         tuple(pad[f"CButtonUp_{k}"] for k in ("InputType", "Name", "Data", "ExtraData")))
        self.assertEqual(('"1;0"', '"rightx+;rightstick"', '"2;8"', '"1;0"'),
                         tuple(pad[f"CButtonRight_{k}"] for k in ("InputType", "Name", "Data", "ExtraData")))
        for control in ("A", "B", "Start", "DpadUp", "DpadDown", "DpadLeft", "DpadRight", "CButtonUp", "CButtonDown", "CButtonLeft",
                        "CButtonRight", "LeftShoulder", "RightShoulder", "ZTrigger", "AnalogStickUp", "AnalogStickDown",
                        "AnalogStickLeft", "AnalogStickRight"):
            counts = {len(pad[f"{control}_{k}"].strip('"').split(";")) for k in ("InputType", "Name", "Data", "ExtraData")}
            self.assertEqual(1, len(counts), control)

    def test_the_profile_rmg_saved_with_no_device_is_replaced(self):
        with tempfile.TemporaryDirectory() as home:
            cfg = self.cfg(home)
            cfg.parent.mkdir(parents=True)
            cfg.write_text(UNSET)
            self.run_script(home)
            pad = self.section(cfg, PROFILE)
            self.assertEqual("1", self.section(cfg, "Rsp-HLE")["Version"])
        self.assertEqual(("True", "2", '"0"'), (pad["PluggedIn"], pad["DeviceType"], pad["A_InputType"]))

    def test_a_device_the_user_chose_is_kept(self):
        with tempfile.TemporaryDirectory() as home:
            cfg = self.cfg(home)
            cfg.parent.mkdir(parents=True)
            cfg.write_text(UNSET.replace("DeviceType = 0", "DeviceType = 3").replace("PluggedIn = False", "PluggedIn = True"))
            out = self.run_script(home)
            pad = self.section(cfg, PROFILE)
        self.assertNotIn("RMG: Player 1", out.stdout)
        self.assertEqual(("3", '"5"'), (pad["DeviceType"], pad["A_InputType"]))

    def test_a_controller_unplugged_later_stays_unplugged(self):
        with tempfile.TemporaryDirectory() as home:
            cfg = self.cfg(home)
            self.run_script(home)
            cfg.write_text(UNSET)
            self.run_script(home)
            self.assertEqual(("False", "0"), tuple(self.section(cfg, PROFILE)[k] for k in ("PluggedIn", "DeviceType")))


if __name__ == "__main__":
    unittest.main()
