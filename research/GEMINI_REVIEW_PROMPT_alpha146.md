# Gemini review prompt for Kestrel G 0.3.0-alpha146 (owner request 2026-12-11, GRP1)

Owner (verbatim): "Make a prompt that i can copy and paste into Gemini to review the latest Kestrel browser thoroughly and where to get it and my hardware specs for the tablet and review it for all possible speed and features and page loading and drawing improvements"

How to use: copy everything inside the fence below into Gemini (a model that can open web links works best). If a fresh Diagnostics export (`Kestrel.txt`) from alpha146 exists, attach it: the private diagnostics repo cannot be opened by Gemini. Gemini returns one Markdown file; upload that file to Claude, who checks every claim against the code (the AUD3 / AUD5 method) before anything is changed.
This is the third outside round: the first (`docs/EXTERNAL_AUDIT_PROMPT.md`, alpha143) was about sleep, updates and the popup icon; this one is about speed, page loading, drawing and features, and tells the reviewer everything the earlier rounds already found or rejected. No app code was changed for this prompt.

```text
You are a senior Android and browser-engine performance engineer. Review the source code of Kestrel G, a small private Android browser built on Mozilla's GeckoView engine by one owner with AI help, and write ONE downloadable Markdown report. I want concrete, checkable ways to make it faster and better on ONE weak tablet: start-up, page loading, drawing / scrolling / rendering, RAM, CPU and battery, bugs, and features worth adding. Another AI (Claude) will check every claim line by line against the code before anything is changed, and claims that turn out wrong are thrown away. Precision matters far more than volume: five true findings beat fifty guesses.

## 1. Get the right version of the code (do this first)

- Repository (public, no login): https://github.com/tjshea90/Browser
- Review RELEASE kestrel-g-v0.3.0-alpha146 (versionName 0.3.0-alpha146, versionCode 247, published 2026-12-11).
  - Tag commit: 4bb6dc2f8002e6011123c827e1790f1b72252a75
  - Branch with the same code plus later notes: claude/app-audit-performance-r9wt3n (commit 108a6a3 or newer)
  - Source zip of the release: https://github.com/tjshea90/Browser/archive/refs/tags/kestrel-g-v0.3.0-alpha146.zip
  - Browse a file at that version: https://github.com/tjshea90/Browser/blob/kestrel-g-v0.3.0-alpha146/<path>
  - Raw text of a file: https://raw.githubusercontent.com/tjshea90/Browser/kestrel-g-v0.3.0-alpha146/<path>
  - Clone: git clone --depth 1 --branch kestrel-g-v0.3.0-alpha146 https://github.com/tjshea90/Browser
- The app itself (if you want to look at the APK): release page https://github.com/tjshea90/Browser/releases/tag/kestrel-g-v0.3.0-alpha146 , APK https://github.com/tjshea90/Browser/releases/download/kestrel-g-v0.3.0-alpha146/kestrel-g-0.3.0-alpha146.apk (about 101 MB, armeabi-v7a, with a .sha256 file beside it). Releases are marked "pre-release", so the "Latest release" button on GitHub does NOT show it; use these exact links.
- Do NOT review the repository's default branch (ccr-a57c163e-mtq8js): it stops at alpha143 and misses three releases of changes. A previous outside review read alpha143; several of its findings are already fixed.
- Access proof (put both lines at the top of your report): quote the first line of CLAUDE.md (it must start "# Kestrel Browser - working agreement") and the versionName line of geckoapp/build.gradle.kts (it must say 0.3.0-alpha146). If you cannot open the code at this tag, say exactly what you could and could not open and STOP; ask me to attach the zip. Never guess what a file contains from its name.
- Cite every path and line number AT THIS TAG.
- Do not read: TASKS.md in full (700 KB job log; search it instead), BUILDLOG.md, OUTBOX/INBOX, binary assets (the .kfs filter images, geckoapp/src/main/assets/glide/*).
- README.md mostly describes the older WebView build and is partly out of date; when it disagrees with CLAUDE.md, BRIEF.md or the code, the code wins.

## 2. The device and the owner's priority

Main target, the tablet (docs/HARDWARE.md, BRIEF.md):
- MediaTek MT8168B ("Alps 711"), 4 x Cortex-A53 sharing one clock (top about 2.0 GHz; scrolls often start near 1.1 to 1.3 GHz because the governor ramps late), Mali-G52 MC2 GPU.
- Android 10 Go (API 29), security patch 2021-07, kernel 4.14, 32-bit userspace (armeabi-v7a), ro.config.low_ram=true, 2 GB RAM (reports about 1.9 GB; usually 600 to 900 MB free), app heap class 128 MB, unencrypted storage, 16 GB eMMC.
- Screen 600 x 973 px at 170 dpi (about 564 x 916 dp, portrait, below sw600dp), font scale 1.2, 60 Hz.
- NO Google Play Store and NO Google Play services (no Safe Browsing, no WebView updates, no GMS APIs ever). System WebView is frozen at Chromium 74, which is why this GeckoView build exists.
- Internet only through a phone hotspot: unmetered by the owner's word, but capped by the carrier at about 5 Mbit/s, flaky, high latency.
- Hardware video decoders: H.264, VP9 and HEVC to 1080p; AV1 software only.
Second target: the owner's Samsung Galaxy A15 5G phone on Android 16. The same APK must run there (anything above API 29 behind Build.VERSION.SDK_INT checks). The phone also runs "Kestrel Courier" (module courier/), a helper that can fetch files for the tablet over the phone's own connection.
The owner's priority, verbatim: "The highest priority of this app is speed, functionality, and page compatibility, then battery, RAM and CPU efficiency." Optimise for the TABLET first; never make the phone worse.

## 3. How Kestrel G works today (verify; tell me where this summary is wrong)

Read first: CLAUDE.md, BRIEF.md, docs/HARDWARE.md, docs/ARCHITECTURE.md (45 KB; skim), then the files named below.
Modules: core/ = pure Kotlin/JVM logic, no Android imports (package app.kestrel.core); app/ = shared Android UI and services (app.kestrel.browser, framework Views only, programmatic UI); geckoapp/ = Kestrel G, the GeckoView build (the only build that is released now); courier/ = the phone helper.
- Engine: GeckoView 162 (162.0.20261204170453), bundled, 32-bit. One GeckoRuntime (geckoapp/.../GeckoEngine.kt, GeckoPrefs.kt). Engine preferences come from a YAML config written from geckoapp/src/main/assets/gecko-prefs.txt (59 lines, every line commented with its reason) plus live switches in GeckoEngine. One content process (dom.ipc.processCount = 1), fission off, extensions process off, no app-zygote / isolated processes (they would lose hardware video).
- Activity: geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt (about 4,500 lines: start-up, tabs, toolbar, Back, launch-time work in onResume, launchLooks / maybeRefreshLists, endStartMarks). GeckoApp.kt is the Application. Tab delegates: geckoapp/.../web/TabDelegates.kt, GeckoTab.kt, app/.../web/Tab.kt.
- Start-up: the filter engine load and the engine-config warm-up start at the top of BrowserActivity.onCreate on background threads (moved there from GeckoApp.onCreate in alpha144, so job-only processes no longer pay for them); baseline profile in geckoapp/src/main/baseline-prof.txt; ProfileInstaller.
- Tabs and memory: ONE live engine view (+1 for an opener); other tabs are hibernated (engine session state saved, restored on demand) under a live budget (core/.../tabs/LiveBudget.kt; Settings > Appearance > "Tabs kept ready": Automatic, 2 or 6, Prefs.tabsKept). Hidden sessions get setActive(false). EngineTrimGate.kt filters Android's memory signals before they reach the engine (research/RAM_FOR_SPEED.md, PERF20). KeepReadyService.kt holds a quiet foreground service up to 1 hour after the app is left so the engine is not killed (core/.../mem/KeepReady.kt).
- Back and redisplay: the engine's back/forward cache (max_total_viewers = 6, 1 hour), "last look" pictures of pages (core/.../session/LastLook.kt), Back position restore (BackScroll.kt, BackLab.kt), lazy start of restored tabs (LazyStart.kt).
- Home / new tab: native views, no engine started for it (app/.../ui/HomeView.kt, NewTabPage.kt, TabGrid.kt); the animated Home backdrop mask is built lazily in app/.../ui/Neon.kt (onVisibilityAggregated, alpha144).
- Drawing: GPU compositing ("graphics chip with the engine's text-band fixes") is the default since 2026-12-05; software drawing is the automatic fallback after two failed starts (core/.../gfx/DrawTrial.kt, DrawGuard.kt). Experiments exist for "Calmer redrawing", "Lighter motion" (CSS-only), "Keep the processor fast while scrolling" (off). Own video players draw on a SurfaceView (geckoapp/.../web/GlPicture.kt, NativePlayerActivity.kt, InlinePlayer.kt) because a TextureView costs 17 to 28 ms per video frame on this GPU.
- Ad-block ("Shields"): lists (EasyList, EasyPrivacy, uBlock lists; about 99k host rules, 21k pattern rules, 22k+ site hiding rules) are compiled in core/.../filter/* (FilterSetBuilder, FilterSet, CosmeticIndex, RuleParser, ScriptletRules, QueryRules, Psl) into a binary .kfs set, then into a flat typed-array image (ExtImage.kt, "KEX1") that the built-in WebExtension reads. The extension, geckoapp/src/main/assets/kestrel-shields/ (manifest.json declares 14 content-script blocks; background.js 1,460 lines; engine.js matches each request in JavaScript; content.js 1,168 lines; scriptlets-main.js; video helpers vfind.js, videobar.js, player.js, quality.js, hlscap.js ...), talks to the app through native messaging with plain strings (geckoapp/.../web/ShieldsBridge.kt). Measured cost about 0.6 to 1.8 ms per request judged on the tablet. HTTPS-first strict, strict ETP, first-party isolation, query-parameter stripping, GPC, DoH (Cloudflare, switchable).
- Extensions: there are NO user-installable extensions by design. Built-in only: kestrel-shields and a site-fixes extension (geckoapp/.../web/SiteFixes.kt, ensureBuiltIn).
- Background work (all of it, by design): the daily filter-list job (app/.../shield/UpdateJob.kt -> FilterUpdater.kt), the daily release check (app/.../update/ReleaseCheckJob.kt, UpdateManager.kt; a new APK is downloaded in the background by itself, the owner taps Install), launch-time looks for lists and a release 20 s after the app comes to the front, waiting while the page in front loads (BrowserActivity.launchLooks; core/.../update/AutoUpdate.kt), the download service (app/.../download/DownloadController.kt, DownloadService.kt; downloads yield to a loading page at 150 KB/s), storage tidy (app/.../diag/StorageTidy.kt), the owner's own live diagnostics (app/.../diag/LiveDiag.kt: at most 4 small scrubbed uploads a day to his PRIVATE repo, only while the app is in front, master switch). ProcessLife.kt exits job-only processes when idle.
- Measuring tools inside the app (use them in your test plans): the Diagnostics screen (exportable as Kestrel.txt), page timing lines (assets/kestrel-shields/pagetime.js -> diag), Settings > Network lab (A/B switches, Prefs lab_*), Auto-tune (geckoapp/.../optimizer/OptimizerActivity.kt, research/OPTIMIZER.md: runs local benchmarks through the real engine for each setting), engine profiles of a page (research/DIAG_2026-11-27.md section 4). Any engine preference you propose must exist in GeckoView 162: the repo checks names with tools/check-gecko-prefs.sh, because an unknown name is a silent no-op.
- Other features (do not re-propose them as new): own video player and inline player, video and file downloads (core/.../download/Engine.kt), the mini navigation panel (app/.../ui/MiniNav.kt), popup-blocked icon (app/.../ui/BlockedChip.kt), find in page, private tabs, bookmarks and history, desktop-site toggle, the phone helper, typing through the owner's Swoop keyboard app.

## 4. Hard rules (a proposal that breaks one is not usable; if you think a rule costs real speed, say so separately in section 9 of the report with evidence)

- No Google Play services or Play dependency, ever. :app depends on kotlin-stdlib only: no AppCompat, Compose, Material, Room, WorkManager, coroutines, Glide. :geckoapp adds only GeckoView and androidx.profileinstaller. No native code of our own. No largeHeap. Keep the app's own Java heap under about 25 MB.
- Never block the UI thread; disk, SQLite and network on background executors. Request-path code (the blocker) must be allocation-light.
- Injected / content-script JavaScript must be conservative ES5.
- Background network is limited to the items listed in section 3. Nothing new may phone home; no new background traffic over the hotspot. Never reload background tabs at start-up.
- Private tabs: nothing from a private tab may be saved to disk or sent anywhere.
- Not wanted, ever: news, AI features, rewards, wallet/web3, VPN, sync/accounts, Tor, vendor telemetry, other bloat.
- The keyboard engine (core/src/main/kotlin/app/kestrel/core/input/**, assets/glide/en.klx, swipe_encoder.bin) is a vendored copy of another repo: do not propose edits to it.
- Search from the address bar goes to Google (owner's choice). The repo is public: no secrets in proposals.
- Every GeckoView or Android API you name must exist in GeckoView 162 and Android API 29 (or be guarded for higher). Say how you checked (javadoc URL, source file, or "not checked").

## 5. What is already known, done or rejected (do NOT re-propose without NEW evidence; challenge it if the code says otherwise)

Earlier reviews to read by their headings before you start (their findings are done or decided):
- research/REVIEW_2026-11-20_SPEED.md (P1-P11), research/REVIEW_2026-11-21_SPEED.md (SP1-SP8), research/REVIEW_2026-11-22_NEWLEVERS.md, research/PERF_KOTLIN.md (K1-K13), research/PERF_JS.md (J1-J11, B1-B5), research/BROWSER_TECHNIQUES.md (per-technique HAVE / SKIP table), research/LOW_END_PLAYBOOK.md, research/GECKO_SPEED.md, research/GECKO_TUNING_2.md, research/HW_SPEED.md, research/RAM_FOR_SPEED.md, research/SCROLL.md, research/LAB5_*.md, research/LAB7_*.md, research/EXT_COST.md, research/COLD_START.md, research/REVIEW-EXTERNAL-1.md to -4.md.
- research/DIAG_2026-12-06.md: the newest deep read of the tablet's diagnostics (93 uploads), including its "FALSE ALARMS" section.
- 2026-12-11 (all on the same day, all shipped): research/AUD1_AUDIT_2026-12-11.md and research/AUD1_SPEED_RESEARCH.md (Firefox / Chrome / Brave techniques mapped; section 4 lists rejected candidates); research/SPD1_SPEED_2026-12-11.md (alpha144 speed pass); research/EXTERNAL_AUDIT_gemini_2026-12-11.md and _followup (your own earlier two reports) and research/EXTERNAL_AUDIT_muse_2026-12-11.md and _followup (another model's), with Claude's claim-by-claim verdicts in research/AUD3_GEMINI_VERIFICATION_2026-12-11.md, research/AUD4_MUSE_VERIFICATION_2026-12-11.md and research/AUD5_FOLLOWUP_VERIFICATION_2026-12-11.md. Read the verdict files: they say which earlier claims were true, false or rejected, and why.

Measured on the owner's tablet (live uploads up to alpha142; nothing newer has been read yet):
- Cold start to first picture median 775 ms, engine ready 971 ms, switch to a live tab 193 ms, switch to a sleeping tab median 350 ms (worst 20 s, a reload over the hotspot), typing 8 ms. Start-up and tab switching are not the wall.
- Page loads are CPU-bound: the page's main thread is late for 60 to 96 % of a load (google.com 84 %, github 67 %, claude.ai 96 % with a 21 s load and 5.7 s first paint). First contentful paint median 1.6 s over 1,226 loads.
- Google results pages are about 29 % of all loads: first paint 0.6 to 0.8 s, then the page's own scripts keep the main thread busy for 9 to 14 s (3,000 to 4,200 DOM nodes, 70 to 80 requests). No engine setting moved this. Back to a Google results page is often refused by the bfcache because the engine still counts the page as loading.
- Shields cost about 0.95 ms per request (not the main cost). No thermal throttling. Engine content-process kills: 13 to 14, most while the app was away.
- With the GPU path the GPU process uses about 164 MB (peak 193); all three engine processes together about 575 MB (peak 631).

Already in the app (do not propose as new): bytecode cache (strategy 1), 64 MB memory cache, decoded-image cache limits (size_factor 20, 3-minute expiry), images decoded two screens ahead, lazy-load margins 1500 px, speculative loading and prefetch-next, shader precache, smart-size disk cache, one content process, bfcache 6 viewers, hibernated tabs with a live budget, one live engine view, flat ad-block image, lazy Home backdrop, filter engine kept out of job processes, launch-time work delayed and cancelled when the app is left, accessibility tree off unless a screen reader is on, "Lighter Google results" switch (Google's udm=14 web-only results; the owner turned it on around 2026-12-10 and its numbers are not judged yet).

Rejected or decided, with the reason (re-propose only with new evidence):
- Turning on app-zygote / isolated processes (loses hardware video). A preallocated spare content process (reverted upstream as a regression, costs RAM). Whole-page prerender (no RAM for a second page).
- Tuning javascript.options.* JIT thresholds blind; network.http.rcwn.enabled (no evidence, and check it exists in 162 first); more speculative preconnects to page links (hotspot bytes and radio time).
- Merging the 14 content-script blocks / the duplicate vfind.js (measured 0.2 ms, guarded, risk of a script missing in a frame). Arming the JSON media sniffer only after a video exists (breaks Vimeo / JW Player / Wistia).
- Mandatory SHA-256 or a version floor on updates, a host allowlist for lists, dropping list ETags after a failed compile. Removing the early promoteSafely in KeepReadyService.onCreate.
- GPU drawing is already the default; TextureView for own players (SurfaceView kept on purpose); forcing asynchronous MediaCodec queueing; AV1.
- Waiting for tablet numbers (you may design them, but label them A/B): GeckoSession.setPriorityHint(PRIORITY_HIGH) on the front session; PERF19 a cheaper blocker / per-request decision cache in background.js; SP3 one GPU read-back for the last-look picture and the thumbnail; SP8 dropping libcrashtools.so; KeepReady timeout on the wall clock.
Open owner complaints that may or may not be solved (search TASKS.md by ID and the research files before claiming anything): GL1 / PERF10 / PERF11 parts of pages not drawn ("an invisible line, under the line is blank"), PERF13 / PERF14 slow page reload after Back, PERF15 laggy tab switching, NAV1 "if i click a link or press back ... immediately stop loading the current page and go to the next page as quick as possible".

## 6. What I want you to look for

For each area, think about what Firefox (Fenix), Chrome and Brave do on low-end Android, but only propose what fits sections 2 to 5 and this exact hardware.
A. Start-up: anything on the path from process start to the first page painted (GeckoApp, BrowserActivity.onCreate / onStart / onResume, GeckoEngine.create, the extension's start in background.js and engine.js, baseline profile coverage).
B. Page loading: request path cost (engine.js, background.js, ShieldsBridge), what runs at document_start in content scripts and what it costs per frame, network and cache settings for a 5 Mbit high-latency link, HTTP/2 / HTTP/3 / DNS choices, redirect and HTTPS-upgrade paths, how navigation interrupts a load (NAV1), Back and reload behaviour (bfcache blockers, session restore), ways to cut the main-thread script time of heavy pages without breaking them (per-site script weight, scriptlets, deferring third-party scripts already allowed by the lists).
C. Drawing, scrolling, rendering: WebRender / compositor settings that exist in 162, layer and tiling sizes for a 600 x 973 screen on a Mali-G52 MC2, scroll smoothness when the CPU clock is low, image decode timing, the cause of the not-drawn bands (GL1) if the code shows it, our own views drawn over the page (toolbar, Home, MiniNav, BlockedChip, Neon) and how often they redraw.
D. RAM: the engine's three processes, the app's own heap, caches that could be smaller with no speed loss, or bigger where RAM is free and speed would gain.
E. CPU and battery: work while a page is idle, timers, listeners, observers in content scripts, wake-ups while the app is away (the previous rounds cleaned much of this; only report what is still there).
F. Bugs: races, leaks, lifecycle errors, wrong API levels, anything that can crash or freeze, in the files you read.
G. Features: small, light features that would make Kestrel better for this owner on this tablet (reading, navigation, tabs, downloads, video, page compatibility), that add no background network, no bloat from the "not wanted" list and little RAM. For each say why it is worth its cost and where it would plug in.

## 7. Rules for your findings

- Every finding cites path:line at the tag and QUOTES the relevant code (a few lines). Research claims cite a URL.
- Tag each finding VERIFIED (you read the code and it does this), INFERRED (reasoned from code you read) or UNVERIFIED (could not check), and give confidence High / Medium / Low.
- Do not invent: no imagined files, functions, preferences, APIs, numbers or benchmark results. If you did not read it, say so. If you estimate a gain, label it an estimate and show the reasoning. "No finding in this area" is a fine answer.
- Each finding gives: the problem, the smallest proposed change (with a code sketch where useful), expected effect on the tablet, risk (to speed, page compatibility, privacy, battery), how to test it with the app's own tools (Diagnostics line, Network lab switch, Auto-tune, a page profile) and how to roll it back.
- Prefer changes that can ship behind a Settings / Network lab switch so they can be A/B-tested on the tablet.
- Rank by real benefit to the owner on the tablet: speed, functionality and page compatibility first, then battery, RAM, CPU.
- Where you disagree with an earlier verdict (AUD3, AUD4, AUD5, SPD1, DIAG_2026-12-06), say which and show the code.

## 8. Deliver ONE downloadable Markdown file

Create a downloadable file named kestrel-review-gemini-alpha146-<YYYY-MM-DD>.md (use your file / canvas / export feature). If you cannot create a file, output the whole report as ONE fenced markdown code block and nothing else, so I can save it as a file. No secrets, tokens or passwords in it. Use exactly this structure:

---- TEMPLATE START ----
# Kestrel G review - kestrel-g-v0.3.0-alpha146 (commit 4bb6dc2) - Gemini <model/version> - <date>

## 0. Access and scope
- Access proof: <first line of CLAUDE.md> / <versionName line of geckoapp/build.gradle.kts>
- What I opened: tag / branch / zip; files read (list); files I could not open
- Kestrel.txt attached: yes / no (if no, I used only the numbers in the prompt)

## 1. Summary
- The 3 to 5 changes with the biggest expected benefit, one line each, with finding IDs

## 2. Ranked findings (all areas, best first)
### F<n>. <title>
- Area: start-up / page loading / drawing / RAM / CPU-battery / bug / feature
- Status: VERIFIED / INFERRED / UNVERIFIED - Confidence: High / Medium / Low
- Where: <path>:<line> (at the tag)
- Code: <quoted lines>
- Problem: ...
- Proposed change: ... (smallest version; code sketch if useful)
- Expected effect on the tablet: ... (estimate? say so)
- Risk: ...
- How to test and roll back: ...
- API check: <how you confirmed it exists in GeckoView 162 / API 29, or "not needed">

## 3. Start-up
## 4. Page loading
## 5. Drawing, scrolling and rendering
## 6. RAM, CPU and battery
## 7. Bugs
## 8. Feature ideas
(Sections 3 to 8: short notes and the IDs of the findings that belong there; "nothing found" is fine.)

## 9. Where I disagree with earlier verdicts or the project's rules (with code)

## 10. What I could not check or am unsure about

## 11. Paste-back list for Claude
- F<n> - action in one line - files
---- TEMPLATE END ----

End the report with this sentence: "I did not run the app; all findings come from reading the repository at kestrel-g-v0.3.0-alpha146."
```

## Notes for the next session
- The prompt pins the tag, so it stays correct after newer releases; a newer review should copy this file and change the tag, commit and "already done" list.
- When Gemini's report comes back: save it word for word as `research/EXTERNAL_AUDIT_gemini_<date>_r3.md`, then check every claim against the code before any change (AUD3 / AUD5 method), and write the verdicts in a new AUD file.
