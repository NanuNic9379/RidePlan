// Reads a RidePlan ride link (after the "#") and builds a GPX file from it. Plain JS, no libraries.
// Mirrors RideLink.kt (shared/src/commonMain/.../ride/RideLink.kt): fields 0-5 are the ride itself,
// 6-10 the stop kinds, plans, version, overnights and daily cap. Fields 11 (ride group key),
// 13 (roads to avoid) are deliberately not read: the page shows only what is meant for a reader.
(function (root) {
  var SEP = '\u001f', SUB = '\u001e';
  var PURPOSES = ['meeting', 'fuel', 'coffee', 'lunch', 'photo'];
  var MAX_CAP = 5000, MAX_SENDER_KM = 50000;

  function polyline(s) {
    var out = [], i = 0, lat = 0, lon = 0;
    while (i < s.length) {
      for (var k = 0; k < 2; k++) {
        var shift = 0, result = 0, b;
        do { b = s.charCodeAt(i++) - 63; result |= (b & 0x1f) << shift; shift += 5; } while (b >= 0x20);
        var d = (result & 1) ? ~(result >> 1) : (result >> 1);
        if (k === 0) lat += d; else lon += d;
      }
      out.push([lat / 1e5, lon / 1e5]);
    }
    return out;
  }

  function haversineKm(a, b) {
    var r = Math.PI / 180, dLat = (b[0] - a[0]) * r, dLon = (b[1] - a[1]) * r;
    var h = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
      Math.cos(a[0] * r) * Math.cos(b[0] * r) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
    return 12742 * Math.asin(Math.min(1, Math.sqrt(h)));
  }

  function trackKm(track) {
    var km = 0;
    for (var i = 1; i < track.length; i++) km += haversineKm(track[i - 1], track[i]);
    return km;
  }

  function parsePlans(code) {
    if (!code) return [];
    return code.split(SEP).map(function (entry) {
      if (!entry) return null;
      var p = entry.split(SUB);
      var purpose = (p[0] || '').trim().toLowerCase();
      var time = /^\d+$/.test(p[1] || '') ? parseInt(p[1], 10) : null;
      if (time !== null && (time < 0 || time >= 1440)) time = null;
      var pause = /^\d+$/.test(p[2] || '') ? Math.min(parseInt(p[2], 10), 720) : 0;
      var plan = {
        purpose: PURPOSES.indexOf(purpose) >= 0 ? purpose : null,
        time: time,
        pause: pause,
        note: (p[3] || '').replace(/\n/g, ' ').trim().slice(0, 120)
      };
      return plan.purpose || plan.time !== null || plan.pause || plan.note ? plan : null;
    });
  }

  function parseDayCap(code) {
    var unit = code && code.charAt(0) === 'K' ? 'km' : code && code.charAt(0) === 'H' ? 'h' : null;
    if (!unit) return null;
    var v = parseFloat(code.slice(1));
    return isFinite(v) && v > 0 && v <= MAX_CAP ? { unit: unit, value: v } : null;
  }

  function parseVersion(code) {
    var p = (code || '').split(SEP);
    var n = /^\d+$/.test(p[1] || '') ? parseInt(p[1], 10) : 0;
    if (!p[0] || p[0].length > 64 || n < 1) return null;
    var secs = /^\d+$/.test(p[2] || '') ? parseInt(p[2], 10) : 0;
    return { number: n, updatedAt: secs * 1000, note: (p[3] || '').slice(0, 280) };
  }

  function parseSenderKm(code) {
    if (!code) return null;
    var km = parseFloat(code.split(SEP)[0]);
    return isFinite(km) && km > 0 && km <= MAX_SENDER_KM ? km : null;
  }

  function parseDate(s) {
    var m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s || '');
    if (!m) return null;
    var d = new Date(Date.UTC(+m[1], +m[2] - 1, +m[3]));
    return d.getUTCMonth() === +m[2] - 1 ? d : null;
  }

  /** The decoded ride, or null when the link is broken. [text] is the already base64-decoded payload. */
  function parseText(text) {
    var f = text.split('\n');
    if (f.length < 6 || f[0] !== '1') return null;
    var points = polyline(f[3]);
    var names = f[4].split(SEP);
    var track = polyline(f[5]);
    if (points.length < 2 && track.length < 2) return null;
    var kinds = f[6] || '', plans = parsePlans(f[7] || ''), overnights = f[9] || '';
    var stops = points.map(function (p, i) {
      return {
        lat: p[0], lon: p[1],
        name: names[i] || '',
        kind: kinds.charAt(i) || 'S',
        plan: plans[i] || null,
        overnight: i !== 0 && i !== points.length - 1 && overnights.charAt(i) === '1'
      };
    });
    if (stops.length < 2) {
      // A GPX track: the stops are its two ends.
      var a = track[0], z = track[track.length - 1];
      stops = [a, z].map(function (p) { return { lat: p[0], lon: p[1], name: '', kind: 'S', plan: null, overnight: false }; });
    }
    var km = parseSenderKm(f[14] || '');
    if (track.length >= 2) km = trackKm(track);
    return {
      name: f[1] || '',
      stops: stops,
      track: track,
      hasStops: points.length >= 2,
      version: parseVersion(f[8] || ''),
      dayCap: parseDayCap(f[10] || ''),
      date: parseDate(f[12] || ''),
      km: km,
      days: stops.filter(function (s) { return s.overnight; }).length + 1
    };
  }

  function decode(data) {
    var b64 = data.replace(/-/g, '+').replace(/_/g, '/');
    var bin = atob(b64 + '==='.slice((b64.length + 3) % 4));
    var bytes = Uint8Array.from(bin, function (c) { return c.charCodeAt(0); });
    return parseText(new TextDecoder().decode(bytes));
  }

  function clock(min) {
    var h = Math.floor(min / 60), m = min % 60;
    return (h < 10 ? '0' : '') + h + ':' + (m < 10 ? '0' : '') + m;
  }

  function esc(s) {
    return String(s).replace(/[<>&"']/g, function (c) {
      return { '<': '&lt;', '>': '&gt;', '&': '&amp;', '"': '&quot;', "'": '&apos;' }[c];
    });
  }

  function stopLabel(ride, i, T) {
    var s = ride.stops[i];
    if (s.name) return s.name;
    if (i === 0) return T.start;
    if (i === ride.stops.length - 1) return T.finish;
    return T.stopN.replace('%1', i + 1);
  }

  /** GPX 1.1: the stops as waypoints and as a route, plus the track when the link carries one. */
  function toGpx(ride, T) {
    var title = ride.name || T.title;
    var o = ['<?xml version="1.0" encoding="UTF-8"?>',
      '<gpx version="1.1" creator="RidePlan" xmlns="http://www.topografix.com/GPX/1/1">',
      '<metadata><name>' + esc(title) + '</name></metadata>'];
    function pt(tag, s, i) {
      var desc = [];
      if (s.plan) {
        if (s.plan.time !== null) desc.push(clock(s.plan.time));
        if (s.plan.purpose) desc.push(T['purpose_' + s.plan.purpose]);
        if (s.plan.note) desc.push(s.plan.note);
      }
      return '<' + tag + ' lat="' + s.lat.toFixed(5) + '" lon="' + s.lon.toFixed(5) + '"><name>' +
        esc(stopLabel(ride, i, T)) + '</name>' + (desc.length ? '<desc>' + esc(desc.join(' · ')) + '</desc>' : '') +
        '</' + tag + '>';
    }
    if (ride.hasStops) {
      ride.stops.forEach(function (s, i) { o.push(pt('wpt', s, i)); });
      o.push('<rte><name>' + esc(title) + '</name>');
      ride.stops.forEach(function (s, i) { o.push(pt('rtept', s, i)); });
      o.push('</rte>');
    }
    if (ride.track.length >= 2) {
      o.push('<trk><name>' + esc(title) + '</name><trkseg>');
      ride.track.forEach(function (p) { o.push('<trkpt lat="' + p[0].toFixed(5) + '" lon="' + p[1].toFixed(5) + '"/>'); });
      o.push('</trkseg></trk>');
    }
    o.push('</gpx>');
    return o.join('\n') + '\n';
  }

  /** Stops per day: an overnight ends a day with its plan and starts the next as a plain start (no plan). */
  function itinerary(ride) {
    var days = [[]];
    ride.stops.forEach(function (s, i) {
      days[days.length - 1].push({ index: i, asStart: false });
      if (s.overnight) days.push([{ index: i, asStart: true }]);
    });
    return days;
  }

  var api = { itinerary: itinerary, polyline: polyline, parseText: parseText, decode: decode, toGpx: toGpx, clock: clock, stopLabel: stopLabel, haversineKm: haversineKm };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.RideLink = api;
})(typeof window !== 'undefined' ? window : globalThis);
