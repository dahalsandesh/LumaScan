#!/usr/bin/env python3
"""
LumaScan Zero-Dependency Desktop Receiver, Live Web POS View & QR Pairing Tool.

Supports:
- HTTP POST (/scan) & RFC-6455 WebSocket (/ws) from LumaScan Android phones
- Live auto-updating Web Dashboard on GET / (http://localhost:8080) via SSE (/events)
- Mapped item metadata (itemName, categoryOrSku, unitOrPrice), item tallies & CSV download (/api/export.csv)
- Terminal pairing QR encoder & stdout scan log using only Python 3 stdlib

Usage:
  python3 tools/desktop-receiver/receiver.py
  python3 tools/desktop-receiver/receiver.py --port 8080 --ws
"""

from __future__ import annotations

import argparse
import base64
import csv
import datetime
import hashlib
import http.server
import io
import json
import queue
import socket
import socketserver
import struct
import threading
import time
from typing import Any, Dict, List


# ---------------------------------------------------------------------------
# Minimal ISO/IEC 18004 Byte-Mode QR Encoder (Versions 1..6, ECC Level L)
# ---------------------------------------------------------------------------

_VERSION_PARAMS = {
    # version: (total_codewords, ecc_codewords, byte_capacity_L, alignment_coords)
    1: (26, 7, 17, []),
    2: (44, 10, 32, [6, 18]),
    3: (70, 15, 53, [6, 22]),
    4: (100, 20, 78, [6, 26]),
    5: (134, 26, 106, [6, 30]),
    6: (172, 36, 134, [6, 34]),
}

_FORMAT_BITS_L = {
    0: 0b111011111000100,
    1: 0b111001011110011,
    2: 0b111110110101010,
    3: 0b111100010011101,
    4: 0b110011000101111,
    5: 0b110001100011000,
    6: 0b110110001000001,
    7: 0b110100101110110,
}


def _gf_mul(a: int, b: int) -> int:
    res = 0
    for _ in range(8):
        if b & 1:
            res ^= a
        hi = a & 0x80
        a = (a << 1) & 0xFF
        if hi:
            a ^= 0x1D
        b >>= 1
    return res


def _rs_generator(degree: int) -> List[int]:
    poly = [1]
    root = 1
    for _ in range(degree):
        next_poly = [0] * (len(poly) + 1)
        for idx, coeff in enumerate(poly):
            next_poly[idx] ^= coeff
            next_poly[idx + 1] ^= _gf_mul(coeff, root)
        poly = next_poly
        root = _gf_mul(root, 2)
    return poly


def _rs_remainder(data: List[int], ecc_len: int) -> List[int]:
    gen = _rs_generator(ecc_len)
    rem = list(data) + [0] * ecc_len
    for i in range(len(data)):
        factor = rem[i]
        if factor != 0:
            for j in range(len(gen)):
                rem[i + j] ^= _gf_mul(gen[j], factor)
    return rem[len(data):]


def _interleave_ecc(data: List[int], version: int, ecc_len: int) -> List[int]:
    if version <= 5:
        return data + _rs_remainder(data, ecc_len)
    b1 = data[:68]
    b2 = data[68:]
    e1 = _rs_remainder(b1, 18)
    e2 = _rs_remainder(b2, 18)
    out: List[int] = []
    for i in range(68):
        out.append(b1[i])
        out.append(b2[i])
    for i in range(18):
        out.append(e1[i])
        out.append(e2[i])
    return out


