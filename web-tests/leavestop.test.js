'use strict';
// PERF14 (owner 2026-11-23: "I was already on the page and it was already loaded" but Back still reloads it): content.js stops the unfinished loads of a page when the person taps an ordinary link, so the engine can keep the page for Back.
// What is proved, in real headless Chromium with a fake extension API: the stop happens exactly for a plain same-tab link to another page, never when the page handled the click, never for a new tab / download / modifier key /
// same-page link / non-web link / playing media / a script-made click, never when Instant Back is off, at most once per page; the link's own navigation still happens; the page tells the app it stopped (pagehide report).
// Run: cd web-tests && npm test
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/usr/local/lib/node_modules_global/playwright')); }
const CONTENT = fs.readFileSync(path.join(__dirname, '..', 'geckoapp', 'src', 'main', 'assets', 'kestrel-shields', 'content.js'), 'utf8');
let browser;
before(async () => { browser = await chromium.launch(); });
after(async () => { await browser.close(); });

const LINKS = '<a id="plain" href="/b">b</a><a id="blank" href="/b" target="_blank">b</a><a id="dl" href="/b" download>b</a><a id="hash" href="/a#x">x</a><a id="mail" href="mailto:a@b.example">m</a>' +
  '<a id="handled" href="/b">h</a><video id="v" muted loop></video><a id="self" href="/b" target="_self">s</a><a id="off" href="/b">o</a>' +
  '<form id="f" action="/b" method="get"><input name="q" value="x"><button id="go" type="submit">go</button></form><form id="fb" action="/b" target="_blank"><button id="gob" type="submit">x</button></form>' +
  '<form id="fh" action="/b"><button id="goh" type="submit">h</button></form>';

/** A page at https://site.example/a with the links above; [bkm] is what the fake background page answers to {k:'bkm'} (1 = Instant Back on). window.stop is counted. */
async function site(bkm) {
  const context = await browser.newContext({ hasTouch: false, viewport: { width: 400, height: 700 } });
  await context.route('https://**/*', (r) => r.fulfill({ contentType: 'text/html', headers: { 'cache-control': 'no-store' }, body: '<!doctype html><html><head><title>t</title></head><body>' + LINKS + '<script>document.getElementById("handled").addEventListener("click", function (e) { e.preventDefault(); });document.getElementById("fh").addEventListener("submit", function (e) { e.preventDefault(); });</script></body></html>' }));
  const page = await context.newPage();
  await page.addInitScript((cfg) => {
    window.__msgs = []; window.__stops = 0;
    const note = (f) => { try { const o = JSON.parse(sessionStorage.getItem('kst') || '{"stops":0,"ph":[]}'); f(o); sessionStorage.setItem('kst', JSON.stringify(o)); } catch (e) { /* none */ } };
    const real = window.stop.bind(window);
    window.stop = function () { window.__stops++; note((o) => { o.stops++; }); return real(); };
    window.browser = { runtime: { sendMessage: (m) => { window.__msgs.push(m); if (m.k === 'ph') note((o) => { o.ph.push(m); }); if (m.k === 'bkm') return cfg.bkm === 'late' /* the app has not answered yet */ ? new Promise(function () {}) : Promise.resolve(cfg.bkm); return Promise.resolve(undefined); } } };
  }, { bkm });
  await page.addInitScript({ content: CONTENT });
  await page.goto('https://site.example/a');
  await page.waitForTimeout(150);                                    // the answer to {k:'bkm'} arrives
  return page;
}
const stops = (page) => page.evaluate(() => window.__stops);

test('PERF14: a plain link tap stops the unfinished loads once, and the link still opens the next page', async () => {
  const page = await site(1);
  await Promise.all([page.waitForURL('https://site.example/b'), page.click('#plain')]);
  assert.equal(page.url(), 'https://site.example/b', 'the navigation was not cancelled by the stop');
});

const saved = (page) => page.evaluate(() => JSON.parse(sessionStorage.getItem('kst') || '{"stops":0,"ph":[]}'));

