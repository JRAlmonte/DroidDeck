import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest
from unittest import mock

REPO = Path(__file__).resolve().parents[2]
SCRIPT = REPO / "tools/linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"

SYSTEM_CFG = """# menu_show_core_updater = true
menu_driver = "xmb"
menu_show_core_updater = false
assets_directory = "/usr/share/libretro/assets/"
libretro_directory = "/usr/lib/aarch64-linux-gnu/libretro/"
libretro_info_path = "/usr/share/libretro/info/"
"""

SAVED_DEFAULTS = """assets_directory = "~/.config/retroarch/assets"
input_joypad_driver = "udev"
libretro_directory = "~/.config/retroarch/cores"
libretro_info_path = "~/.config/retroarch/cores"
menu_show_core_updater = "true"
"""


class RetroArchDefaults(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp, True)
        system = self.tmp / "retroarch.system.cfg"
        system.write_text(SYSTEM_CFG)
        script = self.tmp / "pad-defaults.py"
        script.write_text(SCRIPT.read_text().replace('"/etc/retroarch.cfg"', repr(str(system))))
        self.script = script
        self.config_home = self.tmp
        self.cfg = self.config_home / "retroarch/retroarch.cfg"

    def run_script(self):
        env = {"HOME": str(self.tmp), "XDG_CONFIG_HOME": str(self.config_home), "PATH": os.environ["PATH"]}
        subprocess.run([sys.executable, "-I", str(self.script)], env=env, check=True, capture_output=True)
        values = {}
        for line in self.cfg.read_text().splitlines():
            key, sep, value = line.partition("=")
            if sep and not line.lstrip().startswith("#"):
                key = key.strip()
                self.assertNotIn(key, values, f"Duplicate setting: {key}")
                values[key] = value.strip().strip('"')
        return values

    def test_new_config_uses_packaged_paths(self):
        values = self.run_script()
        self.assertEqual(values["assets_directory"], "/usr/share/libretro/assets/")
        self.assertEqual(values["libretro_directory"], "/usr/lib/aarch64-linux-gnu/libretro/")
        self.assertEqual(values["libretro_info_path"], "/usr/share/libretro/info/")
        self.assertEqual(values["menu_show_core_updater"], "false")
        self.assertEqual(values["input_joypad_driver"], "sdl2")
        self.assertNotIn("menu_driver", values)

    def test_saved_defaults_move_to_packaged_paths(self):
        self.cfg.parent.mkdir(parents=True)
        self.cfg.write_text(SAVED_DEFAULTS)
        values = self.run_script()
        self.assertEqual(values["assets_directory"], "/usr/share/libretro/assets/")
        self.assertEqual(values["libretro_directory"], "/usr/lib/aarch64-linux-gnu/libretro/")
        self.assertEqual(values["libretro_info_path"], "/usr/share/libretro/info/")
        self.assertEqual(values["menu_show_core_updater"], "true")
        self.assertEqual(values["input_joypad_driver"], "sdl2")

    def test_previous_seed_receives_missing_packaged_settings(self):
        self.cfg.parent.mkdir(parents=True)
        self.cfg.write_text('input_joypad_driver = "sdl2"\ninput_autodetect_enable = "true"\n')
        values = self.run_script()
        self.assertEqual(values["assets_directory"], "/usr/share/libretro/assets/")
        self.assertEqual(values["libretro_directory"], "/usr/lib/aarch64-linux-gnu/libretro/")
        self.assertEqual(values["libretro_info_path"], "/usr/share/libretro/info/")
        self.assertEqual(values["menu_show_core_updater"], "false")

    def test_previous_seed_keeps_downloaded_cores(self):
        self.cfg.parent.mkdir(parents=True)
        self.cfg.write_text('input_joypad_driver = "sdl2"\ninput_autodetect_enable = "true"\n')
        cores = self.tmp / "retroarch/cores"
        cores.mkdir()
        (cores / "snes9x_libretro.so").write_bytes(b"")
        values = self.run_script()
        self.assertNotIn("libretro_directory", values)

    def test_saved_home_core_directory_survives_a_different_xdg_config_home(self):
        self.config_home = self.tmp / "xdg"
        self.cfg = self.config_home / "retroarch/retroarch.cfg"
        self.cfg.parent.mkdir(parents=True)
        self.cfg.write_text(SAVED_DEFAULTS)
        cores = self.tmp / ".config/retroarch/cores"
        cores.mkdir(parents=True)
        (cores / "snes9x_libretro.so").write_bytes(b"")
        values = self.run_script()
        self.assertEqual(values["libretro_directory"], "~/.config/retroarch/cores")

    def test_empty_directory_settings_receive_packaged_paths(self):
        self.cfg.parent.mkdir(parents=True)
        self.cfg.write_text(
            'assets_directory = ""\n'
            'libretro_directory = ""\n'
            'libretro_info_path = ""\n'
        )
        values = self.run_script()
        self.assertEqual(values["assets_directory"], "/usr/share/libretro/assets/")
        self.assertEqual(values["libretro_directory"], "/usr/lib/aarch64-linux-gnu/libretro/")
        self.assertEqual(values["libretro_info_path"], "/usr/share/libretro/info/")

    def test_duplicate_empty_directory_settings_are_repaired(self):
        self.cfg.parent.mkdir(parents=True)
        paths = {
            "assets_directory": "/usr/share/libretro/assets/",
            "libretro_directory": "/usr/lib/aarch64-linux-gnu/libretro/",
            "libretro_info_path": "/usr/share/libretro/info/",
        }
        for empty_first in (True, False):
            with self.subTest(empty_first=empty_first):
                self.cfg.write_text("".join(
                    f'{key} = "{value}"\n'
                    for key, path in paths.items()
                    for value in (("", path) if empty_first else (path, ""))
                ))
                values = self.run_script()
                for key, path in paths.items():
                    self.assertEqual(values[key], path)
                before = self.cfg.read_bytes()
                self.run_script()
                self.assertEqual(self.cfg.read_bytes(), before)

    def test_duplicate_empty_settings_preserve_custom_paths(self):
        self.cfg.parent.mkdir(parents=True)
        paths = {
            "assets_directory": "/mnt/assets",
            "libretro_directory": "/mnt/cores",
            "libretro_info_path": "/mnt/info",
        }
        for empty_first in (True, False):
            with self.subTest(empty_first=empty_first):
                self.cfg.write_text("".join(
                    f'{key} = "{value}"\n'
                    for key, path in paths.items()
                    for value in (("", path) if empty_first else (path, ""))
                ) + 'menu_show_core_updater = "true"\nvideo_driver = "vulkan"\n')
                values = self.run_script()
                for key, path in paths.items():
                    self.assertEqual(values[key], path)
                self.assertEqual(values["menu_show_core_updater"], "true")
                self.assertEqual(values["video_driver"], "vulkan")

    def test_duplicate_empty_core_setting_preserves_installed_cores(self):
        self.cfg.parent.mkdir(parents=True)
        self.cfg.write_text(
            'libretro_directory = ""\n'
            'libretro_directory = "~/.config/retroarch/cores"\n'
        )
        cores = self.tmp / ".config/retroarch/cores"
        cores.mkdir(parents=True)
        core = cores / "snes9x_libretro.so"
        core.write_bytes(b"installed core")
        values = self.run_script()
        self.assertEqual(values["libretro_directory"], "~/.config/retroarch/cores")
        self.assertEqual(core.read_bytes(), b"installed core")

    def test_empty_core_setting_keeps_installed_core_directory(self):
        locations = {
            "xdg": ("xdg", "xdg/retroarch/cores", lambda tmp: str(tmp / "xdg/retroarch/cores")),
            "home": ("xdg", ".config/retroarch/cores", lambda tmp: "~/.config/retroarch/cores"),
            "default": (".", "retroarch/cores", lambda tmp: str(tmp / "retroarch/cores")),
        }
        for name, (config_home, cores_dir, expected) in locations.items():
            with self.subTest(location=name):
                shutil.rmtree(self.tmp / "xdg", True)
                shutil.rmtree(self.tmp / ".config", True)
                shutil.rmtree(self.tmp / "retroarch", True)
                self.config_home = self.tmp / config_home
                self.cfg = self.config_home / "retroarch/retroarch.cfg"
                self.cfg.parent.mkdir(parents=True, exist_ok=True)
                self.cfg.write_text('libretro_directory = ""\nassets_directory = ""\n')
                cores = self.tmp / cores_dir
                cores.mkdir(parents=True, exist_ok=True)
                (cores / "snes9x_libretro.so").write_bytes(b"")
                values = self.run_script()
                self.assertEqual(values["libretro_directory"], expected(self.tmp))
                self.assertEqual(values["assets_directory"], "/usr/share/libretro/assets/")

    def test_user_choices_are_kept(self):
        self.cfg.parent.mkdir(parents=True)
        self.cfg.write_text(
            'assets_directory = "/mnt/assets"\n'
            'libretro_directory = "~/.config/retroarch/cores"\n'
            'libretro_info_path = "/mnt/info"\n'
            'menu_show_core_updater = "true"\n'
        )
        (self.tmp / "retroarch/cores").mkdir()
        (self.tmp / "retroarch/cores/snes9x_libretro.so").write_bytes(b"")
        values = self.run_script()
        self.assertEqual(values["assets_directory"], "/mnt/assets")
        self.assertEqual(values["libretro_directory"], "~/.config/retroarch/cores")
        self.assertEqual(values["libretro_info_path"], "/mnt/info")
        self.assertEqual(values["menu_show_core_updater"], "true")

    def test_other_emulator_config_is_unchanged(self):
        config = self.tmp / "ppsspp/PSP/SYSTEM/controls.ini"
        config.parent.mkdir(parents=True)
        config.write_text("custom controls\n")
        self.run_script()
        self.assertEqual(config.read_text(), "custom controls\n")

    def test_without_a_system_config_only_the_system_and_cache_folders_are_added(self):
        (self.tmp / "retroarch.system.cfg").unlink()
        self.cfg.parent.mkdir(parents=True)
        self.cfg.write_text(SAVED_DEFAULTS.replace("udev", "sdl2"))
        before = self.cfg.read_text()
        self.run_script()
        after = self.cfg.read_text()
        self.assertTrue(after.startswith(before), after)
        added = {line.partition("=")[0].strip() for line in after[len(before):].splitlines()}
        self.assertEqual({"system_directory", "cache_directory"}, added)
        self.run_script()
        self.assertEqual(self.cfg.read_text(), after)

    def test_archives_unpack_into_a_cache_folder_unless_one_is_chosen(self):
        self.cfg.parent.mkdir(parents=True)
        self.cfg.write_text(SAVED_DEFAULTS + 'cache_directory = ""\nsystem_directory = "default"\n')
        values = self.run_script()
        self.assertEqual("~/.cache/retroarch", values["cache_directory"])
        self.assertEqual("~/.config/retroarch/system", values["system_directory"])
        self.assertTrue((self.tmp / ".cache/retroarch").is_dir())
        self.cfg.write_text(SAVED_DEFAULTS + 'cache_directory = "/mnt/cache"\n')
        self.assertEqual("/mnt/cache", self.run_script()["cache_directory"])


