// Reads the invite from the part after "#" (never sent to a server) and points the button at the app.
// The payload is base64url of three lines: "g1", the group name, the group key. The key is never shown.
(function () {
  var TEXTS = {
    en: { title: 'Group invite', intro: 'You are invited to a private RidePlan group: friends who can share where they are for a time they choose. Open the invite in the RidePlan app to join.',
      open: 'Open in RidePlan', alt: 'If nothing happens, try the alternative app link', get: 'Get RidePlan', broken: 'This invite is incomplete or damaged. Ask for it to be sent again.',
      privacy: 'The invite is in the link, after the "#" sign: the browser does not send it to any server, and this page sends nothing.', named: 'Invite to %1' },
    it: { title: 'Invito a un gruppo', intro: 'Sei invitato a un gruppo privato di RidePlan: amici che possono condividere dove sono per il tempo che scelgono. Apri l’invito nell’app RidePlan per entrare.',
      open: 'Apri in RidePlan', alt: 'Se non succede nulla, prova il link alternativo', get: 'Scarica RidePlan', broken: 'Questo invito è incompleto o danneggiato. Chiedi di rimandarlo.',
      privacy: 'L’invito è nel link, dopo il simbolo "#": il browser non lo invia a nessun server e questa pagina non invia nulla.', named: 'Invito a %1' }
  };
  var lang = (navigator.language || 'en').slice(0, 2);
  var t = TEXTS[lang] || TEXTS.en;
  document.documentElement.lang = TEXTS[lang] ? lang : 'en';
  document.querySelectorAll('[data-t]').forEach(function (el) { if (t[el.dataset.t]) el.textContent = t[el.dataset.t]; });
  document.title = t.title + ' · RidePlan';
  var data = location.hash.replace(/^#|^%23/i, '');
  var open = document.getElementById('open');
  var ok = false;
  try {
    var b = data.replace(/-/g, '+').replace(/_/g, '/');
    while (b.length % 4) b += '=';
    var lines = new TextDecoder().decode(Uint8Array.from(atob(b), function (c) { return c.charCodeAt(0); })).split('\n');
    ok = /^[A-Za-z0-9_-]{1,400}$/.test(data) && lines.length === 3 && lines[0] === 'g1' && /^[A-Za-z0-9_-]{43}$/.test(lines[2]);
    if (ok && lines[1]) document.getElementById('name').textContent = t.named.replace('%1', lines[1]);
  } catch (e) { ok = false; }
  var links = ok && AppLink.appLinks('group', data);
  // The app is Android only; iPadOS says "Macintosh" but has a touch screen.
  var ua = navigator.userAgent || '';
  var ios = /iPhone|iPad|iPod/.test(ua) || (/Macintosh/.test(ua) && navigator.maxTouchPoints > 1);
  if (ok && links) {
    open.href = links.intent;
    document.getElementById('openScheme').href = links.scheme;
    if (ios) { open.hidden = true; document.getElementById('openScheme').parentNode.hidden = true; }
  }
  else { open.hidden = true; document.getElementById('openScheme').parentNode.hidden = true; document.getElementById('broken').hidden = false; }
})();
window.addEventListener('hashchange', function () { location.reload(); });
