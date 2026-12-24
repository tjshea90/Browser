'use strict';
// IB2 (owner 2026-12-24T05:45Z: Back must show the last two pages at once, live): the two halves of the helper extension geckoapp/src/main/assets/kestrel-back, run here with stand-ins for the engine's own objects.
// What the real engine does with them is proved on the emulator (tools/emu/ib2lab.py). Run: cd web-tests && npm test
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const DIR = path.join(__dirname, '..', 'geckoapp', 'src', 'main', 'assets', 'kestrel-back');
const read = (n) => fs.readFileSync(path.join(DIR, n), 'utf8');
const Ci = { nsIContentPolicy: { TYPE_INTERNAL_IMAGE_FAVICON: 41, TYPE_INTERNAL_EVENTSOURCE: 34, TYPE_DOCUMENT: 6, TYPE_MEDIA: 15 }, nsIDocumentLoader: 'loader', nsIDocShellTreeItem: { typeAll: 0x7fffffff }, nsIDocShell: { ENUMERATE_FORWARDS: 0 }, nsIRequest: 'request', nsIHttpChannel: 'http' };
class Channel { constructor(o) { Object.assign(this, { loadFlags: 0, loadInfo: { internalContentPolicyType: 19 }, cancelled: 0 }, o); } QueryInterface() { return this; } cancel() { this.cancelled++; } }
Ci.nsIChannel = Channel; Channel.LOAD_DOCUMENT_URI = 1 << 16;
class Socket { constructor() { this.cancelled = 0; } QueryInterface() { return this; } cancel() { this.cancelled++; } }      // a WebSocket is a request but not a channel

/** Loads one half; the timers are the test's own ([tick] runs what is due). */
function load(name, extra) {
  const timers = []; let now = 0, id = 0;
  const src = read(name).replace(/^import .*$/m, '').replace(/^export /gm, '') + '\n;globalThis.__out = typeof KestrelBackChild !== "undefined" ? KestrelBackChild : KestrelBackParent;';
  const ctx = Object.assign({ Ci, Cr: { NS_BINDING_ABORTED: 0x804b0002 }, JSWindowActorChild: class {}, JSWindowActorParent: class {}, console,
    setTimeout: (f, ms) => { timers.push({ at: now + ms, f, id: ++id }); return id; }, clearTimeout: (x) => { const i = timers.findIndex((t) => t.id === x); if (i >= 0) timers.splice(i, 1); } }, extra);
  vm.createContext(ctx); vm.runInContext(src, ctx, { filename: name });
  return { Actor: ctx.__out, timers, tick(ms) { const end = now + ms; for (;;) { timers.sort((a, b) => a.at - b.at); if (!timers.length || timers[0].at > end) break; const t = timers.shift(); now = t.at; t.f(); } now = end; } };
}
function shellOf(requests, log) {
  const group = { requests, removed: [], set canceledReason(v) { log.push('reason ' + v); }, removeRequest(r) { this.removed.push(r); const i = requests.indexOf(r); if (i >= 0) requests.splice(i, 1); } };
  const s = { loadGroup: group, nsIDocumentLoader: { stop() { log.push('stop'); requests.length = 0; } }, QueryInterface() { return s; }, getAllDocShellsInSubtree() { return [s].concat(s.kids || []); } };
  return s;
}
function child(requests, active, page) {
  const h = load('child1.sys.mjs'), a = new h.Actor(), log = [], sent = [];
  a.docShell = shellOf(requests, log); const shown = [];                                                        // the listeners the helper puts on the page's window
  a.document = Object.assign({ activeElement: active || null, readyState: 'complete', images: [], defaultView: { performance: { timing: { navigationStart: 100, domContentLoadedEventStart: 200 } } } }, page);
  a.contentWindow = { addEventListener: (n, f, o) => { assert.equal(n, 'pageshow'); assert.ok(o.once && o.mozSystemGroup); shown.push(f); } }; h.back = (persisted) => shown.splice(0).forEach((f) => f({ persisted }));
   a.sendAsyncMessage = (n) => sent.push(n);
  return Object.assign(h, { a, log, sent, leave: (ev) => a.handleEvent(Object.assign({ type: 'beforeunload', defaultPrevented: false, returnValue: '' }, ev)) });
}
const nextPage = () => new Channel({ loadFlags: 1 << 16 });

