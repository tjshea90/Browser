// IB2 lab only (tools/emu/ib2lab.py --patch copies this into the extension on the lab runner; it is never part of the app): tells the lab server where a page's links are and what kind of show every page had.
(function () {
  try {
    if (window.top !== window) return;
    var tok = Math.random().toString(36).slice(2, 9), n = 0;
    function say(m) { m.k = 'ib2'; m.tok = tok; m.url = location.href.slice(0, 300); m.rs = document.readyState; try { browser.runtime.sendMessage(m).then(function (r) { if (r && r.scroll) window.scrollBy(0, r.scroll); }, function () {}); } catch (e) { /* gone */ } }
    function links() {
      if (document.visibilityState !== 'visible') return;
      var out = [], as = document.querySelectorAll('a[href]'), w = window.innerWidth, h = window.innerHeight, i;
      for (i = 0; i < as.length && out.length < 60; i++) {
        var a = as[i]; if (!/^https?:/.test(a.href)) continue;
        var rs = a.getClientRects(), r = rs[0]; if (!r || r.width < 20 || r.height < 10) continue;
        var x = r.left + r.width / 2, y = r.top + r.height / 2;
        if (x < 4 || y < 40 || x > w - 4 || y > h - 60) continue;
        var e = document.elementFromPoint(x, y); if (!e || !(a === e || a.contains(e))) continue;
        out.push([a.href.slice(0, 300), Math.round(x), Math.round(y), a.getAttribute('target') || '', (a.textContent || '').trim().slice(0, 40)]);
      }
      say({ t: 'links', l: out, dpr: window.devicePixelRatio, iw: w, ih: h, y: Math.round(window.scrollY), sh: document.documentElement.scrollHeight });
    }
    window.addEventListener('pageshow', function (e) { n++; say({ t: 'show', ps: e.persisted ? 1 : 0, n: n, y: Math.round(window.scrollY), nt: ((performance.getEntriesByType('navigation')[0] || {}).type || '') }); setTimeout(links, 1500); });
    window.addEventListener('pagehide', function (e) { say({ t: 'hide', ps: e.persisted ? 1 : 0, n: n }); });
    setInterval(links, 2000);
    say({ t: 'start' });
  } catch (e) { /* lab only */ }
})();
