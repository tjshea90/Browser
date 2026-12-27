'use strict';
// Kestrel Shields, background page. Sub-resource requests are decided HERE by engine.js (a port of the app's filter engine over an image of the app's lists), synchronously:
// no message to the app per request. The app only answers one question per page ("does blocking apply to this site?" = cfg) and hands over the list image in chunks (img).
// While no engine is loaded yet (start-up, a failed transfer) every request is still sent to the app one by one - the older, slower path - so
// nothing is ever left unblocked. Documents are NOT handled here (the app's NavPolicy and malware screen do that). Design: research/D1-DESIGN.md.
var NATIVE = 'kestrel';
var E = KestrelEngine;
// ACC1: a tab that is signed in with an ADDED account of a site has its own cookie store in the engine ("firefox-container-" + the account's id, 12 characters). A message about such a tab's page says which account
// it is (`ac`): two accounts can show the same address, and the app must not take one for the other. Empty (and one comparison per message) while no account was added; the ordinary login and private tabs have none.
// The id is learned from the TAB (sender.tab.cookieStoreId, from the first message of its first page on). The engine never names it in a webRequest event: there `cookieStoreId` knows Firefox's own containers only and says
// "firefox-default" for every account (WebRequest.sys.mjs, getCookieStoreIdForOriginAttributes; found by the review of 2026-12-27).
var tabAcc = new Map();  // tabId -> the account's id
function accOf(store) { return (typeof store === 'string' && store.length === 30 && store.slice(0, 18) === 'firefox-container-') ? store.slice(18) : ''; }
// A request of a site's worker has no tab (-1): while accounts are in use the app has to find out itself whose page it is for (1), and take none when that is not clear. undefined = nothing is added to the message.
function whose(tabId) { return tabId < 0 && tabAcc.size !== 0 ? 1 : undefined; }
function send(o, tabId) {
  if (tabId !== undefined && tabAcc.size !== 0) { var a = tabAcc.get(tabId); if (a !== undefined) o.ac = a; }
  return browser.runtime.sendNativeMessage(NATIVE, JSON.stringify(o));
}

// ---------------------------------------------------------------- engine state
var engine = null;       // the loaded KestrelEngine instance (null until the first image arrived)
var engineGen = 0;       // generation of that image (the app's Engine.generation)
var pulling = false;
var pullFailures = 0, pullRetryAt = 0;
var engineOff = false;   // too many errors: back to the per-request path for the rest of the session
var stats = { checks: 0, us: 0, maxUs: 0, slow: 0, hist: [0, 0, 0, 0, 0, 0, 0], legacy: 0, legacyUs: 0, errors: 0, loadMs: 0, pulls: 0, last: '' };
var MODE_OFF = 0, MODE_ON = 1, MODE_LEGACY = 2;

// ---------------------------------------------------------------- per-page configuration ("cfg"): one question per main-frame navigation
var cfgMode = new Map();   // page host -> MODE_*
var cfgAt = new Map();     // page host -> when the answer arrived
var cfgFlags = new Map();  // page host -> flags from the app (1 = the pop-up and redirect guard applies, 2 = embeds wait for a tap, 4 = stand-ins for blocked files and scriptlets are allowed)
var cfgWait = new Map();   // page host -> promise of the answer being fetched
var hlsCap = 0;            // ANS52h: pixels of the LONGER side above which a rung of an HLS master playlist is taken out (0 = off); the app's 6th field of every page answer
var bkMode = 0;           // BK10 (owner 2026-11-21, RX3-BK5): 1 = pages that forbid caching may be made cacheable so Back is instant (the app's 7th field of every page answer; Settings > Instant Back)
var codecCfg = '';         // ANS52g: the video format policy the app last sent with a page answer (5th field; "" = none), handed to the pages as `cx` (codec-main.js)
var CFG_MAX = 300;
var CFG_TTL = 60000;       // a Shields switch changed in Settings reaches pages that are already open within this time (a switch on the page itself reloads it at once)
function askCfg(host) {
  var p = cfgWait.get(host);
  if (p) return p;
  p = send({ k: 'cfg', h: host }).then(function (r) {
    cfgWait.delete(host);
    var parts = ((typeof r === 'string') ? r : '').split(':'); // "<mode>:<generation>:<content id>"
    if (parts.length < 2) { jcMark(host, host); return MODE_OFF; } // not an answer from the app: do not cache, never break the page
    if (parts.length > 7) jcSwitch(parts[7] === '1' ? 1 : 0); // SPD2: 8th = the engine of this process keeps scripts in memory (an older app sends none: off)
    var mode = parts[0] === '1' ? MODE_ON : (parts[0] === 'L' ? MODE_LEGACY : MODE_OFF);
    if (cfgMode.size >= CFG_MAX) { var old = cfgMode.keys().next().value; cfgMode.delete(old); cfgAt.delete(old); cfgFlags.delete(old); }
    // generation 0 = the app's lists are still loading: the answer is provisional (the site allow-list is not known yet), so it is asked again in a few seconds instead of after a minute
    cfgMode.set(host, mode); cfgAt.set(host, (parseInt(parts[1], 10) > 0) ? Date.now() : Date.now() - CFG_TTL + 3000);
    if (typeof hostMode === 'function') hostMode(host, mode, parseInt(parts[1], 10) || 0);   // CPF1 F1: tabs on a Shields-off site stop paying for their sub-resources (and start again when the site is judged)
    cfgFlags.set(host, parseInt(parts[3], 10) || 0);
    if (parts.length > 4) codecCfg = String(parts[4]).slice(0, 160); // an answer of an older app (or for no host) has no 5th field: the last policy stays
    if (parts.length > 5) { var hc = parseInt(parts[5], 10); hlsCap = (hc >= 320 && hc <= 20000) ? hc : 0; } // ANS52h: the 6th is the picture size cap in pixels (nothing sensible = off)
    if (parts.length > 6) bkMode = parts[6] === '1' ? 1 : (parts[6] === '2' ? 2 : 0); // BK10: 7th = instant Back for no-store pages (an older app sends none: off); IB2: 2 = on, and the helper extension stops the page that is left
    noteGeneration(parseInt(parts[1], 10) || 0);
    if (mode !== MODE_LEGACY) wantImage(parseInt(parts[1], 10) || 0, parts[2] || '');
    if (jc === 1) { jcAnswer(host, mode); if (jcBusy) return jcBusy.then(function () { return mode; }); } // SPD2: a site that ran unjudged is judged again: its remembered scripts go first
    return mode;
  }, function () { cfgWait.delete(host); jcMark(host, host); return MODE_OFF; }); // the app could not answer: fail open
  cfgWait.set(host, p);
  return p;
}

// ---------------------------------------------------------------- the list image: a saved copy at start-up, otherwise a transfer in chunks; replaced atomically
var engineId = ''; // content id of the loaded image (the app's ExtImage.contentId): equal ids mean equal bytes
function noop() {}
function b64Into(s, out, at) {
  var bin = atob(s), n = bin.length;
  for (var i = 0; i < n; i++) out[at + i] = bin.charCodeAt(i);
  return n;
}
function later(ms) { return new Promise(function (res) { setTimeout(res, ms); }); }

// The last image is kept in the extension's own IndexedDB, so a new launch has an engine before the first request instead of transferring the lists again.
function idb() {
  return new Promise(function (res, rej) {
    var r = indexedDB.open('kestrel-engine', 1);
    r.onupgradeneeded = function () { r.result.createObjectStore('img'); };
    r.onsuccess = function () { res(r.result); };
    r.onerror = function () { rej(r.error); };
  });
}
function idbDo(mode, f) {
  return idb().then(function (db) {
    return new Promise(function (res, rej) {
      var tx = db.transaction('img', mode), out = f(tx.objectStore('img'));
      tx.oncomplete = function () { db.close(); res(out && out.result); };
      tx.onerror = tx.onabort = function () { db.close(); rej(tx.error); };
    });
  });
}
var cacheLoaded = (function () {
  var t0 = performance.now();
  return idbDo('readonly', function (st) { return st.get('current'); }).then(function (rec) {
    if (!rec || !rec.buf || !rec.id) return;
    // throws when damaged. SPD1d: a copy saved with its fingerprint was fully verified when it came from the app: check the fingerprint, warm up 3 rounds (was the full sum + 8)
    var e = E.create(rec.buf, typeof rec.sample === 'number' ? { sample: rec.sample, warmRounds: 3 } : null);
    if (engine === null) { engine = e; engineId = rec.id; engineGen = -1; stats.loadMs = Math.round(performance.now() - t0); stats.last = 'saved copy ' + rec.id; }
  }).catch(function (e) {
    stats.last = 'saved copy unusable: ' + (e && e.message);
    idbDo('readwrite', function (st) { return st.delete('current'); }).catch(noop);
  });
})();

function wantImage(gen, id) { cacheLoaded.then(function () { wantImage2(gen, id); }); }
function wantImage2(gen, id) {
  if (gen <= 0 || pulling || engineOff) return;
  if (id && id === engineId) { engineGen = gen; return; } // the copy we hold IS the app's current lists
  if (gen === engineGen || Date.now() < pullRetryAt) return;
  pulling = true;
  var t0 = performance.now(), buf = null, got = 0, total = 0, i = 0, tFetch = 0, tDecode = 0, encMs = 0, tSend = 0, newId = '';
  function next() {
    tSend = performance.now();
    return send({ k: 'img', g: gen, i: i }).then(function (r) {
      tFetch += performance.now() - tSend;
      if (typeof r !== 'string' || r.length === 0) throw new Error('the app no longer has generation ' + gen);
      var body = r;
      if (i === 0) { // "<gen>:<total bytes>:<chunk bytes>:<encode ms>:<content id>:" then base64
        var h = r.split(':', 5);
        if (h.length < 5 || parseInt(h[0], 10) !== gen) throw new Error('image header');
        total = parseInt(h[1], 10); encMs = parseInt(h[3], 10) || 0; newId = h[4];
        if (!(total > 0 && total < 64 * 1024 * 1024)) throw new Error('image size ' + total);
        buf = new Uint8Array(total);
        body = r.substring(h[0].length + h[1].length + h[2].length + h[3].length + h[4].length + 5);
      }
      if (got + Math.floor(body.length * 3 / 4) > total + 3) throw new Error('image overrun');
      var td = performance.now();
      got += b64Into(body, buf, got);
      tDecode += performance.now() - td;
      i++;
      if (got < total) return later(0).then(next); // yield between chunks: this thread also serves page loads
      if (got !== total) throw new Error('image length');
      var tc = performance.now();
      engine = E.create(buf.buffer); engineGen = gen; engineId = newId; pullFailures = 0; stats.pulls++;
      if (jc === 1) jcEmpty('lists');                                              // SPD2: a script the old lists let through may be on the new ones
      stats.loadMs = Math.round(performance.now() - t0);
      stats.last = 'image ' + gen + ' from the app: ' + i + ' chunks, waiting for the app ' + Math.round(tFetch) + ' ms (its encode ' + encMs + ' ms), base64 decode ' + Math.round(tDecode) + ' ms, verify+warm-up ' + Math.round(performance.now() - tc) + ' ms';
      idbDo('readwrite', function (st) { return st.put({ id: newId, buf: buf.buffer, sample: E.sample(buf.buffer) }, 'current'); }).catch(noop); // keep it for the next launch
    });
  }
  next().catch(function (e) {
    pullFailures++; stats.last = 'image ' + gen + ' failed: ' + (e && e.message);
    if (pullFailures >= 5) engineOff = true; else pullRetryAt = Date.now() + 5000 * pullFailures;
  }).then(function () { pulling = false; reportStats(true); });
}

// ---------------------------------------------------------------- counters (blocked requests are added up and sent twice a second)
var pendingCounts = new Map(); // (private ? '1' : '0') + the tab's id + ' ' + page URL -> [ads, trackers, malware, annoyance]
var countTimer = 0;
// AUD9 A1 (stage 2, cheap slice): a count says whether its tab was private, so the app never adds a late private count to a normal tab of the same site (or the other way round)
function countBlock(page, cat, priv, tabId) {   // (by tab: the account is looked up when the count leaves, half a second later)
  var key = (priv ? '1' : '0') + tabId + ' ' + page;
  var a = pendingCounts.get(key);
  if (!a) { a = [0, 0, 0, 0]; pendingCounts.set(key, a); }
  a[cat & 3]++;
  if (!countTimer) countTimer = setTimeout(flushCounts, 500);
}
function flushCounts() {
  countTimer = 0;
  pendingCounts.forEach(function (a, k) { var i = k.indexOf(' '); send({ k: 'cnt', p: k.slice(i + 1), c: a, pv: k.charAt(0) === '1' ? 1 : 0 }, +k.slice(1, i)).catch(function () {}); });
  pendingCounts.clear();
}

// ---------------------------------------------------------------- numbers for Diagnostics (at most one small message every 5 s while requests are being checked)
// RX3-S2 (counters first, research/EXT_COST.md): how often each webRequest listener ran and how long it held the thread, in microseconds, for the extension state line of Diagnostics. Every request of every page goes through
// these on the parent process's main thread; the numbers say which of them is worth a diet before anybody changes one.
var LST = { req: [0, 0], err: [0, 0], cmp: [0, 0], snd: [0, 0], rcv: [0, 0] };
function nowUs() { return (typeof performance !== 'undefined' && performance.now) ? performance.now() * 1000 : Date.now() * 1000; }
function lstTimed(slot, fn) {
  return function () {
    var t = nowUs();
    try { return fn.apply(this, arguments); } finally { slot[0]++; slot[1] += nowUs() - t; }
  };
}
function lstText() {
  var out = [], names = [['req', 'req'], ['rcv', 'rcv'], ['snd', 'snd'], ['cmp', 'done'], ['err', 'err']];
  for (var i = 0; i < names.length; i++) { var s = LST[names[i][0]]; if (s[0] > 0) out.push(names[i][1] + ' ' + s[0] + ' (' + Math.round(s[1]) + ' us)'); }
  if (typeof split === 'object' && split) out.push(splitLine());   // CPF1 F1: whether Shields-off tabs are skipped right now (the plan is set up further down)
  return out.join(', ');
}
// RX4-M0b / M0c (research/REVIEW-EXTERNAL-4.md): what do revalidations and the scriptlet wait cost on this tablet? A conditional request (If-None-Match / If-Modified-Since, answered 304) costs a whole round trip
// on a hotspot; the first navigation to a site that has scriptlet rules waits up to SL_WAIT_MS for the app. Counters only, sent as one text with the stats message (Diagnostics > Blocker). Which webRequest event
// carries the 304 in Gecko is not known (headers received, or completed): both are counted, so the first Diagnostics paste says which one it is.
var rv = { pages: 0, all: 0, cache: 0, h304: 0, c304: 0, ms304: 0, wn: 0, ws: 0, wx: 0, wc: 0 }, rvStart = new Map();
function rvText() {
  if (rv.all === 0 && rv.wn === 0) return '';
  return 'pages ' + rv.pages + ', requests of frames, styles and xhr (not scripts, pictures or fonts: ND2) ' + rv.all + ', from cache ' + rv.cache + ', 304 seen when headers arrived ' + rv.h304 + ' and when completed ' + rv.c304 + ' (' + rv.ms304 + ' ms in all); scriptlet waits before a page ' + rv.wn + ' (' + rv.ws + ' ms in all, slowest ' + rv.wx + ' ms, ' + rv.wc + ' hit the ' + SL_WAIT_MS + ' ms ceiling)';
}
var statsDirty = false, statsTimer = 0;
function markStats() { // lazy timer: nothing is scheduled while no request is being judged (a permanent interval would wake the page on an idle tablet)
  statsDirty = true;
  if (!statsTimer) statsTimer = setTimeout(function () { statsTimer = 0; reportStats(false); }, 5000);
}
function reportStats(force) {
  if (!force && !statsDirty) return;
  statsDirty = false;
  send({ k: 'st', g: engineGen, n: stats.checks, us: Math.round(stats.us), mx: Math.round(stats.maxUs), sl: stats.slow, hg: stats.hist.join(','), lg: stats.legacy, lu: Math.round(stats.legacyUs), er: stats.errors, jc: jcText(), ld: stats.loadMs, by: engine ? engine.bytes : 0, pl: stats.pulls, off: engineOff ? 1 : 0, lt: lstText(), rv: rvText().slice(0, 300), vx: vcxText().slice(0, 240), hx: hlsText().slice(0, 300), vg: vgtText().slice(0, 300), w: (guardState + ', ' + guardBlocked + ' blocked' + assistText() + skipText() + ' | ' + slState + (slPages ? ', ' + slPages + ' pages ran ' + slCalls + ' calls' + (slBad ? ' (' + slBad + ' failed)' : '') + ', ' + slEarlyPages + ' before the page\'s first script' : '') + (slEarlySet ? ', ' + slEarlySet + ' sites set up early (' + slReg.size + ' kept, ' + slEarlyAsks + ' asks)' : '') + (standIns ? ', ' + standIns + ' blocked files answered with a stand-in' : '') + (slEarlyFail ? ', early error: ' + slEarlyFail : '') + ' | ' + stats.last).slice(0, 400) }).catch(function () {});
}

