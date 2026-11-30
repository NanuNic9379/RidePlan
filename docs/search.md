---
title: Search
---

# Search the handbook

<p><label for="q">Type a word or two (for example <em>offline</em>, <em>release</em>, <em>private zone</em>).</label></p>
<input id="q" type="search" autocomplete="off" placeholder="Search" disabled>
<ul id="results"></ul>
<p id="status">Search needs JavaScript. Without it, use the <a href="{{ '/' | relative_url }}">handbook index</a>.</p>

<script>
(function () {
  var box = document.getElementById('q');
  var list = document.getElementById('results');
  var status = document.getElementById('status');
  var pages = [];
  function show() {
    var words = box.value.toLowerCase().split(/\s+/).filter(Boolean);
    list.textContent = '';
    if (!words.length) { status.textContent = pages.length + ' pages indexed.'; return; }
    var hits = pages.map(function (p) {
      var hay = (p.title + ' ' + p.text).toLowerCase();
      var score = 0;
      for (var i = 0; i < words.length; i++) {
        if (hay.indexOf(words[i]) < 0) return null;
        if (p.title.toLowerCase().indexOf(words[i]) >= 0) score += 10;
        score += hay.split(words[i]).length - 1;
      }
      return { p: p, score: score };
    }).filter(Boolean).sort(function (a, b) { return b.score - a.score; }).slice(0, 25);
    status.textContent = hits.length ? hits.length + ' result(s).' : 'Nothing found.';
    hits.forEach(function (h) {
      var li = document.createElement('li');
      var a = document.createElement('a');
      a.href = h.p.url;
      a.textContent = h.p.title;
      var small = document.createElement('small');
      var at = h.p.text.toLowerCase().indexOf(words[0]);
      small.textContent = h.p.text.substr(Math.max(0, at - 40), 140);
      li.appendChild(a);
      li.appendChild(small);
      list.appendChild(li);
    });
  }
  fetch('{{ "/search.json" | relative_url }}').then(function (r) { return r.json(); }).then(function (data) {
    pages = data;
    box.disabled = false;
    box.addEventListener('input', show);
    show();
  }).catch(function () { status.textContent = 'The search index could not be loaded.'; });
})();
</script>
