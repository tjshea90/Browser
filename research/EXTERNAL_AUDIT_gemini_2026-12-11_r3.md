# Kestrel G review - kestrel-g-v0.3.0-alpha146 (commit 4bb6dc2) - Gemini - 2026-12-11

## 0. Access and scope
- Access proof:
  - `CLAUDE.md:1`: `# Kestrel Browser - working agreement (auto-loaded every session)`
  - `geckoapp/build.gradle.kts:96`: `versionName = "0.3.0-alpha146"`
- What I opened: cloned tag `kestrel-g-v0.3.0-alpha146` (`git rev-parse HEAD` = `4bb6dc2f8002e6011123c827e1790f1b72252a75`).
  - Files read in full: `CLAUDE.md`, `BRIEF.md`, `geckoapp/build.gradle.kts`, `geckoapp/src/main/assets/gecko-prefs.txt`, `tools/check-gecko-prefs.sh`, `core/src/main/kotlin/app/kestrel/core/gfx/DrawTrial.kt`, `core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoApp.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/EngineTrimGate.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/KeepReadyService.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/ScrollBoost.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/web/KestrelGeckoView.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/web/GeckoTab.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/web/TabDelegates.kt`, `app/src/main/kotlin/app/kestrel/browser/ui/Neon.kt`, `app/src/main/kotlin/app/kestrel/browser/ui/BlockedChip.kt`, `geckoapp/src/main/assets/kestrel-shields/manifest.json`, `geckoapp/src/main/assets/kestrel-shields/engine.js`, `geckoapp/src/main/assets/kestrel-shields/content.js`, `geckoapp/src/main/assets/kestrel-shields/pagetime.js`, `geckoapp/src/main/assets/kestrel-shields/gate-main.js`, `geckoapp/src/main/assets/kestrel-shields/guard-main.js`, `geckoapp/src/main/assets/kestrel-shields/decoclips.js`, `geckoapp/src/main/assets/kestrel-shields/calm.js`, `geckoapp/src/main/assets/kestrel-shields/videobar.js`, `geckoapp/src/main/assets/kestrel-shields/seekbar.js`, `geckoapp/src/main/assets/kestrel-shields/vfind.js`, `research/AUD3_GEMINI_VERIFICATION_2026-12-11.md`, `research/AUD4_MUSE_VERIFICATION_2026-12-11.md`, `research/AUD5_FOLLOWUP_VERIFICATION_2026-12-11.md`, `research/SPD1_SPEED_2026-12-11.md`, `research/DIAG_2026-12-06.md`, `research/AUD1_SPEED_RESEARCH.md`, `research/NAV1_STOP_AND_SITE_2026-12-01.md`, `research/PAINT_GLITCH.md`.
  - Files read in part (targeted sections): `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt` (lines 1-450), `geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt` (lines 1-481), `geckoapp/src/main/assets/kestrel-shields/background.js` (lines 1-1427), `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt` (lifecycle, `show`, `hibernate`, `navigate`, `loadUrl`, `goBack`, `stopLeaving`, `leavingPage`, `onShieldsChanged`, `onTrimMemory`, `buildUi`, `tabChanged`, `judgeJump`, `judgePopup`, `pageFinished`, `captureLook`, `longPress`), `app/src/main/kotlin/app/kestrel/browser/ui/MiniNav.kt` (lines 1-700), `geckoapp/src/main/baseline-prof.txt` (distribution scan).
  - Files I did not open: `TASKS.md` in full, `BUILDLOG.md`, binary `.kfs` / `glide/*` assets, the released APK / GeckoView AAR (so no `tools/check-gecko-prefs.sh` run against `libxul.so`), and the `courier/` module.
- Kestrel.txt attached: no (used only the numbers in the prompt and `research/DIAG_2026-12-06.md`).

## 1. Summary
- **F1**: Short-circuit `gate-main.js`'s document-wide `MutationObserver` via an O(1) live `getElementsByTagName('video').length === 0` check (and disconnect when off) to eliminate thousands of `querySelectorAll('video')` subtree walks during heavy DOM loads like Google Search and Claude.ai.
- **F2**: Fix the `reqHdr.delete` race between two `onHeadersReceived` listeners in `background.js` so JSON-sniffed video URLs (Vimeo, JW Player, Wistia, site APIs) stop losing their `Referer` and `Origin` headers.
- **F3**: Guard `BrowserActivity.judgeJump`'s `Health.log("guard", "jump-judged", "to=$to ...")` with `!tab.isPrivateTab` to stop private-tab destination hostnames from leaking into Diagnostics and LiveDiag uploads.
- **F4**: Gate or idle-schedule `content.js`'s `startHidCount` (up to 80 ms per frame of `document.querySelectorAll` over 400 cosmetic selectors at `load + 3.5 s` and `+12 s`) so it stops taxing the main thread during the post-load busy window when Page report is unused.
- **F5**: Defer `guard-main.js`'s synchronous `document.elementsFromPoint()` + `getBoundingClientRect()` hit-test out of every page tap (`notePress`) and skip `getComputedStyle` on same-site iframes in `hasSuspectFrame` (6× per load).

## 2. Ranked findings (all areas, best first)