test('PERF14: a click made by a script is never a person\'s tap', async () => {
  const page = await site(1);
  await page.evaluate(() => { document.getElementById('plain').addEventListener('click', function (e) { e.preventDefault(); }, true); });
  await page.evaluate(() => { document.getElementById('plain').dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })); });
  assert.equal(await stops(page), 0);
});

test('PERF14: never for a click the page handled, a new tab, a download, a modifier key, a place in the same page, a non-web link, or while a film plays', async () => {
  const cases = [['#handled', {}], ['#blank', {}], ['#dl', {}], ['#plain', { modifiers: ['Shift'] }], ['#plain', { modifiers: ['Control'] }], ['#hash', {}], ['#mail', {}]];
  for (const [sel, opt] of cases) {
    const page = await site(1);
    await page.evaluate(() => { document.body.addEventListener('click', function (e) { var a = e.target.closest && e.target.closest('a'); if (a && a.id !== 'handled') e.preventDefault(); }, false); });   // only to keep the test page from leaving
    await page.click(sel, opt).catch(() => {});
    assert.equal(await stops(page), 0, 'no stop for ' + sel + ' ' + JSON.stringify(opt));
    await page.context().close();
  }
  const page = await site(1);
  await page.evaluate(() => { const v = document.getElementById('v'); Object.defineProperty(v, 'paused', { value: false, configurable: true }); document.body.addEventListener('click', function (e) { e.preventDefault(); }, false); });
  await page.click('#plain').catch(() => {});
  assert.equal(await stops(page), 0, 'a playing film is never cut');
});

test('PERF14: with Instant Back off nothing is stopped; with it on, a link tap stops exactly once', async () => {
  const off = await site(0);
  await Promise.all([off.waitForURL('https://site.example/b'), off.click('#plain')]);
  assert.equal((await saved(off)).stops, 0);
  const on = await site(1);
  await Promise.all([on.waitForURL('https://site.example/b'), on.click('#plain')]);
  assert.equal((await saved(on)).stops, 1, 'one stop for the tap');
});

test('PERF14: the pagehide report carries st=1 when the stop was used and st=0 when not', async () => {
  const on = await site(1);
  await Promise.all([on.waitForURL('https://site.example/b'), on.click('#plain')]);
  const a = (await saved(on)).ph;
  assert.ok(a.length >= 1 && a[a.length - 1].st === 1, JSON.stringify(a));
  const off = await site(0);
  await Promise.all([off.waitForURL('https://site.example/b'), off.click('#plain')]);
  const b = (await saved(off)).ph;
  assert.ok(b.length >= 1 && b[b.length - 1].st === 0, JSON.stringify(b));
});

// NAV1 (owner 2026-12-01: "If i click a link or press back or do anything that is meant to load a different page, immediately stop loading the current page and go to the next page as quick as possible").
test('NAV1: a form the person sends stops the unfinished loads once, and the form still opens the next page', async () => {
  const page = await site(1);
  await Promise.all([page.waitForURL('https://site.example/b?q=x'), page.click('#go')]);
  assert.equal(page.url(), 'https://site.example/b?q=x', 'the form navigation was not cancelled by the stop');
  assert.equal((await saved(page)).stops, 1, 'one stop for the submit');
});

test('NAV1: never for a form the page handled or cancelled, a form for a new tab, or with Instant Back off', async () => {
  const handled = await site(1);
  await handled.click('#goh');
  assert.equal(await stops(handled), 0, 'a form the page handled itself');
  const blank = await site(1);
  await blank.click('#gob').catch(() => {});
  assert.equal(await stops(blank), 0, 'a form that opens another tab');
  const off = await site(0);
  await Promise.all([off.waitForURL('https://site.example/b?q=x'), off.click('#go')]);
  assert.equal((await saved(off)).stops, 0, 'Instant Back off');
  const twice = await site(1);
  await twice.evaluate(() => { document.getElementById('plain').addEventListener('click', function (e) { e.preventDefault(); }, true); });   // the page stays: only the stops are counted
  await twice.evaluate(() => { document.getElementById('f').addEventListener('submit', function (e) { e.preventDefault(); }, true); });
  await twice.click('#go');
  assert.equal(await stops(twice), 0, 'a submit that something in the page cancelled first does not stop');
});

