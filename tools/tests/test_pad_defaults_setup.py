from pathlib import Path
import contextlib
import fcntl
import io
import os
import subprocess
import sys
import tempfile
import time
import unittest
from unittest import mock


SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"
SOURCE = SCRIPT.read_text().split("sys.stdout.reconfigure", 1)[0]


def script(home, *argv):
    ns = {"__name__": "pad_defaults"}
    with mock.patch.dict(os.environ, {"HOME": str(home), "XDG_CONFIG_HOME": str(Path(home) / ".config")}), \
            mock.patch("sys.argv", ["droiddeck-pad-defaults", *argv]):
        exec(compile(SOURCE, str(SCRIPT), "exec"), ns)
    return ns


class PadDefaultsSetupTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.home = Path(self.tmp.name)
        self.config = self.home / ".config"

    def tearDown(self):
        self.tmp.cleanup()

    def run_script(self, *argv, **env):
        full = {"PATH": "/usr/bin:/bin", "HOME": str(self.home), **env}
        out = subprocess.run([sys.executable, str(SCRIPT), *argv], env=full, capture_output=True, text=True, timeout=60)
        self.assertNotIn("Traceback", out.stdout + out.stderr)
        return out

    def place(self, path, text):
        file = self.home / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text)
        return file

    def fake_proc(self, cmdline):
        proc = self.home / "proc/4242"
        proc.mkdir(parents=True, exist_ok=True)
        (proc / "cmdline").write_bytes(cmdline)
        return str(self.home / "proc")

    def test_duckstation_setup_happens_once_and_the_users_later_choices_stay(self):
        ini = self.place(".config/duckstation/settings.ini", "[Main]\nInhibitScreensaver = true\n\n[Pad1]\nType = AnalogController\n"
                         "Cross = SDL-0/A\nAnalog = SDL-0/Guide\n")
        self.run_script()
        text = ini.read_text()
        self.assertIn("InhibitScreensaver = false", text)
        self.assertNotIn("Analog = SDL-0/Guide", text)
        ini.write_text(text.replace("InhibitScreensaver = false", "InhibitScreensaver = true") + "Analog = SDL-0/Guide\n")
        self.run_script()
        text = ini.read_text()
        self.assertIn("InhibitScreensaver = true", text)
        self.assertIn("Analog = SDL-0/Guide", text)

    def test_duckstation_open_under_the_desktop_run_is_set_up_after_it_closes(self):
        ini = self.place(".config/duckstation/settings.ini", "[Main]\nInhibitScreensaver = true\n")
        proc = self.fake_proc(b"/opt/appimages/duckstation.AppImage\0")
        ns = script(self.home, "--every", "30")
        ns["PROC"] = proc
        with contextlib.redirect_stdout(io.StringIO()):
            ns["duckstation"]()
        self.assertIn("InhibitScreensaver = true", ini.read_text())
        (self.home / "proc/4242/cmdline").write_bytes(b"/usr/bin/bash\0")
        with contextlib.redirect_stdout(io.StringIO()):
            ns["duckstation"]()
        self.assertIn("InhibitScreensaver = false", ini.read_text())

    def test_armsx2_game_folder_is_listed_once(self):
        ini = self.place(".config/ARMSX2/inis/PCSX2.ini", "[UI]\nSettingsVersion = 1\n\n[GameList]\n")
        self.run_script()
        self.assertIn("RecursivePaths = /root/ROMs/ps2", ini.read_text())
        ini.write_text(ini.read_text().replace("RecursivePaths = /root/ROMs/ps2", "RecursivePaths = /sdcard/ps2"))
        self.run_script()
        self.assertNotIn("/root/ROMs/ps2", ini.read_text())

    def test_armsx2_copies_pcsx2s_settings_file_last(self):
        old = self.config / "PCSX2"
        for sub in ("inis", "memcards", "bios"):
            (old / sub).mkdir(parents=True)
        (old / "inis/PCSX2.ini").write_text("[UI]\nSettingsVersion = 1\n")
        ns = script(self.home)
        order = []
        real = ns["shutil"].copytree
        def copy(src, dst, **kw):
            order.append(os.path.basename(src))
            return real(src, dst, **kw)
        with mock.patch.object(ns["shutil"], "copytree", copy), contextlib.redirect_stdout(io.StringIO()):
            ns["armsx2"]()
        self.assertEqual(["memcards", "bios", "inis"], order)

    def test_dolphin_lists_only_game_folders_that_exist_and_leaves_the_users_hotkey(self):
        roms = self.home / "ROMs"
        (roms / "gamecube").mkdir(parents=True)
        appimage = self.place("dolphin.AppImage", "")
        ns = script(self.home)
        ns.update(ROMS=str(roms), DOLPHIN_APPIMAGE=str(appimage), dolphin_data=lambda: None)
        with contextlib.redirect_stdout(io.StringIO()):
            ns["dolphin"]()
        d = self.config / "dolphin-emu"
        ini = (d / "Dolphin.ini").read_text()
        self.assertIn(f"ISOPaths = 1\nISOPath0 = {roms}/gamecube\n", ini)
        self.assertNotIn("wii", ini)
        hotkeys = d / "Hotkeys.ini"
        hotkeys.write_text("[Hotkeys]\nGeneral/Toggle Fullscreen = @(Alt+Return)\n")
        with contextlib.redirect_stdout(io.StringIO()):
            ns["dolphin"]()
        self.assertEqual("@(Alt+Return)", ns["ini_get"](str(hotkeys), "Hotkeys", "General/Toggle Fullscreen"))

    def test_dolphin_data_that_failed_to_unpack_waits_for_a_new_appimage(self):
        calls = self.home / "calls"
        appimage = self.place("dolphin.AppImage", f"#!/bin/sh\necho x >> '{calls}'\n")
        appimage.chmod(0o755)
        ns = script(self.home)
        ns.update(DOLPHIN_APPIMAGE=str(appimage), DOLPHIN_DATA=str(self.home / "dolphin-data"))
        with contextlib.redirect_stdout(io.StringIO()):
            ns["dolphin_data"]()
            ns["dolphin_data"]()
        self.assertEqual(1, len(calls.read_text().splitlines()))
        os.utime(appimage, (time.time() + 5, time.time() + 5))
        with contextlib.redirect_stdout(io.StringIO()):
            ns["dolphin_data"]()
        self.assertEqual(2, len(calls.read_text().splitlines()))

    def test_melonds_open_under_the_desktop_run_is_left_and_its_marker_waits_for_the_write(self):
        toml = self.place(".config/melonDS/melonDS.toml", "[Instance0.Joystick]\nA = 1\n")
        marker = toml.parent / ".droiddeck-display-2"
        ns = script(self.home, "--every", "30")
        ns["PROC"] = self.fake_proc(b"/usr/bin/melonDS\0")
        with contextlib.redirect_stdout(io.StringIO()):
            ns["melonds"]()
        self.assertEqual(("[Instance0.Joystick]\nA = 1\n", False), (toml.read_text(), marker.exists()))
        (self.home / "proc/4242/cmdline").write_bytes(b"/usr/bin/bash\0")
        with contextlib.redirect_stdout(io.StringIO()):
            ns["melonds"]()
        self.assertIn("ScreenLayout = 2", toml.read_text())
        self.assertTrue(marker.exists())

    def test_a_switch_fork_open_under_the_desktop_run_gets_its_pad_later(self):
        cfg = self.place(".config/eden/qt-config.ini", "[Controls]\nplayer_0_button_a=\"engine:keyboard,code:67\"\n")
        ns = script(self.home, "--every", "30")
        ns["PROC"] = self.fake_proc(b"/usr/local/bin/droiddeck-appimage-run\0/root/Applications/Eden.AppImage\0")
        with contextlib.redirect_stdout(io.StringIO()):
            ns["switch_pads"](str(self.config))
        self.assertIn("engine:keyboard", cfg.read_text())
        self.assertFalse((cfg.parent / ".droiddeck-pad").exists())

    def test_ini_set_keeps_bytes_that_are_not_utf8(self):
        ini = self.home / "ppsspp.ini"
        ini.write_bytes(b"[General]\nCurrentDirectory = /root/ROMs/psp/Pok\xe9mon\n")
        ns = script(self.home)
        ns["ini_set"](str(ini), "Graphics", "InternalResolution", "2")
        self.assertIn(b"Pok\xe9mon\n", ini.read_bytes())

    def test_the_emulator_counts_as_up_while_its_sandbox_starts_but_not_for_a_game_or_this_run(self):
        ns = script(self.home)
        ns["PROC"] = self.fake_proc(b"bwrap\0--args\0" + b"42\0/app/bin/flycast\0")
        self.assertTrue(ns["emulator_up"](("flycast",)))
        (self.home / "proc/4242/cmdline").write_bytes(b"/usr/bin/retroarch\0-L\0core.so\0/root/ROMs/dc/flycast.chd\0")
        self.assertFalse(ns["emulator_up"](("flycast",)))
        me = self.home / "proc" / str(os.getpid())
        me.mkdir()
        (me / "stat").write_text(f"{os.getpid()} (python3) S 4242 0 0\n")
        (me / "cmdline").write_bytes(b"python3\0")
        (self.home / "proc/4242/cmdline").write_bytes(b"/bin/sh\0/usr/local/bin/droiddeck-session\0run\0/usr/bin/flatpak\0org.flycast.Flycast\0")
        (self.home / "proc/4242/stat").write_text("4242 (sh) S 1 0 0\n")
        self.assertFalse(ns["emulator_up"](("flycast",)))

    def test_the_session_wrappers_that_name_the_emulator_before_it_starts_do_not_count(self):
        ns = script(self.home)
        session = b"/data/linuxfs/usr/local/bin/droiddeck-session\0run\0/usr/bin/retroarch\0-f\0-L\0core.so\0/root/ROMs/psx/a.cue\0"
        ns["PROC"] = self.fake_proc(b"gamescope\0--backend\0wayland\0--\0" + session)
        (self.home / "proc/4243").mkdir()
        (self.home / "proc/4243/cmdline").write_bytes(b"gamescopereaper\0--\0" + session)
        self.assertFalse(ns["emulator_up"](("retroarch",)))
        (self.home / "proc/4244").mkdir()
        (self.home / "proc/4244/cmdline").write_bytes(b"/usr/bin/retroarch\0-f\0")
        self.assertTrue(ns["emulator_up"](("retroarch",)))

    def proc_entry(self, pid, ppid, start, cmdline, exe=None, state="S"):
        d = self.home / "proc" / str(pid)
        d.mkdir(parents=True, exist_ok=True)
        (d / "cmdline").write_bytes(cmdline)
        (d / "stat").write_text(f"{pid} (x) {state} {ppid} " + " ".join(["0"] * 17) + f" {start} 0\n")
        if exe and not (d / "exe").is_symlink():
            (d / "exe").symlink_to(exe)

    def test_an_emulator_left_over_from_an_earlier_session_is_stopped_at_a_launch(self):
        ns = script(self.home, "--launch", "/usr/local/bin/droiddeck-flatpak-run", "org.ppsspp.PPSSPP")
        ns["PROC"] = str(self.home / "proc")
        self.proc_entry(100, 1, 500, b"/bin/sh\0/usr/local/bin/droiddeck-session\0run\0")
        self.proc_entry(101, 100, 510, b"python3\0/usr/local/bin/droiddeck-pad-defaults\0--launch\0")
        self.proc_entry(200, 50, 300, b"/app/bin/flycast\0/root/ROMs/dreamcast/a.gdi\0", exe="/app/bin/flycast")
        self.proc_entry(201, 50, 300, b"/usr/bin/steam\0")
        self.proc_entry(202, 100, 520, b"/app/bin/ppsspp\0", exe="/app/bin/PPSSPPSDL")
        self.proc_entry(203, 50, 300, b"/app/bin/flycast\0", state="Z")
        self.assertEqual(500, ns["session_started"](101))
        signals = []
        def kill(pid, sig):
            signals.append((pid, sig))
            if sig == ns["signal"].SIGTERM and pid == 200:
                (self.home / "proc/200/stat").write_text("200 (x) Z 50 " + " ".join(["0"] * 17) + " 300 0\n")
        with mock.patch("os.kill", kill), contextlib.redirect_stdout(io.StringIO()) as out:
            ns["leftover_emulators"](500, wait=1)
        self.assertEqual([(200, ns["signal"].SIGTERM)], signals)
        self.assertIn("flycast (200) left over", out.getvalue())

    def test_a_left_over_emulator_that_ignores_the_request_is_killed(self):
        ns = script(self.home, "--launch", "/usr/bin/retroarch")
        ns["PROC"] = str(self.home / "proc")
        self.proc_entry(200, 50, 300, b"/app/bin/flycast\0", exe="/app/bin/flycast")
        signals = []
        with mock.patch("os.kill", lambda pid, sig: signals.append((pid, sig))), contextlib.redirect_stdout(io.StringIO()):
            ns["leftover_emulators"](500, wait=0.3)
        self.assertEqual([(200, ns["signal"].SIGTERM), (200, ns["signal"].SIGKILL)], signals)

    def test_the_desktops_repeating_run_and_a_run_outside_a_session_stop_nothing(self):
        for argv in (("--every",), ("--launch", "/usr/bin/retroarch")):
            ns = script(self.home, *argv)
            ns["PROC"] = str(self.home / "proc")
            self.proc_entry(200, 50, 300, b"/app/bin/flycast\0", exe="/app/bin/flycast")
            with mock.patch("os.kill") as kill:
                ns["leftover_emulators"](500 if argv[0] == "--every" else None, wait=0)
            kill.assert_not_called()

    def test_a_program_is_named_by_whole_words_of_its_files(self):
        def launching(name, *argv):
            return script(self.home, "--launch", *argv)["launching"](name)
        self.assertFalse(launching("eden", "/usr/bin/retroarch", "-f", "/sdcard/Garden.nsp"))
        self.assertTrue(launching("eden", "/usr/local/bin/droiddeck-flatpak-run", "dev.eden_emu.eden"))
        self.assertTrue(launching("ppsspp", "/usr/local/bin/PPSSPPSDL"))
        self.assertFalse(launching("rmg", "/usr/bin/charmgame"))

    def test_the_desktop_run_skips_a_pass_another_run_holds_and_a_launch_waits_then_goes_on(self):
        lock = self.home / ".cache/droiddeck-pad-defaults.lock"
        lock.parent.mkdir(parents=True)
        with open(lock, "a") as held:
            fcntl.flock(held, fcntl.LOCK_EX)
            ran = []
            every = script(self.home, "--every", "30")
            every["run_all"] = lambda: ran.append("every")
            every["locked_run"]()
            launch = script(self.home, "--launch", "/usr/bin/retroarch")
            launch.update(LOCK_WAIT=1, run_all=lambda: ran.append("launch"))
            with contextlib.redirect_stdout(io.StringIO()) as out:
                launch["locked_run"]()
        self.assertEqual(["launch"], ran)
        self.assertIn("still holds", out.getvalue())

    def test_a_failing_step_is_reported_with_its_kind_and_path_once_while_it_keeps_failing(self):
        ns = script(self.home, "--every", "30")
        def emulator_files():
            raise PermissionError(13, "Permission denied", "/root/ROMs/bios/x.bin")
        names = ("rpcs3 duckstation pcsx2 armsx2 dolphin cemu melonds ppsspp retroarch retroarch_n64 retroarch_msx "
                 "retroarch_keys ryujinx rmg tuning hotkeys switch_emulators azahar_pad game_controls game_screen game_settings").split()
        ns.update({n: (lambda: None) for n in names}, emulator_files=emulator_files)
        with contextlib.redirect_stdout(io.StringIO()) as out:
            ns["run_all"]()
            ns["run_all"]()
        lines = out.getvalue().splitlines()
        self.assertEqual(1, len(lines), lines)
        self.assertRegex(lines[0], r"^\d{4}-\d\d-\d\d \d\d:\d\d:\d\d droiddeck-pad-defaults: emulator_files: PermissionError: .*x\.bin")

    def test_a_bios_file_unchanged_on_both_sides_is_not_read_again(self):
        src = self.place("ROMs/psx/bios/scph1001.bin", "bios")
        target = self.home / "system/scph1001.bin"
        ns = script(self.home)
        self.assertTrue(ns["put_file"](str(src), str(target)))
        compared = []
        real = ns["same_file"]
        ns["same_file"] = lambda a, b: compared.append(b) or real(a, b)
        self.assertFalse(ns["put_file"](str(src), str(target)))
        self.assertEqual([], compared)
        target.write_text("mine")
        self.assertFalse(ns["put_file"](str(src), str(target)))
        self.assertEqual(("mine", [str(target)]), (target.read_text(), compared))


if __name__ == "__main__":
    unittest.main()
