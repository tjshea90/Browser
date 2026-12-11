# Outside audit prompt: does Kestrel G use the tablet's RAM, all 4 cores and the GPU for speed? (owner request 2026-12-11, HWA1a)

Owner (verbatim): "Do an audit of the browser to see if it is taking maximum advantage of as much ram as needed and using all 4 processor cores when needed and when they can be used to improve speed and it is taking full advantage of the gpu for speed. First give me a prompt i can send to muse and gemini to also do this same audit and send a report file that i can attach to claude code"

How to use: copy everything inside the fence below into Muse, then into Gemini (a fresh chat each). Change nothing; the report name in section 8 tells the two apart. Attach the report files they send back to Claude Code; Claude checks every claim against the code before anything is changed (HWA1d).
The tablet numbers in section 3 are totals from the owner's private diagnostics (newest upload: alpha146; alpha151 has none yet). No site the owner visits is named, apart from three big public sites already named in the repository's research files.

```text
You are a senior Android performance engineer who knows Mozilla's Gecko engine (GeckoView, WebRender, SpiderMonkey, Stylo) and low-end ARM hardware. Audit ONE question about Kestrel G, a small private Android browser built on GeckoView by one owner with AI help, and write ONE downloadable Markdown report:

  Does Kestrel G take full advantage of this tablet's hardware for speed?
  (1) RAM: does it use as much memory as is NEEDED for speed (caches, live tabs, decoded images, back/forward cache, the engine's processes), and no more than the tablet can hold without Android killing the engine?
  (2) CPU: does it use all 4 cores WHEN they can make a page, a scroll, a tab switch or a start-up faster (engine threads, parallel parsing, style, layout, image decoding, raster and composite threads, our own Kotlin and extension work), and does it keep work off the one thread that matters at each moment?
  (3) GPU: does it use the graphics chip fully for drawing, compositing, scrolling, images, canvas and video, without the failure modes this chip has shown?

Be concrete and honest. "It already does this well" is a valid and useful answer for a part. Do not pad the report.

## 1. Get the right version of the code (do this first)

- Repository (public, no login): https://github.com/tjshea90/Browser
- Audit RELEASE kestrel-g-v0.3.0-alpha151 (versionName 0.3.0-alpha151, versionCode 252, published 2026-12-11).
  - Tag commit: 9f99a55e1f2a9edad3ae95ff41c4e9bf48e82d20
  - Source zip: https://github.com/tjshea90/Browser/archive/refs/tags/kestrel-g-v0.3.0-alpha151.zip
  - Browse a file: https://github.com/tjshea90/Browser/blob/kestrel-g-v0.3.0-alpha151/<path>
  - Raw file: https://raw.githubusercontent.com/tjshea90/Browser/kestrel-g-v0.3.0-alpha151/<path>
  - Clone: git clone --depth 1 --branch kestrel-g-v0.3.0-alpha151 https://github.com/tjshea90/Browser
  - The APK (if you want to inspect the engine's own default prefs in omni.ja): https://github.com/tjshea90/Browser/releases/download/kestrel-g-v0.3.0-alpha151/kestrel-g-0.3.0-alpha151.apk
- Do NOT audit the repository's default branch (ccr-a57c163e-mtq8js): it is many releases old.
- Access proof (first lines of your report): quote the first line of CLAUDE.md (it starts "# Kestrel Browser - working agreement") and the versionName line of geckoapp/build.gradle.kts (it must say 0.3.0-alpha151). If you cannot open the repository, say so at the top and stop: do not write a report from memory.
- Cite every path and line number AT THIS TAG.
- Do not read: TASKS.md in full (a huge job log; search it), BUILDLOG.md, binary assets (*.kfs, geckoapp/src/main/assets/glide/*).

## 2. The device (docs/HARDWARE.md, research/YTLITE_SAME_TABLET_2026-12-03.md)

- MediaTek MT8168B ("Alps 711"): 4 x Cortex-A53 (in-order), ONE cluster sharing ONE clock, top 2001 MHz. The governor ramps late: a scroll that starts from a quiet tablet starts near 1.1 to 1.5 GHz.
- GPU: Arm Mali-G52 MC2. Screen 600 x 973 px at 170 dpi, 60 Hz, portrait, font scale 1.2.
- Android 10 Go (API 29), kernel 4.14, security patch 2021-07, 32-bit userspace (armeabi-v7a: every process has a 32-bit address space), ro.config.low_ram=true (aggressive low-memory killer), 2 GB RAM (about 1.9 GB reported), app Java heap class 128 MB, 16 GB eMMC, unencrypted.
- No Google Play Store and no Google Play services. System WebView frozen at Chromium 74 (why the Gecko build exists).
- Internet only through a phone hotspot: about 5 Mbit/s, high latency, flaky. A page the engine has to load again costs seconds, so an engine killed for memory is expensive.
- Hardware video decoders: H.264, VP9, HEVC to 1080p (720p60 VP9 plays with 0 dropped frames); AV1 software only.
- Second target: the owner's Android 16 phone (Samsung Galaxy A15 5G). The same APK must run there; never make it worse.

## 3. What the tablet itself measured (totals from the owner's live diagnostics, 71 uploads, newest alpha146)

- Memory, median PSS of the uploads: engine parent (the app) 195 MB, content (page) process 91 MB, GPU process 86 MB, media 17, utility 17, crash helper 10; together about 411 MB (peak 425). App Java heap 15 to 21 MB of 128. Free memory median 776 MB (uploads ranged 330 to 865 MB).
- Android sent 191 critical memory signals (level 15 or 40+), median 444 MB available at the time, 21 under 300 MB. The app's gate passed 154 to the engine and held 41 as false alarms.
- Engine content-process kills: 13 (10 while the app was away, median 5 minutes after leaving; 3 with the app in front). Tabs put to sleep: 35.
- Page loads (1,271 timed): first contentful paint median 1.38 s, load finished median 4.3 s. They are CPU-BOUND: the page's main thread is late for 63 to 96 % of a load on the busy sites (google.com 202 loads: load 9.3 s, first paint 0.7 s, lateness 84 %; github.com: 5.7 s, 67 %; claude.ai: 20.6 s, first paint 9.4 s, 96 %). Network first byte is usually 0.2 to 0.9 s.
- CPU: at busy moments the fastest core runs at 100 % of its top clock (so the chip is simply slow at its top speed); parent process average 37 % of one core, peaks 99 to 175 %. Scroll start: 1,495 MHz at the first move, 1,884 MHz 300 ms later; with the app's scroll-boost experiment 1,967 / 2,001 MHz.
- Drawing: "graphics chip with fixes" mode in all 71 uploads, no failing mode. Slow screen frames per upload median 26. After a load: 12.7 % of pages have late frames (over 50 ms); frame callbacks median 22 a second (60 = keeping up).
- Cold start to first picture 793 ms, engine ready 989 ms, switch to a live tab 193 ms, to a sleeping tab 350 ms, typing 9 ms. Ad-block cost 0.24 ms per request. No thermal throttling seen.

## 4. How Kestrel G is built (verify; tell me where this is wrong)

Read first: CLAUDE.md, BRIEF.md, docs/HARDWARE.md, docs/ARCHITECTURE.md (skim). Modules: core/ = pure Kotlin/JVM logic (no Android imports); app/ = shared Android code; geckoapp/ = Kestrel G (GeckoView 162, bundled, 32-bit, one GeckoRuntime); courier/ = a phone helper app (out of scope).
Files that decide RAM, CPU and GPU use (start here, then follow the code):
- Engine prefs: geckoapp/src/main/assets/gecko-prefs.txt (written into the engine's YAML config), geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt, GeckoEngine.kt (GeckoRuntimeSettings, drawing mode, start-only settings), research/LAB5_PREFSWEEP.md (prefs measured before).
- Drawing mode and its fallback: core/src/main/kotlin/app/kestrel/core/gfx/DrawTrial.kt, DrawGuard.kt; the default is "graphics chip with the engine's text-band fixes" (decided 2026-12-05); software drawing is the automatic fallback after two failed starts.
- Tabs and memory: core/src/main/kotlin/app/kestrel/core/tabs/LiveBudget.kt (how many tabs stay live), core/.../mem/TrimGate.kt, app/.../mem/TrimGateContext.kt and geckoapp/.../EngineTrimGate.kt (which Android memory signals reach the engine), geckoapp/.../KeepReadyService.kt (holds the process while the app is away), app/.../diag/ProcMem.kt (how the per-process numbers above are read).
- Threads of our own: app/src/main/kotlin/app/kestrel/browser/Io.kt (executors), geckoapp/.../web/ShieldsBridge.kt (the blocker's worker lanes), geckoapp/src/main/assets/kestrel-shields/ (the built-in WebExtension: background.js, engine.js, content scripts), geckoapp/.../BrowserActivity.kt (about 4,500 lines; start-up, tabs, frame watch).
- CPU clock: geckoapp/.../ScrollBoost.kt (the scroll-boost experiment).
- Video: geckoapp/.../DeviceVideo.kt, NativePlayerActivity.kt (own player on a SurfaceView, on purpose).
- Auto-tune (the app's own A/B runner on the tablet): geckoapp/.../optimizer/*.
Earlier research on exactly this topic (read their headings; do not repeat their findings without new evidence, and challenge them where the code says otherwise): research/HW_SPEED.md, research/RAM_FOR_SPEED.md, research/GECKO_SPEED.md, research/GECKO_TUNING_2.md, research/SCROLL.md, research/SPD1_SPEED_2026-12-11.md, research/AUD1_SPEED_RESEARCH.md, research/DIAG_2026-12-06.md.
Already in the app (do not propose as new): one content process (dom.ipc.processCount = 1), 64 MB memory cache, decoded-image cache size_factor 20 with a 3-minute expiry, images decoded two screens ahead, lazy-load margins 1500 px, back/forward cache of 6 pages for 1 hour, bytecode cache, shader precache, GPU drawing by default, hardware video decoding, own player on a SurfaceView.
Rejected before, with the reason (re-propose only with NEW evidence): app-zygote / isolated processes (loses hardware video); a preallocated spare content process (costs RAM, reverted upstream); whole-page prerender (no RAM for a second page); blind JIT threshold tuning; TextureView for own players; AV1.

## 5. Hard rules (a proposal that breaks one is not usable; if a rule costs real speed, say so in section 9 with evidence)

- No Google Play services, ever. :app uses kotlin-stdlib only (no AppCompat, Compose, Material, Room, WorkManager, coroutines, Glide); :geckoapp adds only GeckoView and androidx.profileinstaller. No native code of our own. No android:largeHeap. Our own Java heap stays under about 25 MB.
- Never block the UI thread; disk, SQLite and network on background executors. Injected JavaScript must be conservative ES5.
- No new background network over the hotspot. Never reload background tabs at start-up.
- Private tabs: nothing from a private tab may be saved or sent.
- Every engine preference, GeckoView API or Android API you name must EXIST in GeckoView 162 (engine 162.x) and Android API 29 (or be guarded for higher). A preference that does not exist is silently ignored, so say how you checked (the engine's StaticPrefList.yaml / all.js at the Firefox 162 tag, omni.ja in the APK, GeckoView javadoc, or "not checked").

## 6. What to examine (examples to check, not a list to agree with)

RAM
- Is the content process, the GPU process or the parent using too little memory for speed where 600 to 800 MB is usually free (caches, decoded images, back/forward cache, how many tabs stay live), or too much given 13 engine kills and 191 critical memory signals? Weigh every extra MB against a kill and a reload over a 5 Mbit link.
- 32-bit address space limits per process; memory the app keeps for nothing; caches that could be smaller with no speed loss.
CPU (4 cores, one clock)
- What runs in parallel today and what does not: Stylo style threads, off-main-thread JS parsing / compile, Wasm compile, image decode threads, WebRender worker / raster threads, network and cache threads, and our own executors and extension work. Which of these are capped low on this device by the engine's own low-memory or core-count rules, and would raising a cap help a page whose main thread is late 84 % of a load?
- Thread priorities (ours and the engine's: GeckoSession priority hints, Android thread priority, which process is foreground), work that lands on the page's main thread or the app's UI thread that could run elsewhere, and the late clock ramp at scroll start.
- Would a second content process (dom.ipc.processCount 2) or process-per-site help this tablet, given the RAM numbers?
GPU (Mali-G52 MC2)
- Is WebRender using the GPU fully (hardware WebRender vs software, partial present, picture caching / tile sizes for 600 x 973, the compositor surface, the GPU process), and is any 2D canvas, image upload, video or scroll path falling back to the CPU? What does the "graphics chip with fixes" mode change (GeckoPrefs.kt, DrawTrial.kt) and does it cost speed?
- Vulkan, accelerated canvas, GPU image decoding / shared surfaces, zero-copy video: what exists in GeckoView 162 on Android 10 with this chip, and what is risky (the project has seen "parts of the page not drawn" bands with the GPU path).

## 7. Rules for your findings

- Every finding cites path:line at the tag and QUOTES the relevant code (a few lines). Engine facts cite the Firefox source or docs by URL.
- Tag each finding VERIFIED (read it), INFERRED (reasoned from code you read) or UNVERIFIED (could not check), with confidence High / Medium / Low.
- Do not invent files, functions, preferences, APIs, numbers or benchmark results. Label every gain as an estimate and show the reasoning.
- Each finding gives: what is under-used or over-used, the smallest change (exact pref and value, or a code sketch), the expected effect on the tablet, the risk (memory kills, missing drawing, heat, battery, page compatibility), how to measure it with the app's own tools (Diagnostics, Settings > Network lab A/B switches, Auto-tune, a page profile) and how to roll it back.
- Prefer changes that can ship behind a switch for an A/B on the tablet. Rank by real benefit to the owner: page speed and smoothness first, then battery.

## 8. Deliver ONE downloadable Markdown file

Name it kestrel-hw-audit-<your name: muse or gemini>-alpha151-<YYYY-MM-DD>.md (use your file / canvas / export feature). If you cannot create a file, output the whole report as ONE fenced markdown code block and nothing else, so I can save it as a file. Use exactly this structure:

---- TEMPLATE START ----
# Kestrel G hardware-use audit - kestrel-g-v0.3.0-alpha151 (commit 9f99a55) - <your name, model/version> - <date>

## 0. Access and scope
- Access proof: <first line of CLAUDE.md> / <versionName line of geckoapp/build.gradle.kts>
- What I opened (tag / zip / APK) and the files I read; what I could not open

## 1. Verdict in one table
| Resource | Used today (numbers from section 3 and the code) | Headroom on this tablet | Verdict: under-used / about right / over-used | Best finding IDs |
| RAM | | | | |
| CPU, 4 cores | | | | |
| GPU | | | | |

## 2. Ranked findings, best first (IDs R<n> = RAM, C<n> = CPU, G<n> = GPU)
### <ID>. <title>
- Status: VERIFIED / INFERRED / UNVERIFIED - Confidence: High / Medium / Low
- Where: <path>:<line> (at the tag)
- Code: <quoted lines>
- Under-used or over-used: ...
- Proposed change: ... (exact pref = value, or a code sketch)
- Exists in GeckoView 162 / API 29: <how checked>
- Expected effect on the tablet (estimate, with reasoning): ...
- Risk: ...
- How to measure and roll back: ...

## 3. RAM notes
## 4. CPU and threads notes
## 5. GPU and drawing notes
(Sections 3 to 5: short notes and the finding IDs that belong there; "nothing to change" is a fine answer.)

## 6. Things that are already right (so nobody changes them)

## 7. Where I disagree with earlier research in the repository (with code or source)

## 8. What I could not check or am unsure about

## 9. Rules that cost speed (only with evidence)

## 10. Paste-back list for Claude
- <ID> - action in one line - files
---- TEMPLATE END ----

End the report with this sentence: "I did not run the app; all findings come from reading the repository at kestrel-g-v0.3.0-alpha151."
```

## Notes for the session that receives the reports
- Save each report word for word as `research/EXTERNAL_AUDIT_HW_<muse|gemini>_alpha151_<date>.md`, then check every claim against the code before any change (the AUD3 to AUD8 method: AGREE / PARTLY / REJECT / DEFERRED per claim, in a verdict file), and compare with Claude's own audit `research/HWA1_AUDIT_2026-12-11.md`.
- Every pref they name: confirm it exists in GeckoView 162 (omni.ja of the APK, or the Firefox 162 StaticPrefList.yaml) before it goes into gecko-prefs.txt.
