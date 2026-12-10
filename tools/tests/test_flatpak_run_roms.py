import os
import re
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

BIN = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin"


class FlatpakRunRomsTest(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp, True)
        self.tools = self.tmp / "tools"
        self.tools.mkdir()
        self.log = self.tmp / "args"
        flatpak = self.tools / "flatpak"
        flatpak.write_text('#!/bin/sh\n[ "$1" = info ] && exit 0\nprintf "%%s\\n" "$@" > %s\n' % self.log)
        flatpak.chmod(0o755)

    def run_script(self, *args):
        env = {k: v for k, v in os.environ.items() if k not in ("DBUS_SESSION_BUS_ADDRESS", "GAMESCOPE_WAYLAND_DISPLAY", "DD_INSIDE")}
        env.update(PATH="%s:%s" % (self.tools, env.get("PATH", "/usr/bin:/bin")), DBUS_SESSION_BUS_ADDRESS="unix:path=/dev/null")
        result = subprocess.run(["bash", str(BIN / "droiddeck-flatpak-run"), *args], env=env, capture_output=True, text=True, timeout=30)
        self.assertEqual(0, result.returncode, result.stderr)
        return self.log.read_text().splitlines()

    def test_a_game_from_the_roms_folder_lets_the_app_read_that_folder(self):
        args = self.run_script("org.azahar_emu.Azahar", "/root/ROMs/3ds/Game.cci")
        self.assertEqual(["run", "--filesystem=/root/ROMs", "org.azahar_emu.Azahar", "/root/ROMs/3ds/Game.cci"], args)

    def test_an_emulator_started_without_a_game_reads_the_folder_its_settings_point_at(self):
        self.assertEqual(["run", "--filesystem=/root/ROMs", "app.xemu.xemu"], self.run_script("app.xemu.xemu"))
        self.assertEqual(["run", "--filesystem=/root/ROMs", "--command=env", "io.github.ryubing.Ryujinx", "A=b"],
                         self.run_script("--command=env", "io.github.ryubing.Ryujinx", "A=b"))

    def test_another_app_started_without_a_game_gets_no_extra_folder(self):
        self.assertEqual(["run", "org.mozilla.firefox"], self.run_script("org.mozilla.firefox"))

    def test_every_flatpak_emulator_the_app_knows_is_given_the_folder(self):
        sources = Path(__file__).resolve().parents[2] / "app/src/main/java/com/droiddeck/launcher/frontend"
        catalog = re.findall(r'Entry\("[^"]+", "[^"]+", "[^"]+", listOf\([^)]*\),\s*(?:setOf\([^)]*\)|[A-Z]+), "([^"]+)"',
                             (sources / "EmulatorCatalog.kt").read_text())
        bundled = re.findall(r'flatpak = "([^"]+)"', (sources / "Library.kt").read_text())
        self.assertEqual(9, len(catalog))
        self.assertTrue(bundled)
        for app in catalog + bundled:
            with self.subTest(app):
                self.assertEqual(["run", "--filesystem=/root/ROMs", app], self.run_script(app))


if __name__ == "__main__":
    unittest.main()