test('NAV1: a tap in the first moments of a page, before the app has answered, stops the old page too (ON until the app says otherwise)', async () => {
  const early = await site('late');
  await Promise.all([early.waitForURL('https://site.example/b'), early.click('#plain')]);
  assert.equal((await saved(early)).stops, 1, 'the default is ON');
});

// IB2 (owner 2026-12-24: Back must show the last two pages live, at once): the helper extension kestrel-back stops the page's network itself, at the engine's own moment.
test('IB2: when the app says that the helper runs (2), the page\'s script stops nothing and says so in its report', async () => {
  const page = await site(2);
  await Promise.all([page.waitForURL('https://site.example/b'), page.click('#plain')]);
  const s = await saved(page);
  assert.equal(s.stops, 0, 'no stop by the page script');
  assert.equal(s.ph[s.ph.length - 1].st, 2, JSON.stringify(s.ph));
});

test('IB2: without the helper a page that came back with Back is stopped again when it is left again (it was once per page for ever)', async () => {
  const page = await site(1);
  await page.evaluate(() => { document.getElementById('f').addEventListener('click', function (e) { e.stopPropagation(); }, true); window.addEventListener('click', function (e) { if (window.__hold) e.preventDefault(); }, false); });
  await page.evaluate(() => { window.__hold = true; });
  await page.click('#plain');                                        // the page stays (it cancelled the tap after our listener)
  assert.equal(await stops(page), 1);
  await page.click('#plain');
  assert.equal(await stops(page), 1, 'still once per visit');
  await page.evaluate(() => { window.dispatchEvent(new PageTransitionEvent('pageshow', { persisted: true })); });
  await page.click('#plain');
  assert.equal(await stops(page), 2, 'and again after the page came back');
});

// LV1: what a page does whose load the APP stopped. The engine's own facts (read in its source, seen in the lab): a stopped page has `readyState` complete and never gets a `load` event; if its text was cut, the end-of-text event
// comes after that. Chromium stops differently, so the page's state is acted out here: `readyState` is ours, a picture that never comes holds the real `load` event back.
async function cutPage(body, prefix) {
  const context = await browser.newContext({ viewport: { width: 400, height: 700 } }), asked = [];
  await context.route('https://**/*', (r) => {
    const u = new URL(r.request().url()); asked.push(u.pathname);
    if (u.pathname === '/hang.png' || u.pathname === '/late.js') return;                                              // on its way for ever
    if (u.pathname === '/pic.png' || u.pathname.startsWith('/cut-')) return r.abort();                                                                  // cut
    return r.fulfill({ contentType: u.pathname.endsWith('.js') ? 'text/javascript' : 'text/html', body: u.pathname.endsWith('.js') ? '1' : '<!doctype html><title>t</title><body>' + (prefix || '') + '<p>text</p>' + body + '<img src="/hang.png">' });
  });
  const page = await context.newPage();
  await page.addInitScript(() => {
    window.__msgs = []; window.browser = { runtime: { sendMessage: (m) => { window.__msgs.push(m); return Promise.resolve(m.k === 'cv' ? window.__seen : undefined); } } };
    window.__rs = ''; window.__vs = 'visible';
    const real = Object.getOwnPropertyDescriptor(Document.prototype, 'readyState').get;
    Object.defineProperty(document, 'readyState', { get: () => window.__rs || real.call(document) }); Object.defineProperty(document, 'visibilityState', { get: () => window.__vs });
    window.__stopped = () => { window.__rs = 'complete'; document.dispatchEvent(new Event('readystatechange')); };
    window.__see = (v) => { window.__vs = v; document.dispatchEvent(new Event('visibilitychange')); };
    window.__back = () => window.dispatchEvent(new PageTransitionEvent('pageshow', { persisted: true }));
  });
  await page.addInitScript({ content: CONTENT });
  await page.goto('https://site.example/page', { waitUntil: 'commit' });
  await page.waitForTimeout(300);
  return { page, context, count: (p) => asked.filter((x) => x === p).length, sent: (k) => page.evaluate((kk) => window.__msgs.filter((m) => m.k === kk), k) };
}

