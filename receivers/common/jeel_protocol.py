"""
JEEL WIRELESS PC - Shared Cross-Platform Receiver Protocol Core
Supports:
- WebSocket server (ws:// or wss:// with optional TLS cert)
- Embedded HTTP server serving ../../web-controller to LAN browsers
- UDP Broadcast Discovery responder (port 47890)
- mDNS (_jeelctrl._tcp.local.) service registration via zeroconf
- Internet Relay WebSocket client for cross-network control
- HMAC-SHA256 authentication + PBKDF2-HMAC-SHA256 + AES-256-GCM encryption
- Pairing approval prompt (auto-approve or interactive CLI approval)
- QR pairing URI generation (jeel://pair?...)
"""

import asyncio
import base64
import hashlib
import hmac
import json
import mimetypes
import os
import secrets
import socket
import ssl
import time
import urllib.parse
from pathlib import Path
from typing import Callable, Optional

from cryptography.hazmat.primitives.ciphers.aead import AESGCM
import websockets

try:
    from zeroconf import ServiceInfo, Zeroconf
except ImportError:
    ServiceInfo = None
    Zeroconf = None

try:
    import qrcode
except ImportError:
    qrcode = None


def get_lan_ip() -> str:
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except Exception:
        return "127.0.0.1"


def derive_aes_key(pin: str, salt: bytes = b"JEEL_WIRELESS_AES_V1") -> bytes:
    return hashlib.pbkdf2_hmac("sha256", pin.encode("utf-8"), salt, 10000, dklen=32)


def verify_auth_hmac(pin: str, nonce: str, sender_id: str, timestamp: int, candidate: str) -> bool:
    if not pin or not candidate:
        return False
    key = hashlib.sha256(f"jeel-auth:{pin}".encode("utf-8")).digest()
    msg = f"{nonce}|{sender_id}|{timestamp}".encode("utf-8")
    expected = base64.b64encode(hmac.new(key, msg, hashlib.sha256).digest()).decode("ascii")
    return hmac.compare_digest(expected, candidate)


def encrypt_packet(packet: dict, pin: str) -> dict:
    if not pin:
        return packet
    iv = os.urandom(12)
    aes = AESGCM(derive_aes_key(pin))
    plain = json.dumps(packet).encode("utf-8")
    cipher = aes.encrypt(iv, plain, None)
    return {
        "type": "ENCRYPTED",
        "senderId": packet.get("senderId", ""),
        "senderName": packet.get("senderName", ""),
        "senderCategory": packet.get("senderCategory", "OTHER"),
        "timestamp": packet.get("timestamp", int(time.time() * 1000)),
        "encryptedData": base64.b64encode(cipher).decode("ascii"),
        "iv": base64.b64encode(iv).decode("ascii"),
        "roomId": packet.get("roomId", "")
    }


def decrypt_packet(env: dict, pin: str) -> Optional[dict]:
    if env.get("type") != "ENCRYPTED":
        return env
    try:
        iv = base64.b64decode(env["iv"])
        data = base64.b64decode(env["encryptedData"])
        aes = AESGCM(derive_aes_key(pin))
        plain = aes.decrypt(iv, data, None)
        return json.loads(plain.decode("utf-8"))
    except Exception:
        return None


