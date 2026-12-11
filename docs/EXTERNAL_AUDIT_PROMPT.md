# Second-opinion audit prompt (for Google Gemini, Muse or any other assistant)

Owner request 2026-12-11 (AUD2): "Give me a command i can copy and paste to Google gemini and to muse to do the same audits including everything i asked for, then make a report to send back to claude with findings. They will need to know how to access the code and repo."

How to use: copy everything inside the fence below into the other assistant. Attach `Kestrel.txt` (the app's Diagnostics screen) if the assistant takes files. Paste the report it writes back to Claude (a new message is saved word for word by the INBOX hook). Claude treats every claim as a lead, checks it against the code, and only then changes anything (TASKS AUD2).
Keep secrets out: the repo is PUBLIC; never paste tokens or passwords into the other assistant or into its report. The private diagnostics repo (`Kestrel-Private`) cannot be opened by them; that is why `Kestrel.txt` is attached instead.

```text
ROLE
You are a senior Android and browser-engine performance engineer. Do a READ-ONLY audit of an open-source Android browser and write one report. Do not rewrite the app. Do not guess: if you cannot open the code, say so and stop.

STEP 0 - ACCESS CHECK (do this first)
The code is a PUBLIC GitHub repository, no login needed:
  Repo:    https://github.com/tjshea90/Browser
  Branch:  claude/app-audit-performance-r9wt3n   (the newest work, version 0.3.0-alpha143; the older default branch is stale)
  Browse:  https://github.com/tjshea90/Browser/tree/claude/app-audit-performance-r9wt3n
  A file:  https://raw.githubusercontent.com/tjshea90/Browser/claude/app-audit-performance-r9wt3n/<path>
  ZIP:     https://github.com/tjshea90/Browser/archive/refs/heads/claude/app-audit-performance-r9wt3n.zip
  Clone:   git clone --depth 1 --branch claude/app-audit-performance-r9wt3n https://github.com/tjshea90/Browser
Prove you can read it: quote the first heading line of CLAUDE.md and the versionName line of geckoapp/build.gradle.kts (it must say 0.3.0-alpha143). If you cannot open the repo, tell me exactly what you could and could not open, and STOP. Never infer code from the app's name.

READ FIRST (in this order)
CLAUDE.md, BRIEF.md, HANDOFF.md, docs/HARDWARE.md, docs/ARCHITECTURE.md,
research/AUD1_AUDIT_2026-12-11.md and research/AUD1_SPEED_RESEARCH.md (what the previous auditor already found and did),
research/BROWSER_TECHNIQUES.md, research/LOW_END_PLAYBOOK.md, research/GECKO_SPEED.md, research/RAM_FOR_SPEED.md,
geckoapp/src/main/assets/gecko-prefs.txt (the engine settings), geckoapp/src/main/AndroidManifest.xml.
Code map: core/ = pure Kotlin logic (package app.kestrel.core); app/ = shared Android Views UI (app.kestrel.browser); geckoapp/ = "Kestrel G", the build on the Firefox GeckoView engine, plus its built-in WebExtension in geckoapp/src/main/assets/kestrel-shields (ad blocking, page scripts).

THE APP AND THE DEVICE
Kestrel is a light, fast, private Android browser built for ONE tablet: MediaTek MT8168B ("Alps 711"), 4 x Cortex-A53, Android 10 Go (API 29), 32-bit system image, 2 GB RAM (low-RAM flag, 128 MB app heap), screen 600x973 at 170 dpi, no Google Play and no Google services (no Safe Browsing service, no WebView updates, never add a Google-services dependency). Internet is a phone hotspot: about 5 Mbit/s, flaky. The app must also run on Android 16. Engine: GeckoView 162 (32-bit; drawn by the graphics chip with the engine's text-band fixes, the default since 2026-12-05, with Software drawing as the automatic fallback after two failed starts). Shields: Brave-like ad/tracker blocking, HTTPS upgrade, cookie and fingerprint protection. Explicitly NOT wanted: news, AI, rewards, wallet, VPN, sync, Tor, vendor telemetry.
OWNER'S PRIORITY: "The highest priority of this app is speed, functionality, and page compatibility, then battery, RAM and CPU efficiency."

THE OWNER'S FIVE REQUESTS (do all five)
1) Do a full audit of this app for improvements in code, UI, speed, and efficiency of RAM, CPU and battery use.
2) Make sure Kestrel properly sleeps when it is not in use and does not waste CPU, RAM or battery when not in use.
3) When a site popup is blocked, a small icon appears at the bottom centre of the screen to override and open the page. Make the icon slightly larger and keep it available twice as long. (Review what was done: app/src/main/kotlin/app/kestrel/browser/ui/BlockedChip.kt.)
4) Do deep research on how Firefox, Chrome and Brave optimize their code and features for speed, page caching, page loading and drawing, and preloading pages, especially for low-RAM Android 10 and this hardware. Say which techniques are worth implementing here and which are not, with sources (URLs).
5) Make any updates for the engine, ad blocking and compatibility that are already in the app update automatically in the background when the app launches. (Review: core/.../update/AutoUpdate.kt, app/.../update/UpdateManager.kt, app/.../shield/FilterUpdater.kt, the launch code in geckoapp/.../BrowserActivity.kt function maybeRefreshLists.)

WHAT IS ALREADY DONE (verify it, challenge it, do not repeat it)
- A crash on swiping the app away (Android 8-11 foreground-service rule) was fixed: KeepReadyService is now asked for 2.5 s after the app is left, stopWithTask=false, ends itself in onTaskRemoved.
- The 561 MB folder cache/gecko_temp (the engine's scratch folder, left behind by killed runs) is now cleared at every cold start (StorageTidy.pruneEngineTemp).
- The blocked-popup icon is now 36 dp (was 28), touch area 52 dp, shown 2000 ms (was 1000).
- The app now measures its own CPU and network use while it is away (diag/AwayLedger) and every timer, meter, callback and animation of ours stops when the app is not in front.
- Launch-time look every 3 h (was 30 h) for ad-block lists and site fixes, waits while the page in front is loading; the app release (which carries the engine and Mozilla's site fixes) is looked for and downloaded in the background by default; on Android 10 the user still has to tap Install.
- Engine, memory and caching settings were already heavily tuned (see gecko-prefs.txt and BROWSER_TECHNIQUES.md): one content process, 64 MB memory cache, decoded-image limits, bytecode cache, back/forward cache, lazy-load margins, speculative loading, hibernated tabs, one live engine view.

MEASURED FACTS FROM THE OWNER'S TABLET (alpha142, 67 live uploads)
Cold start to first picture median 775 ms; engine ready 971 ms; switch to a live tab 193 ms. Page loads are CPU-bound: the engine is late 60-96 % of a load (google.com 84 %, github 67 %, claude.ai 96 % with a 21 s load and 5.7 s first paint). No thermal throttling seen; memory usually fine. 13 engine content-process kills, 10 of them while the app was away (median 5 min after leaving). Google search is the most loaded site (202 loads, about 9.3 s) and the switch "Lighter Google results" is OFF. If Kestrel.txt is attached, read it and use it; if not, say that you used only these numbers.

HARD RULES FOR ANY RECOMMENDATION
- No Google services or Play dependency; :app depends on kotlin-stdlib only (no AppCompat, Compose, Material, Room, WorkManager, coroutines, Glide); :geckoapp adds GeckoView only. No native code of our own. No largeHeap.
- Injected JavaScript must be conservative ES5. Never block the UI thread. shouldInterceptRequest-style hot paths must be allocation-light.
- Background network is limited to: the conditional list refresh, the conditional app-release check, the owner's own scrubbed live diagnostics. Nothing new may phone home.
- Private tabs: nothing from a private tab may be saved or sent anywhere.
- The keyboard engine (core/.../input/**, glide/en.klx, swipe_encoder.bin) is a vendored copy: do not propose edits to it.
- Every GeckoView or Android API you name must exist in GeckoView 162 and Android API 29 (say how you checked). Prefer the smallest safe change. Do not propose tuning that the previous auditor already rejected or that the owner decided (see research/AUD1_SPEED_RESEARCH.md section 4 and CLAUDE.md).

HOW TO WORK
- Evidence standard: every finding cites file path and line (or a URL for research). Label each VERIFIED (you read the code), INFERRED (reasoned from code you read) or UNVERIFIED (could not check). Unverified items are discarded by Claude, so say so honestly instead of sounding sure.
- Fewer, higher-value findings beat a long list. Rank by speed, functionality, page compatibility first; then battery, RAM, CPU.
- Disagree with the previous auditor wherever the code says so, and show where.

REPORT FORMAT (write exactly this, in one Markdown block I can paste back to Claude; no secrets)
# EXTERNAL AUDIT REPORT
Model and version: ... | Date: ... | Branch and commit you read: ... | Access: full / partial / none (what you could open)
## 0. Access proof (the two quoted lines)
## 1. Top 5 changes by impact (one line each, with finding ids)
## 2. Findings
| ID | Area (code / UI / speed / RAM / CPU / battery / sleep / popup / updates) | Severity H/M/L | Evidence (path:line) | Problem | Smallest proposed fix | Risk to speed, compatibility or privacy | Confidence | Status VERIFIED/INFERRED/UNVERIFIED |
## 3. Sleep audit (request 2): what still runs while the app is away, and what should be added or removed
## 4. Popup icon (request 3): is the new size and time right? any bug?
## 5. Research (request 4): table with technique | browser | source URL | does it apply to Android 10, 2 GB, GeckoView 162? | already in this app (cite file) or missing | recommend DO / SKIP / A-B TEST FIRST
## 6. Updates at launch (request 5): what is automatic now, what still needs the user, any risk (hotspot bandwidth, battery, security of the update path, rollback)
## 7. Where you disagree with the previous auditor (cite)
## 8. What you could not check or are unsure about
## 9. Paste-back list for Claude: ordered one-line actions, "ID - action - files"
End the report with: "I did not run the app; all findings are from reading the repository."
```
