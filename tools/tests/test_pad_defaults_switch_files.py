import os
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest import mock

SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"
NCA = "0123456789abcdef0123456789abcdef"


def load(home, roms):
    source = SCRIPT.read_text().split("sys.stdout.reconfigure", 1)[0]
    with mock.patch.dict(os.environ, {"HOME": str(home)}, clear=False):
        os.environ.pop("XDG_CONFIG_HOME", None)
        ns = {"__name__": "pad_defaults"}
        exec(compile(source, str(SCRIPT), "exec"), ns)
    ns["ROMS"] = str(roms)
    return ns


class SwitchFilesTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.home = Path(self.tmp.name) / "home"
        self.roms = Path(self.tmp.name) / "ROMs"
        self.bios = self.roms / "Switch/bios"
        self.bios.mkdir(parents=True)
        self.ns = load(self.home, self.roms)

    def firmware(self, name="Firmware 19.0.1.zip"):
        with zipfile.ZipFile(self.bios / name, "w") as z:
            z.writestr(f"{NCA}.cnmt.nca", b"meta")
            z.writestr(f"{NCA[::-1]}.nca/00", b"data")
            z.writestr("readme.txt", b"x")

    def test_keys_and_firmware_go_to_ryujinx_in_its_own_layout(self):
        (self.bios / "prod.keys").write_text("keys")
        (self.bios / "title.keys").write_text("titles")
        self.firmware()
        ryujinx = self.home / ".config/Ryujinx"
        ryujinx.mkdir(parents=True)
        self.ns["switch_files"]()
        self.assertEqual("keys", (ryujinx / "system/prod.keys").read_text())
        self.assertEqual("titles", (ryujinx / "system/title.keys").read_text())
        registered = ryujinx / "bis/system/Contents/registered"
        self.assertEqual({f"{NCA}.nca", f"{NCA[::-1]}.nca"}, {p.name for p in registered.iterdir()})
        self.assertEqual(b"meta", (registered / f"{NCA}.nca/00").read_bytes())

    def test_the_yuzu_family_gets_flat_firmware_in_its_data_folder(self):
        (self.bios / "prod.keys").write_text("keys")
        self.firmware()
        (self.home / ".local/share/eden").mkdir(parents=True)
        self.ns["switch_files"]()
        eden = self.home / ".local/share/eden"
        self.assertEqual("keys", (eden / "keys/prod.keys").read_text())
        self.assertEqual({f"{NCA}.cnmt.nca", f"{NCA[::-1]}.nca"}, {p.name for p in (eden / "nand/system/Contents/registered").iterdir()})
        self.assertFalse((self.home / ".local/share/citron").exists())

    def test_firmware_already_installed_is_left_alone_and_needs_the_keys(self):
        self.firmware()
        self.ns["switch_files"]()
        self.assertFalse((self.home / ".local/share/eden/nand").exists())
        (self.bios / "prod.keys").write_text("keys")
        registered = self.home / ".local/share/eden/nand/system/Contents/registered"
        registered.mkdir(parents=True)
        (registered / "mine.nca").write_text("x")
        self.ns["switch_files"]()
        self.assertEqual(["mine.nca"], [p.name for p in registered.iterdir()])

    def test_cemu_and_retroarch_take_their_files_from_their_systems(self):
        (self.roms / "wiiu/bios").mkdir(parents=True)
        (self.roms / "wiiu/bios/keys.txt").write_text("cemu")
        (self.home / ".local/share/Cemu").mkdir(parents=True)
        (self.roms / "segacd/BIOS").mkdir(parents=True)
        (self.roms / "segacd/BIOS/bios_CD_U.bin").write_text("sega")
        (self.home / ".config/retroarch").mkdir(parents=True)
        self.ns["cemu_keys"]()
        self.ns["retroarch_bios"]()
        self.assertEqual("cemu", (self.home / ".local/share/Cemu/keys.txt").read_text())
        self.assertEqual("sega", (self.home / ".config/retroarch/system/bios_CD_U.bin").read_text())

    def test_a_bios_folder_is_found_whatever_its_capitals(self):
        (self.roms / "segacd/Bios").mkdir(parents=True)
        (self.roms / "segacd/Bios/bios_CD_U.bin").write_text("sega")
        (self.roms / "segacd/Firmware").mkdir()
        self.assertEqual([str(self.roms / "segacd/Bios"), str(self.roms / "segacd/Firmware")], self.ns["held_folders"](("segacd",)))

    def test_azahar_lists_a_folder_named_as_romm_names_the_new_3ds(self):
        (self.roms / "new-nintendo-3ds").mkdir()
        (self.home / ".local/share/flatpak/app/org.azahar_emu.Azahar").mkdir(parents=True)
        self.ns["tuning_azahar"]()
        qt = self.home / ".var/app/org.azahar_emu.Azahar/config/azahar-emu/qt-config.ini"
        self.assertIn(f"Paths\\gamedirs\\3\\path={self.roms}/new-nintendo-3ds", qt.read_text().splitlines())

    def test_retroarch_takes_the_5200_and_neo_geo_bios_from_their_systems(self):
        (self.roms / "atari5200/bios").mkdir(parents=True)
        (self.roms / "atari5200/bios/5200.rom").write_text("5200")
        (self.roms / "neogeomvs/bios").mkdir(parents=True)
        (self.roms / "neogeomvs/bios/neogeo.zip").write_text("neo")
        (self.home / ".config/retroarch").mkdir(parents=True)
        self.ns["retroarch_bios"]()
        self.assertEqual("5200", (self.home / ".config/retroarch/system/5200.rom").read_text())
        self.assertEqual("neo", (self.home / ".config/retroarch/system/neogeo.zip").read_text())

    def test_retroarch_takes_the_msx_and_lynx_bios_from_their_systems(self):
        (self.roms / "msx/bios").mkdir(parents=True)
        for name in ("MSX2.ROM", "MSX2EXT.ROM", "DISK.ROM"):
            (self.roms / "msx/bios" / name).write_text(name)
        (self.roms / "lynx/bios").mkdir(parents=True)
        (self.roms / "lynx/bios/lynxboot.img").write_text("boot")
        (self.home / ".config/retroarch").mkdir(parents=True)
        self.ns["retroarch_bios"]()
        system = self.home / ".config/retroarch/system"
        for name in ("MSX2.ROM", "MSX2EXT.ROM", "DISK.ROM"):
            self.assertEqual(name, (system / name).read_text())
        self.assertFalse((system / "MSX.ROM").exists())
        self.assertEqual("boot", (system / "lynxboot.img").read_text())

    def test_saturn_bios_files_are_named_for_the_cores_by_their_checksums(self):
        held = self.roms / "saturn/bios"
        held.mkdir(parents=True)
        sums = self.ns["RETROARCH_BIOS_SUMS"][("saturn",)]
        us, jp101 = sums[0][1][0], sums[1][1][0]
        found = {}
        for name, text in (("Sega Saturn BIOS (USA).bin", "us"), ("Sega Saturn BIOS v1.01 (JAP).bin", "jp101"), ("notes.txt", "x")):
            (held / name).write_text(text)
            found[self.ns["md5_of"](str(held / name))] = text
        self.ns["RETROARCH_BIOS_SUMS"][("saturn",)] = (
            ("mpr-17933.bin", (next(k for k, v in found.items() if v == "us"),)),
            ("sega_101.bin", (next(k for k, v in found.items() if v == "jp101"),)))
        (self.home / ".config/retroarch").mkdir(parents=True)
        self.ns["retroarch_bios"]()
        system = self.home / ".config/retroarch/system"
        self.assertEqual({"mpr-17933.bin": "us", "sega_101.bin": "jp101"},
                         {p.name: p.read_text() for p in system.iterdir()})
        self.assertEqual(("3240872c70984b6cbfda1586cab68dbe", "85ec9ca47d8f6807718151cbcca8b964"), (us, jp101))


    def rpcs3(self, body):
        program = Path(self.tmp.name) / "rpcs3.AppImage"
        program.write_text("#!/bin/sh\necho \"$@\" >> \"$HOME/ran\"\n" + body)
        program.chmod(0o755)
        self.ns["RPCS3_PROGRAM"] = str(program)
        self.ns["APPIMAGE_EXEC"] = str(Path(self.tmp.name) / "droiddeck-appimage-exec")
        self.ns["PROC"] = str(Path(self.tmp.name) / "proc")
        (Path(self.tmp.name) / "proc/7").mkdir(parents=True)
        (Path(self.tmp.name) / "proc/7/comm").write_text("bash\n")
        held = self.roms / "ps3/bios"
        held.mkdir(parents=True)
        (held / "PS3UPDAT.PUP").write_bytes(b"SCEUF")
        self.home.mkdir(exist_ok=True)
        return held / "PS3UPDAT.PUP"

    def test_rpcs3_installs_the_firmware_file_once_without_its_window(self):
        pup = self.rpcs3('mkdir -p "$HOME/.config/rpcs3/dev_flash/vsh/etc" && echo 4.70 > "$HOME/.config/rpcs3/dev_flash/vsh/etc/version.txt"\n')
        with mock.patch.dict(os.environ, {"HOME": str(self.home)}):
            self.ns["rpcs3_firmware"]()
            self.ns["rpcs3_firmware"]()
        self.assertEqual([f"--headless --installfw {pup}"], (self.home / "ran").read_text().splitlines())

    def test_rpcs3_installs_through_the_appimage_launcher_where_there_is_one(self):
        pup = self.rpcs3('mkdir -p "$HOME/.config/rpcs3/dev_flash/vsh/etc" && echo 4.70 > "$HOME/.config/rpcs3/dev_flash/vsh/etc/version.txt"\n')
        launcher = Path(self.ns["APPIMAGE_EXEC"])
        launcher.write_text('#!/bin/sh\necho "$1" > "$HOME/launched"\nexec "$@"\n')
        launcher.chmod(0o755)
        with mock.patch.dict(os.environ, {"HOME": str(self.home)}):
            self.ns["rpcs3_firmware"]()
        self.assertEqual(self.ns["RPCS3_PROGRAM"], (self.home / "launched").read_text().strip())
        self.assertEqual([f"--headless --installfw {pup}"], (self.home / "ran").read_text().splitlines())

    def test_the_firmware_install_waits_for_rpcs3_to_be_the_program_started(self):
        self.rpcs3("")
        with mock.patch.dict(os.environ, {"HOME": str(self.home)}):
            self.ns["LAUNCH"] = ["/usr/bin/retroarch", "-f"]
            self.ns["rpcs3_firmware"]()
            self.assertFalse((self.home / "ran").exists())
            self.ns["LAUNCH"] = [self.ns["RPCS3_PROGRAM"], "--no-gui"]
            self.ns["rpcs3_firmware"]()
        self.assertEqual(1, len((self.home / "ran").read_text().splitlines()))

    def test_a_firmware_file_rpcs3_refused_is_not_tried_again_until_it_changes(self):
        pup = self.rpcs3("exit 1\n")
        with mock.patch.dict(os.environ, {"HOME": str(self.home)}):
            self.ns["rpcs3_firmware"]()
            self.ns["rpcs3_firmware"]()
            self.assertEqual(1, len((self.home / "ran").read_text().splitlines()))
            pup.write_bytes(b"SCEUF again")
            self.ns["rpcs3_firmware"]()
        self.assertEqual(2, len((self.home / "ran").read_text().splitlines()))

    def test_no_firmware_install_starts_while_rpcs3_runs(self):
        self.rpcs3("exit 1\n")
        (Path(self.tmp.name) / "proc/7/comm").write_text("AppRun.wrapped\n")
        (Path(self.tmp.name) / "proc/7/exe").symlink_to("/root/.cache/droiddeck-appimage/0/squashfs-root/usr/bin/rpcs3")
        with mock.patch.dict(os.environ, {"HOME": str(self.home)}):
            self.ns["rpcs3_firmware"]()
        self.assertFalse((self.home / "ran").exists())

    def test_xemu_takes_its_bios_mcpx_and_disk_and_keeps_a_path_that_still_works(self):
        xbox = self.roms / "xbox/bios"
        xbox.mkdir(parents=True)
        (xbox / "Complex_4627.bin").write_bytes(b"\0" * 1048576)
        (xbox / "mcpx_1.0.bin").write_bytes(b"\0" * 512)
        (xbox / "xbox_hdd.qcow2").write_bytes(b"disk")
        toml = self.home / ".local/share/xemu/xemu/xemu.toml"
        toml.parent.mkdir(parents=True)
        mine = self.home / "my-mcpx.bin"
        mine.write_bytes(b"\0" * 512)
        toml.write_text(f'[sys.files]\nbootrom_path = "{mine}"\nflashrom_path = "/gone/bios.bin"\n')
        self.ns["emulator_files"]()
        get = lambda key: self.ns["toml_file_get"](str(toml), "sys.files", key).strip('"')
        self.assertEqual(str(mine), get("bootrom_path"))
        self.assertEqual(str(xbox / "Complex_4627.bin"), get("flashrom_path"))
        self.assertEqual(str(xbox / "xbox_hdd.qcow2"), get("hdd_path"))

    def test_a_file_changed_in_the_emulators_folder_stays_until_the_bios_folders_changes(self):
        (self.roms / "wiiu/bios").mkdir(parents=True)
        held = self.roms / "wiiu/bios/keys.txt"
        held.write_text("dump")
        target = self.home / ".local/share/Cemu/keys.txt"
        target.parent.mkdir(parents=True)
        self.ns["cemu_keys"]()
        target.write_text("dump\nadded by hand")
        self.ns["cemu_keys"]()
        self.assertEqual("dump\nadded by hand", target.read_text())
        self.assertEqual(["keys.txt"], [p.name for p in target.parent.iterdir()])
        held.write_text("a newer dump")
        self.ns["cemu_keys"]()
        self.assertEqual("a newer dump", target.read_text())

    def test_a_file_the_emulator_already_had_is_not_written_over(self):
        (self.roms / "wiiu/bios").mkdir(parents=True)
        (self.roms / "wiiu/bios/keys.txt").write_text("dump")
        target = self.home / ".local/share/Cemu/keys.txt"
        target.parent.mkdir(parents=True)
        target.write_text("the user's own")
        self.ns["cemu_keys"]()
        self.assertEqual("the user's own", target.read_text())

    def test_a_damaged_firmware_zip_still_leaves_every_emulator_its_keys(self):
        (self.bios / "prod.keys").write_text("keys")
        self.firmware()
        (self.home / ".config/Ryujinx").mkdir(parents=True)
        (self.home / ".local/share/eden").mkdir(parents=True)
        with mock.patch.dict(self.ns, {"unpack_firmware": mock.Mock(side_effect=zipfile.BadZipFile("bad CRC"))}):
            self.ns["switch_files"]()
        self.assertEqual("keys", (self.home / ".config/Ryujinx/system/prod.keys").read_text())
        self.assertEqual("keys", (self.home / ".local/share/eden/keys/prod.keys").read_text())

    def test_firmware_waits_for_its_own_emulator_to_be_started(self):
        (self.bios / "prod.keys").write_text("keys")
        self.firmware()
        ryujinx = self.home / ".config/Ryujinx"
        ryujinx.mkdir(parents=True)
        self.ns["LAUNCH"] = ["/usr/bin/retroarch", "-f"]
        self.ns["switch_files"]()
        self.assertEqual("keys", (ryujinx / "system/prod.keys").read_text())
        self.assertFalse((ryujinx / "bis").exists())
        self.ns["LAUNCH"] = ["/usr/local/bin/droiddeck-flatpak-run", "--command=env", "io.github.ryubing.Ryujinx"]
        self.ns["switch_files"]()
        self.assertTrue((ryujinx / "bis/system/Contents/registered").is_dir())

    def test_xemu_keeps_a_working_path_it_wrote_in_single_quotes(self):
        xbox = self.roms / "xbox/bios"
        xbox.mkdir(parents=True)
        (xbox / "mcpx_1.0.bin").write_bytes(b"\0" * 512)
        toml = self.home / ".local/share/xemu/xemu/xemu.toml"
        toml.parent.mkdir(parents=True)
        mine = self.home / "my-mcpx.bin"
        mine.write_bytes(b"\0" * 512)
        text = f"[sys.files]\nbootrom_path = '{mine}'\n"
        toml.write_text(text)
        self.ns["emulator_files"]()
        self.assertEqual(text, toml.read_text())

    def test_a_link_to_nothing_in_the_xbox_bios_folder_is_passed_over(self):
        xbox = self.roms / "xbox/bios"
        xbox.mkdir(parents=True)
        (xbox / "a.bin").symlink_to(self.home / "gone")
        (xbox / "Complex_4627.bin").write_bytes(b"\0" * 262144)
        self.assertEqual({"flashrom_path": str(xbox / "Complex_4627.bin")}, self.ns["xemu_bios"](str(xbox)))

    def test_no_xbox_bios_folder_is_made_without_xemu(self):
        self.ns["xemu_files"]()
        self.assertFalse((self.roms / "xbox").exists())

    def test_the_program_started_is_told_from_its_options_and_never_from_the_game(self):
        source = SCRIPT.read_text().split("sys.stdout.reconfigure", 1)[0]
        def launching(name, *argv):
            ns = {"__name__": "pad_defaults"}
            with mock.patch("sys.argv", ["droiddeck-pad-defaults", "--launch", *argv]):
                exec(compile(source, str(SCRIPT), "exec"), ns)
            return ns["launching"](name)
        self.assertTrue(launching("ryujinx", "/usr/local/bin/droiddeck-flatpak-run", "--command=env", "io.github.ryubing.Ryujinx", "DDNATV_BECOME=app"))
        self.assertTrue(launching("eden", "/usr/local/bin/droiddeck-appimage-run", "/root/Applications/Eden.AppImage", "-f", "-g", "/root/ROMs/switch/a.nsp"))
        self.assertFalse(launching("rpcs3", "/usr/bin/retroarch", "-f", "/root/ROMs/psx/RPCS3 demo.chd"))

    def test_a_program_run_as_the_apps_user_is_let_into_the_display(self):
        source = SCRIPT.read_text().split("sys.stdout.reconfigure", 1)[0]
        def calls(display, *argv):
            ns = {"__name__": "pad_defaults"}
            with mock.patch("sys.argv", ["droiddeck-pad-defaults", "--launch", *argv]):
                exec(compile(source, str(SCRIPT), "exec"), ns)
            run = mock.Mock(return_value=mock.Mock(returncode=0))
            env = {"DISPLAY": display} if display else {}
            with mock.patch.dict(os.environ, env, clear=True), mock.patch("subprocess.run", run), \
                    mock.patch("shutil.which", return_value="/usr/bin/xhost"):
                ns["app_user_display"]()
            return [c.args[0] for c in run.call_args_list]
        ryujinx = ("/usr/local/bin/droiddeck-flatpak-run", "--command=env", "io.github.ryubing.Ryujinx", "DDNATV_BECOME=app", "ryujinx-wrapper")
        self.assertEqual([["xhost", "+local:"]], calls(":0", *ryujinx))
        self.assertEqual([], calls(None, *ryujinx))
        self.assertEqual([], calls(":0", "/usr/local/bin/droiddeck-flatpak-run", "org.flycast.Flycast", "/root/ROMs/dreamcast/a.gdi"))

    def test_a_firmware_install_that_ran_out_of_time_is_tried_once_more_and_then_left_until_the_file_changes(self):
        pup = self.rpcs3("sleep 30\n")
        self.ns["RPCS3_FIRMWARE_SECONDS"] = 0.3
        with mock.patch.dict(os.environ, {"HOME": str(self.home)}):
            self.ns["rpcs3_firmware"]()
            self.ns["rpcs3_firmware"]()
            self.assertEqual(2, len((self.home / "ran").read_text().splitlines()))
            self.ns["rpcs3_firmware"]()
            self.assertEqual(2, len((self.home / "ran").read_text().splitlines()))
            pup.write_bytes(b"SCEUF again")
            self.ns["rpcs3_firmware"]()
        self.assertEqual(3, len((self.home / "ran").read_text().splitlines()))

    def test_the_flatpak_rpcs3_does_not_wait_for_the_appimages_firmware(self):
        self.rpcs3("")
        with mock.patch.dict(os.environ, {"HOME": str(self.home)}):
            self.ns["LAUNCH"] = ["/usr/local/bin/droiddeck-flatpak-run", "net.rpcs3.RPCS3", "--no-gui"]
            self.ns["rpcs3_firmware"]()
        self.assertFalse((self.home / "ran").exists())

    def test_an_xbox_file_name_with_a_quote_is_written_so_xemu_reads_it_back(self):
        xbox = self.roms / "xbox/bios"
        xbox.mkdir(parents=True)
        odd = xbox / 'mcpx "1.0" \\v2.bin'
        odd.write_bytes(b"\0" * 512)
        (xbox / "mcpx\nhdd_path = 1.bin").write_bytes(b"\0" * 512)
        toml = self.home / ".local/share/xemu/xemu/xemu.toml"
        toml.parent.mkdir(parents=True)
        self.ns["xemu_files"]()
        first = toml.read_text()
        self.assertEqual(str(odd), self.ns["toml_text"](self.ns["toml_file_get"](str(toml), "sys.files", "bootrom_path")))
        self.assertNotIn("hdd_path", first)
        self.ns["xemu_files"]()
        self.assertEqual(first, toml.read_text())

    def test_a_firmware_zip_python_cannot_read_still_leaves_every_emulator_its_keys(self):
        (self.bios / "prod.keys").write_text("keys")
        self.firmware()
        for folder in (".config/Ryujinx", ".local/share/eden"):
            (self.home / folder).mkdir(parents=True)
        with mock.patch.dict(self.ns, {"unpack_firmware": mock.Mock(side_effect=RuntimeError("encrypted"))}):
            self.ns["switch_files"]()
        self.assertEqual("keys", (self.home / ".config/Ryujinx/system/prod.keys").read_text())
        self.assertEqual("keys", (self.home / ".local/share/eden/keys/prod.keys").read_text())

    def test_a_firmware_zip_larger_than_a_firmware_is_not_unpacked(self):
        (self.bios / "prod.keys").write_text("keys")
        self.firmware()
        ryujinx = self.home / ".config/Ryujinx"
        ryujinx.mkdir(parents=True)
        self.ns["FIRMWARE_LIMIT"] = 5
        self.ns["switch_files"]()
        self.assertFalse((ryujinx / "bis/system/Contents/registered").exists())
        self.assertEqual([], [p.name for p in (ryujinx / "bis/system/Contents").glob(".*")])

    def test_a_file_too_large_for_its_kind_is_passed_over_and_the_next_one_copied(self):
        (self.bios / "prod.keys").write_text("far too many keys")
        (self.bios / "title.keys").write_text("t")
        ryujinx = self.home / ".config/Ryujinx"
        ryujinx.mkdir(parents=True)
        self.ns["FILE_LIMIT"] = 4
        self.ns["switch_files"]()
        self.assertFalse((ryujinx / "system/prod.keys").exists())
        self.assertEqual("t", (ryujinx / "system/title.keys").read_text())

    def test_the_desktops_repeating_run_leaves_an_open_emulators_settings_for_later(self):
        proc = Path(self.tmp.name) / "proc"
        (proc / "9").mkdir(parents=True)
        (proc / "9/cmdline").write_bytes(b"/app/bin/azahar\0/root/ROMs/3ds/a.3ds\0")
        (proc / str(os.getpid())).mkdir()
        (proc / str(os.getpid()) / "cmdline").write_bytes(b"python3\0droiddeck-pad-defaults\0azahar\0")
        self.ns["PROC"] = str(proc)
        self.ns["EVERY"] = True
        folder = self.home / ".config/azahar-emu"
        folder.mkdir(parents=True)
        for step in ("tuning_azahar", "azahar_pad", "keys_azahar"):
            self.ns[step]()
        self.assertEqual([], [p.name for p in folder.iterdir()])
        (proc / "9/cmdline").write_bytes(b"/usr/bin/dolphin\0")
        for step in ("tuning_azahar", "azahar_pad"):
            self.ns[step]()
        self.assertTrue((folder / ".droiddeck-tuned-azahar").exists())
        self.assertTrue((folder / ".droiddeck-pad").exists())
        (self.home / ".config/dolphin-emu").mkdir()
        self.ns["tuning_dolphin"]()
        self.assertTrue((self.home / ".config/dolphin-emu/.droiddeck-tuned-dolphin").exists())

if __name__ == "__main__":
    unittest.main()
