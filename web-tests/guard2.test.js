'use strict';
// guard-main.js (the pop-up and forced-redirect guard) in real headless Chromium, with the situations movie sites create. The script is plain DOM code that behaves the same in Gecko; what only the real
// browser can show (world MAIN registration, GeckoView's own pop-up rules) is checked on the emulator. Run: cd web-tests && npm test
// The second half of guard.test.js (the sign-in windows, LDR2): one file needed 58 of the 60 seconds a file may take.
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/usr/local/lib/node_modules_global/playwright')); }

const GUARD = fs.readFileSync(path.join(__dirname, '..', 'geckoapp', 'src', 'main', 'assets', 'kestrel-shields', 'guard-main.js'), 'utf8');
let browser;
before(async () => { browser = await chromium.launch(); });
after(async () => { await browser.close(); });

const AD = 'https://ads.example/landing?x=1';
const TARGET = '<!doctype html><title>opened</title><body>opened</body>';

/** A page at https://movie.example/ with the guard installed before any page script runs. [opts.embed]: the HTML served for https://player.example/embed (an embedded player in a cross-origin frame). */
async function open(body, opts) {
  opts = opts || {};
  const context = await browser.newContext();
  await context.route('https://**/*', (r) => {
    const u = new URL(r.request().url());
    if (u.hostname === 'movie.example' && u.pathname === '/') return r.fulfill({ contentType: 'text/html', body: `<!doctype html><html><head><title>movie</title></head><body style="margin:0">${body}</body></html>` });
    if (u.hostname === 'player.example' && u.pathname === '/embed') return r.fulfill({ contentType: 'text/html', body: `<!doctype html><html><body style="margin:0">${opts.embed || ''}</body></html>` });
    return r.fulfill({ contentType: 'text/html', body: TARGET });
  });
  const page = await context.newPage();
  await page.addInitScript({ content: GUARD });
  await page.addInitScript(() => {
    window.__notes = [];
    document.addEventListener('__kst_pop_v1', (e) => window.__notes.push(String(e.detail)), true);
  });
  if (opts.off) await page.addInitScript(() => { document.dispatchEvent(new CustomEvent('__kst_cfg_v1', { detail: '0' })); });
  // what content.js tells every frame: the guard applies, and the TOP page's host (the frames of an embedded player judge "same site" against it)
  else await page.addInitScript((top) => { document.dispatchEvent(new CustomEvent('__kst_cfg_v1', { detail: '1|' + top })); }, opts.top || 'movie.example');
  await page.goto('https://movie.example/');
  page.popups = [];
  context.on('page', (p) => page.popups.push(p));
  return page;
}
const settle = (ms) => new Promise((r) => setTimeout(r, ms || 600));
// what the guard REFUSED (the 'tap|...' reports of real taps are checked on their own below)
const notes = (page) => page.evaluate(() => window.__notes.filter((n) => n.indexOf('tap|') !== 0));
const taps = (page) => page.evaluate(() => window.__notes.filter((n) => n.indexOf('tap|') === 0));

const STUB_PLAY = 'HTMLMediaElement.prototype.play = function () { window.__plays = (window.__plays || 0) + 1; return Promise.resolve(); };';
const plays = (page) => page.evaluate(() => window.__plays || 0);
const real = (page) => page.evaluate(() => window.__real || 0);


// ---- LDR2 (the owner's diagnostics of 2026-12-29): sign-in pages, and windows that are opened empty and get their address later
const BUTTON = (js) => `<button style="width:200px;height:60px" onclick="${js}">Connect</button>`;
const press = (page) => page.mouse.click(50, 30);
const opened = async (page, js) => { const p = page.waitForEvent('popup', { timeout: 4000 }); await press(page); const w = await p; await w.waitForURL((u) => u.href !== 'about:blank', { timeout: 4000 }).catch(() => {}); return w; };

test('LDR2: a sign-in window is known by what its address says (its host, or an OAuth request), not only by a short list of names', async () => {
  for (const u of ['https://login.site.example/start', 'https://accounts.shop.example/', 'https://gitlab.example/oauth/authorize?client_id=1&redirect_uri=https%3A%2F%2Fmovie.example%2Fcb&response_type=code']) {
    const page = await open(BUTTON(`window.open('${u}')`));
    const w = await opened(page);
    assert.equal(w.url(), u);
    assert.deepEqual(await notes(page), [], u);
  }
  for (const u of ['https://ads.example/login?x=1', 'https://my-login.example/', 'https://ads.example/r?u=https%3A%2F%2Fa.example%3Fclient_id%3D1%26redirect_uri%3D2']) {
    const page = await open(BUTTON(`window.open('${u}')`));
    await press(page); await settle(300);
    assert.equal(page.popups.length, 0, u);
    assert.deepEqual(await notes(page), ['open|' + u]);
  }
});