test('IB2: a page that is left has its open requests stopped at once, and no reason is given (with "navigation" its XMLHttpRequests would never hear that they ended)', () => {
  const h = child([new Channel(), new Socket()]);
  h.leave();
  assert.deepEqual(h.log, ['stop']);
});

test('IB2: a page with live messages (EventSource) is left to the engine: once cancelled it could never get them again', () => {
  const h = child([new Channel(), new Channel({ loadInfo: { internalContentPolicyType: 34 } })]);
  h.leave();
  assert.deepEqual(h.log, []); assert.equal(h.timers.length, 0);
});

test('IB2: a page that is downloading a film or a song is left to the engine: a cancelled film is dead for good; so is a page that starts one while it is being left', () => {
  const film = () => new Channel({ loadInfo: { internalContentPolicyType: 25, externalContentPolicyType: 15 } }), h = child([new Channel(), film()]);
  h.leave(); assert.deepEqual(h.log, []); assert.equal(h.timers.length, 0);
  const reqs = [], k = child(reqs); k.leave(); const f = film(), x = new Channel(); reqs.push(nextPage(), f, x); k.tick(500);
  assert.deepEqual(k.sent, []); assert.equal(k.timers.length, 0);
  k.a.receiveMessage({ name: 'KestrelBack:Quiet' }); assert.equal(f.cancelled + x.cancelled, 0);
});

test('IB2: a page whose own scripts have not all run yet is left to the engine (it would come back half built); a page that hides its times from scripts counts as ready once it is parsed', () => {
  const at = (readyState, navigationStart, domContentLoadedEventStart) => { const h = child([new Channel()], null, { readyState, defaultView: { performance: { timing: { navigationStart, domContentLoadedEventStart } } } }); h.leave(); return h.log.join(); };
  assert.equal(at('loading', 100, 0), ''); assert.equal(at('interactive', 100, 0), '');
  assert.equal(at('interactive', 100, 150), 'stop'); assert.equal(at('complete', 100, 150), 'stop'); assert.equal(at('interactive', 0, 0), 'stop');
});

test('IB2: a second tap while the first link\'s page is still on its way: that load is stopped too (it would count as an open request)', () => {
  const h = child([nextPage()]); h.leave(); assert.deepEqual(h.log, ['stop']);
  const k = child([]); k.leave(); assert.deepEqual(k.log, [], 'nothing open: nothing to stop');
});

test('IB2: pictures that were on their way when the page was left are asked for again when it comes back, and only those', () => {
  const pic = (complete, currentSrc) => ({ complete, currentSrc, again: 0, forceReload() { this.again++; if (this.gone) throw new Error('no address'); } });
  const done = pic(true, 'https://a/1.jpg'), half = pic(false, 'https://a/2.jpg'), gone = Object.assign(pic(false, 'https://a/3.jpg'), { gone: true }), half2 = pic(false, 'https://a/4.jpg'), later = pic(false, '');
  const h = child([new Channel()], null, { images: [done, half, gone, half2, later] });
  h.leave(); half.complete = half2.complete = gone.complete = true;                       // a cancelled picture counts as "complete"
  h.back(true); assert.deepEqual([done, half, gone, half2, later].map((p) => p.again), [0, 1, 1, 1, 0]);
  h.back(true); assert.equal(half.again, 1, 'once');
  const reqs = [], late = pic(false, 'https://a/5.jpg'), k = child(reqs, null, { images: [late] });
  k.leave(); assert.equal(k.log.length, 0); reqs.push(nextPage(), new Channel()); k.a.receiveMessage({ name: 'KestrelBack:Quiet' }); k.back(true); assert.equal(late.again, 1, 'also the ones that began while the page was being left');
  const l = child([new Channel()], null, { images: [half] }); half.complete = false; l.leave(); l.back(false); assert.equal(half.again, 1, 'not when the page is a new load');
});

