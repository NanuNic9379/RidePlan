// Builds the links that open the RidePlan app from a web page (#388). Plain JS, no libraries.
// Chrome on Android ignores a custom-scheme link that is not tied to the exact tap, and recent versions
// show nothing; its documented way is an intent:// URL. The payload travels in the query ("?d="), never in
// a "#fragment": in an intent URL "#Intent;..." ends the address, so a fragment would be cut or lost.
(function (root) {
  var PACKAGE = 'io.github.nanunic9379.rideplan';
  var FALLBACK = 'https://github.com/NanuNic9379/RidePlan/releases/latest';

  /** host: "r" (a ride) or "group"; data: the base64url payload (only A-Z a-z 0-9 - _). */
  function appLinks(host, data) {
    if (!/^(r|group)$/.test(host) || !/^[A-Za-z0-9_-]+$/.test(data)) return null;
    var query = host + '?d=' + data;
    return {
      scheme: 'rideplan://' + query,
      intent: 'intent://' + query + '#Intent;scheme=rideplan;package=' + PACKAGE +
        ';S.browser_fallback_url=' + encodeURIComponent(FALLBACK) + ';end'
    };
  }

  var api = { appLinks: appLinks, PACKAGE: PACKAGE, FALLBACK: FALLBACK };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.AppLink = api;
})(typeof window !== 'undefined' ? window : globalThis);
