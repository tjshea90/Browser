'use strict';
// AUD8 (research/AUD8_VERIFICATION_2026-12-11.md) F10: content.js in real headless Chromium. (1) The procedural rules (:has-text() ...) do not run while the tab is hidden and do not use up their 40 runs there:
// what a page adds while hidden is hidden as soon as the tab is shown again. (2) The element-hiding count (`jhid`) tells a rule longer than 90 characters once, not again at the 12 s look.
// Own file: content.test.js is already long. Run: cd web-tests && npm test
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

const O = '\u0003', A = '\u0004';
async function open(body, css, procLines, hiddenAtStart) {
  const context = await browser.newContext();
  await context.route('https://**/*', (r) => r.fulfill({ contentType: 'text/html', body: '<!doctype html><html><head><title>t</title></head><body>' + body + '</body></html>' }));
  const page = await context.newPage();
  await page.addInitScript((o) => {
    window.__msgs = [];
    if (o.hidden) { window.__hidden = true; Object.defineProperty(document, 'hidden', { configurable: true, get: () => !!window.__hidden }); }
    window.browser = { runtime: { sendMessage: (m) => { window.__msgs.push(m); if (m.k === 'css') return Promise.resolve(o.css); if (m.k === 'proc') return Promise.resolve(o.proc.join('\n')); return Promise.resolve(undefined); } } };
  }, { css, proc: procLines || [], hidden: !!hiddenAtStart });
  await page.addInitScript({ content: CONTENT });
  await page.goto('https://site.example/');
  return { page, context };
}
const hiddenIds = (page) => page.evaluate(() => Array.from(document.querySelectorAll('[id]')).filter((e) => getComputedStyle(e).display === 'none').map((e) => e.id));
async function until(f, what, ms) { const end = Date.now() + (ms || 8000); while (Date.now() < end) { if (await f()) return; await new Promise((r) => setTimeout(r, 50)); } assert.fail('timed out waiting for ' + what); }

test('AUD8 F10: procedural rules wait while the tab is hidden and run at once when it is shown', async () => {
  const { page, context } = await open('<div class="post" id="a">Sponsored post</div><div id="host"></div>', '/*kp*/.site-rule{display:none!important}', [`.post${O}t${A}Sponsored`], true);
  await page.waitForTimeout(1200);
  assert.deepEqual(await hiddenIds(page), [], 'nothing ran while hidden');
  for (let i = 0; i < 60; i++) await page.evaluate((n) => { const d = document.createElement('i'); d.textContent = 'tick ' + n; document.getElementById('host').appendChild(d); }, i);   // a busy hidden page (a clock, a counter)
  await page.waitForTimeout(500);
  await page.evaluate(() => { const d = document.createElement('div'); d.className = 'post'; d.id = 'late'; d.textContent = 'Sponsored later'; document.getElementById('host').appendChild(d); });
  await page.evaluate(() => { window.__hidden = false; document.dispatchEvent(new Event('visibilitychange')); });
  await until(async () => (await hiddenIds(page)).length === 2, 'both hidden once shown', 1500);
  assert.deepEqual((await hiddenIds(page)).sort(), ['a', 'late']);
  await context.close();
});

test('AUD8 F10: a matching element-hiding rule longer than 90 characters is told once, not again by the second look', async () => {
  const long = 'div.some-very-long-class-name-for-an-advertising-slot > span.another-long-class-name-inside-it';
  assert.ok(long.length > 90);
  const { page, context } = await open('<div class="some-very-long-class-name-for-an-advertising-slot"><span class="another-long-class-name-inside-it">x</span></div>',
    '/*kg*/' + long + '{display:none!important}');
  await until(async () => (await page.evaluate(() => window.__msgs.filter((m) => m.k === 'jhid').length)) >= 1, 'the first look', 8000);
  await page.waitForTimeout(9500);                                                      // the second look runs 12 s after the load
  const looks = await page.evaluate(() => window.__msgs.filter((m) => m.k === 'jhid'));
  assert.equal(looks.length, 1, 'told once: ' + JSON.stringify(looks));
  assert.equal(looks[0].m[0][0], long.slice(0, 90));
  await context.close();
});
