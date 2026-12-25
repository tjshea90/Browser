# CPF2: logging out of claude.ai freezes the browser (again) - 2026-12-25

Owner, 2026-12-25T21:26Z, verbatim: "the browser has trouble logging out of claude.ai website. It freezes and I have to close and reopen the browser". Second message: "For any changes, be sure not to negatively affect anything in the app, slow anything down, oR otherwise cause Regression".
Tags: [M] measured in the uploads, [V] read in code or in the engine's own source (Firefox 162.0 release tag), [P] public source, [T] theory until the lab shows it.
STATE: REPRODUCED, on a test page with controls (sections 6 and 8) and on the real claude.ai page (section 8). Fix in work (section 9).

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

## 6. The lab (2026-12-25, real engine 162 on an Android 10 emulator; tools/emu/cpf2lab.py, suite cpf2) [M]
- Parts `base` and `flow` (run 51852537926): 32 log-outs with `Clear-Site-Data: "storage"` while the page holds localStorage, IndexedDB, a cache, a service worker, a second tab: every one was back on the login page in 0.2 to 1.4 s. **A plain wipe does not freeze.** (The long "stops" of background tabs in that output are only the engine's slowed timers: they are there without the header too.)
- Part `hard` (run 51854344692, two rounds, the same numbers both times):

| Case | header | main thread of the log-out page stopped | log-out answered after | login page after |
| :- | :- | :- | :- | :- |
| another tab of the site is busy for 12 s | yes | **11.5 s** | 12.1 s | 12.6 s |
| the same | no | no stop | 0.4 s | 0.7 s |
| a worker holds a private file (OPFS) and is busy for 12 s | yes | **11.6 s** | 12.0 s | 12.2 s |
| the log-out page itself is busy for 8 s | yes | 8.0 s (its own script) | 8.1 s | 8.3 s |
| a service worker that takes 15 s to install | yes | no stop | after the install | 10.6 s |
| file held by an idle worker, a cached stream, an endless transaction, a page kept for Back | yes | no stop | 0.03 to 0.12 s | 0.2 to 0.35 s |

- **What this proves:** the wipe waits until every page and worker of the site has let go, and a page that touches localStorage in that time stops completely (its main thread, so also every other tab in the same page process). The stop is exactly as long as the busiest page or worker of the site.
- Part `real` (run 51854344692): claude.ai opened signed out like any visitor (first page = a bot check that let the browser through by itself, nothing was pressed). Its public `/logout` page loads the app (85 requests), sends `POST /api/auth/logout`, the answer runs the real wipe ("storage" = cleaner flags 0x10040280), then `/login`. Kept by the site even signed out: localStorage, FIVE IndexedDB databases (keyval-store and four "frame-..." ones), private files (`fs`, 492 KB), a DOM cache.

## 7. A second look at the uploads [M]
- 2026-12-13/150845 (alpha159, one page process), +18578 to +18612: an address typed over a live claude.ai page, nothing for 32 s, a second address typed at +18599, then at +18610.8 another tab's first picture and at +18612 the page typed at +18599 (`dcl=11970`, 8 elements, no resources) all at once; the next page was the signed-out one. The whole page process stood still, and Firefox's own slow-script question (20 s in GeckoView, `dom.max_script_run_time`) never came: a native wait, not a script.
- claude.ai keeps this tablet's page thread busy for long stretches in ordinary loads: longest single stretch 4.9 to 15.2 s in 14 of the loads since 2026-12-06 (`lag=` first number). That is the "busy tab" of the lab.
- Correction to section 3: an IndexedDB transaction that is OPEN when the wipe begins does need the page: `TransactionBase::Invalidate` aborts with aForce = false and then waits for the page's own abort message.
- Private files travel separately: `FileSystemManagerParent::RequestAllowToClose` sends CloseAll from the file system's own queue and waits for the page's answer; localStorage's RequestAllowToClose comes by PBackground. If the page touches localStorage between the two, page and wipe wait for each other (LS gives up after 50 s). Lab part `files` tests this.

## 8. The deadlock, and the real page [M]
- Part `crowd` (run 51857399658): a page that always has 60 short tasks in line (a page that is starting up on a slow tablet), one in ten touching localStorage:

| Case | header | main thread stopped | answered after |
| :- | :- | :- | :- |
| crowded, the page has used its private files (OPFS) once | yes | **49.9 s** (1 of 4 tries) | 50.2 s |
| the same | no | no stop (2 of 2) | 0.1 s |
| crowded, no private files | yes | no stop (2 of 2) | 0.1 s |
| crowded, IndexedDB, no private files | yes | no stop (2 of 2) | 0.1 s |

  49.9 s = the engine's own emergency limit for a localStorage call (`FAILSAFE_CANCEL_SYNC_OP_MS` = 50000): the page waits for the wipe, the wipe waits for the page's answer about its files. On an idle page (part `files`, run 51855536038) it did not happen in 18 tries: the answer has to queue behind other tasks of the page for the two to miss each other.
- Part `slow` (run 51855299144): the REAL claude.ai, signed out, `/logout` opened over a live claude.ai page, the emulator held to a part of one processor core:

| Speed | wipe began | sign-in page back after the wipe began |
| :- | :- | :- |
| 100 % of a core | 10.7 s | 6.2 s |
| 60 %, /logout opened 1 s after the page had loaded | 68.0 s | **not in 82 s** (end of the watch) |
| 60 %, a second claude.ai tab open | 54.5 s | **not in 96 s** (end of the watch); the engine's slow-script question came up for claude.ai/logout |
| 40 % | 141.5 s | watch ended 9 s later: says nothing |
| full speed, and 60 % once | the engine's line was lost from the log | log-out finished |

- What the real page waited for (debuggerd, 12 s after the wipe began, both times): its main thread stands in the same native timed wait as the test page that is provably stuck in localStorage (same libxul offsets `76bf0c8 < 76be2af`, called straight from the page's JavaScript). Nothing else in either run stands there. (Names of the functions: Mozilla's symbol service is not reachable from the sandbox; not needed for the comparison.)
- So the cause is proven on the real engine and the real page. What stays unproven: that THIS is what stopped the tablet on Dec 13, 21 and 23. It fits all that the uploads show (no slow-script question, all tabs of the process at once, signed out afterwards), but the uploads have no line that names it. The release adds one (section 9).