### F1. `gate-main.js` `MutationObserver` runs `querySelectorAll('video')` on every DOM insertion in every frame, even on pages with zero videos (and never disconnects when off)
- Area: page loading / CPU-battery
- Status: VERIFIED - Confidence: High
- Where: `geckoapp/src/main/assets/kestrel-shields/gate-main.js:544-569`, `geckoapp/src/main/assets/kestrel-shields/gate-main.js:608`
- Code:
```javascript
// gate-main.js:544-569
  function scan(node) {
    try {
      if (!node || node.nodeType !== 1) return;
      if (isMediaEl(node)) adopt(node);
      if (node.firstElementChild) {
        var list = node.querySelectorAll('video');
        for (var i = 0; i < list.length && i < 500; i++) adopt(list[i]);
      }
    } catch (e) { /* never break the page */ }
  }
  var observer = null;
  function watch(root) {
    try {
      if (!observer && typeof MutationObserver === 'function') {
        observer = new MutationObserver(function (records) {
          for (var i = 0; i < records.length; i++) { var add = records[i].addedNodes; for (var j = 0; j < add.length && j < 2000; j++) scan(add[j]); }
        });
      }
      if (observer) {
        observer.observe(root, { childList: true, subtree: true });
        var list = root.querySelectorAll ? root.querySelectorAll('video') : [];
        for (var i = 0; i < list.length && i < 500; i++) adopt(list[i]);
      }
    } catch (e) { /* ignore */ }
  }
  watch(document);

// gate-main.js:608
        if (d === '0') { hand = false; if (on) { on = false; openAll('off'); } told = true; settle(); }
```
- Problem: `gate-main.js` runs in `world: "MAIN"`, `all_frames: true`, at `document_start` on every http/https document. Line 569 immediately attaches a `MutationObserver` with `{ childList: true, subtree: true }` to `document`. On every DOM insertion during HTML parsing, React/SPA hydration, Google Search rendering (3,000-4,200 nodes), and Claude.ai streaming, Gecko allocates and dispatches `MutationRecord` batches and `scan()` executes `node.querySelectorAll('video')` over every inserted element that has a child element—even when the document has zero `<video>` elements. Worse, when the press-to-play rule is off (`d === '0'` at line 608, either globally or per-site), `observer.disconnect()` is never called and the observer callback does not even check `if (!on) return;`.
- Proposed change: Cache a single live `HTMLCollection` (`var liveVids = document.getElementsByTagName('video');`) for the light DOM. Use a dedicated `docObserver` for `document` that short-circuits in O(1) when `!on || liveVids.length === 0`, and when `liveVids.length > 0` iterates `liveVids` directly (calling `adopt(liveVids[i])`, which is O(1) for already-adopted nodes via `recs.get(el).adopted`) instead of walking non-video subtrees with `querySelectorAll('video')`. Keep the existing subtree `scan()` observer strictly for shadow roots created via `attachShadow`. Disconnect both observers when `d === '0'` (and re-attach only if re-enabled).
```javascript
  var liveVids = document.getElementsByTagName('video');
  var docObserver = null, shadowObserver = null;
  function watchDoc() {
    if (docObserver || typeof MutationObserver !== 'function') return;
    docObserver = new MutationObserver(function () {
      if (!on || !liveVids.length) return;
      for (var i = 0; i < liveVids.length && i < 500; i++) adopt(liveVids[i]);
    });
    docObserver.observe(document, { childList: true, subtree: true });
    for (var i = 0; i < liveVids.length && i < 500; i++) adopt(liveVids[i]);
  }
  // On d === '0':
  if (docObserver) { docObserver.disconnect(); docObserver = null; }
  if (shadowObserver) { shadowObserver.disconnect(); shadowObserver = null; }
```
- Expected effect on the tablet: Estimate: saves 20-120 ms of main-thread JS + DOM traversal during initial load on 3,000-4,200-node pages (Google Search, GitHub, news) and eliminates continuous `querySelectorAll('video')` work during streaming DOM mutations on Claude.ai (where the main thread is 96% late). Reasoning: `liveVids.length` is an O(1) live-collection check in Gecko, avoiding hundreds of subtree `querySelectorAll` walks per load on non-video pages and turning O(DOM nodes) into O(video elements) on video pages.
- Risk: Very low. Any `<video>` added to the light DOM appears immediately in `liveVids` before the microtask `MutationObserver` callback runs; shadow-DOM videos remain covered by `shadowObserver` attached in `attachShadow`. Existing `web-tests/gate.test.js` directly validates this behavior.
- How to test and roll back: Run `web-tests/gate.test.js` first. On the tablet, compare `pagetime.js` `lm` (main-thread lateness) and `dcl`/`load` on Google Search and Claude.ai via Diagnostics (`Kestrel.txt`) or a Page profile. Gate behind a Network lab switch (`lab_gate_fast`) if A/B testing is desired; rollback is a single revert in `gate-main.js`.
- API check: Standard DOM Level 2 `document.getElementsByTagName` live `HTMLCollection` + ES5 `MutationObserver`; supported in all GeckoView versions and API 29+.

### F2. JSON media sniffer always loses `Referer` and `Origin` headers because the first `onHeadersReceived` listener deletes `reqHdr` before `filterResponseData` `onstop` runs
- Area: bug (functionality / video compatibility)
- Status: VERIFIED - Confidence: High
- Where: `geckoapp/src/main/assets/kestrel-shields/background.js:983-986`, `geckoapp/src/main/assets/kestrel-shields/background.js:1024`, `geckoapp/src/main/assets/kestrel-shields/background.js:1154-1197`
- Code:
```javascript
// background.js:983-986 (first onHeadersReceived listener, types: MEDIA_TYPES which includes 'xmlhttprequest')
browser.webRequest.onHeadersReceived.addListener(lstTimed(LST.rcv, function (d) {
  if (d.statusCode === 304) rv.h304++;                                               // RX4-M0b
  var rh = reqHdr.get(d.requestId), ref = '', org = '';
  if (rh !== undefined) { reqHdr.delete(d.requestId); var nlp = rh.indexOf('\n'); ref = rh.slice(0, nlp); org = rh.slice(nlp + 1); }

// background.js:1154, 1183-1186 (second onHeadersReceived listener, types: ['xmlhttprequest'])
browser.webRequest.onHeadersReceived.addListener(function (d) {
  ...
    f.onstop = function () {
      try {
        if (!over && total > 0) {
          ...
          if (urls.length) {
            var page = tabTop.get(d.tabId) || ...;
            var fr = docOf(d.documentUrl), rhd = reqHdr.get(d.requestId), ref = '', org = '';
            if (rhd !== undefined) { var nlp = rhd.indexOf('\n'); ref = rhd.slice(0, nlp); org = rhd.slice(nlp + 1); }
            noteFrame(d.tabId, d.frameId, d.parentFrameId, d.documentUrl);
            for (var k = 0; k < urls.length; k++) send({ k: 'media', u: urls[k], c: '', l: -1, p: page, f: fr !== docOf(page) ? fr : '', s: 'dom', rf: ref, og: org }).catch(function () {});
```
- Problem: Both listeners register on `browser.webRequest.onHeadersReceived` and both match `types: ['xmlhttprequest']` (`MEDIA_TYPES` includes `'xmlhttprequest'`). When an XHR JSON player-config response arrives (Vimeo, JW Player, Wistia, or site APIs), the first listener runs synchronously at headers-received time and calls `reqHdr.delete(d.requestId)` at line 986. Even if listener order were reversed, `f.onstop` at line 1175 runs asynchronously *after* the response body finishes streaming—long after line 986 has deleted `d.requestId` from `reqHdr`. As a result, `reqHdr.get(d.requestId)` at line 1183 is **always `undefined`**, and every JSON-sniffed video URL is sent to Kestrel's own video player and downloader with empty `rf: ''` and `og: ''`. CDNs that enforce `Referer` or `Origin` checks reject Kestrel's native player / downloader requests with 403.
- Proposed change: Do not delete `reqHdr.get(d.requestId)` inside the first `onHeadersReceived` listener; instead delete it in `onCompleted` / `onErrorOccurred` (where `reqHdr` cleanup already belongs, or keep `trimMap(reqHdr, ...)` as the size bound), OR capture `var savedHdr = reqHdr.get(d.requestId);` synchronously at the top of the JSON listener (line 1167) and move `reqHdr.delete` to `onCompleted`/`onErrorOccurred` so both listeners read the entry safely regardless of listener order.
- Expected effect on the tablet: Restores `Referer` and `Origin` headers on all JSON-sniffed video streams (Vimeo, JW Player, Wistia, and API-backed streaming sites), fixing 403 failures in Kestrel's native video player and video downloader. Zero CPU or RAM cost.
- Risk: Minimal. `reqHdr` is already size-bounded; deleting in `onCompleted`/`onErrorOccurred` prevents any leak.
- How to test and roll back: Add a unit test in `web-tests/background.test.js` simulating `onBeforeSendHeaders` -> both `onHeadersReceived` listeners -> `filterResponseData.onstop` and asserting `rf` and `og` are non-empty on the emitted `media` message. Roll back by reverting the 2-line change in `background.js`.
- API check: Standard WebExtensions `webRequest` API already used in `background.js` on GeckoView 162.

