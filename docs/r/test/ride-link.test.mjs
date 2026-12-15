// Node's built-in runner: node --test docs/r/test/ride-link.test.mjs
// The link below is built the way RideLink.encode (RideLink.kt) builds it.
import test from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';

const RideLink = createRequire(import.meta.url)('../ride-link.js');
const SEP = '\u001f', SUB = '\u001e';

function encodeNumber(v) {
  let n = v < 0 ? ~(v << 1) : v << 1, out = '';
  while (n >= 0x20) { out += String.fromCharCode((0x20 | (n & 0x1f)) + 63); n >>= 5; }
  return out + String.fromCharCode(n + 63);
}
function polylineOf(points) {
  let lat = 0, lon = 0, out = '';
  for (const [a, b] of points) {
    const la = Math.round(a * 1e5), lo = Math.round(b * 1e5);
    out += encodeNumber(la - lat) + encodeNumber(lo - lon);
    lat = la; lon = lo;
  }
  return out;
}
const stops = [[45.4642, 9.19], [45.8, 9.08], [46.0, 8.95], [46.2, 8.8]];
const fields = ['1', 'Lake loop', 'MAX', polylineOf(stops), ['Milano', 'Como', 'Lugano', 'Locarno'].join(SEP), '',
  'SSSS',
  ['meeting' + SUB + '510' + SUB + '15' + SUB + 'bar on the square', '', 'lunch' + SUB + '780', ''].join(SEP),
  ['rid1', '2', '1800000000', 'via Como'].join(SEP),
  '0010', 'K250', 'SECRET-GROUP-KEY', '2026-11-30', 'avoid-id' + SUB + 'Road' + SUB + 'xxx', '312.4' + SEP + 'data'];

test('reads stops, plans, version, overnights and cap', () => {
  const ride = RideLink.parseText(fields.join('\n'));
  assert.equal(ride.name, 'Lake loop');
  assert.equal(ride.stops.length, 4);
  assert.equal(ride.stops[0].plan.purpose, 'meeting');
  assert.equal(ride.stops[0].plan.time, 510);
  assert.equal(ride.stops[0].plan.pause, 15);
  assert.equal(ride.stops[0].plan.note, 'bar on the square');
  assert.equal(ride.stops[1].plan, null);
  assert.equal(ride.stops[2].plan.purpose, 'lunch');
  assert.equal(ride.stops[2].overnight, true);
  assert.equal(ride.days, 2);
  assert.deepEqual(ride.dayCap, { unit: 'km', value: 250 });
  assert.equal(ride.version.number, 2);
  assert.equal(ride.km, 312.4);
  assert.equal(ride.date.toISOString().slice(0, 10), '2026-11-30');
});

test('start and finish are never overnights, bad plan values are dropped', () => {
  const f = fields.slice();
  f[9] = '1111';
  f[7] = 'bogus' + SUB + '2000' + SUB + '99999';
  const ride = RideLink.parseText(f.join('\n'));
  assert.equal(ride.stops[0].overnight, false);
  assert.equal(ride.stops[3].overnight, false);
  assert.equal(ride.days, 3);
  assert.equal(ride.stops[0].plan.purpose, null);
  assert.equal(ride.stops[0].plan.time, null);
  assert.equal(ride.stops[0].plan.pause, 720);
});

test('a link with only six fields still works and rejects broken ones', () => {
  const ride = RideLink.parseText(fields.slice(0, 6).join('\n'));
  assert.equal(ride.stops.length, 4);
  assert.equal(ride.dayCap, null);
  assert.equal(ride.version, null);
  assert.equal(RideLink.parseText('2\n\n\n\n\n'), null);
  assert.equal(RideLink.parseText('1\n\n\n\n\n'), null);
});

test('the GPX is well formed, carries the stops and never the group key', () => {
  const ride = RideLink.parseText(fields.join('\n'));
  const T = { title: 'Ride', start: 'Start', finish: 'Finish', stopN: 'Stop %1', purpose_meeting: 'Meeting point', purpose_lunch: 'Lunch' };
  const gpx = RideLink.toGpx(ride, T);
  assert.match(gpx, /^<\?xml version="1.0" encoding="UTF-8"\?>\n<gpx version="1.1" creator="RidePlan" xmlns="http:\/\/www.topografix.com\/GPX\/1\/1">/);
  assert.equal((gpx.match(/<wpt /g) || []).length, 4);
  assert.equal((gpx.match(/<rtept /g) || []).length, 4);
  assert.match(gpx, /<name>Lake loop<\/name>/);
  assert.match(gpx, /08:30 · Meeting point · bar on the square/);
  assert.ok(!gpx.includes('SECRET'));
  assert.ok(!gpx.includes('<trk>'));
});

test('a track link produces a track and XML is escaped', () => {
  const track = [[45, 9], [45.01, 9.01], [45.02, 9.03]];
  const f = ['1', 'A & <B>', '', '', '', polylineOf(track)];
  const ride = RideLink.parseText(f.join('\n'));
  assert.equal(ride.hasStops, false);
  assert.equal(ride.stops.length, 2);
  assert.ok(ride.km > 2 && ride.km < 5);
  const gpx = RideLink.toGpx(ride, { title: 'Ride', start: 'Start', finish: 'Finish', stopN: 'Stop %1' });
  assert.match(gpx, /A &amp; &lt;B&gt;/);
  assert.equal((gpx.match(/<trkpt /g) || []).length, 3);
});

test('the overnight stop keeps its plan on its own day and only starts the next', () => {
  const f = fields.slice();
  const ride = RideLink.parseText(f.join('\n'));
  const days = RideLink.itinerary(ride);
  assert.deepEqual(days.map((d) => d.map((e) => e.index + (e.asStart ? 's' : ''))), [['0', '1', '2'], ['2s', '3']]);
});
