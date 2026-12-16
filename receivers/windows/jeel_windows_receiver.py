"""
JEEL WIRELESS PC - Windows 10 / Windows 11 Native Receiver
Uses Win32 SendInput (ctypes) for low-latency keyboard, mouse, drag, scroll,
Unicode text injection, volume/media keys, and clipboard sharing.
"""

import argparse
import asyncio
import ctypes
from ctypes import wintypes
import platform
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "common"))
from jeel_protocol import JeelReceiverServer

try:
    import psutil
except ImportError:
    psutil = None

user32 = ctypes.WinDLL("user32", use_last_error=True)

INPUT_MOUSE = 0
INPUT_KEYBOARD = 1
KEYEVENTF_KEYUP = 0x0002
KEYEVENTF_UNICODE = 0x0004
MOUSEEVENTF_MOVE = 0x0001
MOUSEEVENTF_LEFTDOWN = 0x0002
MOUSEEVENTF_LEFTUP = 0x0004
MOUSEEVENTF_RIGHTDOWN = 0x0008
MOUSEEVENTF_RIGHTUP = 0x0010
MOUSEEVENTF_MIDDLEDOWN = 0x0020
MOUSEEVENTF_MIDDLEUP = 0x0040
MOUSEEVENTF_WHEEL = 0x0800
MOUSEEVENTF_HWHEEL = 0x1000


class MOUSEINPUT(ctypes.Structure):
    _fields_ = [("dx", wintypes.LONG), ("dy", wintypes.LONG), ("mouseData", wintypes.DWORD),
                ("dwFlags", wintypes.DWORD), ("time", wintypes.DWORD), ("dwExtraInfo", ctypes.POINTER(wintypes.ULONG))]


class KEYBDINPUT(ctypes.Structure):
    _fields_ = [("wVk", wintypes.WORD), ("wScan", wintypes.WORD), ("dwFlags", wintypes.DWORD),
                ("time", wintypes.DWORD), ("dwExtraInfo", ctypes.POINTER(wintypes.ULONG))]


class _INPUT_UNION(ctypes.Union):
    _fields_ = [("mi", MOUSEINPUT), ("ki", KEYBDINPUT)]


class INPUT(ctypes.Structure):
    _fields_ = [("type", wintypes.DWORD), ("u", _INPUT_UNION)]


VK_MAP = {
    "BACKSPACE": 0x08, "TAB": 0x09, "ENTER": 0x0D, "RETURN": 0x0D, "SHIFT": 0x10,
    "CTRL": 0x11, "ALT": 0x12, "PAUSE": 0x13, "ESC": 0x1B, "ESCAPE": 0x1B,
    "SPACE": 0x20, "PGUP": 0x21, "PGDN": 0x22, "END": 0x23, "HOME": 0x24,
    "LEFT": 0x25, "UP": 0x26, "RIGHT": 0x27, "DOWN": 0x28, "PRINTSCREEN": 0x2C,
    "INSERT": 0x2D, "DELETE": 0x2E, "WIN": 0x5B, "NUM": 0x90,
    "F1": 0x70, "F2": 0x71, "F3": 0x72, "F4": 0x73, "F5": 0x74, "F6": 0x75,
    "F7": 0x76, "F8": 0x77, "F9": 0x78, "F10": 0x79, "F11": 0x7A, "F12": 0x7B,
    "VOL_MUTE": 0xAD, "VOL_DOWN": 0xAE, "VOL_UP": 0xAF,
    "MEDIA_NEXT": 0xB0, "MEDIA_PREV": 0xB1, "MEDIA_STOP": 0xB2, "MEDIA_PLAY": 0xB3,
    ";": 0xBA, "=": 0xBB, ",": 0xBC, "-": 0xBD, ".": 0xBE, "/": 0xBF, "GRAVE": 0xC0,
    "[": 0xDB, "\\": 0xDC, "]": 0xDD, "+": 0x6B, "*": 0x6A,
}
for ch in "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789":
    VK_MAP[ch] = ord(ch)


def send_vk(vk: int, flags: int = 0):
    inp = INPUT(type=INPUT_KEYBOARD, u=_INPUT_UNION(ki=KEYBDINPUT(wVk=vk, wScan=0, dwFlags=flags, time=0, dwExtraInfo=None)))
    user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(inp))


def send_unicode_text(text: str):
    for c in text:
        code = ord(c)
        down = INPUT(type=INPUT_KEYBOARD, u=_INPUT_UNION(ki=KEYBDINPUT(wVk=0, wScan=code, dwFlags=KEYEVENTF_UNICODE, time=0, dwExtraInfo=None)))
        up = INPUT(type=INPUT_KEYBOARD, u=_INPUT_UNION(ki=KEYBDINPUT(wVk=0, wScan=code, dwFlags=KEYEVENTF_UNICODE | KEYEVENTF_KEYUP, time=0, dwExtraInfo=None)))
        user32.SendInput(1, ctypes.byref(down), ctypes.sizeof(down))
        user32.SendInput(1, ctypes.byref(up), ctypes.sizeof(up))