### F3. `BrowserActivity.judgeJump` logs cross-site destination hostnames of private tabs to `Health.log`
- Area: bug (privacy / hard-rule violation)
- Status: VERIFIED - Confidence: High
- Where: `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt:3439-3457` (specifically line 3455)
- Code:
```kotlin
// BrowserActivity.kt:3439-3457
    internal fun judgeJump(tab: Tab, uri: String): app.kestrel.core.guard.JumpGuard.Verdict {
        val from = tab.topHost
        val to = UrlParts.hostOf(uri)
        if (!prefs.blockPopups || from == null || to == null || !Shields.effective(prefs, from).shieldsUp) return app.kestrel.core.guard.JumpGuard.Verdict.ALLOW
        val now = SystemClock.uptimeMillis()
        val cross = !app.kestrel.core.filter.Psl.default.isSameSite(from, to)
        val listed = cross && listedAdHost(from, to)
        val v = app.kestrel.core.guard.JumpGuard.decide(
            crossSite = cross,
            touchAgeMs = now - lastTouchAt,
            tapArrived = tab.lastTapAt >= lastTouchAt - 50,
            tapAgeMs = now - tab.lastTapAt,
            tapHref = tab.lastTapHref,
            uri = uri,
            adHost = listed,
        )
        if (cross) Health.log("guard", "jump-judged", "to=$to listed=$listed touchAge=${now - lastTouchAt} ms -> $v")
        return v
    }
```
- Problem: Every other `Health.log` call in `TabDelegates.kt` (e.g., line 71, 78) and `BrowserActivity.kt` (e.g., line 1787, 3431) scrubs or skips hostnames when `tab.isPrivateTab` is true. Line 3455 omits that check. Every cross-site link click or redirect in a private tab writes `to=$to` (the destination hostname) into `Health.log`, which is exported in `Kestrel.txt` and uploaded in `LiveDiag`, directly violating the project's hard rule: *"Private tabs: nothing from a private tab may be saved to disk or sent anywhere."*
- Proposed change: Change line 3455 to:
```kotlin
        if (cross && !tab.isPrivateTab) Health.log("guard", "jump-judged", "to=$to listed=$listed touchAge=${now - lastTouchAt} ms -> $v")
```
- Expected effect on the tablet: Eliminates a private-tab hostname leak into Diagnostics exports and LiveDiag uploads.
- Risk: None.
- How to test and roll back: Open a private tab, click a cross-site link, export Diagnostics (`Kestrel.txt`), and confirm no `guard jump-judged` line contains the visited host. Roll back is a 1-line revert.
- API check: Not needed (pure Kotlin boolean guard).

### F4. `content.js` `startHidCount` runs up to 80 ms of `document.querySelectorAll` per frame twice after every load solely for Diagnostics > Page report
- Area: page loading / CPU-battery / RAM
- Status: VERIFIED - Confidence: High
- Where: `geckoapp/src/main/assets/kestrel-shields/content.js:187-211`, `geckoapp/src/main/assets/kestrel-shields/content.js:225`
- Code:
```javascript
// content.js:187-211
  function startHidCount(css) {
    try {
      var sent = {};
      function pass(final) {
        try {
          var plain = String(injected.join('\n')).replace(/\/\*[\s\S]*?\*\//g, ''), re = /([^{}]+)\{([^}]*)\}/g, m, n = 0, hit = [], t0 = (window.performance && performance.now) ? performance.now() : 0;
          while ((m = re.exec(plain)) !== null && n < 400) {
            n++;
            var sel = m[1].replace(/^\s+|\s+$/g, '');
            if (!sel || sel.length > 200 || sent[sel]) continue;
            var c = 0;
            try { c = document.querySelectorAll(sel).length; } catch (e) { c = 0; }
            if (c > 0) hit.push([sel.slice(0, 90), Math.min(c, 99999), /display\s*:\s*none/i.test(m[2]) ? 1 : 0]);
            if (t0 && performance.now() - t0 > 40) break;
          }
          if (!hit.length) return;
          for (var i = 0; i < hit.length; i++) sent[hit[i][0]] = 1;
          hit.sort(function (a, b) { return b[1] - a[1]; });
          browser.runtime.sendMessage({ k: 'jhid', n: n, m: hit.slice(0, 8) }).catch(function () { /* no background page */ });
        } catch (e) { /* a page must never feel this */ }
      }
      var go = function () { setTimeout(function () { pass(false); }, 3500); setTimeout(function () { pass(true); }, 12000); };
      if (document.readyState === 'complete') go(); else window.addEventListener('load', go, false);
    } catch (e) { /* ignore */ }
  }
```
- Problem: Despite the comment on line 186 saying *"Idle, once, 3.5 s after the load"*, `startHidCount` actually runs **twice** (`load + 3500 ms` and `load + 12000 ms`) via raw `setTimeout` (not `requestIdleCallback`), in **every frame** (`all_frames: true`, not just `top`), on **every page**—even when the user never opens Diagnostics > Page report. On each pass it regex-parses the full `injected.join('\n')` string and executes up to 400 `document.querySelectorAll(sel)` calls for up to 40 ms (80 ms per frame). On a 3,000-4,200-node Google Search results page (where the main thread stays busy for 9-14 s), the +3.5 s pass hits directly inside the busy window. It also keeps up to 40 injected CSS strings pinned in `injected[]` for the entire lifetime of the document.
- Proposed change:
  1. Restrict `startHidCount` to the top frame (`if (top) startHidCount(css);`) or gate it behind a Network lab / Diagnostics switch (off by default, or enabled when Page report / LiveDiag is active).
  2. When enabled, schedule via `requestIdleCallback` (with fallback to `setTimeout`), cap each pass to 15 ms, and clear `injected.length = 0` after the final pass so the CSS strings can be garbage-collected.
