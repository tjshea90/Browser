'use strict';
// OPT1 (research/OPTIMIZER.md): the Auto-tune benchmark pages (geckoapp/src/main/assets/bench) in real headless Chromium, served the way the app serves them: a loopback server, a token in the path, results POSTed
// to /<token>/r. Each page must finish, report finite numbers under the metric names the app's scoring expects, send nothing off the machine, and end with a title the app can read. `?fast=1` shortens the runs.
// Run: cd web-tests && npm test
const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/usr/local/lib/node_modules_global/playwright')); }

const DIR = path.join(__dirname, '..', 'geckoapp', 'src', 'main', 'assets', 'bench');
const TOKEN = 'tok9f3a';
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.mp4': 'video/mp4' };
let server, port, browser; const results = []; const outside = []; const served = { m: 0, c200: 0, c304: 0 };

// ATV2d: the same text as core BenchGen (app.kestrel.core.optimizer.BenchGen; its own test checks the tree there)
function children(i, n) { return [2 * i + 1, 2 * i + 2].filter((c) => c < n); }
function moduleText(i, n, sTag) {
  const kids = children(i, n); let t = '';
  kids.forEach((c, k) => { t += `import { f as k${k} } from './${c}.js?n=${n}&s=${sTag}';\n`; });
  t += `const data${i} = [` + Array.from({ length: 40 }, (_, j) => (j * 7919 + i * 104729) % 1000).join(',') + '];\n';
  for (let j = 0; j < 12; j++) t += `function h${j}(x) { let a = x + ${j}; for (let q = 0; q < 4; q++) a = (a * 31 + data${i}[(q + ${j}) % data${i}.length]) % 1000003; return a; }\n`;
  t += 'export function f(x) { let r = ' + Array.from({ length: 12 }, (_, j) => `h${j}(x)`).join(' + ') + kids.map((_, k) => ` + k${k}(x)`).join('') + '; return r % 1000003; }\n';
  if (i === 0) t += 'window.__kbGraph = f(3);\n';
  return t;
}
function cacheBody(k) { let t = `// cacheable resource ${k}\n`; while (t.length < 8192) t += `var r${k}_${t.length} = '` + 'abcdefghij'.repeat(6) + "';\n"; return t; }

before(async () => {
  server = http.createServer((req, res) => {
    const u = new URL(req.url, 'http://x'); const parts = u.pathname.split('/').filter(Boolean);
    if (parts[0] !== TOKEN) { res.statusCode = 404; return res.end('no'); }
    if (req.method === 'POST' && parts[1] === 'r') { let b = ''; req.on('data', (c) => { b += c; }); req.on('end', () => { try { results.push(JSON.parse(b)); } catch (e) { results.push({ bad: b }); } res.end('ok'); }); return; }
    if (parts[1] === 'm' && parts.length === 3) {
      const i = Number((/^(\d+)\.js$/.exec(parts[2]) || [])[1]); const n = Number(u.searchParams.get('n') || 240);
      if (!(i < n)) { res.statusCode = 404; return res.end('no'); }
      served.m++; res.setHeader('Content-Type', 'text/javascript'); res.setHeader('Cache-Control', 'no-store'); return res.end(moduleText(i, n, u.searchParams.get('s') || '0'));
    }
    if (parts[1] === 'c' && parts.length === 3) {
      const k = Number((/^(\d+)\.js$/.exec(parts[2]) || [])[1]); const etag = `"kb-${k}-v1"`;
      res.setHeader('Cache-Control', 'max-age=600'); res.setHeader('ETag', etag); res.setHeader('Content-Type', 'text/javascript');
      if (req.headers['if-none-match'] === etag) { served.c304++; res.statusCode = 304; return res.end(); }
      served.c200++; return res.end(cacheBody(k));
    }
    const f = path.join(DIR, path.basename(parts[1] || ''));
    if (!fs.existsSync(f)) { res.statusCode = 404; return res.end('missing'); }
    res.setHeader('Content-Type', TYPES[path.extname(f)] || 'application/octet-stream');
    res.setHeader('Cache-Control', /^cache2?\.html$/.test(path.basename(f)) ? 'private, max-age=0' : 'no-store');
    res.end(fs.readFileSync(f));
  });
  await new Promise((r) => server.listen(0, '127.0.0.1', r));
  port = server.address().port;
  browser = await chromium.launch({ args: ['--autoplay-policy=no-user-gesture-required', '--mute-audio'] });
});
after(async () => { await browser.close(); server.close(); });

