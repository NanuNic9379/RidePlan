// Node's built-in runner: node --test docs/r/test/app-link.test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';

const { appLinks, FALLBACK } = createRequire(import.meta.url)('../../app-link.js');
const payload = 'A-_z09'.repeat(300); // a long base64url payload

test('intent link carries the whole payload in the query, before #Intent', () => {
  for (const host of ['r', 'group']) {
    const l = appLinks(host, payload);
    assert.equal(l.scheme, host === "group" ? `rideplan://group#${payload}` : `rideplan://r?d=${payload}`);
    assert.ok(l.intent.startsWith(`intent://${host}?d=${payload}#Intent;scheme=rideplan;package=io.github.nanunic9379.rideplan;`));
    assert.equal(l.intent.split('#').length, 2, 'only one # (the Intent part)');
    assert.ok(l.intent.endsWith(`S.browser_fallback_url=${encodeURIComponent(FALLBACK)};end`));
  }
});

test('anything outside the base64url alphabet or the two hosts is refused', () => {
  assert.equal(appLinks('r', 'ab;end'), null);
  assert.equal(appLinks('r', ''), null);
  assert.equal(appLinks('x', 'abc'), null);
  assert.equal(appLinks('r', 'a#b'), null);
});

test('padded payloads are accepted and the padding dropped', () => {
  const l = appLinks('r', 'abcd==');
  assert.equal(l.scheme, 'rideplan://r?d=abcd');
  assert.ok(l.intent.startsWith('intent://r?d=abcd#Intent;'));
});

test('the group scheme link is the legacy # form older apps read', () => {
  const l = appLinks('group', 'abc_-9');
  assert.equal(l.scheme, 'rideplan://group#abc_-9');
  assert.ok(l.intent.startsWith('intent://group?d=abc_-9#Intent;'));
});

test('injection attempts are refused', () => {
  for (const bad of ['a;S.browser_fallback_url=https://evil.example;end', 'a b', 'a%3Bb', 'a/b', 'a?b', 'a\nb', '=']) {
    assert.equal(appLinks('r', bad), null, bad);
  }
});
