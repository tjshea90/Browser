'use strict';
// CPF2 (owner 2026-12-25: logging out of claude.ai freezes the browser): quietwipe-main.js and quietwipe.js together, in real headless Chromium with a fake extension API: while the engine wipes the site, the page's
// localStorage answers from memory as an empty store; afterwards the page has its own store back and what it wrote meanwhile is in it. The engine's part (that the page no longer stands still) is proved in the emulator lab
// (tools/emu/cpf2lab.py), not here.
// Run: cd web-tests && npm test
const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/usr/local/lib/node_modules_global/playwright')); }
const SHIELDS = path.join(__dirname, '..', 'geckoapp', 'src', 'main', 'assets', 'kestrel-shields');
const MAIN = fs.readFileSync(path.join(SHIELDS, 'quietwipe-main.js'), 'utf8'), REST = fs.readFileSync(path.join(SHIELDS, 'quietwipe.js'), 'utf8');
let browser;
before(async () => { browser = await chromium.launch(); });
after(async () => { await browser.close(); });

/** A page with both scripts; window.__tell(m) plays the background page and gives what the frame answered. [pv]: a private tab. [first]: a script of the page that runs before anything else of the page. */
async function site(pv, html) {
  const context = await browser.newContext();
  await context.route('https://**/*', (r) => r.fulfill({ contentType: 'text/html', body: r.request().url().endsWith('/frame') ? '<!doctype html><title>f</title>' : (html || '<!doctype html><title>t</title>') }));
  const page = await context.newPage();
  await page.addInitScript({ content: MAIN });
  await page.addInitScript((p) => {
    const l = [];
    window.browser = { runtime: { onMessage: { addListener: (f) => l.push(f) } }, extension: { inIncognitoContext: p } };
    window.__tell = async (m) => { let out; for (const f of l) { const r = f(m); if (r !== undefined && out === undefined) out = await r; } return out === undefined ? 'none' : out; };
  }, !!pv);
  await page.addInitScript({ content: REST });
  await page.goto('https://site.example/a');
  return page;
}
const ON = { k: 'qw', on: 1, pv: 0 }, OFF = { k: 'qw', on: 0, pv: 0 };

test('CPF2: while the wipe runs localStorage is empty, keeps what the page writes, and asks the real store nothing', async () => {
  const page = await site();
  const r = await page.evaluate(async ([on]) => {
    localStorage.setItem('old', '1'); localStorage.setItem('old2', '2'); sessionStorage.setItem('tab', 's');
    const own = window.localStorage, get = Storage.prototype.getItem;
    const said = await window.__tell(on);
    const o = { said };
    o.old = localStorage.getItem('old'); o.len0 = localStorage.length; o.keys0 = Object.keys(localStorage); o.named = localStorage.old; o.has = 'old' in localStorage;
    localStorage.setItem('n', 7); localStorage.dot = 'd'; localStorage['x y'] = 'z'; own.setItem('own', 'o');
    o.n = localStorage.getItem('n'); o.dot = localStorage.dot; o.own = localStorage.getItem('own'); o.len = localStorage.length; o.key0 = localStorage.key(0); o.key9 = localStorage.key(9);
    o.keys = Object.keys(localStorage).sort(); o.json = JSON.stringify(localStorage); o.entries = Object.entries(localStorage).length; o.forin = (() => { let c = 0; for (const k in localStorage) if (Object.prototype.hasOwnProperty.call(localStorage, k)) c++; return c; })();
    localStorage.removeItem('dot'); delete localStorage['x y']; o.gone = [localStorage.getItem('dot'), localStorage['x y'] === undefined, localStorage.length];
    o.isStorage = localStorage instanceof Storage; o.type = Object.prototype.toString.call(localStorage);
    o.session = [sessionStorage.getItem('tab'), sessionStorage.length, sessionStorage.key(0), sessionStorage.tab]; sessionStorage.setItem('tab2', 'x'); o.session2 = sessionStorage.length;
    o.realOld = get.call(own, 'old'); o.realNew = get.call(own, 'n');             // the engine's own function, kept from before: the real store is untouched
    o.err = (() => { try { localStorage.setItem('a'); return 'none'; } catch (e) { return e.name; } })();
    return o;
  }, [ON]);
  assert.equal(r.said, 1);
  assert.deepEqual([r.old, r.len0, r.keys0, r.named, r.has], [null, 0, [], undefined, false]);
  assert.deepEqual([r.n, r.dot, r.own, r.len, r.key0, r.key9], ['7', 'd', 'o', 4, 'n', null]);
  assert.deepEqual(r.keys, ['dot', 'n', 'own', 'x y']); assert.equal(r.json, '{"n":"7","dot":"d","x y":"z","own":"o"}'); assert.equal(r.entries, 4); assert.equal(r.forin, 4);
  assert.deepEqual(r.gone, [null, true, 2]); assert.equal(r.isStorage, true); assert.equal(r.type, '[object Storage]');
  assert.deepEqual(r.session, ['s', 1, 'tab', 's']); assert.equal(r.session2, 2);
  assert.equal(r.realOld, '1'); assert.equal(r.realNew, null); assert.equal(r.err, 'TypeError');
});

