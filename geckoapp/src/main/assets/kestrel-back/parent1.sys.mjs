/* IB2: the parent half of child2.sys.mjs. It does nothing until a page that is being left says that it had requests open, or has started a new one. Then, and only then, the next page's answer is held for a moment (at most HOLD_MS) while the
 * old page cancels what it has open, so that the engine's second look finds nothing and keeps the page. Only for an answer that will really replace the page: a web page, not a download, a redirect or an empty answer. */
import { clearTimeout, setTimeout } from 'resource://gre/modules/Timer.sys.mjs';

const TOPICS = ['http-on-examine-response', 'http-on-examine-cached-response', 'http-on-examine-merged-response'];
const HOLD_MS = 150, KEEP_MS = 30000;
const busy = new Map();                   // browsing context id -> { actor, timer }

const watcher = {
  observe(subject) {
    try {
      const ch = subject.QueryInterface(Ci.nsIHttpChannel), info = ch.loadInfo;
      if (info.externalContentPolicyType !== Ci.nsIContentPolicy.TYPE_DOCUMENT) return;
      const id = info.browsingContextID, b = busy.get(id);
      if (!b || !replaces(ch)) return;
      drop(id);
      let held = true;
      const go = () => { if (held) { held = false; clearTimeout(timer); ch.resume(); } };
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

function drop(id) {
  const b = busy.get(id);
  if (!b) return;
  clearTimeout(b.timer);
  busy.delete(id);
  if (!busy.size) for (const t of TOPICS) Services.obs.removeObserver(watcher, t);
}

export class KestrelBackParent extends JSWindowActorParent {
  receiveMessage(msg) {
    if (msg.name !== 'KestrelBack:Busy') return;
    const id = this.browsingContext && this.browsingContext.id;
    if (!id) return;
    drop(id);
    if (!busy.size) for (const t of TOPICS) Services.obs.addObserver(watcher, t);
    busy.set(id, { actor: this, timer: setTimeout(() => drop(id), KEEP_MS) });
  }
  didDestroy() {
    for (const [id, b] of busy) if (b.actor === this) drop(id);
  }
}
