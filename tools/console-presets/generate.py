#!/usr/bin/env python3
"""Writes the on-screen console presets the app ships: presets.json, revision and keys/*.png.

    tools/console-presets/generate.py [--out DIR] [--no-art]

The default DIR is app/src/main/assets/console-presets. presets.json is an input library in the app's own
storage format; the app takes only its "console." entries (frontend/ConsolePresets.kt).
"""
import argparse
import hashlib
import json
import os
import shutil

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(REPO, "app/src/main/assets/console-presets")
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
LIBRARY_VERSION = 14

LABEL = {
    "a": "A", "b": "B", "x": "X", "y": "Y", "lb": "L1", "rb": "R1", "lt": "L2", "rt": "R2",
    "select": "View / Select", "start": "Menu / Start", "up": "D-pad up", "right": "D-pad right",
    "down": "D-pad down", "left": "D-pad left", "ls": "Left stick", "rs": "Right stick", "qam": "Quick access",
}
KIND = {"ls": "STICK", "rs": "STICK", "lt": "TRIGGER", "rt": "TRIGGER"}
DPAD = (("up", 0, -1), ("right", 1, 0), ("down", 0, 1), ("left", -1, 0))

# Upright layouts are drawn on a 3:5 frame with the controls in its bottom 31%. The app ties everything below 2/3 of a
# layout to the bottom edge, so the band stays whole on any upright screen and under a full-width 4:3 picture.
BAND = 0.5 / 0.97008
UPRIGHT_ASPECT = 0.6
UPRIGHT_TOP = round(1 - BAND * UPRIGHT_ASPECT, 4)
LEFT, RIGHT = 0.15, 0.85
# The app's hide button takes touches in the bottom-left corner: 60 dp each way, 0.19 of a 320 dp phone's width. A d-pad
# that reaches below it stands right of it or ends above it, with the face buttons mirrored.
INNER_LEFT, INNER_RIGHT = 0.235, 0.765
LOW_DPAD = 0.274

ART = {}
INKS = {}


def argb(colour):
    value = 0xFF000000 | int(colour.lstrip("#"), 16)
    return value - (1 << 32) if value >= (1 << 31) else value


def lighten(colour, by=0.62):
    h = colour.lstrip("#")
    return "#%02X%02X%02X" % tuple(int(int(h[i:i + 2], 16) + (255 - int(h[i:i + 2], 16)) * by) for i in (0, 2, 4))


def art(name, fill, glyph, ink="#FFFFFF"):
    ART[name] = ("button", fill, glyph, ink)
    return name


def text_art(text, colour):
    INKS.setdefault(colour, len(INKS))
    plain = "".join(ch if ch.isalnum() else {"+": "plus", "−": "minus", "*": "star", "#": "hash"}.get(ch, "_") for ch in text.lower())
    name = "t%d_%s.png" % (INKS[colour], plain)
    assert ART.get(name, ("text", text, colour)) == ("text", text, colour), (name, text)
    ART[name] = ("text", text, colour)
    return name


def icon(kind):
    name = f"x_{kind}.png"
    ART[name] = ("icon", kind)
    return name


class Pad:
    def __init__(self, tint="#FFFFFF", aspect=None, top=None):
        self.elements = []
        self.actions = {}
        self.ink = lighten(tint)
        self.aspect = aspect or UPRIGHT_ASPECT
        self.top = UPRIGHT_TOP if top is None else top

    def add(self, control, cx, cy, w, h=None, name=None, shape="CIRCLE", image=None, id=None, toggle=False):
        h = w if h is None else h
        e = {
            "id": id or f"legacy:{control}", "kind": KIND.get(control, "BUTTON"), "control": control,
            "name": name or LABEL[control], "x": round(cx - w / 2, 3),
            "y": round(self.top + (cy - h / 2) * self.aspect, 4), "width": round(w, 3), "height": round(h * self.aspect, 4),
        }
        if shape != "ROUNDED":
            e["buttonShape"] = shape
        if image:
            e["image"] = image
        if toggle:
            e["toggle"] = True
        assert 0 <= e["x"] and e["x"] + e["width"] <= 0.9999 and 0 <= e["y"] and e["y"] + e["height"] <= 0.9999, (e, cx, cy)
        self.elements.append(e)
        return self

    def dpad(self, cx, cy, cell):
        whole(cx - cell, cx + cell)
        for control, dx, dy in DPAD:
            self.add(control, cx + dx * cell, cy + dy * cell, cell)
        return self

    def pill(self, control, cx, cy, name, w=0.12, h=0.056, id=None):
        return self.add(control, cx, cy, w, h, name=name, shape="PILL", id=id, image=text_art(name, self.ink))

    def qam(self, cy=0.045):
        return self.add("qam", 0.5, cy, 0.06)


# The app ties a control to the left, middle or right third of the screen by its centre, so a cluster that spans two
# thirds comes apart on a screen of another shape.
def whole(*centres):
    assert len({min(int(c * 3), 2) for c in centres}) == 1 and all(abs(c * 3 - round(c * 3)) > 0.01 for c in centres), centres


def two(p, prefix, a, b, fill, ink="#FFFFFF", label_a="A", label_b="B", d=0.14, cx=INNER_RIGHT, cy=0.26, diagonal=False):
    off = 0.075
    rise = 0.04 if diagonal else 0
    whole(cx - off, cx + off)
    p.add(b, cx - off, cy + rise, d, name=label_b, image=art(f"cp_{prefix}_{label_b.lower()}.png", fill, label_b, ink))
    p.add(a, cx + off, cy - rise, d, name=label_a, image=art(f"cp_{prefix}_{label_a.lower()}.png", fill, label_a, ink))


def diamond(p, prefix, spec, cx=RIGHT, cy=0.26, d=0.095, off=0.082):
    pos = {"e": (off, 0), "s": (0, off), "w": (-off, 0), "n": (0, -off)}
    whole(cx - off, cx + off)
    for k, (control, label, fill, ink, glyph) in spec.items():
        p.add(control, cx + pos[k][0], cy + pos[k][1], d, name=label, image=art(f"cp_{prefix}_{k}.png", fill, glyph or label, ink))


def start_select(p, cy, select="SELECT", start="START", gap=0.085, w=0.11):
    if select:
        p.pill("select", 0.5 - gap, cy, select, w, 0.044)
    if start:
        p.pill("start", 0.5 + (gap if select else 0), cy, start, w, 0.044)


PRESETS = {}


def preset(key, name, systems, tint, **frame):
    PRESETS[key] = {"name": name, "systems": systems, "tint": tint, "pad": Pad(tint, **frame)}
    return PRESETS[key]["pad"]


BLACK = "#26272B"
YELLOW = "#F2C200"
SNES_FACE = {"e": ("b", "A", "#D62A2A", "#FFFFFF", None), "s": ("a", "B", "#E8B923", "#FFFFFF", None),
             "n": ("y", "X", "#2B55C4", "#FFFFFF", None), "w": ("x", "Y", "#2E9C4B", "#FFFFFF", None)}
PS_BODY = "#34363C"
PS_FACE = {"e": ("b", "Circle", PS_BODY, "#E8474F", "circle"), "s": ("a", "Cross", PS_BODY, "#6F9BEA", "cross"),
           "n": ("y", "Triangle", PS_BODY, "#3EC9A0", "triangle"), "w": ("x", "Square", PS_BODY, "#E38BC9", "square")}
