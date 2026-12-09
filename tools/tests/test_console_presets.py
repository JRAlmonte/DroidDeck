import ast
import json
import runpy
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


REPO = Path(__file__).resolve().parents[2]
GENERATOR = REPO / "tools/console-presets/generate.py"
ASSETS = REPO / "app/src/main/assets/console-presets"
PAD_DEFAULTS = REPO / "tools/linuxfs/overlay/usr/local/bin/droiddeck-pad-defaults"

F_KEYS = {59: 1, 60: 2, 61: 3, 62: 4, 63: 5, 64: 6, 65: 7, 66: 8, 67: 9, 68: 10, 87: 11, 88: 12}
TAB, SPACE, SHIFT, INSERT, END, CTRL, P = 15, 57, 42, 110, 107, 29, 25


def constants(path):
    found = {}
    for node in ast.parse(path.read_text()).body:
        if isinstance(node, ast.Assign) and len(node.targets) == 1 and isinstance(node.targets[0], ast.Name):
            try:
                found[node.targets[0].id] = ast.literal_eval(node.value)
            except ValueError:
                pass
    return found


def qt_name(code):
    return {TAB: "Tab", SPACE: "Space", INSERT: "Insert"}.get(code) or f"F{F_KEYS[code]}"


def android_code(code):
    return 61 if code == TAB else 130 + F_KEYS[code]


def sdl_scancode(code):
    return {TAB: 43, SPACE: 44}.get(code) or 57 + F_KEYS[code]


def sdl1_keysym(code):
    return 281 + F_KEYS[code]


class ConsolePresetsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.library = json.loads((ASSETS / "presets.json").read_text())
        cls.layouts = {l["id"]: l for l in cls.library["layouts"] if l["id"].startswith("console.")}
        cls.keys = {}
        for bindings in cls.library["bindings"]:
            if bindings["id"].startswith("console."):
                cls.keys[bindings["id"].split(".")[1]] = {
                    id.removeprefix("x."): action["codes"] for id, action in bindings["elements"].items() if action["type"] == "keys"}
        cls.pad = constants(PAD_DEFAULTS)

    def test_the_shipped_files_are_what_the_generator_writes(self):
        with tempfile.TemporaryDirectory() as out:
            done = subprocess.run([sys.executable, str(GENERATOR), "--out", out, "--no-art"], capture_output=True, text=True, timeout=60)
            self.assertEqual(0, done.returncode, done.stderr)
            for name in ("presets.json", "revision"):
                self.assertEqual((Path(out) / name).read_text(), (ASSETS / name).read_text(), name)

    def test_a_redrawn_picture_is_a_new_revision(self):
        revision = runpy.run_path(str(GENERATOR))["revision"]
        self.assertNotEqual(revision("{}", {"a.png": b"red"}), revision("{}", {"a.png": b"blue"}))
        self.assertNotEqual(revision("{}", {"a.png": b"red"}), revision("{}", {"b.png": b"red"}))

    def test_every_picture_a_preset_names_is_shipped_and_nothing_else(self):
        named = {e["image"] for l in self.layouts.values() for e in l["elements"] + l["rotated"] if e.get("image")}
        self.assertEqual(named, {p.name for p in (ASSETS / "keys").iterdir()})
        for picture in (ASSETS / "keys").iterdir():
            self.assertEqual(b"\x89PNG", picture.read_bytes()[:4], picture.name)

    def test_every_preset_has_the_same_controls_sideways_and_upright(self):
        self.assertEqual(27, len(self.layouts))
        for id, layout in self.layouts.items():
            self.assertEqual([e["id"] for e in layout["elements"]], [e["id"] for e in layout["rotated"]], id)
            for e in layout["elements"] + layout["rotated"]:
                self.assertTrue(0 <= e["x"] and e["x"] + e["width"] < 1 and 0 <= e["y"] and e["y"] + e["height"] < 1, (id, e["id"]))
            self.assertTrue(all(e["y"] > 2 / 3 for e in layout["rotated"]), id)

    def test_every_console_is_given_a_preset_that_exists(self):
        profiles = {p["id"] for p in self.library["profiles"]}
        for scope, chosen in self.library["scoped"].items():
            self.assertTrue(scope.startswith("system:"), scope)
            self.assertIn(chosen["profile"], profiles)
        self.assertEqual({p for p in profiles if p.startswith("console.")}, {c["profile"] for c in self.library["scoped"].values()})

    def test_duckstation_and_armsx2_are_given_the_keys_their_presets_press(self):
        for preset, table, names in (
                ("playstation", "DUCKSTATION_KEYS", ("SaveSelectedSaveState", "LoadSelectedSaveState", "FastForward", "Screenshot")),
                ("playstation2", "ARMSX2_KEYS", ("SaveStateToSlot", "LoadStateFromSlot", "ToggleTurbo", "Screenshot"))):
            bound = dict(self.pad[table])
            for kind, name in zip(("save", "load", "ff", "shot"), names):
                (code,) = self.keys[preset][kind]
                self.assertEqual("Keyboard/" + qt_name(code), bound[name], (preset, kind))

    def test_ppsspp_is_given_the_keys_its_preset_presses(self):
        bound = dict(self.pad["PPSSPP_KEYS"])
        for kind, name in (("save", "Save State"), ("load", "Load State"), ("ff", "Fast-forward"), ("shot", "Screenshot")):
            (code,) = self.keys["psp"][kind]
            self.assertEqual(f"1-{android_code(code)}", bound[name], kind)

    def test_flycast_is_given_the_keys_its_preset_presses(self):
        bound = {name: code for code, name in self.pad["FLYCAST_KEYBOARD"] + self.pad["FLYCAST_KEYS"]}
        for kind, name in (("save", "btn_quick_save"), ("load", "btn_jump_state"), ("ff", "btn_fforward"), ("shot", "btn_screenshot")):
            (code,) = self.keys["dreamcast"][kind]
            self.assertEqual(sdl_scancode(code), bound[name], kind)

    def test_dolphin_is_given_the_keys_its_preset_presses(self):
        stock = dict(line.split(" = ", 1) for line in self.pad["DOLPHIN_HOTKEYS"].splitlines() if " = " in line)
        self.assertEqual([INSERT], self.keys["gamecube"]["save"])
        self.assertEqual("Insert", self.pad["DOLPHIN_SAVE_KEY"])
        self.assertEqual(stock[self.pad["DOLPHIN_SAVE"]], self.pad["DOLPHIN_SAVE_DEFAULT"])
        for kind, name in (("load", "Load State/Load State Slot 1"), ("ff", "Emulation Speed/Disable Emulation Speed Limit"),
                           ("shot", "General/Take Screenshot")):
            (code,) = self.keys["gamecube"][kind]
            self.assertEqual(qt_name(code), stock[name], kind)

    def test_melonds_simple64_and_xemu_are_given_the_keys_their_presets_press(self):
        self.assertEqual([SPACE], self.keys["ds"]["ff"])
        self.assertEqual("32", self.pad["MELONDS_FAST_FORWARD"])
        wanted = {name: value for name, _, value in self.pad["SIMPLE64_KEYS"]}
        for kind, name in (("shot", "Kbd Mapping Screenshot"), ("ff", "Kbd Mapping Speed Limiter Toggle")):
            (code,) = self.keys["n64"][kind]
            self.assertEqual(str(sdl1_keysym(code)), wanted[name], kind)
        retroarch = self.pad["RETROARCH_N64_KEYS"]
        for kind, name in (("save", "input_save_state"), ("load", "input_load_state"), ("ff", "input_toggle_fast_forward"),
                           ("shot", "input_screenshot")):
            (code,) = self.keys["n64"][kind]
            self.assertEqual(f"f{F_KEYS[code]}", retroarch[name], kind)
        pressed = {f"f{F_KEYS[code]}" for (code,) in self.keys["n64"].values()}
        self.assertEqual(4, sum(1 for key in retroarch.values() if key in pressed))
        self.assertEqual(([SHIFT, 63], [63]), (self.keys["xbox"]["save"], self.keys["xbox"]["load"]))
        self.assertNotIn("ff", self.keys["xbox"])

    def test_retroarchs_ps1_and_ds_cores_are_given_the_keys_their_presets_press(self):
        def name(code):
            return {TAB: "tab", SPACE: "space", INSERT: "insert", END: "end"}.get(code) or f"f{F_KEYS[code]}"
        ps1 = self.pad["RETROARCH_PS1_KEYS"]
        for kind, action in (("save", "input_save_state"), ("load", "input_load_state"), ("ff", "input_hold_fast_forward"),
                             ("shot", "input_screenshot")):
            (code,) = self.keys["playstation"][kind]
            self.assertEqual(name(code), ps1[action], kind)
        ds = self.pad["RETROARCH_DS_KEYS"]
        self.assertEqual([SHIFT, 59, INSERT], self.keys["ds"]["save"])
        self.assertEqual([59, END], self.keys["ds"]["load"])
        for kind, action in (("save", "input_save_state"), ("load", "input_load_state"), ("ff", "input_hold_fast_forward")):
            self.assertEqual(name(self.keys["ds"][kind][-1]), ds[action], kind)
        self.assertEqual("nul", ds["input_toggle_fast_forward"])
        for keys in (ps1, ds):
            self.assertEqual(len(keys), len(set(keys.values())))
            self.assertNotIn("f1", (keys["input_menu_toggle"], keys["input_save_state"]))

    def test_azahar_is_given_the_keys_its_preset_presses(self):
        bound = dict(self.pad["AZAHAR_KEYS"])
        for kind, name in (("save", "Quick%20Save"), ("load", "Quick%20Load"), ("ff", "Toggle%20Turbo%20Mode")):
            (code,) = self.keys["3ds"][kind]
            self.assertEqual(qt_name(code), bound[name], kind)
        self.assertEqual([CTRL, P], self.keys["3ds"]["shot"])
        self.assertEqual("Ctrl+P", self.pad["AZAHAR_DEFAULT_KEYS"]["Capture%20Screenshot"])
        self.assertTrue(set(bound.values()).isdisjoint(self.pad["AZAHAR_DEFAULT_KEYS"].values()))


if __name__ == "__main__":
    unittest.main()