async function runPage(name, extra, init) {
  const context = await browser.newContext({ viewport: { width: 400, height: 700 } });
  const page = await context.newPage();
  if (init) await page.addInitScript(init);
  // blob: and data: addresses are the page's own memory (feed.html's pictures), never a request off the machine
  page.on('request', (r) => { const u = new URL(r.url()); if (u.protocol === 'blob:' || u.protocol === 'data:') return; if (u.hostname !== '127.0.0.1') outside.push(r.url()); });
  const before = results.length;
  await page.goto(`http://127.0.0.1:${port}/${TOKEN}/${name}.html?n=7&fast=1${extra || ''}`);
  const t0 = Date.now();
  while (results.length === before && Date.now() - t0 < 40000) await new Promise((r) => setTimeout(r, 100));
  const title = await page.title();
  await context.close();
  assert.ok(results.length > before, name + ' reported nothing');
  return { r: results[results.length - 1], title };
}
function finite(m, keys) { for (const k of keys) assert.ok(typeof m[k] === 'number' && Number.isFinite(m[k]), `${k} is a finite number, got ${m[k]}`); }

test('js page reports script_ms and its parts', async () => {
  const { r, title } = await runPage('js');
  assert.equal(r.page, 'js'); assert.equal(r.n, '7'); assert.equal(r.err, ''); assert.equal(title, 'bench-done js');
  finite(r.m, ['script_ms', 'js_int', 'js_float', 'js_str', 'js_json', 'js_sort', 'js_alloc', 'js_dom']);
  assert.ok(r.m.script_ms > 0);
  const sum = ['js_int', 'js_float', 'js_str', 'js_json', 'js_sort', 'js_alloc', 'js_dom'].reduce((a, k) => a + r.m[k], 0);
  assert.ok(Math.abs(sum - r.m.script_ms) < 0.5, 'script_ms is the sum of the parts');
});

test('layout page reports layout_ms for a real tree', async () => {
  const { r } = await runPage('layout');
  assert.equal(r.err, ''); finite(r.m, ['layout_ms', 'nodes']); assert.ok(r.m.layout_ms > 0); assert.ok(r.m.nodes >= 100);
});

test('anim page reports three arms and the late-frame share', async () => {
  const { r } = await runPage('anim');
  assert.equal(r.err, ''); finite(r.m, ['fps_css', 'fps_blur', 'fps_clips', 'late_pct', 'late_a', 'late_b', 'late_c', 'clips_playing']);
  for (const k of ['fps_css', 'fps_blur', 'fps_clips']) assert.ok(r.m[k] > 3, k + ' ran: ' + r.m[k]);
  assert.ok(r.m.late_pct >= 0 && r.m.late_pct <= 100);
});

test('anim page says at once when the engine draws no frames, and in lab mode a timer stands in and the note says so', async () => {
  const dead = () => { window.requestAnimationFrame = function () { return 0; }; };       // an engine that never draws: callbacks never come
  const t0 = Date.now();
  const bad = await runPage('anim', '', dead);
  assert.ok(/no animation frames/.test(bad.r.err), 'the page names the problem: ' + bad.r.err);
  assert.ok(Date.now() - t0 < 15000, 'it does not run into the 20 s page limit');
  const lab = await runPage('anim', '&lab=1', dead);
  assert.equal(lab.r.err, ''); finite(lab.r.m, ['fps_css', 'fps_blur', 'fps_clips', 'late_pct']);
  assert.ok(/timer frames/.test(lab.r.note), 'the note says these are timer numbers: ' + lab.r.note);
});

test('scroll page scrolls itself when the app does not, and says so', async () => {
  const { r } = await runPage('scroll');
  assert.equal(r.err, ''); finite(r.m, ['scroll_gap_p95', 'scroll_fps', 'scroll_ms', 'scroll_mode', 'scroll_px']);
  assert.equal(r.m.scroll_mode, 1, 'no app scroll came: the page used its own');
  assert.ok(r.m.scroll_px > 500, 'it moved: ' + r.m.scroll_px);
});

test('input page measures the wait from an input event to the next frame', async () => {
  const { r } = await runPage('input');
  assert.equal(r.err, ''); finite(r.m, ['input_p50', 'input_p95', 'input_max', 'input_n']);
  assert.equal(r.m.input_n, 25); assert.ok(r.m.input_p95 >= r.m.input_p50); assert.ok(r.m.input_p50 > 0);
});

