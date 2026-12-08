// The follow page decrypts what the app sends (#453): vector.json is written and checked by
// shared/src/androidHostTest/.../live/FollowVectorTest.kt. Run with: node --test docs/follow/test/follow-crypto.test.mjs
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { parseFollowLink, listeningTopics, openEvent, ReplayGuard, nip44Decrypt } from '../follow-crypto.mjs';

const v = JSON.parse(readFileSync(new URL('./vector.json', import.meta.url), 'utf8'));
const fragment = v.link.slice(v.link.indexOf('#') + 1);

test('the link is parsed', () => {
  const f = parseFollowLink(fragment);
  assert.ok(f);
  assert.equal(f.conversationKey.length, 32);
  assert.equal(f.topicKey.length, 32);
  assert.deepEqual(f.relays, ['wss://relay.damus.io', 'wss://nos.lol']);
  assert.equal(f.name, 'Lago di Como');
  assert.equal(f.route.length, 1);
  assert.deepEqual(f.route[0][0], [45.81, 9.08]);
  assert.deepEqual(f.route[0].at(-1), [46, 9.25]);
});

test('damaged links are refused', () => {
  assert.equal(parseFollowLink(''), null);
  assert.equal(parseFollowLink('!!!'), null);
  assert.equal(parseFollowLink(fragment.slice(0, 40)), null);
  const lines = Buffer.from(fragment, 'base64url').toString('utf8').split('\n');
  const enc = (l) => Buffer.from(l.join('\n'), 'utf8').toString('base64url');
  assert.equal(parseFollowLink(enc(['f2', ...lines.slice(1)])), null);
  assert.equal(parseFollowLink(enc([lines[0], lines[1], 'http://example.org', ...lines.slice(3)])), null);
  assert.equal(parseFollowLink(enc([...lines.slice(0, 4), '_'])), null);
});

test('the topics are the app\'s', async () => {
  const f = parseFollowLink(fragment);
  assert.deepEqual(await listeningTopics(f.topicKey, v.now), v.topics);
});

test('a position sealed by the app is decrypted', async () => {
  const f = parseFollowLink(fragment);
  const p = await openEvent(f, v.event, v.now, new ReplayGuard());
  assert.ok(p, 'the event must open');
  for (const k of Object.keys(v.expected)) assert.deepEqual(p[k], v.expected[k], k);
});

test('replays, stale positions, other keys and tampering are dropped', async () => {
  const f = parseFollowLink(fragment);
  const guard = new ReplayGuard();
  assert.ok(await openEvent(f, v.event, v.now, guard));
  assert.equal(await openEvent(f, v.event, v.now, guard), null, 'replay');
  assert.equal(await openEvent(f, v.event, v.now + 3600, new ReplayGuard()), null, 'an hour later');
  const other = { conversationKey: new Uint8Array(32), topicKey: f.topicKey };
  assert.equal(await openEvent(other, v.event, v.now, new ReplayGuard()), null, 'wrong key');
  const bytes = Buffer.from(v.event.content, 'base64');
  bytes[40] ^= 1;
  const tampered = { ...v.event, content: bytes.toString('base64') };
  assert.equal(await openEvent(f, tampered, v.now, new ReplayGuard()), null, 'tampered');
  assert.equal(await nip44Decrypt(tampered.content, f.conversationKey), null);
  const retagged = { ...v.event, tags: [['t', '0'.repeat(32)]] };
  assert.equal(await openEvent(f, retagged, v.now, new ReplayGuard()), null, 'other topic');
  const otherSender = { ...v.event, pubkey: 'f'.repeat(64) };
  assert.equal(await openEvent(f, otherSender, v.now, new ReplayGuard()), null, 'pk must match the sender');
});