test('LV1: only pictures are missing when Home comes: the app is told so, and they are asked for again in place when the PERSON sees the page again, not when it only becomes visible under the next page', async () => {
  const c = await cutPage('<img src="/pic.png"><script src="/a.js"></script>');
  await c.page.evaluate(() => { window.__loads = 0; window.addEventListener('load', () => { window.__loads++; }); window.__stopped(); window.__see('hidden'); });
  assert.deepEqual((await c.sent('ct')).map((m) => m.w), [1]);
  assert.equal(c.count('/pic.png'), 1, 'nothing while it rests');
  await c.page.evaluate(() => { window.__see('visible'); }); await c.page.waitForTimeout(200);
  assert.equal((await c.sent('cv')).length, 1, 'it asks'); assert.equal(c.count('/pic.png'), 1, 'another page is on its way over it: nothing is asked for');
  await c.page.evaluate(() => { window.__see('hidden'); window.__seen = 1; window.__see('visible'); }); await c.page.waitForTimeout(200);
  assert.equal(c.count('/pic.png'), 2); assert.equal(c.count('/page'), 1, 'not loaded again');
  // the engine never sends `load` for a load that was stopped: the page gets it when its pictures have ended ("/hang.png" never does: it is taken away here)
  assert.equal(await c.page.evaluate(() => window.__loads), 0); await c.page.evaluate(() => { document.querySelector('img[src="/hang.png"]').remove(); }); await c.page.waitForTimeout(500);
  assert.equal(await c.page.evaluate(() => window.__loads), 1); assert.deepEqual([...new Set((await c.sent('ct')).map((m) => m.w))], [1, 2]);   // (it says "only pictures" each time it is hidden right after the stop)
  await c.context.close();
});

test('LV1: Home pressed again while the missing pictures are being asked for: they are asked for once more when the page is back, by Back from Home and by Back from another page', async () => {
  for (const way of ['Back from Home', 'Back from another page']) {
    const c = await cutPage(''), pics = () => c.count('/hang.png');
    await c.page.evaluate(() => { window.__loads = 0; window.addEventListener('load', () => { window.__loads++; }); window.stop(); window.__stopped(); window.__see('hidden'); }); assert.equal(pics(), 1);
    await c.page.evaluate(() => { window.__seen = 1; window.__see('visible'); }); await c.page.waitForTimeout(150); assert.equal(pics(), 2, 'asked for again');
    await c.page.evaluate(() => { window.stop(); window.__see('hidden'); }); await c.page.waitForTimeout(600);        // (its timers go on for a moment while it is still hidden: the helper has released them, or the engine is about to show it)
    assert.equal(await c.page.evaluate(() => window.__loads), 0, 'pictures that were stopped have not come'); assert.deepEqual((await c.sent('ct')).filter((m) => m.w === 2), []);
    await c.page.evaluate((w) => { if (w === 'Back from Home') window.__see('visible'); else { window.__vs = 'visible'; window.__back(); } }, way); await c.page.waitForTimeout(150);
    assert.equal(pics(), 3, way); await c.context.close();
  }
});

