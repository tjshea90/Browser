# NAV1: "stop loading the current page the moment a different page is asked for" (owner 2026-12-01, message 5463)

Privacy note: this repo is PUBLIC. The owner's per-site numbers stay in the private diagnostics repo (`python3 -B -I tools/diag_digest.py` reads them); this file names site KINDS only.
Tags: [M] measured in the owner's uploads (10 files, alpha118 + alpha119, 2026-11-29 to 2026-12-01), [V] verified in code, [E] estimate / reading of Gecko behaviour, NOT proven on the tablet.

## The request
"If i click a link or press back or do anything that is meant to load a different page, immediately stop loading the current page and go to the next page as quick as possible. Right now, if i click a link, the app continues loading the current page then slowly goes to the link i pressed. Also a site would not load correctly today. See if you can find it in diagnostics i sent."

## What the app did before (every way a different page can be asked for) [V]
| Way | Who starts it | Old page stopped first? |
| :- | :- | :- |
| Tap on a plain link | the page (engine child process) | YES, by content.js `window.stop()` in the click listener (PERF14, Instant Back ON), once per page, not when the page handled the click |
| Form the person sends (search box, login) | the page | NO (new in NAV1) |
| Address bar, Home tiles, menus, history, intents | the app (`loadUrl` -> `session.loadUri`) | NO |
| Back / Forward (button, gesture, mini panel) | the app (`goBack` / `goForward`) | NO |
| https upgrade / fallback swap (`loadInTab`) | the app | NO |
| A script's `location = ...`, a click the page handled, a redirect | the page | NO, and cannot be done safely from outside (see "Not done") |
| Open in a new tab | a new session | not needed (the old tab is not being left) |

`GeckoSession.stop()` was used only by the reload/stop button.

## What the uploads say [M]
- `back`/leave verdicts: of 32 page leaves, 20 carried `+stop` (the link-tap stop ran), 11 did not (Back, address bar, script navigations). Those 11 are what NAV1 changes (the app-side stop).
- The leave picture (`tabs leave-shot`): the app took it INSIDE `onLoadRequest` before answering the engine. Ruled out as the delay: the compositor read-back inside it never reached the 15 ms logging threshold in 10 uploads (`look.readBackSlow` = 0). It is still moved after the answer (cheap, removes a tail risk).
- Time from the tap to the page's own navigation start (estimate: tap-to-first-paint minus the page's own first contentful paint, 439 loads): median 200 ms, mean 379 ms, 75th percentile 467 ms, 90th percentile 834 ms, a tail of 1.3 to 2.8 s. The tail is where "it slowly goes to the link" lives; the numbers cannot say whether it is redirects, the old page's busy main thread, or the network.
- The old page is usually CPU-bound (LOAD ANALYSIS: lateness 70 to 120 % on the sites used most; search results 88 %, 10 s load). A click, the engine's before-unload check and the start of the next load all need that page's busy main thread [E]. Stopping its network helps only if the network was the problem.
- New measurement added (alpha120): `nav ask-to-start N ms` = from the engine's "may I load this?" (tap) to the engine's page start; counters `nav.askToStart`, `nav.stop.address|back|forward|swap`. The next upload says where the time goes.

## What changed (NAV1, alpha120)
1. `LeaveRule` (core, pure, unit tested): the app stops a still-loading page before an address / Back / Forward / swap load. Back and Forward are NOT stopped inside a quick series of presses: the engine counts quick steps from the page it has not left yet, and a stop in between could drop a step (10 s window).
2. `BrowserActivity.stopLeaving` -> `GeckoSession.stop()` immediately before `loadUri` / `goBack` / `goForward` (both reach the engine in order). The engine's "that load ended" answer to OUR stop is recognised (`LeaveRule.isAnswerToOurStop`, 2.5 s) and does not run the end-of-page work (full progress line, a history visit for the NEW address, curtain / preview ended early, downloads released); a 4 s watchdog ends "loading" the ordinary way if no page ever starts (e.g. a silent cache restore).
3. content.js: the stop-on-leave answer defaults to ON until the app says otherwise (Instant Back defaults ON; the first moments of a page used to ignore a tap), and a form the person sends stops the old page's loads too (same rules as the link tap).
4. The leave picture is taken right after the answer to `onLoadRequest`, not before it.
5. NOT touched: the WebView build (`:app`), whose `loadUrl` / `goBack` the owner does not use daily and which cannot be tested here.

## Not done, and why [E]
- Calling `session.stop()` from `onLoadRequest` or `onPageStart` of a page the page itself asked for: the engine may already hold that new load, and a stop cancels it too.
- Denying the page's own navigation and re-issuing it from the app (stop + `loadUri`): loses the referrer, POST bodies, the user-gesture state and `opener`; breaks forms and sites that check them.
- `window.stop()` inside `beforeunload`: Gecko runs it early in the load but the behaviour with a stop inside it is not documented; not worth a regression on pages with before-unload prompts.
- Blocking the old page's NEW requests until the next page commits (extension `webRequest`): risky for downloads and failed navigations (the old page would stay half dead), cannot be tested here.
- Freezing the old page's scripts: no safe API from an extension.

## "A site would not load correctly today" [M]
No upload says "load failed": engine load failures are 1 of 371 loads (0.3 %); 75 loads were cut short (a tap or Back ended them), which is normal. So the site is one that loaded but badly, and the owner has to name it. What the uploads of 2026-11-30 22:00Z to 2026-12-01 08:46Z show:
- The most recent site the owner ran with Shields DOWN (so it did not work with Shields up): an API host of a brokerage clearing service. Three loads, none painted anything (`paint=-1`); the first was open 44.6 s with no first paint and no page-timing report (the page's own script never reported: the document never got far), then left by the owner. No Shields block is listed for it (0 blocked), so Shields are unlikely to be the cause: a slow or stalled connection through the hotspot, or a page that is meant to be reached from another app (an API host has no page of its own). [E]
- A streaming-video site with Shields DOWN: Firefox's own tracking protection still refused 12 requests as "email tracker" (EMAILTRACKING_URI) although the site's Shields were down, and the page report says "tracking protection: OFF ... blocked 2". The "email tracking" protection is a separate engine switch that follows only the per-site `useTrackingProtection` flag in part: worth a look (open item, not changed here). [V from the page report, cause E]
- A software vendor's page reached by an automatic jump from an adult-kind page (8.4 s after the last touch, allowed by the guard because it was not right after a tap): 166 requests, 19 s until the owner left, 8 script errors "redeclaration of let ..." (the vendor's own scripts declare the same names twice; harmless in every browser), one failed video element (`code=9`). Slow, not broken.
- Search results (the most used site): done after 10 s, CPU-bound 88 %, `cpu busy parent 141 % [Classifier Update 98 %]` during the first load after a cold start (engine's own list update). Known (ND2c).
- Bot checks: 5 full-page checks in older builds (3 sites); none in the alpha119 uploads.

Ask the owner for the site's name (or a Settings > Live diagnostics > Send now right after it fails) to settle it.

## Only the tablet can prove
That a Back or address-bar navigation from a loading page now starts sooner (compare `nav ask-to-start` and `page loaded paint=` before / after); that the stop-then-load pair keeps its order inside GeckoView; that the progress line and Back picture look right after a stopped Back.