DREAMCAST_FACE = {"e": ("b", "B", "#2B62C9", "#FFFFFF", None), "s": ("a", "A", "#D5302F", "#FFFFFF", None),
                  "n": ("y", "Y", "#2E9F55", "#FFFFFF", None), "w": ("x", "X", "#E7B822", "#FFFFFF", None)}
XBOX_FACE = {"e": ("b", "B", "#D8362F", "#FFFFFF", None), "s": ("a", "A", "#3FA535", "#FFFFFF", None),
             "n": ("y", "Y", "#E9B81F", "#FFFFFF", None), "w": ("x", "X", "#2D62C8", "#FFFFFF", None)}


ATARI_RED = "#C8202A"
ARCADE_PANEL = (("a", "1", -0.105, 0.085), ("b", "2", 0, 0.05), ("rb", "5", 0.105, 0.03),
                ("x", "3", -0.12, -0.04), ("y", "4", -0.015, -0.075), ("lb", "6", 0.09, -0.095))
ARCADE_FILL = {"1": "#D8303A", "2": "#E8B923", "5": "#2E9C4B", "3": "#2B55C4", "4": "#ECECEC", "6": BLACK}
JAGUAR_FACE = (("x", "C"), ("a", "B"), ("b", "A"))
SATURN_FACE = (("a", "A", -0.105, 0.085, 0.1), ("b", "B", 0, 0.05, 0.1), ("rb", "C", 0.105, 0.03, 0.1),
               ("x", "X", -0.12, -0.035, 0.08), ("y", "Y", -0.025, -0.07, 0.08), ("lb", "Z", 0.075, -0.09, 0.08))
WS_Y = (("rt", "Y1", 0, -1), ("rb", "Y2", 1, 0), ("lt", "Y3", 0, 1), ("lb", "Y4", -1, 0))
NEOGEO_FACE = (("a", "A", "#D8303A"), ("b", "B", "#E8B923"), ("x", "C", "#2E9C4B"), ("y", "D", "#2B55C4"))


def grey(control, label):
    return (control, label, "#D4D6DC", "#2B2D33", None)


def nintendo(control, label):
    return (control, label, "#3A3D45", "#FFFFFF", None)


def dual(p, prefix, spec, l1, l2, r1, r2, select, start):
    p.qam()
    p.dpad(0.125, 0.215, 0.064)
    diamond(p, prefix, spec, cx=0.875, cy=0.215, d=0.086, off=0.07)
    p.add("ls", 0.335, 0.4, 0.17)
    p.add("rs", 0.665, 0.4, 0.17)
    p.pill("lt", 0.07, 0.04, l2, 0.12, 0.05)
    p.pill("lb", 0.205, 0.04, l1, 0.12, 0.05)
    p.pill("rt", 0.93, 0.04, r2, 0.12, 0.05)
    p.pill("rb", 0.795, 0.04, r1, 0.12, 0.05)
    start_select(p, 0.2, select=select, start=start, gap=0.075, w=0.1)