test('compat page counts the features that work and notes the ones that do not', async () => {
  const { r } = await runPage('compat');
  assert.equal(r.err, ''); finite(r.m, ['compat_pass', 'compat_total']);
  assert.equal(r.m.compat_total, (fs.readFileSync(path.join(DIR, "compat.html"), "utf8").match(/^  t\('/gm) || []).length);
  assert.ok(r.m.compat_pass >= 20, 'most work in Chromium: ' + r.m.compat_pass + ' ' + r.note);
  if (r.m.compat_pass < r.m.compat_total) assert.ok(/^failed: /.test(r.note), 'the failed names are in the note: ' + r.note);
});

test('gl page makes a WebGL context on its own page and says whether it drew', async () => {
  const { r } = await runPage('gl');
  assert.equal(r.err, ''); finite(r.m, ['gl_ok']); assert.ok(r.m.gl_ok === 0 || r.m.gl_ok === 1);
});

test('app page loads the whole module graph, builds the transcript, streams and types (ATV2d)', async () => {
  const m0 = served.m;
  const { r, title } = await runPage('app');
  assert.equal(r.err, ''); assert.equal(title, 'bench-done app');
  finite(r.m, ['app_load_ms', 'app_modules', 'app_render_ms', 'stream_fps', 'stream_late_pct', 'app_type_p50', 'app_type_p95']);
  assert.equal(r.m.app_modules, 40); assert.equal(served.m - m0, 40, 'every module of the fast tree was asked for once');
  assert.ok(r.m.app_load_ms > 0 && r.m.stream_fps > 3);
});

test('cache page measures cold, warm, revalidated and Back (ATV2d)', async () => {
  const c0 = served.c200, r0 = served.c304;
  const { r, title } = await runPage('cache');
  assert.equal(r.err, ''); assert.equal(title, 'bench-done cache');
  finite(r.m, ['cache_cold_ms', 'cache_warm_ms', 'cache_304_ms', 'bf_ok', 'bf_back_ms']);
  assert.equal(served.c200 - c0, 8, 'cold: each resource once; warm: none from the server');
  assert.equal(served.c304 - r0, 8, 'revalidation: a 304 for each');
  assert.ok(r.m.bf_ok === 0 || r.m.bf_ok === 1); assert.ok(r.m.bf_back_ms >= 0);
  assert.ok(!('t' in r.m), 'the private timestamp is not reported');
});

test('feed page decodes its pictures and scrolls (ATV2d)', async () => {
  const { r } = await runPage('feed');
  assert.equal(r.err, ''); finite(r.m, ['feed_decode_ms', 'feed_gap_p95', 'feed_fps', 'feed_mode', 'feed_px']);
  assert.equal(r.m.feed_mode, 1, 'no app scroll came: the page used its own'); assert.ok(r.m.feed_px > 500, 'it moved: ' + r.m.feed_px);
});

test('ramp page finds a capacity and stops past the edge (ATV2d)', async () => {
  const { r } = await runPage('ramp');
  assert.equal(r.err, ''); finite(r.m, ['ramp_cap', 'ramp_last_fps', 'ramp_last_n', 'ramp_fps_8']);
  assert.ok([0, 8, 32, 128].includes(r.m.ramp_cap), 'a step count: ' + r.m.ramp_cap);
});

test('text page is ready for the owner and measures nothing', async () => {
  const context = await browser.newContext({ viewport: { width: 400, height: 700 } });
  const page = await context.newPage();
  await page.goto(`http://127.0.0.1:${port}/${TOKEN}/text.html?n=1&fast=1`);
  await page.waitForFunction(() => document.title === 'bench-ready text');
  assert.ok((await page.locator('th').count()) === 3 && (await page.locator('#lines div').count()) === 18);
  await context.close();
});

test('a wrong token gets nothing, and no page asked anything outside the machine', async () => {
  const res = await fetch(`http://127.0.0.1:${port}/wrong/js.html`);
  assert.equal(res.status, 404);
  const post = await fetch(`http://127.0.0.1:${port}/wrong/r`, { method: 'POST', body: '{}' });
  assert.equal(post.status, 404);
  assert.deepEqual(outside, [], 'every request stayed on 127.0.0.1');
});
