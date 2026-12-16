(() => {
  const hostInput = document.getElementById("hostInput");
  const portInput = document.getElementById("portInput");
  const pinInput = document.getElementById("pinInput");
  const roomInput = document.getElementById("roomInput");
  const encryptToggle = document.getElementById("encryptToggle");
  const connectBtn = document.getElementById("connectBtn");
  const disconnectBtn = document.getElementById("disconnectBtn");
  const statusPill = document.getElementById("statusPill");
  const telemetryLine = document.getElementById("telemetryLine");
  const diagLog = document.getElementById("diagLog");
  const themeToggleBtn = document.getElementById("themeToggleBtn");

  hostInput.value = window.location.hostname || "127.0.0.1";

  let ws = null;
  let authenticated = false;
  let dragLock = false;
  let pingTimer = null;
  const senderId = "web-" + Math.random().toString(16).slice(2, 10);
  const activeMods = new Set();

  function log(dir, msg) {
    const line = `[${new Date().toLocaleTimeString()}] [${dir}] ${msg}\n`;
    diagLog.textContent = line + diagLog.textContent.slice(0, 8000);
  }

  function setStatus(label, online) {
    statusPill.textContent = label;
    statusPill.className = "pill " + (online ? "online" : "offline");
  }

  // Matches JeelCrypto.kt PBKDF2-HMAC-SHA256 + AES-GCM + HMAC-SHA256
  async function sha256Bytes(str) {
    const enc = new TextEncoder().encode(str);
    return new Uint8Array(await crypto.subtle.digest("SHA-256", enc));
  }

  async function computeAuthHmac(pin, nonce, id, ts) {
    const keyBytes = await sha256Bytes("jeel-auth:" + pin);
    const key = await crypto.subtle.importKey("raw", keyBytes, { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
    const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(`${nonce}|${id}|${ts}`));
    return btoa(String.fromCharCode(...new Uint8Array(sig)));
  }

  async function deriveAesKey(pin) {
    const baseKey = await crypto.subtle.importKey("raw", new TextEncoder().encode(pin), "PBKDF2", false, ["deriveKey"]);
    return crypto.subtle.deriveKey(
      { name: "PBKDF2", salt: new TextEncoder().encode("JEEL_WIRELESS_AES_V1"), iterations: 10000, hash: "SHA-256" },
      baseKey,
      { name: "AES-GCM", length: 256 },
      false,
      ["encrypt", "decrypt"]
    );
  }

  async function encryptPacket(packet, pin) {
    if (!pin || !encryptToggle.checked) return packet;
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const key = await deriveAesKey(pin);
    const plain = new TextEncoder().encode(JSON.stringify(packet));
    const cipherBuf = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, plain);
    return {
      type: "ENCRYPTED",
      senderId: packet.senderId,
      senderName: packet.senderName,
      senderCategory: "WEB_BROWSER",
      timestamp: packet.timestamp,
      encryptedData: btoa(String.fromCharCode(...new Uint8Array(cipherBuf))),
      iv: btoa(String.fromCharCode(...iv)),
      roomId: packet.roomId || ""
    };
  }

  async function decryptPacket(env, pin) {
    if (env.type !== "ENCRYPTED") return env;
    const key = await deriveAesKey(pin);
    const iv = Uint8Array.from(atob(env.iv), c => c.charCodeAt(0));
    const data = Uint8Array.from(atob(env.encryptedData), c => c.charCodeAt(0));
    const plainBuf = await crypto.subtle.decrypt({ name: "AES-GCM", iv }, key, data);
    return JSON.parse(new TextDecoder().decode(plainBuf));
  }

  async function sendPacket(pkt, forcePlain = false) {
    if (!ws || ws.readyState !== WebSocket.OPEN) return;
    const full = {
      senderId,
      senderName: "JEEL Web Controller",
      senderCategory: "WEB_BROWSER",
      timestamp: Date.now(),
      roomId: roomInput.value.trim(),
      ...pkt
    };
    const out = forcePlain ? full : await encryptPacket(full, pinInput.value.trim());
    ws.send(JSON.stringify(out));
  }

  connectBtn.addEventListener("click", () => {
    const host = hostInput.value.trim();
    const port = portInput.value.trim() || "47891";
    const pin = pinInput.value.trim();
    const room = roomInput.value.trim();
    if (!host || !pin) {
      alert("Enter Host/IP and Pairing PIN");
      return;
    }
    const url = (host.startsWith("ws://") || host.startsWith("wss://")) ? host : `ws://${host}:${port}`;
    log("SYS", `Connecting to ${url}`);
    ws = new WebSocket(url);

    ws.onopen = async () => {
      disconnectBtn.disabled = false;
      if (room) {
        await sendPacket({ type: "RELAY_JOIN", roomId: room }, true);
      }
      const nonce = Array.from(crypto.getRandomValues(new Uint8Array(16))).map(b => b.toString(16).padStart(2, "0")).join("");
      const ts = Date.now();
      const hmac = await computeAuthHmac(pin, nonce, senderId, ts);
      await sendPacket({ type: "AUTH_HELLO", nonce, timestamp: ts, hmac }, true);
      log("TX", "AUTH_HELLO sent");
    };

    ws.onmessage = async (ev) => {
      try {
        const raw = JSON.parse(ev.data);
        const pkt = raw.type === "ENCRYPTED" ? await decryptPacket(raw, pinInput.value.trim()) : raw;
        if (pkt.type === "PAIR_PENDING") {
          setStatus("APPROVAL PENDING", false);
          log("RX", pkt.text || "Waiting for host approval");
        } else if (pkt.type === "AUTH_OK") {
          authenticated = true;
          setStatus("LIVE", true);
          log("RX", "Authenticated successfully");
          pingTimer = setInterval(() => sendPacket({ type: "PING", timestamp: Date.now() }), 4000);
        } else if (pkt.type === "AUTH_REJECTED") {
          setStatus("REJECTED", false);
          log("ERR", pkt.error || "Rejected by host");
          ws.close();
        } else if (pkt.type === "PONG") {
          const rtt = Math.max(1, Date.now() - pkt.timestamp);
          const bat = pkt.batteryPercent != null ? `${pkt.batteryPercent}%` : "--%";
          telemetryLine.textContent = `Latency: ${rtt} ms | Target Battery: ${bat}`;
        }
      } catch (e) {
        log("ERR", "Packet parse/decrypt error: " + e.message);
      }
    };

    ws.onclose = () => {
      authenticated = false;
      clearInterval(pingTimer);
      setStatus("OFFLINE", false);
      disconnectBtn.disabled = true;
      log("SYS", "Disconnected");
    };
  });

  disconnectBtn.addEventListener("click", () => {
    if (ws) {
      sendPacket({ type: "DISCONNECT" }, true);
      ws.close();
    }
  });

  // Tabs
  document.querySelectorAll(".tab").forEach(btn => {
    btn.addEventListener("click", () => {
      document.querySelectorAll(".tab, .tab-panel").forEach(el => el.classList.remove("active"));
      btn.classList.add("active");
      document.getElementById("tab-" + btn.dataset.tab).classList.add("active");
    });
  });

  // Theme Toggle
  themeToggleBtn.addEventListener("click", () => {
    const html = document.documentElement;
    const next = html.getAttribute("data-theme") === "dark" ? "light" : "dark";
    html.setAttribute("data-theme", next);
    themeToggleBtn.textContent = next === "dark" ? "Light Mode" : "Dark Mode";
  });

  // Touchpad & Scroll
  const pad = document.getElementById("touchpadSurface");
  const sensSlider = document.getElementById("sensSlider");
  let lastPos = null;
  let moved = false;

  pad.addEventListener("pointerdown", (e) => {
    pad.setPointerCapture(e.pointerId);
    lastPos = { x: e.clientX, y: e.clientY };
    moved = false;
  });
  pad.addEventListener("pointermove", (e) => {
    if (!lastPos || !authenticated) return;
    const dx = (e.clientX - lastPos.x) * parseFloat(sensSlider.value);
    const dy = (e.clientY - lastPos.y) * parseFloat(sensSlider.value);
    if (Math.abs(dx) > 0.4 || Math.abs(dy) > 0.4) {
      moved = true;
      sendPacket({ type: dragLock ? "MOUSE_DRAG" : "MOUSE_MOVE", dx, dy });
    }
    lastPos = { x: e.clientX, y: e.clientY };
  });
  pad.addEventListener("pointerup", () => {
    if (!moved && authenticated) sendPacket({ type: "MOUSE_CLICK", button: "LEFT", keyAction: "TAP" });
    lastPos = null;
  });

  const scrollRail = document.getElementById("scrollRail");
  let lastScrollY = null;
  scrollRail.addEventListener("pointerdown", (e) => { lastScrollY = e.clientY; scrollRail.setPointerCapture(e.pointerId); });
  scrollRail.addEventListener("pointermove", (e) => {
    if (lastScrollY == null || !authenticated) return;
    const dy = (e.clientY - lastScrollY) * 0.3;
    lastScrollY = e.clientY;
    sendPacket({ type: "MOUSE_SCROLL", scrollX: 0, scrollY: dy });
  });
  scrollRail.addEventListener("pointerup", () => { lastScrollY = null; });

  document.getElementById("leftClickBtn").onclick = () => sendPacket({ type: "MOUSE_CLICK", button: "LEFT", keyAction: "TAP" });
  document.getElementById("midClickBtn").onclick = () => sendPacket({ type: "MOUSE_CLICK", button: "MIDDLE", keyAction: "TAP" });
  document.getElementById("rightClickBtn").onclick = () => sendPacket({ type: "MOUSE_CLICK", button: "RIGHT", keyAction: "TAP" });
  document.getElementById("dragLockBtn").onclick = (e) => {
    dragLock = !dragLock;
    e.target.textContent = "Drag Lock: " + (dragLock ? "ON" : "OFF");
  };

  // Keyboard & Text
  document.getElementById("sendTextBtn").onclick = () => {
    const val = document.getElementById("textInput").value;
    if (val) {
      sendPacket({ type: "TEXT_INPUT", text: val });
      document.getElementById("textInput").value = "";
    }
  };
  document.getElementById("pushClipBtn").onclick = () => {
    const val = document.getElementById("textInput").value;
    if (val) sendPacket({ type: "CLIPBOARD_SET", text: val });
  };
  document.querySelectorAll(".mod-key").forEach(btn => {
    btn.onclick = () => {
      const m = btn.dataset.mod;
      if (activeMods.has(m)) activeMods.delete(m); else activeMods.add(m);
      btn.classList.toggle("active");
    };
  });

  const keys = [
    "ESC","F1","F2","F3","F4","F5","F6","F7","F8","F9","F10","F11","F12",
    "1","2","3","4","5","6","7","8","9","0","BACKSPACE",
    "Q","W","E","R","T","Y","U","I","O","P","TAB",
    "A","S","D","F","G","H","J","K","L","ENTER",
    "Z","X","C","V","B","N","M","SPACE","UP","DOWN","LEFT","RIGHT","HOME","END","DELETE"
  ];
  const grid = document.getElementById("keyboardGrid");
  keys.forEach(k => {
    const b = document.createElement("button");
    b.type = "button";
    b.className = "key-btn";
    b.textContent = k;
    b.onclick = () => sendPacket({ type: "KEY_EVENT", keyCode: k, keyAction: "TAP", modifiers: Array.from(activeMods) });
    grid.appendChild(b);
  });

  // TV Remote
  document.querySelectorAll("[data-tv]").forEach(btn => {
    btn.onclick = () => sendPacket({ type: "TV_REMOTE", tvAction: btn.dataset.tv });
  });

  document.getElementById("clearLogBtn").onclick = () => { diagLog.textContent = ""; };
})();