def upright():
    p = preset("nes", "NES", ["nes"], "#E0362C")
    p.qam()
    p.dpad(INNER_LEFT, 0.26, 0.094)
    two(p, "nes", "b", "a", "#D5202A")
    start_select(p, 0.46)

    p = preset("gameboy", "Game Boy", ["gb", "gbc"], "#B03A7A")
    p.qam()
    p.dpad(INNER_LEFT, 0.26, 0.094)
    two(p, "gb", "b", "a", "#9C1F5F", diagonal=True)
    start_select(p, 0.46)

    p = preset("gba", "GBA", ["gba"], "#6C63C7")
    p.qam()
    p.dpad(INNER_LEFT, 0.285, 0.078)
    two(p, "gba", "b", "a", "#C9CBE0", ink="#3B3878", cy=0.285, diagonal=True)
    p.pill("lb", 0.09, 0.045, "L", 0.15)
    p.pill("rb", 0.91, 0.045, "R", 0.15)
    start_select(p, 0.47)

    p = preset("snes", "SNES", ["snes"], "#8C7BD1")
    p.qam()
    p.dpad(INNER_LEFT, 0.285, 0.078)
    diamond(p, "snes", SNES_FACE, cx=INNER_RIGHT, cy=0.285)
    p.pill("lb", 0.09, 0.045, "L", 0.15)
    p.pill("rb", 0.91, 0.045, "R", 0.15)
    start_select(p, 0.47)

    # The DS is drawn on a tall phone's frame: two stacked screens at full width end 0.669 of the way down a
    # 1080x2420 screen, so the controls sit below 2/3 and stay under the picture.
    p = preset("ds", "DS", ["ds"], "#C8CCD4", aspect=1080 / 2420, top=0.675)
    p.qam()
    p.dpad(0.175, 0.33, 0.093)
    diamond(p, "ds", {"e": grey("b", "A"), "s": grey("a", "B"), "n": grey("y", "X"), "w": grey("x", "Y")},
            cx=0.825, cy=0.33, d=0.105, off=0.09)
    p.pill("lb", 0.135, 0.045, "L", 0.24, 0.083)
    p.pill("rb", 0.865, 0.045, "R", 0.24, 0.083)
    start_select(p, 0.645, gap=0.095)

    # PicoDrive (retro_pico_map) and Genesis Plus GX put the six buttons on the same RetroPad buttons.
    p = preset("genesis", "Genesis", ["genesis", "segacd", "sega32x"], "#D8DADF")
    p.qam()
    p.dpad(0.16, 0.205, 0.08)
    for control, label, x, y, d in (("x", "A", -0.105, 0.085, 0.1), ("a", "B", 0, 0.05, 0.1), ("b", "C", 0.105, 0.03, 0.1),
                                    ("lb", "X", -0.12, -0.035, 0.08), ("y", "Y", -0.025, -0.07, 0.08), ("rb", "Z", 0.075, -0.09, 0.08)):
        whole(0.84 + x, 0.84)
        p.add(control, 0.84 + x, 0.205 + y, d, name=label,
              image=art(f"cp_gen_{label.lower()}.png", BLACK if d > 0.09 else "#4A4C52", label))
    start_select(p, 0.47, select="MODE")

    p = preset("mastersystem", "Master System", ["mastersystem", "gamegear", "sg1000"], "#D8282F")
    p.qam()
    p.dpad(INNER_LEFT, 0.26, 0.094)
    two(p, "sms", "b", "a", BLACK, label_a="2", label_b="1")
    start_select(p, 0.46, select=None, start="PAUSE")

    p = preset("pcengine", "PC Engine", ["pcengine", "pcenginecd"], "#F0782A")
    p.qam()
    p.dpad(INNER_LEFT, 0.26, 0.094)
    two(p, "pce", "b", "a", "#4B4E55", label_a="I", label_b="II")
    start_select(p, 0.46, start="RUN")

    # Rosalie's Mupen GUI reads C up from the right trigger and C right from the right stick's click
    # (RMG_PLAYER1 in droiddeck-pad-defaults).
    p = preset("n64", "N64", ["n64"], "#9AA0AA")
    p.qam()
    p.add("ls", LEFT, 0.225, 0.2)
    p.add("a", 0.745, 0.405, 0.1, name="A", image=art("cp_n64_a.png", "#2456C8", "A"))
    p.add("x", 0.675, 0.29, 0.1, name="B", image=art("cp_n64_b.png", "#1F9A4A", "B"))
    for control, label, glyph, dx, dy in (("rt", "C up", "up", 0, -1), ("r3", "C right", "right", 1, 0),
                                          ("b", "C down", "down", 0, 1), ("y", "C left", "left", -1, 0)):
        p.add(control, 0.875 + dx * 0.066, 0.25 + dy * 0.066, 0.078, name=label,
              image=art(f"cp_n64_c{glyph}.png", YELLOW, glyph, "#2B2B2B"))
    p.pill("lb", 0.08, 0.045, "L", 0.13)
    p.pill("lt", 0.225, 0.045, "Z", 0.13, id="console.n64.z1")
    p.actions["console.n64.z1"] = {"type": "native", "target": "lt"}
    p.pill("rb", 0.92, 0.045, "R", 0.13)
    p.pill("lt", 0.775, 0.045, "Z", 0.13, id="console.n64.z2")
    p.actions["console.n64.z2"] = {"type": "native", "target": "lt"}
    p.add("start", 0.5, 0.45, 0.085, name="Start", image=art("cp_n64_start.png", "#D12B2B", "START"))

    for key, name, system in (("playstation", "PlayStation", "ps1"), ("playstation2", "PlayStation 2", "ps2"),
                              ("playstation3", "PlayStation 3", "ps3")):
        dual(preset(key, name, [system], "#8E97AB"), "ps", PS_FACE, "L1", "L2", "R1", "R2", "SELECT", "START")

    p = preset("psp", "PSP", ["psp"], "#9AA3B5")
    p.qam()
    p.dpad(LEFT, 0.2, 0.07)
    diamond(p, "ps", PS_FACE, cy=0.2, d=0.09, off=0.075)
    p.add("ls", 0.33, 0.4, 0.16)
    p.pill("lb", 0.09, 0.03, "L", 0.15, 0.046)
    p.pill("rb", 0.91, 0.03, "R", 0.15, 0.046)
    p.pill("select", 0.62, 0.43, "SELECT", 0.1, 0.044)
    p.pill("start", 0.745, 0.43, "START", 0.1, 0.044)

    p = preset("dreamcast", "Dreamcast", ["dreamcast"], "#F28A2E")
    p.qam()
    p.add("ls", LEFT, 0.2, 0.16)
    p.dpad(LOW_DPAD, 0.41, 0.055)
    diamond(p, "dc", DREAMCAST_FACE, cy=0.29)
    p.pill("lt", 0.09, 0.04, "L", 0.15, 0.05)
    p.pill("rt", 0.91, 0.04, "R", 0.15, 0.05)
    p.pill("start", 0.5, 0.46, "START", 0.11, 0.044)

    p = preset("gamecube", "GameCube", ["gc"], "#6A5FD0")
    p.qam()
    p.add("ls", LEFT, 0.21, 0.17)
    p.dpad(LOW_DPAD, 0.41, 0.055)
    p.add("a", 0.835, 0.215, 0.13, name="A", image=art("cp_gc_a.png", "#1FA38A", "A"))
    p.add("x", 0.735, 0.29, 0.075, name="B", image=art("cp_gc_b.png", "#D8303A", "B"))
    p.add("b", 0.94, 0.19, 0.078, name="X", image=art("cp_gc_x.png", "#C9CCD3", "X", "#2B2D33"))
    p.add("y", 0.81, 0.105, 0.078, name="Y", image=art("cp_gc_y.png", "#C9CCD3", "Y", "#2B2D33"))
    p.add("rs", 1 - LOW_DPAD, 0.425, 0.13, name="C", image=art("cp_gc_c.png", YELLOW, "C", "#2B2B2B"))
    p.pill("lt", 0.09, 0.04, "L", 0.15, 0.05)
    p.pill("rt", 0.915, 0.035, "R", 0.14, 0.046)
    p.pill("rb", 0.93, 0.095, "Z", 0.1, 0.04)
    p.pill("start", 0.5, 0.3, "START", 0.1, 0.044)

    dual(preset("nintendopad", "Nintendo pad", ["switch", "wiiu"], "#E8463F"), "nin",
         {"e": nintendo("b", "A"), "s": nintendo("a", "B"), "n": nintendo("y", "X"), "w": nintendo("x", "Y")},
         "L", "ZL", "R", "ZR", "−", "+")

    # xemu reads White and Black from the two bumpers.
    p = preset("xbox", "Xbox", ["xbox"], "#7BC043")
    p.qam()
    p.add("ls", LEFT, 0.21, 0.17)
    p.dpad(LOW_DPAD, 0.41, 0.055)
    diamond(p, "xb", XBOX_FACE, cx=0.85, cy=0.2, d=0.09, off=0.075)
    p.add("rs", 0.735, 0.415, 0.15)
    p.add("lb", 0.9, 0.365, 0.06, name="White", image=art("cp_xb_white.png", "#ECECEC", ""))
    p.add("rb", 0.9, 0.445, 0.06, name="Black", image=art("cp_xb_black.png", BLACK, ""))
    p.pill("lt", 0.09, 0.04, "L", 0.15, 0.05)
    p.pill("rt", 0.91, 0.04, "R", 0.15, 0.05)
    start_select(p, 0.3, select="BACK", start="START", gap=0.075, w=0.1)

    # The New 3DS has the SNES's face colours.
    dual(preset("3ds", "3DS", ["3ds"], "#D12C3A"), "snes", SNES_FACE, "L", "ZL", "R", "ZR", "SELECT", "START")

    # FBNeo's classic RetroPad (src/burner/libretro/retro_input.cpp, RETRO_DEVICE_ID_FIRE01..06): its first two columns
    # are the face buttons, bottom then top, and the third is R under L. Select drops a coin.
    p = preset("arcade", "Arcade", ["arcade"], "#3A6FD8")
    p.qam()
    p.dpad(0.16, 0.205, 0.08)
    for control, label, x, y in ARCADE_PANEL:
        whole(0.84 + x, 0.84)
        p.add(control, 0.84 + x, 0.205 + y, 0.095, name=label, image=art(f"cp_arc_{label}.png", ARCADE_FILL[label], label))
    start_select(p, 0.47, select="COIN")

    # FBNeo puts the Neo Geo's A, B, C and D on the RetroPad's B, A, Y and X.
    p = preset("neogeo", "Neo Geo", ["neogeomvs"], "#C9A23A")
    p.qam()
    p.dpad(INNER_LEFT, 0.26, 0.094)
    for (control, label, fill), x, y in zip(NEOGEO_FACE, (-0.12, -0.04, 0.04, 0.12), (0.32, 0.27, 0.235, 0.215)):
        whole(0.81 + x, 0.81)
        p.add(control, 0.81 + x, y, 0.075, name=label, image=art(f"cp_neo_{label.lower()}.png", fill, label))
    start_select(p, 0.46, select="COIN")

    # Stella: Fire on the RetroPad's B, the console's Select and Reset switches on Select and Start.
    p = preset("atari2600", "Atari 2600", ["atari2600"], "#A0522D")
    p.qam()
    p.dpad(INNER_LEFT, 0.26, 0.094)
    p.add("a", INNER_RIGHT, 0.26, 0.16, name="Fire", image=art("cp_a26_fire.png", ATARI_RED, "FIRE"))
    start_select(p, 0.46, start="RESET")

    # atari800 in 5200 mode: the two fire buttons on B and A, keypad * and # on X and Y, Pause on Select.
    p = preset("atari5200", "Atari 5200", ["atari5200"], "#4A4B55")
    p.qam()
    p.dpad(INNER_LEFT, 0.26, 0.094)
    two(p, "a52", "b", "a", ATARI_RED, label_a="2", label_b="1")
    p.pill("y", 0.44, 0.13, "*", 0.08, 0.05)
    p.pill("x", 0.56, 0.13, "#", 0.08, 0.05)
    start_select(p, 0.46, select="PAUSE")

    # ProSystem: buttons 1 and 2 on B and A, the console's Reset on Y, Select on Select and Pause on Start.
    p = preset("atari7800", "Atari 7800", ["atari7800"], "#7A7F8A")
    p.qam()
    p.dpad(INNER_LEFT, 0.26, 0.094)
    two(p, "a78", "b", "a", ATARI_RED, label_a="2", label_b="1")
    p.pill("x", 0.5, 0.13, "RESET", 0.11, 0.044)
    start_select(p, 0.46, start="PAUSE")

    # Virtual Jaguar: C, B and A on the RetroPad's Y, B and A, keypad 1, 2 and 0 on L1, R1 and X, Pause on Select and
    # Option on Start.
    p = preset("jaguar", "Jaguar", ["jaguar"], "#C0392B")
    p.qam()
    p.dpad(INNER_LEFT, 0.26, 0.094)
    for (control, label), x, y in zip(JAGUAR_FACE, (0.69, 0.8, 0.91), (0.3, 0.27, 0.24)):
        p.add(control, x, y, 0.1, name=label, image=art(f"cp_jag_{label.lower()}.png", BLACK, label))
    whole(0.69, 0.91)
    for control, label, x in (("lb", "1", 0.41), ("rb", "2", 0.5), ("y", "0", 0.59)):
        p.pill(control, x, 0.13, label, 0.07, 0.05)
    start_select(p, 0.46, select="PAUSE", start="OPTION")

    # Beetle Saturn (input.c): A, B and X, Y on the RetroPad's face buttons, C on R1, Z on L1, L and R on the triggers.
    p = preset("saturn", "Saturn", ["saturn"], "#5E6270")
    p.qam()
    p.dpad(0.16, 0.205, 0.08)
    for control, label, x, y, d in SATURN_FACE:
        whole(0.84 + x, 0.84)
        p.add(control, 0.84 + x, 0.205 + y, d, name=label, image=art(f"cp_sat_{label.lower()}.png", "#3A3C44" if d > 0.09 else "#6A6E7A", label))
    p.pill("lt", 0.09, 0.045, "L", 0.15)
    p.pill("rt", 0.91, 0.045, "R", 0.15)
    p.pill("start", 0.5, 0.47, "START", 0.11, 0.044)

    # Beetle WonderSwan (libretro.c): X1 to X4 on the d-pad, Y1 to Y4 (up, right, down, left) on R2, R1, L2 and L1.
    p = preset("wonderswan", "WonderSwan", ["wonderswan", "wonderswancolor"], "#5B7FC0")
    p.qam()
    for control, label, dx, dy in WS_Y:
        p.add(control, 0.5 + dx * 0.06, 0.24 + dy * 0.06, 0.065, name=label, image=art(f"cp_ws_{label.lower()}.png", "#6A6E7A", label))
    p.dpad(INNER_LEFT, 0.26, 0.094)
    two(p, "ws", "b", "a", "#3A3D45", diagonal=True)
    start_select(p, 0.46, select=None)

    # Dolphin's Wii Remote and Nunchuk (DOLPHIN_WII in droiddeck-pad-defaults): A on the RetroPad's A, B on R2, 1 and 2 on
    # X and Y, Home on R1, shake on B, the pointer on the right stick, C and Z on L1 and L2.
    p = preset("wii", "Wii", ["wii"], "#B9C0CA")
    p.qam()
    p.add("ls", LEFT, 0.21, 0.17)
    p.dpad(LOW_DPAD, 0.41, 0.055)
    p.add("a", 0.835, 0.2, 0.13, name="A", image=art("cp_wii_a.png", "#E9EBEF", "A", "#2B2D33"))
    p.add("x", 0.87, 0.33, 0.075, name="1", image=art("cp_wii_1.png", "#E9EBEF", "1", "#2B2D33"))
    p.add("y", 0.87, 0.43, 0.075, name="2", image=art("cp_wii_2.png", "#E9EBEF", "2", "#2B2D33"))
    p.add("rs", 1 - LOW_DPAD, 0.425, 0.13, name="Pointer")
    p.pill("lt", 0.09, 0.04, "Z", 0.15, 0.05)
    p.pill("lb", 0.25, 0.04, "C", 0.12, 0.05)
    p.pill("rt", 0.91, 0.04, "B", 0.15, 0.05)
    p.pill("b", 0.75, 0.04, "SHAKE", 0.14, 0.05)
    start_select(p, 0.3, select="−", start="+", gap=0.075, w=0.1)
    p.pill("rb", 0.5, 0.38, "HOME", 0.1, 0.044)

    # Handy (libretro.cpp btn_map): A and B on the RetroPad's A and B, Option 1 and 2 on L1 and R1, Pause on Start.
    p = preset("lynx", "Lynx", ["atarilynx"], "#3B3D44")
    p.qam()
    p.dpad(INNER_LEFT, 0.26, 0.094)
    two(p, "lynx", "b", "a", "#5A5D66", diagonal=True)
    p.pill("lb", 0.09, 0.045, "OPT 1", 0.15)
    p.pill("rb", 0.91, 0.045, "OPT 2", 0.15)
    start_select(p, 0.46, select=None, start="PAUSE")

    # fMSX (libretro.c, joystick mode): fire A and B on the RetroPad's A and B, Space on Y, F1 on Start and F2 on Select.
    p = preset("msx", "MSX", ["msx"], "#3E4A5C")
    p.qam()
    p.dpad(INNER_LEFT, 0.26, 0.094)
    two(p, "msx", "b", "a", "#2B2D33")
    p.pill("x", 0.5, 0.13, "SPACE", 0.13, 0.044)
    start_select(p, 0.46, select="F2", start="F1")


