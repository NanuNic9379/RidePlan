// Follow a group ride from home (#453). A read-only follower: it subscribes to the relays in the
// link and decrypts in this browser; it never publishes anything. The key travels only in the
// part of the link after "#", which browsers do not send to any server.
import { KIND, WINDOW_SECONDS, ReplayGuard, listeningTopics, openEvent, parseFollowLink, windowOf } from './follow-crypto.mjs';

// Loaded apart (preloaded with SRI in index.html): without the map, the riders list still works.
let maplibregl = null;
try { maplibregl = await import('./vendor/maplibre-gl-6.21.0/maplibre-gl.mjs'); } catch (e) { maplibregl = null; }

// Same map styles as the app (App.kt): OpenFreeMap, free, no key, OpenStreetMap data.
const STYLE = 'https://tiles.openfreemap.org/styles/liberty';
const DARK_STYLE = 'https://tiles.openfreemap.org/styles/dark';
/** Like the app's friends list (FriendsState.staleAfterMs): older positions are greyed. */
const STALE_MS = 2 * 60 * 1000;

const T = {
  en: {
    title: 'Follow the ride',
    connecting: 'Connecting…',
    listening: 'Listening on {n} of {m} relays',
    offline: 'No relay reachable right now: trying again…',
    nobody: 'Nobody is sharing their position right now.',
    riders: 'Riders',
    showAll: 'Show everyone',
    stopped: 'stopped',
    stopNote: 'Positions appear only while riders share them, and stop when they stop sharing (at the finish at the latest).',
    readOnly: 'This page only listens and never sends anything. The key is in the link after the "#" sign, which your browser does not send to any server. Relays carry the positions encrypted: they see your IP address, not where the riders are.',
    broken: 'This link is incomplete or damaged. Ask for it to be sent again.',
    madeWith: 'Made with RidePlan, the source-available motorcycle ride app, free for personal and non-commercial use.',
    mapError: 'The map cannot be shown in this browser, but the list of riders keeps updating.',
  },
  it: {
    title: 'Segui il giro',
    connecting: 'Connessione…',
    listening: 'In ascolto su {n} relay di {m}',
    offline: 'Nessun relay raggiungibile ora: riprovo…',
    nobody: 'In questo momento nessuno sta condividendo la posizione.',
    riders: 'Motociclisti',
    showAll: 'Mostra tutti',
    stopped: 'fermo',
    stopNote: 'Le posizioni compaiono solo mentre i motociclisti le condividono, e si fermano quando smettono di condividerle (al più tardi all\'arrivo).',
    readOnly: 'Questa pagina ascolta soltanto e non invia mai niente. La chiave è nel link dopo il simbolo "#", che il browser non manda a nessun server. I relay trasportano le posizioni cifrate: vedono il tuo indirizzo IP, non dove sono i motociclisti.',
    broken: 'Questo link è incompleto o rovinato. Fattelo mandare di nuovo.',
    madeWith: 'Fatto con RidePlan, l\'app con il codice pubblico per i giri in moto, gratis per uso personale e non commerciale.',
    mapError: 'In questo browser la mappa non si può mostrare, ma l\'elenco dei motociclisti continua ad aggiornarsi.',
  },
  de: {
    title: 'Tour mitverfolgen',
    connecting: 'Verbinde…',
    listening: 'Empfang über {n} von {m} Relays',
    offline: 'Gerade ist kein Relay erreichbar: neuer Versuch…',
    nobody: 'Gerade teilt niemand seine Position.',
    riders: 'Fahrer',
    showAll: 'Alle zeigen',
    stopped: 'steht',
    stopNote: 'Positionen erscheinen nur, solange die Fahrer sie teilen, und enden, wenn sie aufhören (spätestens am Ziel).',
    readOnly: 'Diese Seite hört nur zu und sendet nie etwas. Der Schlüssel steht im Link nach dem Zeichen "#", das dein Browser an keinen Server schickt. Relays transportieren die Positionen verschlüsselt: Sie sehen deine IP-Adresse, nicht wo die Fahrer sind.',
    broken: 'Dieser Link ist unvollständig oder beschädigt. Lass ihn dir noch einmal schicken.',
    madeWith: 'Gemacht mit RidePlan, der App für Motorradtouren mit einsehbarem Quellcode, kostenlos für private und nicht kommerzielle Nutzung.',
    mapError: 'Die Karte kann in diesem Browser nicht angezeigt werden, die Fahrerliste wird aber weiter aktualisiert.',
  },
  es: {
    title: 'Seguir la ruta',
    connecting: 'Conectando…',
    listening: 'Escuchando en {n} de {m} relays',
    offline: 'Ningún relay disponible ahora: reintentando…',
    nobody: 'Ahora mismo nadie comparte su posición.',
    riders: 'Motoristas',
    showAll: 'Ver a todos',
    stopped: 'parado',
    stopNote: 'Las posiciones aparecen solo mientras los motoristas las comparten, y se detienen cuando dejan de compartir (como muy tarde en la llegada).',
    readOnly: 'Esta página solo escucha y nunca envía nada. La clave está en el enlace después del signo "#", que tu navegador no envía a ningún servidor. Los relays llevan las posiciones cifradas: ven tu dirección IP, no dónde están los motoristas.',
    broken: 'Este enlace está incompleto o dañado. Pide que te lo envíen de nuevo.',
    madeWith: 'Hecho con RidePlan, la app de código disponible para rutas en moto, gratis para uso personal y no comercial.',
    mapError: 'El mapa no se puede mostrar en este navegador, pero la lista de motoristas sigue actualizándose.',
  },
  fr: {
    title: 'Suivre la sortie',
    connecting: 'Connexion…',
    listening: 'À l\'écoute sur {n} relais sur {m}',
    offline: 'Aucun relais joignable pour l\'instant : nouvel essai…',
    nobody: 'Personne ne partage sa position en ce moment.',
    riders: 'Motards',
    showAll: 'Voir tout le monde',
    stopped: 'arrêté',
    stopNote: 'Les positions n\'apparaissent que pendant que les motards les partagent, et s\'arrêtent quand ils arrêtent (au plus tard à l\'arrivée).',
    readOnly: 'Cette page ne fait qu\'écouter et n\'envoie jamais rien. La clé est dans le lien après le signe « # », que votre navigateur n\'envoie à aucun serveur. Les relais transportent les positions chiffrées : ils voient votre adresse IP, pas où sont les motards.',
    broken: 'Ce lien est incomplet ou abîmé. Demandez qu\'on vous le renvoie.',
    madeWith: 'Fait avec RidePlan, l\'application à code source disponible pour les sorties à moto, gratuite pour un usage personnel et non commercial.',
    mapError: 'La carte ne peut pas s\'afficher dans ce navigateur, mais la liste des motards continue de se mettre à jour.',
  },
};

