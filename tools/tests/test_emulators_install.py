import hashlib
import os
from pathlib import Path
import re
import shlex
import subprocess
import tempfile
import unittest
import zipfile


SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-emulators"
BUILDBOT_CORES = ("fbneo", "stella", "prosystem", "atari800", "virtualjaguar", "mednafen_saturn", "mupen64plus_next", "melondsds",
                  "picodrive", "handy", "fmsx")


def elf(machine):
    return b"\x7fELF\x02\x01\x01" + bytes(11) + machine.to_bytes(2, "little") + bytes(40)


class EmulatorsInstallTest(unittest.TestCase):
    def run_install(self, failure="", cores=None, limit=None, changed=(), present=None):
        with tempfile.TemporaryDirectory(prefix="emulator install 'quoted' ") as directory:
            root = Path(directory)
            bin_dir = root / "bin"
            bin_dir.mkdir()
            buildbot = root / "buildbot"
            buildbot.mkdir()
            pins = {c: "0" * 64 for c in BUILDBOT_CORES}
            for core, body in (cores if cores is not None else {c: elf(183) for c in BUILDBOT_CORES}).items():
                packed = buildbot / f"{core}_libretro.so.zip"
                with zipfile.ZipFile(packed, "w") as z:
                    z.writestr(f"{core}_libretro.so", body)
                pins[core] = hashlib.sha256(packed.read_bytes()).hexdigest()
                if core in changed:
                    with zipfile.ZipFile(packed, "a") as z:
                        z.writestr("added", b"")
            cores_dir = root / "cores"
            cores_dir.mkdir()
            for core, sha in (present or {}).items():
                (cores_dir / f"{core}_libretro.so").write_bytes(elf(183))
                (cores_dir / f".{core}_libretro.so.sha256").write_text((pins[core] if sha is None else sha) + "\n")
            calls = root / "calls"
            launcher = root / "PPSSPPSDL"
            helper = root / "droiddeck-flatpak"
            helper.write_text(
                "import os, sys\n"
                "with open(os.environ['CALLS'], 'a') as f:\n"
                "    f.write('helper ' + ' '.join(sys.argv[1:]) + '\\n')\n"
                "sys.exit(1 if os.environ['FAILURE'] == 'helper' else 0)\n"
            )
            stubs = {
                "droiddeck-root":
                    'echo "apt $*" >> "$CALLS"\n'
                    '[ "$FAILURE" != "apt-$2" ]',
                "flatpak":
                    'echo "flatpak $*" >> "$CALLS"\n'
                    'if [ "$1" = install ]; then\n'
                    '  echo "Could not connect: No such file or directory" >&2\n'
                    '  exit 1\n'
                    'fi\n'
                    '[ "$FAILURE" != remote ]',
            }
            for name, body in stubs.items():
                path = bin_dir / name
                path.write_text("#!/bin/sh\n" + body + "\n")
                path.chmod(0o755)
            script = root / "install"
            source = SCRIPT.read_text()
            self.assertEqual(set(BUILDBOT_CORES), set(re.findall(r"^  (\w+)=[0-9a-f]{64}$", source, re.M)))
            for core, sha in pins.items():
                source = re.sub(rf"^  {core}=[0-9a-f]{{64}}$", f"  {core}={sha}", source, flags=re.M)
            script.write_text(source
                              .replace("/usr/local/bin/droiddeck-flatpak install", shlex.quote(str(helper)) + " install")
                              .replace("/usr/local/bin/PPSSPPSDL", shlex.quote(str(launcher)))
                              .replace("https://github.com/JRAlmonte/DroidDeck/releases/download/retroarch-cores-2026-12-10", shlex.quote(buildbot.as_uri()))
                              .replace("512 << 20", limit or "512 << 20")
                              .replace("cores_dir=/usr/lib/aarch64-linux-gnu/libretro", "cores_dir=" + shlex.quote(str(cores_dir)) if present is not None else "cores_dir=/usr/lib/aarch64-linux-gnu/libretro"))
            env = dict(os.environ, PATH=str(bin_dir) + os.pathsep + os.environ["PATH"],
                       CALLS=str(calls), FAILURE=failure)
            result = subprocess.run(["bash", str(script), "install"], env=env,
                                    capture_output=True, text=True, timeout=30)
            return result, calls.read_text(), launcher.read_text() if launcher.exists() else None, \
                os.access(launcher, os.X_OK)

    def test_install_without_a_system_bus_uses_the_helper_and_creates_the_launcher(self):
        result, calls, launcher, executable = self.run_install()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("helper install org.ppsspp.PPSSPP\n", calls)
        self.assertNotIn("flatpak install ", calls)
        self.assertIn('exec /usr/local/bin/droiddeck-flatpak-run org.ppsspp.PPSSPP "$@"', launcher)
        self.assertTrue(executable)

    def test_a_core_that_crashes_on_arm_cpus_with_bti_is_not_installed(self):
        _, calls, _, _ = self.run_install()
        install = next(line for line in calls.splitlines() if line.startswith("apt /usr/bin/apt-get install"))
        self.assertIn(" libretro-snes9x", install)
        self.assertNotIn("bsnes-mercury", install)

    def test_cores_ubuntu_lacks_come_from_the_checked_copies(self):
        result, calls, _, _ = self.run_install()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("== STEP RetroArch cores", result.stdout)
        for core in BUILDBOT_CORES:
            lines = calls.splitlines()
            put = next(i for i, l in enumerate(lines) if l.startswith("apt /usr/bin/install") and f"/{core}_libretro.so " in l)
            self.assertTrue(lines[put].endswith(f" /usr/lib/aarch64-linux-gnu/libretro/.{core}_libretro.so.new"), lines[put])
            self.assertEqual(f"apt /usr/bin/mv -f /usr/lib/aarch64-linux-gnu/libretro/.{core}_libretro.so.new "
                             f"/usr/lib/aarch64-linux-gnu/libretro/{core}_libretro.so", lines[put + 1])
            self.assertTrue(lines[put + 2].endswith(f" /usr/lib/aarch64-linux-gnu/libretro/.{core}_libretro.so.sha256"), lines[put + 2])

    def test_a_core_whose_recorded_pin_matches_is_not_fetched_again(self):
        result, calls, _, _ = self.run_install(present={"stella": None, "fbneo": "1" * 64})
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertNotIn("/stella_libretro.so ", calls)
        self.assertIn("/fbneo_libretro.so ", calls)
        self.assertIn("/prosystem_libretro.so ", calls)

    def assert_installed_without(self, bad, result, calls):
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertNotIn("== FAIL", result.stdout)
        self.assertIn(f"== MISSING {bad}", result.stdout)
        self.assertNotIn(f"/{bad}_libretro.so ", calls)
        for core in BUILDBOT_CORES:
            if core != bad:
                self.assertIn(f"/{core}_libretro.so ", calls)

    def test_a_core_larger_than_the_limit_is_left_out_of_an_install_that_still_finishes(self):
        cores = {**{c: elf(183) for c in BUILDBOT_CORES}, "stella": elf(183) + bytes(4096)}
        result, calls, _, _ = self.run_install(cores=cores, limit="2048")
        self.assert_installed_without("stella", result, calls)

    def test_a_core_that_is_not_the_checked_file_is_left_out_of_an_install_that_still_finishes(self):
        result, calls, _, _ = self.run_install(changed=("stella",))
        self.assertIn("stella_libretro.so is not the file that was checked", result.stderr)
        self.assert_installed_without("stella", result, calls)

    def test_a_core_that_is_missing_or_not_for_arm64_is_left_out_of_an_install_that_still_finishes(self):
        for name, cores in (("missing", {c: elf(183) for c in BUILDBOT_CORES[1:]}),
                            ("x86-64", {**{c: elf(183) for c in BUILDBOT_CORES}, "stella": elf(62)})):
            with self.subTest(name):
                result, calls, _, _ = self.run_install(cores=cores)
                self.assert_installed_without("fbneo" if name == "missing" else "stella", result, calls)

    def test_helper_failure_does_not_publish_a_launcher(self):
        result, calls, launcher, _ = self.run_install("helper")
        self.assertNotEqual(0, result.returncode)
        self.assertIn("helper install org.ppsspp.PPSSPP\n", calls)
        self.assertIn("== FAIL org.ppsspp.PPSSPP", result.stdout)
        self.assertIsNone(launcher)

    def test_apt_failure_stops_before_flatpak(self):
        for stage in ("update", "install"):
            with self.subTest(stage=stage):
                result, calls, launcher, _ = self.run_install("apt-" + stage)
                self.assertNotEqual(0, result.returncode)
                self.assertIn("== FAIL apt-get " + stage, result.stdout)
                self.assertNotIn("flatpak ", calls)
                self.assertNotIn("helper ", calls)
                self.assertIsNone(launcher)

    def test_remote_failure_stops_before_the_helper(self):
        result, calls, launcher, _ = self.run_install("remote")
        self.assertNotEqual(0, result.returncode)
        self.assertIn("== FAIL flathub", result.stdout)
        self.assertNotIn("helper ", calls)
        self.assertIsNone(launcher)


if __name__ == "__main__":
    unittest.main()