// ---------------------------------------------------------------- the page report (Diagnostics > Page report)
// A page that is half empty here and fine in another browser is almost always one file that did not arrive (a CDN that cannot be reached, a 404, a reset connection) or one script that threw after a
// blocked file, and none of it is visible to the owner. This keeps one short line for each of those per tab (the CURRENT page only) and hands them to the app once the page has settled:
// 4 s after the last news, at most 3 times per page, nothing for a page nobody could look at. Blocked requests are listed too (a Shields block is the usual suspect), but ours are not "failures".
var pageLog = new Map();   // tabId -> { page, reqs, nb, blocked: [], failed: [], errs: [], sent, key }
var blockedIds = new Set(); // request ids WE cancelled: the browser reports them as errors too, they are not failures
var reportTimers = new Map();
var LOG_MAX = 30;
function shortUrl(u) {
  u = String(u || '');
  var i = u.indexOf('://'); if (i > 0 && i < 8) u = u.slice(i + 3);
  var q = u.indexOf('?'); if (q >= 0) u = u.slice(0, q + 1) + '..';
  return u.length > 110 ? u.slice(0, 108) + '..' : u;
}
function newLog(tabId, url) {
  pageLog.delete(tabId); // a new page: the old lines are history
  pageLog.set(tabId, { page: String(url || '').slice(0, 200), reqs: 0, reqsT: 0, done: 0, nb: 0, blocked: [], failed: [], errs: [], hid: [], sent: 0, key: '' });
  if (pageLog.size > 12) pageLog.delete(pageLog.keys().next().value);
  var t = reportTimers.get(tabId); if (t !== undefined) { clearTimeout(t); reportTimers.delete(tabId); }
}
function reportLater(tabId) {
  var old = reportTimers.get(tabId); if (old !== undefined) clearTimeout(old);
  reportTimers.set(tabId, setTimeout(function () { reportTimers.delete(tabId); sendReport(tabId); }, 4000));
}
function sendReport(tabId) {
  var L = pageLog.get(tabId);
  if (!L || L.sent >= 3) return;
  var key = L.reqs + '|' + L.nb + '|' + L.failed.length + '|' + L.errs.length + '|' + L.hid.length;
  if (key === L.key) return; // nothing new since the last one
  L.key = key; L.sent++;
  send({ k: 'rep', p: L.page, n: L.reqs, nb: L.nb, b: L.blocked, f: L.failed, e: L.errs, h: L.hid }, tabId).catch(function () {});
}
function logBlocked(d) {
  if (d.requestId !== undefined) { blockedIds.add(d.requestId); if (blockedIds.size > 300) blockedIds.delete(blockedIds.values().next().value); }
  var L = pageLog.get(d.tabId); if (!L) return;
  L.nb++; if (L.blocked.length < LOG_MAX) L.blocked.push(d.type + ' ' + shortUrl(d.url));
  reportLater(d.tabId);
}
// ND2 (owner 2026-11-27 recording of a claude.ai load, research/PROFILE_CLAUDE_AI.md): the PARENT process's main thread was 99 % busy for 15 s of that load, and 34-38 % of that was Firefox's own webRequest PLUMBING
// around the extension's listeners (WebRequest.sys.mjs runChannelListener / getRequestData / serializeRequestData / applyChanges: about 5 ms of this tablet per request), not our JavaScript (about 1 %). claude.ai
// asks for about 1,250 JavaScript modules (all from the cache, 14 MB): each of them paid that twice, once for onBeforeRequest (the blocker, which must see everything) and once for onCompleted (1,326 events).
// onCompleted is bookkeeping for the Diagnostics (pending requests when a page is left, cache / 304 counts, HTTP errors in the page report), so it now asks only for pages, frames, style sheets and fetch / XHR
// calls (where a failure or a request still open is what the person feels), no longer for the scripts, pictures and fonts of a page. onErrorOccurred keeps EVERY type: it fires only for a request that failed
// (3 in that load), so it costs nothing per request, and a script or picture that failed to load stays in the page report. Only requests of DONE_TYPES are counted as started (`reqsT`) and as ended, so a
// request whose end is not reported can never look "pending".
var DONE_TYPES = ['main_frame', 'sub_frame', 'stylesheet', 'xmlhttprequest'];
var DONE_SET = {}; DONE_TYPES.forEach(function (t) { DONE_SET[t] = 1; });
// RX3-BK1: requests the page started minus the ones that ended = what is still pending when the page is left (a page with pending requests cannot enter the engine's back/forward cache).
function noteDone(d) { var L = pageLog.get(d.tabId); if (L && !stale(d)) L.done++; }
function logFailed(d, what) {
  var L = pageLog.get(d.tabId); if (!L) return;
  if (L.failed.length < LOG_MAX) L.failed.push(d.type + ' ' + shortUrl(d.url) + ' ' + what);
  reportLater(d.tabId);
}
browser.webRequest.onErrorOccurred.addListener(lstTimed(LST.err, function (d) {
  if (qwOpen.size !== 0) qwOver(d.requestId, true);                                  // CPF2: claude.ai's log-out ended without an answer
  if (DONE_SET[d.type]) noteDone(d); // RX3-BK1: every counted request that ended, whatever the reason, is no longer pending (an aborted one or one we cancelled included)
  rvStart.delete(d.requestId);
  if (d.tabId < 0 || blockedIds.has(d.requestId)) return;
  if (d.error === 'NS_BINDING_ABORTED' || d.error === 'NS_ERROR_ABORT') return; // the page was left or stopped, or another extension said no: not a network failure
  logFailed(d, String(d.error || 'error').replace(/^NS_ERROR_/, ''));
}), { urls: ['http://*/*', 'https://*/*'] });
browser.webRequest.onCompleted.addListener(lstTimed(LST.cmp, function (d) {
  if (qwOpen.size !== 0) qwOver(d.requestId);                                        // CPF2: claude.ai's log-out has its answer, so the engine's wipe is over
  noteDone(d);
  var rvT = rvStart.get(d.requestId);                                                // RX4-M0b: cache hits and revalidations (304) of this tablet
  if (rvT !== undefined) rvStart.delete(d.requestId);
  rv.all++;
  if (d.fromCache) rv.cache++;
  if (d.statusCode === 304) { rv.c304++; if (rvT !== undefined) rv.ms304 += Math.max(0, Math.round(d.timeStamp - rvT)); }
  if (d.statusCode >= 400 && d.tabId >= 0) logFailed(d, 'HTTP ' + d.statusCode);
}), { urls: ['http://*/*', 'https://*/*'], types: DONE_TYPES });
// LAB5 (research/LAB5_EXTENSION.md row 1): ONE runtime.onMessage listener for the whole file. Firefox deserialises every message and clones `sender` once per REGISTERED listener, and a page with many frames
// sends several messages each; the 24 handlers below used to be 24 listeners. They register through onMsg() now; the single listener calls every handler (each begins with its own `m.k` test, so nothing
// changed for them) and answers with the first value that is not undefined (a Promise, true or an object), exactly what separate listeners gave when only one of them answers a message.
// A handler that throws must not silence the others (they were separate listeners before): the error is logged and the loop goes on.
var msgHandlers = [];
function onMsg(fn) { msgHandlers.push(fn); }
browser.runtime.onMessage.addListener(function (m, sender) {
  var out;
  if (sender && sender.tab && sender.tab.id >= 0 && typeof noteTab === 'function') noteTab(sender.tab.id, sender.tab.cookieStoreId);   // CPF1 F1: a tab whose page talks to us is a tab whose sub-resources must be judged
  for (var i = 0; i < msgHandlers.length; i++) {
    var r;
    try { r = msgHandlers[i](m, sender); } catch (e) { try { console.error(e); } catch (e2) { /* nothing more to do */ } r = undefined; }
    if (out === undefined && r !== undefined) out = r;
  }
  return out;
});
// PERF3c: content.js says how long typed characters waited before the page saw them (numbers only); checked here, the app adds nothing about the page
onMsg(function (m, sender) {
  if (!m || m.k !== 'typ' || !sender || !sender.tab) return undefined;
  var c = function (x, hi) { x = +x; return x >= 0 && x <= hi ? Math.floor(x) : 0; };
  if (!vhAllow('t|' + sender.tab.id + '|' + (tabTop.get(sender.tab.id) || ''), 6)) return undefined;
  send({ k: 'typ', p: tabTop.get(sender.tab.id) || '', n: c(m.n, 99999), a: c(m.a, 60000), m: c(m.m, 60000), o: c(m.o, 99999), f: m.f === 1 ? 1 : 0, ra: (+m.ra === -1 ? -1 : c(m.ra, 60000)), rm: c(m.rm, 60000), ro: c(m.ro, 99999) }, sender.tab.id).catch(function () {});
  return undefined;
});
// GL1: content.js says which of the site's element-hiding rules matched elements on the page ([selector, count, hides 1|0], at most 8): kept in the page log as short words and sent with the page report
onMsg(function (m, sender) {
  if (!m || m.k !== 'jhid' || !sender || !sender.tab || !Array.isArray(m.m)) return undefined;
  var L = pageLog.get(sender.tab.id);
  if (!L || L.hid.length >= 12) return undefined;
  for (var i = 0; i < m.m.length && i < 8 && L.hid.length < 12; i++) {
    var e = m.m[i];
    if (!Array.isArray(e) || typeof e[0] !== 'string') continue;
    var c = +e[1];
    if (!(c >= 1 && c <= 99999)) continue;
    L.hid.push(e[0].replace(/[\u0000-\u001f]/g, ' ').slice(0, 90) + ' x' + Math.floor(c) + (e[2] === 1 ? '' : ' (style)'));
  }
  reportLater(sender.tab.id);
  return undefined;
});
// content.js tells about scripts that threw and about files an element could not load (the network may have worked and the file still be unusable: wrong type, broken)
onMsg(function (m, sender) {
  if (!m || m.k !== 'jserr' || !sender || !sender.tab) return undefined;
  var L = pageLog.get(sender.tab.id);
  if (!L || L.errs.length >= 12) return undefined;
  L.errs.push(m.t === 'load' ? ('file not usable: ' + String(m.m).slice(0, 12) + ' ' + shortUrl(m.s)) : (String(m.m || '').slice(0, 140) + ' @ ' + shortUrl(m.s) + ':' + (m.l | 0)));
  reportLater(sender.tab.id);
  return undefined;
});

// ---------------------------------------------------------------- the legacy path: one question to the app per request (cached per page; used while no engine is loaded)
var verdicts = new Map();
var VERDICT_MAX = 4000;
var legacyHits = new Map();
var legacyTimer = 0;
function legacyCountLater(page, tabId) {
  var key = tabId + ' ' + page;
  legacyHits.set(key, (legacyHits.get(key) || 0) + 1);
  if (!legacyTimer) legacyTimer = setTimeout(function () {
    legacyTimer = 0;
    legacyHits.forEach(function (n, k) { var i = k.indexOf(' '); send({ k: 'cnt', p: k.slice(i + 1), n: n }, +k.slice(0, i)).catch(function () {}); });
    legacyHits.clear();
  }, 500);
}
function legacy(d, page) {
  stats.legacy++; markStats();
  var key = d.type + '|' + d.url + '|' + page;
  var hit = verdicts.get(key);
  if (hit !== undefined) {
    if (hit) { legacyCountLater(page, d.tabId); logBlocked(d); return { cancel: true }; }
    return {};
  }
  // Plain strings both ways (JSON text in, "1"/"0" out): the engine's object marshalling rejected structured replies ("Invalid event data for callback").
  var t0 = performance.now();
  return send({ k: 'req', u: d.url, t: d.type, p: page }, d.tabId).then(function (r) {
    stats.legacyUs += (performance.now() - t0) * 1000; // how long Gecko held this request waiting for the app
    var blocked = r === '1';
    if (verdicts.size >= VERDICT_MAX) verdicts.delete(verdicts.keys().next().value);
    verdicts.set(key, blocked);
    if (blocked) logBlocked(d); else if (jc === 1 && cssGen === 0) jcMiss(d, page);   // SPD2: generation 0 = the app's lists are still loading, its "0" is no judgement
    return blocked ? { cancel: true } : {};
  }, function () { jcMiss(d, page); return {}; }); // never break a page because the app could not answer
}

// ---------------------------------------------------------------- pop-up and forced-redirect guard
// guard-main.js (registered below, runs inside every page and frame) refuses windows the user did not ask for, and reports every real tap with the link it was on. The app decides about a page that sends
// its tab to another site right after such a tap (core/.../guard/JumpGuard): the decision needs the app's own touch times and happens BEFORE the navigation starts, so nothing of the page state is disturbed.
var guardState = 'page guard: starting';
var assistAsked = 0, assistSent = 0, assistFail = ''; // RX3-G3: how often a frame player was asked to start, how often the relay reached it, and why not
function assistText() { return assistAsked ? ' | assist ' + assistSent + '/' + assistAsked + (assistFail ? ' (' + assistFail + ')' : '') : ''; }
var skipAsked = 0, skipYes = 0, skipReports = 0; // RX3-Y2 / RX3-G7: how often the ad skippers (youtube.js, players.js) asked whether they may run, how often the answer was yes, how many of their reports reached the app
function skipText() { return (skipAsked || skipReports) ? ' | ad skippers: asked ' + skipAsked + ', allowed ' + skipYes + ', reports ' + skipReports : ''; }
var guardBlocked = 0;
// ANS52g: what the page-side video format policy (codec-main.js) refused, summed over all pages and frames since the extension started; shown in Diagnostics ("Video formats offered to sites")
var vcx = { reports: 0, asked: 0, size: 0, mode: 0, fps: 0, last: '' };
// ANS53a / ANS53b: what the page-side gate (gate-main.js) held back and opened, summed over all pages and frames since the extension started ("Videos start only when pressed" in Diagnostics)
// VD1: the per-PAGE lines about videos (what the gate held, what the format policy refused, what failed) are rationed per tab and page, so a page that keeps failing cannot flood the app
var vhSent = new Map();
function vhAllow(key, max) {
  var n = vhSent.get(key) || 0;
  if (n >= max) return false;
  vhSent.set(key, n + 1);
  if (vhSent.size > 200) vhSent.delete(vhSent.keys().next().value);
  return true;
}
var vgt = { reports: 0, held: 0, opened: 0, play: 0, press: 0, kestrel: 0, deferred: 0, refused: 0, inherit: 0, listed: 0 };
function vgtText() {
  if (!vgt.reports && !vgt.inherit && !vgt.listed) return '';
  return 'held back ' + vgt.held + ' (preload / autoplay of the markup), ' + vgt.deferred + ' script players kept from starting to fetch, refused ' + vgt.refused + ' plays that nobody pressed; opened by the person: ' + vgt.opened + ' (play button ' + vgt.play + ', a tap on the picture ' + vgt.press + ', Kestrel\'s controls ' + vgt.kestrel + ')' + (vgt.inherit ? '; player frames started by the person\'s tap on the page around them (a server or play button): ' + vgt.inherit : '') + (vgt.listed ? '; held videos whose file the block lists cancel (an ad that waits for its video to fail) let go: ' + vgt.listed : '');
}
// ANS52h: what the picture size cap did to the HLS master playlists the pages asked for (shown in Diagnostics: "Picture size cap")
var hls = { seen: 0, cut: 0, rungs: 0, media: 0, within: 0, notText: 0, big: 0, err: 0, last: '' };
function hlsText() {
  if (!hls.seen) return '';
  return 'playlists looked at ' + hls.seen + ', cut ' + hls.cut + ' (' + hls.rungs + ' rungs taken out' + (hls.last ? ', last ' + hls.last : '') + '), left as they were: not a master list ' + hls.media + ', nothing above the cap ' + hls.within + ', not text ' + hls.notText + ', too big ' + hls.big + ', errors ' + hls.err;
}
function vcxText() {
  if (!vcx.reports) return '';
  return 'questions ' + vcx.asked + ' (counted when something was refused), refused ' + (vcx.size + vcx.mode + vcx.fps) + ': above the decoder\'s limit ' + vcx.size + ', not H.264 ' + vcx.mode + ', above 30 fps ' + vcx.fps + '; last: ' + vcx.last;
}
function trimMap(m, max) { while (m.size > max) m.delete(m.keys().next().value); }
function guardAnswer(host, topHost) { // on: the pop-up guard applies; skip (RX3-Y2): the ad skipper may run (flag 8: the Settings row and the site's Shields switch); seek (YS1): a tap on a player's bar may move the video (flag 16: the Settings row "Tap the video bar to jump" only)
  // gt (ANS53, flag 1024: videos start only when pressed): an app that did not answer (not ready, a bridge error) leaves the gate CLOSED: the person's rule is the default (review of the gate, finding 6: that used to open everything)
  function answer(f, told) { return { on: (f & 1) !== 0, top: topHost || host, skip: (f & 8) !== 0, seek: (f & 16) !== 0, sg: (f & 32) !== 0, vb: (f & 64) !== 0, vba: (f & 128) !== 0, lab: (f & 256) !== 0, kp: (f & 512) !== 0, gt: !told || (f & 1024) !== 0, ho: told && (f & 2048) !== 0, dc: told && (f & 4096) !== 0, lm: told && (f & 8192) !== 0, cx: codecCfg }; } // vb / vba (VC1): Kestrel's own video bar (Automatic or Always / Always only; the Settings row, not a Shields feature)
  function fromFlags() { var g = cfgFlags.get(host); return answer(g || 0, g !== undefined); }   // AUD8 (A4): also when the answer failed (the last flags, else the defaults), never a rejected promise
  var w = cfgWait.get(host);                                             // AUD7 (P1-2): the page's answer is being asked again (every main_frame does it: a Shields switch may have changed): wait for it, the old flags may be stale
  if (w) return w.then(fromFlags, fromFlags);
  var f = cfgFlags.get(host);
  if (f !== undefined) return Promise.resolve(answer(f, true));
  return askCfg(host).then(fromFlags, fromFlags);
}
onMsg(function (m, sender) {
  if (!m) return undefined;
  var tabId = (sender && sender.tab) ? sender.tab.id : -1;
  if (m.k === 'nm') { // NM1: names.js (top frame) says what the page claims about WHICH video is on: numbers and two short strings, checked here, with the page's address
    if (tabId < 0 || !sender || sender.frameId !== 0) return undefined;
    var nmN = function (x, hi) { x = +x; return (x >= 1 && x <= hi) ? Math.floor(x) : 0; };
    var nmT = function (x) { return String(x === undefined || x === null ? '' : x).replace(/[\u0000-\u001f<>]/g, ' ').replace(/\s+/g, ' ').trim().slice(0, 80); };
    send({ k: 'nm', p: tabTop.get(tabId) || '', sh: nmT(m.sh), s: nmN(m.s, 199), e: nmN(m.e, 9999), et: nmT(m.et) }, tabId).catch(function () {});
    return undefined;
  }
  if (m.k === 'pt') { // LD4: pagetime.js (top frame) tells where one page load's time went: numbers and three [host, kind, ms] triples, all checked here; the app adds what only it knows and drops a private tab
    if (tabId < 0 || !sender || sender.frameId !== 0) return undefined;
    var ptN = function (x, hi) { x = +x; return (x >= 0 && x <= hi) ? Math.round(x) : -1; };
    var ptC = function (x) { x = +x; return (x >= 0 && x <= 1e5) ? Math.round(x) : 0; };
    var ptK = { js: 1, css: 1, img: 1, xhr: 1, oth: 1 }, ptSl = [], ptI, ptL = m.lm && m.lm.length === 3 ? m.lm : [0, 0, 0];
    if (m.sl && m.sl.length) for (ptI = 0; ptI < m.sl.length && ptSl.length < 3; ptI++) {
      var ptE = m.sl[ptI];
      if (ptE && typeof ptE[0] === 'string' && /^[a-z0-9.-]{1,60}$/.test(ptE[0]) && ptK[ptE[1]] === 1) ptSl.push([ptE[0], ptE[1], ptN(ptE[2], 6e5)]);
    }
    send({ k: 'pt', p: tabTop.get(tabId) || '', nt: ptC(m.nt) % 4, dns: ptN(m.dns, 6e5), con: ptN(m.con, 6e5), tls: ptN(m.tls, 6e5), fb: ptN(m.fb, 6e5), ttfb: ptN(m.ttfb, 6e5),
      dcl: ptN(m.dcl, 6e5), load: ptN(m.load, 6e5), fcp: ptN(m.fcp, 6e5), lcp: ptN(m.lcp, 6e5), rn: ptC(m.rn), rc: ptC(m.rc), kb: ptC(m.kb), r1: ptC(m.r1), r3: ptC(m.r3), rsum: ptN(m.rsum, 1e7),
      h2: ptC(m.h2), h1: ptC(m.h1), h3: ptC(m.h3), js: ptC(m.js), jm: ptC(m.jm), css: ptC(m.css), img: ptC(m.img), xhr: ptC(m.xhr), oth: ptC(m.oth),
      lm: [ptN(ptL[0], 6e5), ptN(ptL[1], 6e6), ptC(ptL[2])], nodes: ptC(m.nodes), scr: ptC(m.scr), fr: ptC(m.fr), hid: m.hid === 1 ? 1 : 0, pt: m.pt === 1 ? 1 : 0, rd: ptC(m.rd) % 20, at: ptN(m.at, 6e5), sl: ptSl,
      fm: (m.fm && m.fm.length === 4) ? [ptC(m.fm[0]), ptC(m.fm[1]), ptC(m.fm[2]), ptN(m.fm[3], 6e5)] : null, ch: (+m.ch === 1 || +m.ch === 2) ? +m.ch : 0, chs: ptN(m.chs, 6e5), lk: (+m.lk === 0 || +m.lk === 1) ? +m.lk : -1 }, tabId).catch(function () {});
    return undefined;
  }
  if (m.k === 'fc') { // PERF10c: pagetime.js (top frame) says what the page received when a file input changed: a few numbers and fixed words, all checked here, never a name
    if (tabId < 0 || !sender || sender.frameId !== 0) return undefined;
    var fcN = function (x, hi) { x = +x; return (x >= 0 && x <= hi) ? Math.round(x) : -1; };
    var fcMg = { png: 1, jpeg: 1, gif: 1, webp: 1, avif: 1, heic: 1, bmp: 1, pdf: 1, other: 1, none: 1 };
    var fcA = [], fcI;
    if (m.a && m.a.length) for (fcI = 0; fcI < m.a.length && fcA.length < 3; fcI++) {
      var fcE = m.a[fcI];
      if (!fcE || typeof fcE !== 'object') continue;
      var fcT = String(fcE.t === undefined || fcE.t === null ? '' : fcE.t).toLowerCase();
      fcA.push({ t: /^[a-z0-9]+\/[a-z0-9.+-]{1,40}$/.test(fcT) ? fcT : (fcT === '' ? 'none' : 'odd'), kb: fcN(fcE.kb, 1e7), mg: fcMg[fcE.mg] === 1 ? fcE.mg : 'other',
        dec: fcN(fcE.dec, 3), w: fcN(fcE.w, 1e5), h: fcN(fcE.h, 1e5), px: fcN(fcE.px, 4), enc: fcN(fcE.enc, 4), ek: fcN(fcE.ek, 1e7), ms: fcN(fcE.ms, 6e5) });
    }
    send({ k: 'fc', p: tabTop.get(tabId) || '', n: fcN(m.n, 9999), a: fcA }, tabId).catch(function () {});   // (a: [] = the beacon: a file arrived, the test has not finished yet)
    return undefined;
  }
  if (m.k === 'ptap') { // VP2: a trusted click in the top page (content.js sends it from the top frame only)
    if (tabId >= 0 && sender && sender.frameId === 0) { personTap.set(tabId, Date.now()); if (personTap.size > 60) personTap.delete(personTap.keys().next().value); }
    return undefined;
  }
  if (m.k === 'guard') {
    var top = tabId >= 0 ? tabTop.get(tabId) : null;
    var gh = (top && pageHost(top)) || m.h;
    var pp = tabId >= 0 && sender && personFrame(tabId, sender.frameId);   // VP2: this frame was started by the person's tap on the page around it
    function withPP(r) { return (pp && r && typeof r === 'object') ? Object.assign({}, r, { pp: true }) : r; }
    if (m.s !== 1) return guardAnswer(gh, (top && pageHost(top)) || '').then(withPP);
    return guardAnswer(gh, (top && pageHost(top)) || '').then(function (r) { skipAsked++; if (r && r.skip === true) skipYes++; markStats(); return withPP(r); });
  }
  if (m.k === 'vgt') { // ANS53a / ANS53b: what the page-side gate did (seven numbers: held, opened, by play(), by a tap on the picture, by Kestrel's controls, sources held, plays refused; content.js checked them)
    var gn = Array.isArray(m.n) ? m.n : [], gv = function (i) { var x = +gn[i]; return x >= 0 && x <= 1000000 ? Math.floor(x) : 0; };
    vgt.reports++; vgt.held += gv(0); vgt.opened += gv(1); vgt.play += gv(2); vgt.press += gv(3); vgt.kestrel += gv(4); vgt.deferred += gv(5); vgt.refused += gv(6);
    markStats();
    // VD1: the same numbers WITH the page (the sums above cannot say which site was held back): only when the gate held or refused something, at most six per tab and page
    if (tabId >= 0 && gv(0) + gv(5) + gv(6) > 0 && vhAllow('g|' + tabId + '|' + (tabTop.get(tabId) || ''), 6))
      send({ k: 'vgh', p: tabTop.get(tabId) || '', n: [gv(0), gv(1), gv(2), gv(3), gv(4), gv(5), gv(6)], f: (sender && sender.frameId === 0) ? 1 : 0 }, tabId).catch(function () {});
    return undefined;
  }
  if (m.k === 'vcx') { // ANS52g: what the page-side video format policy refused (numbers and one short word; content.js checked them), summed over all pages and frames
    var vn = function (x) { x = +x; return x >= 0 && x <= 1000000000 ? Math.floor(x) : 0; };
    vcx.reports++; vcx.asked += vn(m.a); vcx.size += vn(m.s); vcx.mode += vn(m.m); vcx.fps += vn(m.f);
    vcx.last = String(m.w || '').replace(/[^a-z0-9 x@.]/g, '').slice(0, 30);
    markStats();
    // VD1: the same answers WITH the page, when something was refused (at most six per tab and page)
    if (tabId >= 0 && vn(m.s) + vn(m.m) + vn(m.f) > 0 && vhAllow('c|' + tabId + '|' + (tabTop.get(tabId) || ''), 6))
      send({ k: 'vch', p: tabTop.get(tabId) || '', a: vn(m.a), s: vn(m.s), m: vn(m.m), f: vn(m.f), w: vcx.last }, tabId).catch(function () {});
    return undefined;
  }
  if (m.k === 'verr') { // VD1: videoprobe.js says a media element failed: a code, the element's two states and where its file comes from (a kind of source, never an address); checked here, the app adds the site
    if (tabId < 0) return undefined;
    var veC = function (x, hi) { x = +x; return x >= 0 && x <= hi ? Math.floor(x) : 0; };
    var veS = { none: 1, blob: 1, hls: 1, dash: 1, http: 1 };
    if (!vhAllow('e|' + tabId + '|' + (tabTop.get(tabId) || ''), 8)) return undefined;
    send({ k: 'verr', p: tabTop.get(tabId) || '', c: (+m.c === 99 ? 99 : +m.c === 98 ? 98 : veC(m.c, 9)), ns: veC(m.ns, 3), rs: veC(m.rs, 4), s: veS[m.s] === 1 ? m.s : 'none', f: m.f === 1 ? 1 : 0, e: m.e === 'a' ? 'a' : 'v', pa: m.pa === 1 ? 1 : 0, b: veC(m.b, 9), x: (+m.c === 98 ? String(m.x || '').replace(/[^\x20-\x7e]/g, '').slice(0, 160) : '') }, tabId).catch(function () {});   // c 98 = calm.js turned a stuck loading circle of a paused video into a play mark (x = what it found: element, size, parent clip); c 99 = stuck loading with no error event (videoprobe.js)
    return undefined;
  }
  if (m.k === 'dom') { // a media address found in the page itself (content.js): handed to the app like a sniffed one, marked so the app can drop ad networks
    var fid = sender ? sender.frameId : 0;
    var mp = docOf(m.p);                                                      // the document the script runs in (the player's page for a frame)
    if (fid === 0 && tabId >= 0 && mp && !tabTop.has(tabId)) tabTop.set(tabId, mp); // the top frame's own address is the page (see learnTop)
    var dp = (tabId >= 0 && tabTop.get(tabId)) || (fid > 0 ? '' : mp);        // the page the tab is on; a frame never names the page by ITS address (the app then takes the tab in front)
    if (fid > 0) noteFrame(tabId, fid, undefined, mp);
    var dmsg = { k: 'media', u: String(m.u || ''), c: '', l: -1, p: dp, f: mp !== docOf(dp) ? mp : '', s: 'dom' };
    if (typeof m.lb === 'string' && m.lb) dmsg.lb = m.lb.slice(0, 24);          // RVW1 F11: the quality label the <source> carried
    send(dmsg, tabId).catch(function () {});
    return undefined;
  }
  if (m.k === 'bye') {                                                        // RVW2 F13: a frame that offered media is being unloaded (its element was removed, or it navigates itself)
    if (tabId >= 0 && sender && sender.frameId > 0) frameGone(tabId, sender.frameId);
    return undefined;
  }
  if (m.k === 'pop') {
    var d = String(m.d || ''), c = d.indexOf('|'), kind = c > 0 ? d.slice(0, c) : d, url = c > 0 ? d.slice(c + 1) : '';
    var page = (tabId >= 0 && tabTop.get(tabId)) || m.p || '';
    if (kind === 'tap' || kind === 'vmenu') { send({ k: 'pop', d: d, p: page }, tabId).catch(function () {}); return undefined; } // every real tap (the app judges a jump that follows) and a long press on a video (the app shows its menu): neither is a block
    guardBlocked++;
    send({ k: 'pop', d: d, p: page }, tabId).catch(function () {});
    markStats();
  }
  return undefined;
});
// RX3-G1: guard-main.js is DECLARED in manifest.json (content_scripts, world MAIN, document_start, every frame, about:blank frames too), not registered here at run time. A script registered from this page exists only
// after this page has started and its promise resolved, so a document that began before that (the first page after a cold start, opened from a link) had no pop-up guard. Proven on the emulator
// 2026-11-14 (research/GUARD_FIRST_PAGE.md): with ONLY the manifest copy, the page-world marker is there at the page's first script, and an about:blank frame made by the page has it too.
guardState = 'page guard: declared in the manifest (page world, every frame, from the first script)';