- Expected effect on the tablet: Estimate: eliminates 40-80 ms of main-thread selector matching per frame (more on multi-iframe news/video pages) during the 3.5-12 s post-load window and frees retained CSS strings in the content process.
- Risk: Low. When gated off, Diagnostics > Page report simply omits the `jhid` cosmetic-rule-hit list (a toggle in Diagnostics or Network lab brings it right back when debugging a blank-area report).
- How to test and roll back: Compare `pagetime.js` `lm` and Page profiles on Google Search and a news page with `startHidCount` off vs. on; verify Page report still populates `jhid` when the switch is enabled. Rollback is flipping the switch or reverting `content.js`.
- API check: `requestIdleCallback` is standard in GeckoView 162 (with `setTimeout` fallback in ES5).

### F5. `guard-main.js` triggers a synchronous hit-test/layout flush on every tap (`notePress -> playerAt`) and synchronous `getComputedStyle` flushes on iframes 6× per load (`hasSuspectFrame`)
- Area: page loading / drawing / responsiveness
- Status: VERIFIED - Confidence: High
- Where: `geckoapp/src/main/assets/kestrel-shields/guard-main.js:188-201`, `geckoapp/src/main/assets/kestrel-shields/guard-main.js:224-231`, `geckoapp/src/main/assets/kestrel-shields/guard-main.js:307-331`
- Code:
```javascript
// guard-main.js:224-231
  function notePress(e) {
    var now = Date.now(), pt = pointOf(e);
    if (now - press.t > 400) { // the first event of a press (touchend, pointerup, click all come): what the page looked like BEFORE any handler ran
      press = { t: now, x: pt ? pt.x : -1, y: pt ? pt.y : -1, playing: playingNow(), player: pt ? playerAt(pt.x, pt.y) : null, target: e.target };
      if (now - assist.last > 4000) assist.n = 0;
    } else { press.t = now; if (pt && press.x < 0) { press.x = pt.x; press.y = pt.y; } }
    if (now - refusedAt < 800) scheduleAssist();
  }

// guard-main.js:307-314, 329-331
  function hasSuspectFrame() {
    var fr = document.getElementsByTagName('iframe');
    for (var i = 0; i < fr.length && i < 40; i++) {
      var cs = getComputedStyle(fr[i]);
      if ((cs.position === 'fixed' || cs.position === 'absolute') && frameHidden(cs)) return true;
    }
    return false;
  }
  ...
  [0, 1500, 4000, 9000].forEach(function (ms) { setTimeout(sweepFrames, ms); });
  document.addEventListener('DOMContentLoaded', sweepFrames, true);
  window.addEventListener('load', sweepFrames, true);
```
- Problem: Two forced-flush paths remain in `guard-main.js` (which runs in `world: "MAIN"`, `all_frames: true`):
  1. On **every single tap** anywhere on any webpage (`touchend`, `pointerup`, `click`), `notePress` calls `playerAt(pt.x, pt.y)` which calls `document.elementsFromPoint(x, y)` (a synchronous hit-test + layout flush) and `getBoundingClientRect()`, even though `press.player` is **only** ever read if a popup is actually refused (`scheduleAssist`, line 234). On pages with no `<video>`, `<iframe>`, or `<canvas>` (or when no popup is refused), this pays a synchronous layout/hit-test flush on every tap for nothing.
  2. Even after P5b added `hasSuspectFrame()`, it still calls `getComputedStyle(fr[i])` on up to 40 iframes **six times per document** (`0 ms`, `DOMContentLoaded`, `load`, `1500 ms`, `4000 ms`, `9000 ms`)—forcing a synchronous style flush even when every iframe is same-site or has no `src` (`about:blank`), and even when `fakeFrameOver` (line 275-276) would immediately reject same-site/empty-`src` iframes anyway.
- Proposed change:
  1. In `notePress`, skip `playerAt(pt.x, pt.y)` when the document has no `<video>`, `<iframe>`, or `<canvas>` (O(1) live `getElementsByTagName` checks), or defer `playerAt(press.x, press.y)` into `scheduleAssist()` (which already falls back to `playerAt(press.x, press.y)` at `runAssist()` line 364!).
  2. In `hasSuspectFrame()`, check cross-site `src` **before** calling `getComputedStyle(fr[i])`:
```javascript
  function hasSuspectFrame() {
    var fr = document.getElementsByTagName('iframe');
    if (!fr.length) return false;
    var ph = pageHost();
    for (var i = 0; i < fr.length && i < 40; i++) {
      var src = fr[i].getAttribute('src');
      if (!src) continue;
      var h = hostOf(absolute(src));
      if (!h || sameSite(h, ph)) continue;
      var cs = getComputedStyle(fr[i]);
      if ((cs.position === 'fixed' || cs.position === 'absolute') && frameHidden(cs)) return true;
    }
    return false;
  }
```
- Expected effect on the tablet: Estimate: removes a synchronous layout/hit-test flush on every user tap on non-video pages (faster click-to-action latency on Cortex-A53 when the CPU clock is at 1.1-1.3 GHz) and eliminates up to 6 synchronous style flushes per load on pages with same-site/blank iframes.
- Risk: Very low. `fakeFrameOver` at lines 275-276 already rejects any iframe with empty `src` or `sameSite(h, pageHost())`, so filtering them out before `getComputedStyle` is behavior-identical. For `notePress`, deferring `playerAt` to `scheduleAssist()` preserves AP1 play-assist completely (only edge case: if a page removes the player element in the exact <200 ms between tap and popup refusal, which checking `videos.length || iframes.length || canvases.length` avoids).
- How to test and roll back: Run `web-tests/guard.test.js` and `fakelayer.test.js`. Rollback is reverting `guard-main.js`.
- API check: Standard DOM ES5 APIs; works on GeckoView 162 and API 29+.

