const http = require("http");
const { WebSocketServer, WebSocket } = require("ws");

const PORT = parseInt(process.env.PORT || "8443", 10);
const rooms = new Map(); // roomId -> Set<WebSocket>

const server = http.createServer((req, res) => {
  if (req.url === "/health") {
    res.writeHead(200, { "Content-Type": "application/json" });
    res.end(JSON.stringify({ status: "ok", service: "jeel-wireless-relay", rooms: rooms.size }));
    return;
  }
  res.writeHead(200, { "Content-Type": "text/plain" });
  res.end("JEEL WIRELESS PC Cross-Network Relay Server. Connect via WebSocket.");
});

const wss = new WebSocketServer({ server });

function leaveCurrentRoom(ws) {
  if (!ws.roomId) return;
  const set = rooms.get(ws.roomId);
  if (set) {
    set.delete(ws);
    if (set.size === 0) rooms.delete(ws.roomId);
  }
  ws.roomId = null;
}

wss.on("connection", (ws, req) => {
  ws.isAlive = true;
  ws.roomId = null;
  ws.senderId = null;

  ws.on("pong", () => { ws.isAlive = true; });

  ws.on("message", (data, isBinary) => {
    if (isBinary) return;
    let msg;
    try {
      msg = JSON.parse(data.toString("utf8"));
    } catch {
      return;
    }

    if (msg.type === "RELAY_JOIN" && typeof msg.roomId === "string" && msg.roomId.trim()) {
      leaveCurrentRoom(ws);
      const roomId = msg.roomId.trim();
      ws.roomId = roomId;
      ws.senderId = msg.senderId || "unknown";
      if (!rooms.has(roomId)) rooms.set(roomId, new Set());
      rooms.get(roomId).add(ws);
      return;
    }

    const roomId = (msg.roomId || ws.roomId || "").trim();
    const peers = rooms.get(roomId);
    if (!peers) return;

    const raw = data.toString("utf8");
    for (const peer of peers) {
      if (peer !== ws && peer.readyState === WebSocket.OPEN) {
        if (msg.targetId && peer.senderId && peer.senderId !== msg.targetId) continue;
        peer.send(raw);
      }
    }
  });

  ws.on("close", () => leaveCurrentRoom(ws));
  ws.on("error", () => leaveCurrentRoom(ws));
});

const heartbeat = setInterval(() => {
  for (const ws of wss.clients) {
    if (!ws.isAlive) {
      ws.terminate();
      continue;
    }
    ws.isAlive = false;
    ws.ping();
  }
}, 25000);

wss.on("close", () => clearInterval(heartbeat));

server.listen(PORT, "0.0.0.0", () => {
  console.log(`[JEEL Relay] Listening on 0.0.0.0:${PORT} (Terminate TLS via reverse proxy / Caddy / Nginx for wss://)`);
});
