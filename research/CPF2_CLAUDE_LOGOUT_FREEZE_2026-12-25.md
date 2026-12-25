# CPF2: logging out of claude.ai freezes the browser (again) - 2026-12-25

Owner, 2026-12-25T21:26Z, verbatim: "the browser has trouble logging out of claude.ai website. It freezes and I have to close and reopen the browser". Second message: "For any changes, be sure not to negatively affect anything in the app, slow anything down, oR otherwise cause Regression".
Tags: [M] measured in the uploads, [V] read in code or in the engine's own source (Firefox 162.0 release tag), [P] public source, [T] theory until the lab shows it.
STATE: evidence collected, NOT YET reproduced (update this line).

## 1. What the tablet shows [M]
- Read: every upload up to `2026-12-25/165352` (alpha171). CPF1's fix (alpha161) did not end it.
- `2026-12-23/025124` (alpha170), run that began 00:13:23Z: claude.ai (the app) loaded at +695.8 s; an address of 19 keys was typed (+706.5 to +710.4); the tab was still "loading" at +723.3 when the app was left; no `page loaded`, no `page timing`, no slow-script line, no `ui late-beat` (Android's own screen thread was fine). The app was opened again 20 s later (00:25:51Z) and claude.ai came up as the signed-out page through one redirect (`rd=1`). So the log-out had reached the server, the page never came back.
- `2026-12-21/013627` (alpha167), run of 2026-12-20T21:58Z: same shape: claude.ai loaded at +103.9, 15 keys typed at +144.6, nothing after; the next start shows claude.ai through one redirect, signed out.
- `2026-12-13/150845` (alpha159, one page process): a claude.ai page sat at 8 elements for 11.97 s (`dcl=11970 nodes=8`) and another tab got its first picture in the same second it came back: the page process did nothing for about 11 s, all tabs in it waited together.
- When claude.ai is NOT open in the tab, the same signed-out page comes in 2 to 3 s.

## 2. What claude.ai does at log-out [P]
- The menu entry "Log out" is a link to `https://claude.ai/logout`; that page asks, then sends `POST https://claude.ai/api/auth/logout` and goes to `/login?from=logout` (public API notes of a browser extension, tested 2026-12-07).
- The answer carries `Clear-Site-Data: "storage"`: five public browser console logs (2026-04-10 to 2026-08-27) all print "Clear-Site-Data header on 'https://claude.ai/api/auth/logout': Cleared data types: "storage"." (not cookies, not cache).
- WebKit ships a site quirk for this very address (Quirks.cpp, rdar://174779259: cookies left after the log-out can make /chat and /logout load each other for ever). Not seen in our uploads (no `page loop` line for claude.ai).
- Not readable from the sandbox: claude.ai answers it with a bot check. Not worked around.

## 3. What the engine does with that header [V]
- `toolkit/components/clearsitedata/ClearSiteData.cpp`: the answer is SUSPENDED until every wipe has finished (`PendingCleanupHolder`), so the page's `fetch` does not come back before.
- "storage" = `QuotaCleaner.deleteByPrincipal`: service workers are unregistered, then `clearStoragesForPrincipal` takes an EXCLUSIVE lock on the site's storage. It must wait until every open localStorage datastore and IndexedDB database of the site is closed. A localStorage database is closed only when the page process answers `RequestAllowToClose` on its main thread.
- `dom/localstorage/LSObject.cpp`: a page that touches localStorage while the wipe holds or waits for the lock BLOCKS its whole main thread (`StartAndReturnResponse`, no script interrupt, so no slow-script notice) until the engine answers, up to `FAILSAFE_CANCEL_SYNC_OP_MS` = 50000 ms, and the next touch can block again.
- `privacy.clearSiteDataHeader.cache.enabled` ("cache") is not involved: claude.ai does not ask for it.