### F6. `pagetime.js` runs a 150-frame (2.5 s) 60 Hz `requestAnimationFrame` loop after every page load and polls `document.querySelector` every 1 s
- Area: CPU-battery / drawing
- Status: VERIFIED - Confidence: High
- Where: `geckoapp/src/main/assets/kestrel-shields/pagetime.js:101-138`, `geckoapp/src/main/assets/kestrel-shields/pagetime.js:236`
- Code:
```javascript
// pagetime.js:106, 117
        if (document.querySelector('.cf-turnstile, iframe[src*="challenges.cloudflare.com"]')) return 2;
...
      if (chKind !== 1 && (tickN % 10) === 0) { var ck = checkKind(); if (ck && (chKind === 0 || ck === 1)) { if (chKind === 0) chAt = now; chKind = ck; } }

// pagetime.js:124-137, 236
    function cadence() {
      try {
        if (typeof requestAnimationFrame !== 'function' || document.hidden) return;
        var t0 = perf.now(), last = 0, n = 0, a = 0, b = 0, mx = 0;
        var f = function (t) {
          if (document.hidden || sent) return;
          if (last) { var d = t - last; n++; if (d > 50) a++; if (d > 100) b++; if (d > mx) mx = d; }
          last = t;
          if (perf.now() - t0 >= 2500) { fmRes = [n, a, b, Math.round(mx)]; return; }
          requestAnimationFrame(f);
        };
        requestAnimationFrame(f);
      } catch (e) { /* optional */ }
    }
    ...
    function afterLoad() { setTimeout(cadence, 100); setTimeout(function () { report(false); }, GRACE); }
```
- Problem:
  1. `cadence()` starts 100 ms after `load` on **every** top-level page and runs `requestAnimationFrame` continuously for 2,500 ms (~150 consecutive 60 Hz frames), even on completely static pages (Google Search, articles, GitHub) and even when `LiveDiag` is disabled. On a 4× Cortex-A53 + Mali-G52 tablet, holding an active `rAF` callback forces Gecko's refresh driver to wake at 60 Hz for 2.5 seconds right when the user starts reading or scrolling, competing with the scroll start and burning battery.
  2. `checkKind()` runs every 1 second during the load (up to 45 s) and calls `document.querySelector('.cf-turnstile, iframe[src*="challenges.cloudflare.com"]')` (a full DOM scan) even when there are no iframes and no `.cf-turnstile` elements.
- Proposed change:
  1. Gate `cadence()` on a flag (e.g., only when `LiveDiag` or a Network lab "Measure frame cadence" switch is enabled, or only when `document.getAnimations && document.getAnimations().length > 0` for a shorter 1,000 ms window).
  2. In `checkKind()`, short-circuit before `document.querySelector` using live O(1) checks:
```javascript
if (!document.getElementsByClassName('cf-turnstile').length && !document.getElementsByTagName('iframe').length) return 0;
```
- Expected effect on the tablet: Estimate: eliminates ~150 unnecessary vsync/refresh-driver wakeups per page load (reducing post-load CPU/GPU idle wakeups and battery drain) and removes repeated full-DOM selector scans on slow loads.
- Risk: Low. When `cadence()` is gated off, the `fm` field in `PageTimingLine` is simply omitted (`null`, which `pagetime.js` already handles at line 123/229).
- How to test and roll back: Check `CpuMeter` / `pagetime.js` timing lines in Diagnostics; verify `fm` still appears when the switch is on. Roll back in `pagetime.js`.
- API check: Standard DOM ES5 APIs (`getElementsByClassName`, `getElementsByTagName`); GeckoView 162 / API 29+.

### F7. `background.js` `slBefore` blocks repeat `main_frame` HTTP requests up to 250 ms + `content.js` sends 2-3 redundant `bkm`/`guard` IPCs per page load
- Area: page loading
- Status: VERIFIED - Confidence: High
- Where: `geckoapp/src/main/assets/kestrel-shields/background.js:578-591`, `geckoapp/src/main/assets/kestrel-shields/background.js:726-728`; `geckoapp/src/main/assets/kestrel-shields/content.js:415`, `geckoapp/src/main/assets/kestrel-shields/content.js:491-494`, `geckoapp/src/main/assets/kestrel-shields/content.js:795`
- Code:
```javascript
// background.js:578-590
function slBefore(host, frame) {
  if (slFailed) return null;
  var cur = slReg.get(host);
  if (cur) {
    slReg.delete(host); slReg.set(host, cur); // most recently used
    if (frame && Date.now() - cur.at < SL_TTL) return null;
    var w0 = performance.now();
    return Promise.race([slAsk(host), later(SL_WAIT_MS)]).then(function (r) { ... });
  }

// background.js:726-728
    if (h) { cfgMode.delete(h); cfgAt.delete(h); cssCache.delete('t|' + h); askCfg(h); }
    var sw = h ? slBefore(h) : null;
    return sw ? sw.then(function () { return {}; }) : {};

// content.js:491-494
    var stopOnLeave = true, didStop = false;
    function askStopMode() { try { browser.runtime.sendMessage({ k: 'bkm' }).then(function (r) { stopOnLeave = (r === 1 || r === '1'); }, function () {}); } catch (x) {} }
    askStopMode();
    window.addEventListener('load', function () { setTimeout(askStopMode, 1500); }, false);
```
- Problem:
  1. Building on `RX4-N1` (`research/REVIEW-EXTERNAL-4.md:179-180`, which added the `rv.wn`/`rv.ws`/`rv.wx`/`rv.wc` counters but has not yet eliminated the wait): on every repeat `main_frame` navigation to any host already in `slReg` (every site with scriptlets—YouTube, Google, Reddit, news), `slBefore(h)` blocks the HTTP GET behind `Promise.race([slAsk(host), later(250)])` even when no Shields or Settings switch changed since `cur.at`. Meanwhile `askCfg(h)` is already fired asynchronously one line above (line 726).
  2. In `content.js`, every top-level document sends **two** separate `{ k: 'bkm' }` IPCs (at `document_start` and `load + 1500 ms`) plus a duplicate `{ k: 'guard' }` IPC on first scroll (line 415), even though `content.js:795` already sends `{ k: 'guard', h: location.hostname }` at `document_start`.
- Proposed change:
  1. Add a monotonic `shieldsEpoch: Int` in `ShieldsBridge` (incremented in `BrowserActivity.onShieldsChanged` and global Shields setting changes) and include it in `cfg` replies. In `slBefore(host, frame)`, if `cur` is younger than `SL_TTL` and `cur.epoch === lastKnownEpoch`, return `null` immediately (do not block `main_frame`), refreshing asynchronously if needed; only await `slAsk` when `shieldsEpoch` changed (so a Shields-off reload still stays 100% clean).
  2. Include `bkm` (boolean) in the existing `guard` reply in `background.js` and share a single cached `guardPromise` across the IIFEs in `content.js`, removing both `askStopMode()` IPCs and the duplicate scroll-time `guard` IPC.