# evdev key codes of each emulator's save state, load state, fast forward and screenshot keys. droiddeck-pad-defaults
# binds the ones an emulator does not have by itself (its hotkeys step); tools/tests/test_console_presets.py compares
# the two. Every fast-forward button stays lit while on. "latch" marks a key the emulator wants held: the button holds it
# until tapped again. Other emulators switch fast forward at each press, so their button sends a whole press each tap.
KEY = {"insert": 110, "end": 107, "tab": 15, "space": 57, "shift": 42, "ctrl": 29, "p": 25, "f1": 59, "f2": 60, "f3": 61, "f4": 62, "f5": 63, "f7": 65,
       "f8": 66, "f9": 67, "f10": 68, "f12": 88}


def keys(*names):
    return [KEY[n] for n in names]


RETROARCH = {"save": keys("f2"), "load": keys("f4"), "ff": keys("space"), "shot": keys("f8")}
HOTKEYS = {
    **{k: RETROARCH for k in ("nes", "gameboy", "gba", "snes", "genesis", "mastersystem", "pcengine", "arcade", "neogeo",
                              "atari2600", "atari5200", "atari7800", "jaguar", "saturn", "wonderswan", "lynx", "msx")},
    "playstation": {"save": keys("f2"), "load": keys("f1"), "ff": keys("tab"), "shot": keys("f10"), "latch": True},
    "playstation2": {"save": keys("f1"), "load": keys("f3"), "ff": keys("tab"), "shot": keys("f8")},
    "psp": {"save": keys("f2"), "load": keys("f4"), "ff": keys("tab"), "shot": keys("f8"), "latch": True},
    **{k: {"save": keys("insert"), "load": keys("f1"), "ff": keys("tab"), "shot": keys("f9"), "latch": True} for k in ("gamecube", "wii")},
    "dreamcast": {"save": keys("f2"), "load": keys("f4"), "ff": keys("space"), "shot": keys("f12")},
    # melonDS has no screenshot key. Its state keys cannot be changed, and RetroArch's DS core cannot tell Shift+F1 from
    # F1, so each button ends on a key of its own for that core.
    "ds": {"save": keys("shift", "f1", "insert"), "load": keys("f1", "end"), "ff": keys("space"), "latch": True},
    "n64": {"save": keys("f5"), "load": keys("f7"), "ff": keys("f4"), "shot": keys("f3")},
    # xemu has no fast forward.
    "xbox": {"save": keys("shift", "f5"), "load": keys("f5"), "shot": keys("f12")},
    # Azahar's turbo is a toggle.
    "3ds": {"save": keys("f1"), "load": keys("f12"), "ff": keys("tab"), "shot": keys("ctrl", "p")},
}
EXTRAS = (("x.save", "Save state", "save"), ("x.load", "Load state", "load"), ("x.ff", "Fast forward", "ff"),
          ("x.shot", "Screenshot", "shot"))