class RetroArchN64(unittest.TestCase):
    setUp = RetroArchDefaults.setUp
    run_script = RetroArchDefaults.run_script

    def n64(self, name):
        return self.config_home / "retroarch/config/Mupen64Plus-Next" / name

    def test_mupen64plus_next_runs_on_vulkan_and_parallel(self):
        self.run_script()
        self.assertEqual('video_driver = "vulkan"', self.n64("Mupen64Plus-Next.cfg").read_text().splitlines()[0])
        opt = self.n64("Mupen64Plus-Next.opt").read_text()
        self.assertIn('mupen64plus-rdp-plugin = "parallel"', opt)
        self.assertIn('mupen64plus-rsp-plugin = "parallel"', opt)

    def test_the_core_takes_the_keys_the_n64_preset_presses_once(self):
        cfg = self.n64("Mupen64Plus-Next.cfg")
        cfg.parent.mkdir(parents=True)
        cfg.write_text('video_driver = "vulkan"\ninput_screenshot = "f11"\n')
        self.run_script()
        lines = cfg.read_text().splitlines()
        self.assertIn('input_screenshot = "f11"', lines)
        self.assertNotIn('input_screenshot = "f3"', lines)
        for line in ('input_save_state = "f5"', 'input_load_state = "f7"', 'input_toggle_fast_forward = "f4"', 'input_fps_toggle = "nul"'):
            self.assertIn(line, lines)
        cfg.write_text('video_driver = "vulkan"\n')
        self.run_script()
        self.assertEqual('video_driver = "vulkan"\n', cfg.read_text())

    def test_the_ps1_and_ds_cores_take_the_keys_their_presets_press_once(self):
        ps1 = self.config_home / "retroarch/config/Beetle PSX/Beetle PSX.cfg"
        ds = self.config_home / "retroarch/config/melonDS DS/melonDS DS.cfg"
        ps1.parent.mkdir(parents=True)
        ps1.write_text('input_screenshot = "f11"\n')
        self.run_script()
        lines = ps1.read_text().splitlines()
        self.assertIn('input_screenshot = "f11"', lines)
        self.assertNotIn('input_screenshot = "f10"', lines)
        for line in ('input_load_state = "f1"', 'input_menu_toggle = "f4"', 'input_hold_fast_forward = "tab"'):
            self.assertIn(line, lines)
        for line in ('input_save_state = "insert"', 'input_load_state = "end"', 'input_menu_toggle = "f4"',
                     'input_hold_fast_forward = "space"', 'input_toggle_fast_forward = "nul"'):
            self.assertIn(line, ds.read_text().splitlines())
        ds.write_text("")
        self.run_script()
        self.assertEqual("", ds.read_text())

    def test_an_existing_option_file_switches_once_and_then_keeps_the_users_choice(self):
        opt = self.n64("Mupen64Plus-Next.opt")
        opt.parent.mkdir(parents=True)
        opt.write_text('mupen64plus-cpucore = "dynamic_recompiler"\nmupen64plus-rdp-plugin = "gliden64"\nmupen64plus-rsp-plugin = "hle"\n')
        self.run_script()
        text = opt.read_text()
        self.assertIn('mupen64plus-cpucore = "dynamic_recompiler"', text)
        self.assertIn('mupen64plus-rdp-plugin = "parallel"', text)
        self.assertIn('mupen64plus-rsp-plugin = "parallel"', text)
        opt.write_text('mupen64plus-rdp-plugin = "angrylion"\n')
        self.run_script()
        self.assertEqual('mupen64plus-rdp-plugin = "angrylion"\n', opt.read_text())

    def test_fmsx_starts_as_an_msx2(self):
        self.run_script()
        opt = self.config_home / "retroarch/config/fMSX/fMSX.opt"
        self.assertEqual('fmsx_mode = "MSX2"\n', opt.read_text())

    def test_fmsx_leaves_its_default_once_and_keeps_a_model_the_user_picked(self):
        opt = self.config_home / "retroarch/config/fMSX/fMSX.opt"
        opt.parent.mkdir(parents=True)
        opt.write_text('fmsx_mode = "MSX2+"\nfmsx_hires = "Off"\n')
        self.run_script()
        self.assertEqual(['fmsx_mode = "MSX2"', 'fmsx_hires = "Off"'], opt.read_text().splitlines())
        opt.write_text('fmsx_mode = "MSX2+"\n')
        self.run_script()
        self.assertEqual('fmsx_mode = "MSX2+"\n', opt.read_text())
        (opt.parent / ".droiddeck-msx2").unlink()
        opt.write_text('fmsx_mode = "MSX1"\n')
        self.run_script()
        self.assertEqual('fmsx_mode = "MSX1"\n', opt.read_text())