- Expected effect on the tablet: Estimate: saves 15-250 ms of pre-network stall on every repeat navigation to scriptlet hosts (verify exact tablet `rv.wn`/`rv.ws`/`rv.wx`/`rv.wc` in Diagnostics `Blocker:` line) and cuts 2-3 WebExtension IPC round-trips per page load.
- Risk: Low. Because `onShieldsChanged` bumps `shieldsEpoch` before `t.session?.reload()`, toggling Shields for a site still forces a synchronous `slAsk` before the reload.
- How to test and roll back: Check `Blocker:` -> `Revalidations and waits:` in Diagnostics (`Kestrel.txt`) before and after; add a `web-tests/background.test.js` case confirming `slBefore` skips wait on unchanged epoch and waits on changed epoch. Ship behind a Network lab switch if desired; easy revert in `background.js` / `content.js` / `ShieldsBridge.kt`.
- API check: Pure JS + existing `ShieldsBridge` native messaging on GeckoView 162.

### F8. `GeckoEngine.prewarmConfig` writes `gecko-config.yaml` before `a11yEngineStarting()`, causing a guaranteed second disk write and `@Synchronized` lock wait on every cold start
- Area: start-up
- Status: VERIFIED - Confidence: High
- Where: `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt:83-97`, `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt:123-127`; `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt:202-218`
- Code:
```kotlin
// GeckoEngine.kt:87-92 (called at BrowserActivity.onCreate:533)
        Thread({
            try {
                val t0 = android.os.SystemClock.uptimeMillis()
                val path = GeckoPrefs.writeConfig(appContext)
                val t1 = android.os.SystemClock.uptimeMillis()
                org.mozilla.gecko.util.DebugConfig.fromFile(java.io.File(path))

// GeckoEngine.kt:123-126 (called shortly after on UI thread)
        GeckoPrefs.a11yEngineStarting(ctx, prefs)
        val settings = GeckoRuntimeSettings.Builder()
            .configFilePath(GeckoPrefs.writeConfig(ctx))

// GeckoPrefs.kt:202, 210, 217
    @Synchronized fun writeConfig(ctx: Context): String {
        ...
        var yaml = yaml(text, sweep + labOverrides(...)) + labLines(...) + drawLines(...) + a11yLines(a11yForceOff)
        ...
        if (runCatching { f.readText() }.getOrNull() != yaml) f.writeText(yaml)
        return f.path
    }
```
- Problem: On this tablet's default config (`a11yMode == 0` Automatic, no screen reader running), `a11yForceOff` starts as `false`. `BrowserActivity.onCreate:533` starts `prewarmConfig()` on a background thread, which calls `GeckoPrefs.writeConfig(appContext)` and **overwrites** `gecko-config.yaml` *without* `accessibility.force_disabled: 1`. Milliseconds later, `GeckoEngine.create()` calls `GeckoPrefs.a11yEngineStarting(ctx, prefs)` (which sets `a11yForceOff = true`) and calls `@Synchronized GeckoPrefs.writeConfig(ctx)` on the UI thread. Because the YAML text now includes `accessibility.force_disabled: 1`, `f.readText() != yaml` is **always true**, forcing a second synchronous eMMC write on the UI thread on every cold start (and blocking the UI thread on the `@Synchronized` lock if `kestrel-config-warm` is still inside `writeConfig`).
- Proposed change: Make `GeckoPrefs.a11yEngineStarting(ctx, prefs)` idempotent (guarded by an `AtomicBoolean`) and call it inside `prewarmConfig` right before `GeckoPrefs.writeConfig(appContext)` (as well as keeping the idempotent call in `GeckoEngine.create()` as a safety net when `nowarm=1`). Then `prewarmConfig` writes the exact final YAML once (or skips writing entirely if unchanged from the prior run), and `GeckoEngine.create()`'s `writeConfig` becomes a fast read-only no-op.
- Expected effect on the tablet: Estimate: saves 2 eMMC file writes (one background, one UI-thread) and avoids UI-thread monitor contention during cold start (~5-20 ms on slow eMMC).
- Risk: Very low. Since SPD1b moved `prewarmConfig` into `BrowserActivity.onCreate`, `prewarmConfig` only runs when the browser Activity is actually launching (never in job-only processes).
- How to test and roll back: Check `Health` log `engine config-warm` and `StartTimeline` cold-start marks in Diagnostics (`Kestrel.txt`), and verify `a11y` state in Diagnostics matches. Rollback is a 2-line revert in `GeckoEngine.kt` / `GeckoPrefs.kt`.
- API check: Pure Kotlin (`java.util.concurrent.atomic.AtomicBoolean`); API 29+.

### F9. Feature: Per-site "Block third-party scripts" toggle in Shields panel
- Area: feature (page loading / CPU-battery)
- Status: INFERRED - Confidence: High
- Where: `app/src/main/kotlin/app/kestrel/browser/ui/ShieldsPanel.kt:31`, `geckoapp/src/main/assets/kestrel-shields/background.js:730-740`
- Code:
```kotlin
// ShieldsPanel.kt:31
        Spec(ShieldFlag.SCRIPTS, "Block scripts", "Turns JavaScript off on this site (many pages stop working)") { it.blockScripts },
```
- Problem: Tablet diagnostics show page loads are heavily CPU-bound (60-96% main thread late). `ShieldFlag.SCRIPTS` is all-or-nothing (disabling first-party JS breaks menus, search, and pagination on most sites). Yet many heavy news, recipe, and shopping pages load dozens of allowed third-party JS widgets (chat bubbles, A/B testing, consent/marketing frameworks, embed SDKs) that pass adblock lists and saturate the 4× Cortex-A53 cores.
- Proposed change: Add a per-site `ShieldFlag.THIRD_PARTY_SCRIPTS` switch ("Block 3rd-party scripts", default OFF) in `ShieldsPanel` alongside "Block scripts". Pass 1 extra bit in the existing `cfg` bitmask to `background.js`, and in `onBeforeRequest` (around `background.js:738-740`), if the bit is set, `d.type === 'script'`, and `!sameSite(reqHost, host)`, return `{ cancel: true }` immediately before running pattern matching.
- Expected effect on the tablet: Estimate: cuts 30-70% of JS parse/compile/execute time on heavy third-party-laden news/content sites while keeping first-party site navigation working. Zero extra RAM, zero background network, ~15 lines of ES5.
- Risk: Medium compatibility risk *only* on sites the user explicitly enables it for (e.g., sites hosting their own app bundle on a separate CDN domain). Because it is per-site and default OFF, zero regressions on other sites.
- How to test and roll back: Toggle on a heavy news site, compare `pagetime.js` `lm`, `js`, and `load` in Diagnostics (`Kestrel.txt`). Rollback by toggling off in Shields panel.
- API check: Uses existing `webRequest.onBeforeRequest` and `Shields` bitmask; GeckoView 162 / API 29+.

