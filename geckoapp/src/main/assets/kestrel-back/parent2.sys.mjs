/* IB2: the parent half of child2.sys.mjs. It does nothing until a page that is being left says that it had requests open, or has started a new one (or, LV1, that it lay at rest behind the Home screen: see wake). Then, and only then, the next page's answer is held for a moment (at most HOLD_MS) while the
 * old page cancels what it has open, so that the engine's second look finds nothing and keeps the page. Only for an answer that will really replace the page: a web page, not a download, a redirect or an empty answer. */
import { clearTimeout, setTimeout } from 'resource://gre/modules/Timer.sys.mjs';

const TOPICS = ['http-on-examine-response', 'http-on-examine-cached-response', 'http-on-examine-merged-response'];
const HOLD_MS = 150, KEEP_MS = 30000;
const busy = new Map();                   // browsing context id -> { actor, timer }
const rest = new Map();                   // LV1: the same for a page that lay at rest behind Kestrel's Home screen when the next page was asked for

const watcher = {
  observe(subject) {
    try {
      const ch = subject.QueryInterface(Ci.nsIHttpChannel), info = ch.loadInfo;
      if (info.externalContentPolicyType !== Ci.nsIContentPolicy.TYPE_DOCUMENT) return;
      const id = info.browsingContextID, b = busy.get(id), view = rest.has(id) && arrives(ch) ? inFront(id) : null;
      if (!b || !replaces(ch)) { wake(view); return; }
      drop(id);
      let held = true;
      const go = () => { if (held) { held = false; clearTimeout(timer); ch.resume(); wake(view); } };
      ch.suspend();
      const timer = setTimeout(go, HOLD_MS);
      b.actor.sendQuery('KestrelBack:Quiet').then(go, go);
    } catch (e) { /* the page loads as always */ }
  },
};

function replaces(ch) {
  const s = ch.responseStatus;
  if (s === 204 || s === 205 || (s >= 300 && s < 400)) return false;
  let type = '', how = '';
  try { type = ch.getResponseHeader('content-type'); } catch (e) { /* none */ }
  try { how = ch.getResponseHeader('content-disposition'); } catch (e) { /* none */ }
  return /^\s*(?:text\/html|application\/xhtml)/i.test(type) && !/^\s*attachment/i.test(how);
}

/** LV1: an answer that brings a page of any kind (not a redirect, an empty answer or a download; a stored copy that is still good is announced once more when it is ready). */
function arrives(ch) {
  const s = ch.responseStatus;
  if (s === 204 || s === 205 || (s >= 300 && s < 400)) return false;
  let how = '';
  try { how = ch.getResponseHeader('content-disposition'); } catch (e) { /* none */ }
  return !/^\s*attachment/i.test(how);
}

/** LV1: the view of the page that lay at rest, if it is the one in front: the app marks that with the high rank it gives to the page behind Home, and takes it away when another tab comes to the front. */
function inFront(id) {
  const { actor } = rest.get(id);
  drop(id, rest);
  try {
    const view = actor.browsingContext.top.embedderElement;
    return view.frameLoader.remoteTab.priorityHint ? view : null;
  } catch (e) { return null; }
}

/**
 * LV1: the page asked for from the Home screen is here: its tab becomes active now, so that the page is born in an active tab, and not a moment later when the app hears of it (the app says the same again then). In a turn of its
 * own: the engine decides first whether it keeps the old page, and gives the view to the new one.
 */
function wake(view) {
  if (view) Services.tm.dispatchToMainThread(() => { try { view.docShellIsActive = true; } catch (e) { /* the app does it when the page has landed */ } });
}

function drop(id, map = busy) {
  const b = map.get(id);
  if (!b) return;
  clearTimeout(b.timer);
  map.delete(id);
  if (!busy.size && !rest.size) for (const t of TOPICS) Services.obs.removeObserver(watcher, t);
}

export class KestrelBackParent extends JSWindowActorParent {
  receiveMessage(msg) {
    const map = msg.name === 'KestrelBack:Busy' ? busy : (msg.name === 'KestrelBack:Rest' ? rest : null);
    const id = map && this.browsingContext && this.browsingContext.id;
    if (!id) return;
    drop(id, map);
    if (!busy.size && !rest.size) for (const t of TOPICS) Services.obs.addObserver(watcher, t);
    map.set(id, { actor: this, timer: setTimeout(() => drop(id, map), KEEP_MS) });
  }
  didDestroy() {
    for (const map of [busy, rest]) for (const [id, b] of map) if (b.actor === this) drop(id, map);
  }
}
