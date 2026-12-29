# Review 1 of THM1 (correctness and regressions) - working notes
Started 2026-12-29. Reader: the caller. Repo read-only; nothing changed there.
## Status
- [ ] whole diff read
- [ ] both versions of BrowserActivity compared at every call site
- [ ] throwaway tests in h1
## Findings (draft; V = verified, S = suspicion)
### 06:3x read: whole diff, BrowserActivity (all THM1 call sites), BottomDock, Bars, Looks, HomeView, Neon, TabGrid, LookScreen, codec
Default-look walk-through (kestrel, nothing moved), by reading: onCreate/buildUi/applySkin/paintWindow/applyKeyboard/positionSuggestions/onMenu/handleBack/fullScreenChanged/afterRestore/homeSnapshot = same values and order as alpha175 (every THM1 branch is skipped or is a no-op). HOLDS by reading.
Suspicions to verify:
 S1 attachContent shows findBar without freshFindBar (stale colours after a look change when another tab had find open)
 S2 error page in front while a look is picked: visible errorView keeps old colours (nothing calls freshErrorView until it is shown again)
 S3 closeDownloads() un-suppresses the download window while the look screen is still open (Downloads opened from a notification over it)
 S4 strip not hidden from accessibility/keyboard focus while editing (dock is)
 S5 openDownloadsAsked over look screen
### Bench: LiveVsFreshTest (h1/mine) - random looks/layouts/sizes; live switch must equal a fresh start
 F1 (V, minor): BottomDock.pack()/fitAgain: after a turn (or split resize) out of the narrow one-row bar (Daylight, Graphite upright -> sideways) the address keeps the short text ("en.wikipedia.org") until something else calls updateUi: `fitAgain` only acts while `tight`; pack() clears `shown` but nobody binds. Same for the account chip's name (setMaxNameDp only in bind): sideways -> upright leaves the 140 dp name in the narrow bar. First look not affected (never tight).
 F2 (V in bench, probably not reachable through today's screens): Bars.fullscreen() hides the strip only while it has a parent and shows it again only while it has a parent; if a layout is placed while full screen (strip GONE + removed), the strip comes back later with visibility GONE = no Menu button at all. Fix: set strip.visibility in place()/finish(). Reach: applyLook/applyLayout while fullscreenOn (editor is closed by full screen; afterRestore?).
### GitHub runs (read only, 06:2x)
 run 52460874665 (fdd54761): :core:test 1 failure StreamEnginePairsTest.filmsPutTogetherAtRandomKeepTheirSound (2703 run) -> look whether THM1 or flaky
 run 52461532112 (6fc3f568, lab thm): :geckoapp:compileDebugKotlin SUCCEEDED = no compile errors in BrowserActivity. Lab parts cust/update/feat-kestrel/feat-daylight failed: reading why.
### Lab run 52461532112, read in detail (pictures decoded in rev/pics1)
 update part: old (alpha175) 7 screens at 06:13:48-06:14:27, new at 06:14:58-06:15:36, same pace. page/menu/tabs/home/wide identical; in the NEW build both `settings` and `shields` pictures show only the page with its bars (picture taken 2.7 s after the tap); old shows both. OPEN QUESTION: slow first opening on a freshly updated app, or a regression? (artifact zips cannot be fetched: host refused by the proxy, not worked around)
 cust part: stopped at `push("Menu*","Menu")` -> maybe the sleeping side strip's Menu button found (S4)
 feat parts: first failures = dialog "Kestrel changed a setting by itself" over the app (provoked by the lab's kills); others cascade
 cust-7-menu picture: the tab row IS in view; the lab tapped the sleeping strip's "Menu" button (32,715) because it is still offered to accessibility -> S4 CONFIRMED (dock hidden while editing, strip not).
 kestrel-page-typing picture: field stands above the keyboard = lab check wrong (b is layout viewport, vh visual viewport), app fine.
 "a suggestion opens its page" fails because the earlier typed page never opened (dialog over it) -> no history entry; list shows only "Search or go to address" = lab cascade.
 update/settings+shields: Back after each picture closed something (else the page would have gone to Home) => both WERE open, the frame came later than 2.7 s. No THM1 code on that path with the first look (diff read again). NOT explained; needs a control run (alpha175 -> alpha175 with next versionCode) or a repeat.
### After the restart: LookMonkeyTest (h1/mine) - random taps, real-touch drags, cancelled drags, turns while dragging, closing under a drag/popup, on LookScreen + Bars + BottomDock. (First hang = Robolectric frame clock, not the app; fixed with ShadowChoreographer.setPaused.) 180 steps: 0 problems.
### Targeted proofs (h1/mine/PointTest.kt, output rev/point.txt) and monkey
 LookMonkeyTest: 840 random steps seed 2 + 180: 0 problems (no exception, page never detached, saved == in force, Menu + Back always on screen, sleeping dock did nothing).
 F1 PROVEN: daylight/graphite upright 'en.wikipedia.org' -> sideways still 'en.wikipedia.org', full address only after the next bind; kestrel unaffected.
 F2 PROVEN in the bench only (latent): strip visibility 8 after a placement during full screen.
 S4 PROVEN: dock importantForAccessibility=4 while editing, strip=0, its Menu is offered; the lab's cust part tapped it.
 NEW N1 PROVEN: BlockedChip (elevation 4dp, child of content) draws and takes touches ABOVE the look screen (no elevation, same parent): a press at bottom middle opened the blocked page. Rare (2 s after a blocked popup).
 MENU: 200,000 random layouts: nothing lost/doubled, Settings + Menu always there, text < 1000 chars. Default order exact in all five looks.
 StreamEnginePairsTest seed 27: kill-timing test with real sleeps/threads; core main is byte-identical to alpha175 except BackupCodec (+look/) -> cannot come from THM1.
 Trial of the small fixes for F1 (fitAgain without the tight test, posted from pack() with the chip's name width), F2 (strip.visibility in place()) and S4 (ButtonStrip.asleep sets importantForAccessibility) in my bench copy: PointTest shows all three gone, LooksTest green. Bench copy put back to the branch's files.
