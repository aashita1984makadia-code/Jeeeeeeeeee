"""
JEEL WIRELESS PC - macOS Receiver
Uses native Quartz CoreGraphics (CGEvent) for cursor, clicks, scroll, keyboard,
Unicode text, and osascript for volume/media/clipboard.
Requires macOS System Settings -> Privacy & Security -> Accessibility & Input Monitoring.
"""

import argparse
import asyncio
import platform
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "common"))
from jeel_protocol import JeelReceiverServer

from Quartz import (
    CGEventCreate,
    CGEventCreateKeyboardEvent,
    CGEventCreateMouseEvent,
    CGEventCreateScrollWheelEvent,
    CGEventGetLocation,
    CGEventKeyboardSetUnicodeString,
    CGEventPost,
    CGEventSetFlags,
    kCGEventFlagMaskAlternate,
    kCGEventFlagMaskCommand,
    kCGEventFlagMaskControl,
    kCGEventFlagMaskShift,
    kCGEventLeftMouseDown,
    kCGEventLeftMouseDragged,
    kCGEventLeftMouseUp,
    kCGEventMouseMoved,
    kCGEventOtherMouseDown,
    kCGEventOtherMouseUp,
    kCGEventRightMouseDown,
    kCGEventRightMouseUp,
    kCGHIDEventTap,
    kCGMouseButtonCenter,
    kCGMouseButtonLeft,
    kCGMouseButtonRight,
    kCGScrollEventUnitPixel,
)

MAC_KEYCODES = {
    "A": 0, "S": 1, "D": 2, "F": 3, "H": 4, "G": 5, "Z": 6, "X": 7, "C": 8, "V": 9,
    "B": 11, "Q": 12, "W": 13, "E": 14, "R": 15, "Y": 16, "T": 17,
    "1": 18, "2": 19, "3": 20, "4": 21, "6": 22, "5": 23, "=": 24, "9": 25, "7": 26, "-": 27, "8": 28, "0": 29,
    "]": 30, "O": 31, "U": 32, "[": 33, "I": 34, "P": 35, "ENTER": 36, "RETURN": 36,
    "L": 37, "J": 38, "K": 40, ";": 41, "\\": 42, ",": 43, "/": 44, "N": 45, "M": 46, ".": 47,
    "TAB": 48, "SPACE": 49, "BACKSPACE": 51, "ESC": 53, "ESCAPE": 53,
    "F1": 122, "F2": 120, "F3": 99, "F4": 118, "F5": 96, "F6": 97, "F7": 98, "F8": 100, "F9": 101, "F10": 109, "F11": 103, "F12": 111,
    "HOME": 115, "PGUP": 116, "DELETE": 117, "END": 119, "PGDN": 121,
    "LEFT": 123, "RIGHT": 124, "DOWN": 125, "UP": 126,
}


def get_cursor():
    pt = CGEventGetLocation(CGEventCreate(None))
    return pt.x, pt.y


def move_mouse(dx: float, dy: float, drag: bool = False):
    x, y = get_cursor()
    ev_type = kCGEventLeftMouseDragged if drag else kCGEventMouseMoved
    ev = CGEventCreateMouseEvent(None, ev_type, (x + dx, y + dy), kCGMouseButtonLeft)
    CGEventPost(kCGHIDEventTap, ev)


def click_mouse(button: str, double: bool):
    x, y = get_cursor()
    for _ in range(2 if double else 1):
        if button == "RIGHT":
            d = CGEventCreateMouseEvent(None, kCGEventRightMouseDown, (x, y), kCGMouseButtonRight)
            u = CGEventCreateMouseEvent(None, kCGEventRightMouseUp, (x, y), kCGMouseButtonRight)
        elif button == "MIDDLE":
            d = CGEventCreateMouseEvent(None, kCGEventOtherMouseDown, (x, y), kCGMouseButtonCenter)
            u = CGEventCreateMouseEvent(None, kCGEventOtherMouseUp, (x, y), kCGMouseButtonCenter)
        else:
            d = CGEventCreateMouseEvent(None, kCGEventLeftMouseDown, (x, y), kCGMouseButtonLeft)
            u = CGEventCreateMouseEvent(None, kCGEventLeftMouseUp, (x, y), kCGMouseButtonLeft)
        CGEventPost(kCGHIDEventTap, d)
        CGEventPost(kCGHIDEventTap, u)


