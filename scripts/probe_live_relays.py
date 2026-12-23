#!/usr/bin/env python3
"""Probe: do the default relays forward RidePlan live-position events? (#856)

Run:  python -I scripts/probe_live_relays.py [wss://relay ...]

Standard library only. For each relay it opens two connections, subscribes on one with the filter
shape the app sends (kinds 24711/24712/24713 and "#t" with the previous, current and next 10-minute
window topics), publishes from the other an event built like a position (kind 24711, one
["t", topic] tag, throwaway key, created_at = now, NIP-44-sized random content) and reports:
connect, REQ answer, publish OK, event received on the subscriber, latency.
Nothing real is sent: no position, key or nickname; the topics are random.
"""
import base64, hashlib, json, os, socket, ssl, struct, sys, time
from urllib.parse import urlparse

DEFAULT_RELAYS = ["wss://relay.damus.io", "wss://nos.lol", "wss://relay.primal.net", "wss://offchain.pub"]
KIND_POSITION, KIND_PICTURE, KIND_RENEWED = 24711, 24712, 24713

P = 0xFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F
N = 0xFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141
G = (0x79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798,
     0x483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8)


def add(a, b):
    if a is None: return b
    if b is None: return a
    if a[0] == b[0] and (a[1] + b[1]) % P == 0: return None
    if a == b: lam = 3 * a[0] * a[0] * pow(2 * a[1], P - 2, P) % P
    else: lam = (b[1] - a[1]) * pow(b[0] - a[0], P - 2, P) % P
    x = (lam * lam - a[0] - b[0]) % P
    return x, (lam * (a[0] - x) - a[1]) % P


def mul(pt, k):
    r = None
    while k:
        if k & 1: r = add(r, pt)
        pt = add(pt, pt)
        k >>= 1
    return r


def tagged(tag, *parts):
    t = hashlib.sha256(tag.encode()).digest()
    return hashlib.sha256(t + t + b"".join(parts)).digest()


def schnorr_sign(msg, seckey):
    d = int.from_bytes(seckey, "big")
    pt = mul(G, d)
    if pt[1] % 2: d = N - d
    px = pt[0].to_bytes(32, "big")
    k = int.from_bytes(tagged("BIP0340/nonce", d.to_bytes(32, "big"), px, msg), "big") % N
    r = mul(G, k)
    if r[1] % 2: k = N - k
    rx = r[0].to_bytes(32, "big")
    e = int.from_bytes(tagged("BIP0340/challenge", rx, px, msg), "big") % N
    return rx + ((k + e * d) % N).to_bytes(32, "big"), px


class WS:
    """Minimal RFC 6455 client: text frames only."""
    def __init__(self, url, timeout=10):
        u = urlparse(url)
        raw = socket.create_connection((u.hostname, u.port or 443), timeout=timeout)
        self.s = ssl.create_default_context().wrap_socket(raw, server_hostname=u.hostname)
        key = base64.b64encode(os.urandom(16)).decode()
        path = (u.path or "/") + (("?" + u.query) if u.query else "")
        self.s.sendall((f"GET {path} HTTP/1.1\r\nHost: {u.hostname}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
                        f"Sec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\n\r\n").encode())
        head = b""
        while b"\r\n\r\n" not in head:
            c = self.s.recv(1)
            if not c: raise IOError("closed during handshake")
            head += c
        if b" 101 " not in head.split(b"\r\n")[0]:
            raise IOError(head.split(b"\r\n")[0].decode(errors="replace"))
        self.buf = b""

    def send(self, text):
        data = text.encode(); n = len(data)
        hdr = bytes([0x81])
        if n < 126: hdr += bytes([0x80 | n])
        elif n < 65536: hdr += bytes([0x80 | 126]) + struct.pack(">H", n)
        else: hdr += bytes([0x80 | 127]) + struct.pack(">Q", n)
        mask = os.urandom(4)
        self.s.sendall(hdr + mask + bytes(b ^ mask[i % 4] for i, b in enumerate(data)))

    def _read(self, n):
        while len(self.buf) < n:
            c = self.s.recv(65536)
            if not c: raise IOError("closed")
            self.buf += c
        out, self.buf = self.buf[:n], self.buf[n:]
        return out

    def recv(self, timeout):
        """Next text message, or None on timeout."""
        self.s.settimeout(timeout)
        try:
            while True:
                b1, b2 = self._read(2)
                op, n = b1 & 0x0F, b2 & 0x7F
                if n == 126: n = struct.unpack(">H", self._read(2))[0]
                elif n == 127: n = struct.unpack(">Q", self._read(8))[0]
                payload = self._read(n)
                if op == 0x9: self.s.sendall(bytes([0x8A, 0x80 | len(payload)]) + b"\0\0\0\0" + payload)
                elif op == 0x8: raise IOError("relay closed the socket")
                elif op in (0x1, 0x0): return payload.decode(errors="replace")
        except (socket.timeout, ssl.SSLError):
            return None

    def close(self):
        try: self.s.close()
        except Exception: pass


