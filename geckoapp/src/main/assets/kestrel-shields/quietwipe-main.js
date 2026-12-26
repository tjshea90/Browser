// CPF2 (owner 2026-12-25: "the browser has trouble logging out of claude.ai website. It freezes and I have to close and reopen the browser"; research/CPF2_CLAUDE_LOGOUT_FREEZE_2026-12-25.md).
// The answer to claude.ai's log-out tells the engine to wipe what the site keeps (Clear-Site-Data: "storage"). While the engine wipes, a page of the site that touches localStorage STOPS until the wipe is over,
// and the wipe waits for that same page (its private files, its open database), or for a busy tab or worker of the site: up to 50 s, with every tab of the page process standing still.
// This file sleeps until the background page says that such an answer has arrived (event ON, through quietwipe.js), and only on the sites in the manifest. From then until the wipe is over (OFF):
//  - localStorage answers from memory, as the wiped store it is about to be: empty, plus what the page itself writes meanwhile;
//  - at OFF the page has the real localStorage back, and what is left of its own writes is written there. That is what the engine gives such a page too (its call waits, then runs on the empty store), without the
//    waiting. Not covered, the engine's own way as before: `x.name` on an object that a script kept from before, a method it bound before, and a page that starts while the wipe runs. A page that is left before the
//    wipe is over loses what it wrote during it, and what a page writes between ON and the engine's own "let go" (well under a second) is kept, where the engine would have wiped it. The wipe itself is the engine's own, whole and unchanged. sessionStorage is never touched here: it does not wait.
(function () {
  'use strict';
  var ON = 'kestrel-qw-1', OFF = 'kestrel-qw-0', SUM = 'kestrel-qw-n', HERE = 'kestrel-qw-here', MAX_MS = 120000;
  if (!document.dispatchEvent(new CustomEvent(HERE, { cancelable: true }))) return; // the engine gives a page that is already open a second copy when the extension is updated: one is enough
  document.addEventListener(HERE, function (e) { e.preventDefault(); }, true);
  var P = Storage.prototype, OWN = Object.getOwnPropertyDescriptor(window, 'localStorage'), METHODS = ['getItem', 'setItem', 'removeItem', 'clear', 'key'];
  var now = null;                                                  // what is on while a wipe runs, else null

  function begin() {
    if (now) return;
    var real, win = Object.getOwnPropertyDescriptor(window, 'localStorage'), was = {}, map = new Map(), gone = new Set(), all = false, calls = 0, over = false, face, i;
    try { real = OWN.get.call(window); } catch (e) { return; }     // storage is off for this page
    if (!real) return;
    if (!win || win.get !== OWN.get || !win.configurable) win = null; // the page has put something of its own there: that stays
    for (i = 0; i < METHODS.length; i++) was[METHODS[i]] = Object.getOwnPropertyDescriptor(P, METHODS[i]);
    was.length = Object.getOwnPropertyDescriptor(P, 'length');
    function mine(o) { return !over && (o === real || o === face); }
    function own(o) { return o === face ? real : o; }              // a script may keep one of these functions: once the wipe is over it does what the engine's own does
    function put(k, v) { map.set(k, v); gone.delete(k); }          // map, gone and all = what is left of the page's writes: written to the real store at the end
    function drop(k) { map.delete(k); gone.add(k); }
    // too few arguments: the engine's own function throws its own error, before it touches the store
    var quiet = {
      getItem: function getItem(k) { if (!mine(this) || arguments.length < 1) return was.getItem.value.apply(own(this), arguments); calls++; k = String(k); return map.has(k) ? map.get(k) : null; },
      setItem: function setItem(k, v) { if (!mine(this) || arguments.length < 2) return was.setItem.value.apply(own(this), arguments); calls++; put(String(k), String(v)); },
      removeItem: function removeItem(k) { if (!mine(this) || arguments.length < 1) return was.removeItem.value.apply(own(this), arguments); calls++; drop(String(k)); },
      clear: function clear() { if (!mine(this)) return was.clear.value.apply(own(this), arguments); calls++; map.clear(); gone.clear(); all = true; },
      key: function key(n) { if (!mine(this) || arguments.length < 1) return was.key.value.apply(own(this), arguments); calls++; var a = Array.from(map.keys()), at = n >>> 0; return at < a.length ? a[at] : null; }
    };
    // `localStorage.name`, `localStorage[name] = v`, `name in localStorage`, `Object.keys(localStorage)`: the page's own `localStorage` becomes this face for the time (its target is empty: the real store is not
    // asked). A script that kept the face has the real store behind it as soon as the wipe is over.
    face = new Proxy(Object.create(P), {
      get: function (t, k) {
        if (over) { var r = real[k]; return typeof r === 'function' ? r.bind(real) : r; }
        if (typeof k === 'symbol' || k in P) return k === 'length' ? map.size : P[k];
        calls++; return map.has(k) ? map.get(k) : undefined;
      },
      set: function (t, k, v) { if (over) { real[k] = v; return true; } if (typeof k === 'symbol' || k in P) return true; calls++; put(k, String(v)); return true; },
      has: function (t, k) { return over ? k in real : (typeof k !== 'symbol' && map.has(k)) || k in P; },
      deleteProperty: function (t, k) { if (over) return delete real[k]; if (typeof k !== 'symbol') { calls++; drop(k); } return true; },
      ownKeys: function () { if (over) return Reflect.ownKeys(real); calls++; return Array.from(map.keys()); },
      getOwnPropertyDescriptor: function (t, k) {
        if (over) return Object.getOwnPropertyDescriptor(real, k);
        return typeof k !== 'symbol' && map.has(k) ? { value: map.get(k), writable: true, enumerable: true, configurable: true } : undefined;
      },
      defineProperty: function (t, k, d) { if (over) return Reflect.defineProperty(real, k, d); if (typeof k !== 'symbol' && d && 'value' in d) { calls++; put(k, String(d.value)); } return true; }
    });
    try {
      for (i = 0; i < METHODS.length; i++) Object.defineProperty(P, METHODS[i], { value: quiet[METHODS[i]], writable: true, enumerable: was[METHODS[i]].enumerable, configurable: true });
      Object.defineProperty(P, 'length', { get: function () { if (!mine(this)) return was.length.get.call(own(this)); calls++; return map.size; }, enumerable: was.length.enumerable, configurable: true });
      if (win) Object.defineProperty(window, 'localStorage', { get: function () { return over ? real : face; }, set: win.set, enumerable: win.enumerable, configurable: true });
    } catch (e) { /* what could be changed is put back at the end */ }
    now = {
      timer: setTimeout(function () { finish(true); }, MAX_MS),    // the word that it is over never came: the page gets its own store back
      end: function (write) {
        var n = Object.keys(was), kept = map.size + gone.size + (all ? 1 : 0), j;
        over = true;
        for (j = 0; j < n.length; j++) try { Object.defineProperty(P, n[j], was[n[j]]); } catch (e) { /* next */ }
        if (win) try { Object.defineProperty(window, 'localStorage', win); } catch (e) { /* next */ }
        if (write) try {
          if (all) real.clear();
          gone.forEach(function (k) { real.removeItem(k); });
          map.forEach(function (v, k) { try { real.setItem(k, v); } catch (e) { /* full: as if the page had met it */ } });
        } catch (e) { /* storage went away */ }
        return calls + ',' + kept;
      }
    };
    window.addEventListener('pagehide', left, true);
  }
  function finish(write) {
    if (!now) return '';
    var o = now; now = null;
    clearTimeout(o.timer); window.removeEventListener('pagehide', left, true);
    return o.end(write);
  }
  function left() { finish(false); }                               // the page goes before the wipe is over: writing now would wait for it
  document.addEventListener(ON, begin, true);
  document.addEventListener(OFF, function () { var s = finish(true); document.dispatchEvent(new CustomEvent(SUM, { detail: s })); }, true);
})();
