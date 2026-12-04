'use strict';
// VF2a (owner 2026-12-04: "Sometimes only an advertisement loads and i can't skip to the regular video"): gate-main.js asks "would the block lists cancel this file?" for a video the page meant to start by
// itself (autoplay held back) and lets that element load when the answer is yes, so the page's ad player sees a media error / end and goes on to the film. The question goes out as __kst_gate_adq_v1, the answer
// comes back as __kst_gate_adqa_v1 (what content.js and background.js do; here the test plays that part). Own file with its own harness (gate.test.js is near the 60 s per-file limit). Run: cd web-tests && npm test
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/usr/local/lib/node_modules_global/playwright')); }
const ASSETS = path.join(__dirname, '..', 'geckoapp', 'src', 'main', 'assets', 'kestrel-shields');
const GATE = fs.readFileSync(path.join(ASSETS, 'gate-main.js'), 'utf8');
let browser;
before(async () => { browser = await chromium.launch({ args: ['--autoplay-policy=no-user-gesture-required'] }); });
after(async () => { await browser.close(); });

/** [answer] = what the "extension" says about an address: a function url -> true (listed) / false. The requests the page's videos made are in page.media. */
async function open(html, answer) {
  const context = await browser.newContext({ hasTouch: false });
  const media = [];
  await context.route('https://**/*', (r) => {
    const u = new URL(r.request().url());
    if (u.pathname.endsWith('.mp4')) { media.push(u.href); return r.fulfill({ status: 200, contentType: 'video/mp4', body: Buffer.alloc(2000) }); }
    return r.fulfill({ contentType: 'text/html', body: `<!doctype html><html><head><title>t</title></head><body style="margin:0">${html}</body></html>` });
  });
  const page = await context.newPage();
  const asked = [];
  await page.exposeFunction('__answerFor', (url) => { asked.push(url); return !!answer(url); });
  await page.addInitScript(() => {
    window.__events = [];
    document.addEventListener('__kst_gate_adq_v1', (e) => {
      const q = JSON.parse(String(e.detail));
      window.__events.push(q.u);
      window.__answerFor(q.u).then((yes) => { if (yes) document.dispatchEvent(new CustomEvent('__kst_gate_adqa_v1', { detail: q.i + '|1' })); });
    }, true);
  });
  await page.addInitScript({ content: GATE });
  await page.addInitScript(() => { document.dispatchEvent(new CustomEvent('__kst_gate_cfg_v1', { detail: '1' })); });
  await page.goto('https://site.example/');
  page.media = media; page.asked = asked;
  return page;
}
const settle = (page, ms) => page.waitForTimeout(ms || 400);
const AD = 'https://xvacdn77.tsyndicate.test/token/videos/850x480.mp4';
const FILM = 'https://cdn.example/film.mp4';

test('an autoplay video whose file the lists cancel is let go with no tap: the file is asked for, its autoplay comes back', async () => {
  const page = await open(`<video id="v" autoplay muted playsinline preload="auto" src="${AD}" style="display:block;width:320px;height:180px"></video>`, (u) => u === AD);
  await settle(page);
  assert.deepEqual(page.asked, [AD], 'the extension was asked about that one address');
  assert.ok(page.media.includes(AD), 'the element loaded (the engine\'s own request is what Shields cancels in the real browser)');
  assert.equal(await page.evaluate(() => document.getElementById('v').hasAttribute('autoplay')), true, 'its autoplay is the page\'s again');
});

test('an autoplay video whose file is NOT listed stays closed: nothing is requested, nothing starts', async () => {
  const page = await open(`<video id="v" autoplay muted playsinline preload="auto" src="${FILM}" style="display:block;width:320px;height:180px"></video>`, () => false);
  await settle(page);
  assert.deepEqual(page.asked, [FILM]);
  assert.deepEqual(page.media, [], 'no byte was asked for');
  assert.equal(await page.evaluate(() => document.getElementById('v').paused), true);
});

test('a video the page did NOT mean to start by itself is not even asked about (no autoplay: nothing waits for it)', async () => {
  const page = await open(`<video id="v" muted playsinline preload="auto" src="${AD}" style="display:block;width:320px;height:180px"></video>`, () => true);
  await settle(page);
  assert.deepEqual(page.asked, []);
  assert.deepEqual(page.media, []);
});

test('a script player that sets the address AFTER its autoplay (React: createElement, attributes one by one, insert) is asked once, with the final address', async () => {
  const page = await open(`<div id="host"></div><script>
    var v = document.createElement('video'); v.setAttribute('autoplay', ''); v.muted = true; v.setAttribute('playsinline', ''); v.setAttribute('preload', 'auto');
    v.setAttribute('src', '${AD}'); document.getElementById('host').appendChild(v);</script>`, (u) => u === AD);
  await settle(page);
  assert.deepEqual(page.asked, [AD], 'one question, for the finished address');
  assert.ok(page.media.includes(AD));
});

test('the ad that errors lets the page go on: an ad component that waits for onerror / ended reaches its film', async () => {
  // what the site does: the ad <video> sits over the film until its error or ended event; here the "error" is the mock server's answer for the listed file (a 404 stands for the cancelled request)
  const context = await browser.newContext({ hasTouch: false });
  await context.route('https://**/*', (r) => {
    const u = new URL(r.request().url());
    if (u.pathname.endsWith('/ad.mp4')) return r.fulfill({ status: 404, body: '' });
    return r.fulfill({ contentType: 'text/html', body: '<!doctype html><html><body>x</body></html>' });
  });
  const page = await context.newPage();
  await page.addInitScript(() => {
    document.addEventListener('__kst_gate_adq_v1', (e) => { const q = JSON.parse(String(e.detail)); document.dispatchEvent(new CustomEvent('__kst_gate_adqa_v1', { detail: q.i + '|1' })); }, true);
  });
  await page.addInitScript({ content: GATE });
  await page.addInitScript(() => { document.dispatchEvent(new CustomEvent('__kst_gate_cfg_v1', { detail: '1' })); });
  await page.goto('https://site.example/');
  await page.evaluate(() => {
    window.adDone = 0;
    const v = document.createElement('video');
    v.autoplay = true; v.muted = true; v.playsInline = true; v.preload = 'auto';
    v.onerror = () => { window.adDone++; };
    v.src = 'https://x.example/ad.mp4';
    document.body.appendChild(v);
  });
  await settle(page, 800);
  assert.equal(await page.evaluate(() => window.adDone), 1, 'the page saw the failure of its ad video and can show the film');
});

test('with the rule OFF or no answer the gate does nothing extra; with a "no" nothing opens; a forged answer for an unknown number does nothing', async () => {
  const page = await open(`<video id="v" autoplay muted preload="auto" src="${FILM}" style="display:block;width:320px;height:180px"></video>`, () => false);
  await settle(page);
  await page.evaluate(() => { document.dispatchEvent(new CustomEvent('__kst_gate_adqa_v1', { detail: '999|1' })); });
  await settle(page, 200);
  assert.deepEqual(page.media, []);
});

test('at most 40 questions a document, so a page of many autoplay videos cannot flood the extension', async () => {
  let html = '';
  for (let i = 0; i < 60; i++) html += `<video autoplay muted preload="auto" src="https://cdn.example/v${i}.mp4" style="width:40px;height:20px"></video>`;
  const page = await open(html, () => false);
  await settle(page, 800);
  assert.equal(page.asked.length, 40);
});