def extras():
    for key, hotkeys in HOTKEYS.items():
        p = PRESETS[key]["pad"]
        for (id, name, kind), cx in zip(EXTRAS, (0.36, 0.43, 0.57, 0.64)):
            if kind not in hotkeys:
                continue
            p.add("a", cx, 0.045, 0.055, name=name, image=icon(kind), id=id, toggle=kind == "ff")
            p.actions[id] = {"type": "keys", "codes": hotkeys[kind], **({"tap": True} if kind == "ff" and not hotkeys.get("latch") else {})}


# Sideways layouts, in units of the screen's short side, each cluster tied to its screen edge. The app ties an element to
# the left, middle or right third and the top, middle or bottom third by its centre, so a cluster stays whole only inside
# one third. Nothing starts closer than 0.112 to a side (camera cutout), the bottom-left corner belongs to the app's
# hide button, and everything but the quick-access button stays outside a 4:3 picture on a 2420x1080 screen.
SIDEWAYS_ASPECT = 1.3333
EDGE = 0.28
SIDEWAYS = {}


def across(side, v):
    return {"L": EDGE + v, "R": SIDEWAYS_ASPECT - EDGE + v, "E": SIDEWAYS_ASPECT - v, "M": SIDEWAYS_ASPECT / 2 + v}[side]


def is_round(e):
    return e.get("buttonShape") == "CIRCLE" or e["kind"] == "STICK"


def sideways(key, spec):
    out = []
    for e in PRESETS[key]["pad"].elements:
        side, v, cy, w, h = spec[e["id"]]
        n = dict(e)
        n["x"] = round((across(side, v) - w / 2) / SIDEWAYS_ASPECT, 3)
        n["width"] = round(w / SIDEWAYS_ASPECT, 3)
        n["y"] = round(cy - h / 2, 3)
        n["height"] = round(h, 3)
        assert (n["x"] >= 0 and n["x"] + n["width"] <= 0.9999 and 0 <= n["y"] <= 0.97 and n["y"] + n["height"] <= 0.9999
                and n["width"] >= 0.03 and n["height"] >= 0.03), (key, n)
        out.append(n)
    assert len(spec) == len(out), (key, set(spec) - {e["id"] for e in out})
    arms = {c for c, _, _ in DPAD}
    for i, a in enumerate(out):
        for b in out[i + 1:]:
            ax, ay, aw, ah = a["x"] * SIDEWAYS_ASPECT, a["y"], a["width"] * SIDEWAYS_ASPECT, a["height"]
            bx, by, bw, bh = b["x"] * SIDEWAYS_ASPECT, b["y"], b["width"] * SIDEWAYS_ASPECT, b["height"]
            if is_round(a) and is_round(b):
                hit = ((ax + aw / 2 - bx - bw / 2) ** 2 + (ay + ah / 2 - by - bh / 2) ** 2) ** 0.5 < (aw + bw) / 2 - 0.012
                if a["control"] in arms and b["control"] in arms:
                    hit = False
            else:
                hit = ax < bx + bw and bx < ax + aw and ay < by + bh and by < ay + ah
            assert not hit, (key, a["id"], b["id"])
    SIDEWAYS[key] = out


def side_dpad(side, v, cy, cell):
    return {f"legacy:{c}": (side, v + dx * cell, cy + dy * cell, cell, cell) for c, dx, dy in DPAD}


def side_diamond(spec, side, v, cy, off, d):
    pos = {"e": (off, 0), "s": (0, off), "w": (-off, 0), "n": (0, -off)}
    return {f"legacy:{c[0]}": (side, v + pos[k][0], cy + pos[k][1], d, d) for k, c in spec.items()}


def side_pill(side, v, cy, w=0.2, h=0.075):
    return (side, v, cy, w, h)


def shoulders(left, right):
    return {f"legacy:{left}": side_pill("L", 0, 0.07, 0.28, 0.09), f"legacy:{right}": side_pill("R", 0, 0.07, 0.28, 0.09)}


def side_two(dy=0):
    return {"legacy:a": ("E", 0.365, 0.55 + dy, 0.16, 0.16), "legacy:b": ("E", 0.195, 0.55 - dy, 0.16, 0.16)}


def side_dual(spec):
    return {
        **QAM, **side_dpad("L", 0, 0.435, 0.095), **side_diamond(spec, "R", 0, 0.435, 0.095, 0.115),
        "legacy:ls": ("L", 0, 0.755, 0.24, 0.24), "legacy:rs": ("R", 0, 0.755, 0.24, 0.24),
        "legacy:lt": side_pill("E", SIDEWAYS_ASPECT - 0.195, 0.07, 0.16), "legacy:lb": side_pill("E", SIDEWAYS_ASPECT - 0.37, 0.07, 0.16),
        "legacy:rb": side_pill("E", 0.37, 0.07, 0.16), "legacy:rt": side_pill("E", 0.195, 0.07, 0.16),
        "legacy:select": side_pill("L", 0, 0.2), "legacy:start": side_pill("R", 0, 0.2),
    }