test('CPF2: after the wipe the page has its own store back, unchanged functions included, and what it wrote is in it, in its order', async () => {
  const page = await site();
  const r = await page.evaluate(async ([on, off]) => {
    const shape = () => JSON.stringify(['getItem', 'setItem', 'removeItem', 'clear', 'key', 'length'].map((k) => { const d = Object.getOwnPropertyDescriptor(Storage.prototype, k); return [k, typeof d.value, d.enumerable, d.configurable, d.writable, String(d.value || d.get)]; }).concat([Object.getOwnPropertyNames(Storage.prototype)]));
    const s0 = shape(), g0 = String(Object.getOwnPropertyDescriptor(window, 'localStorage').get), own = window.localStorage, get = Storage.prototype.getItem;
    localStorage.setItem('old', '1');
    await window.__tell(on); await window.__tell(on);                                // told twice: once is enough
    const during = window.localStorage;
    const set = localStorage.setItem.bind(localStorage), { getItem } = Storage.prototype;   // a script that keeps the functions of the moment
    localStorage.setItem('a', '1'); localStorage.clear(); localStorage.setItem('b', '2'); localStorage.setItem('b', '3'); localStorage.setItem('c', '4'); localStorage.removeItem('c'); localStorage.dot = 'd';
    own.clear.call(own);                                                              // the engine's wipe, played here: nothing of it is seen by the page
    localStorage.setItem('e', '5');
    const said = await window.__tell(off);
    const o = { said, same: window.localStorage === own, shape: shape() === s0, getter: String(Object.getOwnPropertyDescriptor(window, 'localStorage').get) === g0, fn: Storage.prototype.getItem === get, keys: Object.keys(localStorage).sort(), e: localStorage.getItem('e') };
    during.setItem('late', 'x'); during.late2 = 'y'; o.late = [own.getItem('late'), own.getItem('late2'), during.getItem('e'), during.length === own.length, 'e' in during, Object.keys(during).length === own.length];   // a script that kept the face
    set('kept', 'k'); o.bound = [own.getItem('kept'), localStorage.getItem('kept'), getItem.call(localStorage, 'kept'), getItem.call(during, 'e')];
    o.again = await window.__tell(off);                                               // not asked for: nothing
    return o;
  }, [ON, OFF]);
  assert.deepEqual([r.same, r.shape, r.getter, r.fn], [true, true, true, true]);
  assert.deepEqual(r.keys, ['e'], 'the page cleared the store itself after its first writes: a write, clear(), writes, clear() and a last write give what the engine would have given');
  assert.equal(r.e, '5'); assert.deepEqual(r.late, ['x', 'y', '5', true, true, true]);
  assert.deepEqual(r.bound, ['k', 'k', 'k', '5'], 'a function kept from the quiet time does what the engine\'s own does afterwards');
  assert.match(r.said, /^\d+,\d+$/); assert.equal(r.again, '');
});