test('LDR2: a sign-in link the page makes and clicks itself after a real press goes ahead (same tab); with no press behind it, it is refused as before', async () => {
  const js = "var a=document.createElement('a'); a.href='https://login.site.example/start'; document.body.appendChild(a); a.click();";
  const page = await open(BUTTON(js));
  await press(page);
  await page.waitForURL('https://login.site.example/start', { timeout: 4000 });
  const page2 = await open(`<script>setTimeout(function () { ${js} }, 50);</script>`);
  await settle(400);
  assert.equal(page2.url(), 'https://movie.example/');
  assert.deepEqual(await notes(page2), ['redirect|https://login.site.example/start']);
});

test('LDR2: mail on the web may open the links of a letter from its own script; a window without a press is refused there too', async () => {
  const page = await open(BUTTON("window.open('https://news.example/story')"), { top: 'mail.google.com' });
  const w = await opened(page);
  assert.equal(w.url(), 'https://news.example/story');
  const page2 = await open("<script>window.open('https://news.example/story')</script>", { top: 'mail.google.com' });
  await settle(300);
  assert.equal(page2.popups.length, 0);
});

test('LDR2: a window opened empty gets its address from the server a moment later: it opens then, for a sign-in page and for a page of the same site, however the page writes the address', async () => {
  for (const set of ["w.location.href=u", "w.location=u", "w.location.assign(u)", "w.location.replace(u)", "w.document.location=u", "w.document.location.href=u", "w.window.location.href=u"]) {
    const page = await open(BUTTON(`var u='https://checkout.shop.example/pay/1'; var w=window.open('about:blank','_blank'); w.document.write('Loading'); w.document.body.style.margin='0'; w.document.body.appendChild(w.document.createElement('p')); setTimeout(function(){ ${set}; }, 400);`));
    const w = await opened(page);
    assert.equal(w.url(), 'https://checkout.shop.example/pay/1', set);
    assert.deepEqual(await notes(page), [], set);
  }
  const page = await open(BUTTON("var w=window.open('about:blank'); setTimeout(function(){ w.location.href='/receipt'; }, 2200);"));      // (2.2 s: later than the 1.5 s a window opened with its address has)
  const w = await opened(page);
  assert.equal(w.url(), 'https://movie.example/receipt');
  assert.equal(page.popups.length, 1);
});

test('LDR2: an empty window by its other spellings (no address, an empty one, a name): the same; a page may still ask for a window it has open by its name', async () => {
  for (const a of ["", "''", "null", "undefined,'auth0','popup,width=400'", "'','auth'"]) {
    const page = await open(BUTTON(`var w=window.open(${a}); setTimeout(function(){ w.location.href='https://login.site.example/start'; }, 200);`));
    const w = await opened(page);
    assert.equal(w.url(), 'https://login.site.example/start', a);
    assert.deepEqual(await notes(page), [], a);
  }
  const page = await open(BUTTON("window.n=(window.n||0)+1; if (window.n===1) window.open('/help','help'); else { var w=window.open('','help'); window.__same=w.location.pathname; w.location.href='/help2'; }"));
  const pop = await opened(page);
  await pop.waitForLoadState();
  await page.bringToFront(); await press(page);
  await pop.waitForURL('https://movie.example/help2', { timeout: 4000 });
  assert.equal(await page.evaluate(() => window.__same), '/help', 'the page got the window it already had');
  assert.equal(page.popups.length, 1);
});

test('LDR2: a sign-in reads its answer from the window it opened, when that is back on the page\'s own site (location.hash, search, pathname)', async () => {
  const page = await open(BUTTON("window.w=window.open('about:blank'); setTimeout(function(){ window.w.location.assign('https://login.site.example/start'); }, 100);"));
  const pop = await opened(page);
  await pop.waitForLoadState();
  assert.equal(await page.evaluate(() => { try { return String(window.w.location.href); } catch (e) { return e.name; } }), 'SecurityError', 'as in any browser while it is on the other site');
  await pop.evaluate(() => { location.href = 'https://movie.example/cb?state=7#code=42'; });       // (the page itself goes back, as a sign-in does: an address the test's driver opens would cut the tie between the windows)
  await pop.waitForURL('https://movie.example/cb?state=7#code=42', { timeout: 4000 });
  assert.deepEqual(await page.evaluate(() => [window.w.location.hash, window.w.location.search, window.w.location.pathname, window.w.location.href]), ['#code=42', '?state=7', '/cb', 'https://movie.example/cb?state=7#code=42']);
});