QAM = {"legacy:qam": ("M", 0, 0.065, 0.075, 0.075)}
START_SELECT = {"legacy:select": side_pill("L", 0, 0.235), "legacy:start": side_pill("R", 0, 0.235)}
SIDE_DPAD = side_dpad("L", 0, 0.55, 0.11)
ROW = {"x.save": ("E", SIDEWAYS_ASPECT - 0.325, 0.905, 0.08, 0.08), "x.load": ("E", SIDEWAYS_ASPECT - 0.41, 0.905, 0.08, 0.08),
       "x.ff": ("E", 0.41, 0.905, 0.08, 0.08), "x.shot": ("E", 0.325, 0.905, 0.08, 0.08)}
# Under a stick the row sits lower and smaller.
LOW_ROW = {"x.save": ("E", SIDEWAYS_ASPECT - 0.325, 0.945, 0.07, 0.07), "x.load": ("E", SIDEWAYS_ASPECT - 0.41, 0.945, 0.07, 0.07),
           "x.ff": ("E", 0.41, 0.945, 0.07, 0.07), "x.shot": ("E", 0.325, 0.945, 0.07, 0.07)}


def without(row, id):
    return {k: v for k, v in row.items() if k != id}


def sideways_all():
    sideways("nes", {**QAM, **SIDE_DPAD, **side_two(), **START_SELECT, **ROW})
    sideways("gameboy", {**QAM, **SIDE_DPAD, **side_two(0.045), **START_SELECT, **ROW})
    sideways("gba", {**QAM, **SIDE_DPAD, **side_two(0.045), **START_SELECT, **shoulders("lb", "rb"), **ROW})
    snes = {**QAM, **SIDE_DPAD, **side_diamond(SNES_FACE, "R", EDGE - 0.2825, 0.545, 0.105, 0.125), **START_SELECT,
            **shoulders("lb", "rb")}
    sideways("snes", {**snes, **ROW})
    sideways("ds", {**snes, **without(ROW, "x.shot")})
    sideways("genesis", {
        **QAM, **SIDE_DPAD, **START_SELECT, **ROW,
        "legacy:x": ("E", 0.394, 0.64, 0.11, 0.11), "legacy:a": ("E", 0.282, 0.62, 0.11, 0.11), "legacy:b": ("E", 0.17, 0.6, 0.11, 0.11),
        "legacy:lb": ("E", 0.4, 0.475, 0.1, 0.1), "legacy:y": ("E", 0.29, 0.455, 0.1, 0.1), "legacy:rb": ("E", 0.18, 0.435, 0.1, 0.1),
    })
    sideways("mastersystem", {**QAM, **SIDE_DPAD, **side_two(), "legacy:start": side_pill("R", 0, 0.235), **ROW})
    sideways("pcengine", {**QAM, **SIDE_DPAD, **side_two(), **START_SELECT, **ROW})
    sideways("n64", {
        **QAM, "legacy:ls": ("L", 0, 0.56, 0.3, 0.3), "legacy:start": ("L", 0, 0.25, 0.12, 0.12),
        "legacy:lb": side_pill("E", SIDEWAYS_ASPECT - 0.195, 0.08, 0.16, 0.085),
        "console.n64.z1": side_pill("E", SIDEWAYS_ASPECT - 0.37, 0.08, 0.16, 0.085),
        "legacy:rb": side_pill("E", 0.195, 0.08, 0.16, 0.085), "console.n64.z2": side_pill("E", 0.37, 0.08, 0.16, 0.085),
        "legacy:rt": ("E", 0.2725, 0.345, 0.115, 0.115), "legacy:r3": ("E", 0.1725, 0.445, 0.115, 0.115),
        "legacy:b": ("E", 0.2725, 0.545, 0.115, 0.115), "legacy:y": ("E", 0.3725, 0.445, 0.115, 0.115),
        "legacy:a": ("E", 0.2, 0.8, 0.155, 0.155), "legacy:x": ("E", 0.365, 0.72, 0.155, 0.155), **ROW,
    })
    sideways("playstation", {**side_dual(PS_FACE), **LOW_ROW})
    sideways("playstation2", {**side_dual(PS_FACE), **LOW_ROW})
    sideways("playstation3", side_dual(PS_FACE))
    sideways("nintendopad", side_dual(SNES_FACE))
    sideways("3ds", {**side_dual(SNES_FACE), **LOW_ROW})
    sideways("psp", {
        **QAM, **side_dpad("L", 0, 0.435, 0.095), "legacy:ls": ("L", 0, 0.755, 0.24, 0.24),
        **side_diamond(PS_FACE, "R", EDGE - 0.2825, 0.545, 0.105, 0.125), **shoulders("lb", "rb"),
        "legacy:select": side_pill("L", 0, 0.2), "legacy:start": side_pill("R", 0, 0.235), **LOW_ROW,
    })
    sideways("dreamcast", {
        **QAM, "legacy:ls": ("L", 0, 0.275, 0.22, 0.22), **side_dpad("L", 0, 0.57, 0.095),
        **side_diamond(DREAMCAST_FACE, "R", EDGE - 0.2825, 0.545, 0.105, 0.125), **shoulders("lt", "rt"),
        "legacy:start": side_pill("R", 0, 0.235), **ROW,
    })
    sideways("gamecube", {
        **QAM, "legacy:lt": side_pill("L", 0, 0.07, 0.28, 0.09), "legacy:rt": side_pill("R", 0, 0.07, 0.28, 0.09),
        "legacy:rb": side_pill("E", 0.21, 0.18, 0.18, 0.065), "legacy:ls": ("L", 0, 0.285, 0.24, 0.24),
        **side_dpad("L", 0, 0.58, 0.085), "legacy:start": side_pill("L", 0, 0.79),
        "legacy:a": ("E", 0.285, 0.49, 0.16, 0.16), "legacy:x": ("E", 0.4, 0.58, 0.105, 0.105),
        "legacy:b": ("E", 0.17, 0.42, 0.105, 0.105), "legacy:y": ("E", 0.3, 0.34, 0.105, 0.105),
        "legacy:rs": ("R", 0, 0.8, 0.2, 0.2), **LOW_ROW,
    })
    sideways("wii", {
        **QAM, "legacy:lt": side_pill("L", 0, 0.07, 0.28, 0.09), "legacy:lb": side_pill("L", 0, 0.17, 0.2, 0.065),
        "legacy:ls": ("L", 0, 0.38, 0.2, 0.2), **side_dpad("L", 0, 0.6, 0.065),
        "legacy:rb": side_pill("L", 0, 0.73, 0.16, 0.055), "legacy:select": side_pill("L", 0, 0.82, 0.16, 0.06),
        "legacy:rt": side_pill("R", 0, 0.07, 0.28, 0.09), "legacy:b": side_pill("E", 0.21, 0.17, 0.18, 0.065),
        "legacy:a": ("E", 0.285, 0.37, 0.16, 0.16), "legacy:x": ("E", 0.33, 0.55, 0.1, 0.1), "legacy:y": ("E", 0.2, 0.55, 0.1, 0.1),
        "legacy:start": side_pill("E", 0.21, 0.66, 0.16, 0.06), "legacy:rs": ("R", 0, 0.8, 0.18, 0.18), **LOW_ROW,
    })
    sideways("xbox", {
        **QAM, "legacy:lt": side_pill("L", 0, 0.07, 0.28, 0.09), "legacy:rt": side_pill("R", 0, 0.07, 0.28, 0.09),
        "legacy:ls": ("L", 0, 0.285, 0.24, 0.24), **side_dpad("L", 0, 0.58, 0.085), "legacy:select": side_pill("L", 0, 0.79),
        **side_diamond(XBOX_FACE, "R", 0, 0.435, 0.095, 0.115), "legacy:rs": ("R", 0, 0.755, 0.24, 0.24),
        "legacy:start": side_pill("R", 0, 0.2),
        "legacy:lb": ("E", 0.418, 0.675, 0.065, 0.065), "legacy:rb": ("E", 0.418, 0.835, 0.065, 0.065),
        **without(LOW_ROW, "x.ff"),
    })
    sideways("arcade", {
        **QAM, **SIDE_DPAD, **START_SELECT, **ROW,
        "legacy:a": ("E", 0.394, 0.64, 0.11, 0.11), "legacy:b": ("E", 0.282, 0.62, 0.11, 0.11), "legacy:rb": ("E", 0.17, 0.6, 0.11, 0.11),
        "legacy:x": ("E", 0.4, 0.475, 0.1, 0.1), "legacy:y": ("E", 0.29, 0.455, 0.1, 0.1), "legacy:lb": ("E", 0.18, 0.435, 0.1, 0.1),
    })
    sideways("neogeo", {
        **QAM, **SIDE_DPAD, **START_SELECT, **ROW,
        **{f"legacy:{c}": ("E", v, cy, 0.09, 0.09) for (c, _, _), v, cy in zip(NEOGEO_FACE, (0.4, 0.32, 0.24, 0.16), (0.62, 0.57, 0.535, 0.515))},
    })
    sideways("atari2600", {**QAM, **SIDE_DPAD, "legacy:a": ("E", 0.28, 0.55, 0.18, 0.18), **START_SELECT, **ROW})
    sideways("atari5200", {**QAM, **SIDE_DPAD, **side_two(), **START_SELECT, **ROW,
                           "legacy:y": ("E", 0.365, 0.76, 0.12, 0.075), "legacy:x": ("E", 0.195, 0.76, 0.12, 0.075)})
    sideways("atari7800", {**QAM, **SIDE_DPAD, **side_two(), **START_SELECT, **ROW, "legacy:x": side_pill("R", 0, 0.34)})
    sideways("jaguar", {
        **QAM, **SIDE_DPAD, **START_SELECT, **ROW,
        **{f"legacy:{c}": ("E", v, cy, 0.1, 0.1) for (c, _), v, cy in zip(JAGUAR_FACE, (0.39, 0.28, 0.17), (0.6, 0.56, 0.52))},
        **{f"legacy:{c}": ("E", v, 0.76, 0.09, 0.075) for c, v in (("lb", 0.38), ("rb", 0.28), ("y", 0.18))},
    })
    sideways("saturn", {
        **QAM, **SIDE_DPAD, **shoulders("lt", "rt"), "legacy:start": side_pill("R", 0, 0.235), **ROW,
        "legacy:a": ("E", 0.394, 0.64, 0.11, 0.11), "legacy:b": ("E", 0.282, 0.62, 0.11, 0.11), "legacy:lb": ("E", 0.17, 0.6, 0.11, 0.11),
        "legacy:x": ("E", 0.4, 0.475, 0.1, 0.1), "legacy:y": ("E", 0.29, 0.455, 0.1, 0.1), "legacy:rb": ("E", 0.18, 0.435, 0.1, 0.1),
    })
    sideways("wonderswan", {
        **QAM, **SIDE_DPAD, **side_two(0.045), "legacy:start": side_pill("R", 0, 0.235), **ROW,
        **{f"legacy:{c}": ("L", dx * 0.065, 0.2 + dy * 0.065, 0.065, 0.065) for c, _, dx, dy in WS_Y},
    })
    sideways("lynx", {**QAM, **SIDE_DPAD, **side_two(0.045), **shoulders("lb", "rb"), "legacy:start": side_pill("R", 0, 0.235),
                      **ROW})
    sideways("msx", {**QAM, **SIDE_DPAD, **side_two(), **START_SELECT, **ROW, "legacy:x": side_pill("R", 0, 0.34)})
    bar = 0.4537
    for key, elements in SIDEWAYS.items():
        left = min(e["x"] for e in elements) * SIDEWAYS_ASPECT
        right = max(e["x"] + e["width"] for e in elements) * SIDEWAYS_ASPECT
        assert left >= 0.112 and right <= SIDEWAYS_ASPECT - 0.112, key
        for e in elements:
            if e["id"] == "legacy:qam":
                continue
            start, end = e["x"] * SIDEWAYS_ASPECT, (e["x"] + e["width"]) * SIDEWAYS_ASPECT
            assert end <= bar or start >= SIDEWAYS_ASPECT - bar, (key, e["id"], "inside the 4:3 picture of a 2420x1080 screen")
            assert not 1 / 3 <= e["x"] + e["width"] / 2 <= 2 / 3, (key, e["id"])
        thirds = {int((e["y"] + e["height"] / 2) * 3) for e in elements if e["id"] in {f"legacy:{c}" for c, _, _ in DPAD}}
        assert len(thirds) <= 1, (key, thirds)