def topic():  # the app derives it by HMAC; a relay only sees an opaque 32-hex string
    return hashlib.sha256(os.urandom(16)).hexdigest()[:32]


def build_event(topic_hex):
    sec = os.urandom(32)
    now = int(time.time())
    content = base64.b64encode(b"\x02" + os.urandom(180)).decode()
    tags = [["t", topic_hex]]
    pub = schnorr_sign(b"\0" * 32, sec)[1].hex()
    ser = json.dumps([0, pub, now, KIND_POSITION, tags, content], separators=(",", ":"), ensure_ascii=False)
    eid = hashlib.sha256(ser.encode()).digest()
    return {"id": eid.hex(), "pubkey": pub, "created_at": now, "kind": KIND_POSITION, "tags": tags,
            "content": content, "sig": schnorr_sign(eid, sec)[0].hex()}


def probe(url):
    r = {"connect": False, "req": None, "publish": None, "received": False, "latency_ms": None, "notes": []}
    topics = [topic(), topic(), topic()]
    ev = build_event(topics[0])
    pub = sub = None
    try:
        t0 = time.time()
        sub = WS(url); pub = WS(url)
        r["connect"] = True
        r["connect_ms"] = int((time.time() - t0) * 1000)
        sub.send(json.dumps(["REQ", "probe1", {"kinds": [KIND_POSITION, KIND_PICTURE, KIND_RENEWED], "#t": topics}]))
        end = time.time() + 6
        while time.time() < end and r["req"] is None:
            m = sub.recv(1)
            if m is None: continue
            a = json.loads(m)
            if a[0] in ("EOSE", "CLOSED", "NOTICE"):
                r["req"] = a[0] + ("" if a[0] == "EOSE" else ": " + str(a[-1])[:120])
        r["req"] = r["req"] or "no answer in 6 s"
        sent = time.time()
        pub.send(json.dumps(["EVENT", ev]))
        end = time.time() + 12
        while time.time() < end and (r["publish"] is None or not r["received"]):
            for ws, name in ((pub, "pub"), (sub, "sub")):
                m = ws.recv(0.3)
                if m is None: continue
                a = json.loads(m)
                if a[0] == "OK" and a[1] == ev["id"]:
                    r["publish"] = ("accepted" if a[2] else "REJECTED") + (": " + str(a[3])[:120] if len(a) > 3 and a[3] else "")
                elif a[0] == "NOTICE":
                    r["notes"].append(f"notice({name}): " + str(a[1])[:120])
                elif a[0] == "CLOSED":
                    r["notes"].append(f"closed({name}): " + str(a[-1])[:120])
                elif a[0] == "EVENT" and a[2].get("id") == ev["id"]:
                    r["received"] = True
                    r["latency_ms"] = int((time.time() - sent) * 1000)
        r["publish"] = r["publish"] or "no OK in 12 s"
    except Exception as e:
        r["notes"].append(f"{type(e).__name__}: {e}")
    finally:
        for c in (pub, sub):
            if c: c.close()
    return r


if __name__ == "__main__":
    bad = 0
    for url in sys.argv[1:] or DEFAULT_RELAYS:
        res = probe(url)
        ok = res["connect"] and res["received"]
        bad += not ok
        print(("OK   " if ok else "FAIL ") + url)
        for k in ("connect", "connect_ms", "req", "publish", "received", "latency_ms"):
            print(f"       {k}: {res.get(k)}")
        for n in res["notes"]: print("       note:", n)
    sys.exit(1 if bad else 0)
