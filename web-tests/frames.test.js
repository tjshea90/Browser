'use strict';
// VF1d (owner 2026-12-04: a web video must stay in the website until he presses full screen; Kestrel's player may take it, never full screen by itself): the content-script half of placing a film that sits in a FRAME.
// Real headless Chromium with the page's scripts as the extension loads them (vfind.js, content.js, gate-main.js; a fake extension API). Covers: the top page's answer to `fbox` (where the frame's content box is),
// the frame's own numbers (a frame in a frame is never placed, a scrolling frame does not follow the page). The joining of both is background.test.js. Run: cd web-tests && npm test
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/usr/local/lib/node_modules_global/playwright')); }

const SHIELDS = path.join(__dirname, '..', 'geckoapp', 'src', 'main', 'assets', 'kestrel-shields');
const read = (f) => fs.readFileSync(path.join(SHIELDS, f), 'utf8');
const VFIND = read('vfind.js'), CONTENT = read('content.js'), GATE = read('gate-main.js');
let browser;
before(async () => { browser = await chromium.launch({ args: ['--autoplay-policy=no-user-gesture-required'] }); });
after(async () => { await browser.close(); });

const GUARD_HO = { on: true, top: 'site.example', gt: true, ho: true };
/** pages: path -> html of the body. Every frame gets the same fake extension API; its message listeners are kept (window.__listeners) so that the test can play the background page. */
async function open(pages) {
  const context = await browser.newContext({ hasTouch: false });
  await context.route('https://**/*', (r) => {
    const u = new URL(r.request().url());
    if (u.pathname.endsWith('.mp4')) return r.fulfill({ status: 200, contentType: 'video/mp4', body: Buffer.alloc(2000) });
    const html = pages[u.pathname] !== undefined ? pages[u.pathname] : '';
    return r.fulfill({ contentType: 'text/html', body: `<!doctype html><html><head><title>t</title></head><body style="margin:0">${html}</body></html>` });
  });
  const page = await context.newPage();
  await page.addInitScript(({ g }) => {
    window.__msgs = []; window.__listeners = []; window.__nativePlay = HTMLMediaElement.prototype.play;
    window.browser = { runtime: {
      sendMessage: (m) => {
        window.__msgs.push(m);
        if (m && m.k === 'guard') return Promise.resolve(g);
        if (m && m.k === 'vhand') return Promise.resolve({ h: 1 });
        return Promise.resolve(undefined);
      },
      onMessage: { addListener(f) { window.__listeners.push(f); } },
    } };
  }, { g: GUARD_HO });
  await page.addInitScript({ content: VFIND });
  await page.addInitScript({ content: CONTENT });
  await page.addInitScript({ content: `(function(){var b=window.browser;try{delete window.browser;}catch(e){window.browser=undefined;}${GATE};window.browser=b;})();` });
  await page.goto('https://site.example/');
  await page.waitForTimeout(400);
  return page;
}
/** what the top page's content script answers to the background page's `fbox` question */
const fbox = (page, u) => page.evaluate(async (url) => {
  for (const f of window.__listeners) { const r = f({ k: 'fbox', u: url }); if (r && typeof r.then === 'function') return await r; }
  return 'no answer';
}, u);
const FILM = '<div id="player" style="position:relative;width:320px;height:180px"><video id="v" src="https://cdn.example/a.mp4" style="display:block;width:320px;height:180px"></video><button id="btn" style="position:absolute;left:100px;top:60px;width:120px;height:60px">Play</button></div>'
  + '<script>document.getElementById("btn").onclick = function () { document.getElementById("v").play().catch(function () {}); };</script>';
const frameOf = (page, part) => page.frames().find((f) => f.url().indexOf(part) >= 0);
const vhandOf = (frame) => frame.evaluate(() => window.__msgs.filter((m) => m.k === 'vhand'));
async function tapIn(page, frame, sel) {
  const b = await frame.locator(sel).boundingBox();
  await page.mouse.click(b.x + b.width / 2, b.y + b.height / 2);
}

test('the top page says where the frame\'s content box is: border and padding left out, found by the frame document\'s address (hash left out)', async () => {
  const page = await open({ '/': '<div style="height:20px"></div><iframe id="f" src="https://site.example/frame" style="display:block;margin:10px 0 0 40px;border:2px solid #000;padding:3px;box-sizing:content-box;width:400px;height:300px"></iframe>' });
  const r = await fbox(page, 'https://site.example/frame#t=5');
  assert.ok(r && Array.isArray(r.b) && r.b.length === 11, JSON.stringify(r));
  const b = await page.locator('#f').boundingBox();
  assert.deepEqual(r.b.slice(0, 4), [b.x + 5, b.y + 5, 400, 300]);
  assert.equal(r.b[4], 1); assert.equal(r.b[10], 0, 'a plain frame moves with the page');
});

