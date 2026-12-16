"""
JEEL WIRELESS PC - Linux Receiver (X11 + Wayland)
Prioritizes /dev/uinput via python-evdev (works on both X11 and Wayland).
Automatically falls back to xdotool (X11) or ydotool (Wayland) if uinput permission is absent.
"""

import argparse
import asyncio
import platform
import shutil
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "common"))
from jeel_protocol import JeelReceiverServer

try:
    from evdev import UInput, ecodes as e
except ImportError:
    UInput = None
    e = None

try:
    import psutil
except ImportError:
    psutil = None


class LinuxInjector:
    def __init__(self):
        self.ui = None
        if UInput and e:
            try:
                caps = {
                    e.EV_KEY: [
                        e.BTN_LEFT, e.BTN_RIGHT, e.BTN_MIDDLE,
                        e.KEY_ESC, e.KEY_BACKSPACE, e.KEY_TAB, e.KEY_ENTER, e.KEY_SPACE,
                        e.KEY_LEFTCTRL, e.KEY_LEFTALT, e.KEY_LEFTSHIFT, e.KEY_LEFTMETA,
                        e.KEY_UP, e.KEY_DOWN, e.KEY_LEFT, e.KEY_RIGHT,
                        e.KEY_HOME, e.KEY_END, e.KEY_PAGEUP, e.KEY_PAGEDOWN, e.KEY_INSERT, e.KEY_DELETE,
                        e.KEY_VOLUMEUP, e.KEY_VOLUMEDOWN, e.KEY_MUTE, e.KEY_PLAYPAUSE,
                        e.KEY_NEXTSONG, e.KEY_PREVIOUSSONG, e.KEY_STOPCD,
                        *[getattr(e, f"KEY_F{i}") for i in range(1, 13)],
                        *[getattr(e, f"KEY_{c}") for c in "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"],
                    ],
                    e.EV_REL: [e.REL_X, e.REL_Y, e.REL_WHEEL],
                }
                self.ui = UInput(caps, name="JEEL-Wireless-Virtual-Input")
                print("[INPUT] Using kernel /dev/uinput (X11 + Wayland compatible)")
            except Exception as err:
                print(f"[INPUT] /dev/uinput unavailable ({err}); falling back to xdotool/ydotool")

    def move_mouse(self, dx: int, dy: int):
        if self.ui:
            self.ui.write(e.EV_REL, e.REL_X, dx)
            self.ui.write(e.EV_REL, e.REL_Y, dy)
            self.ui.syn()
        elif shutil.which("xdotool"):
            subprocess.Popen(["xdotool", "mousemove_relative", "--", str(dx), str(dy)])

    def click(self, button: str, double: bool):
        if self.ui:
            btn = e.BTN_RIGHT if button == "RIGHT" else (e.BTN_MIDDLE if button == "MIDDLE" else e.BTN_LEFT)
            for _ in range(2 if double else 1):
                self.ui.write(e.EV_KEY, btn, 1); self.ui.syn()
                self.ui.write(e.EV_KEY, btn, 0); self.ui.syn()
        elif shutil.which("xdotool"):
            b = "3" if button == "RIGHT" else ("2" if button == "MIDDLE" else "1")
            subprocess.Popen(["xdotool", "click", "--repeat", "2" if double else "1", b])

    def scroll(self, dy: float):
        step = -1 if dy > 0 else (1 if dy < 0 else 0)
        if self.ui and step:
            self.ui.write(e.EV_REL, e.REL_WHEEL, step)
            self.ui.syn()

    def key_combo(self, mods: list[str], key_code: str):
        if self.ui:
            mod_map = {"CTRL": e.KEY_LEFTCTRL, "ALT": e.KEY_LEFTALT, "SHIFT": e.KEY_LEFTSHIFT, "WIN": e.KEY_LEFTMETA}
            k_name = f"KEY_{key_code.upper()}"
            aliases = {"ESC": "KEY_ESC", "RETURN": "KEY_ENTER", "PGUP": "KEY_PAGEUP", "PGDN": "KEY_PAGEDOWN", "VOL_UP": "KEY_VOLUMEUP", "VOL_DOWN": "KEY_VOLUMEDOWN", "VOL_MUTE": "KEY_MUTE"}
            ev_name = aliases.get(key_code.upper(), k_name)
            ev_code = getattr(e, ev_name, None)
            if not ev_code:
                return
            m_codes = [mod_map[m.upper()] for m in mods if m.upper() in mod_map]
            for mc in m_codes:
                self.ui.write(e.EV_KEY, mc, 1)
            self.ui.write(e.EV_KEY, ev_code, 1)
            self.ui.write(e.EV_KEY, ev_code, 0)
            for mc in reversed(m_codes):
                self.ui.write(e.EV_KEY, mc, 0)
            self.ui.syn()
        elif shutil.which("xdotool"):
            subprocess.Popen(["xdotool", "key", key_code])

    def type_text(self, text: str):
        if shutil.which("xdotool"):
            subprocess.Popen(["xdotool", "type", "--clearmodifiers", text])
        elif shutil.which("wtype"):
            subprocess.Popen(["wtype", text])
        elif self.ui:
            for ch in text:
                if ch == " ":
                    self.key_combo([], "SPACE")
                elif ch.isalnum():
                    self.key_combo(["SHIFT"] if ch.isupper() else [], ch.upper())


