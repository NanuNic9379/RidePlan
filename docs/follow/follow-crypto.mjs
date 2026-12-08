// Follow a group ride from home (#453): the link, the topics and the decryption, with no DOM so
// the same module runs in the browser and in Node (test/follow-crypto.test.mjs).
// It mirrors the app's Kotlin code: live/FollowLink.kt, live/LiveGroupKeys.kt, social/Nip44.kt
// and PositionCodec.open in live/PositionMessage.kt. Only WebCrypto (HMAC-SHA256) and a small
// ChaCha20 below: no library.

export const KIND = 24711;
export const WINDOW_SECONDS = 600;
const COORD_SCALE = 10000;
const SPEED_BUCKET_KMH = 10;
const MAX_SPEED_BUCKET = 25;
const HEADING_SECTORS = 16;
const MAX_NICKNAME = 32;
const MAX_AGE_SECONDS = 300;
const MAX_FUTURE_SECONDS = 120;
const MAX_RELAYS = 8;

const enc = new TextEncoder();

function b64urlToBytes(s) {
  const b64 = s.replace(/-/g, '+').replace(/_/g, '/');
  return b64ToBytes(b64 + '==='.slice((b64.length + 3) % 4));
}

function b64ToBytes(s) {
  const bin = atob(s);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function concat(...parts) {
  const out = new Uint8Array(parts.reduce((n, p) => n + p.length, 0));
  let o = 0;
  for (const p of parts) { out.set(p, o); o += p.length; }
  return out;
}

export function hex(bytes) {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

/** Encoded polyline (precision 5) to [[lat, lon], ...]; throws on a damaged one. */
export function decodePolyline(s) {
  const out = [];
  let i = 0, lat = 0, lon = 0;
  while (i < s.length) {
    for (let k = 0; k < 2; k++) {
      let shift = 0, result = 0, b;
      do {
        if (i >= s.length) throw new Error('polyline');
        b = s.charCodeAt(i++) - 63;
        if (b < 0 || b > 63) throw new Error('polyline');
        result |= (b & 0x1f) << shift;
        shift += 5;
      } while (b >= 0x20);
      const d = (result & 1) ? ~(result >> 1) : (result >> 1);
      if (k === 0) lat += d; else lon += d;
    }
    out.push([lat / 1e5, lon / 1e5]);
  }
  return out;
}

/** The same rules as Relays.normalize in the app: wss only, lowercase host, no trailing slash. */
function normalizeRelay(text) {
  let t = text.trim();
  if (!t || t.length > 200 || /\s/.test(t)) return null;
  if (!t.includes('://')) t = 'wss://' + t;
  let u;
  try { u = new URL(t); } catch (e) { return null; }
  if (u.protocol !== 'wss:' || !u.hostname || u.username || u.password || u.search || u.hash) return null;
  const path = u.pathname.replace(/\/+$/, '');
  return 'wss://' + u.host.toLowerCase() + path;
}

/**
 * The follow link after "#" (location.hash without the "#"): { conversationKey, topicKey, relays,
 * name, route }, or null when it is damaged or of an unknown version.
 */
export function parseFollowLink(fragment) {
  try {
    if (!fragment || fragment.length > 20000 || !/^[A-Za-z0-9_-]+$/.test(fragment)) return null;
    const text = new TextDecoder('utf-8', { fatal: true }).decode(b64urlToBytes(fragment));
    const f = text.split('\n');
    if (f.length < 3 || f[0] !== 'f1') return null;
    if (!/^[A-Za-z0-9_-]{86}$/.test(f[1])) return null;
    const key = b64urlToBytes(f[1]);
    if (key.length !== 64) return null;
    const relays = [...new Set(f[2].split(',').filter((r) => r.trim()).map(normalizeRelay).filter(Boolean))].slice(0, MAX_RELAYS);
    if (!relays.length) return null;
    const name = (f[3] || '').replace(/[\u0000-\u001f\u007f-\u009f]/g, '').trim().slice(0, 80) || null;
    const route = (f[4] || '').split(',').filter(Boolean).map(decodePolyline).filter((p) => p.length >= 2);
    return { conversationKey: key.slice(0, 32), topicKey: key.slice(32, 64), relays, name, route };
  } catch (e) {
    return null;
  }
}

async function hmac(key, data) {
  const k = await crypto.subtle.importKey('raw', key, { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
  return new Uint8Array(await crypto.subtle.sign('HMAC', k, data));
}

/** HKDF-Expand (RFC 5869) with SHA-256. */
async function hkdfExpand(prk, info, length) {
  const out = new Uint8Array(length);
  let t = new Uint8Array(0);
  for (let i = 1, o = 0; o < length; i++) {
    t = await hmac(prk, concat(t, info, new Uint8Array([i])));
    out.set(t.slice(0, Math.min(t.length, length - o)), o);
    o += t.length;
  }
  return out;
}

export function windowOf(epochSeconds) {
  return Math.floor(epochSeconds / WINDOW_SECONDS);
}

/** Topic tag of a window: hex of the first 16 bytes of HMAC(topicKey, "topic" || window, 8 bytes big endian). */
export async function topic(topicKey, window) {
  const w = new Uint8Array(8);
  new DataView(w.buffer).setBigInt64(0, BigInt(window));
  return hex((await hmac(topicKey, concat(enc.encode('topic'), w))).slice(0, 16));
}

/** What the page subscribes to: the current window and the previous one, like the app. */
export async function listeningTopics(topicKey, epochSeconds) {
  const w = windowOf(epochSeconds);
  return [await topic(topicKey, w), await topic(topicKey, w - 1)];
}

// ChaCha20, RFC 8439 (32-byte key, 12-byte nonce, counter from 0 as in NIP-44 v2).
function rotl(v, c) { return (v << c) | (v >>> (32 - c)); }

function chacha20(key, nonce, data) {
  const kv = new DataView(key.buffer, key.byteOffset, 32);
  const nv = new DataView(nonce.buffer, nonce.byteOffset, 12);
  const s = new Uint32Array(16);
  s[0] = 0x61707865; s[1] = 0x3320646e; s[2] = 0x79622d32; s[3] = 0x6b206574;
  for (let i = 0; i < 8; i++) s[4 + i] = kv.getUint32(i * 4, true);
  for (let i = 0; i < 3; i++) s[13 + i] = nv.getUint32(i * 4, true);
  const out = new Uint8Array(data.length);
  const x = new Uint32Array(16);
  const block = new Uint8Array(64);
  const bv = new DataView(block.buffer);
  const qr = (a, b, c, d) => {
    x[a] += x[b]; x[d] = rotl(x[d] ^ x[a], 16);
    x[c] += x[d]; x[b] = rotl(x[b] ^ x[c], 12);
    x[a] += x[b]; x[d] = rotl(x[d] ^ x[a], 8);
    x[c] += x[d]; x[b] = rotl(x[b] ^ x[c], 7);
  };
  for (let counter = 0, o = 0; o < data.length; counter++, o += 64) {
    s[12] = counter;
    x.set(s);
    for (let r = 0; r < 10; r++) {
      qr(0, 4, 8, 12); qr(1, 5, 9, 13); qr(2, 6, 10, 14); qr(3, 7, 11, 15);
      qr(0, 5, 10, 15); qr(1, 6, 11, 12); qr(2, 7, 8, 13); qr(3, 4, 9, 14);
    }
    for (let i = 0; i < 16; i++) bv.setUint32(i * 4, (x[i] + s[i]) >>> 0, true);
    for (let i = 0; i < 64 && o + i < data.length; i++) out[o + i] = data[o + i] ^ block[i];
  }
  return out;
}

function paddedLength(n) {
  if (n <= 32) return 32;
  const nextPower = 2 ** Math.ceil(Math.log2(n));
  const chunk = nextPower <= 256 ? 32 : nextPower / 8;
  return chunk * (Math.floor((n - 1) / chunk) + 1);
}

/** NIP-44 v2 decryption with a conversation key: the text, or null (wrong key, tampering, bad padding). */
export async function nip44Decrypt(payload, conversationKey) {
  if (typeof payload !== 'string' || !payload || payload[0] === '#') return null;
  if (payload.length < 132 || payload.length > 87472) return null;
  let data;
  try { data = b64ToBytes(payload); } catch (e) { return null; }
  if (data.length < 99 || data.length > 65603 || data[0] !== 2) return null;
  const nonce = data.slice(1, 33);
  const ciphertext = data.slice(33, data.length - 32);
  const mac = data.slice(data.length - 32);
  const k = await hkdfExpand(conversationKey, nonce, 76);
  const expected = await hmac(k.slice(44, 76), concat(nonce, ciphertext));
  let diff = 0;
  for (let i = 0; i < 32; i++) diff |= expected[i] ^ mac[i];
  if (diff !== 0) return null;
  const padded = chacha20(k.slice(0, 32), k.slice(32, 44), ciphertext);
  const n = (padded[0] << 8) | padded[1];
  if (n < 1 || 2 + n > padded.length || padded.length !== 2 + paddedLength(n)) return null;
  try { return new TextDecoder('utf-8', { fatal: true }).decode(padded.slice(2, 2 + n)); } catch (e) { return null; }
}

/** Last sequence number per rider: replays and older positions are dropped. */
export class ReplayGuard {
  constructor() { this.last = new Map(); }
  accept(sender, sequence) {
    const previous = this.last.get(sender);
    if (previous !== undefined && sequence <= previous) return false;
    this.last.set(sender, sequence);
    return true;
  }
}

function cleanNickname(text) {
  const t = Array.from(String(text).replace(/[\u0000-\u001f\u007f-\u009f]/g, '').trim());
  return t.slice(0, MAX_NICKNAME).join('');
}

const isInt = (v) => Number.isInteger(v);

/**
 * The position in a relay event, checked like the app does (PositionCodec.open), or null.
 * The Schnorr signature is not checked: riders sign with throwaway keys and anyone holding the
 * key could sign too, so it proves nothing here; the NIP-44 MAC under the follow key does.
 * [keys]: { conversationKey, topicKey }; [nowSec]: this browser's clock.
 */
export async function openEvent(keys, event, nowSec, guard) {
  if (!event || event.kind !== KIND || typeof event.pubkey !== 'string' || !/^[0-9a-f]{64}$/.test(event.pubkey)) return null;
  const t = Array.isArray(event.tags) ? event.tags.find((x) => Array.isArray(x) && x[0] === 't') : null;
  if (!t || typeof t[1] !== 'string') return null;
  const w = windowOf(nowSec);
  const ok = [await topic(keys.topicKey, w), await topic(keys.topicKey, w - 1), await topic(keys.topicKey, w + 1)];
  if (!ok.includes(t[1])) return null;
  const text = await nip44Decrypt(event.content, keys.conversationKey);
  if (text === null) return null;
  let p;
  try { p = JSON.parse(text); } catch (e) { return null; }
  if (!p || p.v !== 1 || p.pk !== event.pubkey) return null;
  if (!isInt(p.t) || p.t < nowSec - MAX_AGE_SECONDS || p.t > nowSec + MAX_FUTURE_SECONDS) return null;
  if (!isInt(p.la) || !isInt(p.lo) || Math.abs(p.la) > 90 * COORD_SCALE || Math.abs(p.lo) > 180 * COORD_SCALE) return null;
  if (p.s != null && (!isInt(p.s) || p.s < 0 || p.s > MAX_SPEED_BUCKET)) return null;
  if (p.h != null && (!isInt(p.h) || p.h < 0 || p.h >= HEADING_SECTORS)) return null;
  if (!isInt(p.q) || p.q < 0) return null;
  if (!guard.accept(event.pubkey, p.q)) return null;
  return {
    rider: event.pubkey,
    nickname: cleanNickname(p.n || ''),
    lat: p.la / COORD_SCALE,
    lon: p.lo / COORD_SCALE,
    speedKmh: p.s != null ? p.s * SPEED_BUCKET_KMH : null,
    headingDeg: p.h != null ? p.h * 360 / HEADING_SECTORS : null,
    stopped: p.st === true,
    sequence: p.q,
    sentAt: p.t,
  };
}
