import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"

KEYBOARD = {"backend": "WindowKeyboard", "id": "0", "player_index": "Player1", "controller_type": "ProController", "version": 1}


PAD_ID = "0-00000003-045e-0000-8e02-000010010000"
SESSION = {"FAKE_EVDEV_IDENTITY": "xbox360"}


class PadDefaultsRyujinxTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.home = Path(self.tmp.name) / "home"
        self.sysfs = Path(self.tmp.name) / "input"
        self.home.mkdir()
        self.sysfs.mkdir()

    def pad(self, node, name="Xbox 360 Controller (%d)", vendor="045e", product="028e"):
        base = self.sysfs / f"input{node}"
        (base / "id").mkdir(parents=True)
        (base / "name").write_text((name % node if "%d" in name else name) + "\n")
        for key, value in (("bustype", "0003"), ("vendor", vendor), ("product", product), ("version", "0110")):
            (base / "id" / key).write_text(value + "\n")

    def config(self, folder=".config/Ryujinx", players=(KEYBOARD,)):
        cfg = self.home / folder / "Config.json"
        cfg.parent.mkdir(parents=True, exist_ok=True)
        cfg.write_text(json.dumps({"version": 70, "start_fullscreen": False, "input_config": list(players)}))
        return cfg

    def run_script(self, maps=None, session=None):
        env = {"PATH": "/usr/bin:/bin", "HOME": str(self.home), "DROIDDECK_INPUT_CLASS": str(self.sysfs), **(session or {})}
        if maps is not None:
            path = Path(self.tmp.name) / "maps"
            path.write_text(maps)
            env["DROIDDECK_PROC_MAPS"] = str(path)
        return subprocess.run([sys.executable, str(SCRIPT)], env=env, capture_output=True, text=True, timeout=60)

    def player1(self, cfg):
        players = [c for c in json.loads(cfg.read_text())["input_config"] if c["player_index"] == "Player1"]
        self.assertEqual(1, len(players))
        return players[0]

    def test_the_stock_keyboard_gives_way_to_the_pad(self):
        self.pad(3)
        cfg = self.config()
        out = self.run_script()
        self.assertIn("Ryujinx: Player 1 on the controller", out.stdout)
        player = self.player1(cfg)
        self.assertEqual("GamepadSDL2", player["backend"])
        self.assertEqual(PAD_ID, player["id"])
        self.assertEqual("B", player["right_joycon"]["button_a"])
        self.assertEqual("LeftTrigger", player["left_joycon"]["button_zl"])
        self.assertEqual(70, json.loads(cfg.read_text())["version"])

    def test_a_flatpak_install_is_found_too(self):
        self.pad(0)
        cfg = self.config(".var/app/io.github.ryubing.Ryujinx/config/Ryujinx")
        self.run_script()
        self.assertEqual(PAD_ID, self.player1(cfg)["id"])

    def test_the_lowest_pad_is_player_one_and_other_devices_are_not_pads(self):
        self.pad(7, product="11ff", vendor="28de")
        self.pad(4)
        self.pad(1, name="Some Keyboard", vendor="1234", product="5678")
        cfg = self.config()
        self.run_script()
        self.assertEqual(PAD_ID, self.player1(cfg)["id"])

    def test_a_controller_the_user_set_up_is_never_replaced(self):
        self.pad(0)
        own = dict(KEYBOARD, backend="GamepadSDL2", id="0-own")
        cfg = self.config(players=(own,))
        self.run_script()
        self.assertEqual("0-own", self.player1(cfg)["id"])
        cfg.write_text(json.dumps({"input_config": [KEYBOARD]}))
        self.run_script()
        self.assertEqual("WindowKeyboard", self.player1(cfg)["backend"])

    def test_the_id_follows_the_pad_until_the_user_changes_it(self):
        self.pad(0, vendor="28de", product="11ff")
        cfg = self.config()
        self.run_script()
        self.assertEqual("0-00000003-28de-0000-ff11-000010010000", self.player1(cfg)["id"])
        (self.sysfs / "input0").rename(self.sysfs / "input2")
        (self.sysfs / "input2/id/vendor").write_text("045e\n")
        (self.sysfs / "input2/id/product").write_text("028e\n")
        self.run_script()
        self.assertEqual(PAD_ID, self.player1(cfg)["id"])
        data = json.loads(cfg.read_text())
        data["input_config"][0]["id"] = "0-mine"
        cfg.write_text(json.dumps(data))
        (self.sysfs / "input2").rename(self.sysfs / "input5")
        self.run_script()
        self.assertEqual("0-mine", self.player1(cfg)["id"])

    def test_an_id_with_the_name_checksum_is_replaced(self):
        self.pad(0)
        old = "0-615e0003-045e-0000-8e02-000010010000"
        cfg = self.config(players=(dict(KEYBOARD, backend="GamepadSDL2", id=old),))
        (cfg.parent / ".droiddeck-pad").write_text(old + "\n")
        out = self.run_script()
        self.assertIn("Ryujinx: Player 1 on the controller", out.stdout)
        self.assertEqual(PAD_ID, self.player1(cfg)["id"])

    def test_the_session_pad_is_bound_before_its_first_input(self):
        cfg = self.config()
        out = self.run_script(session=SESSION)
        self.assertIn("Ryujinx: Player 1 on the controller", out.stdout)
        self.assertEqual(PAD_ID, self.player1(cfg)["id"])

    def test_a_steam_session_pad_is_not_guessed(self):
        for extra in ({"FAKE_EVDEV_STEAM_VIRTUAL": "1"}, {"FAKE_EVDEV_DECK": "1"}):
            with self.subTest(extra=extra):
                cfg = self.config()
                self.run_script(session={**SESSION, **extra})
                self.assertEqual("WindowKeyboard", self.player1(cfg)["backend"])

    def test_nothing_is_written_without_a_pad_or_a_config(self):
        cfg = self.config()
        before = cfg.read_text()
        self.run_script()
        self.assertEqual(before, cfg.read_text())
        self.pad(0)
        cfg.unlink()
        self.run_script()
        self.assertFalse(cfg.exists())

    def test_the_switch_folder_is_listed_once_and_without_a_pad(self):
        cfg = self.config()
        data = json.loads(cfg.read_text())
        data["game_dirs"] = []
        cfg.write_text(json.dumps(data))
        out = self.run_script()
        self.assertIn("Ryujinx: games listed from the ROMs folder", out.stdout)
        self.assertEqual(["/root/ROMs/switch"], json.loads(cfg.read_text())["game_dirs"])
        self.assertEqual("WindowKeyboard", self.player1(cfg)["backend"])
        data["game_dirs"] = []
        cfg.write_text(json.dumps(data))
        self.run_script()
        self.assertEqual([], json.loads(cfg.read_text())["game_dirs"])

    def test_game_folders_the_user_chose_are_kept_and_the_pad_is_still_bound(self):
        self.pad(0)
        cfg = self.config()
        data = json.loads(cfg.read_text())
        data["game_dirs"] = ["/root/Storage/Switch"]
        cfg.write_text(json.dumps(data))
        out = self.run_script()
        self.assertEqual(["/root/Storage/Switch"], json.loads(cfg.read_text())["game_dirs"])
        self.assertEqual("GamepadSDL2", self.player1(cfg)["backend"])
        self.assertNotIn("games listed", out.stdout)

    def memory_mode(self, mode, maps):
        cfg = self.config()
        data = json.loads(cfg.read_text())
        data["memory_manager_mode"] = mode
        cfg.write_text(json.dumps(data))
        out = self.run_script(maps)
        return json.loads(cfg.read_text())["memory_manager_mode"], out.stdout

    def test_host_mapped_memory_becomes_a_software_page_table_in_a_39_bit_address_space(self):
        phone = "5c0a400000-5c0a5a1000 r--p 00000000 fd:2c 4005 /usr/bin/python3\n" \
                "7ff5792000-7ff57b4000 rw-p 00000000 00:00 0 [stack]\n"
        for mode in ("HostMappedUnsafe", "HostMapped"):
            with self.subTest(mode=mode):
                kept, out = self.memory_mode(mode, phone)
                self.assertEqual("SoftwarePageTable", kept)
                self.assertIn("Ryujinx: memory in a software page table", out)

    def test_host_mapped_memory_is_kept_where_the_address_space_holds_it(self):
        desktop = "55d0c6a00000-55d0c6a21000 r--p 00000000 08:02 1 /usr/bin/python3\n" \
                  "7ffd3e1f2000-7ffd3e213000 rw-p 00000000 00:00 0 [stack]\n"
        self.assertEqual("HostMappedUnsafe", self.memory_mode("HostMappedUnsafe", desktop)[0])

    def test_the_startup_update_prompt_is_turned_off_once(self):
        cfg = self.config()
        data = json.loads(cfg.read_text())
        data.update(update_checker_type="PromptAtStartup", check_updates_on_start=True)
        cfg.write_text(json.dumps(data))
        out = self.run_script()
        self.assertIn("Ryujinx: no update check at startup", out.stdout)
        written = json.loads(cfg.read_text())
        self.assertEqual(("Off", False), (written["update_checker_type"], written["check_updates_on_start"]))
        data["update_checker_type"] = "CheckInBackground"
        cfg.write_text(json.dumps(data))
        self.run_script()
        self.assertEqual("CheckInBackground", json.loads(cfg.read_text())["update_checker_type"])

    def test_other_players_are_kept(self):
        self.pad(0)
        second = dict(KEYBOARD, player_index="Player2", id="1")
        cfg = self.config(players=(KEYBOARD, second))
        self.run_script()
        players = json.loads(cfg.read_text())["input_config"]
        self.assertEqual(["Player2", "Player1"], [p["player_index"] for p in players])


    def test_a_settings_file_that_cannot_be_read_does_not_stop_the_other_install(self):
        self.pad(0)
        broken = self.config()
        broken.write_text("")
        marked = self.config(".var/app/io.github.ryubing.Ryujinx/config/Ryujinx")
        marked.write_text("\ufeff" + marked.read_text(), encoding="utf-8")
        out = self.run_script()
        self.assertIn("left alone", out.stdout)
        self.assertEqual("", broken.read_text())
        self.assertEqual(PAD_ID, self.player1(marked)["id"])

if __name__ == "__main__":
    unittest.main()
