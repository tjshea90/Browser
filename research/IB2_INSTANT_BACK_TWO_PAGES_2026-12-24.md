# IB2: Back brings up the last two pages live, at once, with nothing downloaded (owner message 2026-12-24T05:45Z)
Owner, verbatim: "Currently, kestrel browser back button shows a dimmed view of the prior page which doesn't function and has to reload. Can kestrel back button be designed to keep entire websites fully in cache so when I press back it immediately brings up the fully functional prior webpage without anything downloading from the internet? If this is plausible, do it for up to two prior websites so I can press the back button twice and the prior two websites load immediately without refreshing or downloading again. Be careful to only change this code and do not break or slow anything else down in the app"
Builds on (do not redo): research/INSTANT_BACK.md, research/BACK_SCROLL.md, research/SPEED3.md section 2. Privacy: this repo is public; the owner's uploads are only counted here, no visited site is named.

## 1. Where it stood before (alpha170)
- The engine (Firefox 162) can keep whole live pages in memory for Back (its back/forward cache). The prefs already allow 6 pages for an hour. On the tablet, normal tabs, since 2026-12-13: 149 Back presses, 50 of them inside a single-page site (no page load exists there), 71 kept (live in 0.1 to 0.33 s), 28 loaded again (3 to 7 s behind the dimmed picture) = about 7 in 10 real page Backs were already instant.
- Of the 28: about 20 were REFUSED by the engine at the moment the page was left, about 6 had been kept and were thrown out later (memory pressure, the hour), 2 unknown.

## 2. Why the engine refuses a page (read in the 162 source, confirmed with its own log on the emulator: tools/emu/ib2lab.py, suite `ib2`)
One open request of the page is enough, and it is asked twice:
1. when the page is left, in the page's process (`nsDocShell::InternalLoad`): "is a request open?" is asked FIRST (`Document::CanSavePresentation`), and all of the page's requests are cancelled by the engine itself a moment LATER in the same call (`StopInternal(STOP_NETWORK)`). A refusal here is permanent for that page (`DisallowBFCaching`);
2. when the next page has answered, in the parent process (`CanonicalBrowsingContext::AllowedInBFCache`): the old page has been running until then and may have asked for something new.
The content script's `window.stop()` at a tap (PERF14, NAV1) covers only part of 1: once per page for ever (a page that came back with Back was never stopped again), not for an address typed or a page's own script that leaves, not when the site handles the first tap itself; and it does nothing for 2.
Other reasons, by design of the engine and left alone: a player fed by script (MSE), protected video, camera / microphone / calls, held Web Locks, a page opened by another tab of the same group, `about:` pages.

