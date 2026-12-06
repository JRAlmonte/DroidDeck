from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"
EDEN = "dev.eden_emu.eden"
KEYBOARD = """[Controls]
player_0_type\\default=true
player_0_type=0
player_0_button_a\\default=false
player_0_button_a="engine:keyboard,code:67,toggle:0"
player_0_button_b\\default=false
player_0_button_b="engine:keyboard,code:88,toggle:0"

[UI]
calloutFlags=1
"""


class PadDefaultsSwitchPadTest(unittest.TestCase):
    def run_script(self, home, proc=None):
        env = {"PATH": "/usr/bin:/bin", "HOME": str(home)}
        if proc:
            env["DROIDDECK_PROC"] = str(proc)
        return subprocess.run([sys.executable, str(SCRIPT)], env=env, capture_output=True, text=True, timeout=60)

    def controls(self, path):
        lines = path.read_text().splitlines()
        self.assertEqual(1, lines.count("[Controls]"))
        out = {}
        for line in lines[lines.index("[Controls]") + 1:]:
            if line.startswith("["):
                break
            if "=" in line:
                k, v = line.split("=", 1)
                out[k] = v
        return out

    def eden(self, home):
        (Path(home) / ".local/share/flatpak/app" / EDEN).mkdir(parents=True)
        return Path(home) / ".var/app" / EDEN / "config/eden/qt-config.ini"

    def test_a_flatpak_eden_on_the_keyboard_gets_player_1_on_the_pad(self):
        with tempfile.TemporaryDirectory() as home:
            qt = self.eden(home)
            qt.parent.mkdir(parents=True)
            qt.write_text(KEYBOARD)
            self.run_script(home)
            pad = self.controls(qt)
            self.assertIn("calloutFlags=1", qt.read_text())
        self.assertTrue(pad["player_0_button_a"].startswith('"engine:sdl,port:0,guid:030000005e0400008e02000010010000,button:1'))
        self.assertEqual(("false", "true"), (pad["player_0_button_a\\default"], pad["player_0_connected"]))

    def test_a_flatpak_eden_that_never_ran_starts_on_the_pad(self):
        with tempfile.TemporaryDirectory() as home:
            qt = self.eden(home)
            self.run_script(home)
            self.assertIn("engine:sdl", self.controls(qt)["player_0_button_a"])

    def test_another_programs_settings_get_no_switch_pad(self):
        with tempfile.TemporaryDirectory() as home:
            qt = Path(home) / ".config/azahar-emu/qt-config.ini"
            qt.parent.mkdir(parents=True)
            qt.write_text("[Controls]\nprofiles\\1\\button_a=\"code:65\"\n")
            self.run_script(home)
            self.assertNotIn("player_0", qt.read_text())

    def test_a_pad_the_user_mapped_is_kept(self):
        with tempfile.TemporaryDirectory() as home:
            qt = self.eden(home)
            qt.parent.mkdir(parents=True)
            qt.write_text(KEYBOARD.replace("engine:keyboard,code:67,toggle:0", "engine:sdl,port:1,guid:0300,button:3"))
            self.run_script(home)
            self.assertEqual('"engine:sdl,port:1,guid:0300,button:3"', self.controls(qt)["player_0_button_a"])


class PadDefaultsRetroArchCacheTest(unittest.TestCase):
    def run_script(self, home, proc):
        env = {"PATH": "/usr/bin:/bin", "HOME": str(home), "DROIDDECK_PROC": str(proc)}
        return subprocess.run([sys.executable, str(SCRIPT)], env=env, capture_output=True, text=True, timeout=60)

    def test_copies_a_killed_run_left_are_removed_unless_retroarch_runs(self):
        with tempfile.TemporaryDirectory() as home:
            cache = Path(home) / ".cache/retroarch"
            (cache / ".extract-0").mkdir(parents=True)
            (cache / ".extract-0/Game.pce").write_bytes(b"rom")
            (cache / "Game (J).pce").write_bytes(b"rom")
            proc = Path(home) / "proc"
            (proc / "41").mkdir(parents=True)
            (proc / "41/comm").write_text("retroarch\n")
            self.run_script(home, proc)
            self.assertEqual(2, len(list(cache.iterdir())))
            (proc / "41/comm").write_text("bash\n")
            self.run_script(home, proc)
            self.assertEqual([], list(cache.iterdir()))


if __name__ == "__main__":
    unittest.main()
