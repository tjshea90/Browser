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
const Ci = { nsIContentPolicy: { TYPE_INTERNAL_IMAGE_FAVICON: 41, TYPE_INTERNAL_EVENTSOURCE: 34, TYPE_DOCUMENT: 6, TYPE_MEDIA: 15 }, nsIDocumentLoader: 'loader', nsIDocShellTreeItem: { typeAll: 0x7fffffff }, nsIDocShell: { ENUMERATE_FORWARDS: 0 }, nsIRequest: 'request', nsIImageLoadingContent: { PENDING_REQUEST: 1 }, nsIHttpChannel: 'http' };
class Channel { constructor(o) { Object.assign(this, { loadFlags: 0, loadInfo: { internalContentPolicyType: 19 }, cancelled: 0 }, o); } QueryInterface() { return this; } cancel() { this.cancelled++; } }
Ci.nsIChannel = Channel; Channel.LOAD_DOCUMENT_URI = 1 << 16;
class Socket { constructor() { this.cancelled = 0; } QueryInterface() { return this; } cancel() { this.cancelled++; } }      // a WebSocket is a request but not a channel

/** Loads one half; the timers are the test's own ([tick] runs what is due). */
function load(name, extra) {
  const timers = []; let now = 0, id = 0;
  const src = read(name).replace(/^import .*$/m, '').replace(/^export /gm, '') + '\n;globalThis.__out = typeof KestrelBackChild !== "undefined" ? KestrelBackChild : KestrelBackParent;';
  const ctx = Object.assign({ Ci, Cr: { NS_BINDING_ABORTED: 0x804b0002 }, JSWindowActorChild: class {}, JSWindowActorParent: class {}, console, Components: { stack: null },
    setTimeout: (f, ms) => { timers.push({ at: now + ms, f, id: ++id }); return id; }, clearTimeout: (x) => { const i = timers.findIndex((t) => t.id === x); if (i >= 0) timers.splice(i, 1); } }, extra);
  vm.createContext(ctx); vm.runInContext(src, ctx, { filename: name });
  return { Actor: ctx.__out, ctx, timers, tick(ms) { const end = now + ms; for (;;) { timers.sort((a, b) => a.at - b.at); if (!timers.length || timers[0].at > end) break; const t = timers.shift(); now = t.at; t.f(); } now = end; } };
}
function shellOf(requests, log) {
  const group = { requests, removed: [], set canceledReason(v) { log.push('reason ' + v); }, removeRequest(r) { this.removed.push(r); const i = requests.indexOf(r); if (i >= 0) requests.splice(i, 1); } };
  const s = { loadGroup: group, nsIDocumentLoader: { stop() { log.push('stop'); requests.length = 0; } }, QueryInterface() { return s; }, getAllDocShellsInSubtree() { return [s].concat(s.kids || []); } };
  return s;
}
function child(requests, active, page) {
  const h = load('child2.sys.mjs'), a = new h.Actor(), log = [], sent = [];
  a.docShell = shellOf(requests, log); const shown = [];                                                        // the listeners the helper puts on the page's window
  a.document = Object.assign({ activeElement: active || null, images: [] }, page);
  const listen = (kind, list) => (n, f, o) => { assert.equal(n, kind); assert.ok(o.mozSystemGroup, 'after the listeners of the page'); list.push(f); }, going = [];
  a.contentWindow = { windowUtils: h.utils = { suspendedByBrowsingContextGroup: false, resumeTimeouts() { log.push('awake'); } }, addEventListener: listen('pageshow', shown), navigation: { addEventListener: listen('navigate', going), removeEventListener: (n, f, o) => { assert.ok(n === 'navigate' && o.mozSystemGroup && going.includes(f)); going.splice(going.indexOf(f), 1); } } };
  h.going = going; h.tap = () => a.handleEvent({ type: 'click' });
  a.sendAsyncMessage = (n) => sent.push(n);
  h.show = (persisted) => shown.slice().forEach((f) => f({ persisted }));
  /** The engine's `navigate` event: only for web addresses the page itself asks for. */
  h.navigate = (o) => going.slice().forEach((f) => f(Object.assign({ defaultPrevented: false, destination: { sameDocument: false }, downloadRequest: null, navigationType: 'push' }, o)));
  h.script = (...files) => { h.ctx.Components.stack = ['resource://android/assets/kestrel-back/child2.sys.mjs', ...files].reduceRight((caller, filename) => ({ filename, caller }), null); };
  h.script();
  if (!page || page.parsed !== false) a.handleEvent({ type: 'DOMContentLoaded' });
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

test('IB2: a page whose own scripts have not all run yet (no DOMContentLoaded) is left to the engine: it would come back half built', () => {
  const h = child([new Channel()], null, { parsed: false }); h.leave(); assert.deepEqual(h.log, []); assert.equal(h.timers.length, 0);
  h.a.handleEvent({ type: 'DOMContentLoaded' }); h.leave(); assert.deepEqual(h.log, ['stop']);
});

test('IB2: a second tap while the first link\'s page is still on its way: that load is stopped too (it would count as an open request)', () => {
  const h = child([nextPage()]); h.leave(); assert.deepEqual(h.log, ['stop']);
  const k = child([]); k.leave(); assert.deepEqual(k.log, [], 'nothing open: nothing to stop');
});

test('IB2: pictures that were on their way when the page was left are asked for again when it comes back, and only those', async () => {
  const pic = (complete, currentSrc) => ({ complete, currentSrc, again: 0, set: 0, getRequest(which) { return which === 1 && this.over || null; }, getAttribute() { return 'https://a/real.jpg'; }, setAttribute(n, v) { assert.deepEqual([n, v], ['src', 'https://a/real.jpg']); this.set++; }, forceReload() { this.again++; if (this.gone) throw new Error('no address'); } });
  const done = pic(true, 'https://a/1.jpg'), half = pic(false, 'https://a/2.jpg'), gone = Object.assign(pic(false, 'https://a/3.jpg'), { gone: true }), half2 = pic(false, 'https://a/4.jpg'), later = pic(false, '');
  const h = child([new Channel()], null, { images: [done, half, gone, half2, later] });
  h.leave(); half.complete = half2.complete = gone.complete = true;                       // a cancelled picture counts as "complete"
  h.show(false); assert.equal(half.again, 0, 'the page was still loading: the stop ends that and the engine says so with a pageshow of its own');
  h.show(true); assert.deepEqual([done, half, gone, half2, later].map((p) => p.again), [0, 1, 1, 1, 0]);
  h.show(true); assert.equal(half.again, 1, 'once');
  const over = Object.assign(pic(false, 'https://a/small.jpg'), { over: {} }), o = child([new Channel()], null, { images: [over] }); o.leave(); o.show(true);
  assert.deepEqual([over.set, over.again], [1, 0], 'one that was to replace a placeholder: its own address, not the placeholder once more');
  const reqs = [], late = pic(false, 'https://a/5.jpg'), k = child(reqs, null, { images: [late] });
  k.leave(); assert.equal(k.log.length, 0); reqs.push(nextPage(), new Channel()); k.a.receiveMessage({ name: 'KestrelBack:Quiet' }); k.show(true); assert.equal(late.again, 1, 'also the ones that began while the page was being left');
});

test('LV1: the page behind the Home screen is woken inside the engine\'s own load step, before anything else is done with it, and only when the app asks for the next page', () => {
  const rest = (page, files, o) => { const h = child(o && o.open ? [new Channel()] : [], null, page); h.utils.suspendedByBrowsingContextGroup = !(o && o.up); h.script(...(files || [])); h.leave(o && o.ev); return h.log.join(); };
  assert.equal(rest(), 'awake'); assert.equal(rest({}, [], { open: 1 }), 'awake,stop');
  { const h = child([]); h.utils.suspendedByBrowsingContextGroup = true; h.leave(); assert.deepEqual(h.sent, ['KestrelBack:Rest'], 'the parent half hears of it'); }
  assert.equal(rest({ parsed: false }), 'awake', 'also a page that was left in the middle: the engine keeps it, too'); assert.equal(rest({}, [], { ev: { returnValue: 'sure?' } }), 'awake');
  assert.equal(rest({}, ['https://site.example/app.js']), '', 'its own script leaves the page behind Home: it stays at rest'); assert.equal(rest({}, [], { up: 1 }), '', 'a page in front');
});

test('IB2: nothing is stopped when the page asks "leave this page?"', () => {
  for (const ev of [{ defaultPrevented: true }, { returnValue: 'sure?' }, { type: 'pagehide' }]) { const h = child([new Channel()]); h.leave(ev); assert.deepEqual(h.log, [], JSON.stringify(ev)); }
});

test('IB2: a page that opens an app stays and keeps its requests: a tapped mailto:, tel: or intent: link, a link that a script clicks, and any script of the page (a timer, a button, a javascript: link, a link whose own address is a web page)', () => {
  const kept = (el, files, tap) => { const h = child([new Channel()], el); if (tap) h.tap(); h.script(...(files || [])); h.leave(); return !h.log.length; };
  const page = 'https://site.example/app.js', any = [null, { localName: 'body' }, { localName: 'button' }, { localName: 'a', protocol: 'javascript:' }, { localName: 'a', protocol: 'https:' }, { localName: 'a', protocol: 'mailto:' }];
  for (const el of any) { assert.ok(kept(el, [], true), 'after a tap, no script on the way, focus on ' + JSON.stringify(el)); assert.ok(kept(el, [page], true)); assert.ok(kept(el, [page]), 'a timer'); }
  assert.ok(kept(null, ['resource://gre/modules/x.sys.mjs', 'moz-extension://1/content.js', page]));
  for (const p of ['mailto:', 'tel:', 'intent:', 'market:', 'vnd.youtube:', 'someapp:']) {
    const link = { localName: 'a', protocol: p };
    for (const el of [link, { localName: 'area', protocol: p }, { localName: 'iframe', contentDocument: { activeElement: link } }, { localName: 'x-card', shadowRoot: { activeElement: { localName: 'x-link', shadowRoot: { activeElement: link } } } }]) assert.ok(kept(el), p + ' ' + el.localName);
  }
});

test('IB2: a web page that is on its way does stop the old one: after a tap whatever the engine announces with `navigate`, also from a script; without a tap a typed address or a bookmark (no script, anything focused)', () => {
  const stops = (nav, files, el) => { const h = child([new Channel()], el); h.tap(); h.script(...(files || [])); h.navigate(nav); h.leave(); return h.log.length === 1; };
  assert.ok(stops({})); assert.ok(stops({}, ['https://site.example/app.js'], { localName: 'button' }));
  for (const nav of [{ defaultPrevented: true }, { destination: { sameDocument: true } }, { downloadRequest: 'file.zip' }, { navigationType: 'reload' }, { navigationType: 'replace' }, { navigationType: 'traverse' }]) assert.ok(!stops(nav), JSON.stringify(nav));
  for (const el of [null, { localName: 'input' }, { localName: 'a', protocol: 'https:' }, { localName: 'a', protocol: 'blob:' }, { localName: 'a', protocol: '' }, { localName: 'iframe', contentDocument: null }]) { const h = child([new Channel()], el); h.leave(); assert.deepEqual(h.log, ['stop'], JSON.stringify(el)); }
  const g = child([new Channel()]); g.script('resource://gre/actors/GeckoViewContentChild.sys.mjs'); g.leave(); assert.deepEqual(g.log, ['stop'], 'the engine\'s own scripts are not the page\'s');
});

test('IB2: an announcement counts once, and only for the beforeunload right after it', () => {
  const h = child([new Channel()]); h.tap(); h.navigate({}); h.tick(1); h.leave(); assert.deepEqual(h.log, [], 'too late');
  const reqs = [new Channel()], k = child(reqs); k.tap(); k.navigate({}); k.leave(); assert.equal(k.log.length, 1);
  reqs.push(new Channel()); k.script('https://site.example/app.js'); k.leave(); assert.equal(k.log.length, 1, 'the same breath, but this one opens an app: https first, intent: right after it, from a script of the page');
  k.script(); k.tap(); k.leave(); assert.equal(k.log.length, 1, 'or from a link that a script clicks: a new click, and no announcement for it');
});

test('IB2: the app takes the tapped link back and loads it itself (without its tracking marks, or with https): that second load is not announced, and stops the old page and the load that was taken back all the same', () => {
  const reqs = [new Channel()], h = child(reqs, { localName: 'a', protocol: 'http:' }); h.tap(); h.navigate({}); h.leave(); assert.equal(h.log.length, 1);
  reqs.push(nextPage()); h.tick(40); h.leave(); assert.equal(h.log.length, 2); assert.equal(reqs.length, 0);
  const k = child([new Channel()]); k.tap(); k.navigate({}); k.tick(40); k.leave(); assert.deepEqual(k.log, [], 'announced, but the page took it over itself (navigateEvent.intercept: no beforeunload) and stays: what comes later may open an app');
});

test('IB2: `navigate` is listened to only for two seconds after a tap (while anything listens, Back within a site waits for the page that is left), once however often the person taps', () => {
  const h = child([]); assert.equal(h.going.length, 0, 'not without a tap');
  h.tap(); h.tap(); assert.equal(h.going.length, 1); h.tick(1500); h.tap(); h.tick(1500); assert.equal(h.going.length, 1, 'counted from the last tap');
  h.tick(600); assert.equal(h.going.length, 0); assert.equal(h.timers.length, 0);
  h.tap(); assert.equal(h.going.length, 1, 'and again at the next tap');
});

test('IB2: a page that had something open when it was left tells the parent half at once (it often asks again straight away, and a near server or the cache answers before the first look); it is then not watched as well', () => {
  const h = child([new Channel()]); h.leave(); assert.deepEqual(h.sent, ['KestrelBack:Busy']); assert.equal(h.timers.length, 0);
  const k = child([nextPage()]); k.leave(); assert.deepEqual(k.sent, [], 'only the taken-back load was open: nothing of the page itself'); assert.equal(k.timers.length, 1);
  const reqs = [], two = child(reqs); two.leave(); reqs.push(nextPage(), new Channel()); two.leave(); assert.equal(two.sent.length, 1); reqs.push(nextPage(), new Channel()); two.tick(1000); assert.equal(two.sent.length, 1, 'the watch of the first tap has ended');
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
  const d = child([]); d.leave(); d.a.docShell.kids = [shellOf([nextPage()], [])]; d.tick(1000); assert.equal(d.timers.length, 0, 'the document of a frame is not the next page'); assert.deepEqual(d.sent, []);
  const r = [], two = child(r); two.leave(); r.push(nextPage()); two.tick(5); two.leave(); r.push(nextPage()); two.tick(400); assert.equal(two.timers.length, 1, 'a second tap: the first watch ends');
});

test('IB2: a page that answers the end of a request with a new one (a log line) is stopped again before the engine looks; one that does so for ever is given up after three times', () => {
  const reqs = [new Channel()], h = child(reqs), stop = h.a.docShell.nsIDocumentLoader.stop; let logs = 1;
  h.a.docShell.nsIDocumentLoader.stop = () => { stop(); if (logs-- > 0) reqs.push(new Channel()); };
  h.leave(); assert.deepEqual(h.log, ['stop', 'stop']); assert.equal(reqs.length, 0);
  const q = [new Channel()], k = child(q), s = k.a.docShell.nsIDocumentLoader.stop;
  k.a.docShell.nsIDocumentLoader.stop = () => { s(); q.push(new Channel()); };
  k.leave(); assert.equal(k.log.length, 3); assert.equal(q.length, 1);
});

test('IB2: asked by the parent half, the old page cancels everything it and its frames have open, but never the next page itself; what it starts in answer to that is cancelled too', async () => {
  const next = nextPage(), a = new Channel(), b = new Socket(), c = new Channel(), reqs = [], h = child(reqs);
  reqs.push(next, a, b); h.a.docShell.kids = [shellOf([c], [])];
  const told = h.a.receiveMessage({ name: 'KestrelBack:Quiet' }), log = new Channel(); reqs.push(log);
  h.tick(15); assert.equal(await told, true); assert.equal(log.cancelled, 1);
  assert.equal(next.cancelled, 0); assert.deepEqual([a.cancelled, b.cancelled, c.cancelled], [1, 1, 1]);
  assert.deepEqual(reqs, [next]);
  const stays = new Channel(), k = child([stays]);
  k.a.receiveMessage({ name: 'KestrelBack:Quiet' });
  assert.equal(stays.cancelled, 0, 'no next page on its way: the page stays and keeps its requests');
});

function parent() {
  const topics = [], h = load('parent2.sys.mjs', { Services: { obs: { addObserver: (w, t) => { topics.push(t); h.watcher = w; }, removeObserver: (w, t) => { topics.splice(topics.indexOf(t), 1); } } } });
  h.topics = topics;
  h.actor = (id, answer) => { const a = new h.Actor(); a.browsingContext = { id, top: { embedderElement: a.view = { docShellIsActive: false, frameLoader: { remoteTab: { priorityHint: true } }, on: [], addEventListener(n, f) { assert.equal(n, 'DidChangeBrowserRemoteness'); this.on.push(f); }, removeEventListener(n, f) { this.on = this.on.filter((x) => x !== f); }, swap() { this.on.slice().forEach((f) => f()); } } } }; a.asked = 0; a.sendQuery = () => { a.asked++; return answer || Promise.resolve(true); }; return a; };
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

test('LV1: the tab of a page that lay at rest behind the Home screen becomes active when the engine has put the next page in its place, not when that page only answers; nothing else wakes it', () => {
  const rest = { name: 'KestrelBack:Rest' };
  const h = parent(), a = h.actor(7); a.receiveMessage(rest); assert.equal(h.topics.length, 3);
  h.response(8); h.response(7, { responseStatus: 302 }); h.response(7, { responseStatus: 204 }); h.response(7, { responseStatus: 304 }); h.response(7, { headers: { 'content-type': 'text/html', 'content-disposition': 'attachment; filename=a.html' } });
  h.response(7, { loadInfo: { externalContentPolicyType: 2, browsingContextID: 7 } });
  assert.equal(a.view.docShellIsActive, false, 'another tab, a redirect, an empty answer, a stored copy that is only checked, a download, a picture');
  const ch = h.response(7, { headers: { 'content-type': 'application/pdf' } });
  assert.equal(ch.held, 0, 'nothing waits'); assert.equal(a.view.docShellIsActive, false, 'not with the answer: the engine has not decided about the old page yet'); a.view.swap(); assert.equal(a.view.docShellIsActive, true); assert.equal(a.view.on.length, 0); assert.deepEqual(h.topics, []); assert.equal(h.timers.length, 0);
  const b = h.actor(9); b.view.frameLoader.remoteTab.priorityHint = false; b.receiveMessage(rest); h.response(9); b.view.swap(); assert.equal(b.view.docShellIsActive, false, 'another tab is in front by now'); const e = h.actor(12); e.receiveMessage(rest); h.response(12); e.view.frameLoader.remoteTab.priorityHint = false; e.view.swap(); assert.equal(e.view.docShellIsActive, false, 'another tab came to the front after the answer'); const g = h.actor(13); g.receiveMessage(rest); h.response(13); h.tick(5001); assert.equal(g.view.on.length, 0, 'no such change: forgotten');
  const c = h.actor(10); c.receiveMessage(rest); h.tick(31000); assert.deepEqual(h.topics, [], 'forgotten after half a minute: the app wakes the tab when the page has landed');
  const d = h.actor(11); d.receiveMessage(rest); d.didDestroy(); assert.deepEqual(h.topics, []);
});

test('LV1: a page at rest that also had something open: the answer waits for it as ever, and the tab becomes active with the change of pages after that', async () => {
  const h = parent(), a = h.actor(7); a.receiveMessage({ name: 'KestrelBack:Rest' }); a.receiveMessage(busy); assert.equal(h.topics.length, 3, 'listened to once');
  const ch = h.response(7); assert.equal(ch.held, 1); await null; await null; await null;
  assert.equal(ch.resumed, 1); assert.equal(a.view.docShellIsActive, false); a.view.swap(); assert.equal(a.view.docShellIsActive, true); assert.deepEqual(h.topics, []);
});

test('IB2: a busy page whose next page never answers is forgotten after half a minute, and when it is closed', () => {
  const h = parent(), a = h.actor(7); a.receiveMessage(busy); h.tick(31000); assert.deepEqual(h.topics, []);
  const b = h.actor(8); b.receiveMessage(busy); b.didDestroy(); assert.deepEqual(h.topics, []); assert.equal(h.timers.length, 0);
});

test('IB2: the extension asks for no permission, has no page scripts, and names its files by number (the engine keeps compiled modules by name)', () => {
  const m = JSON.parse(read('manifest.json')), p = read('parent.js');
  assert.equal(m.permissions, undefined); assert.equal(m.content_scripts, undefined); assert.equal(m.background, undefined);
  assert.equal(m.browser_specific_settings.gecko.id, 'back@kestrel.app');
  assert.deepEqual(m.experiment_apis.kestrelBack.parent.events, ['startup'], 'without it the engine never runs parent.js');
  for (const f of fs.readdirSync(DIR).filter((n) => n.endsWith('.sys.mjs'))) assert.ok(/^(?:child|parent)\d+\.sys\.mjs$/.test(f) && p.includes("'" + f + "'"), f);
});

test('IB2: the actor really is registered when the extension starts, from the engine\'s own kind of address, and stays when the app switches the extension off again (it is only on for a moment: an extension that is on slows every start of the engine)', () => {
  const calls = [], proof = {}; let known = false, broken = null;
  class ExtensionAPI { constructor(extension) { this.extension = extension; } on() {} off() {} once() {} emit() {} onManifestEntry() {} onShutdown() {} destroy() {} getAPI() {} }   // the engine's own class has methods of these names: a flag called `on` is always "true"
  const ctx = { ExtensionAPI, ChromeUtils: { registerWindowActor: (n, o) => { if (broken) throw broken; if (known) throw Object.assign(new Error('exists'), { name: 'NotSupportedError' }); known = true; calls.push([n, o]); }, unregisterWindowActor: () => assert.fail('it stays') }, Services: { prefs: { getDefaultBranch: () => ({ setBoolPref: (n, v) => { proof[n] = v; } }) } } };
  vm.createContext(ctx); vm.runInContext(read('parent.js'), ctx, { filename: 'parent.js' });
  const start = () => { const api = new ctx.kestrelBack({ rootURI: { resolve: (f) => 'jar:file:///data/app/base.apk!/assets/kestrel-back/' + f } }); api.onStartup(); api.onShutdown(); };   // the address the engine really gives
  start(); start();
  assert.equal(calls.length, 1); assert.equal(calls[0][0], 'KestrelBack'); assert.deepEqual(proof, { 'kestrel.back.registered': true });
  assert.ok(fs.readFileSync(path.join(DIR, '..', '..', 'kotlin', 'app', 'kestrel', 'browser', 'web', 'InstantBack.kt'), 'utf8').includes('PROOF = "kestrel.back.registered"'));
  const o = calls[0][1];
  assert.equal(o.safeForUntrustedWebProcess, true);                                   // Firefox 162 matches no web page's process without it
  for (const half of [o.parent, o.child]) { const [, f] = /^resource:\/\/android\/assets\/kestrel-back\/([\w.]+)$/.exec(half.esModuleURI) || []; assert.ok(f && fs.existsSync(path.join(DIR, f)), half.esModuleURI); }   // the engine refuses modules from jar: addresses
  assert.deepEqual(JSON.parse(JSON.stringify(o.child.events)), { DOMContentLoaded: { capture: true, mozSystemGroup: true }, beforeunload: { capture: true, mozSystemGroup: true }, click: { capture: true, wantUntrusted: true } });   // the system group: after the page's own listeners; the click before them
  assert.deepEqual([...o.matches], ['http://*/*', 'https://*/*']); assert.deepEqual([...o.messageManagerGroups], ['browsers']); assert.equal(o.allFrames, undefined);
  broken = new Error('something else'); delete proof['kestrel.back.registered']; assert.throws(start, /something else/); assert.deepEqual(proof, {}, 'no proof: the app then lets the page script go on as before');
});
