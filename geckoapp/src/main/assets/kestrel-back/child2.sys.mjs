/* IB2 (owner message 2026-12-24T05:45Z, "keep entire websites fully in cache so when I press back it immediately brings up the fully functional prior webpage").
 *
 * The engine keeps the page that is being left, whole and alive, for Back. It decides that twice, and both times one open request of the page (a chat socket, a poll, a late advert) is enough to refuse it for good:
 *   1. when the page is left (nsDocShell::InternalLoad): it asks "is a request open?" FIRST and cancels all of the page's requests itself a moment LATER, in the same call;
 *   2. when the next page's first bytes arrive (CanonicalBrowsingContext::AllowedInBFCache): the old page has been running all that time (1 to 3 s on a phone's hotspot) and may have asked for something new.
 * For 1 this script swaps the two steps: in `beforeunload`, which the engine sends right before its question, it makes the call the engine is about to make (nsIDocumentLoader.stop). One difference on purpose: the engine
 * says "navigation" as the reason and a page's XMLHttpRequest is then told nothing at all (Bug 1505389); this page will come back, so its scripts must hear that the request ended, or they would wait for it for ever.
 * For 2 the parent half (parent2.sys.mjs) asks this script, at the moment the next page has answered, to cancel what is open. It does so only when told to: at once for a page that had something open (it often asks again
 * straight away, and a next page from a near server or the engine's own cache answers within a few ms), and else when this script, which goes on watching, sees the old page start a new request.
 * It acts only when a web page is on its way (web()): the engine also sends `beforeunload` for a link or a script that opens another app, and then the page stays and keeps its requests. So nothing is cancelled that the engine
 * would not cancel itself a moment later, a page that stays (the link was a download, the answer was empty) keeps what it asks for afterwards, and a page without open requests costs nothing.
 * Left to the engine (Back then loads the page again, as always), because after a cancel the page would come back broken: a page whose own scripts have not all run yet (no DOMContentLoaded), one that is downloading a film
 * or a song, one with live messages (EventSource). Pictures that were still on their way are asked for again when the page comes back.
 * It listens outside the page (the engine's own actor mechanism): the page and the parent process see no `beforeunload` listener, so Back does not have to wait for the page. No page content is read.
 * research/IB2_INSTANT_BACK_TWO_PAGES_2026-12-24.md
 */
import { clearTimeout, setTimeout } from 'resource://gre/modules/Timer.sys.mjs';

const WEB = /^(?:https?|blob|data|about|file|javascript):$/, OURS = /^(?:resource|chrome|moz-src):/;
const TAP_MS = 2000;                      // a page leaves within this time after a tap, or not because of the tap
const EARLY_MS = [10, 25, 50, 80], LOOK_MS = 120, LOOKS = 250;        // four early looks (a page from a near server or the cache answers within 0.1 s), then one every 120 ms, 30 s at most
const { TYPE_INTERNAL_IMAGE_FAVICON: FAVICON, TYPE_INTERNAL_EVENTSOURCE: EVENTS, TYPE_MEDIA: MEDIA } = Ci.nsIContentPolicy;

export class KestrelBackChild extends JSWindowActorChild {
  pictures = new Set();

  handleEvent(event) {
    try {
      if (event.type === 'DOMContentLoaded') { this.parsed = true; return; }                       // the page's own scripts have all run
      if (event.type === 'click') { this.tapped(); return; }
      if (event.type === 'beforeunload') this.wake();
      if (event.type !== 'beforeunload' || !this.parsed || event.defaultPrevented || event.returnValue || !this.web()) return;   // (defaultPrevented, returnValue: the page may be about to ask "leave this page?" and the person may stay)
      const shell = this.docShell;
      if (this.open().fragile) return;
      this.unfinished();
      let busy = false;
      for (let i = 0; i < 3; i++) {                                                                 // a page may answer the end of a request with a new one at once (a log line): twice more, still before the engine looks
        const open = this.open();
        if (!open.next && !open.list.length) break;                                                // (`next` here: a second tap while the first link's page was still on its way, or the app loads the tapped address in another form)
        if (open.list.length) busy = true;
        shell.QueryInterface(Ci.nsIDocumentLoader).nsIDocumentLoader.stop();
      }
      if (busy) { this.turn = (this.turn || 0) + 1; this.sendAsyncMessage('KestrelBack:Busy'); } else this.watch(LOOKS);   // (`turn`: a watch from a tap before this one ends)
    } catch (e) { /* the engine then decides as it always did */ }
  }