// ---------------------------------------------------------------- scriptlets (AW1b)
// scriptlets-main.js (registered here, runs inside every page and frame like the guard) holds our own implementations of the list's scriptlets. The calls the lists have for a site reach it two ways:
//  1. EARLY (below): the moment a document of that site starts to load, its calls are registered as a tiny page-world script that runs BEFORE the page's own scripts (a page that checks for a blocker while
//     it parses, sets a flag in its first inline script or inserts a bait script is only caught this way);
//  2. LATE (content.js): the calls ride in the CSS answer and are handed over once it arrives - the fallback when the race above was lost.
// The library runs each call once, so both together never run a call twice, and it tells us how many ran (and whether that was before the page's first script). Only counted here, for Diagnostics.
var slState = 'scriptlets: starting', slPages = 0, slCalls = 0, slBad = 0, slEarlyPages = 0;
var slEarlySet = 0, slEarlyAsks = 0, slEarlyFail = '';
var slFailed = false;      // the library itself could not be registered: nothing below is worth doing
onMsg(function (m, sender) {
  if (!m || m.k !== 'sl' || !sender || !sender.tab) return undefined;
  var p = String(m.r || '').split(':'); // "<calls run>:<calls that threw>:<1 = before the page's first script>" (only what is new since the last report of that document)
  slCalls += parseInt(p[0], 10) || 0; slBad += parseInt(p[1], 10) || 0;
  if (m.f) { slPages++; if (p[2] === '1') slEarlyPages++; } // the first report of a document counts the page
  markStats();
  return undefined;
});
// RX3-G1: the library is DECLARED in manifest.json like the guard (page world, document_start, every frame): it is there before this page has run a line, and the per-host scripts registered below always
// run after it (scripts declared in the manifest come first). slLib stays null: nothing to wait for.
var slLib = null;
slState = 'scriptlets: declared in the manifest (page world, every frame)';

// Early delivery. A host's script is a one-liner in the page world that hands the calls to the library with the same DOM event content.js uses. It is registered for the exact host (every frame of it, and the
// about:blank / srcdoc frames it creates), kept for the most recent SL_MAX hosts and dropped when the lists change.
//  - A host seen for the first time does NOT hold its request up: the answer (one local message and one registration) beats the document's first bytes over a hotspot (DNS, TCP and TLS come first), and when
//    it does not the late hand-off still runs the calls a moment later.
//  - A host that already has a script waits (at most SL_WAIT_MS) for the app's answer before its next document starts: a Shields switch or the Settings switch may have changed, and a reload after a switch
//    must be clean. The wait is one local message, only for hosts that have calls.
var slReg = new Map();     // host -> { reg, payload }, least recently used first
var slWait = new Map();    // host -> promise of the question and the registration in flight
var slNone = new Map();    // host -> when the app last said "nothing to run here" (asked again after SL_TTL, or when the lists change)
var SL_MAX = 40, SL_TTL = 60000, SL_WAIT_MS = 250;
function slCode(payload) {
  return '(function(){try{document.dispatchEvent(new CustomEvent("__kst_sl_v1",{detail:' + JSON.stringify(payload) + '}))}catch(e){}})()';
}
function slDrop(entry) { try { entry.reg.unregister().then(noop, noop); } catch (e) { /* already gone */ } }
function slReset() { // the lists changed (or the app restarted its engine): every remembered answer is stale
  slNone.clear();
  slReg.forEach(slDrop);
  slReg.clear();
}
function slRemember(host) { // "no calls here" is remembered for a while; the map stays small
  slNone.delete(host);
  if (slNone.size >= 300) slNone.delete(slNone.keys().next().value);
  slNone.set(host, Date.now());
}
function slSet(host, payload, gen) {
  var cur = slReg.get(host);
  if (!payload) {
    if (gen > 0) slRemember(host);
    if (!cur) return Promise.resolve();
    slReg.delete(host);
    slDrop(cur);
    return Promise.resolve();
  }
  slNone.delete(host);
  if (cur && cur.payload === payload) { cur.at = Date.now(); return Promise.resolve(); }
  return (slLib || Promise.resolve(true)).then(function (ok) {
    if (ok === false) return undefined;
    return browser.contentScripts.register({
      // explicit schemes: Firefox refuses the '*' scheme here ("Permission denied to register a content script") although http://*/* and https://*/* are granted
      matches: ['http://' + host + '/*', 'https://' + host + '/*'], js: [{ code: slCode(payload) }], runAt: 'document_start', allFrames: true, matchAboutBlank: true, matchOriginAsFallback: true, world: 'MAIN',
    }).then(function (reg) {
      slEarlySet++;
      var old = slReg.get(host);
      slReg.delete(host);
      slReg.set(host, { reg: reg, payload: payload, at: Date.now() });
      if (old) slDrop(old);
      while (slReg.size > SL_MAX) { var k = slReg.keys().next().value; var e = slReg.get(k); slReg.delete(k); if (e) slDrop(e); }
    });
  }).catch(function (e) { slEarlyFail = String((e && e.message) || e).slice(0, 80); slRemember(host); }); // a host the browser refuses as a match pattern is not asked about again for a while
}
function slAsk(host) {
  var w = slWait.get(host);
  if (w) return w;
  slEarlyAsks++;
  var done = function () { slWait.delete(host); };
  var q;
  try { q = send({ k: 'sc', h: host }); } catch (e) { q = Promise.reject(e); } // never let a failing message reach the request that triggered it
  w = q.then(function (r) {
    var s = (typeof r === 'string') ? r : '', c = s.indexOf(':');
    var gen = c > 0 ? (parseInt(s.slice(0, c), 10) || 0) : 0;
    if (gen > 0) noteGeneration(gen);
    return slSet(host, gen > 0 ? s.slice(c + 1) : '', gen); // generation 0 = the app's lists are still loading: no calls yet and nothing remembered
  }, function () { return slSet(host, '', 0); }).then(done, done);
  slWait.set(host, w);
  return w;
}
/** Called when a document of [host] is about to be requested. Returns a promise the request must wait for, or null. A frame trusts an answer younger than SL_TTL (a switch on the page itself reloads the MAIN frame, which always asks). */
function slBefore(host, frame) {
  if (slFailed) return null;
  var cur = slReg.get(host);
  if (cur) {
    slReg.delete(host); slReg.set(host, cur); // most recently used
    if (frame && Date.now() - cur.at < SL_TTL) return null;
    var w0 = performance.now();                                                      // RX4-M0c: how long this navigation waited for the app's answer (the ceiling is SL_WAIT_MS)
    return Promise.race([slAsk(host), later(SL_WAIT_MS)]).then(function (r) {
      var ms = Math.round(performance.now() - w0);
      rv.wn++; rv.ws += ms; if (ms > rv.wx) rv.wx = ms; if (ms >= SL_WAIT_MS - 5) rv.wc++;
      markStats();
      return r;
    });
  }
  var t = slNone.get(host);
  if (t !== undefined && Date.now() - t < SL_TTL) return null;
  slAsk(host); // not awaited
  return null;
}
/** A frame's own site: after the network decision (a cancelled frame never loads, so it gets nothing). */
function slFrame(d, r) {
  if (slFailed) return r;
  var fh = pageHost(d.url);
  if (!fh) return r;
  var after = function (v) { if (v && v.cancel) return v; var w = slBefore(fh, true); return w ? w.then(function () { return v; }) : v; };
  return (r && typeof r.then === 'function') ? r.then(after) : after(r);
}