test('IB2: nothing is stopped when the page asks "leave this page?" or when the tapped link hands over to another app; web, blob and script links do stop', () => {
  for (const ev of [{ defaultPrevented: true }, { returnValue: 'sure?' }, { type: 'pagehide' }]) { const h = child([new Channel()]); h.leave(ev); assert.deepEqual(h.log, [], JSON.stringify(ev)); }
  for (const p of ['mailto:', 'tel:', 'intent:', 'market:', 'vnd.youtube:']) { const h = child([new Channel()], { localName: 'a', protocol: p }); h.leave(); assert.deepEqual(h.log, [], p); assert.equal(h.timers.length, 0); }
  for (const el of [null, { localName: 'input' }, { localName: 'a', protocol: 'https:' }, { localName: 'a', protocol: ':' }, { localName: 'a', protocol: 'blob:' }]) { const h = child([new Channel()], el); h.leave(); assert.equal(h.log.includes('stop'), !(el && el.protocol === ':'), JSON.stringify(el)); }
});

test('IB2: the page that is being left is watched: a new request is told once; a page without one tells nothing; the watch ends when no next page is on its way', () => {
  const reqs = [], h = child(reqs);
  h.leave(); reqs.push(nextPage());
  h.tick(500); assert.deepEqual(h.sent, []);
  reqs.push(new Channel()); h.tick(200);
  assert.deepEqual(h.sent, ['KestrelBack:Busy']); assert.equal(h.timers.length, 0, 'told once, then the watch ends');
  const q = [], k = child(q);
  k.leave(); q.push(nextPage()); k.tick(300); q.length = 0; k.tick(300);
  assert.deepEqual(k.sent, []); assert.equal(k.timers.length, 0, 'the page is gone, or it stays: no timer is left behind');
  const l = child([]); l.leave(); l.a.docShell.loadGroup.requests.push(nextPage()); l.tick(60000);
  assert.equal(l.timers.length, 0, 'half a minute at most');
  const f = [], g = child(f); g.leave(); f.push(nextPage(), new Channel({ loadInfo: { internalContentPolicyType: 41 } })); g.tick(1000);
  assert.deepEqual(g.sent, [], 'a site icon does not count (the engine does not count it either)');
});

test('IB2: asked by the parent half, the old page cancels everything it and its frames have open, but never the next page itself', () => {
  const next = nextPage(), a = new Channel(), b = new Socket(), c = new Channel(), reqs = [], h = child(reqs);
  reqs.push(next, a, b); h.a.docShell.kids = [shellOf([c], [])];
  assert.equal(h.a.receiveMessage({ name: 'KestrelBack:Quiet' }), true);
  assert.equal(next.cancelled, 0); assert.deepEqual([a.cancelled, b.cancelled, c.cancelled], [1, 1, 1]);
  assert.deepEqual(reqs, [next]);
  const stays = new Channel(), k = child([stays]);
  k.a.receiveMessage({ name: 'KestrelBack:Quiet' });
  assert.equal(stays.cancelled, 0, 'no next page on its way: the page stays and keeps its requests');
});

function parent() {
  const topics = [], h = load('parent1.sys.mjs', { Services: { obs: { addObserver: (w, t) => { topics.push(t); h.watcher = w; }, removeObserver: (w, t) => { topics.splice(topics.indexOf(t), 1); } } } });
  h.topics = topics;
  h.actor = (id, answer) => { const a = new h.Actor(); a.browsingContext = { id }; a.asked = 0; a.sendQuery = () => { a.asked++; return answer || Promise.resolve(true); }; return a; };
  h.response = (id, o) => { const ch = Object.assign({ responseStatus: 200, headers: { 'content-type': 'text/html; charset=utf-8' }, loadInfo: { externalContentPolicyType: 6, browsingContextID: id }, held: 0, resumed: 0, suspend() { this.held++; }, resume() { this.resumed++; },
    QueryInterface() { return this; }, getResponseHeader(n) { if (!(n in this.headers)) throw new Error('none'); return this.headers[n]; } }, o); h.watcher.observe(ch); return ch; };
  return h;
}
const busy = { name: 'KestrelBack:Busy' };

test('IB2: the parent half listens to nothing until a page that is left says it is busy; then the next page\'s answer waits for the old page once, and the listening ends', async () => {
  const h = parent(); assert.deepEqual(h.topics, []);
  const a = h.actor(7); a.receiveMessage(busy); a.receiveMessage(busy);
  assert.equal(h.topics.length, 3);
  assert.equal(h.response(8).held, 0, 'another tab');
  assert.equal(h.response(7, { loadInfo: { externalContentPolicyType: 2, browsingContextID: 7 } }).held, 0, 'not a page');
  const ch = h.response(7);
  assert.equal(ch.held, 1); assert.equal(a.asked, 1); assert.deepEqual(h.topics, []);
  await null; await null; await null;
  assert.equal(ch.resumed, 1); h.tick(1000); assert.equal(ch.resumed, 1, 'once');
});

