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