## 3. What was built
A very small built-in extension of its own, `geckoapp/src/main/assets/kestrel-back` (separate from Kestrel Shields, so a fault in it cannot touch the ad blocker). It has no permission and no page script; it only registers a page actor inside the engine:
- `child1.sys.mjs` (in the page's process). In `beforeunload`, which the engine sends right before its first question, it makes the call the engine itself makes a moment later (`nsIDocumentLoader.stop`): so question 1 finds nothing open. A page that had something open is announced to the parent half at once (it often asks again straight away, and an answer from a near server or the cache comes within a few ms). Any other page is looked at (after 10, 35, 85, 165 ms, then every 120 ms, 30 s at most) until it starts something new; most of these do not, and then nothing more happens.
- `parent1.sys.mjs` (in the engine's main process) does nothing until a page says that it had something open or has started something new. Then, for that one tab, the next page's html answer is held (measured 22 to 33 ms, never more than 150 ms) while the old page cancels what it has open: so question 2 finds nothing either.
- **Only when a web page is really on its way.** The engine sends `beforeunload` also for links and scripts that open an app; then the page stays and must keep its requests (review 1; the first version cancelled them). The engine's own `navigate` event (Navigation API) comes right before `beforeunload` and only for web addresses, so the helper listens to it for two seconds after every tap and, in that time, acts on nothing else, except on a second load right after a page began to leave because of that tap: Kestrel itself takes a tapped address back when it has tracking marks or is `http:` and loads the cleaned or `https:` one, and the engine does not announce that load. Not longer: while anything listens to `navigate`, Back within one site first asks the page that is left and waits for it (`NeedsTraverse`, nsSHistory.cpp; review 2). Without a recent tap it acts only when no script of the page is on the stack and the focused link is not an app link (= typed address, bookmark, the app's own load); a script that leaves by itself is left to the engine.
- **Left to the engine (Back loads the page again, as before)**, because a cancel would bring back a broken page: pages whose own scripts have not all run yet (no DOMContentLoaded), a page that is downloading a film or a song (a cancelled film is dead for good), a page with live messages (EventSource: once cancelled the page never gets them again).
- Pictures that were still on their way are asked for again when the page comes back (before, they stayed holes, also after a plain link tap).
- Requests end with an ordinary "aborted", not with the engine's reason "navigation": with that reason a page's XMLHttpRequest is told nothing (Bug 1505389) and a poll loop would stay dead after Back.
- While the helper runs, the page script of Shields (PERF14/NAV1) stops nothing at a tap (answer 2 to `bkm`); it did it once per page, only for links and forms, and also froze moving pictures. Without the helper it does so as before, and now again after the page came back.
- `web/InstantBack.kt` starts the extension 3 s after the first page of a run and switches it off again at once: an extension that is on made every start of the engine about 0.1 s longer (2,225 against 2,089 ms, n = 8 each); what it registered stays until the process ends. Follows the Settings switch Instant Back (off = from the next start). Diagnostics line "Instant Back helper: ..."; Health `back helper v=... took=...`, `back helper-failed`; a leaving page now reports `left=kept+helper` / `refused...+helper` ("+helper" = the helper ran in this process, not that it cancelled something).
Two traps, both hit: `this.on` is a method of every ExtensionAPI (a flag of that name is always true); `extension.rootURI` is a `jar:file:` address and the engine takes modules only from `resource:`, `chrome:` and `moz-src:`.

## 4. What comes back live (emulator: Android 10, x86_64, 2 GB, 2 cores, tablet-shaped; suite `ib2`)
Test pages, each with one thing going on, left in every way (tap, script, button, form, typed address, a second time, two pages deep), against a local server:
| | live | loaded again |
| :- | :- | :- |
| alpha170 (run 51534970485) | 43 of 62 | requests open at a typed address, polls, tracking pictures, retries, sockets while the next page is slow, a log line in answer to a cancel, frames that poll ... |
| alpha171 (run 51553574859) | 64 of 70 | live messages (EventSource, 3 cases), a playing film, a held Web Lock, a page marked no-store in a private tab (owner rule, unchanged) |
"Live" = the same document with its state and scroll place, no request to the server, its clock going on; and the thing itself works again: sockets open, polls answered, the picture there. A kept page is shown 0.13 to 0.35 s after the press, like a plain page before.
Real sites (search engines, an encyclopedia, code host, forums, a model hub, a shop, news links; own connection and with 900 ms added to every answer): own connection: all 11 that could be tested came back live, seven of them two pages deep, 0.22 to 0.46 s after the press (run 51551856340); with 900 ms added: 9 of 9 (same run) and again 3 of 3 (run 51553574859), 0.13 to 0.30 s. The other sites could not be tested from the runner (bot walls, no link in sight).
Pages that stay keep working (download link, empty answer, mail link, an app link by tap, by script, by a script-made click, by a timer): the first socket is still open, the picture still comes.

## 5. What it costs
| | without | with |
| :- | :- | :- |
| tap to the next page's show, plain / polling / socket page (n = 24 each) | 125 / 151 / 147 ms | 128 / 157 / 145 ms |
| the same on a slower emulator (run 51551856340) | 204 / 184 / 196 ms | 202 / 229 / 218 ms |
| Back from a page that keeps its thread busy 400 of every 450 ms (n = 16 each) | 369 ms | 352 ms |
| cold start to the first page's show, three emulators (n = 11 or 12 each) | 3,347 / 3,983 / 4,144 ms | 3,313 / 4,049 / 4,173 ms |
| memory with two heavy pages (about 40 MB each) behind, when the engine refused them before | 382 to 428 MB | 434 to 436 MB |
The helper's own start, 3 s after the first page and beside everything else: 11 to 240 ms; the first time after an install 0.06 to 2.4 s (the slow ones on slow emulators). The number of pages the engine may keep (6 in all, 3 per tab, one hour) is unchanged.

## 6. Limits, told to the owner
- Still loaded again: pages with live messages, a film or song that is playing from a plain file, a player fed by script (MSE), protected video, calls and camera, a held Web Lock, no-store pages in private tabs, a page left before its own scripts have run, a page that leaves by itself without a tap.
- Kept pages are let go when the app is left for a while (lab case "background", Home for 10 s: loaded again, also before) and when memory runs short: the engine does that by itself (`nsAppShell` sends its "less memory" notice when the app pauses, `nsSHistory` then drops every kept page). Not changed: on 2 GB that memory is needed by the next app.
- A page left while its late scripts were still on the way (after DOMContentLoaded) comes back without them, as after a link tap since PERF14.
- Not run on the tablet: all of it.

## 7. Three reviews and what they changed
1. The first version cancelled the requests of pages that open an app and stay: it now acts only when the engine says that a web page comes.
2. A listener for `navigate` that stays makes Back within one site wait for the page that is left: it now lives for two seconds after a tap.
3. A page may take a navigation over itself (`navigateEvent.intercept`) and stay: the second, unannounced load counts only after a page was really being left. Known and accepted (very rare): one tap that opens first a web page and right after it, without a click or a script on the stack, an app: the web page's load is then stopped too.
A lab run between review 2 and 3 lost four cases that were live before (a retry, two polls, a tapped link with tracking marks): the next page of a server on the same machine answers before the first look at 10 ms, and Kestrel's own second load of a cleaned address was not recognised. Both closed (commits 362afd4b, ab0b9744); each of these cases was live in all later runs.

## 8. Did anything else break or get slower? (release code ab0b9744; the helper on and off by turns in one build)
| check | without the helper | with it |
| :- | :- | :- |
| the very first start after an install, 4 emulators: the app's process died | 0 of 171 | 0 of 171 |
| Home for 20 s, back, screen off for 15 s, with pages kept behind, 3 emulators: the app or the emulated Android died | 0 of 18 | 0 of 18 |
| an address typed 1 to 4.5 s after the first page, 5 emulators: it did not load | 4 of 73 | 2 of 73 |
| the same address loaded by the app: the article did not come | 0 of 152 | 0 of 152 |
| first run after an install, an article scrolled while the helper is unpacked: late time of the screen thread, median of 8 runs, 2 emulators | 5.6 / 13.9 s | 2.8 / 7.1 s |
Everyday-use suite (`daily`, tablet profile): new version 7 runs, alpha170 4 runs, 11 in all: no crash of the app on a healthy boot (one run ended on a 16 MB boot, see below, and the app died there), the same "low" finding in all (one site's video), memory at the end 316 to 342 MB in both (the nine runs that stayed on one boot). One run was on the code before review 3 (f410f2e0).
Three things looked like faults of the new version first and are the lab's:
- The app closed itself about 8 s after its first start on 3 emulators: a boot that gives every app a 16 MB java heap (`Clamp target GC heap from 17MB to 16MB`, `OutOfMemoryError`), before the helper had started. Known from the other suites; `ib2lab.py` now names such a boot and throws it away.
- The emulated Android itself died in "leave the app and return" in 2 of 7 runs (EMU_LAB.md finding 9). Not once in 36 rounds of that step alone.
- "typed-address-without-scheme-loads" failed in 3 of 7 runs and in none of 4 of alpha170: the typed text did not reach the address field; it happens as often with the helper off (table).