  /**
   * LV1: the page behind Kestrel's Home screen is at rest (inactive, its timers stopped), and the engine keeps only a page whose timers are not stopped. So they are released here, inside the engine's own load step, just before it
   * looks. The page stays inactive: it is still "hidden", draws nothing, and a timer of it runs once a second at most, until the engine has put the next page in its place (then the parent half makes the tab active, for the next page). Its workers and its sound graph go on as well: one engine call releases all of it.
   * Waking it as a whole before the next page is asked for went wrong in half of the tries (lab 2026-12-26): its scripts start at that moment, and the engine, which hears at the same moment that another address is wanted,
   * kills a script that is running and then never keeps that page (ProcessHangMonitor.cpp); and until the next page answered, the old one went on loading and computing.
   * A page behind Home whose own script asks for another address stays at rest.
   */
  wake() {
    const utils = this.contentWindow.windowUtils;
    if (!utils.suspendedByBrowsingContextGroup) return;
    for (let f = Components.stack; f; f = f.caller) if (f.filename && !OURS.test(f.filename)) return;
    utils.resumeTimeouts();                                                                         // (the engine's own "wake" later finds nothing to do and leaves it at that)
    this.sendAsyncMessage('KestrelBack:Rest');
  }

  /**
   * A tap (or a script that clicks a link). For the next two seconds this script listens to the engine's `navigate` event, which comes right before `beforeunload`, and only when the page leaves for a web address: a page
   * that opens an app has a `beforeunload` without it. Not for longer: while anything listens to `navigate`, Back to a page of the same site first asks the page that is left, and waits for it (nsSHistory.cpp, NeedsTraverse).
   */
  tapped() {
    clearTimeout(this.timer);
    this.left = false;
    if (!this.listening) {
      const nav = this.contentWindow.navigation, options = { mozSystemGroup: true };
      const heard = (e) => {
        if (e.defaultPrevented || e.destination.sameDocument || e.downloadRequest !== null || e.navigationType !== 'push') return;   // (not `push`: Back can not come back to this page anyway)
        this.going = true;
        setTimeout(() => { this.going = false; }, 0);                                               // it counts only for the `beforeunload` that follows it in the same breath
      };
      nav.addEventListener('navigate', heard, options);
      this.listening = () => { this.listening = null; try { nav.removeEventListener('navigate', heard, options); } catch (e) { /* the page is gone */ } };
    }
    this.timer = setTimeout(this.listening, TAP_MS);
  }

  /** Is a web page about to take this page's place? */
  web() {
    if (this.going) { this.going = false; this.left = true; return true; }
    if (this.listening && !this.left) return false;                                                 // tapped a moment ago, and the engine did not say that a web page comes
    // `left`: the page was already being left because of this tap, and now there is a second load: the app's own, of the tapped address without its tracking marks or with https (the engine announces only what the page itself asks for)
    for (let f = Components.stack; f; f = f.caller) if (f.filename && !OURS.test(f.filename)) return false;   // a script of the page, long after a tap or without one: it may open an app
    let el = this.document.activeElement;                                                           // typed, a bookmark or the app's own load; a link that opens an app has just been tapped, this is only a second look
    for (let into = el; into; into = (el.shadowRoot || el.contentDocument)?.activeElement) el = into;
    return !(el && (el.localName === 'a' || el.localName === 'area') && el.protocol && !WEB.test(el.protocol));
  }