def send_mouse(flags: int, dx: int = 0, dy: int = 0, data: int = 0):
    inp = INPUT(type=INPUT_MOUSE, u=_INPUT_UNION(mi=MOUSEINPUT(dx=dx, dy=dy, mouseData=data, dwFlags=flags, time=0, dwExtraInfo=None)))
    user32.SendInput(1, ctypes.byref(inp), ctypes.sizeof(inp))


def trigger_combo(modifiers: list[str], key_code: str):
    mod_vks = [VK_MAP[m.upper()] for m in modifiers if m.upper() in VK_MAP]
    key_vk = VK_MAP.get(key_code.upper())
    if not key_vk and len(key_code) == 1:
        send_unicode_text(key_code)
        return
    if not key_vk:
        return
    for mv in mod_vks:
        send_vk(mv, 0)
    send_vk(key_vk, 0)
    send_vk(key_vk, KEYEVENTF_KEYUP)
    for mv in reversed(mod_vks):
        send_vk(mv, KEYEVENTF_KEYUP)


def set_windows_clipboard(text: str):
    import tkinter as tk
    r = tk.Tk()
    r.withdraw()
    r.clipboard_clear()
    r.clipboard_append(text)
    r.update()
    r.destroy()


def handle_input(pkt: dict, source: str):
    ptype = pkt.get("type", "")
    if ptype == "MOUSE_MOVE":
        send_mouse(MOUSEEVENTF_MOVE, int(round(pkt.get("dx", 0))), int(round(pkt.get("dy", 0))))
    elif ptype == "MOUSE_DRAG":
        send_mouse(MOUSEEVENTF_LEFTDOWN)
        send_mouse(MOUSEEVENTF_MOVE, int(round(pkt.get("dx", 0))), int(round(pkt.get("dy", 0))))
    elif ptype == "MOUSE_CLICK":
        btn = pkt.get("button", "LEFT").upper()
        dbl = pkt.get("keyAction") == "DOUBLE"
        count = 2 if dbl else 1
        for _ in range(count):
            if btn == "RIGHT":
                send_mouse(MOUSEEVENTF_RIGHTDOWN | MOUSEEVENTF_RIGHTUP)
            elif btn == "MIDDLE":
                send_mouse(MOUSEEVENTF_MIDDLEDOWN | MOUSEEVENTF_MIDDLEUP)
            else:
                send_mouse(MOUSEEVENTF_LEFTDOWN | MOUSEEVENTF_LEFTUP)
    elif ptype == "MOUSE_SCROLL":
        sy = int(round(pkt.get("scrollY", 0) * -40))
        if sy:
            send_mouse(MOUSEEVENTF_WHEEL, data=sy)
    elif ptype == "KEY_EVENT":
        trigger_combo(pkt.get("modifiers", []), pkt.get("keyCode", ""))
    elif ptype == "SHORTCUT":
        trigger_combo(pkt.get("modifiers", []), pkt.get("keyCode", ""))
    elif ptype == "TEXT_INPUT":
        send_unicode_text(pkt.get("text", ""))
    elif ptype == "TV_REMOTE":
        act = pkt.get("tvAction", "").upper()
        tv_map = {
            "UP": "UP", "DOWN": "DOWN", "LEFT": "LEFT", "RIGHT": "RIGHT", "OK": "ENTER",
            "BACK": "ESC", "HOME": "WIN", "VOL_UP": "VOL_UP", "VOL_DOWN": "VOL_DOWN",
            "MUTE": "VOL_MUTE", "PLAY_PAUSE": "MEDIA_PLAY", "STOP": "MEDIA_STOP",
            "NEXT": "MEDIA_NEXT", "PREV": "MEDIA_PREV",
        }
        if act in tv_map:
            trigger_combo([], tv_map[act])
    elif ptype == "CLIPBOARD_SET":
        txt = pkt.get("text", "")
        if txt:
            set_windows_clipboard(txt)
            print(f"[CLIPBOARD] Updated from {source} ({len(txt)} chars)")


def read_battery():
    if not psutil or not hasattr(psutil, "sensors_battery"):
        return (None, False)
    b = psutil.sensors_battery()
    return (int(b.percent), bool(b.power_plugged)) if b else (None, False)


def main():
    parser = argparse.ArgumentParser(description="JEEL WIRELESS PC - Windows Receiver")
    parser.add_argument("--name", default=platform.node() or "Windows PC")
    parser.add_argument("--port", type=int, default=47891)
    parser.add_argument("--http-port", type=int, default=47892)
    parser.add_argument("--pin", default=None)
    parser.add_argument("--relay-url", default="")
    parser.add_argument("--relay-room", default="")
    parser.add_argument("--prompt-approval", action="store_true")
    args = parser.parse_args()

    srv = JeelReceiverServer(
        device_name=args.name,
        category="WINDOWS_PC",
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
