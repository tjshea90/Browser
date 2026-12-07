# DY1 - Gemini image downloads fail ("The server answered 0") and what else the 2026-12-07 diagnostics say

Owner, 2026-12-07 (verbatim): "I tried to download images from a gemini chat but it didn't work. Look at that and anything else that can be improved from the live diagnostics i sent".
The screenshot: Settings > Downloads, four `Gemini_Generated_Image_...jpg` rows, all Failed: the top one "The page made this file itself and its stream stopped, so it cannot be continued.
Go back to the page and download it again." (Delete only), the others "The server answered 0" (Retry / Delete). Kestrel G (Firefox engine), alpha140.
Device data below is [M] measured from `diag/2026-12-06` and `diag/2026-12-07` (3 uploads, alpha140); [R] read from the code; [?] not proven on the tablet.

## 1. The download failure

### What the rows prove [R]
- Gemini's "download image" button fetches the picture inside the page and saves it from a `blob:` address (a file the page made itself, the PDL1 family: `research/PDL1_PAGE_MADE_DOWNLOADS.md`).
  The filename `Gemini_Generated_Image_...jpg` is the page's own `download=` name.
- A `blob:` file has no web status. The engine reports status 0 for it. `HandedResponse.status` passed the 0 on, `HttpSemantics.classify(0)` is FATAL_HTTP, and `Engine.probe` wrote
  `fail(job, Reason.HTTP, 0)`: "The server answered 0". The only way to get `Reason.HTTP` with detail 0 in the whole download engine is a response whose status is 0, and the only responses that
  carry a status 0 are the engine's own (a blob:/data: channel is not an HTTP channel). [R]
- The first row ("its stream stopped") is what pressing Retry on such a row gives: the engine's stream was used up by the first try, so the second finds it gone (`HANDED_GONE` -> `PAGE_FILE`). Retry could never work.
- Why PDL1's 17 tests missed it: the blob test offered the stream with status 200 (a fake). The real engine reports 0. [R]
- Proof the test reproduces it: with the one-line fix switched off, the two new status-0 tests in `HandedTest` go red; with it on, 23/23 green. [M]
- NOT proven on the tablet: that GeckoView really reports 0 for a blob: channel (the Gecko code for it is native, not in the packaged scripts). It is the only reading that fits "answered 0"
  and the screenshot. The new `download handed ... status=` line (section 2) will show the number the first time the owner tries again.

### What changed (alpha141)
- DY1a `HandedResponse`: status 0 counts as 200 (the engine decided to hand it over as a download; 0 means "no status to judge"). A real error status the engine reports (404 with an attachment) stays a failure.
- DY1b a failed row of a page-made file (`fetcher == FETCHER_ONE_SHOT`) offers Delete only, whatever the reason, and says "The page made this file itself, so Retry cannot work: go back to the page and
  download it again". A row that says HTTP 0 is worded "The page's file could not be read." Old rows already on the tablet are re-worded by `Engine.view()`, nothing to migrate.

## 2. Why the diagnostics could not see it (DY1c)
- 102 uploads, 0 `download` lines. ND6 (alpha~115) and PDF1 added `download handed` / `download failed` lines because "the owner's failed Proton Drive download left no line in the diagnostics", but the
  layer `download` was never on `DiagPolicy.LAYERS` (the first rule of the live diagnostics: nothing is read from a download; `DiagScrubTest` even asserted the layer shut). So they never left the tablet.
- Now four lines are open one by one, not the layer: `download failed` (reason, http status, site name, bytes done / total), `download handed` (site name, status, content type, length, attachment, wait),
  `download auto-refused`, `download auto-asked` (site name). Never an address, never a file name (`apk-verdict` and `lookalike-refused` name a file / a package and stay shut), nothing for a private tab
  (the callers skip it; `Health.log` masks site names while one exists). `DiagScrubTest.onlyTheFourDownloadLinesThatNameNoFileAreJournalled` guards it.
- `python3 -B -I tools/diag_digest.py` prints a DOWNLOADS section (handed by status and type, failed by reason / status / site) and says what status 0 means.
- This widens what the owner's tablet records: say so in the answer.

## 3. The rest of the 2026-12-07 uploads
1. **Lighter Google results (DX1c) WORKS.** `www.google.com`, medians per day: 2026-12-06 (switch off, 13 loads) first paint 612 ms, load 9,788 ms, page-thread stall total 9,847 ms, 70 requests, 3,170 nodes;
   2026-12-07 (switch on, 14 loads) first paint 594 ms, **load 3,887 ms, stall total 3,407 ms, 40 requests, 1,107 nodes**. Every earlier day since 11-22 is 8.5 to 13.9 s. The page really is a different
   (lighter) page: 3x fewer DOM nodes. [M] Confounded only by the owner changing Tabs kept ready at the same time, which cannot change a page's own load time. The switch stays (owner's choice: results are
   plain links, no AI overview / answer boxes / carousels); no code change.
2. **Tabs kept ready: Automatic (tabs_kept=0) helps.** 11 of 12 tab switches on 12-07 were to a live tab (first frame 81 to 313 ms); the one revive (5.6 s) was right after the update install. [M] Small sample.
3. **`page loop host=hackforums.net n=12 secs=45` is a FALSE ALARM**: the owner browsing forum pages (distinct visits 1 to 17, each `ok=true`, 14 to 32 requests, not a redirect chain, not a bot check).
   Same class as DIAG_2026-12-06 section 3 item 3.
4. **`tabs state-mismatch` at most starts** (7 of 9 starts in the three uploads): the engine's saved page state of the tab is thrown away and the page loads from scratch (its Back history is lost).
   The line gave no reason. DY1e: the line now says `index=N of M tabAddressAt=K sameSite=bool` (no address). Read it from the next uploads before changing the matching rule. [?] cause unproven.
5. **Video errors**: `code=9 net=2 src=none` on two adult sites, `blob` hand-overs declined: the known VF/PV families, nothing new.
6. **App update flow works**: `update dm attached kestrel-g-0.3.0-alpha140.dm`, install result -1 (the installer screen), first start after the install had one 5.6 s tab revive. Nothing to change.

## 4. What was and was NOT run
- Run: `:core:test` (download, livediag), `:app:testDebugUnitTest`, `:geckoapp:compileDebugKotlin`, the new HandedTest / DiagScrubTest cases (red without the fix, green with it).
- NOT run: anything on the tablet. No Gemini account and no Firefox engine in the sandbox. The proof is the owner downloading a Gemini image again in alpha141 and sending diagnostics
  (`download handed ... status=0` then a finished row).
- Kestrel (the WebView build) is not changed: Android's download listener never hands the page's stream over, so a `blob:` file cannot be saved there (use Kestrel G for such pages).