test('IB2: the next page never waits longer than 150 ms, also when the old page does not answer or is gone', async () => {
  const h = parent(), a = h.actor(7, new Promise(() => {})); a.receiveMessage(busy);
  const ch = h.response(7); h.tick(149); assert.equal(ch.resumed, 0); h.tick(2); assert.equal(ch.resumed, 1);
  const b = h.actor(9, Promise.reject(new Error('gone'))); b.receiveMessage(busy);
  const c = h.response(9); await null; await null; await null; assert.equal(c.resumed, 1);
});

test('IB2: a redirect, an empty answer, a download or a picture does not touch the old page; it stays asked for the real page', () => {
  const h = parent(), a = h.actor(7); a.receiveMessage(busy);
  for (const o of [{ responseStatus: 302 }, { responseStatus: 204 }, { headers: { 'content-type': 'application/zip' } }, { headers: { 'content-type': 'text/html', 'content-disposition': 'attachment; filename=x.html' } }, { headers: {} }]) assert.equal(h.response(7, o).held, 0, JSON.stringify(o));
  assert.equal(a.asked, 0); assert.equal(h.response(7).held, 1);
});

test('IB2: a busy page whose next page never answers is forgotten after half a minute, and when it is closed', () => {
  const h = parent(), a = h.actor(7); a.receiveMessage(busy); h.tick(31000); assert.deepEqual(h.topics, []);
  const b = h.actor(8); b.receiveMessage(busy); b.didDestroy(); assert.deepEqual(h.topics, []); assert.equal(h.timers.length, 0);
});

test('IB2: the extension asks for no permission, has no page scripts, and names its files by number (the engine keeps compiled modules by name)', () => {
  const m = JSON.parse(read('manifest.json')), p = read('parent.js');
  assert.equal(m.permissions, undefined); assert.equal(m.content_scripts, undefined); assert.equal(m.background, undefined);
  assert.equal(m.browser_specific_settings.gecko.id, 'back@kestrel.app');
  for (const f of fs.readdirSync(DIR).filter((n) => n.endsWith('.sys.mjs'))) assert.ok(/^(?:child|parent)\d+\.sys\.mjs$/.test(f) && p.includes("'" + f + "'"), f);
});

test('IB2: the actor really is registered when the extension starts, once, and taken away when it stops (the engine\'s ExtensionAPI already has methods named on, off, once and emit: a flag with one of those names is always "true")', () => {
  const calls = [];
  class ExtensionAPI { constructor(extension) { this.extension = extension; } on() {} off() {} once() {} emit() {} onManifestEntry() {} onShutdown() {} destroy() {} getAPI() {} }
  const ctx = { ExtensionAPI, ChromeUtils: { registerWindowActor: (n, o) => calls.push(['add', n, o]), unregisterWindowActor: (n) => calls.push(['remove', n]) } };
  vm.createContext(ctx); vm.runInContext(read('parent.js'), ctx, { filename: 'parent.js' });
  const api = new ctx.kestrelBack({ rootURI: { resolve: (f) => 'jar:file:///data/app/base.apk!/assets/kestrel-back/' + f } });   // what the engine really gives
  api.onShutdown(); assert.deepEqual(calls, []);
  api.onStartup(); api.onStartup();
  assert.equal(calls.length, 1); assert.deepEqual(calls[0].slice(0, 2), ['add', 'KestrelBack']);
  const o = calls[0][2];
  assert.equal(o.safeForUntrustedWebProcess, true);                                   // Firefox 162 matches no web page's process without it
  for (const half of [o.parent, o.child]) { const [, f] = /^resource:\/\/android\/assets\/kestrel-back\/([\w.]+)$/.exec(half.esModuleURI) || []; assert.ok(f && fs.existsSync(path.join(DIR, f)), half.esModuleURI); }   // the engine refuses modules from jar: addresses
  assert.deepEqual(Object.keys(o.child.events), ['beforeunload']);
  api.onShutdown(); api.onShutdown();
  assert.deepEqual(calls.slice(1), [['remove', 'KestrelBack']]);
});