# The app joins the four arms into one cross only when their centres line up within 2 px.
def snap_dpad(elements):
    arms = {e["control"]: e for e in elements if e["id"] in {f"legacy:{c}" for c, _, _ in DPAD}}
    if len(arms) != 4:
        return elements
    x0, y0, w, h = arms["left"]["x"], arms["up"]["y"], arms["up"]["width"], arms["up"]["height"]
    for control, i, j in (("up", 1, 0), ("right", 2, 1), ("down", 1, 2), ("left", 0, 1)):
        arms[control].update(x=round(x0 + i * w, 3), y=round(y0 + j * h, 4), width=w, height=h)
    return elements


# presets.json must decode as a whole library, so it carries the two profiles every library has. The app drops them:
# a preset's controller and second-screen parts become the user's own Game profile's.
BASE_PARTS = {"PHYSICAL": {"bindings": "base.physical"}, "PRIMARY": {"bindings": "base.touch", "layout": "builtin.overlay"},
              "SECONDARY": {"bindings": "base.touch", "layout": "builtin.deck"}}


def library():
    upright()
    extras()
    sideways_all()
    doc = {
        "selections": {}, "games": {}, "version": LIBRARY_VERSION, "selected": "auto", "steam": "game", "desktop": "desktop",
        "profiles": [{"id": id, "name": name, "base": id, "parts": BASE_PARTS} for id, name in (("game", "Game"), ("desktop", "Desktop"))],
        "layouts": [{"id": "builtin.overlay", "name": "Gamepad", "template": "OVERLAY", "elements": []},
                    {"id": "builtin.deck", "name": "Deck", "template": "DECK", "elements": []}],
        "bindings": [{"id": "base.physical", "name": "Controller", "physical": True, "controls": {}, "elements": {}, "keys": []},
                     {"id": "base.touch", "name": "Touch", "physical": False, "controls": {}, "elements": {}, "keys": []}],
    }
    for key, spec in PRESETS.items():
        profile, layout, bindings = f"console.{key}", f"console.{key}.layout", f"console.{key}.buttons"
        pad = spec["pad"]
        rotated = snap_dpad(pad.elements)
        snap_dpad(SIDEWAYS[key])
        assert len({e["id"] for e in rotated}) == len(rotated), key
        assert max(e["y"] + e["height"] for e in rotated) <= 1.0, key
        doc["layouts"].append({
            "id": layout, "name": f"{spec['name']} / primary", "template": "CUSTOM", "elements": SIDEWAYS[key], "rotated": rotated,
            "rotatedAspect": round(pad.aspect, 5), "aspect": SIDEWAYS_ASPECT, "tint": argb(spec["tint"]), "screen": "MAIN",
            "origin": "builtin.overlay",
        })
        doc["bindings"].append({"id": bindings, "name": f"{spec['name']} / primary", "physical": False, "layout": layout,
                                "controls": {}, "elements": pad.actions, "keys": []})
        doc["profiles"].append({"id": profile, "name": spec["name"], "base": "game",
                                "parts": {**BASE_PARTS, "PRIMARY": {"bindings": bindings, "layout": layout}}})
        for system in spec["systems"]:
            doc["games"][f"system:{system}"] = {"name": system, "profile": profile, "parts": {}}
    return doc