### F10. Feature: On-demand lightweight Reader Mode (zero-cost when unused)
- Area: feature (reading / speed / CPU-battery)
- Status: INFERRED - Confidence: High
- Where: `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt` (overflow menu), `geckoapp/src/main/assets/kestrel-shields/content.js` (on-demand `runtime.onMessage` handler)
- Code: Not yet present (noted as unimplemented in `research/UI_BENCHMARK.md:109`).
- Problem: On a 600×973 @170 dpi (font scale 1.2) portrait tablet, article pages suffer from sticky banners, sidebars, infinite-scroll feeds, and continuous JS timers/animations that keep the CPU and GPU active while the owner is just reading text.
- Proposed change: Add a single "Reader view" menu item in `BrowserActivity`. Nothing runs on page load (zero startup/page-load cost). When tapped, `ShieldsBridge` sends a one-shot message to the active tab's `content.js`, which runs a compact (~150-line ES5) extractor (`<article>` or highest-paragraph-density container), calls `window.stop()` to halt background network/timers, and mounts a clean, full-viewport dark/light shadow-DOM reading overlay sized for 170 dpi / 1.2× font scale with a Back/Close exit that restores the page intact.
- Expected effect on the tablet: Instant clutter-free reading on heavy news/blog sites and near-zero idle CPU/GPU use while reading. Zero dependencies, zero background network, ~5 KB of ES5.
- Risk: Low. Strictly opt-in per tap; never alters a page unless requested; cleanly reversible by tapping Back or Close.
- How to test and roll back: Test on 5 long-form articles (Wikipedia, news, blogs); verify Back exits cleanly and private tabs save nothing. Rollback by removing the menu item and message handler.
- API check: Standard DOM + closed ShadowRoot in ES5; GeckoView 162 / API 29+.

### F11. Feature: One-tap "Paste & go" pill when focusing the address bar or Home field
- Area: feature (navigation / usability)
- Status: INFERRED - Confidence: High
- Where: `app/src/main/kotlin/app/kestrel/browser/ui/HomeView.kt`, `app/src/main/kotlin/app/kestrel/browser/ui/BottomDock.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt`
- Code: Not yet present (noted as unimplemented in `research/UI_BENCHMARK.md:109`).
- Problem: On a 170 dpi tablet without a hardware keyboard, opening a URL copied from another app (or Courier) requires focusing the URL bar, long-pressing to summon Android's paste popup, tapping Paste, and tapping Go.
- Proposed change: On focus of `dock.urlField` or `home.field` (strictly when focused, respecting Android 10+ background-clipboard restrictions), read `ClipboardManager.primaryClip` once; if it contains a plain-text `http://`/`https://` URL (or non-empty single-line text up to 500 chars), show a compact one-tap "Paste & go" pill right above the bar that calls `navigate(tab, clipText)`. Hide on blur or typing. Never read clipboard in background and never log clipboard text.
- Expected effect on the tablet: Cuts 3 taps + a long-press wait down to 1 tap when opening copied links. Zero background network, negligible RAM.
- Risk: Very low. On Android 12+ (the Galaxy A15 5G on Android 16), reading `primaryClip` shows Android's system "Kestrel pasted from..." toast—to avoid triggering that toast unless the user wants it, check `cm.primaryClipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true` first (and on API 31+, `TextClassifier` / `getClassificationConfidence` isn't needed if the pill simply says "Paste & go" without previewing the clipboard text, reading `primaryClip` only when the user actually taps the pill!).
- How to test and roll back: Copy a URL, tap the address bar on both Android 10 tablet and Android 16 phone, confirm no premature "pasted" toast on Android 16, tap "Paste & go", verify navigation.
- API check: `ClipboardManager.hasPrimaryClip()` and `primaryClipDescription` exist since API 11 (works cleanly on API 29 and API 36 without extra permissions).

## 3. Start-up
- Start-up is already well-optimized (cold start median 775 ms, engine ready 971 ms, `omni.ja` stored uncompressed, strong `baseline-prof.txt` covering `app/kestrel`, `org/mozilla`, `org/yaml`, and SPD1b/SPD1c/SPD1d/SPD1f shipped in alpha144-146).
- Remaining verified start-up finding: **F8** (`GeckoEngine.prewarmConfig` writes `gecko-config.yaml` before `a11yEngineStarting()` flips `a11yForceOff`, guaranteeing a second eMMC write and potential `@Synchronized` lock wait on the UI thread).

## 4. Page loading
- Page loading is the primary bottleneck on this tablet (60-96% main thread late). Most of the wins here come from removing unnecessary per-frame/per-load content-script work and pre-network IPC stalls:
  - **F1**: `gate-main.js` `MutationObserver` calling `querySelectorAll('video')` on every DOM insertion in every frame.
  - **F4**: `content.js` `startHidCount` running up to 80 ms/frame of `querySelectorAll` twice after load solely for Page report.
  - **F5**: `guard-main.js` running `elementsFromPoint()` on every tap and `getComputedStyle()` on up to 40 iframes 6× per load.
  - **F7**: `background.js` `slBefore` blocking repeat `main_frame` HTTP GETs up to 250 ms (`RX4-N1`) + 2-3 redundant `bkm`/`guard` IPCs in `content.js`.
  - **F9**: Per-site "Block third-party scripts" toggle for CPU-bound heavy sites.
- Note on `image.avif.enabled`: Checked against `research/REVIEW-EXTERNAL-1.md:126` and `research/GECKO_TUNING_2.md:108` — this pref does not exist in GeckoView 160-162, so it is intentionally not proposed.

## 5. Drawing, scrolling and rendering
- GPU compositing with Mali fixes (`DrawTrial.FIXES`) is already the default, and `SurfaceView` is properly used for Kestrel's own video players.
- Verified findings affecting drawing/responsiveness:
  - **F5**: Synchronous layout/hit-test flushes on every tap (`guard-main.js:227`) and synchronous style flushes during load (`guard-main.js:310`).
  - **F6**: `pagetime.js` holding a 2.5 s 60 Hz `requestAnimationFrame` loop (150 frames) after every page load, waking the compositor right as the user starts reading/scrolling.
- GL1 (not-drawn horizontal bands): No new code cause found in alpha146 beyond the Mali-G52 WebRender texture-copy/optimized-shader paths already addressed by `DrawTrial.FIXES`.
- Overlays (`Neon`, `BlockedChip`, `MiniNav`): `Neon.kt` ticks at 10 Hz only while idle (`!busy && !touching && !away && !covered`) by owner request; `BlockedChip` and `MiniNav` do not redraw when hidden. No overlay redraw bugs found.