const lang = (navigator.languages || [navigator.language || 'en']).map((l) => String(l).slice(0, 2).toLowerCase()).find((l) => T[l]) || 'en';
const t = T[lang];
document.documentElement.lang = lang;
document.title = t.title + ' · RidePlan';
for (const el of document.querySelectorAll('[data-t]')) el.textContent = t[el.getAttribute('data-t')];
const ago = new Intl.RelativeTimeFormat(lang, { numeric: 'auto', style: 'long' });

const $ = (id) => document.getElementById(id);
const follow = parseFollowLink(location.hash.slice(1));
// Another follow link pasted into the same tab only changes the fragment: start over with it.
window.addEventListener('hashchange', () => location.reload());

if (!follow) {
  $('status').textContent = t.broken;
  $('status').className = 'error';
  $('showAll').hidden = true;
} else {
  start(follow);
}

function start(follow) {
  if (follow.name) {
    $('name').textContent = follow.name;
    document.title = follow.name + ' · RidePlan';
  }
  const riders = new Map();
  let map = null;
  let userMoved = false;

  try {
    const dark = matchMedia('(prefers-color-scheme: dark)').matches;
    map = new maplibregl.Map({
      container: 'map',
      style: dark ? DARK_STYLE : STYLE,
      center: follow.route.length ? [follow.route[0][0][1], follow.route[0][0][0]] : [10, 45],
      zoom: follow.route.length ? 9 : 4,
      attributionControl: { compact: true },
    });
    map.addControl(new maplibregl.NavigationControl({ showCompass: false }), 'top-right');
    map.on('dragstart', () => { userMoved = true; });
    map.on('load', () => {
      if (follow.route.length) {
        map.addSource('route', {
          type: 'geojson',
          data: { type: 'Feature', properties: {}, geometry: { type: 'MultiLineString', coordinates: follow.route.map((p) => p.map(([la, lo]) => [lo, la])) } },
        });
        map.addLayer({ id: 'route-casing', type: 'line', source: 'route', layout: { 'line-join': 'round', 'line-cap': 'round' }, paint: { 'line-color': '#ffffff', 'line-width': 8 } });
        map.addLayer({ id: 'route', type: 'line', source: 'route', layout: { 'line-join': 'round', 'line-cap': 'round' }, paint: { 'line-color': '#5b4ea3', 'line-width': 5 } });
        if (!riders.size) fit(follow.route.flat(), false);
      }
    });
  } catch (e) {
    map = null;
    $('map').textContent = t.mapError;
    $('map').className = 'map-error';
  }

  function fit(points, animate) {
    if (!map || !points.length) return;
    const b = new maplibregl.LngLatBounds();
    for (const [la, lo] of points) b.extend([lo, la]);
    map.fitBounds(b, { padding: 60, maxZoom: 14, animate });
  }

  $('showAll').addEventListener('click', () => {
    userMoved = false;
    fit([...riders.values()].map((r) => [r.p.lat, r.p.lon]).concat(riders.size ? [] : follow.route.flat()), true);
  });

  function colorOf(id) {
    return 'hsl(' + (parseInt(id.slice(0, 6), 16) % 360) + ' 70% 42%)';
  }

  function show(p) {
    let r = riders.get(p.rider);
    if (!r) {
      const el = document.createElement('div');
      el.className = 'rider';
      const dot = document.createElement('span');
      dot.className = 'dot';
      dot.style.background = colorOf(p.rider);
      const label = document.createElement('span');
      label.className = 'label';
      el.append(dot, label);
      r = { el, label, marker: map ? new maplibregl.Marker({ element: el, anchor: 'top', offset: [0, -11] }).setLngLat([p.lon, p.lat]).addTo(map) : null };
      riders.set(p.rider, r);
    }
    r.p = p;
    r.at = Date.now();
    r.label.textContent = p.nickname || '?';
    if (r.marker) r.marker.setLngLat([p.lon, p.lat]);
    render();
    if (!userMoved) fit([...riders.values()].map((x) => [x.p.lat, x.p.lon]), true);
  }

  function render() {
    const list = $('riders');
    list.textContent = '';
    const now = Date.now();
    const sorted = [...riders.values()].sort((a, b) => a.p.nickname.localeCompare(b.p.nickname));
    for (const r of sorted) {
      const stale = now - r.at > STALE_MS;
      r.el.classList.toggle('stale', stale);
      const li = document.createElement('li');
      const button = document.createElement('button');
      button.type = 'button';
      const dot = document.createElement('span');
      dot.className = 'dot';
      dot.style.background = colorOf(r.p.rider);
      const name = document.createElement('strong');
      name.textContent = r.p.nickname || '?';
      const info = document.createElement('span');
      info.className = 'info';
      const minutes = Math.floor((now - r.at) / 60000);
      info.textContent = ago.format(-minutes, 'minute') + (r.p.stopped ? ' · ' + t.stopped : '');
      button.append(dot, name, info);
      button.className = stale ? 'stale' : '';
      button.addEventListener('click', () => {
        userMoved = true;
        if (map) map.flyTo({ center: [r.p.lon, r.p.lat], zoom: Math.max(map.getZoom(), 13) });
      });
      li.append(button);
      list.append(li);
    }
    $('nobody').hidden = riders.size > 0;
  }
  setInterval(render, 15000);
  render();

  // Relays: one socket each, REQ only. The topics change every 10 minutes like the app's.
  const guard = new ReplayGuard();
  const seen = new Set();
  const sockets = follow.relays.map((url) => ({ url, ws: null, open: false, retry: 0 }));
  let filter = null;

  function status() {
    const open = sockets.filter((s) => s.open).length;
    $('status').textContent = open ? t.listening.replace('{n}', open).replace('{m}', sockets.length) : (sockets.some((s) => s.retry > 0) ? t.offline : t.connecting);
  }

  function subscribe(s) {
    if (s.open && filter) s.ws.send(JSON.stringify(['REQ', 'follow', filter]));
  }

  async function onEvent(event) {
    if (!event || typeof event.id !== 'string' || seen.has(event.id)) return;
    seen.add(event.id);
    if (seen.size > 5000) seen.clear();
    const p = await openEvent(follow, event, Math.floor(Date.now() / 1000), guard);
    if (p) show(p);
  }

  function connect(s) {
    let ws;
    try { ws = new WebSocket(s.url); } catch (e) { return retry(s); }
    s.ws = ws;
    ws.onopen = () => { s.open = true; s.retry = 0; subscribe(s); status(); };
    ws.onmessage = (m) => {
      let msg;
      try { msg = JSON.parse(m.data); } catch (e) { return; }
      if (Array.isArray(msg) && msg[0] === 'EVENT' && msg[1] === 'follow') onEvent(msg[2]);
    };
    ws.onclose = () => { s.open = false; status(); retry(s); };
    ws.onerror = () => { try { ws.close(); } catch (e) { /* closing anyway */ } };
  }

  function retry(s) {
    s.retry++;
    const delay = Math.min(60, 2 ** Math.min(s.retry, 6)) * 1000 * (0.75 + Math.random() / 2);
    setTimeout(() => connect(s), delay);
  }

  async function rotate() {
    const now = Math.floor(Date.now() / 1000);
    filter = { kinds: [KIND], '#t': await listeningTopics(follow.topicKey, now) };
    sockets.forEach(subscribe);
    const next = (windowOf(now) + 1) * WINDOW_SECONDS;
    setTimeout(rotate, (next - now + 1) * 1000);
  }

  rotate().then(() => { sockets.forEach(connect); status(); });
}
