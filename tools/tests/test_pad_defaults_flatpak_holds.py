import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest import mock


SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"
AZAHAR = "org.azahar_emu.Azahar"
GOOD = "39d1b884780a727499b59de097ef09aa507b23bd4340205ded4ba2c3b44020c6"

# Stands in for flatpak: records its arguments and, unless told to fail, installs the release the commit names.
FAKE_FLATPAK = """#!/bin/sh
echo "$@" >> "$HOME/flatpak-calls"
[ -n "$FAIL" ] && { echo "error: Can't fetch summary from flathub" >&2; exit 1; }
sed -i 's/version="2127.1"/version="2126.2"/' "$HOME/.local/share/flatpak/app/org.azahar_emu.Azahar/current/active/files/share/metainfo/org.azahar_emu.Azahar.metainfo.xml"
"""


class PadDefaultsFlatpakHoldsTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.home = Path(self.temp.name)
        self.bin = self.home / "bin"
        self.bin.mkdir()
        fake = self.bin / "flatpak"
        fake.write_text(FAKE_FLATPAK)
        fake.chmod(0o755)
        self.calls = self.home / "flatpak-calls"

    def installed(self, version):
        meta = self.home / ".local/share/flatpak/app" / AZAHAR / "current/active/files/share/metainfo"
        meta.mkdir(parents=True)
        (meta / f"{AZAHAR}.metainfo.xml").write_text(
            f'<component>\n<releases>\n<release version="{version}" date="2026-11-29"/>\n'
            '<release version="2126.2" date="2026-10-09"/>\n</releases>\n</component>\n')

    def run_script(self, *args, **extra):
        env = {"PATH": f"{self.bin}:/usr/bin:/bin", "HOME": str(self.home), **extra}
        out = subprocess.run([sys.executable, str(SCRIPT), *args], env=env, capture_output=True, text=True, timeout=60)
        self.assertEqual(0, out.returncode, out.stderr)
        self.assertNotIn("flatpak_holds:", out.stdout)
        return out.stdout

    def test_a_release_that_crashes_goes_back_to_the_last_one_that_ran(self):
        self.installed("2127.1")
        out = self.run_script()
        self.assertIn(f"{AZAHAR}: 2127.1 crashes on start, back to 2126.2", out)
        self.assertEqual(f"--user update -y --noninteractive --commit={GOOD} {AZAHAR}\n", self.calls.read_text())
        self.assertNotIn("crashes on start", self.run_script())
        self.assertEqual(1, len(self.calls.read_text().splitlines()))

    def test_another_programs_start_does_not_wait_for_it(self):
        self.installed("2127.1")
        self.run_script("--launch", "/usr/bin/retroarch", "-f")
        self.assertFalse(self.calls.exists())
        self.run_script("--launch", "/usr/local/bin/droiddeck-flatpak-run", AZAHAR)
        self.assertEqual(1, len(self.calls.read_text().splitlines()))

    def test_other_releases_are_left_alone(self):
        for version in ("2126.2", "2127.2"):
            with self.subTest(version=version):
                self.installed(version)
                self.assertNotIn("crashes on start", self.run_script())
                self.assertFalse(self.calls.exists())
                for path in sorted((self.home / ".local").rglob("*"), reverse=True):
                    path.unlink() if path.is_file() else path.rmdir()

    def test_nothing_runs_without_the_app(self):
        self.assertNotIn("crashes on start", self.run_script())
        self.assertFalse(self.calls.exists())

    def test_a_failed_download_is_reported_and_tried_again_next_time(self):
        self.installed("2127.1")
        out = self.run_script(FAIL="1")
        self.assertIn("going back to 2126.2 failed: error: Can't fetch summary from flathub", out)
        self.assertIn("back to 2126.2", self.run_script())
        self.assertEqual(2, len(self.calls.read_text().splitlines()))

    def test_a_download_that_failed_slowly_is_left_alone_by_the_next_launches(self):
        self.installed("2127.1")
        source = SCRIPT.read_text().split("sys.stdout.reconfigure", 1)[0]
        ns = {"__name__": "pad_defaults"}
        stamp = self.home / ".cache" / f"droiddeck-hold-{AZAHAR}"
        with mock.patch.dict(os.environ, {"HOME": str(self.home), "PATH": f"{self.bin}:/usr/bin:/bin", "FAIL": "1"}), \
                mock.patch("sys.argv", ["droiddeck-pad-defaults", "--launch", "/usr/local/bin/droiddeck-flatpak-run", AZAHAR]):
            exec(compile(source, str(SCRIPT), "exec"), ns)
            ns["HOLD_SLOW"] = 0
            ns["flatpak_holds"]()
            self.assertTrue(stamp.exists())
        self.assertNotIn("crashes on start", self.run_script("--launch", "/usr/local/bin/droiddeck-flatpak-run", AZAHAR))
        self.assertEqual(1, len(self.calls.read_text().splitlines()))
        os.utime(stamp, (0, 0))
        self.assertIn("back to 2126.2", self.run_script("--launch", "/usr/local/bin/droiddeck-flatpak-run", AZAHAR))
        self.assertFalse(stamp.exists())

    def test_the_desktops_repeating_run_waits_before_it_downloads_again(self):
        self.installed("2127.1")
        source = SCRIPT.read_text().split("sys.stdout.reconfigure", 1)[0]
        ns = {"__name__": "pad_defaults"}
        with mock.patch.dict(os.environ, {"HOME": str(self.home), "PATH": f"{self.bin}:/usr/bin:/bin", "FAIL": "1"}), \
                mock.patch("sys.argv", ["droiddeck-pad-defaults", "--every", "30"]):
            exec(compile(source, str(SCRIPT), "exec"), ns)
            ns["flatpak_holds"]()
            ns["flatpak_holds"]()
            self.assertEqual(1, len(self.calls.read_text().splitlines()))
            ns["hold_failed"].clear()
            ns["flatpak_holds"]()
            self.assertEqual(2, len(self.calls.read_text().splitlines()))

if __name__ == "__main__":
    unittest.main()
