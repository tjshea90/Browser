'use strict';
// FL1c (owner 2026-11-30: "the cloudflare bot checks are either very slow or broken"): the page-patching scripts (pop-up guard, play gate, codec policy, quality, scriptlets) and the page tools
// (players, seekbar, video probe) must stay OUT of a challenge page (Cloudflare's "Just a moment" interstitial answers 403 / 503): a check that looks at the page's own functions finds them
// untouched, and the tablet parses none of this script text there. A normal 200 page still gets every patch. Real headless Chromium; the same navigation-timing field exists in the engine (Firefox 129+).
// Run: cd web-tests && npm test
const fs = require('node:fs');
const path = require('node:path');
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/usr/local/lib/node_modules_global/playwright')); }

const DIR = path.join(__dirname, '..', 'geckoapp', 'src', 'main', 'assets', 'kestrel-shields');
const GUARD = fs.readFileSync(path.join(DIR, 'guard-main.js'), 'utf8');
let browser;
before(async () => { browser = await chromium.launch(); });
after(async () => { await browser.close(); });

async function openWith(status, script) {
  const context = await browser.newContext();
  await context.route('https://**/*', (r) => r.fulfill({ status, contentType: 'text/html', body: '<!doctype html><title>t</title><body>x</body>' }));
  const page = await context.newPage();
  await page.addInitScript(() => { window.__nativeOpen = window.open; });
  await page.addInitScript({ content: script });
  await page.goto('https://site.example/');
  return { page, context };
}

test('a 200 page gets the pop-up guard: window.open is replaced', async () => {
  const { page, context } = await openWith(200, GUARD);
  assert.equal(await page.evaluate(() => window.open === window.__nativeOpen), false);
  await context.close();
});

for (const status of [403, 503]) {
  test('a ' + status + ' challenge page keeps its own window.open (no patch, no work)', async () => {
    const { page, context } = await openWith(status, GUARD);
    assert.equal(await page.evaluate(() => window.open === window.__nativeOpen), true);
    await context.close();
  });
}

test('every page-side script carries the challenge skip, in the same words', () => {
  for (const f of ['guard-main', 'gate-main', 'codec-main', 'quality-main', 'scriptlets-main', 'players', 'seekbar', 'videoprobe']) {
    const s = fs.readFileSync(path.join(DIR, f + '.js'), 'utf8');
    assert.ok(s.includes("kn.responseStatus === 403 || kn.responseStatus === 503"), f + ' lacks the FL1c challenge skip');
  }
});
