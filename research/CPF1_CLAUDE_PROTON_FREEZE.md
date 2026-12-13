# CPF1: claude.ai stops responding at log-out, the whole browser stops drawing (Proton) - 2026-12-13

Owner, verbatim: "Review all the newest diagnostics on github. I had about 6 tabs open and i was using claude.ai and protonmail. Claude.ai website frequently stopped responding when I was logging out. At times the entire browser stopped responding. It didn't crash and close, but it stopped drawing pages like proton"

Tags: [M] measured in the uploads, [V] verified in code or in the engine's own files, [E] estimate.

## 1. Which uploads, which run [M]
- `diag/2026-12-13/150845-852b0843cb06.json` (alpha160, Send now 10 s after a restart) carries the END of the long alpha159 run; `diag/2026-12-13/040357-...` (alpha159, Send now) carries its first part. Same run: the 04:03 file ends at +5889 s with claude.ai visit 18, the 15:08 file starts at +6068 s with visit 20.
- The run: about 02:26 UTC to 07:48 UTC (`life destroy finishing=true` at +19314 s). The app was opened again at 15:06, updated itself to alpha160, and the owner pressed Send now at 15:08. So the trouble was on **alpha159**.
- claude.ai was loaded 47 times in that run (visit counter), Proton (masked `<sensitive-site>`) about 15 times. The pattern repeats: claude.ai log-out -> the login page (hCaptcha) -> Proton -> the sign-in mail link (blocked new window, chip tapped) -> claude.ai loads the whole app again. platform.claude.com (the console) in between.
- No crash, no engine kill in this run (KILLS section, `CrashNote`): the engine was BUSY, not dead.

## 2. What the numbers say [M]
| When (run time) | What |
| :- | :- |
| 04:03 UTC upload | the ONE page process (`tab`) at **634 MB PSS** with only 2 live tabs; parent 254, gpu 202, together 1109 MB of 1954. Highest page-process value of all 62 uploads (the others with claude.ai: 484-591; ordinary runs 10-200). |
| +17861 s (about 07:24) | claude.ai full app load: **1501 requests (1442 scripts), 61.6 s**, 623 requests waited 3 s or more, page main thread late for 39.6 s in all, the longest single stretch **8.3 s** |
| +18141 / +18549 / +18709 | claude.ai again: 859 requests 11.3 s; 455 requests 18.6 s (longest stretch 6.4 s); 1146 requests 30.7 s (longest stretch **11.2 s**, 33 s late in all) |
| +17758 to +18715 | memory fell to 220-300 MB available; Android sent trim level 10, 15 and **80 (complete)**; tabs were put to sleep down to 2 live (`tabs hibernate ... max=2`) |
| +18513 -> +18610 | a Proton page that loaded in 3.6 s showed its first picture **97 s** after it began |
| +18265 -> +18352 | the owner's own server page (tab 185, woken from sleep) first picture **87 s** after it began; its cover went down at page-stop while nothing was drawn |
| +18777 -> +19294 | opencode.ai first picture **517 s** after it began; the owner closed the app 20 s later |
| typing into pages during the claude.ai loads | answer 240-461 ms (normally 2-50 ms) |
| CPU (parent) | 70-155 % in the busy minutes, the parent's `Gecko` thread 46-87 % of a core |
- The 04:03 part shows the same, smaller: a Proton reload waited **15 s for its first byte** with all 18 sub-requests from the cache; claude.ai's first picture 9.8-10.7 s after login.

## 3. Why [V + M]
1. **Every tab lives in ONE page process** (`dom.ipc.processCount = 1`, gecko-prefs.txt; decided for RAM, REVIEW-EXTERNAL-2 already wrote "one heavy page slows all"). claude.ai's app load keeps that process's main thread 100 % busy for 20-60 s (PROFILE_CLAUDE_AI.md section 9: a thousand small modules, each an open, a stream end, a stencil instantiate, an evaluate). While it does, NO other tab in that process can run a script or draw a new picture: that is "the entire browser stopped drawing pages like Proton". A 634 MB process also means long garbage collections that stop all its tabs at once.
2. **The parent's main thread is a shared queue**: every request of every tab passes the ad-blocker's blocking `onBeforeRequest` dispatch there (about 3 ms each since alpha112, plus the engine's own ~6 ms; PROFILE_CLAUDE_AI.md 8.3). claude.ai runs with **Shields OFF** (62 times in the uploads), yet each of its 455-1501 requests still pays the dispatch and waits in the queue: our listener has no way to say "not this tab". Proton's requests wait behind them (the 15 s first byte).
3. Memory: the claude.ai loads push the tablet to 220-300 MB available, the browser puts tabs to sleep, and a page woken from sleep has to load again through the same two saturated threads (87 s, 517 s).

## 4. The engine's own facts that make a fix possible [V, read in GeckoView 162 omni.ja / libxul.so of the pinned AAR]
- `modules/WebRequest.sys.mjs` `runChannelListener`: a listener's `filter.tabId` is compared FIRST, from a cached `getBrowserData(channel)`; a listener of another tab is skipped BEFORE `channel.matches`, `getRequestData`, serialisation and the extension round trip. When no blocking listener matches, the request is never suspended. So a per-tab blocking listener makes a Shields-off tab pay nothing for its sub-resources.
- `web_request.json`: `RequestFilter.tabId` is an integer (any value; -1 = requests of no tab: service workers, background fetches).
- `libxul.so`: the content process selector is `MinTabSelector` (`@mozilla.org/ipc/processselector;1`): with `dom.ipc.processCount = 2` a new tab goes to the page process with FEWER tabs. GeckoView's own default is 2 (research/GECKO_TUNING_2.md); 1 is our choice.
- `dom.script_loader.experimental.navigation_cache` is a Nimbus experiment in this build (FeatureManifest): not shipped; not used here.

## 5. What is changed (CPF1c) and what is not
- **F1 Shields-off tabs pay nothing** (background.js): the catch-all blocking listener becomes per tab while at least one tab shows a Shields-off site. Details and the holes that were closed: section 6.
- **F2 Two page processes** (Settings > Appearance, "Page processes", default Two; One keeps the old behaviour): a busy claude.ai no longer freezes the tabs that sit in the other process; each process's heap is about half as big (shorter collections); Android can take back the background half without killing the tab in front. Cost [E]: 30-80 MB more while 2+ tabs are live. Prelaunch of an idle spare process is switched off (`dom.ipc.processPrelaunch.enabled = false`). ProcMem now sums both page processes and says how many.
- NOT changed: the bfcache size (6 pages, 1 hour) - nothing in the uploads says which pages it holds; claude.ai's own module storm (the site's design); the experimental navigation cache.
- NOT run on the tablet: all of it. The proof is the next upload after a claude.ai log-out / log-in with Proton open: `tabs` per-process PSS (two numbers), the `lag` of other tabs during a claude.ai load, `page painted ... (after the load ended)` delays, kills.
