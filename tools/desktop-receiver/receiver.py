#!/usr/bin/env python3
"""
LumaScan Zero-Dependency Desktop Receiver & QR Pairing Tool.

Supports both HTTP POST (/scan) and RFC-6455 WebSocket (/ws) on the same port
using only the Python 3 standard library, and prints a scannable pairing QR
code directly in the terminal.

Usage:
  python3 tools/desktop-receiver/receiver.py
  python3 tools/desktop-receiver/receiver.py --port 8080 --ws
"""

from __future__ import annotations

import argparse
import base64
import datetime
import hashlib
import http.server
import json
import socket
import socketserver
import struct
from typing import List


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
    # Versions 1..6 ECC Level L all have 1 or 2 blocks:
    # V1..V4: 1 block; V5: 1 block (108 data, 26 ecc); V6: 2 blocks (68 data + 18 ecc each)
    if version <= 5:
        return data + _rs_remainder(data, ecc_len)
    # Version 6 ECC-L: 2 blocks of 68 data codewords + 18 ECC codewords each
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

    # Timing patterns
    for i in range(8, size - 8):
        bit = (i % 2 == 0)
        set_func(6, i, bit)
        set_func(i, 6, bit)

    # Alignment patterns
    for r0 in align:
        for c0 in align:
            if is_function[r0][c0]:
                continue
            for dr in range(-2, 3):
                for dc in range(-2, 3):
                    dark = max(abs(dr), abs(dc)) != 1
                    set_func(r0 + dr, c0 + dc, dark)

    # Dark module + reserve format info
    set_func(size - 8, 8, True)
    for i in range(9):
        if not is_function[8][i]:
            is_function[8][i] = True
        if not is_function[i][8]:
            is_function[i][8] = True
    for i in range(size - 8, size):
        is_function[8][i] = True
        is_function[i][8] = True

    # Place data bits in zigzag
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

    # Pick lowest-penalty mask (0..7)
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
    # Bit 14 (MSB) at index 0 -> Bit 0 (LSB) at index 14
    for i in range(15):
        bit = bool((fmt >> (14 - i)) & 1)
        # Copy 1: wraps around top-left finder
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

        # Copy 2: bottom-left vertical + top-right horizontal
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
    # White paper background (light=█, dark=space) works great on dark terminals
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
# Dual HTTP POST (/scan) + RFC-6455 WebSocket (/ws) Receiver
# ---------------------------------------------------------------------------

_WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"


def log_scan_payload(transport: str, raw_body: str) -> None:
    ts = datetime.datetime.now().strftime("%H:%M:%S")
    try:
        data = json.loads(raw_body)
        code = data.get("code", "")
        fmt = data.get("format", "")
        latency = data.get("latencyMs", "?")
        print(f"[{ts}] [{transport}] {fmt:10s} | {code} ({latency} ms)", flush=True)
    except Exception:
        print(f"[{ts}] [{transport}] RAW: {raw_body}", flush=True)


class LumaScanHandler(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, format: str, *args) -> None:
        return  # Keep stdout clean for barcode logs

    def do_GET(self) -> None:
        if self.headers.get("Upgrade", "").lower() == "websocket":
            self._handle_websocket()
            return
        body = b'{"service":"LumaScan Receiver","status":"ready"}\n'
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_POST(self) -> None:
        length = int(self.headers.get("Content-Length", "0"))
        raw_bytes = self.rfile.read(length) if length > 0 else b""
        log_scan_payload("HTTP", raw_bytes.decode("utf-8", errors="replace"))
        ack = b'{"ok":true}\n'
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(ack)))
        self.end_headers()
        self.wfile.write(ack)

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

    print("\n=== LumaScan Desktop Test Receiver ===")
    print(f"Listening on http://{args.host}:{args.port} (HTTP POST /scan & WebSocket /ws)")
    print(f"Pairing URI: {pairing_uri}\n")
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