test('LDR2: a late address is read like the engine reads it, from the page\'s <base>', async () => {
  const page = await open("<base href='https://movie.example/app/'>" + BUTTON("var w=window.open('about:blank'); setTimeout(function(){ w.location.href='pay'; }, 100);"));
  const w = await opened(page);
  assert.equal(w.url(), 'https://movie.example/app/pay');
});

test('LDR2: nothing opens before the address is known, and an advertisement gets no window this way: the icon is told the real address', async () => {
  const page = await open(BUTTON(`var w=window.open('about:blank'); setTimeout(function(){ w.location.href='${AD}'; }, 300);`));
  await press(page); await settle(150);
  assert.equal(page.popups.length, 0);
  assert.deepEqual(await notes(page), []);
  await settle(700);
  assert.equal(page.popups.length, 0);
  assert.equal(page.url(), 'https://movie.example/');
  assert.deepEqual(await notes(page), ['open|' + AD]);
});

test('LDR2: the page can go on using the window it was given: is it closed, close it, send it a message, move it on', async () => {
  const page = await open(BUTTON("window.w=window.open('about:blank','_blank'); window.w.opener=null; setTimeout(function(){ window.w.location.href='/a'; }, 100);"));
  const pop = await opened(page);
  await pop.waitForLoadState();
  assert.equal(await pop.evaluate(() => window.opener), null, 'the page gave up the tie to the new window before it was opened');
  assert.equal(await page.evaluate(() => window.w.closed), false);
  await pop.evaluate(() => { window.__got = null; window.addEventListener('message', (e) => { window.__got = e.data; }); });
  await page.evaluate(() => window.w.postMessage('hello', '*')); await settle(200);
  assert.equal(await pop.evaluate(() => window.__got), 'hello');
  await page.evaluate(() => { window.w.location.href = '/b'; });
  await pop.waitForURL('https://movie.example/b', { timeout: 4000 });
  assert.equal(await page.evaluate(() => window.w.location.href), 'https://movie.example/b');
  await page.evaluate(() => window.w.close()); await settle(300);
  assert.equal(pop.isClosed(), true);
  assert.equal(await page.evaluate(() => window.w.closed), true);
  assert.equal(page.popups.length, 1);
});

test('LDR2: an empty window with no press behind it, one the page closes again, and one that never gets an address open nothing', async () => {
  const none = await open("<script>var w=window.open('about:blank'); w.location.href='https://login.site.example/';</script>");
  const shut = await open(BUTTON("var w=window.open('about:blank'); w.close(); setTimeout(function(){ w.location.href='/late'; }, 100);"));
  await press(shut);
  const never = await open(BUTTON("window.open('about:blank').document.write('print me')"));
  await press(never);
  await settle(700);
  assert.deepEqual(await notes(none), ['open|about:blank']);
  assert.deepEqual(await notes(shut), []);
  assert.deepEqual(await notes(never), []);
  await settle(4800);
  assert.deepEqual(await notes(never), ['open|about:blank'], 'said once, 5 s after the press');
  assert.equal(none.popups.length + shut.popups.length + never.popups.length, 0);
});

test('LDR2: an address that comes more than 5 s after the press opens nothing by itself; the icon is told it', async () => {
  const page = await open(BUTTON("var w=window.open('about:blank'); setTimeout(function(){ w.location.href='/late'; }, 5300);"));
  await press(page); await settle(5900);
  assert.equal(page.popups.length, 0);
  assert.deepEqual(await notes(page), ['open|about:blank', 'open|https://movie.example/late']);
});

test('LDR2: a press on a player: an empty window still opens nothing of the same site (a movie site\'s redirector) and the video still starts; a sign-in page may open', async () => {
  const VIDEO = (u) => `<video id="v" src="https://movie.example/clip.mp4" style="width:300px;height:200px;background:#000"></video><script>${STUB_PLAY}
    var first = true; document.addEventListener('click', function () { if (first) { first = false; var w = window.open('about:blank', '_blank'); setTimeout(function () { w.location.href = '${u}'; }, 700); } }, true);</script>`;
  const page = await open(VIDEO('https://movie.example/out?to=ad'));
  await page.mouse.click(100, 100); await settle(1500);
  assert.equal(page.popups.length, 0);
  assert.deepEqual(await notes(page), ['open|about:blank', 'open|https://movie.example/out?to=ad']);
  assert.equal(await plays(page), 1, 'one press started the video, once');
  const page2 = await open(VIDEO('https://login.site.example/'));
  await page2.mouse.click(100, 100); await settle(1500);
  assert.equal(page2.popups.length, 1);
});