def encode_qr_matrix(text: str) -> List[List[bool]]:
    raw = text.encode("utf-8")
    version = None
    for v, (_, _, cap, _) in _VERSION_PARAMS.items():
        if len(raw) <= cap:
            version = v
            break
    if version is None:
        raise ValueError("Payload too long for terminal pairing QR (>134 bytes)")

    total_cw, ecc_cw, _, align = _VERSION_PARAMS[version]
    data_cw = total_cw - ecc_cw

    bits: List[int] = []

    def push_bits(val: int, count: int) -> None:
        for shift in range(count - 1, -1, -1):
            bits.append((val >> shift) & 1)

    push_bits(0b0100, 4)  # Byte mode
    push_bits(len(raw), 8)
    for b in raw:
        push_bits(b, 8)
    push_bits(0, min(4, data_cw * 8 - len(bits)))
    while len(bits) % 8 != 0:
        bits.append(0)

    codewords: List[int] = []
    for i in range(0, len(bits), 8):
        byte_val = 0
        for j in range(8):
            byte_val = (byte_val << 1) | bits[i + j]
        codewords.append(byte_val)

    pad_bytes = (0xEC, 0x11)
    pad_idx = 0
    while len(codewords) < data_cw:
        codewords.append(pad_bytes[pad_idx % 2])
        pad_idx += 1

    all_cw = _interleave_ecc(codewords, version, ecc_cw)

    size = 17 + 4 * version
    modules = [[False] * size for _ in range(size)]
    is_function = [[False] * size for _ in range(size)]

    def set_func(r: int, c: int, val: bool) -> None:
        modules[r][c] = val
        is_function[r][c] = True

    def draw_finder(top: int, left: int) -> None:
        for dr in range(-1, 8):
            for dc in range(-1, 8):
                r, c = top + dr, left + dc
                if 0 <= r < size and 0 <= c < size:
                    in_outer = 0 <= dr <= 6 and 0 <= dc <= 6
                    on_border = dr in (0, 6) or dc in (0, 6)
                    in_core = 2 <= dr <= 4 and 2 <= dc <= 4
                    set_func(r, c, in_outer and (on_border or in_core))

    draw_finder(0, 0)
    draw_finder(0, size - 7)
    draw_finder(size - 7, 0)

    for i in range(8, size - 8):
        bit = (i % 2 == 0)
        set_func(6, i, bit)
        set_func(i, 6, bit)

    for r0 in align:
        for c0 in align:
            if is_function[r0][c0]:
                continue
            for dr in range(-2, 3):
                for dc in range(-2, 3):
                    dark = max(abs(dr), abs(dc)) != 1
                    set_func(r0 + dr, c0 + dc, dark)

    set_func(size - 8, 8, True)
    for i in range(9):
        if not is_function[8][i]:
            is_function[8][i] = True
        if not is_function[i][8]:
            is_function[i][8] = True
    for i in range(size - 8, size):
        is_function[8][i] = True
        is_function[i][8] = True

    bit_stream: List[int] = []
    for cw in all_cw:
        for shift in range(7, -1, -1):
            bit_stream.append((cw >> shift) & 1)

    bit_idx = 0
    upward = True
    col = size - 1
    while col > 0:
        if col == 6:
            col -= 1
        rows = range(size - 1, -1, -1) if upward else range(size)
        for r in rows:
            for dc in (0, -1):
                c = col + dc
                if not is_function[r][c]:
                    val = bool(bit_stream[bit_idx]) if bit_idx < len(bit_stream) else False
                    modules[r][c] = val
                    bit_idx += 1
        col -= 2
        upward = not upward

    best_matrix = modules
    best_score = 10**9
    for mask_id in range(8):
        cand = [row[:] for row in modules]
        for r in range(size):
            for c in range(size):
                if is_function[r][c]:
                    continue
                invert = (
                    (mask_id == 0 and (r + c) % 2 == 0)
                    or (mask_id == 1 and r % 2 == 0)
                    or (mask_id == 2 and c % 3 == 0)
                    or (mask_id == 3 and (r + c) % 3 == 0)
                    or (mask_id == 4 and (r // 2 + c // 3) % 2 == 0)
                    or (mask_id == 5 and ((r * c) % 2 + (r * c) % 3) == 0)
                    or (mask_id == 6 and (((r * c) % 2 + (r * c) % 3) % 2) == 0)
                    or (mask_id == 7 and (((r + c) % 2 + (r * c) % 3) % 2) == 0)
                )
                if invert:
                    cand[r][c] = not cand[r][c]
        _apply_format_bits(cand, mask_id, size)
        score = _penalty_score(cand, size)
        if score < best_score:
            best_score = score
            best_matrix = cand

    return best_matrix


def _apply_format_bits(mat: List[List[bool]], mask_id: int, size: int) -> None:
    fmt = _FORMAT_BITS_L[mask_id]
    for i in range(15):
        bit = bool((fmt >> (14 - i)) & 1)
        if i < 6:
            mat[8][i] = bit
        elif i == 6:
            mat[8][7] = bit
        elif i == 7:
            mat[8][8] = bit
        elif i == 8:
            mat[7][8] = bit
        else:
            mat[14 - i][8] = bit

        if i < 7:
            mat[size - 1 - i][8] = bit
        else:
            mat[8][size - 15 + i] = bit


def _penalty_score(mat: List[List[bool]], size: int) -> int:
    score = 0
    for r in range(size):
        run = 1
        for c in range(1, size):
            if mat[r][c] == mat[r][c - 1]:
                run += 1
            else:
                if run >= 5:
                    score += run - 2
                run = 1
        if run >= 5:
            score += run - 2
    for c in range(size):
        run = 1
        for r in range(1, size):
            if mat[r][c] == mat[r - 1][c]:
                run += 1
            else:
                if run >= 5:
                    score += run - 2
                run = 1
        if run >= 5:
            score += run - 2
    return score


def render_terminal_qr(matrix: List[List[bool]], quiet: int = 2) -> str:
    n = len(matrix)
    padded = [[False] * (n + 2 * quiet) for _ in range(n + 2 * quiet)]
    for r in range(n):
        for c in range(n):
            padded[r + quiet][c + quiet] = matrix[r][c]

    h = len(padded)
    lines: List[str] = []
    for r in range(0, h, 2):
        row_chars: List[str] = []
        for c in range(h):
            top_dark = padded[r][c]
            bot_dark = padded[r + 1][c] if r + 1 < h else False
            if not top_dark and not bot_dark:
                row_chars.append("█")
            elif top_dark and bot_dark:
                row_chars.append(" ")
            elif top_dark and not bot_dark:
                row_chars.append("▄")
            else:
                row_chars.append("▀")
        lines.append("".join(row_chars))
    return "\n".join(lines)


# ---------------------------------------------------------------------------
# Thread-safe Live Scan Store + SSE Broadcaster + Embedded Dashboard HTML
# ---------------------------------------------------------------------------


class LiveScanStore:
    def __init__(self, max_events: int = 500) -> None:
        self._lock = threading.Lock()
        self._events: List[Dict[str, Any]] = []
        self._subscribers: List[queue.Queue[str]] = []
        self._max_events = max_events
        self.pairing_uri: str = ""

    def record(self, transport: str, data: Dict[str, Any]) -> Dict[str, Any]:
        ts_str = datetime.datetime.now().strftime("%H:%M:%S")
        entry = {
            "id": f"{time.time_ns()}",
            "receivedAt": ts_str,
            "transport": transport,
            "code": str(data.get("code", "")),
            "format": str(data.get("format", "BARCODE")),
            "latencyMs": int(data.get("latencyMs", 0) or 0),
            "timestamp": int(data.get("timestamp", int(time.time() * 1000)) or 0),
            "itemName": str(data.get("itemName", "") or ""),
            "categoryOrSku": str(data.get("categoryOrSku", "") or ""),
            "unitOrPrice": str(data.get("unitOrPrice", "") or ""),
        }
        with self._lock:
            self._events.insert(0, entry)
            if len(self._events) > self._max_events:
                del self._events[self._max_events :]
            snapshot = self._snapshot_locked()
            dead: List[queue.Queue[str]] = []
            payload = json.dumps({"type": "update", "latest": entry, **snapshot})
            for sub in self._subscribers:
                try:
                    sub.put_nowait(payload)
                except queue.Full:
                    dead.append(sub)
            for sub in dead:
                if sub in self._subscribers:
                    self._subscribers.remove(sub)
        return entry

    def clear(self) -> Dict[str, Any]:
        with self._lock:
            self._events.clear()
            snapshot = self._snapshot_locked()
            payload = json.dumps({"type": "clear", **snapshot})
            for sub in list(self._subscribers):
                try:
                    sub.put_nowait(payload)
                except queue.Full:
                    self._subscribers.remove(sub)
            return snapshot

    def snapshot(self) -> Dict[str, Any]:
        with self._lock:
            return self._snapshot_locked()

    def export_csv(self) -> str:
        with self._lock:
            tallies = self._build_tallies_locked()
        buf = io.StringIO()
        writer = csv.writer(buf)
        writer.writerow(
            [
                "barcode",
                "format",
                "item_name",
                "category_or_sku",
                "unit_or_price",
                "quantity",
                "last_received",
            ]
        )
        for item in tallies:
            writer.writerow(
                [
                    item["code"],
                    item["format"],
                    item["itemName"],
                    item["categoryOrSku"],
                    item["unitOrPrice"],
                    item["quantity"],
                    item["lastReceivedAt"],
                ]
            )
        return buf.getvalue()

    def subscribe(self) -> queue.Queue[str]:
        q: queue.Queue[str] = queue.Queue(maxsize=64)
        with self._lock:
            self._subscribers.append(q)
        return q

    def unsubscribe(self, q: queue.Queue[str]) -> None:
        with self._lock:
            if q in self._subscribers:
                self._subscribers.remove(q)

    def _snapshot_locked(self) -> Dict[str, Any]:
        return {
            "pairingUri": self.pairing_uri,
            "totalScans": len(self._events),
            "scans": list(self._events[:120]),
            "tallies": self._build_tallies_locked(),
        }

    def _build_tallies_locked(self) -> List[Dict[str, Any]]:
        grouped: Dict[str, Dict[str, Any]] = {}
        for ev in self._events:
            key = f"{ev['code']}||{ev['format']}"
            existing = grouped.get(key)
            if existing is None:
                grouped[key] = {
                    "code": ev["code"],
                    "format": ev["format"],
                    "itemName": ev["itemName"],
                    "categoryOrSku": ev["categoryOrSku"],
                    "unitOrPrice": ev["unitOrPrice"],
                    "quantity": 1,
                    "lastReceivedAt": ev["receivedAt"],
                }
            else:
                existing["quantity"] += 1
                if not existing["itemName"] and ev["itemName"]:
                    existing["itemName"] = ev["itemName"]
                    existing["categoryOrSku"] = ev["categoryOrSku"]
                    existing["unitOrPrice"] = ev["unitOrPrice"]
        return list(grouped.values())


_STORE = LiveScanStore()

_DASHBOARD_HTML = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1" />
<title>LumaScan Live POS Receiver</title>
<style>
  :root {
    --bg: #0f1115; --card: #161b22; --panel: #1c222d; --border: #2a3342;
    --text: #eef2f7; --muted: #9aa5b5; --emerald: #10b981; --emerald-dim: rgba(16,185,129,.15);
    --cyan: #38bdf8; --danger: #ef4444;
  }
  * { box-sizing: border-box; }
  body { margin: 0; font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif; background: var(--bg); color: var(--text); }
  .wrap { max-width: 1120px; margin: 0 auto; padding: 20px 16px 40px; }
  .header { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 12px; margin-bottom: 18px; }
  .brand { display: flex; align-items: center; gap: 10px; }
  .dot { width: 10px; height: 10px; border-radius: 50%; background: var(--emerald); box-shadow: 0 0 10px var(--emerald); }
  .dot.offline { background: var(--danger); box-shadow: none; }
  h1 { margin: 0; font-size: 20px; font-weight: 700; letter-spacing: -0.02em; }
  .sub { font-size: 12px; color: var(--muted); font-family: ui-monospace, SFMono-Regular, monospace; }
  .actions { display: flex; flex-wrap: wrap; gap: 8px; }
  button, a.btn {
    border: 1px solid var(--border); background: var(--panel); color: var(--text);
    padding: 8px 13px; border-radius: 10px; font-size: 13px; font-weight: 600; cursor: pointer; text-decoration: none;
  }
  button.primary, a.btn.primary { background: var(--emerald); border-color: var(--emerald); color: #09110d; }
  button.active { background: var(--emerald-dim); border-color: var(--emerald); color: var(--emerald); }
  button.danger { color: #fca5a5; }
  .hero {
    background: var(--card); border: 1px solid var(--border); border-radius: 16px;
    padding: 16px 18px; margin-bottom: 16px; display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: 12px;
    transition: border-color .2s ease;
  }
  .hero.flash { border-color: var(--emerald); box-shadow: 0 0 0 2px var(--emerald-dim); }
  .hero-code { font-family: ui-monospace, SFMono-Regular, monospace; font-size: 24px; font-weight: 700; letter-spacing: .03em; }
  .hero-name { color: var(--emerald); font-size: 16px; font-weight: 600; margin-bottom: 4px; }
  .stats { display: flex; gap: 16px; }
  .stat { background: var(--panel); border: 1px solid var(--border); border-radius: 12px; padding: 10px 14px; min-width: 96px; }
  .stat-val { font-size: 20px; font-weight: 700; font-family: ui-monospace, monospace; }
  .stat-lbl { font-size: 11px; color: var(--muted); text-transform: uppercase; }
  .grid { display: grid; grid-template-columns: 1.2fr 1fr; gap: 14px; }
  @media (max-width: 860px) { .grid { grid-template-columns: 1fr; } }
  .card { background: var(--card); border: 1px solid var(--border); border-radius: 14px; overflow: hidden; }
  .card-head { padding: 12px 14px; border-bottom: 1px solid var(--border); font-size: 13px; font-weight: 700; display: flex; justify-content: space-between; color: var(--muted); }
  table { width: 100%; border-collapse: collapse; font-size: 13px; }
  th, td { text-align: left; padding: 9px 12px; border-bottom: 1px solid rgba(42,51,66,.55); vertical-align: middle; }
  th { color: var(--muted); font-size: 11px; text-transform: uppercase; font-weight: 600; background: rgba(255,255,255,.02); }
  .mono { font-family: ui-monospace, SFMono-Regular, monospace; }
  .badge { background: var(--emerald-dim); color: var(--emerald); font-family: ui-monospace, monospace; font-size: 11px; padding: 2px 6px; border-radius: 6px; }
  .empty { padding: 36px 16px; text-align: center; color: var(--muted); font-size: 13px; }
  .copy-btn { padding: 4px 8px; font-size: 11px; border-radius: 7px; }
</style>
</head>
<body>
<div class="wrap">
  <div class="header">
    <div>
      <div class="brand">
        <span id="connDot" class="dot"></span>
        <h1>LumaScan Live POS Receiver</h1>
      </div>
      <div id="pairUri" class="sub">Connecting...</div>
    </div>
    <div class="actions">
      <button id="beepBtn" onclick="toggleBeep()">Audio Beep: OFF</button>
      <button onclick="copyLatest()">Copy Latest</button>
      <a class="btn primary" href="/api/export.csv">Download CSV</a>
      <button class="danger" onclick="clearScans()">Clear</button>
    </div>
  </div>

  <div id="hero" class="hero">
    <div>
      <div id="heroName" class="hero-name">Waiting for next scan...</div>
      <div id="heroCode" class="hero-code">—</div>
      <div id="heroMeta" class="sub">Point LumaScan at any item or barcode on the same Wi-Fi</div>
    </div>
    <div class="stats">
      <div class="stat"><div id="totalCount" class="stat-val">0</div><div class="stat-lbl">Scans</div></div>
      <div class="stat"><div id="uniqueCount" class="stat-val">0</div><div class="stat-lbl">Unique SKUs</div></div>
    </div>
  </div>

  <div class="grid">
    <div class="card">
      <div class="card-head"><span>ITEM TALLY (STOCK / CHECKOUT)</span><span id="tallySub">0 items</span></div>
      <div id="tallyWrap"></div>
    </div>
    <div class="card">
      <div class="card-head"><span>LIVE SCAN STREAM</span><span id="streamSub">Real-time</span></div>
      <div id="streamWrap"></div>
    </div>
  </div>
</div>
<script>
let state = { scans: [], tallies: [], totalScans: 0, pairingUri: '' };
let beepEnabled = false;
let audioCtx = null;

function esc(s) {
  return String(s || '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
}

function playBeep() {
  if (!beepEnabled) return;
  try {
    audioCtx = audioCtx || new (window.AudioContext || window.webkitAudioContext)();
    const osc = audioCtx.createOscillator();
    const gain = audioCtx.createGain();
    osc.type = 'sine'; osc.frequency.value = 1760;
    gain.gain.value = 0.08;
    osc.connect(gain); gain.connect(audioCtx.destination);
    osc.start(); osc.stop(audioCtx.currentTime + 0.08);
  } catch (_) {}
}

function toggleBeep() {
  beepEnabled = !beepEnabled;
  const btn = document.getElementById('beepBtn');
  btn.textContent = 'Audio Beep: ' + (beepEnabled ? 'ON' : 'OFF');
  btn.classList.toggle('active', beepEnabled);
}

function copyText(txt) {
  if (!txt) return;
  navigator.clipboard?.writeText(txt).catch(() => {});
}

function copyLatest() {
  if (state.scans.length > 0) copyText(state.scans[0].code);
}

async function clearScans() {
  await fetch('/api/clear', { method: 'POST' });
}

function render(flashNew) {
  document.getElementById('pairUri').textContent = state.pairingUri || window.location.origin;
  document.getElementById('totalCount').textContent = state.totalScans || 0;
  document.getElementById('uniqueCount').textContent = (state.tallies || []).length;
  document.getElementById('tallySub').textContent = (state.tallies || []).length + ' unique';

  const latest = state.scans && state.scans[0];
  if (latest) {
    document.getElementById('heroName').textContent = latest.itemName ? latest.itemName : 'Unmapped Barcode';
    document.getElementById('heroCode').textContent = latest.code;
    const parts = [latest.format, latest.categoryOrSku, latest.unitOrPrice, latest.latencyMs ? latest.latencyMs + 'ms' : '', latest.receivedAt].filter(Boolean);
    document.getElementById('heroMeta').textContent = parts.join(' · ');
    if (flashNew) {
      const hero = document.getElementById('hero');
      hero.classList.remove('flash');
      void hero.offsetWidth;
      hero.classList.add('flash');
      setTimeout(() => hero.classList.remove('flash'), 450);
    }
  } else {
    document.getElementById('heroName').textContent = 'Waiting for next scan...';
    document.getElementById('heroCode').textContent = '—';
    document.getElementById('heroMeta').textContent = 'Point LumaScan at any item or barcode on the same Wi-Fi';
  }

  const tallyWrap = document.getElementById('tallyWrap');
  if (!state.tallies || state.tallies.length === 0) {
    tallyWrap.innerHTML = '<div class="empty">No items scanned in this session yet.</div>';
  } else {
    tallyWrap.innerHTML = '<table><thead><tr><th>Item / Barcode</th><th>Format</th><th>Qty</th><th></th></tr></thead><tbody>' +
      state.tallies.map(t => {
        const sub = [t.categoryOrSku, t.unitOrPrice].filter(Boolean).join(' · ');
        return `<tr>
          <td>${t.itemName ? `<div><strong>${esc(t.itemName)}</strong></div>` : ''}<div class="mono">${esc(t.code)}</div>${sub ? `<div class="sub">${esc(sub)}</div>` : ''}</td>
          <td><span class="badge">${esc(t.format)}</span></td>
          <td class="mono"><strong>&times;${t.quantity}</strong></td>
          <td><button class="copy-btn" data-code="${esc(t.code)}" onclick="copyText(this.dataset.code)">Copy</button></td>
        </tr>`;
      }).join('') + '</tbody></table>';
  }

  const streamWrap = document.getElementById('streamWrap');
  if (!state.scans || state.scans.length === 0) {
    streamWrap.innerHTML = '<div class="empty">Live stream ready.</div>';
  } else {
    streamWrap.innerHTML = '<table><thead><tr><th>Time</th><th>Code</th><th>Info</th></tr></thead><tbody>' +
      state.scans.slice(0, 40).map(s => {
        const label = s.itemName || s.format;
        return `<tr>
          <td class="mono">${esc(s.receivedAt)}</td>
          <td class="mono">${esc(s.code)}</td>
          <td><div>${esc(label)}</div><div class="sub">${esc(s.format)}${s.latencyMs ? ' · ' + s.latencyMs + 'ms' : ''}</div></td>
        </tr>`;
      }).join('') + '</tbody></table>';
  }
}

async function fetchSnapshot() {
  const res = await fetch('/api/scans');
  state = await res.json();
  render(false);
}

function connectSse() {
  const dot = document.getElementById('connDot');
  const es = new EventSource('/events');
  es.onopen = () => { dot.classList.remove('offline'); };
  es.onmessage = ev => {
    try {
      const msg = JSON.parse(ev.data);
      state = msg;
      const isScan = msg.type === 'update';
      render(isScan);
      if (isScan) playBeep();
    } catch (_) {}
  };
  es.onerror = () => { dot.classList.add('offline'); };
}

fetchSnapshot().then(connectSse);
setInterval(fetchSnapshot, 4000);
</script>
</body>
</html>
"""


# ---------------------------------------------------------------------------
# Dual HTTP (/scan, Dashboard UI, SSE) + RFC-6455 WebSocket (/ws) Receiver
# ---------------------------------------------------------------------------

_WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"


def log_scan_payload(transport: str, raw_body: str) -> None:
    ts = datetime.datetime.now().strftime("%H:%M:%S")
    try:
        data = json.loads(raw_body)
        if not isinstance(data, dict):
            raise ValueError("Expected JSON object")
        entry = _STORE.record(transport, data)
        item_parts = [entry["itemName"], entry["categoryOrSku"], entry["unitOrPrice"]]
        item_desc = " · ".join(p for p in item_parts if p)
        suffix = f" | {item_desc}" if item_desc else ""
        print(
            f"[{ts}] [{transport}] {entry['format']:10s} | {entry['code']} ({entry['latencyMs']} ms){suffix}",
            flush=True,
        )
    except Exception:
        print(f"[{ts}] [{transport}] RAW: {raw_body}", flush=True)


class LumaScanHandler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, format: str, *args) -> None:
        return  # Keep stdout clean for barcode logs

    def _send_bytes(self, status: int, content_type: str, body: bytes, extra_headers: Dict[str, str] | None = None) -> None:
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        if extra_headers:
            for k, v in extra_headers.items():
                self.send_header(k, v)
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:
        if self.headers.get("Upgrade", "").lower() == "websocket":
            self._handle_websocket()
            return

        path = self.path.split("?", 1)[0]
        if path == "/health":
            self._send_bytes(200, "application/json; charset=utf-8", b'{"service":"LumaScan Receiver","status":"ready"}\n')
        elif path == "/api/scans":
            body = json.dumps(_STORE.snapshot()).encode("utf-8")
            self._send_bytes(200, "application/json; charset=utf-8", body)
        elif path == "/api/export.csv":
            csv_bytes = _STORE.export_csv().encode("utf-8")
            self._send_bytes(
                200,
                "text/csv; charset=utf-8",
                csv_bytes,
                extra_headers={"Content-Disposition": 'attachment; filename="lumascan-live-session.csv"'},
            )
        elif path == "/events":
            self._handle_sse()
        else:
            self._send_bytes(200, "text/html; charset=utf-8", _DASHBOARD_HTML.encode("utf-8"))

    def do_POST(self) -> None:
        path = self.path.split("?", 1)[0]
        length = int(self.headers.get("Content-Length", "0"))
        raw_bytes = self.rfile.read(length) if length > 0 else b""
        if path == "/api/clear":
            snap = _STORE.clear()
            self._send_bytes(200, "application/json; charset=utf-8", json.dumps(snap).encode("utf-8"))
            return

        log_scan_payload("HTTP", raw_bytes.decode("utf-8", errors="replace"))
        self._send_bytes(200, "application/json; charset=utf-8", b'{"ok":true}\n')

    def _handle_sse(self) -> None:
        self.send_response(200)
        self.send_header("Content-Type", "text/event-stream")
        self.send_header("Cache-Control", "no-cache")
        self.send_header("Connection", "keep-alive")
        self.end_headers()

        q = _STORE.subscribe()
        try:
            init_payload = json.dumps({"type": "snapshot", **_STORE.snapshot()})
            self.wfile.write(f"data: {init_payload}\n\n".encode("utf-8"))
            self.wfile.flush()
            while True:
                try:
                    msg = q.get(timeout=15)
                    self.wfile.write(f"data: {msg}\n\n".encode("utf-8"))
                    self.wfile.flush()
                except queue.Empty:
                    self.wfile.write(b": keepalive\n\n")
                    self.wfile.flush()
        except Exception:
            pass
        finally:
            _STORE.unsubscribe(q)

    def _handle_websocket(self) -> None:
        key = self.headers.get("Sec-WebSocket-Key", "")
        if not key:
            self.send_error(400, "Missing Sec-WebSocket-Key")
            return
        accept = base64.b64encode(
            hashlib.sha1((key + _WS_GUID).encode("ascii")).digest()
        ).decode("ascii")

        self.send_response(101, "Switching Protocols")
        self.send_header("Upgrade", "websocket")
        self.send_header("Connection", "Upgrade")
        self.send_header("Sec-WebSocket-Accept", accept)
        self.end_headers()
        print(f"[WS] Client connected from {self.client_address[0]}", flush=True)

        try:
            while True:
                hdr = self.rfile.read(2)
                if len(hdr) < 2:
                    break
                b1, b2 = hdr[0], hdr[1]
                opcode = b1 & 0x0F
                masked = bool(b2 & 0x80)
                length = b2 & 0x7F

                if length == 126:
                    length = struct.unpack("!H", self.rfile.read(2))[0]
                elif length == 127:
                    length = struct.unpack("!Q", self.rfile.read(8))[0]

                mask_key = self.rfile.read(4) if masked else b"\x00\x00\x00\x00"
                payload = bytearray(self.rfile.read(length))
                if masked:
                    for i in range(length):
                        payload[i] ^= mask_key[i % 4]

                if opcode == 0x8:  # Close
                    break
                elif opcode == 0x9:  # Ping -> Pong
                    self.wfile.write(bytes([0x8A, 0x00]))
                    self.wfile.flush()
                elif opcode == 0x1:  # Text frame
                    log_scan_payload("WS", payload.decode("utf-8", errors="replace"))
        except Exception:
            pass
        finally:
            print(f"[WS] Client disconnected ({self.client_address[0]})", flush=True)


class ThreadingHTTPServer(socketserver.ThreadingMixIn, http.server.HTTPServer):
    daemon_threads = True


def detect_lan_ip() -> str:
    try:
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.connect(("8.8.8.8", 80))
            return s.getsockname()[0]
    except Exception:
        return "127.0.0.1"


def main() -> None:
    parser = argparse.ArgumentParser(description="LumaScan Desktop Receiver & Pairing QR")
    parser.add_argument("--host", default="0.0.0.0", help="Bind address (default: 0.0.0.0)")
    parser.add_argument("--port", type=int, default=8080, help="Listen port (default: 8080)")
    parser.add_argument(
        "--ws",
        action="store_true",
        help="Generate ws:// pairing QR instead of http:// POST",
    )
    args = parser.parse_args()

    lan_ip = detect_lan_ip()
    endpoint = f"ws://{lan_ip}:{args.port}/ws" if args.ws else f"http://{lan_ip}:{args.port}/scan"
    pairing_uri = f"lumascan://pair?url={endpoint}"
    _STORE.pairing_uri = pairing_uri

    print("\n=== LumaScan Desktop Live POS Receiver ===")
    print(f"Web Dashboard : http://localhost:{args.port} (or http://{lan_ip}:{args.port})")
    print(f"Scan Endpoint : {endpoint}")
    print(f"Pairing URI   : {pairing_uri}\n")
    print(render_terminal_qr(encode_qr_matrix(pairing_uri)))
    print("\nOpen LumaScan -> Settings -> 'Scan Pairing QR' and point at the QR above.")
    print("Waiting for incoming scans (Ctrl+C to stop)...\n", flush=True)

    server = ThreadingHTTPServer((args.host, args.port), LumaScanHandler)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nReceiver stopped.")
        server.shutdown()


if __name__ == "__main__":
    main()