  /** Looks at the page that is being left until it is gone; the first new request it starts is told to the parent half, once. */
  watch(looks) {
    const mine = this.turn = (this.turn || 0) + 1;                                                // a second tap starts a new watch: the old one ends
    const look = () => {
      try {
        if (mine !== this.turn || --looks < 0) return;
        const open = this.open();
        if (!open.next) return;                                                                   // no page is on its way any more: the old one is gone, or it stays
        if (open.fragile) return;                                                                 // it began a film or live messages: left to the engine
        if (open.list.length) { this.sendAsyncMessage('KestrelBack:Busy'); return; }
        setTimeout(look, EARLY_MS[n++] || LOOK_MS);
      } catch (e) { /* the page is gone */ }
    };
    let n = 0;
    setTimeout(look, EARLY_MS[n++]);
  }

  /** Pictures that are on their way: a cancelled one would stay a hole in the page, so they are asked for again when the page comes back. (A picture that is only waiting to be scrolled to has no address yet: it loads by itself.) */
  unfinished() {
    for (const i of this.document.images) if (!i.complete && i.currentSrc) this.pictures.add(i);
    if (this.waits || !this.pictures.size) return;
    this.waits = true;
    this.contentWindow.addEventListener('pageshow', (e) => {
      if (!e.persisted) return;                                                                     // the page was still loading: the stop ends that, and the engine sends a `pageshow` for it
      for (const i of this.pictures) try {
        const src = i.getRequest(Ci.nsIImageLoadingContent.PENDING_REQUEST) && i.getAttribute('src');      // it was to replace another picture (a placeholder): `forceReload` would load that one again and forget this one
        if (src) i.setAttribute('src', src); else i.forceReload(true);
      } catch (x) { /* it has no address any more */ }
      this.pictures.clear();
    }, { mozSystemGroup: true });
  }

  /** The requests the page and its frames have open, without the next page itself (`next`) and without site icons, as the engine counts them. `fragile`: one of them must not be cancelled (a film, live messages). */
  open() {
    const list = [], shells = this.docShell.getAllDocShellsInSubtree(Ci.nsIDocShellTreeItem.typeAll, Ci.nsIDocShell.ENUMERATE_FORWARDS);
    let next = false, fragile = false;
    for (const s of shells) {
      const group = s.QueryInterface(Ci.nsIDocumentLoader).loadGroup;
      for (const r of group.requests) {
        r.QueryInterface(Ci.nsIRequest);
        const ch = r instanceof Ci.nsIChannel ? r : null;
        if (ch && s === this.docShell && (ch.loadFlags & Ci.nsIChannel.LOAD_DOCUMENT_URI)) { next = true; continue; }
        if (ch && ch.loadInfo) {
          if (ch.loadInfo.internalContentPolicyType === FAVICON) continue;
          if (ch.loadInfo.internalContentPolicyType === EVENTS || ch.loadInfo.externalContentPolicyType === MEDIA) fragile = true;
        }
        list.push([group, r]);
      }
    }
    return { next, list, fragile };
  }

  async receiveMessage(msg) {
    if (msg.name !== 'KestrelBack:Quiet') return undefined;
    try {
      for (let i = 0; i < 2; i++) {                                                                 // twice, for the same reason as above
        const open = this.open();
        if (!open.next || open.fragile || !open.list.length) break;
        this.unfinished();
        for (const [group, r] of open.list) {
          r.cancel(Cr.NS_BINDING_ABORTED);
          try { group.removeRequest(r, null, Cr.NS_BINDING_ABORTED); } catch (e) { /* it took itself out */ }
        }
        if (!i) await new Promise((done) => setTimeout(done, 15));
      }
    } catch (e) { /* the page is gone */ }
    return true;
  }
}
