/* IB2 (owner message 2026-12-24T05:45Z, "keep entire websites fully in cache so when I press back it immediately brings up the fully functional prior webpage").
 *
 * The engine keeps the page that is being left, whole and alive, for Back. It decides that twice, and both times one open request of the page (a chat socket, a poll, a late advert) is enough to refuse it for good:
 *   1. when the page is left (nsDocShell::InternalLoad): it asks "is a request open?" FIRST and cancels all of the page's requests itself a moment LATER, in the same call;
 *   2. when the next page's first bytes arrive (CanonicalBrowsingContext::AllowedInBFCache): the old page has been running all that time (1 to 3 s on a phone's hotspot) and may have asked for something new.
 * For 1 this script swaps the two steps: in `beforeunload`, which the engine sends right before its question, it makes the call the engine is about to make (nsIDocumentLoader.stop). One difference on purpose: the engine
 * says "navigation" as the reason and a page's XMLHttpRequest is then told nothing at all (Bug 1505389); this page will come back, so its scripts must hear that the request ended, or they would wait for it for ever.
 * For 2 it watches the page that is being left; only if that page does start a new request, the parent half (parent1.sys.mjs) asks this script, at the moment the next page has answered, to cancel what is open.
 * So nothing is cancelled that the engine would not have cancelled itself, a page that stays (the link was a download, the answer was empty) keeps its new requests, and a page without open requests costs nothing.
 * It listens outside the page (the engine's own actor mechanism): the page and the parent process see no `beforeunload` listener, so Back never has to wait for the page. No page content is read.
 * research/IB2_INSTANT_BACK_TWO_PAGES_2026-12-24.md
 */
import { setTimeout } from 'resource://gre/modules/Timer.sys.mjs';

const STAYS = /^(?:https?|blob|data|about|file|javascript):$/;
const LOOK_MS = 120, LOOKS = 250;        // one look every 120 ms, 30 s at most
const FAVICON = Ci.nsIContentPolicy.TYPE_INTERNAL_IMAGE_FAVICON, EVENTS = Ci.nsIContentPolicy.TYPE_INTERNAL_EVENTSOURCE;

export class KestrelBackChild extends JSWindowActorChild {
  handleEvent(event) {
    try {
      if (event.type !== 'beforeunload' || event.defaultPrevented || event.returnValue) return;   // the page may be about to ask "leave this page?": the person may stay
      const shell = this.docShell, doc = this.document;
      if (!shell || !doc) return;
      const el = doc.activeElement;
      if (el && el.localName === 'a' && el.protocol && !STAYS.test(el.protocol)) return;            // mailto:, tel:, intent: ... hand over to another app: the page stays, the engine cancels nothing
      if (this.open().list.some(([, r]) => r instanceof Ci.nsIChannel && r.loadInfo && r.loadInfo.internalContentPolicyType === EVENTS)) return;   // live messages (EventSource): once cancelled the page can never start them again by itself, so such a page is better loaded again, as always
      shell.QueryInterface(Ci.nsIDocumentLoader).nsIDocumentLoader.stop();
      this.watch(LOOKS);
    } catch (e) { /* the engine then decides as it always did */ }
  }

  /** Looks at the page that is being left until it is gone; the first new request it starts is told to the parent half, once. */
  watch(looks) {
    const mine = this.turn = (this.turn || 0) + 1;                                                // a second tap starts a new watch: the old one ends
    const look = () => {
      try {
        if (mine !== this.turn || --looks < 0) return;
        const open = this.open();
        if (!open.next) return;                                                                   // no page is on its way any more: the old one is gone, or it stays
        if (open.list.length) { this.sendAsyncMessage('KestrelBack:Busy'); return; }
        setTimeout(look, LOOK_MS);
      } catch (e) { /* the page is gone */ }
    };
    setTimeout(look, LOOK_MS);
  }

  /** The requests the page and its frames have open, without the next page itself (`next`) and without site icons, as the engine counts them. */
  open() {
    const list = [], shells = this.docShell.getAllDocShellsInSubtree(Ci.nsIDocShellTreeItem.typeAll, Ci.nsIDocShell.ENUMERATE_FORWARDS);
    let next = false;
    for (const s of shells) {
      const group = s.QueryInterface(Ci.nsIDocumentLoader).loadGroup;
      for (const r of group.requests) {
        r.QueryInterface(Ci.nsIRequest);
        const ch = r instanceof Ci.nsIChannel ? r : null;
        if (ch && s === this.docShell && (ch.loadFlags & Ci.nsIChannel.LOAD_DOCUMENT_URI)) { next = true; continue; }
        if (ch && ch.loadInfo && ch.loadInfo.internalContentPolicyType === FAVICON) continue;
        list.push([group, r]);
      }
    }
    return { next, list };
  }

  receiveMessage(msg) {
    if (msg.name !== 'KestrelBack:Quiet') return undefined;
    try {
      const open = this.open();
      if (open.next) for (const [group, r] of open.list) {
        r.cancel(Cr.NS_BINDING_ABORTED);
        try { group.removeRequest(r, null, Cr.NS_BINDING_ABORTED); } catch (e) { /* it took itself out */ }
      }
    } catch (e) { /* the page is gone */ }
    return true;
  }
}
