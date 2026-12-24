/* IB2 (owner message 2026-12-24T05:45Z, "keep entire websites fully in cache so when I press back it immediately brings up the fully functional prior webpage").
 * The engine keeps the page that is being left, whole and alive, for Back; but it asks "does this page still have a request open?" FIRST and refuses the page for good when it has one (a chat socket, a poll, a late
 * advert), and cancels all of those requests itself a moment LATER, in the same call (nsDocShell::InternalLoad: CanSavePresentation, then StopInternal(STOP_NETWORK)). This script only swaps the two: in `beforeunload`,
 * which the engine sends right before its question, it makes the same call the engine is about to make (nsIDocumentLoader.stop with the reason "navigation"). Nothing is cancelled that the engine would not have cancelled.
 * It listens outside the page (the engine's own actor mechanism), so the page and the parent process do not see a `beforeunload` listener and Back does not have to ask the page anything.
 * research/IB2_INSTANT_BACK_TWO_PAGES_2026-12-24.md
 */
const STAYS = /^(?:https?|blob|data|about|file|javascript):$/;

export class KestrelBackChild extends JSWindowActorChild {
  handleEvent(event) {
    try {
      if (event.type !== 'beforeunload' || event.defaultPrevented || event.returnValue) return;   // the page may be about to ask "leave this page?": the person may stay
      const shell = this.docShell, doc = this.document;
      if (!shell || !doc) return;
      const el = doc.activeElement;
      if (el && el.localName === 'a' && el.protocol && !STAYS.test(el.protocol)) return;            // mailto:, tel:, intent: ... hand over to another app: the page stays, the engine cancels nothing
      const loader = shell.QueryInterface(Ci.nsIDocumentLoader);
      loader.loadGroup.canceledReason = 'navigation';                                             // as the engine does: a page's XHR is told nothing (Bug 1505389)
      loader.nsIDocumentLoader.stop();
    } catch (e) { /* the engine then decides as it always did */ }
  }
}