class JeelReceiverServer:
    def __init__(
        self,
        device_name: str,
        category: str,
        ws_port: int = 47891,
        http_port: int = 47892,
        pin: Optional[str] = None,
        relay_url: str = "",
        relay_room: str = "",
        auto_approve: bool = True,
        tls_cert: Optional[str] = None,
        tls_key: Optional[str] = None,
        on_input: Optional[Callable[[dict, str], None]] = None,
        get_battery: Optional[Callable[[], tuple[Optional[int], bool]]] = None,
    ):
        self.device_id = f"jeel-{secrets.token_hex(5)}"
        self.device_name = device_name
        self.category = category
        self.ws_port = ws_port
        self.http_port = http_port
        self.pin = pin or "".join(str(secrets.randbelow(10)) for _ in range(6))
        self.relay_url = relay_url
        self.relay_room = relay_room
        self.auto_approve = auto_approve
        self.tls_cert = tls_cert
        self.tls_key = tls_key
        self.on_input = on_input
        self.get_battery = get_battery or (lambda: (None, False))
        self.approved_ids: set[str] = set()
        self.web_root = Path(__file__).resolve().parents[2] / "web-controller"

    def build_pairing_uri(self) -> str:
        lan_ip = get_lan_ip()
        fp = hashlib.sha256(f"{self.device_id}:{self.pin}".encode()).hexdigest()[:16].upper()
        params = urllib.parse.urlencode({
            "id": self.device_id,
            "name": self.device_name,
            "cat": self.category,
            "ip": lan_ip,
            "ws": str(self.ws_port),
            "http": str(self.http_port),
            "pin": self.pin,
            "relay": self.relay_url,
            "room": self.relay_room,
            "fp": fp,
            "enc": "true",
        })
        return f"jeel://pair?{params}"

    def print_banner(self):
        lan_ip = get_lan_ip()
        uri = self.build_pairing_uri()
        print("=" * 64)
        print(f"JEEL WIRELESS PC RECEIVER ({self.category})")
        print(f"Device Name : {self.device_name}")
        print(f"LAN WS URL  : {'wss' if self.tls_cert else 'ws'}://{lan_ip}:{self.ws_port}")
        print(f"Web UI URL  : http://{lan_ip}:{self.http_port}")
        print(f"Pairing PIN : {self.pin}")
        if self.relay_url and self.relay_room:
            print(f"Relay Room  : {self.relay_url} [{self.relay_room}]")
        print(f"Pairing URI : {uri}")
        print("=" * 64)
        if qrcode:
            qr = qrcode.QRCode(border=1)
            qr.add_data(uri)
            qr.print_ascii(invert=True)

    async def handle_ws_connection(self, websocket):
        authenticated = False
        peer_name = "Controller"
        try:
            async for raw in websocket:
                try:
                    env = json.loads(raw)
                except Exception:
                    continue
                pkt = decrypt_packet(env, self.pin) if env.get("type") == "ENCRYPTED" else env
                if pkt is None:
                    await websocket.send(json.dumps({"type": "AUTH_REJECTED", "error": "AES decryption failed"}))
                    continue

                ptype = pkt.get("type", "")
                if ptype == "AUTH_HELLO":
                    sender_id = pkt.get("senderId", "")
                    peer_name = pkt.get("senderName", "Controller")
                    ok = verify_auth_hmac(self.pin, pkt.get("nonce", ""), sender_id, int(pkt.get("timestamp", 0)), pkt.get("hmac", ""))
                    if not ok:
                        await websocket.send(json.dumps({"type": "AUTH_REJECTED", "error": "Invalid pairing PIN"}))
                        return
                    if not self.auto_approve and sender_id not in self.approved_ids:
                        await websocket.send(json.dumps({"type": "PAIR_PENDING", "text": f"Approve {peer_name} on {self.device_name}"}))
                        ans = await asyncio.to_thread(input, f"[PAIRING] Allow '{peer_name}' ({sender_id}) to control this computer? [y/N]: ")
                        if ans.strip().lower() != "y":
                            await websocket.send(json.dumps({"type": "AUTH_REJECTED", "error": "Host denied pairing"}))
                            return
                    self.approved_ids.add(sender_id)
                    authenticated = True
                    bat, chg = self.get_battery()
                    await websocket.send(json.dumps({
                        "type": "AUTH_OK",
                        "senderId": self.device_id,
                        "senderName": self.device_name,
                        "senderCategory": self.category,
                        "batteryPercent": bat,
                        "isCharging": chg,
                    }))
                    print(f"[AUTH] Controller connected: {peer_name}")
                elif ptype == "PING":
                    bat, chg = self.get_battery()
                    pong = {"type": "PONG", "timestamp": pkt.get("timestamp", 0), "batteryPercent": bat, "isCharging": chg}
                    await websocket.send(json.dumps(encrypt_packet(pong, self.pin) if authenticated else pong))
                elif ptype == "DISCONNECT":
                    print(f"[DISCONNECT] {peer_name}")
                    return
                elif authenticated and self.on_input:
                    self.on_input(pkt, peer_name)
        except websockets.exceptions.ConnectionClosed:
            pass

    async def udp_discovery_task(self):
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        sock.bind(("0.0.0.0", 47890))
        sock.setblocking(False)
        loop = asyncio.get_running_loop()
        while True:
            try:
                data, addr = await loop.sock_recvfrom(sock, 2048)
                msg = data.decode("utf-8", errors="ignore").strip()
                if msg.startswith("JEEL_DISCOVER"):
                    bat, _ = self.get_battery()
                    bat_str = str(bat) if bat is not None else ""
                    reply = f"JEEL_ANNOUNCE|{self.device_id}|{self.device_name}|{self.category}|{get_lan_ip()}|{self.ws_port}|{self.http_port}|1|{bat_str}"
                    await loop.sock_sendto(sock, reply.encode("utf-8"), addr)
            except Exception:
                await asyncio.sleep(0.1)

    async def http_web_controller_task(self):
        async def handle_http(reader: asyncio.StreamReader, writer: asyncio.StreamWriter):
            try:
                req_line = await reader.readline()
                while True:
                    hdr = await reader.readline()
                    if not hdr or hdr == b"\r\n":
                        break
                parts = req_line.decode("ascii", errors="ignore").split()
                path = parts[1].split("?")[0] if len(parts) > 1 else "/"
                rel = "index.html" if path in ("/", "/index.html") else path.lstrip("/")
                target = (self.web_root / rel).resolve()
                if target.is_file() and str(target).startswith(str(self.web_root.resolve())):
                    body = target.read_bytes()
                    mime = mimetypes.guess_type(str(target))[0] or "application/octet-stream"
                    writer.write(f"HTTP/1.1 200 OK\r\nContent-Type: {mime}; charset=utf-8\r\nContent-Length: {len(body)}\r\nConnection: close\r\n\r\n".encode())
                    writer.write(body)
                else:
                    writer.write(b"HTTP/1.1 404 Not Found\r\nContent-Length: 9\r\nConnection: close\r\n\r\nNot Found")
                await writer.drain()
            finally:
                writer.close()

        server = await asyncio.start_server(handle_http, "0.0.0.0", self.http_port)
        async with server:
            await server.serve_forever()

    async def relay_client_task(self):
        if not self.relay_url or not self.relay_room:
            return
        while True:
            try:
                async with websockets.connect(self.relay_url) as ws:
                    await ws.send(json.dumps({"type": "RELAY_JOIN", "senderId": self.device_id, "senderName": self.device_name, "roomId": self.relay_room}))
                    print(f"[RELAY] Joined {self.relay_url} room '{self.relay_room}'")
                    async for raw in ws:
                        env = json.loads(raw)
                        pkt = decrypt_packet(env, self.pin) if env.get("type") == "ENCRYPTED" else env
                        if not pkt:
                            continue
                        if pkt.get("type") == "AUTH_HELLO":
                            ok = verify_auth_hmac(self.pin, pkt.get("nonce", ""), pkt.get("senderId", ""), int(pkt.get("timestamp", 0)), pkt.get("hmac", ""))
                            reply = {"type": "AUTH_OK", "senderId": self.device_id, "senderName": self.device_name, "roomId": self.relay_room} if ok else {"type": "AUTH_REJECTED", "error": "Invalid PIN", "roomId": self.relay_room}
                            await ws.send(json.dumps(reply))
                        elif pkt.get("type") == "PING":
                            bat, chg = self.get_battery()
                            pong = encrypt_packet({"type": "PONG", "timestamp": pkt.get("timestamp", 0), "batteryPercent": bat, "isCharging": chg, "roomId": self.relay_room}, self.pin)
                            await ws.send(json.dumps(pong))
                        elif self.on_input:
                            self.on_input(pkt, pkt.get("senderName", "Relay Controller"))
            except Exception as e:
                print(f"[RELAY] Reconnecting in 5s: {e}")
                await asyncio.sleep(5)

    def register_mdns(self):
        if not Zeroconf or not ServiceInfo:
            return None
        try:
            zc = Zeroconf()
            ip_bytes = socket.inet_aton(get_lan_ip())
            info = ServiceInfo(
                "_jeelctrl._tcp.local.",
                f"{self.device_name}._jeelctrl._tcp.local.",
                addresses=[ip_bytes],
                port=self.ws_port,
                properties={"id": self.device_id, "cat": self.category, "http": str(self.http_port), "enc": "1"},
            )
            zc.register_service(info)
            return (zc, info)
        except Exception:
            return None

    async def run(self):
        self.print_banner()
        mdns = self.register_mdns()
        ssl_ctx = None
        if self.tls_cert and self.tls_key:
            ssl_ctx = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
            ssl_ctx.load_cert_chain(self.tls_cert, self.tls_key)

        ws_server = await websockets.serve(self.handle_ws_connection, "0.0.0.0", self.ws_port, ssl=ssl_ctx)
        try:
            await asyncio.gather(
                ws_server.wait_closed(),
                self.udp_discovery_task(),
                self.http_web_controller_task(),
                self.relay_client_task(),
            )
        finally:
            if mdns:
                zc, info = mdns
                zc.unregister_service(info)
                zc.close()