injector = LinuxInjector()


def handle_input(pkt: dict, _source: str):
    ptype = pkt.get("type", "")
    if ptype == "MOUSE_MOVE":
        injector.move_mouse(int(round(pkt.get("dx", 0))), int(round(pkt.get("dy", 0))))
    elif ptype == "MOUSE_CLICK":
        injector.click(pkt.get("button", "LEFT"), pkt.get("keyAction") == "DOUBLE")
    elif ptype == "MOUSE_SCROLL":
        injector.scroll(pkt.get("scrollY", 0))
    elif ptype in ("KEY_EVENT", "SHORTCUT"):
        injector.key_combo(pkt.get("modifiers", []), pkt.get("keyCode", ""))
    elif ptype == "TEXT_INPUT":
        injector.type_text(pkt.get("text", ""))
    elif ptype == "TV_REMOTE":
        act = pkt.get("tvAction", "").upper()
        if act == "VOL_UP" and shutil.which("pactl"):
            subprocess.Popen(["pactl", "set-sink-volume", "@DEFAULT_SINK@", "+5%"])
        elif act == "VOL_DOWN" and shutil.which("pactl"):
            subprocess.Popen(["pactl", "set-sink-volume", "@DEFAULT_SINK@", "-5%"])
        elif act == "MUTE" and shutil.which("pactl"):
            subprocess.Popen(["pactl", "set-sink-mute", "@DEFAULT_SINK@", "toggle"])
        elif act in ("PLAY_PAUSE", "NEXT", "PREV", "STOP") and shutil.which("playerctl"):
            cmd = {"PLAY_PAUSE": "play-pause", "NEXT": "next", "PREV": "previous", "STOP": "stop"}[act]
            subprocess.Popen(["playerctl", cmd])
        else:
            injector.key_combo([], {"UP": "UP", "DOWN": "DOWN", "LEFT": "LEFT", "RIGHT": "RIGHT", "OK": "ENTER", "BACK": "ESC"}.get(act, ""))
    elif ptype == "CLIPBOARD_SET":
        txt = pkt.get("text", "")
        if txt and shutil.which("xclip"):
            subprocess.run(["xclip", "-selection", "clipboard"], input=txt.encode("utf-8"))
        elif txt and shutil.which("wl-copy"):
            subprocess.run(["wl-copy"], input=txt.encode("utf-8"))


def read_battery():
    if not psutil or not hasattr(psutil, "sensors_battery"):
        return (None, False)
    b = psutil.sensors_battery()
    return (int(b.percent), bool(b.power_plugged)) if b else (None, False)


def main():
    parser = argparse.ArgumentParser(description="JEEL WIRELESS PC - Linux Receiver")
    parser.add_argument("--name", default=platform.node() or "Linux Workstation")
    parser.add_argument("--port", type=int, default=47891)
    parser.add_argument("--http-port", type=int, default=47892)
    parser.add_argument("--pin", default=None)
    parser.add_argument("--relay-url", default="")
    parser.add_argument("--relay-room", default="")
    parser.add_argument("--prompt-approval", action="store_true")
    args = parser.parse_args()

    srv = JeelReceiverServer(
        device_name=args.name,
        category="LINUX_PC",
        ws_port=args.port,
        http_port=args.http_port,
        pin=args.pin,
        relay_url=args.relay_url,
        relay_room=args.relay_room,
        auto_approve=not args.prompt_approval,
        on_input=handle_input,
        get_battery=read_battery,
    )
    asyncio.run(srv.run())


if __name__ == "__main__":
    main()
