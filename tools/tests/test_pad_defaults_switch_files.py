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


if __name__ == "__main__":
    unittest.main()