test('LV1: a picture that was cut after its first bytes says that it is complete and has a size, one that was to replace another never says that it is complete: both are asked for again; one that has come is not, and the page gets its load event only when all are there', async () => {
  const c = await cutPage('<img id="ok" src="data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7"><img id="swap" src="/pic.png">');
  await c.page.evaluate(() => { window.__loads = 0; window.addEventListener('load', () => { window.__loads++; }); window.stop(); window.__stopped(); window.__see('hidden');
    const swap = document.getElementById('swap'); Object.defineProperty(swap, 'complete', { get: () => false });
    const half = document.querySelector('img[src="/hang.png"]'), ok = document.getElementById('ok'); Object.defineProperty(half, 'naturalWidth', { get: () => 5 }); Object.defineProperty(half, 'currentSrc', { get: () => 'https://site.example/hang.png' });   // (as Firefox's engine does: Chromium has no address while it asks again)
    window.__asked = []; for (const i of [half, ok, swap]) { const set = i.setAttribute; i.setAttribute = function (n, v) { window.__asked.push(i.id || 'half'); set.call(i, n, v); }; } });
  assert.equal(c.count('/hang.png'), 1);
  for (const n of [2, 3]) {                                                                                             // (the second time it was cut while it was being asked for again)
    await c.page.evaluate(() => { window.__seen = 1; window.__see('visible'); }); await c.page.waitForTimeout(400);
    assert.equal(c.count('/hang.png'), n); assert.equal(await c.page.evaluate(() => window.__loads), 0, 'not whole yet');
    await c.page.evaluate(() => { window.stop(); window.__see('hidden'); }); await c.page.waitForTimeout(300);
  }
  assert.deepEqual((await c.page.evaluate(() => window.__asked)).sort(), ['half', 'half', 'swap', 'swap']);
  await c.page.evaluate(() => { window.__vs = 'visible'; window.__back(); }); await c.page.waitForTimeout(150);
  assert.deepEqual((await c.page.evaluate(() => window.__asked)).sort(), ['half', 'half', 'half', 'swap', 'swap'], 'Back from another page: the Back helper has asked for that one'); await c.context.close();
});

test('LV1: pictures with srcset and in <picture> are asked for again, too (Firefox loads nothing when srcset is set to the value it has)', async () => {
  const kinds = { '/cut-b.png': '<img src="/cut-b1.png" srcset="/cut-b.png 1x">', '/cut-c.png': '<img src="/cut-c1.png" srcset="/cut-c.png 400w, /cut-c2.png 800w" sizes="100vw">', '/cut-d.png': '<img srcset="/cut-d.png 1x">', '/cut-e.png': '<picture><source srcset="/cut-e.png"><img src="/cut-e1.png"></picture>', '/cut-f.png': '<picture><source srcset="/cut-f.png"><img src="/cut-f1.png" srcset="/cut-f1.png 1x"></picture>' };
  for (const way of ['Back from Home', 'Back from another page']) {
    const c = await cutPage(Object.values(kinds).join(''));
    await c.page.evaluate(() => { const set = Element.prototype.setAttribute; Element.prototype.setAttribute = function (n, v) { if (this.localName === 'img' && n === 'srcset' && this.getAttribute('srcset') === String(v)) return; set.call(this, n, v); };
      window.stop(); window.__stopped(); window.__see('hidden'); });
    await c.page.evaluate((w) => { window.__seen = 1; if (w === 'Back from Home') window.__see('visible'); else { window.__vs = 'visible'; window.__back(); } }, way); await c.page.waitForTimeout(200);
    for (const p of Object.keys(kinds)) assert.equal(c.count(p), 2, way + ' ' + p);
    await c.context.close();
  }
});

test('LV1: Home a second time while the missing pictures come, then a new page and Back: they are asked for again also when the page has added a script of its own meanwhile', async () => {
  for (const added of ['/a.js', '/pic.png']) {
    const c = await cutPage('');
    await c.page.evaluate(() => { Object.defineProperty(document.querySelector('img'), 'currentSrc', { get: () => 'https://site.example/hang.png' }); window.stop(); window.__stopped(); window.__see('hidden'); window.__seen = 1; window.__see('visible'); }); await c.page.waitForTimeout(150); assert.equal(c.count('/hang.png'), 2);
    await c.page.evaluate((a) => { const s = document.createElement('script'); s.src = a; document.body.appendChild(s); }, added); await c.page.waitForTimeout(100);
    await c.page.evaluate(() => { window.__seen = 0; window.stop(); window.__see('hidden'); window.__vs = 'visible'; window.__back(); }); await c.page.waitForTimeout(150);
    assert.deepEqual((await c.sent('bf')).map((m) => m.c), [1]); assert.equal(c.count('/hang.png'), 3, added); await c.context.close();
  }
});