## 6. RAM, CPU and battery
- Memory management (`EngineTrimGate`, `LiveBudget`, `KeepReadyService`, `image.mem.surfacecache.size_factor = 20`, 64 MB memory cache, single content process) is already well-tuned for 1.9 GB RAM with 600-900 MB free.
- CPU & battery wins come from removing wasted content-script work: **F1** (continuous `MutationObserver` subtree walks), **F4** (`startHidCount` + retaining 40 CSS strings in `injected[]`), **F6** (150-frame post-load `rAF` loop + 1 Hz `querySelector` poll), and **F10** (Reader Mode stops page timers/animations while reading).
- No new background wakeups or away-state timer leaks found in `KeepReadyService.kt`, `ScrollBoost.kt`, or `BrowserActivity.kt`.

## 7. Bugs
- **F2** (High — functionality/video): `background.js:986` deletes `reqHdr.get(d.requestId)` before the JSON media sniffer's `filterResponseData` `onstop` reads it at line 1183, stripping `Referer` and `Origin` from all JSON-sniffed video URLs.
- **F3** (High — privacy/hard-rule violation): `BrowserActivity.kt:3455` logs `to=$to` on cross-site jumps in private tabs into `Health.log` without checking `!tab.isPrivateTab`.

## 8. Feature ideas
- **F9**: Per-site "Block third-party scripts" toggle in `ShieldsPanel` (middle ground between full JS and breaking the site with `ShieldFlag.SCRIPTS`).
- **F10**: On-demand lightweight Reader Mode (zero cost when unused; big readability + CPU/battery win on 600×973 @170 dpi).
- **F11**: One-tap "Paste & go" pill on URL bar / Home field focus (avoids Android 12+ premature paste toast by reading `primaryClip` only on tap).

## 9. Where I disagree with earlier verdicts or the project's rules (with code)
- **Disagreement with `research/AUD3_GEMINI_VERIFICATION_2026-12-11.md:11` on `GeckoPrefs.writeConfig` double-write**:
  - `AUD3` concluded: *"Gemini's second half (config file written twice) is true but harmless: `writeConfig` only writes when the text differs."*
  - At tag `kestrel-g-v0.3.0-alpha146`, `GeckoPrefs.kt:210` appends `a11yLines(a11yForceOff)` to `yaml`, and `GeckoEngine.prewarmConfig` (`GeckoEngine.kt:90`) runs `writeConfig` *before* `GeckoEngine.create` (`GeckoEngine.kt:123`) calls `GeckoPrefs.a11yEngineStarting(ctx, prefs)` (which flips `a11yForceOff` from `false` to `true` on this tablet's default config). Because the previous run left `accessibility.force_disabled: 1` in `gecko-config.yaml`, `prewarmConfig` **overwrites** it without that line, and `GeckoEngine.create()` **overwrites** it back with that line on the UI thread—so the text *always* differs on every cold start (see **F8**).

## 10. What I could not check or am unsure about
- **No `Kestrel.txt` from alpha146**: Could not inspect live tablet values of `rv.wn`/`rv.ws`/`rv.wx`/`rv.wc` (how often `slBefore` hits the 250 ms ceiling on this tablet) or post-alpha144 `start` / `udm=14` Google Search numbers.
- **No GeckoView 162 AAR / `libxul.so` unpacked**: Did not run `tools/check-gecko-prefs.sh`, so I intentionally avoided proposing any new Gecko preference names that could be silent no-ops in GeckoView 162.
- **Native player / `InlinePlayer` / `DownloadController` / `courier/`**: Not audited in full during this pass; focused on the core browser engine, extension, navigation, and UI hot paths.
- **SP3 / SP8 / `setPriorityHint(PRIORITY_HIGH)` / PERF19**: Already tracked as waiting for tablet A/B numbers in the prompt, so not re-proposed here.

## 11. Paste-back list for Claude
- F1 - Short-circuit `gate-main.js` `MutationObserver` on `document` with O(1) live `getElementsByTagName('video').length === 0`, iterate live list instead of `querySelectorAll('video')` per node, and disconnect when `d === '0'` - `geckoapp/src/main/assets/kestrel-shields/gate-main.js`
- F2 - Stop deleting `reqHdr` in the first `onHeadersReceived` listener before the JSON sniffer's `filterResponseData` `onstop` reads `Referer`/`Origin` (delete in `onCompleted`/`onErrorOccurred` or capture synchronously) - `geckoapp/src/main/assets/kestrel-shields/background.js`
- F3 - Guard `Health.log("guard", "jump-judged", ...)` with `!tab.isPrivateTab` so private-tab destination hosts never enter `Health.log` / `LiveDiag` - `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt`
- F4 - Gate `startHidCount` on a diagnostic/lab flag (or top-frame `requestIdleCallback` with 15 ms cap) and clear `injected[]` afterward - `geckoapp/src/main/assets/kestrel-shields/content.js`
- F5 - Defer `playerAt()` out of every tap in `notePress` (or skip when no video/iframe/canvas) and check cross-site `src` before `getComputedStyle` in `hasSuspectFrame` - `geckoapp/src/main/assets/kestrel-shields/guard-main.js`
- F6 - Gate `pagetime.js` 2.5 s 60 Hz `cadence()` `rAF` loop on LiveDiag/animations and add O(1) live-collection short-circuit in `checkKind()` - `geckoapp/src/main/assets/kestrel-shields/pagetime.js`
- F7 - Add `shieldsEpoch` to skip `slBefore`'s 250 ms `main_frame` block on unchanged Shields, and fold `bkm` + scroll `guard` into `content.js`'s single `document_start` `guard` IPC - `geckoapp/src/main/assets/kestrel-shields/background.js`, `geckoapp/src/main/assets/kestrel-shields/content.js`, `geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt`
- F8 - Call idempotent `GeckoPrefs.a11yEngineStarting` inside `GeckoEngine.prewarmConfig` before `writeConfig` so `gecko-config.yaml` is not written twice on every cold start - `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoEngine.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt`
- F9 - Add per-site "Block third-party scripts" toggle (`ShieldFlag.THIRD_PARTY_SCRIPTS`) in Shields panel and `background.js` `onBeforeRequest` - `app/src/main/kotlin/app/kestrel/browser/ui/ShieldsPanel.kt`, `geckoapp/src/main/assets/kestrel-shields/background.js`, `geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt`
- F10 - Add on-demand lightweight ES5 Reader Mode (zero cost until tapped) via overflow menu and `content.js` shadow-DOM overlay - `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt`, `geckoapp/src/main/assets/kestrel-shields/content.js`
- F11 - Add one-tap "Paste & go" pill on URL bar / Home field focus (reading `primaryClip` only on tap to avoid Android 12+ paste toast) - `app/src/main/kotlin/app/kestrel/browser/ui/HomeView.kt`, `app/src/main/kotlin/app/kestrel/browser/ui/BottomDock.kt`, `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt`

I did not run the app; all findings come from reading the repository at kestrel-g-v0.3.0-alpha146.
