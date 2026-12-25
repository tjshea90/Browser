// CPF2: the extension's half of quietwipe-main.js, on the same sites only. The background page says when the answer to a log-out has arrived (`on` 1: the page answers localStorage from memory from now on; the
// answer to this message is the sign that it does) and when the engine's wipe is over (`on` 0: how many calls were answered and how many writes were kept, two numbers for the diagnostics).
// A private tab and a normal one have different stores: a message that is not about this tab's kind is not for it.
(function () {
  'use strict';
  var pv = false, top = window === window.top;                     // every frame does it; the page itself answers for all (they share one thread)
  try { pv = browser.extension.inIncognitoContext === true; } catch (e) { /* not private */ }
  browser.runtime.onMessage.addListener(function (m) {
    if (!m || m.k !== 'qw' || (m.pv === 1) !== pv) return undefined;
    if (m.on === 1) { document.dispatchEvent(new CustomEvent('kestrel-qw-1')); return top ? Promise.resolve(1) : undefined; }
    var sum = '';
    function got(e) { sum = String(e.detail || '').slice(0, 24); }
    document.addEventListener('kestrel-qw-n', got, true);
    document.dispatchEvent(new CustomEvent('kestrel-qw-0'));
    document.removeEventListener('kestrel-qw-n', got, true);
    return top ? Promise.resolve(sum) : undefined;
  });
})();
