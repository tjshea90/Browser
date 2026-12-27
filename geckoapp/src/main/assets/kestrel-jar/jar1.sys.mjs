/* ACC1: a download from an added account must carry that account's login. GeckoView's own fetch (GeckoWebExecutor) knows only the ordinary login and the private one. So the app sends such a request WITHOUT any login
 * (FETCH_FLAGS_ANONYMOUS) and with a mark, a random word it has told this script one moment before ("Kestrel:Jar"). Here the request is seen before the engine adds cookies: the mark comes off, the request is put into the
 * account's own context, and the engine does the rest, redirects included. If anything here fails the request goes out with no login at all, never with another account's.
 * A mark works once, only for a request of the app itself (never a page's), and for a minute at most; nobody listens to the network while no mark is open. */
import { EventDispatcher } from 'resource://gre/modules/Messaging.sys.mjs';
import { clearTimeout, setTimeout } from 'resource://gre/modules/Timer.sys.mjs';

const TOPIC = 'http-on-opening-request', MARK = 'X-Kestrel-Jar', KEEP_MS = 60000;
const open = new Map();                   // mark -> { context, timer }
let started = false;

const watcher = {
  observe(subject) {
    let mark = '';
    const ch = subject.QueryInterface(Ci.nsIHttpChannel);
    try { mark = ch.getRequestHeader(MARK); } catch (e) { return; }           // every other request
    const info = ch.loadInfo;
    if (!info.triggeringPrincipal || !info.triggeringPrincipal.isSystemPrincipal) return;
    ch.setRequestHeader(MARK, '', false);
    const o = open.get(mark);
    if (!o) return;                                                           // (goes on without a login)
    drop(mark);
    info.originAttributes = { geckoViewSessionContextId: o.context };
    ch.loadFlags &= ~Ci.nsIRequest.LOAD_ANONYMOUS;                            // last: whatever failed above leaves the request without a login
  },
};

function drop(mark) {
  const o = open.get(mark);
  if (!o) return;
  clearTimeout(o.timer); open.delete(mark);
  if (!open.size) Services.obs.removeObserver(watcher, TOPIC);
}

const listener = {
  onEvent(event, data, callback) {
    const mark = String(data.mark), context = String(data.context);
    if (!/^gvctx[0-9a-f]+$/.test(context) || mark.length < 16) { callback.onError('bad request'); return; }
    if (!open.size) Services.obs.addObserver(watcher, TOPIC);
    open.set(mark, { context, timer: setTimeout(() => drop(mark), KEEP_MS) });
    callback.onSuccess(true);
  },
};

export function start() {
  if (started) return;
  started = true;
  EventDispatcher.instance.registerListener(listener, ['Kestrel:Jar']);
}