def draw(spec, path):
    from PIL import Image, ImageDraw, ImageFont

    def rgb(colour, alpha=255):
        h = colour.lstrip("#")
        return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), alpha)

    n = 192
    c = n / 2
    if spec[0] == "text":
        _, text, colour = spec
        font = ImageFont.truetype(FONT, 96)
        probe = ImageDraw.Draw(Image.new("RGBA", (8, 8)))
        box = probe.textbbox((0, 0), text, font=font)
        cap = probe.textbbox((0, 0), "H", font=font)
        w = int(box[2] - box[0]) + 16
        h = int(cap[3] - cap[1]) + 16
        im = Image.new("RGBA", (max(w, h // 2), h), (0, 0, 0, 0))
        ImageDraw.Draw(im).text(((im.size[0] - (box[2] - box[0])) / 2 - box[0], 8 - cap[1]), text, font=font, fill=rgb(colour))
        im.save(path, optimize=True)
        return
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    if spec[0] == "icon":
        kind = spec[1]
        ink = (236, 238, 244, 255)
        d.ellipse((2, 2, n - 3, n - 3), fill=(32, 34, 41, 255))
        d.ellipse((8, 6, n - 9, n - 13), fill=(48, 51, 60, 255))
        if kind in ("save", "load"):
            up = kind == "load"
            y0, y1 = (112, 50) if up else (44, 106)
            d.line((c, y0, c, y1), fill=ink, width=14)
            tip = y1 - 8 if up else y1 + 8
            base = y1 + 26 if up else y1 - 26
            d.polygon([(c, tip), (c - 30, base), (c + 30, base)], fill=ink)
            d.line((c - 44, 118, c - 44, 138, c + 44, 138, c + 44, 118), fill=ink, width=12, joint="curve")
        elif kind == "ff":
            for x in (50, 96):
                d.polygon([(x, 58), (x + 46, 93), (x, 128)], fill=ink)
        elif kind == "shot":
            d.rounded_rectangle((42, 66, 150, 136), radius=14, outline=ink, width=11)
            d.rectangle((76, 52, 116, 68), fill=ink)
            d.ellipse((78, 82, 114, 118), outline=ink, width=10)
        im.save(path, optimize=True)
        return
    _, fill, glyph, ink = spec
    f = rgb(fill)
    d.ellipse((2, 2, n - 3, n - 3), fill=tuple(int(v * 0.72) for v in f[:3]) + (255,))
    d.ellipse((8, 6, n - 9, n - 13), fill=f)
    cy = c - 3
    ink = rgb(ink)
    w = 13
    if glyph == "cross":
        r = 38
        d.line((c - r, cy - r, c + r, cy + r), fill=ink, width=w)
        d.line((c - r, cy + r, c + r, cy - r), fill=ink, width=w)
    elif glyph == "circle":
        r = 44
        d.ellipse((c - r, cy - r, c + r, cy + r), outline=ink, width=w)
    elif glyph == "square":
        r = 38
        d.rectangle((c - r, cy - r, c + r, cy + r), outline=ink, width=w)
    elif glyph == "triangle":
        r = 50
        pts = [(c, cy - r), (c + r * 0.92, cy + r * 0.62), (c - r * 0.92, cy + r * 0.62)]
        d.line(pts + [pts[0], pts[1]], fill=ink, width=w, joint="curve")
    elif glyph in ("up", "down", "left", "right"):
        r = 40
        d.polygon({
            "up": [(c, cy - r), (c + r, cy + r * 0.7), (c - r, cy + r * 0.7)],
            "down": [(c, cy + r), (c + r, cy - r * 0.7), (c - r, cy - r * 0.7)],
            "left": [(c - r, cy), (c + r * 0.7, cy - r), (c + r * 0.7, cy + r)],
            "right": [(c + r, cy), (c - r * 0.7, cy - r), (c - r * 0.7, cy + r)],
        }[glyph], fill=ink)
    elif glyph:
        size = 112
        while True:
            font = ImageFont.truetype(FONT, size)
            box = d.textbbox((0, 0), glyph, font=font)
            if box[2] - box[0] <= n * 0.66 or size <= 20:
                break
            size -= 4
        d.text((c - (box[0] + box[2]) / 2, cy - (box[1] + box[3]) / 2), glyph, font=font, fill=ink)
    im.save(path, optimize=True)


def encode(doc):
    return json.dumps(doc, separators=(",", ":"), ensure_ascii=False)


def revision(text, pictures):
    digest = hashlib.sha256(text.encode("utf-8"))
    for name in sorted(pictures):
        digest.update(b"\n" + name.encode("utf-8") + b"\n" + pictures[name])
    return digest.hexdigest()[:16]


def pictures(folder):
    found = {}
    for name in ART:
        with open(os.path.join(folder, name), "rb") as f:
            found[name] = f.read()
    return found


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default=ASSETS)
    parser.add_argument("--no-art", action="store_true")
    args = parser.parse_args()
    text = encode(library())
    os.makedirs(args.out, exist_ok=True)
    with open(os.path.join(args.out, "presets.json"), "w", encoding="utf-8") as f:
        f.write(text)
    if not args.no_art:
        folder = os.path.join(args.out, "keys")
        shutil.rmtree(folder, ignore_errors=True)
        os.makedirs(folder)
        for name, spec in ART.items():
            draw(spec, os.path.join(folder, name))
    drawn = os.path.join(args.out if not args.no_art else ASSETS, "keys")
    with open(os.path.join(args.out, "revision"), "w", encoding="utf-8") as f:
        f.write(revision(text, pictures(drawn)) + "\n")
    print(f"{len(PRESETS)} presets, {len(ART)} pictures, {len(text)} characters ({args.out})")


if __name__ == "__main__":
    main()