def scroll_wheel(dy: float):
    ev = CGEventCreateScrollWheelEvent(None, kCGScrollEventUnitPixel, 1, int(-dy * 12))
    CGEventPost(kCGHIDEventTap, ev)


def send_key(mods: list[str], key_code: str):
    code = MAC_KEYCODES.get(key_code.upper())
    if code is None:
        return
    flags = 0
    for m in mods:
        mu = m.upper()
        if mu == "CTRL": flags |= kCGEventFlagMaskControl
        elif mu == "ALT": flags |= kCGEventFlagMaskAlternate
        elif mu == "SHIFT": flags |= kCGEventFlagMaskShift
        elif mu == "WIN": flags |= kCGEventFlagMaskCommand
    down = CGEventCreateKeyboardEvent(None, code, True)
    up = CGEventCreateKeyboardEvent(None, code, False)
    if flags:
        CGEventSetFlags(down, flags)
        CGEventSetFlags(up, flags)
    CGEventPost(kCGHIDEventTap, down)
    CGEventPost(kCGHIDEventTap, up)


def type_unicode(text: str):
    for ch in text:
        down = CGEventCreateKeyboardEvent(None, 0, True)
        CGEventKeyboardSetUnicodeString(down, len(ch), ch)
        up = CGEventCreateKeyboardEvent(None, 0, False)
        CGEventPost(kCGHIDEventTap, down)
        CGEventPost(kCGHIDEventTap, up)


def handle_input(pkt: dict, _source: str):
    ptype = pkt.get("type", "")
    if ptype == "MOUSE_MOVE":
        move_mouse(pkt.get("dx", 0), pkt.get("dy", 0), drag=False)
    elif ptype == "MOUSE_DRAG":
        move_mouse(pkt.get("dx", 0), pkt.get("dy", 0), drag=True)
    elif ptype == "MOUSE_CLICK":
        click_mouse(pkt.get("button", "LEFT"), pkt.get("keyAction") == "DOUBLE")
    elif ptype == "MOUSE_SCROLL":
        scroll_wheel(pkt.get("scrollY", 0))
    elif ptype in ("KEY_EVENT", "SHORTCUT"):
        send_key(pkt.get("modifiers", []), pkt.get("keyCode", ""))
    elif ptype == "TEXT_INPUT":
        type_unicode(pkt.get("text", ""))
    elif ptype == "TV_REMOTE":
        act = pkt.get("tvAction", "").upper()
        if act == "VOL_UP":
            subprocess.Popen(["osascript", "-e", "set volume output volume ((output volume of (get volume settings)) + 6)"])
        elif act == "VOL_DOWN":
            subprocess.Popen(["osascript", "-e", "set volume output volume ((output volume of (get volume settings)) - 6)"])
        elif act == "MUTE":
            subprocess.Popen(["osascript", "-e", "set volume output muted not (output muted of (get volume settings))"])
        else:
            send_key([], {"UP": "UP", "DOWN": "DOWN", "LEFT": "LEFT", "RIGHT": "RIGHT", "OK": "ENTER", "BACK": "ESC"}.get(act, ""))
    elif ptype == "CLIPBOARD_SET":
        txt = pkt.get("text", "")
        if txt:
            subprocess.run(["pbcopy"], input=txt.encode("utf-8"))


def main():
    parser = argparse.ArgumentParser(description="JEEL WIRELESS PC - macOS Receiver")
    parser.add_argument("--name", default=platform.node() or "Mac")
    parser.add_argument("--port", type=int, default=47891)
    parser.add_argument("--http-port", type=int, default=47892)
    parser.add_argument("--pin", default=None)
    parser.add_argument("--relay-url", default="")
    parser.add_argument("--relay-room", default="")
    parser.add_argument("--prompt-approval", action="store_true")
    args = parser.parse_args()

    srv = JeelReceiverServer(
        device_name=args.name,
        category="MACOS_PC",
        ws_port=args.port,
        http_port=args.http_port,
        pin=args.pin,
        relay_url=args.relay_url,
        relay_room=args.relay_room,
        auto_approve=not args.prompt_approval,
        on_input=handle_input,
    )
    asyncio.run(srv.run())


if __name__ == "__main__":
    main()