// ---------------------------------------------------------------- the request listener
var hostOfPage = new Map(); // page URL -> host (every request of a page names the same page)
function pageHost(url) {
  var h = hostOfPage.get(url);
  if (h === undefined) {
    h = E.hostOf(url);
    if (hostOfPage.size >= 200) hostOfPage.delete(hostOfPage.keys().next().value);
    hostOfPage.set(url, h);
  }
  return h;
}
function topPage(d) {
  if (d.frameAncestors && d.frameAncestors.length) return d.frameAncestors[d.frameAncestors.length - 1].url;
  return d.documentUrl || d.originUrl || '';
}
// ---------------------------------------------------------------- embeds wait for a tap (EX-10)
// Video and social players inside a page are the heaviest things left once ads and trackers are gone: their scripts run on the single content-process main thread whether or not the page is ever
// played. A THIRD-PARTY frame of a listed player is answered with a tap-to-load box (embed.html); the tap lets that address through once for that tab. Per site and globally switchable in the app
// (flag bit 2 of the page configuration).
var EMBED_RULES = [ // [host suffix, a path part that must appear]; kestrel-embed-test.invalid never resolves: the emulator proof of this feature
  ['youtube.com', '/embed/'], ['youtube-nocookie.com', '/embed/'], ['player.vimeo.com', '/video/'], ['dailymotion.com', '/embed/'], ['dailymotion.com', '/player'],
  ['facebook.com', '/plugins/'], ['instagram.com', '/embed'], ['tiktok.com', '/embed'], ['open.spotify.com', '/embed'], ['w.soundcloud.com', '/player'],
  ['disqus.com', '/embed/'], ['google.com', '/maps/embed'], ['kestrel-embed-test.invalid', '/embed/']
];
var embedAllowed = new Map(); // "<tab>|<address>" -> until when the owner's tap lets it through
var EMBED_ALLOW_MS = 30000;
function embedListed(rh, url) {
  var s = url.indexOf('://'); if (s < 0) return false;
  var p = url.indexOf('/', s + 3), q = url.indexOf('?', s + 3);
  var path = p < 0 ? '/' : url.slice(p, (q >= 0 && q < p) ? q : (q > p ? q : url.length));
  for (var i = 0; i < EMBED_RULES.length; i++) {
    var r = EMBED_RULES[i];
    if ((rh === r[0] || (rh.length > r[0].length && rh.slice(-r[0].length - 1) === '.' + r[0])) && path.indexOf(r[1]) >= 0) return true;
  }
  return false;
}
function roughSite(h) { // before the engine (and its public-suffix list) is loaded: the last two labels, three for "co.uk" shapes
  var p = h.split('.'), n = p.length;
  if (n <= 2) return h;
  return (p[n - 1].length === 2 && p[n - 2].length <= 3) ? p.slice(-3).join('.') : p.slice(-2).join('.');
}
function sameSiteEnough(a, b) { // the page and its frame: the engine's public-suffix logic once it is loaded, else the rough guess above
  if (engine !== null) { try { return engine.isSameSite(a, b); } catch (e) { /* fall through */ } }
  return roughSite(a) === roughSite(b);
}
function embedGate(d, page, host) {
  if (d.type !== 'sub_frame' || (cfgFlags.get(host) & 2) === 0) return null;
  var url = d.url, rh = E.hostOf(url);
  if (!rh || !embedListed(rh, url) || sameSiteEnough(host, rh)) return null; // a frame of the page's own site is its own player page, not an embed
  var key = d.tabId + '|' + url.replace(/#.*$/, '');
  var until = embedAllowed.get(key);
  if (until !== undefined && until > Date.now()) return null; // the owner tapped it a moment ago
  countBlock(page, 3, d.incognito, d.tabId);
  return { redirectUrl: browser.runtime.getURL('embed.html') + '#' + encodeURIComponent(url) };
}
onMsg(function (m, sender) {
  if (!m || m.k !== 'embed-allow') return undefined;
  var u = String(m.u || '');
  // only OUR placeholder page may ask, and only for a web address
  if (!/^https?:\/\//i.test(u) || !sender || !sender.url || sender.url.indexOf(browser.runtime.getURL('embed.html')) !== 0) return undefined;
  embedAllowed.set((sender.tab ? sender.tab.id : -1) + '|' + u.replace(/#.*$/, ''), Date.now() + EMBED_ALLOW_MS);
  trimMap(embedAllowed, 100);
  return Promise.resolve(true);
});

// AW1c: the verdict word carries the number of a stand-in resource (bits 8-12, redirects.js); the app lets the extension use them while the Settings switch "Fix ad and anti-adblock scripts" and Shields
// are on for the page (flag 4 of the page configuration). A stand-in that does not suit the kind of request (a script for a picture) is not used: the request is cancelled as before.
var standIns = 0;
function standIn(v, d, host) {
  var id = (v >>> 8) & 31;
  if (id === 0 || ((cfgFlags.get(host) || 0) & 4) === 0 || typeof KestrelRedirects === 'undefined') return null;
  try {
    var u = KestrelRedirects.urlFor(id, d.type);
    if (u === null) return null;
    standIns++; markStats();
    return { redirectUrl: u };
  } catch (e) { return null; }
}

function decide(d, page, host, mode) {
  var gate = embedGate(d, page, host);
  if (gate !== null) return gate;
  if (mode === MODE_OFF) return {};
  if (mode === MODE_ON && engine !== null && !engineOff) {
    try {
      var t0 = performance.now();
      var v = engine.check(d.url, host, E.typeMask(d.type));
      var us = (performance.now() - t0) * 1000;
      stats.checks++; stats.us += us; if (us > stats.maxUs) stats.maxUs = us; if (us > 2000) stats.slow++;
      stats.hist[us < 50 ? 0 : us < 100 ? 1 : us < 250 ? 2 : us < 500 ? 3 : us < 1000 ? 4 : us < 2000 ? 5 : 6]++;   // AUD9 A2: how the check times spread (under 50 / 100 / 250 / 500 / 1000 / 2000 us, and over), for the cache decision
      markStats();
      if ((v & 1) !== 0) {
        countBlock(page, (v >>> 2) & 3, d.incognito, d.tabId); logBlocked(d);
        var stand = standIn(v, d, host); // AW1c: a rule that names a harmless stand-in (an empty script, a 1x1 picture ...) gets it answered instead of a bare cancel, so players and pages that wait for the file go on
        return stand !== null ? stand : { cancel: true };
      }
      return {};
    } catch (e) {
      stats.errors++; stats.last = 'check failed: ' + (e && e.message); markStats();
      if (stats.errors >= 20) { engineOff = true; reportStats(true); }
      jcMiss(d, page);
      return {}; // fail open and loud
    }
  }
  return legacy(d, page);
}

function onRequest(d) {
  if (DONE_SET[d.type]) {                                                            // RX4-M0b: when this request started (a 304 is timed from here to its end); ND2: only the requests whose end is reported are timed
    if (rvStart.size > 600) rvStart.clear();
    rvStart.set(d.requestId, d.timeStamp);
  }
  if (d.type === 'sub_frame') frameNavigates(d);
  if (d.type === 'main_frame') {
    rv.pages++;
    if (d.method && d.method !== 'GET') send({ k: 'form', p: String(d.url).slice(0, 2048) }, d.tabId).catch(function () {});   // LV1: the page that comes is the answer to a form: the app never stops it behind the Home screen (loading it again would send the form again)
    tabNavigates(d.tabId);   // CPF1 F1: the tab's next page is judged until the app says its site is Shields-off
    var left = pageLog.get(d.tabId);
    if (left && left.page && left.reqsT - left.done > 0) send({ k: 'pend', p: left.page, n: left.reqsT - left.done }, d.tabId).catch(function () {}); // RX3-BK1: the page that is being left still had requests open
    navId.set(d.tabId, Number(d.requestId) || 0); trimMap(navId, 80); frameParent.delete(d.tabId); mediaFrames.delete(d.tabId); frameDoc.delete(d.tabId); personTap.delete(d.tabId); personFrames.delete(d.tabId);
    sniffed.delete(d.tabId); sniffed.delete(-1); jsonSeen.delete(d.tabId); maybeCount.delete(d.tabId); tabTop.delete(d.tabId); tabTop.set(d.tabId, d.url); if (tabTop.size > 60) tabTop.delete(tabTop.keys().next().value); // a new page in this tab: what it loads is news again (delete first: Map keeps the old position of a key, and the OLDEST position is what is dropped)
    verdicts.clear(); // legacy verdicts are only worth keeping while ONE page loads
    if (!d.incognito) { newLog(d.tabId, d.url); reportLater(d.tabId); } // the page report starts here (4 s after the last news it goes to the app). AUD8 (A1): never for a private tab (the app's own check only knows the host)
    else { pageLog.delete(d.tabId); var rtI = reportTimers.get(d.tabId); if (rtI !== undefined) { clearTimeout(rtI); reportTimers.delete(d.tabId); } }
    var h = pageHost(d.url);
    if (h) { cfgMode.delete(h); cfgAt.delete(h); cssCache.delete('t|' + h); cssCache.delete('f|' + h); procCache.delete(h); freshHost(h); askCfg(h); } // a Shields switch may have changed: ask again. Not awaited - the answer beats the document's first bytes over a hotspot
    var sw = h ? slBefore(h) : null; // AW1b+: the site's scriptlet calls are registered before its document starts (a site that already has them waits for the app's answer, see slBefore)
    return sw ? sw.then(function () { return {}; }) : {};
  }
  var page = topPage(d);
  if (!page) return {};
  var L0 = pageLog.get(d.tabId);
  if (!L0 && d.tabId >= 0 && !d.incognito) { newLog(d.tabId, page); reportLater(d.tabId); L0 = pageLog.get(d.tabId); } // a page that began before this script was ready (a cold start with a link) is reported too
  if (L0) { L0.reqs++; if (DONE_SET[d.type]) L0.reqsT++; }       // ND2: `reqsT` = the started requests whose end is reported (DONE_TYPES): pending = reqsT - done
  var host = pageHost(page);
  if (!host) return {};
  var mode = cfgMode.get(host);
  if (mode === undefined) return askCfg(host).then(function (m) { return jcFrame(d, host, m, decide(d, page, host, m)); }); // asked once per page, before its first sub-resource is judged
  if (Date.now() - cfgAt.get(host) > CFG_TTL) askCfg(host); // refresh in the background; this request still uses the answer we have
  return jcFrame(d, host, mode, decide(d, page, host, mode));
}
var onReq = lstTimed(LST.req, function (d) {
  if (d.tabId !== undefined) noteTab(d.tabId);
  var r = onRequest(d);
  return d.type === 'sub_frame' ? slFrame(d, r) : r; // AW1b+: a frame's own site gets its scriptlet calls registered before the frame's document starts
});

// ---------------------------------------------------------------- CPF1 F1: a tab whose page has Shields OFF pays nothing for its sub-resources
// Owner 2026-12-13: "Claude.ai website frequently stopped responding ... At times the entire browser stopped responding" (research/CPF1_CLAUDE_PROTON_FREEZE.md). claude.ai runs with Shields off and still
// sent every one of its 455-1501 module requests through this blocking listener: a dispatch on the parent's ONE main thread that every other tab's requests queue behind. Firefox's own code (WebRequest.sys.mjs
// runChannelListener, GeckoView 162) compares a listener's tabId FIRST and skips a listener of another tab before it builds, serialises or suspends anything. So:
//  * frames (main_frame, sub_frame) of EVERY tab always pass FRAME_FILTER: a tab's next page is judged before its first sub-resource, the embed gate and the frames' scriptlets keep working;
//  * while no tab shows a Shields-off site, ONE listener takes every sub-resource of every tab (as before);
//  * while one does, every OTHER known tab gets its own listener, requests of no tab (-1: service workers, background fetches) get one, and the Shields-off tab gets none. A tab is known from any of its
//    requests seen before (so every tab that loaded anything is known before the first split) and from its frames; a tab is put back to its listener the moment its next page starts, before the app answers.
// SUB_TYPES is the engine's own ResourceType list (web_request.json of the pinned GeckoView) without the two frame types: tools/check-gecko-prefs.sh fails CI if the engine gains a type that is not here.
var REQ_URLS = ['http://*/*', 'https://*/*', 'ws://*/*', 'wss://*/*'];
var SUB_TYPES = ['stylesheet', 'script', 'image', 'object', 'xmlhttprequest', 'xslt', 'ping', 'beacon', 'xml_dtd', 'font', 'media', 'websocket', 'csp_report', 'imageset', 'web_manifest', 'speculative', 'json', 'other'];
var FRAME_FILTER = { urls: REQ_URLS, types: ['main_frame', 'sub_frame'] };
var knownTabs = new Map();   // tabId -> true, oldest first (capped)
var offTabs = new Map();     // tabId -> the Shields-off host its page is on
var tabLst = new Map();      // tabId -> its own listener while the sub-resources are split by tab (-1 = requests of no tab)
var allLst = null;           // the one listener for every tab's sub-resources while no tab is Shields-off
var KNOWN_MAX = 60;
var split = { on: 0, off: 0, adds: 0, removes: 0, err: '' };   // for the extension's own numbers (shields ext-state): how often the split began / ended and listeners came and went
function subFilter(tabId) { var f = { urls: REQ_URLS, types: SUB_TYPES }; if (tabId !== undefined) f.tabId = tabId; return f; }
function lstAdd(tabId) {
  if (tabLst.has(tabId)) return;
  var f = function (d) { return onReq(d); };   // a listener of its own: the same function cannot be registered twice
  try { browser.webRequest.onBeforeRequest.addListener(f, subFilter(tabId), ['blocking']); tabLst.set(tabId, f); split.adds++; } catch (e) { split.err = String((e && e.message) || e).slice(0, 60); }
}
function lstDrop(tabId) {
  var f = tabLst.get(tabId);
  if (!f) return;
  tabLst.delete(tabId);
  try { browser.webRequest.onBeforeRequest.removeListener(f); split.removes++; } catch (e) { split.err = String((e && e.message) || e).slice(0, 60); }
}
function noteTab(tabId, store) {
  if (store !== undefined && store.length === 30 && tabId >= 0 && !tabAcc.has(tabId) && accOf(store)) { tabAcc.set(tabId, accOf(store)); trimMap(tabAcc, 200); }   // ACC1: a tab keeps its cookie store for as long as it lives
  if (!(tabId >= 0) || knownTabs.has(tabId)) return;
  knownTabs.set(tabId, true);
  if (knownTabs.size > KNOWN_MAX) { var old = knownTabs.keys().next().value; knownTabs.delete(old); offTabs.delete(old); if (allLst === null) lstDrop(old); }
  if (allLst === null && !offTabs.has(tabId)) lstAdd(tabId);   // a tab first seen while the split is on gets its listener at once (its frame request is being judged right now)
}
// The plan: split by tab while any tab is Shields-off, one listener otherwise. Additions come BEFORE removals at every change, so no request of a tab that needs judging is ever without a listener.
function planTabs() {
  if (offTabs.size > 0) {
    if (allLst !== null) split.on++;
    knownTabs.forEach(function (v, id) { if (!offTabs.has(id)) lstAdd(id); });
    lstAdd(-1);
    offTabs.forEach(function (h, id) { lstDrop(id); });
    if (allLst !== null) { var a = allLst; allLst = null; try { browser.webRequest.onBeforeRequest.removeListener(a); split.removes++; } catch (e) { split.err = String((e && e.message) || e).slice(0, 60); } }
  } else if (allLst === null) {
    var f = function (d) { return onReq(d); };
    try { browser.webRequest.onBeforeRequest.addListener(f, subFilter(), ['blocking']); allLst = f; split.adds++; split.off++; } catch (e) { split.err = String((e && e.message) || e).slice(0, 60); return; }
    var ids = []; tabLst.forEach(function (f, id) { ids.push(id); }); ids.forEach(lstDrop);
  }
}
// A tab's next page starts (its main_frame request): until the app says otherwise its sub-resources are judged again.
function tabNavigates(tabId) {
  if (!(tabId >= 0)) return;
  knownTabs.delete(tabId);   // a Map keeps an old key's place: take it out and put it back so the tabs in use stay the newest and the cap evicts the idle ones
  noteTab(tabId);
  if (offTabs.delete(tabId)) { if (allLst === null) lstAdd(tabId); planTabs(); }
}
// The app answered for [host]: every tab whose page is on it follows the answer (MODE_OFF = Shields off for the site; ON and LEGACY = judged). A provisional answer (generation 0: the app's lists, and so its
// site allow-list, are still loading) never takes a tab's listener away.
function hostMode(host, mode, gen) {
  var changed = false, off = mode === MODE_OFF && gen > 0;
  tabTop.forEach(function (url, id) {
    if (!(id >= 0) || pageHost(url) !== host) return;
    if (off) { if (!offTabs.has(id)) { offTabs.set(id, host); noteTab(id); changed = true; } }
    else if (offTabs.delete(id)) { if (allLst === null) lstAdd(id); changed = true; }
  });
  if (changed) planTabs();
  offRefresh();
}
// A Shields-off tab sends us no sub-resource any more, so nothing would ask the app again about its site: while any tab is Shields-off, its site is asked again every CFG_TTL (one local message per site and
// minute), so a Shields switch changed in Settings still reaches the open tab within a minute, as before.
var offTimer = 0;
function offRefresh() {
  if (offTimer || offTabs.size === 0) return;
  offTimer = setTimeout(function () {
    offTimer = 0;
    var hosts = {};
    offTabs.forEach(function (h) { hosts[h] = 1; });
    Object.keys(hosts).forEach(function (h) { askCfg(h); });
    offRefresh();
  }, CFG_TTL);
}
function splitLine() { return 'off tabs skipped (CPF1): ' + (allLst !== null ? 'none now' : offTabs.size + ' now, ' + tabLst.size + ' tab listeners') + ', split ' + split.on + 'x' + (split.err ? ', error ' + split.err : ''); }
// ---------------------------------------------------------------- SPD2: the engine's memory cache for scripts ("Keep scripts in memory", Settings > Network lab; OFF by default)
// Owner 2026-12-22: "Research and verify your claims, and if they are worth building, build them into a new release now ... The goal of this browser is speed first." (research/SPD2_SPEED_CLAIMS_2026-12-22.md).
// With dom.script_loader.experimental.navigation_cache on, a script that a page process has compiled is run again from memory by the next https page of the same site. Such a script never becomes a request, so no
// listener sees it: a script that ran while nobody judged it (Shields off for the site, no answer from the app, lists still loading, older lists) would run again on a judged page. The emulator lab showed exactly that:
// an ad script of the lists still ran after Shields went up again. The engine empties that memory when an extension says that its answers changed (webRequest.handlerBehaviorChanged). So:
//  * a document whose scripts are not judged is remembered as "<its host>|<the last two labels of the page's host>" (the engine keys a remembered script by the document's origin inside the site of the page around it;
//    two labels are never narrower than that site, so nothing is missed, at worst the memory is emptied once too often);
//  * when a page or a frame with the same name IS judged, the memory is emptied, and so it is by new lists; a frame waits for it at its request, a page when its answer is here (by then the app's word about the site has
//    nearly always arrived, so the page start is not held up);
//  * after every emptying the next page whose answer arrives empties it once more: a file that was on its way while nobody judged it may have landed in between (the page that was left lives until the new one starts).
// A page alone cannot trigger it at will (it takes a change of the person's switch or of the lists), and only the person's own tabs are remembered here, in memory, never written and never sent.
// Known and left: a page that the site's own service worker answers has no "answer arrived" event, so its first load right after Shields went up may still run what was in memory; the load after it cannot.
// While the app does not say that the engine of THIS process started with the cache (8th field of a page answer) none of this runs: `jc` stays 0.
var jc = 0;
var jcTaint = new Map();   // documents that ran unjudged since the memory was last emptied
var jcOver = false;        // more of them than the map holds (or an emptying failed): every judged document counts as one until the next emptying
var jcNext = false;        // the next page whose answer arrives empties the memory once more
var jcBusy = null;         // the emptying on its way: what must not run old scripts waits for it
var jcAt = [];             // when it was emptied lately: the engine ignores more than 20 calls in 10 minutes
var jcN = { start: 0, shields: 0, lists: 0, again: 0, full: 0, held: 0, ms: 0, max: 0, err: '' };
var JC_MAX = 400, JC_WAIT_MS = 1000, JC_LIMIT = 20, JC_SPAN = 605000;
function jcKey(docHost, topHost) { return docHost + '|' + topHost.split('.').slice(-2).join('.'); }
function jcMark(docHost, topHost) {
  if (jc !== 1 || !docHost || !topHost) return;
  if (jcTaint.size >= JC_MAX) { jcTaint.clear(); jcOver = true; }
  jcTaint.set(jcKey(docHost, topHost), 1);
}
function jcDirty(docHost, topHost) { return jcOver || jcTaint.has(jcKey(docHost, topHost)); }
function jcMiss(d, page) { // one request nobody could judge: its document and the page around it
  if (jc !== 1) return;
  var top = pageHost(page);
  jcMark(top, top); jcMark(pageHost(d.documentUrl || ''), top);
}
function jcSwitch(on) {
  if (on === jc) return;
  jc = on;
  if (on === 1) jcEmpty('start');   // pages that began before this script knew: from here on every document is watched
}
function jcEmpty(why) {
  var now = Date.now();
  while (jcAt.length && now - jcAt[0] > JC_SPAN) jcAt.shift();
  markStats();
  if (jcAt.length >= JC_LIMIT) { jcN.full++; if (why !== 'shields') jcNext = true; return; }   // the engine would ignore the call: what is remembered as unjudged stays remembered, the next judged page tries again
  jcAt.push(now); jcN[why]++;
  jcTaint.clear(); jcOver = false;
  cfgMode.forEach(function (m, h) { if (m === MODE_OFF) jcMark(h, h); });   // a page of a site that is Shields-off (still open, in another tab or in the back/forward cache) goes on loading scripts nobody judges
  if (why !== 'again') jcNext = true;
  var p;
  try { p = Promise.resolve(browser.webRequest.handlerBehaviorChanged()); } catch (e) { p = Promise.reject(e); }
  var w = Promise.race([p.then(noop, function (e) { jcOver = true; jcN.err = String((e && e.message) || e).slice(0, 60); }), later(JC_WAIT_MS)]).then(function () { if (jcBusy === w) jcBusy = null; });
  jcBusy = w;
}
/** The app answered for a page's host. */
function jcAnswer(host, mode) {
  if (mode === MODE_OFF) jcMark(host, host);
  else if (jcDirty(host, host)) jcEmpty('shields');
}
/** The answer for a page is here and its document starts next: the promise it must wait for, or null (nearly always). */
function jcHold(d) {
  if (d.statusCode >= 300 && d.statusCode < 400 && d.statusCode !== 304) return null;   // a redirect: no document yet
  var h = pageHost(d.url), w = (h && jcDirty(h, h)) ? cfgWait.get(h) : undefined;       // Shields up or down for this site now? The app's answer empties the memory when they are up (jcAnswer)
  if (w) return Promise.race([w, later(JC_WAIT_MS)]).then(jcOnceMore);
  return jcOnceMore();
}
function jcOnceMore() {
  if (jcNext) { jcNext = false; jcEmpty('again'); }
  return jcBusy;
}
/** A frame inside a page of [host], after its verdict [r]: remembered when the page is not judged; when it is, the frame waits for the emptying if the same frame ran unjudged before. */
function jcFrame(d, host, mode, r) {
  if (jc !== 1 || d.type !== 'sub_frame') return r;
  if (r && typeof r.then === 'function') return r.then(function (v) { return jcFrame(d, host, mode, v); });
  if (r && (r.cancel || r.redirectUrl)) return r;
  var fh = pageHost(d.url);
  if (!fh) return r;
  if (mode === MODE_OFF) { jcMark(fh, host); return r; }
  if (jcDirty(fh, host)) jcEmpty('shields');
  return jcBusy ? jcTimed(jcBusy).then(function () { return r; }) : r;
}
function jcTimed(p) { // how long pages and frames were held, for Diagnostics: this experiment must not cost what it gives
  var t = performance.now();
  return p.then(function () { var ms = Math.round(performance.now() - t); jcN.held++; jcN.ms += ms; if (ms > jcN.max) jcN.max = ms; markStats(); });
}
function jcText() { // for Diagnostics: only while the cache is on
  if (jc !== 1) return '';
  return 'on, emptied ' + (jcN.start + jcN.shields + jcN.lists + jcN.again) + 'x (start ' + jcN.start + ', Shields switched ' + jcN.shields + ', new lists ' + jcN.lists + ', once more after those ' + jcN.again + ')' + (jcN.held ? ', ' + jcN.held + ' pages or frames waited for it (' + jcN.ms + ' ms in all, slowest ' + jcN.max + ')' : '') + (jcN.full ? ', ' + jcN.full + 'x over the engine\'s limit' : '') + (jcN.err ? ', error ' + jcN.err : '');
}

browser.webRequest.onBeforeRequest.addListener(onReq, FRAME_FILTER, ['blocking']);
planTabs();

// ---------------------------------------------------------------- element hiding: still asked of the app, once per frame, answered from a cache for repeat visits
// The answer depends on the lists (their generation), on the site's Shields switches and on whether the lists are loaded at all, so a cached answer is only used while all of that is unchanged:
//  - it lives CSS_TTL (like the per-page configuration), and the top document's entry is dropped at every navigation (a Shields switch on the page reloads it: the reload must ask again);
//  - nothing is cached while the app's lists are still loading (generation 0: the app answers "" then, and "" must not stick to the host for the rest of the session);
//  - a new list generation empties the cache;
//  - frames of one host that start together share one question (cssWait), instead of one native message each.
var cssCache = new Map(), cssWait = new Map();
var CSS_TTL = 60000, CSS_MAX = 200;
var cssGen = 0; // the app's list generation as of the last page configuration (0 = not loaded yet)
function noteGeneration(g) { g = g > 0 ? g : 0; if (g !== cssGen) { cssGen = g; cssCache.clear(); procCache.clear(); slReset(); } } // AUD7 (P1-2): the procedural rules of the old lists go too
// AUD8 (A4): an answer that was on its way while the cache was emptied (a reload of the host after a Shields switch, a new list generation) must not put the OLD rules back for a minute: each host counts its
// fresh starts, and an answer is cached only if neither that count nor the generation moved while it was asked. A fresh start also lets go of the question on its way, so new frames ask afresh.
var hostEpoch = new Map();
function epochOf(h) { return hostEpoch.get(h) || 0; }
function freshHost(h) { var e = epochOf(h) + 1; hostEpoch.delete(h); hostEpoch.set(h, e); trimMap(hostEpoch, 300); cssWait.delete('t|' + h); cssWait.delete('f|' + h); procWait.delete(h); } // AUD9 R3-12: the frame-level answer of the host too (an iframe of the same site after a Shields switch)
onMsg(function (m) {
  if (!m || m.k !== 'css' || !m.h) return undefined;
  var key = (m.top ? 't|' : 'f|') + m.h; // the top document and an iframe of the same host get different CSS
  var hit = cssCache.get(key);
  if (hit !== undefined && Date.now() - hit.at < CSS_TTL) return Promise.resolve(hit.css);
  var w = cssWait.get(key);
  if (w) return w;
  var g0 = cssGen, e0 = epochOf(m.h);
  w = send({ k: 'css', h: m.h, top: !!m.top }).then(function (r) {
    if (cssWait.get(key) === w) cssWait.delete(key);
    var css = (typeof r === 'string') ? r : '';
    if (cssGen > 0 && cssGen === g0 && epochOf(m.h) === e0) {
      cssCache.delete(key);
      if (cssCache.size >= CSS_MAX) cssCache.delete(cssCache.keys().next().value);
      cssCache.set(key, { css: css, at: Date.now() });
    }
    return css;
  }, function () { if (cssWait.get(key) === w) cssWait.delete(key); return ''; });
  cssWait.set(key, w);
  return w;
});

// AD1b-4: the procedural cosmetic rules of a host (a page whose CSS carries the /*kp*/ marker asks once). Cached like the CSS (60 s) so frames of one host share one question.
var procCache = new Map(), procWait = new Map();
onMsg(function (m) {
  if (!m || m.k !== 'proc' || !m.h) return undefined;
  var hit = procCache.get(m.h);
  if (hit !== undefined && Date.now() - hit.at < CSS_TTL) return Promise.resolve(hit.text);
  var w = procWait.get(m.h);
  if (w) return w;
  var g0 = cssGen, e0 = epochOf(m.h);
  w = send({ k: 'proc', h: m.h }).then(function (r) {
    if (procWait.get(m.h) === w) procWait.delete(m.h);
    var text = (typeof r === 'string') ? r : '';
    if (cssGen > 0 && cssGen === g0 && epochOf(m.h) === e0) { if (procCache.size >= 100) procCache.delete(procCache.keys().next().value); procCache.set(m.h, { text: text, at: Date.now() }); }
    return text;
  }, function () { if (procWait.get(m.h) === w) procWait.delete(m.h); return ''; });
  procWait.set(m.h, w);
  return w;
});

// D2: the top document of a page whose CSS starts with the marker sends the classes and ids it holds, in small batches, and gets back only the generic selectors that can match them. Not cached
// (every batch is different); the app answers from an index in memory and the page's own Shields switches decide there.
onMsg(function (m) {
  if (!m || m.k !== 'gen' || !m.h || !m.t || !m.t.length) return undefined;
  var t = m.t.length > 400 ? m.t.slice(0, 400) : m.t;
  return send({ k: 'gen', h: m.h, t: t }).then(function (r) { return (typeof r === 'string') ? r : ''; }, function () { return ''; });
});

// ---- video / audio sniffer: tells the app which media files and playlists a page loads, so a long press can offer "Download video".
// Passive: nothing is fetched here and nothing is blocked. One native message per NEW candidate (a player's flurry of Range requests for the same file is one).
var MEDIA_TYPES = ['media', 'xmlhttprequest', 'other', 'object', 'sub_frame', 'main_frame'];
var MEDIA_EXT = /\.(mp4|m4v|mov|webm|mkv|avi|wmv|flv|3gp|mpg|mpeg|m4a|mp3|aac|ogg|oga|ogv|opus|wav|flac|m3u8|m3u|mpd)(?:$|[?#])/i;
var MEDIA_CT = /^(video|audio)\/|mpegurl|dash\+xml|\/mp4|\/ogg|matroska/;
var SEGMENT = /\.(ts|m4s|cmfv|cmfa|cmft|m4f|mts)(?:$|[?#])/i;
var PLAYLIST = /mpegurl|dash\+xml|\.(?:m3u8|m3u|mpd)(?:$|[?#])/i; // playlists are small by nature; only plain files are judged by their size
var MIN_FILE_BYTES = 102400; // the app never offers a plain file under 100 KB (core MediaList.MIN_FILE): not worth a message to it
// Sites that fetch a video in pieces by putting the byte range in the QUERY make every piece a new address: those parameters do not make a different file.
var PIECE_PARAMS = /^(range|bytestart|byteend|start|end|sq|seg|segment|rn|rbuf|offset|byte_range|bytes|_|cb|nocache|cachebuster|rnd|rand)$/i; // RVW1 F22: and the cache-busters (`_=1700000000`, `cb=`, `nocache=`): every request of a player that adds one was a new address
function dedupeKey(url, sized) {
  var q = url.indexOf('?');
  if (q < 0) return url + '|' + sized;
  var rest = url.slice(q + 1), hash = rest.indexOf('#');
  if (hash >= 0) rest = rest.slice(0, hash);
  var parts = rest.split('&'), keep = [];
  for (var i = 0; i < parts.length; i++) { var eq = parts[i].indexOf('='); if (!PIECE_PARAMS.test(eq < 0 ? parts[i] : parts[i].slice(0, eq))) keep.push(parts[i]); }
  return url.slice(0, q) + (keep.length ? '?' + keep.join('&') : '') + '|' + sized;
}
// RVW1 F4: the address the app is TOLD about. A site that fetches a file in pieces by putting the byte range in the query (Facebook / Instagram `...mp4?...&bytestart=0&byteend=N`) was reported with the FIRST piece's range,
// so the app showed the size of one slice and Download saved only that slice. Only keys that are certainly byte positions are taken out (not start / end / offset, which may be times); null = the address had none.
// RVW1 N6: a Content-Disposition is cut at 1000 characters (was 300: a percent-encoded `filename*` of 50 Cyrillic letters is 300 characters and ended in half an escape = U+FFFD in the file name); a cut in the middle of `%XX` goes back to before it
function cdCut(v) { v = v.slice(0, 1000); var p = v.lastIndexOf('%'); if (p >= v.length - 2 && p >= 0) v = v.slice(0, p); return v; }
var BYTE_PARAMS = /^(range|bytestart|byteend|byte_range|bytes)$/i;
function pieceFree(url) {
  var q = url.indexOf('?');
  if (q < 0) return null;
  var rest = url.slice(q + 1), frag = '', hash = rest.indexOf('#');
  if (hash >= 0) { frag = rest.slice(hash); rest = rest.slice(0, hash); }
  var parts = rest.split('&'), keep = [], cut = false;
  for (var i = 0; i < parts.length; i++) { var eq = parts[i].indexOf('='); if (BYTE_PARAMS.test(eq < 0 ? parts[i] : parts[i].slice(0, eq))) cut = true; else keep.push(parts[i]); }
  return cut ? url.slice(0, q) + (keep.length ? '?' + keep.join('&') : '') + frag : null;
}
// VP2 (owner message 2026-11-18: "I selected three different video servers on doraby.Com but none of them would play. It showed no error, it just couldn't load the video"): a trusted click in the TOP page
// (content.js sends `ptap`, nothing but the fact) followed within PTAP_MS by a frame the page starts is the person's press of that frame: the frame's gate is told (guard answer `pp`) and opens its player.
// A frame inside such a frame, started within PCHILD_MS of it, is one too (an embed inside an embed). A new page in the tab forgets all of it (the tap that went to another page started nothing here).
var personTap = new Map();    // tabId -> when the person last clicked in the top page
var personFrames = new Map(); // tabId -> Map(frameId -> when the frame was started by such a click)
var PTAP_MS = 8000, PCHILD_MS = 12000, PFRAME_MS = 120000;
function personFrame(tabId, frameId) { var m = personFrames.get(tabId); return !!(m && m.has(frameId) && Date.now() - m.get(frameId) < PFRAME_MS); }
var tabTop = new Map(); // tabId -> the address of the page the tab is on (an embedded player's request names its own frame, not this)
var sniffed = new Map(); // tabId -> Set of "url|sizeKnown" already reported for the tab's CURRENT page (a reload or another page reports the same file again)
var SNIFFED_TABS = 40;
var SNIFFED_PER_TAB = 300;

// AL1 / AL5 (owner 2026-11-13): "only the videos of the page I am looking at" and "switching servers refreshes the download options".
// * navId: the request id of the newest main-frame request of each tab. Request ids only grow, so an answer to a request with a SMALLER id belongs to the document the tab has already left (a player that was
//   still fetching when the owner went to another site): it is not news and is never reported.
// * A server switch is a PLAYER FRAME being navigated to another document (the site sets the iframe's address). Not a new video appearing in the same document: an advertisement that plays before the real
//   video is another file of the same player and must not look like another server. frameParent / mediaFrames remember which frames reported something, so that navigating a frame can say exactly which documents
//   (that frame's and the frames inside it) are gone; the app then drops what those documents offered, and the dedupe keys of their files are forgotten so the new document's files are reported again.
var navId = new Map();       // tabId -> numeric id of the newest main_frame request
var frameParent = new Map(); // tabId -> Map(frameId -> parentFrameId), from the sub_frame requests (and from candidates)
var mediaFrames = new Map(); // tabId -> Map(frameId -> document address) of the frames (not the top one) that reported a candidate
var frameDoc = new Map();    // tabId -> Map(frameId -> address the frame was asked to load), from the sub_frame requests (RX3-G3: which frame is the player the owner pressed)
function stale(d) { var n = navId.get(d.tabId), r = Number(d.requestId); return n !== undefined && r === r && r < n; } // r === r: not NaN
// The page a tab is on is learned from its main-frame request. The FIRST page after a cold start loads before the extension is active (emulator lab, 2026-11-13: tabTop was empty, so an address named in a
// player frame's script was filed under the PLAYER's address and a server switch never dropped it): a request of a frame carries its ancestors, the last of which is the top page, and a content script of the top frame knows it.
function learnTop(d) {
  if (!(d.tabId >= 0) || tabTop.has(d.tabId)) return;
  var a = d.frameAncestors;
  if (a && a.length && a[a.length - 1].url) { tabTop.set(d.tabId, a[a.length - 1].url); if (tabTop.size > 60) tabTop.delete(tabTop.keys().next().value); }
}
// NM1: the addresses of the frames AROUND the one that asked for a media file, nearest first, never the top page, as one text (an embed inside an embed: the outer address names the season and episode).
function frameChainOf(d) {
  var a = d.frameAncestors, out = [];
  if (!a || a.length < 2) return '';
  for (var i = 0; i < a.length - 1 && out.length < 4; i++) { var u = a[i] && a[i].url ? docOf(a[i].url) : ''; if (u && u.length <= 400) out.push(u); }
  return out.join('\n');
}
function docOf(u) { return u ? String(u).replace(/#.*$/, '') : ''; } // a document's address without its fragment: the same document is always the same string
function noteFrame(tabId, frameId, parentId, doc) {
  if (!(frameId > 0) || tabId < 0) return;
  doc = docOf(doc);
  var pm = frameParent.get(tabId); if (!pm) { pm = new Map(); frameParent.set(tabId, pm); trimMap(frameParent, 60); } // RVW1 P10: the per-tab maps are capped too (a closed tab's entry used to stay until the extension process died)
  if (parentId !== undefined && parentId >= 0 && !pm.has(frameId) && pm.size < 120) pm.set(frameId, parentId);
  var mf = mediaFrames.get(tabId); if (!mf) { if (mediaFrames.size >= SNIFFED_TABS) mediaFrames.delete(mediaFrames.keys().next().value); mf = new Map(); mediaFrames.set(tabId, mf); }
  if (mf.size < 60 || mf.has(frameId)) mf.set(frameId, doc || '');
}
function insideFrame(tabId, frameId, outer) { // is frameId the frame [outer] or inside it?
  var pm = frameParent.get(tabId), p = frameId;
  for (var i = 0; i < 12 && p !== undefined && p > 0; i++) { if (p === outer) return true; p = pm ? pm.get(p) : undefined; }
  return false;
}
function frameNavigates(d) { // a sub_frame request: the frame [d.frameId] is being (re)loaded
  var tabId = d.tabId, f = d.frameId;
  if (tabId < 0 || !(f > 0)) return;
  learnTop(d);
  var now = Date.now(), pf = personFrames.get(tabId);                              // VP2: is this frame the person's press?
  var byTap = d.parentFrameId === 0 && now - (personTap.get(tabId) || 0) < PTAP_MS;
  var byParent = d.parentFrameId > 0 && !!pf && pf.has(d.parentFrameId) && now - pf.get(d.parentFrameId) < PCHILD_MS;
  if (byTap || byParent) {
    if (!pf) { pf = new Map(); personFrames.set(tabId, pf); if (personFrames.size > 40) personFrames.delete(personFrames.keys().next().value); }
    if (pf.size < 30 || pf.has(f)) { pf.set(f, now); vgt.inherit++; markStats(); }
  }
  var pm = frameParent.get(tabId); if (!pm) { pm = new Map(); frameParent.set(tabId, pm); trimMap(frameParent, 60); }
  if (d.parentFrameId >= 0 && (pm.size < 120 || pm.has(f))) pm.set(f, d.parentFrameId);
  var fd = frameDoc.get(tabId); if (!fd) { fd = new Map(); frameDoc.set(tabId, fd); trimMap(frameDoc, 60); }
  if (fd.size < 80 || fd.has(f)) fd.set(f, docOf(d.url));
  frameGone(tabId, f);
}
// The frame [f] (and the frames inside it) no longer shows the document that offered media: what they offered is dropped (the app is told which documents are gone). Called when a sub_frame request replaces the frame and,
// RVW2 F13, when the frame's own script says it is being unloaded (`bye`): a site that REMOVES the player iframe and inserts a new one (a different frame id) never sent a request for the old id.
function frameGone(tabId, f) {
  var mf = mediaFrames.get(tabId);
  if (!mf || !mf.size) return;
  var gone = [], ids = [];
  mf.forEach(function (doc, id) { if (insideFrame(tabId, id, f)) { if (doc) gone.push(doc); ids.push(id); } });
  if (!ids.length) return;
  var fc = maybeCount.get(tabId);
  for (var i = 0; i < ids.length; i++) { mf.delete(ids[i]); if (fc) fc.delete(ids[i]); } // the new document starts with a fresh probe budget
  var seen = sniffed.get(tabId); // their files may be reported again by the new document
  if (seen) seen.forEach(function (key) { for (var j = 0; j < ids.length; j++) if (key.indexOf(ids[j] + '|') === 0 || key.indexOf('?' + ids[j] + '|') === 0) { seen.delete(key); break; } });
  if (gone.length) send({ k: 'gone', p: tabTop.get(tabId) || '', d: gone.slice(0, 20) }, tabId).catch(function () {});
}

// What the browser itself sent with a request that may turn out to be media: its Referer and Origin. A video server often wants the embedded PLAYER's (the page the player sits in is not who asks), so the app
// repeats these when it reads the playlist and fetches the parts. Kept briefly, by request id; a request that never gets an answer is pushed out by the next ones.
var reqHdr = new Map();
var authReq = new Set(); // LDR1: the requests that carried an Authorization header (only THAT they did, never what it said): an API call of a signed-in page, which the app cannot ask again and which is never a film
var REQ_HDR_MAX = 320; // RVW1 F20: was 160; an entry is dropped when its response is read, so only a burst of unanswered requests ever pushes one out, and a busy page's burst was enough
// AUD6 (Gemini r3 F2): the JSON reader below is a SECOND listener of the same answer and reads its own copy: the first one used to drop the entry before the JSON reader ever looked, so every media address
// found in a player's JSON went to the app with no Referer / Origin (a server that checks them answers 403 to the app's player and downloader). An answered fetch's entry is kept here for the other listener,
// whichever of the two runs first; a few dozen are plenty (the two listeners of one answer run moments apart).
var xhrHdr = new Map();
var XHR_HDR_MAX = 32;
browser.webRequest.onBeforeSendHeaders.addListener(lstTimed(LST.snd, function (d) {
  var h = d.requestHeaders;
  if (!h) return;
  var ref = '', org = '';
  for (var i = 0; i < h.length; i++) {
    var nl = h[i].name.length;
    if (nl !== 7 && nl !== 6 && nl !== 13) continue; // referer (7), origin (6), authorization (13: only that it is there): nothing else is read
    var n = h[i].name.toLowerCase();
    if (n === 'referer') ref = String(h[i].value || '').slice(0, 400);
    else if (n === 'origin') org = String(h[i].value || '').slice(0, 200);
    else if (n === 'authorization') { if (authReq.size >= REQ_HDR_MAX) authReq.delete(authReq.values().next().value); authReq.add(d.requestId); }
  }
  if (!ref && !org) return;
  if (reqHdr.size >= REQ_HDR_MAX) reqHdr.delete(reqHdr.keys().next().value);
  reqHdr.set(d.requestId, ref + '\n' + org);
}), { urls: ['http://*/*', 'https://*/*'], types: ['media', 'xmlhttprequest', 'other', 'object'] }, ['requestHeaders']);

// A response that says nothing about being media (text/plain, octet-stream, no type at all, or a "picture" / "stylesheet" fetched by a script) but could still be a playlist or a video: stream sites often
// disguise their playlists (".txt", ".css", no extension). The app reads the first bytes itself with the same headers and decides ("maybe" message). Small, rare and rate-limited: at most MAYBE_PER_PAGE per document (frame) and MAYBE_PER_TAB per page.
var MAYBE_CT = /^(?:text\/plain|application\/octet-stream|binary\/octet-stream|application\/force-download|application\/x-download|application\/download|application\/unknown|)$/;
var MAYBE_DISGUISE = /^(?:image\/|text\/css)/; // a "picture" or "stylesheet" that a SCRIPT fetched (an <img> or <link> has its own request type and is never probed)
var NOT_MAYBE = /\.(?:json|html?|svg|ico|woff2?|ttf|otf|eot|map|wasm|gif)(?:$|[?#])/i; // never a playlist
// LDR1 (live diagnostics 2026-12-13 to 12-21): never a human check's own files. hCaptcha makes a one-time host for every visitor (<random>.w.hcaptcha.com/...png); the app asked each of them a second time, from another client.
// The same services as the manifest's exclude_matches, matched on the file's host and on the document that asked for it.
var HUMAN_CHECK = /^https:\/\/(?:challenges\.cloudflare\.com|(?:[a-z0-9-]+\.)*(?:hcaptcha\.com|arkoselabs\.com|funcaptcha\.com|captcha-delivery\.com|perimeterx\.net|px-cloud\.net)|www\.google\.com\/recaptcha|www\.recaptcha\.net\/recaptcha)(?:[\/:]|$)/i;
var maybeCount = new Map(); // tabId -> Map(frameId -> {n: probes asked for by that frame's current document, at: when the budget was last topped up})
var MAYBE_REFILL = 4;       // EY-17: a page that stays open (a single-page site that swaps its content, a long-lived player) earns four probes back every twenty seconds, never above the twelve
var MAYBE_REFILL_MS = 20000;
var MAYBE_PER_PAGE = 12;    // per document: a player frame that goes to another server starts with a fresh budget (emulator lab, 2026-11-13: three servers in a row ate the old per-page twelve and the third server's playlist was never looked at)
var MAYBE_PER_TAB = 48;     // and over all the frames of the page, so a page full of frames cannot flood the app
function topUp(q, now) {
  if (q.n <= 0) { q.at = now; return; }
  var steps = Math.floor((now - q.at) / MAYBE_REFILL_MS);
  if (steps > 0) { q.n = Math.max(0, q.n - steps * MAYBE_REFILL); q.at += steps * MAYBE_REFILL_MS; }
}
function maybeMedia(d, url, ct, size, ref, org, authed) {
  if (d.type !== 'xmlhttprequest' && d.type !== 'other' && d.type !== 'media') return;
  // LDR1: what can never be a stream the app could ask for again must not use up the page's looks (a page that talks to its server by POST had spent its twelve before its player asked for the playlist)
  if (d.method && d.method !== 'GET') return;
  if (authed || HUMAN_CHECK.test(url) || (d.documentUrl && HUMAN_CHECK.test(d.documentUrl))) return;
  if (NOT_MAYBE.test(url)) return;
  var base = ct.indexOf(';') >= 0 ? ct.slice(0, ct.indexOf(';')).trim() : ct.trim();
  var plain = MAYBE_CT.test(base);
  if (!plain && !(d.type !== 'media' && MAYBE_DISGUISE.test(base))) return;
  if (size >= 0 && (size < 80 || (!plain && size > 800000))) return; // a playlist is never a few bytes, and a script-fetched "picture" or "stylesheet" that is big is one
  var key = '?' + d.frameId + '|' + dedupeKey(url, 0);
  var seen = sniffed.get(d.tabId);
  if (!seen) {
    if (sniffed.size >= SNIFFED_TABS) sniffed.delete(sniffed.keys().next().value);
    seen = new Set(); sniffed.set(d.tabId, seen);
  }
  if (seen.has(key)) return;
  var fc = maybeCount.get(d.tabId); if (!fc) { fc = new Map(); maybeCount.set(d.tabId, fc); trimMap(maybeCount, 60); }
  var now = Date.now(), total = 0;
  fc.forEach(function (v) { topUp(v, now); total += v.n; });
  var q = fc.get(d.frameId);
  if (q && q.n >= MAYBE_PER_PAGE) return;
  if (total >= MAYBE_PER_TAB) return;
  seen.add(key);
  if (!q) { q = { n: 0, at: now }; fc.set(d.frameId, q); }
  q.n++;
  noteFrame(d.tabId, d.frameId, d.parentFrameId, d.documentUrl);
  var page = tabTop.get(d.tabId) || ((d.frameAncestors && d.frameAncestors.length) ? d.frameAncestors[d.frameAncestors.length - 1].url : (d.documentUrl || d.originUrl || ''));
  send({ k: 'maybe', u: url, c: ct, l: size, p: page, f: docOf(d.documentUrl), fa: frameChainOf(d), rf: ref, og: org, ty: d.type, mt: String(d.method || '').replace(/[^A-Za-z]/g, '').slice(0, 8), au: whose(d.tabId) }, d.tabId).catch(function () {});
}

browser.webRequest.onHeadersReceived.addListener(lstTimed(LST.rcv, function (d) {
  if (d.statusCode === 304) rv.h304++;                                               // RX4-M0b
  var rh = reqHdr.get(d.requestId), ref = '', org = '', authed = authReq.size > 0 && (d.statusCode === 304 || d.statusCode === 206 ? authReq.has(d.requestId) : authReq.delete(d.requestId)); // a 304 or 206 can be told again as the cache's whole 200 under the same id
  if (rh !== undefined) {
    reqHdr.delete(d.requestId); var nlp = rh.indexOf('\n'); ref = rh.slice(0, nlp); org = rh.slice(nlp + 1);
    if (d.type === 'xmlhttprequest' && d.statusCode === 200) { if (xhrHdr.size >= XHR_HDR_MAX) xhrHdr.delete(xhrHdr.keys().next().value); xhrHdr.set(d.requestId, rh); } // AUD6 F2: for the JSON reader
  }
  if (d.statusCode !== 200 && d.statusCode !== 206) return;
  var url = d.url;
  if (SEGMENT.test(url)) return;
  if (stale(d)) return; // an answer for a document the tab has left (see navId)
  if (d.frameId > 0) learnTop(d);
  var ct = '', len = -1, total = -1, cd = '', nostore = false, h = d.responseHeaders || [];
  for (var i = 0; i < h.length; i++) {
    var nl = h[i].name.length;
    if (nl !== 12 && nl !== 13 && nl !== 14 && nl !== 19) continue; // content-type (12), content-range (13), content-length (14), content-disposition (19): most header names are never lower-cased
    var n = h[i].name.toLowerCase();
    if (n === 'content-type') ct = (h[i].value || '').toLowerCase();
    else if (n === 'content-length') len = parseInt(h[i].value, 10);
    else if (n === 'content-disposition') cd = cdCut(String(h[i].value || '')); // the file name the server gave (the sheet offers it as the name)
    else if (n === 'content-range') { var m = /\/(\d+)\s*$/.exec(h[i].value || ''); if (m) total = parseInt(m[1], 10); }
    else if (n === 'cache-control' && d.type === 'main_frame' && /no-store/i.test(h[i].value || '')) nostore = true; // 13 letters like content-range: it passes the length filter above
  }
  if (nostore && !bkRelaxed.has(d.requestId)) send({ k: 'ns', p: url.slice(0, 600) }, d.tabId).catch(function () {}); // RX3-BK1 (BK10: not for a page that was just made cacheable, its own message says so): this page forbids every cache, so Back has to load it again (the Back lab and the early picture use it)
  var size = total >= 0 ? total : (d.statusCode === 200 && len >= 0 ? len : -1);
  if (!MEDIA_CT.test(ct) && !MEDIA_EXT.test(url)) { maybeMedia(d, url, ct, size, ref, org, authed); return; }
  if (ct.indexOf('video/mp2t') === 0 || ct.indexOf('iso.segment') > 0) return;
  if (size >= 0 && size < MIN_FILE_BYTES && !PLAYLIST.test(ct) && !PLAYLIST.test(url)) return;
  var key = d.frameId + '|' + dedupeKey(url, size >= 0 ? 1 : 0);
  var seen = sniffed.get(d.tabId);
  if (!seen) {
    if (sniffed.size >= SNIFFED_TABS) sniffed.delete(sniffed.keys().next().value);
    seen = new Set(); sniffed.set(d.tabId, seen);
  }
  if (seen.has(key)) return;
  if (seen.size >= SNIFFED_PER_TAB) seen.delete(seen.values().next().value);
  seen.add(key);
  noteFrame(d.tabId, d.frameId, d.parentFrameId, d.documentUrl);
  var page = tabTop.get(d.tabId) || ((d.frameAncestors && d.frameAncestors.length) ? d.frameAncestors[d.frameAncestors.length - 1].url : (d.documentUrl || d.originUrl || ''));
  var ru = redirFrom.get(d.tabId + ' ' + url);                 // RVW2 F16 (AUD8 A1: per tab)
  var whole = pieceFree(url);                                  // RVW1 F4: a piece's range is not the file: report the file, and its length only when the server said the TOTAL (Content-Range)
  var mmsg = { k: 'media', u: whole || url, c: ct, l: (whole && total < 0) ? -1 : size, p: page, f: docOf(d.documentUrl), fa: frameChainOf(d), n: cd, rf: ref, og: org, au: whose(d.tabId) };
  if (ru && ru !== url) mmsg.ru = ru.slice(0, 1000);
  send(mmsg, d.tabId).catch(function () {});
}), { urls: ['http://*/*', 'https://*/*'], types: MEDIA_TYPES }, ['responseHeaders']);

// ANS52h (research/VIDEO_ACCELERATION.md section "ANS52h design"): an HLS master playlist the page asks for is answered with the rungs above the picture size cap taken out (hlscap.js), so the site's player never
// sees them. Only requests whose address names a .m3u8 reach this (a narrow filter: the response of every other request is never held for this listener), only while the app's cap is on, and the filter is
// attached before any byte is read. Doubt is never the page's problem: a body that is not text, too big, not a master list, or a stream error leaves the bytes exactly as they came. Whether Gecko hands the
// filter the bytes before or after the content decoding does not matter for that: compressed bytes are no text, so they are written back untouched, decoded text is rewritten and written back as it is.
var HLS_MAX_BYTES = 524288;
function hlsWrite(f, chunks) { for (var i = 0; i < chunks.length; i++) f.write(chunks[i]); }
browser.webRequest.onHeadersReceived.addListener(function (d) {
  try {
    if (!(hlsCap > 0) || d.statusCode !== 200 || d.method !== 'GET' || d.tabId < 0) return {};
    var rh = d.responseHeaders || [], i;
    for (i = 0; i < rh.length; i++) if (rh[i].name.length === 14 && rh[i].name.toLowerCase() === 'content-length') { var cl = parseInt(rh[i].value, 10); if (cl > HLS_MAX_BYTES) { hls.seen++; hls.big++; markStats(); return {}; } }   // it says it is big: not a master list, not held for a moment
    var f = browser.webRequest.filterResponseData(d.requestId), chunks = [], total = 0, rest = false, cap = hlsCap;
    hls.seen++; markStats();
    f.ondata = function (e) {
      try {
        if (!e || !e.data || typeof e.data.byteLength !== 'number') throw new Error('no data');
        if (rest) { f.write(e.data); return; }
        total += e.data.byteLength;
        if (total > HLS_MAX_BYTES) { rest = true; hls.big++; hlsWrite(f, chunks); chunks = []; f.write(e.data); return; } // too big for a master list: everything goes through, as it came
        chunks.push(e.data);
      } catch (x) { hls.err++; try { if (!rest) hlsWrite(f, chunks); chunks = []; rest = true; f.disconnect(); } catch (y) { /* gone */ } } // what was buffered goes on as it came, the rest is not filtered any more
    };
    f.onstop = function () {
      try {
        if (rest) { f.close(); return; }
        var all = new Uint8Array(total), at = 0, i;
        for (i = 0; i < chunks.length; i++) { var c = new Uint8Array(chunks[i]); all.set(c, at); at += c.length; }
        var text = null;
        try { text = new TextDecoder('utf-8', { fatal: true }).decode(all); } catch (x) { text = null; }
        if (text === null || text.indexOf('#EXTM3U') < 0) { hls.notText++; hlsWrite(f, chunks); f.close(); return; }
        var r = KestrelHls.rewriteMaster(text, cap);
        if (!r) { if (text.indexOf('#EXT-X-STREAM-INF') < 0) hls.media++; else hls.within++; hlsWrite(f, chunks); f.close(); return; }
        f.write(new TextEncoder().encode(r.text).buffer);
        hls.cut++; hls.rungs += r.dropped; hls.last = (r.kept + r.dropped) + ' -> ' + r.kept + ' at ' + cap;
        markStats();
        f.close();
      } catch (x) { hls.err++; try { hlsWrite(f, chunks); f.close(); } catch (y) { try { f.disconnect(); } catch (z) { /* gone */ } } }
    };
    f.onerror = function () { hls.err++; try { f.disconnect(); } catch (x) { /* gone */ } };
  } catch (e) { hls.err++; }
  return {};
}, { urls: ['http://*/*.m3u8*', 'https://*/*.m3u8*'], types: ['xmlhttprequest', 'media', 'other'] }, ['blocking', 'responseHeaders']);

// BK10 (owner 2026-11-21: "The back button needs to be improved. Sometimes when i press back ... it takes a long time to load while it is stuck on a picture of the page ... Caching sites for instant reloading may be
// the answer"; RX3-BK5 of research/REVIEW-EXTERNAL-3.md, which waited for this answer): a page whose own response says `Cache-Control: no-store` is kept by NO cache, so Back loads it again over the hotspot while a picture
// covers the page. For such a main page the word `no-store` is replaced by `no-cache` (the browser still asks the server again for every NORMAL visit, so nothing is ever shown stale by a normal visit; only Back /
// Forward may use the copy, and the engine's back/forward cache may keep the live page). Never for: a private tab, anything but a plain GET answered 200 as a web page, an address with a name or password in it,
// and the places where `no-store` is a safety rule (mail, banking, payment, sign-in, account and health addresses: bkSensitive). The app switches the whole thing off in Settings (bkMode).
var bkRelaxed = new Map();   // requestId of main pages made cacheable here (so the sniffer does not report them as uncacheable too)
var BK_LABELS = /^(?:mail|webmail|email|bank|banking|login|signin|sign-in|signon|accounts?|myaccount|auth|sso|secure|pay|payments?|checkout|wallet|billing|id|identity|passwords?|vault|admin|portal|health|patient|medical|tax|payroll)$/;
// whole labels of well-known finance, payment, health-insurance and mail brands whose names say nothing (chase.com): exact matches only, so "purchase.example" is not caught. A best effort, not a list of every bank; the path and
// address rules below and the switch in Settings are the other safety nets.
var BK_BRANDS = /^(?:chase|wellsfargo|citi|citibank|capitalone|amex|americanexpress|discover|schwab|fidelity|vanguard|etrade|robinhood|sofi|zelle|revolut|stripe|intuit|turbotax|hrblock|quickbooks|wise|kaiser|anthem|cigna|aetna|unitedhealthcare|uhc|medicare|mychart|gmail|fastmail|zoho|hey|aol|yandex|mailbox|tuta|tutanota|protonmail|proton)$/;
var BK_HOST = /(?:bank|banc|credit|loan|mortgage|insur|medic|health|patient|clinic|paypal|venmo|crypto|coinbase|binance|proton|tutanota|outlook|hotmail|icloud|cashapp|payroll)/;
var BK_PATH = /(?:^|\/)(?:log-?in|log-?out|log-?on|sign-?in|sign-?out|sign-?up|register|account|accounts|myaccount|checkout|cart|payment|payments|billing|password|passwd|oauth2?|authorize|auth|sso|verify|2fa|otp|callback|settings|profile|admin|wp-admin|inbox|mail|banking|wallet|transfer|security)(?:\/|$|\.|\?)/i;
var BK_QUERY = /[?&](?:password|passwd|token|code|otp|access_token|id_token|session|sid|auth)=/i;
function bkSensitive(u) {
  var host = String(u.hostname || '').toLowerCase(), labels = host.split('.'), i;
  for (i = 0; i < labels.length; i++) if (BK_LABELS.test(labels[i]) || BK_BRANDS.test(labels[i])) return true;
  var last = labels[labels.length - 1], second = labels.length > 1 ? labels[labels.length - 2] : '';
  if (last === 'gov' || last === 'mil' || last === 'edu' || second === 'gov' || second === 'edu') return true;
  if (BK_HOST.test(host)) return true;
  return BK_PATH.test(String(u.pathname || '')) || BK_QUERY.test(String(u.search || ''));
}
/** `private, No-Store, max-age=0` -> `private, max-age=0, no-cache`: the word no-store goes, no-cache stays or is added (every normal visit still asks the server). */
function bkRewrite(v) {
  var t = String(v).split(','), out = [], hasNoCache = false, i;
  for (i = 0; i < t.length; i++) {
    var x = t[i].trim();
    if (!x || /^no-store$/i.test(x)) continue;
    if (/^no-cache\b/i.test(x)) hasNoCache = true;
    out.push(x);
  }
  if (!hasNoCache) out.push('no-cache');
  return out.join(', ');
}
function bkAnswer(d) {
  try {
    if (!bkMode || d.method !== 'GET' || d.statusCode !== 200 || d.type !== 'main_frame') return {};
    var h = d.responseHeaders, i, at = [], html = false;
    if (!h) return {};
    for (i = 0; i < h.length; i++) {
      var nm = h[i].name.length, lc = nm === 13 || nm === 12 ? h[i].name.toLowerCase() : '';
      if (lc === 'cache-control' && /no-store/i.test(h[i].value || '')) at.push(i);
      else if (lc === 'content-type' && /^\s*(?:text\/html|application\/xhtml)/i.test(h[i].value || '')) html = true;
    }
    if (!at.length || !html) return {};                                                          // nothing to relax, or not a web page (a download, a picture, JSON)
    if (d.incognito) return {};                                                                  // a private tab keeps nothing
    var u; try { u = new URL(d.url); } catch (e) { return {}; }
    if ((u.protocol !== 'https:' && u.protocol !== 'http:') || u.username || u.password || bkSensitive(u)) return {};
    for (i = 0; i < at.length; i++) h[at[i]].value = bkRewrite(h[at[i]].value);
    bkRelaxed.set(d.requestId, 1); trimMap(bkRelaxed, 40);
    send({ k: 'ns', p: d.url.slice(0, 600), rx: 1 }, d.tabId).catch(function () {});                    // the app: this page CAN be kept now (and counts how many were made cacheable)
    return { responseHeaders: h };
  } catch (e) { return {}; }
}
browser.webRequest.onHeadersReceived.addListener(function (d) {
  var r = bkAnswer(d), w = jc === 1 ? jcHold(d) : null;                                        // SPD2: scripts remembered from an unjudged page are gone before this document starts
  return w ? jcTimed(w).then(function () { return r; }) : r;
}, { urls: ['http://*/*', 'https://*/*'], types: ['main_frame'] }, ['blocking', 'responseHeaders']);

// CPF2 (owner 2026-12-25: logging out of claude.ai freezes the browser; research/CPF2_CLAUDE_LOGOUT_FREEZE_2026-12-25.md): the answer to the log-out carries Clear-Site-Data: "storage". The engine holds that answer,
// asks every page and worker of the site to let go of its storage, and wipes when all have. A page that touches localStorage meanwhile stands still until then, and when the engine still waits for an answer of that
// very page, both wait for each other (50 s in the lab). So the answer is held a moment longer HERE, before the engine reads that header: the site's open pages first switch their localStorage to a memory answer
// (quietwipe-main.js), then the answer goes on UNCHANGED and the engine wipes as it always did. The answer reaches the page only when the wipe is over: then the pages get their own store back.
// Only the requests of this one address reach the listener. The end of the request is heard in the listeners that were here before (onCompleted, onErrorOccurred: one comparison each; onBeforeRedirect for a request
// of a script, which is what claude.ai sends; any other kind that is sent on to another address ends when that one has loaded): a first onResponseStarted listener would make the engine do extra work for EVERY request of every page (WebRequest.sys.mjs getWrapper).
var QW_TOP = /^https:\/\/claude\.ai\//, QW_OUT = ['https://claude.ai/api/auth/logout*'];
// The hold is short on purpose: the answer also takes the sign-in cookies away, and that must not wait for a page that is busy for many seconds. A busy page still switches in time: this message stands in its queue
// before anything the engine asks of it later (lab part `cap`: a page busy for 9 s, held 3 s).
var QW_FRONT = 3000, QW_REST = 250, QW_NOTAB = 3000, QW_MAX = 120000;                // ms: the longest wait for the page that logged out, for the site's other tabs, for all when a worker asked (no tab), and for the wipe
var qwOpen = new Map();                                                              // requestId -> { tabs, pv, acc: the account (ACC1), out: the answer was let go, at }: wipes that are running
function qwAfter(ms) { return new Promise(function (done) { setTimeout(done, ms); }); }
function qwTell(tabId, on, pv) { return browser.tabs.sendMessage(tabId, { k: 'qw', on: on, pv: pv }).then(function (r) { return r; }, function () { return undefined; }); }
function qwOver(id, failed) {
  var w = qwOpen.get(id), other = false, sent = false;
  if (!w) return;
  qwOpen.delete(id);
  var took = Date.now() - w.at;
  function line(r) {                                                                 // for the diagnostics, always once: from the first page that answers, or without a page's numbers (-1). Nothing about a private tab
    if (sent || !w.out || w.pv === 1) return;
    sent = true;
    var n = String(r || '-1,-1').split(',');
    send({ k: 'qw', e: failed ? 2 : 1, w: took, n: parseInt(n[0], 10), s: parseInt(n[1], 10) }).catch(function () {});
  }
  qwOpen.forEach(function (o) {                                                      // a second log-out is still under way: its end wakes the pages
    if (o.pv !== w.pv || o.acc !== w.acc) return;
    other = true; w.tabs.forEach(function (t) { if (o.tabs.indexOf(t) < 0) o.tabs.push(t); });
  });
  if (other) { line(''); return; }
  Promise.all(w.tabs.map(function (t) { return qwTell(t, 0, w.pv).then(function (r) { if (r) line(r); }); })).then(function () { line(''); });
  setTimeout(function () { line(''); }, 5000);                                       // a page that does not answer
}
browser.webRequest.onHeadersReceived.addListener(function (d) {
  try {
    var h = d.responseHeaders || [], v = '', i;
    for (i = 0; i < h.length; i++) if (h[i].name.length === 15 && h[i].name.toLowerCase() === 'clear-site-data') v += ',' + h[i].value;
    if (!/"(?:storage|\*)"/.test(v)) return {};
    var tabs = d.tabId >= 0 ? [d.tabId] : [], pv = d.incognito ? 1 : 0, t0 = Date.now(), id = d.requestId, up = 0, acc = tabAcc.get(d.tabId) || '', site = [];
    tabTop.forEach(function (u, t) { if (t !== d.tabId && QW_TOP.test(u)) site.push(t); });
    // ACC1: only the pages of the account that logs out: the engine wipes no other account, and their pages keep their own storage. A worker's request (tabId -1) does not say whose it is: only when all open pages of the
    // site belong to one account is there no doubt, otherwise no page is told.
    if (d.tabId < 0 && site.length > 0) { acc = tabAcc.get(site[0]) || ''; if (site.some(function (t) { return (tabAcc.get(t) || '') !== acc; })) site = []; }
    site.forEach(function (t) { if ((tabAcc.get(t) || '') === acc) tabs.push(t); });
    var told = tabs.map(function (t) { return qwTell(t, 1, pv).then(function (r) { if (r === 1) up++; }); }), first = d.tabId >= 0 ? told[0] : undefined;
    qwOpen.set(id, { tabs: tabs, pv: pv, acc: acc, out: false, at: t0 });                      // from here on: a request that is cancelled while it is held must wake the pages too
    setTimeout(function () { qwOver(id); }, QW_MAX);
    return Promise.all([Promise.race([first, qwAfter(QW_FRONT)]), Promise.race([Promise.all(told), qwAfter(d.tabId >= 0 ? QW_REST : QW_NOTAB)])]).then(function () {
      var w = qwOpen.get(id);
      if (!w) return {};
      w.out = true; w.at = Date.now();
      if (pv === 0) send({ k: 'qw', e: 0, q: w.at - t0, t: up }).catch(function () {}); // the wipe begins: if the line of its end never follows, it (or the browser) stopped there
      return {};
    });
  } catch (e) { return {}; }
}, { urls: QW_OUT, types: DONE_TYPES }, ['blocking', 'responseHeaders']);

// RVW1 F8: JSON answers that NAME media. Vimeo's player configuration (`progressive` MP4 files and `hls` playlists), JW Player's `v2/media/ID`, Wistia's `ID.json`, Dailymotion's metadata, Brightcove's playback API and
// the like never show a media address on the wire: the player reads them from a JSON answer and then fetches the pieces through MSE, so the finder saw nothing. The answers of video-looking endpoints are READ here
// (written straight through to the page as they arrive, so the page is not slowed; the first 256 KB are kept) and every media address in them is reported like one found in the page's text (verified before it
// counts). Narrow on purpose, like the HLS filter above: only URLs whose path names a video-ish word reach this listener at all (the pattern match is done before the extension is called), only JSON or plain-text
// answers, at most JSON_PER_PAGE per page, and nothing for a body that says it is big.
var JSON_MAX = 262144, JSON_PER_PAGE = 24, JSON_MAX_URLS = 12;
var JSON_WORDS = ['video', 'player', 'config', 'playlist', 'manifest', 'media', 'embed', 'stream', 'vod', 'clip', 'oembed', 'sources', 'metadata'];
var JSON_URLS = [];
(function () { for (var i = 0; i < JSON_WORDS.length; i++) { JSON_URLS.push('http://*/*' + JSON_WORDS[i] + '*'); JSON_URLS.push('https://*/*' + JSON_WORDS[i] + '*'); } })();
var JSON_CT = /^(?:application\/(?:[a-z0-9.+-]*\+)?json|text\/(?:plain|json|javascript)|application\/javascript)\b/i;
// RVW3 SC4: the part before the extension is BOUNDED ({1,600}). Unbounded, a body made of `http://` repeated followed by `.mp4x` starts a scan at every 7th character and each scan runs to the end before the
// look-ahead refuses it: quadratic (measured: 131 KB = 1.0 s on a desktop, 4x per doubling, this runs in the PARENT process where every page load waits). Bounded it is linear; no real media address has 600 characters before its extension.
var JSON_FIND = /https?:\/\/[^\s"'<>()\\]{1,600}?\.(?:m3u8|mpd|mp4|webm|m4v|mov|mp3|m4a)(?![A-Za-z0-9_\/%-]|\.[A-Za-z0-9])(?:\?[^\s"'<>()\\]*)?/gi;
var JSON_SCAN_MAX = 131072;   // RVW3 SC4: of an answer that may be 256 KB only the first 128 KB is searched (a player configuration is far smaller)
var JSON_KEEP = JSON_MAX;     // AUD8 (A13): the BYTES kept are not cut at JSON_SCAN_MAX: that many bytes of Cyrillic or CJK text are only half or a third as many characters, and a media address past them was lost (alpha150). The text is cut at JSON_SCAN_MAX characters (jsonUrlsOf), as before alpha150.
// RVW2 F16: media / script requests that were REDIRECTED: final address -> the address the page first asked for. The page's own <video> reports its currentSrc (the first address); the response that is sniffed carries
// the last one. The first address goes along with the final one (`ru`) so the app can match what the element said.
var redirFrom = new Map();
browser.webRequest.onBeforeRedirect.addListener(function (d) {
  try {
    if (qwOpen.size !== 0) qwOver(d.requestId);                   // CPF2: answered with another address: the wipe is over too
    if (!d.redirectUrl || d.incognito) return;                    // AUD8 (A1): a private tab's redirects are not remembered, and one tab's never reach another's media report
    var root = redirFrom.get(d.tabId + ' ' + d.url) || d.url, k2 = d.tabId + ' ' + d.redirectUrl;
    redirFrom.delete(k2); redirFrom.set(k2, root); trimMap(redirFrom, 120);
  } catch (e) { /* never break a request */ }
}, { urls: ['http://*/*', 'https://*/*'], types: ['media', 'xmlhttprequest', 'other'] });
var jsonSeen = new Map();   // tabId -> JSON answers read on this page
var jsonDecoder = new TextDecoder('utf-8');   // AUD7 (P2-4): one decoder for every answer (decode() without stream starts afresh each time)
function jsonUrlsOf(text) {
  var t = (text.length > JSON_SCAN_MAX ? text.slice(0, JSON_SCAN_MAX) : text).replace(/\\u002f/gi, '/').replace(/\\u0026/gi, '&').replace(/\\\//g, '/'), out = [], seen = {}, m;
  JSON_FIND.lastIndex = 0;
  while ((m = JSON_FIND.exec(t)) !== null && out.length < JSON_MAX_URLS) { if (!seen[m[0]]) { seen[m[0]] = 1; out.push(m[0]); } }
  return out;
}
browser.webRequest.onHeadersReceived.addListener(function (d) {
  try {
    if (d.tabId < 0 || d.statusCode !== 200 || (d.method !== 'GET' && d.method !== 'POST') || stale(d)) return {};
    var rh = d.responseHeaders || [], ct = '', len = -1, i;
    for (i = 0; i < rh.length; i++) {
      var nl = rh[i].name.length;
      if (nl === 12 && rh[i].name.toLowerCase() === 'content-type') ct = String(rh[i].value || '');
      else if (nl === 14 && rh[i].name.toLowerCase() === 'content-length') len = parseInt(rh[i].value, 10);
    }
    if (!JSON_CT.test(ct) || len > JSON_MAX) return {};
    var n = jsonSeen.get(d.tabId) || 0;
    if (n >= JSON_PER_PAGE) return {};
    jsonSeen.set(d.tabId, n + 1); trimMap(jsonSeen, 60);
    var hdr = reqHdr.get(d.requestId);                                     // AUD6 F2: read NOW (the body ends long after the other listener dropped the entry); whichever listener ran first, one of the two maps has it
    if (hdr === undefined) hdr = xhrHdr.get(d.requestId);
    xhrHdr.delete(d.requestId);
    var f = browser.webRequest.filterResponseData(d.requestId), chunks = [], total = 0, over = false;
    f.ondata = function (e) {
      try {
        if (!e || !e.data) { f.disconnect(); return; }
        f.write(e.data);                                                   // straight through: the page gets its bytes at once
        if (!over) { var kept = total; total += e.data.byteLength; if (total > JSON_MAX) { over = true; chunks = []; } else if (kept < JSON_KEEP) chunks.push(new Uint8Array(e.data.slice(0, Math.min(e.data.byteLength, JSON_KEEP - kept)))); } // AUD7 (P2-4): only the first JSON_SCAN_MAX bytes are kept (no more is ever searched); the whole length still decides `over`
      } catch (x) { try { f.disconnect(); } catch (y) { /* gone */ } }
    };
    f.onstop = function () {
      try {
        if (!over && total > 0) {
          var keptN = 0; for (var c0 = 0; c0 < chunks.length; c0++) keptN += chunks[c0].length;
          var all = new Uint8Array(keptN), at = 0;
          for (var c = 0; c < chunks.length; c++) { all.set(chunks[c], at); at += chunks[c].length; }
          var urls = jsonUrlsOf(jsonDecoder.decode(all));
          if (urls.length) {
            var page = tabTop.get(d.tabId) || ((d.frameAncestors && d.frameAncestors.length) ? d.frameAncestors[d.frameAncestors.length - 1].url : (d.documentUrl || d.originUrl || ''));
            var fr = docOf(d.documentUrl), ref = '', org = '';
            if (hdr !== undefined) { var nlp = hdr.indexOf('\n'); ref = hdr.slice(0, nlp); org = hdr.slice(nlp + 1); }
            noteFrame(d.tabId, d.frameId, d.parentFrameId, d.documentUrl);
            for (var k = 0; k < urls.length; k++) send({ k: 'media', u: urls[k], c: '', l: -1, p: page, f: fr !== docOf(page) ? fr : '', s: 'dom', rf: ref, og: org }, d.tabId).catch(function () {});
            jsonStat.found += urls.length;
          }
          jsonStat.read++;
        }
      } catch (x) { jsonStat.err++; }
      try { f.close(); } catch (x) { /* gone */ }
    };
    f.onerror = function () { jsonStat.err++; try { f.disconnect(); } catch (x) { /* gone */ } };
  } catch (e) { jsonStat.err++; }
  return {};
}, { urls: JSON_URLS, types: ['xmlhttprequest'] }, ['blocking', 'responseHeaders']);
var jsonStat = { read: 0, found: 0, err: 0 };

// What the page's own <video> says about the file it plays (picture size, length, the label next to a <source>): relayed by content.js.
// RVW1 F1: a frame's number for the element ids. content.js numbers its elements per DOCUMENT (1, 2, ...), so the player in an iframe and the one in the page both said "el 1" and the app took them for one element
// (blob matching, "played", ad runs). The frame's small number (1..1999, 0 = the page itself) goes above the element's: el = n * 1000000 + element, at most 1 999 999 999 (an Int on the app side).
var frameNos = new Map(), frameNoNext = 0;
function frameNo(tabId, fid) {
  if (!(fid > 0) || !(tabId >= 0)) return 0;
  var k = tabId + ':' + fid, n = frameNos.get(k);
  if (!n) { n = (frameNoNext++ % 1999) + 1; frameNos.set(k, n); if (frameNos.size > 300) frameNos.delete(frameNos.keys().next().value); }
  return n;
}
onMsg(function (m, sender) {
  if (!m || m.k !== 'vid' || !m.u) return undefined;
  // RX3-V1: what the element is for (content.js factsOf): small whole numbers, clamped here again because the message comes from a web page's frame
  function ci(v, max) { v = v | 0; return v < 0 ? 0 : (v > max ? max : v); }
  // RVW1 F1: the PAGE the tab is on, not the frame's own address: a cross-origin player frame (doraby's vidsrc / vidfast embeds, Vimeo, Dailymotion) names its own address in `p`, and the app finds no tab for it and
  // dropped the whole report (role, played, heights, length, blob match). Same rule as the `dom` report: the tab's page; a frame without a known page names none (the app then takes the tab in front).
  var tabId = (sender && sender.tab) ? sender.tab.id : -1, fid = sender ? (sender.frameId | 0) : 0;
  var page = (tabId >= 0 && tabTop.get(tabId)) || (fid > 0 ? '' : String(m.p || ''));
  var o = { k: 'vid', u: m.u, w: m.w | 0, h: m.h | 0, d: Math.round((m.d || 0) * 1000), l: m.l || '', p: page };
  if (typeof m.f === 'number') { o.f = ci(m.f, 63); o.rw = ci(m.rw, 20000); o.rh = ci(m.rh, 20000); o.vp = ci(m.vp, 100); }
  if (typeof m.el === 'number') {                                   // RX3-V3: the element's number on its page
    var fn = frameNo(tabId, fid);
    o.el = fn ? ci(m.el, 999999) + 1000000 * fn : ci(m.el, 1000000);
  }
  if (m.ev === 'played') o.ev = 'played';                            // RX3-V3: it really played for 3 s
  send(o, tabId).catch(function () {});
  return undefined;
});

// AY2 (owner message 39): the content script saw a long press on OPEN space; the app shows its navigation panel under the finger. The message names the page the tab is on (a frame never names the page by
// its own address), nothing else.
onMsg(function (m, sender) {
  if (!m || m.k !== 'os') return undefined;
  var tabId = (sender && sender.tab) ? sender.tab.id : -1;
  var page = (tabId >= 0 && tabTop.get(tabId)) || String(m.p || '');
  send({ k: 'os', p: page.slice(0, 600) }, tabId).catch(function () {});
  return undefined;
});

// RX3-G3: the assist of a player inside a frame. The content script of the PARENT frame decided (from the owner's own press) and names the place inside the iframe and the iframe's address; this relays
// to that ONE frame of the tab (a unique child of the sender: by address, or the only child), whose own content script plays its video or presses through. Nothing the page says is relayed.
onMsg(function (m, sender) {
  if (!m || m.k !== 'assist' || !sender || !sender.tab || !(sender.tab.id >= 0)) return undefined;
  var tabId = sender.tab.id, from = sender.frameId | 0, pm = frameParent.get(tabId), fd = frameDoc.get(tabId);
  var x = Math.round(m.x), y = Math.round(m.y);
  assistAsked++;
  if (!pm || !(x >= 0 && y >= 0 && x < 10000 && y < 10000)) { assistFail = pm ? 'bad place' : 'no frame known'; markStats(); return undefined; }
  var kids = [], exact = [], want = docOf(m.s);
  pm.forEach(function (parent, id) { if (parent === from) { kids.push(id); if (want && fd && fd.get(id) === want) exact.push(id); } });
  var target = exact.length === 1 ? exact[0] : (kids.length === 1 ? kids[0] : -1); // several frames and no unique address: no guess
  if (target <= 0) { assistFail = 'frame not found among ' + kids.length; markStats(); return undefined; }
  try {
    if (!browser.tabs || typeof browser.tabs.sendMessage !== 'function') { assistFail = 'tabs.sendMessage is not there'; markStats(); return undefined; }
    browser.tabs.sendMessage(tabId, { k: 'assist', x: x, y: y }, { frameId: target }).then(function () { assistSent++; assistFail = ''; markStats(); }, function (e) { assistFail = String((e && e.message) || e).slice(0, 60); markStats(); });
  } catch (e) { assistFail = String((e && e.message) || e).slice(0, 60); markStats(); }
  return undefined;
});

// EY-1: the page's scroll place from the content script (top frame), for the app's saved view of the page. A number and the page address; nothing else.
onMsg(function (m, sender) {
  if (!m || m.k !== 'scroll' || typeof m.y !== 'number' || !isFinite(m.y) || !sender || !sender.tab || sender.frameId !== 0) return undefined;
  send({ k: 'scroll', y: Math.max(0, Math.round(m.y)), p: String(m.p || '').slice(0, 600) }, sender.tab.id).catch(function () {});
  return undefined;
});

// RX3-BK2: a page the engine loaded again for Back / Forward asks where the owner left it (content.js, top frame). The app answers with the place as text, or "" when nothing is armed for that page.
onMsg(function (m, sender) {
  if (!m || m.k !== 'bk' || !sender || !sender.tab || sender.frameId !== 0) return undefined;
  return send({ k: 'bk', p: String(m.p || '').slice(0, 600) }, sender.tab.id).then(function (r) { return typeof r === 'string' ? r : ''; }, function () { return ''; });
});

// RX3-Y2 / RX3-G7: the YouTube ad skipper (youtube.js; w 'y') and the one for other players (players.js; w 'p') report NUMBERS: ads seen, skipped, skip buttons pressed, overlays closed, dialogs removed, jumps, give-ups and the last problem in a few words. Never an address.
// The page of the tab goes along so that the app can drop the report of a private tab.
onMsg(function (m, sender) {
  if (!m || m.k !== 'yts' || !sender || !sender.tab) return undefined;
  function n(v) { v = v | 0; return v > 0 && v < 1000 ? v : 0; }
  skipReports++; markStats();
  // the page the tab is on; the FIRST page after a cold start (and a restored tab nobody navigated) loads before the extension knows it, so the top frame's own address stands in (found on the emulator 2026-11-14: every report was dropped as "private")
  var tabId = sender.tab.id, page = (tabId >= 0 && tabTop.get(tabId)) || (sender.frameId === 0 ? docOf(sender.url) : '');
  send({ k: 'yts', w: m.w === 'p' ? 'p' : 'y', a: n(m.a), s: n(m.s), c: n(m.c), o: n(m.o), d: n(m.d), f: n(m.f), g: n(m.g), r: String(m.r || '').slice(0, 60), p: String(page).slice(0, 300) }).catch(function () {});
  return undefined;
});

// YS1: seekbar.js (a tap on a video player's progress bar) reports NUMBERS: taps on a bar, how many the page answered itself, how many the script answered, how many it left alone, taps on a thin wide element inside a player that it did not know (u) with the element's tag and first class name (n: letters, digits and - _ . only), and the last reason in a few words.
// The page of the tab goes along so that the app can drop the report of a private tab. Never an address.
onMsg(function (m, sender) {
  if (!m || m.k !== 'sbk' || !sender || !sender.tab) return undefined;
  function n(v) { v = v | 0; return v > 0 && v < 1000 ? v : 0; }
  var tabId = sender.tab.id, page = (tabId >= 0 && tabTop.get(tabId)) || (sender.frameId === 0 ? docOf(sender.url) : '');
  send({ k: 'sbk', t: n(m.t), s: n(m.s), f: n(m.f), o: n(m.o), u: n(m.u), r: String(m.r || '').slice(0, 24), n: String(m.n || '').replace(/[^A-Za-z0-9_.-]/g, '').slice(0, 40), p: String(page).slice(0, 300) }).catch(function () {});
  return undefined;
});

// VC1 / LP1 (owner message 44): a tap or long press that lands inside a FRAME (the ad overlays of Google IMA lie over a player and take every touch) is invisible to the page above it. The frame's script says
// how big the frame is (it cannot see its own element); the top frame's script looks for a video that a frame of that size lies over (vfind.js covered()) and answers {video: true|false}. Only frames
// ask (frameId > 0), only the top frame (frameId 0) is asked, sizes are clamped. Nothing about the page leaves the tab.
onMsg(function (m, sender) {
  if (!m || m.k !== 'ft' || !sender || !sender.tab || !(sender.frameId > 0)) return undefined;
  var w = m.w | 0, h = m.h | 0;
  if (w < 40 || h < 30 || w > 5000 || h > 5000 || !browser.tabs || typeof browser.tabs.sendMessage !== 'function') return Promise.resolve({ video: false });
  // RW4: for a long press the top frame also names the film's web address (only http(s), clamped): the FRAME then sends the video menu itself, so it can still choose the panel instead
  return browser.tabs.sendMessage(sender.tab.id, { k: 'ftq', t: m.t === 'lp' ? 'lp' : 'tap', w: w, h: h }, { frameId: 0 }).then(function (r) {
    var src = (r && typeof r.src === 'string' && /^https?:\/\//i.test(r.src) && r.src.length <= 2000) ? r.src : '';
    return { video: !!(r && r.video), src: src };
  }, function () { return { video: false, src: '' }; });
});

// LAB2: a DEBUG build (flag 256 in the guard answer) asks every page for a page-health probe (vfind.js probe()): numbers only, clamped; the page of the tab goes along so that the app drops a private tab's.
onMsg(function (m, sender) {
  if (!m || m.k !== 'probe' || !sender || !sender.tab || sender.frameId !== 0) return undefined;
  function n(v) { v = v | 0; return v > 0 ? Math.min(v, 9999999) : 0; }
  var tabId = sender.tab.id, page = (tabId >= 0 && tabTop.get(tabId)) || docOf(sender.url);
  send({ k: 'probe', h: String(m.h || '').replace(/[^A-Za-z0-9.-]/g, '').slice(0, 60), t: n(m.t), im: n(m.im), ib: n(m.ib), iv: n(m.iv), fr: n(m.fr), vd: n(m.vd), vp: n(m.vp), hh: n(m.hh), ww: n(m.ww), iw: n(m.iw), sc: n(m.sc), nd: n(m.nd), rs: n(m.rs), rd: String(m.rd || '').replace(/[^a-z]/g, '').slice(0, 12), p: String(page).slice(0, 300) }).catch(function () {});
  return undefined;
});

// VP1 (owner message 49): player.js (the frame that has a full-screen film under Kestrel's own controls) tells the film's state (`vst`) and the taps on the picture (`vtap`): numbers only, clamped. The app
// answers with JSON: what the controls want done (c), whether they are shown (s), on = 0 when the controls are not Kestrel's here; the answer goes back to the frame that asked, so there is no second channel.
onMsg(function (m, sender) {
  if (!m || (m.k !== 'vst' && m.k !== 'vtap') || !sender || !sender.tab) return undefined;
  function n(v, lo, hi) { v = +v; return (v >= lo && v <= hi) ? v : lo; }
  var tabId = sender.tab.id, page = (tabId >= 0 && tabTop.get(tabId)) || docOf(sender.url);
  var o = m.k === 'vtap' ? { k: 'vtap', x: n(m.x, 0, 1000), pg: m.pg === 1 ? 1 : 0, ts: n(m.ts, 0, 4e12) } : {
    k: 'vst', t: n(m.t, 0, 1e10), d: (m.d === -1 || m.d === -2) ? m.d : n(m.d, 0, 1e10), b: n(m.b, 0, 1e10), pa: m.p === 1 ? 1 : 0, e: m.e === 1 ? 1 : 0, m: m.m === 1 ? 1 : 0, v: n(m.v, 0, 100),
    r: n(m.r, 0.1, 16), rs: n(m.rs, 0, 4), ms: m.ms === 1 ? 1 : 0, l: m.l === 1 ? 1 : 0, w: n(m.w, 0, 20000), h: n(m.h, 0, 20000), ak: n(m.ak, 0, 2000000000), aw: n(m.aw, 0, 1000), er: m.er === 1 ? 1 : 0,
    lt: n(m.lt, 0, 60000), pc: n(m.pc, 0, 60000), tf: n(m.tf, 0, 2000000000), df: n(m.df, 0, 2000000000), sh: m.sh === 1 ? 1 : 0 };   // ANS51e: lt = how late the page's own timer ran (ms), pc = the player script's own work in a report (ms), tf / df = frames shown / dropped by the film
  if (m.k === 'vst') {                                      // QL1: the page's OWN quality list (player.js asked quality.js): rows [id, label], the current pick and the family, cut to the same limits the app checks again (PageLevels)
    var qs = function (v, len) { return typeof v === 'string' ? v.replace(/[\u0000-\u001f<>]/g, ' ').slice(0, len) : ''; };
    if (Array.isArray(m.q)) {
      var rows = [];
      for (var qi = 0; qi < m.q.length && rows.length < 12; qi++) { var qr = m.q[qi]; if (Array.isArray(qr) && typeof qr[0] === 'string' && /^[A-Za-z0-9_.:-]{1,24}$/.test(qr[0])) rows.push([qr[0], qs(qr[1], 22)]); }
      if (rows.length) o.q = rows;
    }
    if (typeof m.qc === 'string') o.qc = qs(m.qc, 24);
    if (typeof m.qf === 'string' && /^[a-z]{2,8}$/.test(m.qf)) o.qf = m.qf;
  }
  o.p = String(page).slice(0, 300);                       // (`p` is the page's address in every message the app gets; the film's PAUSED flag is `pa`: lab run 43776782679 found the app reading the address as "not paused" for ever)
  return send(o, tabId).then(function (r) { try { return r ? JSON.parse(r) : undefined; } catch (e) { return undefined; } }, function () { return undefined; });
});

// ANS54e (owner message 54): the page gate asks whether Kestrel's own player takes the film the person pressed (content.js checked the numbers and the address). The app answers {h: 1} when it started its own player; the top
// page of the tab and the frame the film is in (the document of an embedded player) go along so that the app can pick the stream THAT frame asked for. No answer, or anything else: {h: 0}, the page plays the film itself.
onMsg(function (m, sender) {
  if (!m || m.k !== 'vhand' || !sender || !sender.tab) return undefined;
  function n(v, hi) { v = +v; return (v >= 0 && v <= hi) ? v : 0; }
  var tabId = sender.tab.id, page = (tabId >= 0 && tabTop.get(tabId)) || (sender.frameId === 0 ? docOf(sender.url) : ''), frame = sender.frameId === 0 ? '' : docOf(sender.url);
  var o = { k: 'vh', y: (m.y === 'press' || m.y === 'kestrel') ? m.y : 'play', s: (typeof m.s === 'string' && /^https?:\/\//i.test(m.s) && m.s.length <= 2000) ? m.s : '', b: m.b === 1 ? 1 : 0,
    m: String(m.m || '').replace(/[^A-Za-z0-9\/.+;=, -]/g, '').slice(0, 60), l: m.l === 1 ? 1 : 0, w: Math.round(n(m.w, 20000)), h: Math.round(n(m.h, 20000)), t: n(m.t, 1e7), d: n(m.d, 1e7),
    p: String(page).slice(0, 300), f: String(frame).slice(0, 2000),       // (the frame is matched against the sniffed streams of that frame, whose address is not cut at 300: knownIn compares them whole)
    tp: sender.frameId === 0 ? 1 : 0, g: null, a: m.a === 1 ? 1 : 0 };      // ANS61: a = the page's own player says an advertisement plays (an ad-state class, gate-main.js adNow)                          // ANS55f: tp = the film is in the top document (a frame's box cannot be placed on the page); g = its box, eleven numbers (the content script checked their ranges)
  if (Array.isArray(m.g) && m.g.length === 11) { var g = [], j, v; for (j = 0; j < 11; j++) { v = +m.g[j]; if (!isFinite(v)) { g = null; break; } g.push(v); } o.g = g; }
  function ask() { return send(o, tabId).then(function (r) { try { var j = r ? JSON.parse(r) : null; return { h: (j && j.h === 1) ? 1 : 0 }; } catch (e) { return { h: 0 }; } }, function () { return { h: 0 }; }); }
  // VF1d: a film in a FRAME. The numbers the frame sent are relative to the frame; the top page says where the frame's content box is (content.js `fbox`) and the two are joined into the box of the film in the
  // page, `fb` = 1 tells the app that this box is already the page's. The film must lie inside the frame's box (a film cut off by the frame is not placed); no answer, no box, no `fb`: the page's own player plays it.
  if (sender.frameId !== 0 && o.g) {
    if (tabId < 0 || !browser.tabs || typeof browser.tabs.sendMessage !== 'function') { o.g = null; o.fb = 0; return ask(); }
    return browser.tabs.sendMessage(tabId, { k: 'fbox', u: String(sender.url || '').slice(0, 2000) }, { frameId: 0 }).then(function (r) {
      o.g = frameBox(o.g, r && r.b); o.fb = o.g ? 1 : 0;
      return ask();
    }, function () { o.g = null; o.fb = 0; return ask(); });
  }
  return ask();
});
// VF2a: the page gate holds a muted autoplay video closed (owner: no video starts by itself). A site's pre-roll ad is such a video, and its page waits for the video to end or fail: held closed it does neither and the
// ad overlay covers the film for ever. content.js relays the gate's question "would the lists cancel this file?"; the answer is exactly what the request judge would say for a media request of this page (Shields up, the
// lists loaded, the site's mode ON). Only {b: 1} lets the gate open the element, and then the engine's request is cancelled like any other blocked ad file (no data), and the page sees the error and goes on.
onMsg(function (m, sender) {
  if (!m || m.k !== 'adq' || !sender || !sender.tab) return undefined;
  var url = (typeof m.u === 'string' && /^https?:\/\//i.test(m.u) && m.u.length <= 4000) ? m.u : '';
  var tabId = sender.tab.id, page = (tabId >= 0 && tabTop.get(tabId)) || (sender.frameId === 0 ? docOf(sender.url) : '');
  var host = (url && page) ? pageHost(page) : '';
  if (!host) return Promise.resolve({ b: 0 });
  function judge(mode) {
    if (mode !== MODE_ON || engine === null || engineOff) return { b: 0 };
    try { var v = engine.check(url, host, E.typeMask('media')); if ((v & 1) !== 0) { vgt.listed++; markStats(); return { b: 1 }; } } catch (e) { /* fail closed: the element stays held */ }
    return { b: 0 };
  }
  var mode = cfgMode.get(host);
  return mode === undefined ? askCfg(host).then(judge, function () { return { b: 0 }; }) : Promise.resolve(judge(mode));
});
// VF1d: the film's box inside the frame (fg: the gate's eleven numbers, relative to the frame's viewport) and the frame's content box in the top page (tb: the same eleven numbers) make the film's box in the top
// page: its place plus the frame's, the page's viewport numbers from the top page, a box that does not follow the page's scroll if either does. null when something does not add up.
function frameBox(fg, tb) {
  if (!fg || !tb || !Array.isArray(tb) || tb.length !== 11) return null;
  var i, t = [];
  for (i = 0; i < 11; i++) { var x = +tb[i]; if (!isFinite(x)) return null; t.push(x); }
  if (t[2] < 1 || t[3] < 1) return null;
  var w = fg[2], h = fg[3];
  if (fg[0] < -2 || fg[1] < -2 || fg[0] + w > t[2] + 2 || fg[1] + h > t[3] + 2) return null;                  // not inside the frame: scrolled or cut off
  function r2(q) { return Math.round(q * 100) / 100; }
  return [r2(t[0] + fg[0]), r2(t[1] + fg[1]), w, h, t[4], t[5], t[6], t[7], t[8], t[9], (fg[10] || t[10]) ? 1 : 0];
}

// FB4: turn.js (top frame only) tells the viewport the engine gave a full-screen page, in device pixels: numbers only, clamped; the app compares it with its view and gives the engine a real size change when they differ.
onMsg(function (m, sender) {
  if (!m || m.k !== 'vpt' || !sender || !sender.tab || sender.frameId !== 0) return undefined;
  function n(v) { v = v | 0; return v > 0 && v < 20000 ? v : 0; }
  var tabId = sender.tab.id, page = (tabId >= 0 && tabTop.get(tabId)) || docOf(sender.url);
  send({ k: 'vpt', w: n(m.w), h: n(m.h), f: m.f === 1 ? 1 : 0, p: String(page).slice(0, 300) }, tabId).catch(function () {});
  return undefined;
});

// VC1: videobar.js reports what Kestrel's own video bar did: it was shown (e 'shown'), the page had controls of its own (e 'own'), the person used it (e 'act', a = play, pause, seek, mute, full); FB2: turn.js reports a
// turn of the screen (e 'turn', a = played | skipped | none, n = videos). Numbers
// and a few words, never an address; the page of the tab goes along so that the app can drop the report of a private tab.
onMsg(function (m, sender) {
  if (!m || m.k !== 'vbk' || !sender || !sender.tab) return undefined;
  var tabId = sender.tab.id, page = (tabId >= 0 && tabTop.get(tabId)) || (sender.frameId === 0 ? docOf(sender.url) : '');
  var e = m.e === 'shown' || m.e === 'own' || m.e === 'act' || m.e === 'turn' || m.e === 'deco' ? m.e : '';
  var a = /^(play|pause|seek|mute|full|played|skipped|none|bar|cap|off|back|scroll)$/.test(String(m.a || '')) ? String(m.a) : '';
  var n = Math.max(0, Math.min(99, m.n | 0));                    // (turn.js: how many videos a turn of the screen paused)
  if (e) send({ k: 'vbk', e: e, a: a, n: n, p: String(page).slice(0, 300) }).catch(function () {});
  return undefined;
});

// RX4-M0a: content.js reports how a playing video did since its last look: frames shown, dropped, corrupted, seconds, picture size (numbers only). The top page of the tab goes along so that the app can drop the
// numbers of a private tab; the address of the video itself never leaves the page.
onMsg(function (m, sender) {
  if (!m || m.k !== 'vq' || !sender || !sender.tab) return undefined;
  function n(v, max) { v = v | 0; return v > 0 && v <= max ? v : 0; }
  var tabId = sender.tab.id, page = (tabId >= 0 && tabTop.get(tabId)) || (sender.frameId === 0 ? docOf(sender.url) : '');
  send({ k: 'vq', t: n(m.t, 20000), d: n(m.d, 20000), c: n(m.c, 20000), s: n(m.s, 600), w: n(m.w, 20000), h: n(m.h, 20000), p: String(page).slice(0, 300) }).catch(function () {});
  return undefined;
});

// RX4-M0e: content.js (top frame, only while the Settings switch "Measure scrolling on real pages" is on, flag 32) reports one scroll burst as numbers: frames, gaps over 50 ms, gaps over 100 ms, the longest gap.
onMsg(function (m, sender) {
  if (!m || m.k !== 'sg' || !sender || !sender.tab || sender.frameId !== 0) return undefined;
  function n(v, max) { v = v | 0; return v > 0 && v <= max ? v : 0; }
  var tabId = sender.tab.id, page = (tabId >= 0 && tabTop.get(tabId)) || docOf(sender.url);
  send({ k: 'sg', n: n(m.n, 5000), a: n(m.a, 5000), b: n(m.b, 5000), mx: n(m.mx, 10000), p: String(page).slice(0, 300) }).catch(function () {});
  return undefined;
});

// LV1: the app stopped this page while it was loading and laid Home over it: only pictures are missing (w = 1, they are asked for again in place), or more (w = 0, it is loaded again); w = 2: the pictures have all come.
onMsg(function (m, sender) {
  if (!m || m.k !== 'ct' || !sender || !sender.tab || sender.frameId !== 0) return undefined;
  send({ k: 'ct', p: String(m.p || '').slice(0, 4000), w: m.w === 1 || m.w === 2 ? m.w : 0 }, sender.tab.id).catch(function () {});
  return undefined;
});
// LV1: a page that lacks only pictures has become "visible": does the person see it again (then it asks for them), or is another page on its way over it? Only the app knows.
onMsg(function (m, sender) {
  if (!m || m.k !== 'cv' || !sender || !sender.tab || sender.frameId !== 0) return undefined;
  return send({ k: 'cv', p: String(m.p || '').slice(0, 4000) }, sender.tab.id).then(function (r) { return r === '1' ? 1 : 0; }, function () { return 0; });
});

// RX3-BK1: what kind of show a Back / Forward was (content.js, top frame): kept by the engine or loaded again, what the page's file cost, where the page was. Numbers and the address; nothing else.
onMsg(function (m, sender) {
  if (!m || m.k !== 'bf' || !sender || !sender.tab || sender.frameId !== 0) return undefined;
  send({ k: 'bf', p: String(m.p || '').slice(0, 4000), ps: m.ps ? 1 : 0, nt: String(m.nt || '').slice(0, 20), ts: Math.max(0, m.ts | 0), y: Math.max(0, Math.round(m.y) || 0), c: m.c === 1 || m.c === 2 || m.c === 3 ? m.c : 0 }, sender.tab.id).catch(function () {});
  // SPD2 review (2026-12-22), a gap since CPF1 F1 (alpha161): Back from a Shields-off site to a page the engine had kept makes no main_frame request, so the tab stayed "Shields-off": what the restored page loaded from
  // then on (ads that refresh, more of an endless list) was not judged until its next real load. The restored page says so itself, here: its tab gets its listener back at once and the app is asked about its site.
  if (m.ps && offTabs.has(sender.tab.id)) {
    var bt = sender.tab.id, bu = docOf(sender.url || m.p), bh = pageHost(bu);
    if (bh && bh !== offTabs.get(bt)) { tabTop.delete(bt); tabTop.set(bt, bu); tabNavigates(bt); askCfg(bh); }
  }
  return undefined;
});

// PERF14: does the person want Instant Back (Settings > Instant Back, the app's 7th answer field)? content.js asks once per page and keeps the answer, because the stop of a leaving page must be decided in the click itself.
onMsg(function (m, sender) {
  if (!m || m.k !== 'bkm' || !sender || !sender.tab || sender.frameId !== 0) return undefined;
  return Promise.resolve(bkMode);                                  // IB2: 2 = the helper extension (kestrel-back) does it at the engine's own moment: the page's script does not stop anything
});

// PERF13: the engine's own verdict at the moment a page is left (content.js `pagehide`, top frame): kept by the back/forward cache (ps 1) or refused (0), and how far the page had loaded (rs 0 loading, 1 interactive, 2 complete). Numbers and the address.
onMsg(function (m, sender) {
  if (!m || m.k !== 'ph' || !sender || !sender.tab || sender.frameId !== 0) return undefined;
  send({ k: 'ph', p: String(m.p || '').slice(0, 600), ps: m.ps ? 1 : 0, rs: Math.max(0, Math.min(2, m.rs | 0)), st: Math.max(0, Math.min(2, m.st | 0)) }, sender.tab.id).catch(function () {});
  return undefined;
});

// EX-15: the page's content script names an origin the owner is likely to open next (a link the finger touches, a top search result); the app decides (switch, private tab, Data saver, rate) and opens
// the connection through the engine. Nothing is fetched here. The message names the page so the app can tell a private tab from a normal one.
onMsg(function (m, sender) {
  if (!m || m.k !== 'warm' || !sender || !sender.tab || typeof m.o !== 'string' || m.o.indexOf('https://') !== 0) return undefined;
  send({ k: 'warm', o: m.o.slice(0, 300), p: String(m.p || '').slice(0, 600), w: m.w === 'result' ? 'result' : 'touch' }, sender.tab.id).catch(function () {});
  return undefined;
});