test('CPF2: the writes reach the wiped store with the same result as the engine\'s own order', async () => {
  const page = await site();
  const r = await page.evaluate(async ([on, off]) => {
    const own = window.localStorage, clear = Storage.prototype.clear;
    localStorage.setItem('old', '1');
    await window.__tell(on);
    localStorage.setItem('b', '2'); localStorage.setItem('b', '3'); localStorage.setItem('c', '4'); localStorage.removeItem('c'); localStorage.dot = 'd';
    clear.call(own);                                                                  // the engine's wipe
    await window.__tell(off);
    return JSON.stringify(Object.fromEntries(Object.keys(localStorage).sort().map((k) => [k, localStorage.getItem(k)])));
  }, [ON, OFF]);
  assert.equal(r, '{"b":"3","dot":"d"}');
});

test('CPF2: the page took old things away while the wipe did not happen (a cancelled log-out): what it took away is away, the rest is there', async () => {
  const page = await site();
  const go = (f) => page.evaluate(async ([on, off, src]) => { localStorage.clear(); localStorage.setItem('old', '1'); localStorage.setItem('old2', '2'); await window.__tell(on); (0, eval)(src); await window.__tell(off); return Object.keys(localStorage).sort().map((k) => k + '=' + localStorage.getItem(k)).join(' '); }, [ON, OFF, f]);
  assert.equal(await go("localStorage.removeItem('old')"), 'old2=2');
  assert.equal(await go("localStorage.removeItem('old');localStorage.setItem('old','n')"), 'old=n old2=2');
  assert.equal(await go("localStorage.setItem('x','1');localStorage.clear();localStorage.setItem('y','2')"), 'y=2');
  assert.equal(await go(''), 'old=1 old2=2');
});

test('CPF2: a second copy of the page script (the engine gives one to a page that is open while the extension is updated) changes nothing', async () => {
  const page = await site();
  await page.addScriptTag({ content: MAIN });
  const r = await page.evaluate(async ([on, off]) => { const f = Storage.prototype.setItem; await window.__tell(on); localStorage.setItem('a', '1'); await window.__tell(off); return [Storage.prototype.setItem === f, localStorage.getItem('a')]; }, [ON, OFF]);
  assert.deepEqual(r, [true, '1']);
});

test('CPF2: a page that is left while the wipe runs writes nothing on its way out and is itself again', async () => {
  const page = await site();
  const r = await page.evaluate(async ([on]) => {
    await window.__tell(on); localStorage.setItem('a', '1');
    window.dispatchEvent(new PageTransitionEvent('pagehide', { persisted: true }));
    return [localStorage.getItem('a'), String(Storage.prototype.getItem).includes('[native code]')];
  }, [ON]);
  assert.deepEqual(r, [null, true]);
});

test('CPF2: a normal tab does not listen to a private tab\'s log-out, nor the other way round; other messages are not for it', async () => {
  for (const pv of [false, true]) {
    const page = await site(pv);
    const r = await page.evaluate(async ([p]) => { localStorage.setItem('old', '1'); const a = await window.__tell({ k: 'qw', on: 1, pv: p ? 0 : 1 }), b = await window.__tell({ k: 'other' }), c = await window.__tell(null); return [a, b, c, localStorage.getItem('old')]; }, [pv]);
    assert.deepEqual(r, ['none', 'none', 'none', '1']);
    assert.equal(await page.evaluate(([p]) => window.__tell({ k: 'qw', on: 1, pv: p ? 1 : 0 }), [pv]), 1);
  }
});

test('CPF2: a frame of the site does the same but leaves the answer to the page; something the page itself put at window.localStorage stays there', async () => {
  const page = await site(false, '<!doctype html><title>t</title><iframe src="/frame"></iframe>');
  await page.waitForFunction(() => window.frames[0] && window.frames[0].__tell);
  const r = await page.evaluate(async ([on, off]) => {
    localStorage.setItem('old', '1'); const f = window.frames[0];
    const a = await f.__tell(on), seen = [f.localStorage.getItem('old'), localStorage.getItem('old')], b = await f.__tell(off);
    const mine = { getItem: () => 'mine' }; Object.defineProperty(window, 'localStorage', { value: mine, configurable: true });
    await window.__tell(on); const kept = window.localStorage === mine; await window.__tell(off);
    return [a, b, seen, kept, window.localStorage === mine];
  }, [ON, OFF]);
  assert.deepEqual(r, ['none', 'none', [null, '1'], true, true]);
});