class RetroArchCache(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.tmp, True)
        self.cache = self.tmp / ".cache/retroarch"
        (self.cache / ".extract-0").mkdir(parents=True)
        (self.cache / ".extract-0/Game.pce").write_bytes(b"rom")
        (self.cache / "Game (J).pce").write_bytes(b"rom")
        self.proc = self.tmp / "proc"
        (self.proc / "41").mkdir(parents=True)
        self.running("bash")

    def running(self, name):
        (self.proc / "41/comm").write_text(name + "\n")

    def run_script(self, *args):
        env = {"PATH": "/usr/bin:/bin", "HOME": str(self.tmp), "DROIDDECK_PROC": str(self.proc)}
        subprocess.run([sys.executable, str(SCRIPT), *args], env=env, check=True, capture_output=True, timeout=60)
        return len(list(self.cache.iterdir()))

    def test_copies_a_killed_run_left_are_removed_unless_retroarch_runs(self):
        self.running("retroarch")
        self.assertEqual(2, self.run_script())
        self.running("bash")
        self.assertEqual(0, self.run_script())

    def test_they_are_removed_when_retroarch_is_the_program_being_started(self):
        self.assertEqual(2, self.run_script("--launch", "/usr/bin/duckstation-qt", "/root/ROMs/psx/Game.chd"))
        self.assertEqual(0, self.run_script("--launch", "/usr/bin/retroarch", "-f"))

    def test_a_cache_folder_the_user_chose_leaves_ours_alone(self):
        cfg = self.tmp / ".config/retroarch/retroarch.cfg"
        cfg.parent.mkdir(parents=True)
        cfg.write_text('cache_directory = "/mnt/cache"\n')
        self.assertEqual(2, self.run_script())

    def test_the_desktops_repeating_run_removes_nothing(self):
        source = SCRIPT.read_text().split("sys.stdout.reconfigure", 1)[0]
        with mock.patch.dict(os.environ, {"HOME": str(self.tmp), "DROIDDECK_PROC": str(self.proc)}):
            os.environ.pop("XDG_CONFIG_HOME", None)
            ns = {"__name__": "pad_defaults"}
            exec(compile(source, str(SCRIPT), "exec"), ns)
            ns["EVERY"] = True
            ns["retroarch_cache"](str(self.tmp / ".config/retroarch/retroarch.cfg"))
            self.assertEqual(2, len(list(self.cache.iterdir())))
            ns["EVERY"] = False
            ns["retroarch_cache"](str(self.tmp / ".config/retroarch/retroarch.cfg"))
            self.assertEqual(0, len(list(self.cache.iterdir())))


if __name__ == "__main__":
    unittest.main()
