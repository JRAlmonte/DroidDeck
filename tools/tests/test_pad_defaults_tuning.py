from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"
ELITE = "Snapdragon 8 Elite (SM8750)"
GEN1 = "Snapdragon 8 Gen 1 (SM8450)"


class PadDefaultsTuningTest(unittest.TestCase):
    def run_script(self, home, soc=None, maps=None):
        env = {"PATH": "/usr/bin:/bin", "HOME": str(home)}
        if soc:
            env["DD_SOC_NAME"] = soc
        if maps is not None:
            (Path(home) / "maps").write_text(maps)
            env["DROIDDECK_PROC_MAPS"] = str(Path(home) / "maps")
        return subprocess.run([sys.executable, str(SCRIPT)], env=env, capture_output=True, text=True, timeout=60)

    def section(self, path, name):
        lines = path.read_text().splitlines()
        start = lines.index(f"[{name}]") + 1
        out = {}
        for line in lines[start:]:
            if line.startswith("["):
                break
            if "=" in line:
                k, v = line.split("=", 1)
                out[k.strip()] = v.strip()
        return out

    def flatpak(self, home, app_id):
        (Path(home) / ".local/share/flatpak/app" / app_id).mkdir(parents=True)

    def test_the_resolution_follows_the_chip(self):
        for soc, scale in ((ELITE, "4"), (GEN1, "3"), (None, "2"), ("MediaTek MT6983", "2")):
            with tempfile.TemporaryDirectory() as home:
                self.run_script(home, soc)
                ini = Path(home) / ".config/duckstation/settings.ini"
                self.assertEqual(scale, self.section(ini, "GPU")["ResolutionScale"], soc)

    def test_a_resolution_the_user_chose_is_kept_and_tuning_happens_once(self):
        with tempfile.TemporaryDirectory() as home:
            ini = Path(home) / ".config/duckstation/settings.ini"
            ini.parent.mkdir(parents=True)
            ini.write_text("[GPU]\nResolutionScale = 6\n")
            self.run_script(home, ELITE)
            self.assertEqual("6", self.section(ini, "GPU")["ResolutionScale"])
        with tempfile.TemporaryDirectory() as home:
            ini = Path(home) / ".config/duckstation/settings.ini"
            self.run_script(home, ELITE)
            text = ini.read_text().replace("ResolutionScale = 4", "ResolutionScale = 1")
            ini.write_text(text)
            self.run_script(home, ELITE)
            self.assertEqual("1", self.section(ini, "GPU")["ResolutionScale"])

    def test_duckstation_stops_asking_about_updates_once(self):
        with tempfile.TemporaryDirectory() as home:
            ini = Path(home) / ".config/duckstation/settings.ini"
            ini.parent.mkdir(parents=True)
            ini.write_text("[AutoUpdater]\nLastVersion = abc\n")
            self.run_script(home, ELITE)
            self.assertEqual({"LastVersion": "abc", "CheckAtStartup": "false"}, self.section(ini, "AutoUpdater"))
            ini.write_text(ini.read_text().replace("CheckAtStartup = false", "CheckAtStartup = true"))
            self.run_script(home, ELITE)
            self.assertEqual("true", self.section(ini, "AutoUpdater")["CheckAtStartup"])
        with tempfile.TemporaryDirectory() as home:
            self.run_script(home, ELITE)
            ini = Path(home) / ".config/duckstation/settings.ini"
            self.assertEqual("false", self.section(ini, "AutoUpdater")["CheckAtStartup"])

    def test_duckstation_stops_asking_for_a_launcher_shortcut_once(self):
        with tempfile.TemporaryDirectory() as home:
            self.run_script(home, ELITE)
            ini = Path(home) / ".config/duckstation/settings.ini"
            self.assertEqual("true", self.section(ini, "Main")["NoDesktopFile"])
            ini.write_text(ini.read_text().replace("NoDesktopFile = true", "NoDesktopFile = false"))
            self.run_script(home, ELITE)
            self.assertEqual("false", self.section(ini, "Main")["NoDesktopFile"])

    def test_dolphin_gets_resolution_and_asynchronous_shaders(self):
        with tempfile.TemporaryDirectory() as home:
            (Path(home) / ".config/dolphin-emu").mkdir(parents=True)
            self.run_script(home, ELITE)
            gfx = self.section(Path(home) / ".config/dolphin-emu/GFX.ini", "Settings")
        self.assertEqual(("2", "2"), (gfx["InternalResolution"], gfx["ShaderCompilationMode"]))

    def test_ppsspp_from_the_store_opens_its_folder_in_vulkan(self):
        with tempfile.TemporaryDirectory() as home:
            self.flatpak(home, "org.ppsspp.PPSSPP")
            self.run_script(home, GEN1)
            ini = Path(home) / ".var/app/org.ppsspp.PPSSPP/config/ppsspp/PSP/SYSTEM/ppsspp.ini"
            self.assertEqual("/root/ROMs/psp", self.section(ini, "General")["CurrentDirectory"])
            graphics = self.section(ini, "Graphics")
        self.assertEqual(("3 (VULKAN)", "3"), (graphics["GraphicsBackend"], graphics["InternalResolution"]))

    def test_azahar_lists_the_3ds_folder_beside_its_own_entries(self):
        with tempfile.TemporaryDirectory() as home:
            self.flatpak(home, "org.azahar_emu.Azahar")
            self.run_script(home, ELITE)
            qt = Path(home) / ".var/app/org.azahar_emu.Azahar/config/azahar-emu/qt-config.ini"
            ui = self.section(qt, "UI")
            renderer = self.section(qt, "Renderer")
        self.assertEqual("3", ui["Paths\\gamedirs\\size"])
        self.assertEqual(["INSTALLED", "SYSTEM", "/root/ROMs/3ds"], [ui[f"Paths\\gamedirs\\{i}\\path"] for i in (1, 2, 3)])
        self.assertEqual("true", ui["Paths\\gamedirs\\3\\deep_scan"])
        self.assertEqual({"graphics_api": "2", "graphics_api\\default": "false", "resolution_factor": "3",
                          "async_shader_compilation": "true"}, {k: renderer[k] for k in
                          ("graphics_api", "graphics_api\\default", "resolution_factor", "async_shader_compilation")})

    def test_azahar_gets_a_screenshot_folder_unless_one_is_set(self):
        with tempfile.TemporaryDirectory() as home:
            self.flatpak(home, "org.azahar_emu.Azahar")
            self.run_script(home, ELITE)
            qt = Path(home) / ".var/app/org.azahar_emu.Azahar/config/azahar-emu/qt-config.ini"
            self.assertEqual(f"{home}/.var/app/org.azahar_emu.Azahar/data/azahar-emu/screenshots/", self.section(qt, "UI")["Paths\\screenshotPath"])
            own = Path(home) / ".config/azahar-emu/qt-config.ini"
            own.parent.mkdir(parents=True)
            own.write_text("[UI]\nPaths\\screenshotPath=/sdcard/Pictures\n")
            self.run_script(home, ELITE)
            self.assertEqual("/sdcard/Pictures", self.section(own, "UI")["Paths\\screenshotPath"])

    def test_azahar_shows_no_save_state_warning_unless_the_user_turned_it_back_on(self):
        with tempfile.TemporaryDirectory() as home:
            self.flatpak(home, "org.azahar_emu.Azahar")
            qt = Path(home) / ".var/app/org.azahar_emu.Azahar/config/azahar-emu/qt-config.ini"
            qt.parent.mkdir(parents=True)
            qt.write_text("[UI]\nsaveStateWarning=true\nsaveStateWarning\\default=true\n")
            self.run_script(home, ELITE)
            ui = self.section(qt, "UI")
            self.assertEqual(("false", "false"), (ui["saveStateWarning"], ui["saveStateWarning\\default"]))
            qt.write_text("[UI]\nsaveStateWarning=true\nsaveStateWarning\\default=false\n")
            self.run_script(home, ELITE)
            self.assertEqual("true", self.section(qt, "UI")["saveStateWarning"])

    def test_a_game_list_of_the_users_own_is_left_alone(self):
        with tempfile.TemporaryDirectory() as home:
            qt = Path(home) / ".config/azahar-emu/qt-config.ini"
            qt.parent.mkdir(parents=True)
            qt.write_text("[UI]\nPaths\\gamedirs\\1\\path=/sdcard/3ds\nPaths\\gamedirs\\size=1\n")
            self.run_script(home, ELITE)
            ui = self.section(qt, "UI")
        self.assertEqual(("1", "/sdcard/3ds"), (ui["Paths\\gamedirs\\size"], ui["Paths\\gamedirs\\1\\path"]))

    def test_eden_settings_carry_their_default_flags(self):
        with tempfile.TemporaryDirectory() as home:
            self.flatpak(home, "dev.eden_emu.eden")
            self.run_script(home, None)
            qt = Path(home) / ".var/app/dev.eden_emu.eden/config/eden/qt-config.ini"
            renderer = self.section(qt, "Renderer")
            ui = self.section(qt, "UI")
        self.assertEqual(("2", "false"), (renderer["resolution_setup"], renderer["resolution_setup\\default"]))
        self.assertEqual(("true", "false"), (renderer["use_asynchronous_shaders"], renderer["use_asynchronous_shaders\\default"]))
        self.assertEqual(["SDMC", "UserNAND", "SysNAND", "/root/ROMs/switch"], [ui[f"Paths\\gamedirs\\{i}\\path"] for i in (1, 2, 3, 4)])

    def test_a_yuzu_numbered_fork_is_tuned_in_its_own_numbers(self):
        with tempfile.TemporaryDirectory() as home:
            qt = Path(home) / ".config/sudachi/qt-config.ini"
            qt.parent.mkdir(parents=True)
            qt.write_text("[Renderer]\nresolution_setup\\default=true\nresolution_setup=2\n")
            self.run_script(home, ELITE)
            self.assertEqual("2", self.section(qt, "Renderer")["resolution_setup"])
            qt.write_text("[Renderer]\nresolution_setup\\default=true\nresolution_setup=2\n")
            (qt.parent / ".droiddeck-tuned-sudachi").unlink()
            self.run_script(home, None)
            self.assertEqual("1", self.section(qt, "Renderer")["resolution_setup"])

    def test_a_switch_fork_that_never_ran_gets_nothing(self):
        with tempfile.TemporaryDirectory() as home:
            (Path(home) / ".config/citron").mkdir(parents=True)
            self.run_script(home, ELITE)
            self.assertFalse((Path(home) / ".config/citron/qt-config.ini").exists())

    def test_flycast_rmg_and_xemu_get_their_folders(self):
        with tempfile.TemporaryDirectory() as home:
            for app in ("org.flycast.Flycast", "com.github.Rosalie241.RMG", "app.xemu.xemu"):
                self.flatpak(home, app)
            self.run_script(home, ELITE)
            fly = self.section(Path(home) / ".var/app/org.flycast.Flycast/config/flycast/emu.cfg", "config")
            rmg = self.section(Path(home) / ".var/app/com.github.Rosalie241.RMG/config/RMG/mupen64plus.cfg", "Rosalie's Mupen GUI RomBrowser")
            xemu = (Path(home) / ".var/app/app.xemu.xemu/data/xemu/xemu/xemu.toml").read_text()
        self.assertEqual(("/root/ROMs/dreamcast", "4", "1440"), (fly["Dreamcast.ContentPath"], fly["pvr.rend"], fly["rend.Resolution"]))
        self.assertEqual('"/root/ROMs/n64"', rmg["Directory"])
        for line in ('games_dir = "/root/ROMs/xbox"', "show_welcome = false", "surface_scale = 2"):
            self.assertIn(line, xemu)
        self.assertNotIn("renderer", xemu)

    def test_xemu_set_to_vulkan_by_an_earlier_build_goes_back_to_opengl_once(self):
        with tempfile.TemporaryDirectory() as home:
            self.flatpak(home, "app.xemu.xemu")
            toml = Path(home) / ".var/app/app.xemu.xemu/data/xemu/xemu/xemu.toml"
            toml.parent.mkdir(parents=True)
            toml.write_text('[display]\nrenderer = "VULKAN"\n')
            (toml.parent / ".droiddeck-tuned-xemu").touch()
            self.run_script(home, ELITE)
            self.assertEqual('"OPENGL"', self.section(toml, "display")["renderer"])
            toml.write_text('[display]\nrenderer = "VULKAN"\n')
            self.run_script(home, ELITE)
            self.assertEqual('"VULKAN"', self.section(toml, "display")["renderer"])

    def test_xemu_saved_by_xemu_itself_with_single_quotes_goes_back_to_opengl(self):
        with tempfile.TemporaryDirectory() as home:
            self.flatpak(home, "app.xemu.xemu")
            toml = Path(home) / ".var/app/app.xemu.xemu/data/xemu/xemu/xemu.toml"
            toml.parent.mkdir(parents=True)
            toml.write_text("[display]\nrenderer = 'VULKAN'\n")
            (toml.parent / ".droiddeck-tuned-xemu").touch()
            self.run_script(home, ELITE)
            self.assertEqual('"OPENGL"', self.section(toml, "display")["renderer"])

    def test_xemu_vulkan_the_user_chose_on_a_new_install_is_kept(self):
        with tempfile.TemporaryDirectory() as home:
            self.flatpak(home, "app.xemu.xemu")
            toml = Path(home) / ".var/app/app.xemu.xemu/data/xemu/xemu/xemu.toml"
            toml.parent.mkdir(parents=True)
            toml.write_text('[display]\nrenderer = "VULKAN"\n')
            self.run_script(home, ELITE)
            self.assertEqual('"VULKAN"', self.section(toml, "display")["renderer"])

    def test_rpcs3_scales_up_on_a_fast_chip_and_lists_the_ps3_folder(self):
        with tempfile.TemporaryDirectory() as home:
            self.run_script(home, ELITE)
            cfg = (Path(home) / ".config/rpcs3/config.yml").read_text()
            vfs = (Path(home) / ".config/rpcs3/vfs.yml").read_text()
        self.assertIn("Video:\n  Resolution Scale: 150\n", cfg)
        self.assertIn("Shader Mode:", cfg)
        self.assertEqual("/games/: /root/ROMs/ps3/\n", vfs)

    def test_a_linux_store_rpcs3_gets_player_1_the_shader_mode_and_the_ps3_folder(self):
        with tempfile.TemporaryDirectory() as home:
            self.flatpak(home, "net.rpcs3.RPCS3")
            self.run_script(home, ELITE)
            d = Path(home) / ".var/app/net.rpcs3.RPCS3/config/rpcs3"
            pad = (d / "input_configs/global/Default.yml").read_text()
            cfg = (d / "config.yml").read_text()
            vfs = (d / "vfs.yml").read_text()
        self.assertIn("Player 1 Input:", pad)
        self.assertIn("Shader Mode: Async Recompiler (multi-threaded)", cfg)
        self.assertIn("Resolution Scale: 150", cfg)
        self.assertEqual("/games/: /root/ROMs/ps3/\n", vfs)

    def test_rpcs3_interprets_on_a_39_bit_address_space_once(self):
        phone = "5c0a400000-5c0a5a1000 r--p 00000000 fd:2c 4005 /usr/bin/python3\n7ff5792000-7ff57b4000 rw-p 0 00:00 0 [stack]\n"
        with tempfile.TemporaryDirectory() as home:
            cfg = Path(home) / ".config/rpcs3/config.yml"
            cfg.parent.mkdir(parents=True)
            cfg.write_text("Core:\n  PPU Decoder: Recompiler (LLVM)\n  PPU Threads: 2\nVideo:\n  Resolution Scale: 100\n")
            out = self.run_script(home, ELITE, phone)
            text = cfg.read_text()
            self.assertIn("Core:\n  SPU Decoder: Interpreter (dynamic)\n  PPU Decoder: Interpreter (static)\n  PPU Threads: 2\nVideo:", text)
            self.assertIn("RPCS3: PPU Decoder Interpreter (static), SPU Decoder Interpreter (dynamic)", out.stdout)
            cfg.write_text(text.replace("Interpreter (static)", "Recompiler (LLVM)"))
            self.run_script(home, ELITE, phone)
            self.assertIn("PPU Decoder: Recompiler (LLVM)", cfg.read_text())

    def test_rpcs3_keeps_its_recompilers_where_the_address_space_holds_them(self):
        desktop = "55d0c6a00000-55d0c6a21000 r--p 00000000 08:02 1 /usr/bin/python3\n7ffd3e1f2000-7ffd3e213000 rw-p 0 00:00 0 [stack]\n"
        with tempfile.TemporaryDirectory() as home:
            self.run_script(home, ELITE, desktop)
            self.assertNotIn("Decoder", (Path(home) / ".config/rpcs3/config.yml").read_text())

    def test_no_linux_store_rpcs3_folder_is_made_while_its_flatpak_is_not_installed(self):
        with tempfile.TemporaryDirectory() as home:
            self.run_script(home, ELITE)
            self.assertFalse((Path(home) / ".var/app/net.rpcs3.RPCS3").exists())


    def test_ppsspp_file_with_a_byte_order_mark_keeps_the_users_folder_and_its_one_general_section(self):
        with tempfile.TemporaryDirectory() as home:
            self.flatpak(home, "org.ppsspp.PPSSPP")
            ini = Path(home) / ".var/app/org.ppsspp.PPSSPP/config/ppsspp/PSP/SYSTEM/ppsspp.ini"
            ini.parent.mkdir(parents=True)
            ini.write_text("\ufeff[General]\nCurrentDirectory = /sdcard/mine\n", encoding="utf-8")
            self.run_script(home, GEN1)
            text = ini.read_text(encoding="utf-8")
        self.assertTrue(text.startswith("\ufeff[General]\nCurrentDirectory = /sdcard/mine\n"))
        self.assertEqual(1, text.count("[General]"))
        self.assertIn("GraphicsBackend = 3 (VULKAN)", text)

if __name__ == "__main__":
    unittest.main()