test('LV1: a web font that the stop cut is a hole (the engine never asks for it again); one the page does not use is not', async () => {
  const face = '<style>@font-face{font-family:LF;src:url("/hang.png")}</style>';
  for (const [html, w] of [[face + '<p style="font-family:LF">letters</p>', 0], [face, 1]]) {
    const c = await cutPage(html); await c.page.evaluate(() => { window.__stopped(); window.__see('hidden'); }); assert.deepEqual((await c.sent('ct')).map((m) => m.w), [w]); await c.context.close();
  }
});

test('LV1: a deferred script that the stop cut is a hole also when the page works for long at its end-of-text event; a style that the stop cut is one, too', async () => {
  // the engine's order: `error` of the cut script, the end of the text with the page's own work, and only then "complete"
  const slow = '<script>document.addEventListener("DOMContentLoaded", function () { var e = performance.now() + 160; while (performance.now() < e); setTimeout(window.__stopped, 0); });</script>';
  const c = await cutPage('', slow); await c.page.waitForTimeout(400); await c.page.evaluate(() => { window.__see('hidden'); });
  assert.deepEqual((await c.sent('ct')).map((m) => m.w), [0]); await c.context.close();
  const s = await cutPage('<link rel="stylesheet" href="/late.js">'); await s.page.evaluate(() => { window.__stopped(); window.__back(); });
  assert.deepEqual((await s.sent('bf')).map((m) => m.c), [2]); await s.context.close();
});

test('LV1: a script, a style or a player is missing: the app is told that there is more to it, also when Back brings the page back', async () => {
  for (const hole of ['<script async src="/late.js"></script>', '<iframe allowfullscreen src="/hang.png"></iframe>']) {
    const c = await cutPage(hole);
    await c.page.evaluate(() => { window.__stopped(); window.__see('hidden'); });
    assert.deepEqual((await c.sent('ct')).map((m) => m.w), [0], hole);
    await c.page.evaluate(() => { window.__see('visible'); window.__back(); });
    await c.page.waitForTimeout(200);
    assert.deepEqual((await c.sent('bf')).map((m) => m.c), [2], hole);
    assert.equal(c.count('/page'), 1, 'the app decides (it knows whether it was the one that stopped the page)');
    await c.context.close();
  }
});

test('LV1: what never loads by itself is no hole: an old browser\'s script, a data block, a style for paper', async () => {
  const c = await cutPage('<script nomodule src="/n.js"></script><script type="text/template" src="/t.js"></script><script src="/a.js"></script>');
  await c.page.evaluate(() => { window.__stopped(); window.__back(); });
  assert.deepEqual((await c.sent('bf')).map((m) => m.c), [1]);
  await c.context.close();
});

test('LV1: a page that was left in the middle of its own text says so when Back has brought it (the engine tells such a page nothing), whoever stopped it; a whole page does not', async () => {
  // acted out: the stop comes while the text is still coming (the end of the text follows from it), then the page is kept and brought back without a word
  const half = '<script>window.__stopped(); document.addEventListener("DOMContentLoaded", function () { window.dispatchEvent(new PageTransitionEvent("pagehide", { persisted: true })); });</script>';
  const c = await cutPage('', half);
  await c.page.waitForTimeout(300);
  assert.deepEqual((await c.sent('bf')).map((m) => [m.c, m.ps]), [[3, 1]]); assert.equal(c.count('/page'), 1, 'the app loads it again');
  const gone = await cutPage('', half.replace('persisted: true', 'persisted: false'));
  await gone.page.waitForTimeout(300); assert.equal((await gone.sent('bf')).length, 0, 'not kept');
  const w = await cutPage('');
  await w.page.evaluate(() => { window.dispatchEvent(new Event('load')); window.__rs = 'complete'; window.dispatchEvent(new PageTransitionEvent('pagehide', { persisted: true })); window.__back(); });
  await w.page.waitForTimeout(200);
  assert.equal(w.count('/page'), 1); assert.deepEqual((await w.sent('bf')).map((m) => m.c), [0]); assert.equal((await w.sent('ct')).length, 0);
  await c.context.close(); await gone.context.close(); await w.context.close();
});
