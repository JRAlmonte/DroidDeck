import os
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

    def test_a_game_makes_its_system_folder_writable_and_the_rest_readable(self):
        args = self.run_script("org.azahar_emu.Azahar", "/root/ROMs/3ds/Game.cci")
        self.assertEqual(["run", "--filesystem=/root/ROMs:ro", "--filesystem=/root/ROMs/3ds", "org.azahar_emu.Azahar", "/root/ROMs/3ds/Game.cci"], args)

    def test_a_game_in_a_subfolder_still_opens_its_whole_system_folder(self):
        args = self.run_script("app.xemu.xemu", "-dvd_path", "/root/ROMs/xbox/Halo (USA)/halo.iso")
        self.assertEqual(["run", "--filesystem=/root/ROMs:ro", "--filesystem=/root/ROMs/xbox", "app.xemu.xemu", "-dvd_path",
                          "/root/ROMs/xbox/Halo (USA)/halo.iso"], args)

    def test_a_game_outside_a_system_folder_or_in_one_flatpak_cannot_name_keeps_the_whole_folder(self):
        for rom in ("/root/ROMs/Game.cci", "/root/ROMs/3ds:ro/Game.cci"):
            with self.subTest(rom=rom):
                self.assertEqual(["run", "--filesystem=/root/ROMs", "org.azahar_emu.Azahar", rom], self.run_script("org.azahar_emu.Azahar", rom))

    def test_an_app_started_without_a_game_gets_no_extra_folder(self):
        self.assertEqual(["run", "org.azahar_emu.Azahar"], self.run_script("org.azahar_emu.Azahar"))


if __name__ == "__main__":
    unittest.main()