test('no box when the top page cannot tell which frame it is, or the frame is drawn with a transform, hidden, or too small', async () => {
  const two = '<iframe src="https://site.example/a" style="display:block;width:300px;height:200px"></iframe><iframe src="https://site.example/b" style="display:block;width:300px;height:200px"></iframe>';
  let page = await open({ '/': two });
  assert.deepEqual((await fbox(page, 'https://site.example/redirected')).b, null, 'two frames and none matches');
  assert.ok(Array.isArray((await fbox(page, 'https://site.example/b')).b), 'one frame matches by its address');
  page = await open({ '/': '<iframe src="https://site.example/a" style="display:block;width:300px;height:200px"></iframe><iframe src="https://site.example/a" style="display:block;width:300px;height:200px"></iframe>' });
  assert.equal((await fbox(page, 'https://site.example/a')).b, null, 'the same address twice: not told apart');
  page = await open({ '/': '<iframe src="https://site.example/a" style="display:block;width:300px;height:200px;transform:scale(0.5)"></iframe>' });
  assert.equal((await fbox(page, 'https://site.example/a')).b, null, 'a transform changes the size');
  page = await open({ '/': '<iframe src="https://site.example/a" style="display:block;width:300px;height:200px;visibility:hidden"></iframe>' });
  assert.equal((await fbox(page, 'https://site.example/a')).b, null);
  page = await open({ '/': '<iframe src="https://site.example/a" style="display:block;width:100px;height:60px"></iframe>' });
  assert.equal((await fbox(page, 'https://site.example/a')).b, null, 'too small for a player');
  page = await open({ '/': '' });
  assert.equal((await fbox(page, 'https://site.example/a')).b, null, 'no frame at all');
  // a frame that has no address of its own match (a redirect) is still found when it is the only frame of a player\'s size
  page = await open({ '/': '<iframe src="https://site.example/old" style="display:block;width:300px;height:200px"></iframe><iframe src="https://site.example/x" style="display:block;width:50px;height:50px"></iframe>' });
  assert.ok(Array.isArray((await fbox(page, 'https://site.example/new')).b));
});

test('a frame in a fixed box, or in a box that scrolls on its own, is told as one that does not follow the page', async () => {
  let page = await open({ '/': '<div style="position:fixed;left:0;top:0"><iframe src="https://site.example/a" style="display:block;width:300px;height:200px"></iframe></div>' });
  assert.equal((await fbox(page, 'https://site.example/a')).b[10], 1);
  page = await open({ '/': '<div style="width:320px;height:210px;overflow-x:auto"><div style="width:900px"><iframe src="https://site.example/a" style="display:block;width:300px;height:200px"></iframe></div></div>' });
  assert.equal((await fbox(page, 'https://site.example/a')).b[10], 1);
});

test('a film in a frame asks with its own box (relative to the frame); the answer of the app reaches the page', async () => {
  const page = await open({ '/': '<iframe src="https://site.example/frame" style="display:block;margin:0 0 0 20px;width:400px;height:260px;border:0"></iframe>', '/frame': FILM });
  const fr = frameOf(page, '/frame');
  await tapIn(page, fr, '#btn'); await page.waitForTimeout(600);
  const q = await vhandOf(fr);
  assert.equal(q.length, 1, JSON.stringify(q));
  assert.ok(Array.isArray(q[0].g) && q[0].g.length === 11, 'the frame sends its numbers: ' + JSON.stringify(q[0].g));
  assert.deepEqual(q[0].g.slice(0, 4), [0, 0, 320, 180]);
  assert.equal(q[0].g[10], 0, 'a frame whose document does not scroll follows the page');
});

test('a frame whose document scrolls (or could) sends a box that does not follow the page', async () => {
  const page = await open({ '/': '<iframe src="https://site.example/frame" style="display:block;width:400px;height:260px;border:0"></iframe>', '/frame': FILM + '<div style="height:900px"></div>' });
  const fr = frameOf(page, '/frame');
  await tapIn(page, fr, '#btn'); await page.waitForTimeout(600);
  const q = await vhandOf(fr);
  assert.equal(q.length, 1);
  assert.equal(q[0].g[10], 1);
});

test('a frame inside a frame sends no box (never placed: the page\'s own player plays it)', async () => {
  const page = await open({ '/': '<iframe src="https://site.example/outer" style="display:block;width:420px;height:280px;border:0"></iframe>',
    '/outer': '<iframe src="https://site.example/inner" style="display:block;width:400px;height:260px;border:0"></iframe>', '/inner': FILM });
  const fr = frameOf(page, '/inner');
  await tapIn(page, fr, '#btn'); await page.waitForTimeout(600);
  const q = await vhandOf(fr);
  assert.equal(q.length, 1, JSON.stringify(q));
  assert.equal(q[0].g, null);
});
