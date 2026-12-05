# YL1: what the YT Lite performance test (same tablet, same hardware) teaches Kestrel

Owner request 2026-12-03 (TASKS.md YL1, his words): "consider if anything you learned from this testing can improve anything in the kestrel browser app ... video playback quality, video playback smoothness, speed of the browser,
scrolling smoothness, image loading speed and quality, or anything else ... which is running on the same tablet with identical hardware as the yt lite app. If you learned anything that can help improve the browser by optimizing
it for the specific tablet hardware, include it in the update."

Rule of this note: what was MEASURED on the tablet (by another app), what the browser ALREADY does, what was CHANGED, what was considered and NOT done, and what stays OPEN. Nothing in the code change of this round
(alpha124) ran on the tablet: it is diagnostics, a digest fix and guards. Say so wherever it is quoted.

## 1. Where the numbers come from, and what they can and cannot say

- YT Lite 1.3.0 (a separate light YouTube client by the same owner, Compose + Media3 ExoPlayer, NOT this repo) has a built-in "Performance test": the app scrolls its own lists with its own scroll calls (no finger), plays two
  videos (A: 720p at 25 fps, B: 720p at 60 fps) under four settings, and writes one report. The owner pasted the finished report (2026-12-03, 7 min 5 s, battery 40 %, 34.3 to 34.8 deg C, thermal status none).
- Same device: alps 711 (MT8168B), Android 10 (API 29), armeabi-v7a, 1954 MB RAM, 128 MB heap class, low-RAM flag, 600x973 at 170 dpi, WebView 74.0.3729.186, no Google services.
- It transfers to Kestrel only where the HARDWARE is the thing measured: the video decoders, the GPU compositor, the four A53 cores, the screen. It does NOT transfer for what is engine-specific (Compose recomposition is
  YT Lite's own cost; Gecko's page work and WebRender are Kestrel's).
- The network is NOT known from that report: its "about 1048 Mbit/s" is the Wi-Fi link rate the system reports, not the internet speed. A 5.7 Mbit/s video played 4 x 46 s with 0 stalls and a first picture after 1.3 to 1.7 s, so the
  link was at least about that fast during the test. That neither confirms nor contradicts the hotspot's 5 Mbit/s cap in docs/HARDWARE.md.

## 2. Facts measured on this tablet (all by the YT Lite test, one run)

| What | Result | Meaning for Kestrel |
| :- | :- | :- |
| Hardware decoders (MediaCodecList) | H.264 `OMX.MTK.VIDEO.DECODER.AVC` 145 fps at 720p, 64 at 1080p, level 4.2; VP9 `...VP9` 68 at 720p, 30 at 1080p; HEVC `...HEVC` 145 at 720p, 64 at 1080p; AV1 software only (below 1080p30) | Same list as the Diagnostics "video fitness" lines of this repo (ANS60 section 1): confirmed from a second source. Never rely on AV1. |
| VP9 hardware decode, 720p25 3.9 Mbit/s and 720p60 5.7 Mbit/s | 0 of 1511 and 0 of 2704 frames dropped, 0 stalls, decoder started in 85 to 141 ms, frames ready 44 to 45 ms ahead of their time | The DECODER is not the limit for 720p at 60 fps. Whatever limits a page video is the path after the decoder (compositing) and the network. |
| Asynchronous MediaCodec queueing ("Smoother video decoding") | 0.0 % dropped with it, 0.0 % without; first picture 1.3 s vs 1.7 s (noise: the second default run gave 1.5 s) | No gain on this decoder. Confirms ANS60d "considered and not done"; now also a test guard (YL1d). |
| Picture on a SurfaceView vs a TextureView ("Compatible video picture") for the same 720p60 film, 46 s | window drew 105 frames (over 33 ms: 19) vs 1771 frames (over 33 ms: 595): 17 times the frames, 31 times the slow ones; 97 % of the TextureView frames late, "GPU commands" 1645 of them | A SurfaceView picture costs the app window about 2 frames a second (the screen composes it as its own layer). A TextureView makes the GPU redraw the whole window for every video frame: the average frame took 32 ms, so the Mali-G52 MC2 manages roughly 30 full-window frames a second here, and 60 fps looks uneven. Kestrel's own player is a SurfaceView; keep it so (guard in YL1d). |
| Scrolling a Compose list by app-driven scroll (Home, Search) | slow scroll 54 to 56 % of frames over 17 ms but only 24 to 33 over 33 ms in 15 s; fast flicks 58 % over 17 ms; late frames most often "recomposition and animation" then "GPU commands" | On a 60 Hz screen a frame over 17 ms is one missed refresh (common here), over 33 ms is a visible hitch: judge smoothness by the over-33 ms count (Kestrel's frame watcher and digest `jankFrames` already do: > 32 ms). |
| Idle list page | 7 frames in 10 s | A quiet window costs almost nothing on this GPU. Kestrel's only idle animation is the Neon pulse (see section 3 and 5). |
| Memory, the most after any part of the run | 110 MB PSS (java 22, native 23, graphics 33); NOT an idle number (it was taken after the video parts) | For scale only. Kestrel's own readings are per process (digest: memory by process). |
| Heat | 34.3 deg C at start, 34.8 deg C highest, thermal status none, 7 minutes of continuous work | Battery temperature did not throttle anything in 7 minutes. It says nothing about the CPU die: that is what the new clocks line (YL1c) is for. |

## 3. What Kestrel already does (so nothing was changed for these)

| Lesson | Already in Kestrel | Where |
| :- | :- | :- |
| Video picture on a SurfaceView, decoder output zero-copy | Own full-screen and in-page player are Media3 on a SurfaceView; GeckoView's own default surface is not switched to a TextureView | `NativePlayerActivity`, `InlinePlayer`, ANS60 section 2 |
| Hardware decoders first, no software extension renderers | Selector sorts hardware first; extension renderers off | `PlayerFactory` |
| Do not force asynchronous queueing | Left at Media3's default (on only from API 31) | ANS60 section 5; guard added now |
| Late frames judged by the over-33 ms count | Frame watcher logs frames over 32 ms; the live upload carries `jankFrames` | `diag/Health.kt`, digest |
| Pictures kept as RGB_565 | Tab previews, last-look pictures and back pictures are RGB_565 | `ThumbStore`, `LastLook`, `BackPictures` |
| Nothing competes with a scroll | The Neon glows hold still while a finger drags, during the fling after it, with the keyboard up, in the first seconds of a page load, during a video and while the app is away; the CPU meter reads a few `/proc` files every 5 s only while the app is in front. (The glows DO pulse at 10 Hz when the screen is otherwise idle: the owner asked twice for a pulse he can see, so that stays.) | `ui/Neon.kt`, `diag/CpuMeter.kt` |
| A 60 fps page source cannot be composited at 60 fps | "At most 30 frames a second" switch for page players; hand-over to the own player where the page gives a real URL | Settings, ANS60 section 5, `VideoFlow` |
| First picture at once on a cold start | The last look is drawn first: median 834 ms to the first picture in the owner's uploads | `StartTimeline`, digest |

## 4. What was changed (alpha124; diagnostics, digest and guards only; NOT run on the tablet)

1. **The digest tells the app's own cold start from the owner's time and from claude.ai** (YL1b). The old FOCUS number "cold start 18 s" mixed three things. From the owner's real uploads (119 cold starts): the first picture
   comes after 834 ms (median); the first paint of an ordinary restored page after 7.3 s (median); claude.ai after 19.6 s; 73 of the 119 runs are not counted (the owner typed or chose a page first, or the process had waited in
   the background). So the app's start is fast; the long number is mostly one page, which keeps the page process's main thread at 99 to 100 % for the whole load (PROFILE_CLAUDE_AI.md).
2. **A CPU-clock reading at every busy moment** (YL1c): the `cpu busy` line now ends with ` | clocks 1500/1500/1500/1500 of 2000 MHz` (the four cores' current clock and the chip's top clock) or ` | clocks unreadable`
   when this Android build does not let an app read `/sys/devices/system/cpu/cpu*/cpufreq`. Five tiny file reads on the IO lane, at most once per 30 s, only while the app is in front. The digest prints the median share of the
   top clock at the busy moments. It answers one question that nothing in the uploads could: is the chip simply slow (clocks at the top while claude.ai loads: nothing to tune but the work itself) or held back (the governor
   or the heat keeps the cores low: something to tune or to explain)?
3. **Guards** (YL1d, `OwnerRulesTest`): no TextureView and no `BACKEND_TEXTURE_VIEW` in the app code; no `forceEnableMediaCodecAsynchronousQueueing`. A later edit that adds either fails the build and points here.
4. **docs/HARDWARE.md** carries the measured facts above (YL1e).

## 5. Considered and NOT done, with the reason

- **Force asynchronous MediaCodec queueing on Android 10**: measured no gain (section 2); Media3 itself turns it on only from Android 12.
- **TextureView for any video** ("compatible" picture): 17 times the window frames and 31 times the slow ones on this GPU (section 2).
- **Allow VP9 or 60 fps on pages by default**: the decoder copes (0 drops at 720p60), but a page's video reaches the screen through the engine's compositor, where the YT Lite TextureView result is the nearest
  evidence: about 30 full-window frames a second. The owner's own Diagnostics show 0.8 % dropped frames for YouTube in a page today; changing the default format policy without a tablet run could lose that. The digest's
  "Video formats" A/B (setting_ab) and the dropped-frame lines are the way to decide; this note adds no new default.
- **Handing a MediaSource/blob (YouTube) page video to the own player**: it has no address to hand over (the existing declines in the Diagnostics are exactly these).
- **Hide-bars-while-scrolling to save frames** (it cut YT Lite's slow-scroll late frames from 56 % to 16 %): that gain was Compose recomposition work, which Kestrel does not have; a Gecko page scrolls inside the engine.
- **Smaller pictures in lists (Coil-style sizing)**: Kestrel's page images are decoded by the engine, not by the app; its own bitmaps are already RGB_565 and small.
- **Stopping the Neon pulse when the screen is idle** (YT Lite's idle window drew 7 frames in 10 s; Kestrel's glows step at 10 Hz, one tiny layer-alpha frame each): the owner asked twice for a pulse he can see, and the cost is NOT
  measured (no number says it is more than a few percent of one core). Left as it is. If the owner ever wants the last bit of battery, a "pulse only for the first N seconds after a touch" switch is the lever; the Diagnostics
  frame counter while idle would show the price first.

## 6. Open questions (the new lines will answer them from the next upload)

1. Between the page's load-stop and its first paint there is a steady 3 to 4.6 s on cold starts (digest first-start section). Candidates: GPU process and compositor start-up, the first WebRender frame. NOT proven.
   Next evidence: a profile of a cold start (Settings > Live diagnostics > Record 25 seconds), read with `tools/profile_digest.py --shape`.
2. Does the CPU run at its top clock while claude.ai loads? Read the CPU CLOCKS line of the FOCUS REPORT (section 1) after the owner has used alpha124. "unreadable" is an answer too: then no clock-based tuning is possible from an app.
3. Does a busy moment come with a full run queue (the `/proc/loadavg` line already printed: `tasks running on the whole tablet at the busy moments`)? If the clocks are at the top AND the queue is full, the chip is saturated by Kestrel itself.

## 7. How to read the next upload

`python3 -B -I tools/diag_digest.py` > FOCUS REPORT > "1. SPEED OF THE APP": the three cold-start lines, the CPU clock line, the run-queue line. Compare with the numbers in section 4.1 of this note.

---

# YL2 addendum (2026-12-03, after alpha124): what YT Lite learned AFTER the note above

The first note (sections 1 to 7) used YT Lite's first finished report (1.3.0). Two more reports came in afterwards (1.4.0 and 1.5.0) and YT Lite 1.6.0 was built from them. The owner asked (YL2): "if anything has been learned since the last kestrel browser update which can improve the browser in any way, implement it".
Same tablet, same owner, ONE run per report, and the numbers are about the tablet and Android, not about Kestrel's code. This repository is public: the two accessibility services are the owner's own apps and their ids are deliberately NOT written here.

## 8. What YT Lite measured since (provenance: YT Lite's AUDIT.md section M8, its saved reports 1.4.0 and 1.5.0)

1. **Two accessibility services are switched on, touch exploration is off** (head line of the 1.5.0 report: "accessibility ON, touch exploration off, 2 service(s) switched on"). In YT Lite's three watched scroll parts the accessibility bridge was in 55.0 / 49.2 / 30.6 % of the UI thread's busy
   looks while the thread was busy 67.6 / 62.2 / 27.3 % of all looks: about 37 / 31 / 8 % of the whole UI thread went to talking to the two services. Mechanism: every change on the screen sends an accessibility event to Android's accessibility manager (a SYNCHRONOUS binder call on the UI
   thread, 2.2 % of the looks by itself) and the services then ask for the tree again; YT Lite is a Compose app, where the tree walk is the expensive part.
2. **The processor clock lags behind a scroll.** YT Lite's fast flicks (the app scrolls its list by itself) missed 16.0 % of the screen refreshes at an average CPU clock of 1307 MHz (first run), 7.8 % at 1230 MHz minutes later, and 2.5 % with ONE lowest-priority thread keeping a core busy
   (clock 2001 MHz flat for the whole part). The four cores share one clock (one cluster), so one busy core holds it. NOT measured with a finger: YT Lite 1.6.0 has a finger step (boost off / on / off) that the owner has not run yet. A scroll the app makes by itself gets no touch boost from
   the vendor; whether a finger's scroll does is exactly the open question.
3. **The first run after an install is cold** (16.0 % then 7.8 % a few minutes later is partly cold code and cold picture caches, not separable). Android compiles the baseline profile only while the tablet is idle and charging, unless the install itself compiles.
4. YT Lite's own video-open hitch (12 of the first 15 frames over 33 ms): caption cleaning, a picture handed to the media session and the notification, all on YT Lite's UI thread. Nothing in it is about the tablet.

## 9. Each finding checked against Kestrel (code, the shipped GeckoView 161 library, the owner's 78 live uploads)

| YT Lite learned | Kestrel today | Verdict |
| :- | :- | :- |
| 1. accessibility services cost the UI thread, and are on | **GeckoView 161's own code (read from the shipped library: `SessionAccessibility.Settings.isEnabled()`) turns the page engine's accessibility on when Android says ANY accessibility service is enabled (`AccessibilityManager.isEnabled()`), not only a screen reader**; touch exploration is a second flag that only changes a few input details. With the engine on, Gecko builds an accessibility tree for every page and sends events to Android for focus, text and scroll changes. Kestrel never set or recorded any of it. `research/TYPING.md` item 3 asked the owner in November whether an accessibility service is on and the answer never came: YT Lite's report is that answer. So Kestrel G has most probably run with the page engine's accessibility on all along (NOT proven for Kestrel's own runs: the state was never recorded). The engine's `accessibility.force_disabled` exists in 161 (library strings). 78 uploads: no accessibility line at all. | **APPLY** (section 10): record the state, and keep the engine's accessibility off unless a screen reader is on, with a Settings choice and a start guard. |
| 2. a lagging clock costs flick frames | alpha124 reads the clocks at busy moments only (no upload yet), nothing at scroll time. Gecko scrolls on its compositor thread: no Java scroller, so a vendor boost hooked into Java scrollers cannot see it; a touch-driven boost (the input path) may or may not cover the fling. | **ADD** (section 10): read the clocks while the finger scrolls (evidence), and an opt-in "keep the processor fast while scrolling" (default OFF) whose effect the clock line and the digest show. The default waits for YT Lite's finger step. |
| 3. cold first run, compile state | already done: LAB5 reads `ProfileVerifier` (`start art` line), LAB7 hands the `.dm` file to the installer (the update compiles while it installs). 123 start lines in the uploads read `profile-code=1 embedded=true compiled=yes waiting=yes`. | nothing to do |
| 4. video-open hitch | not applicable: Kestrel makes no media-session picture or notification of its own for page films, the engine does captions. | nothing to do |

## 10. What changed in alpha125 (YL2b), and what it rests on

1. **Page accessibility (screen readers): Automatic / Always on / Always off** (Settings > Network lab, Kestrel G only). The engine's own preference `accessibility.force_disabled` = 1 means "never start the accessibility engine" (0 = the engine's own rule, -1 = always on; read once, at the first use, which is why it is written into the config file the engine reads before it starts, `GeckoPrefs.a11yLines`). Automatic writes it when Android says some accessibility service is on and NO screen reader (touch exploration, the flag GeckoView itself calls a screen reader) is on: exactly this owner's tablet. With no service on, nothing is written and the engine is exactly as before.
   - Pure rules and tests: `core/a11y/PageA11y.kt` (`PageA11yTest`, 15 tests): `forceOff(mode, anyOn, screenReader)`, the start guard `atStart`, the texts.
   - **Safety net:** a start with the preference in force leaves a mark (`a11y_start`) that the engine's first steady picture takes away (15 s of drawing, or the app left after its first picture; the same moment as the hardware drawing trial). Two starts in a row that never settled put the choice back to Always on and say so in Settings. One start is not enough to blame the preference: the first start after an install often ends within seconds for reasons of its own (research/DG1_FIRST_RUN_AFTER_INSTALL.md).
   - **What is NOT proven:** (a) that the engine starts and pages draw with the preference on THIS tablet (nothing was run on a device); (b) that it is supported or documented by Mozilla for GeckoView (the name is in the shipped library, `tools/check-gecko-prefs.sh` checks it, but no Mozilla text found says it improves performance there); (c) that the engine's accessibility is really on today with the owner's two services (the rule from GeckoView's own code says so; no upload ever recorded it, alpha125 writes the state); (d) the saving: YT Lite measured the cost of the SERVICES' side on its own Compose screens (about a third of its UI thread while scrolling), Gecko's cost with accessibility on is Gecko's own tree plus the same binder events, never measured here. The digest's SETTING A/B (`a11y_engine`, `a11y_mode`) is the measurement: page times and scroll lateness with the engine's accessibility "on" against "off".
   - **Where the decision is taken, and the limit of the safety net:** once per process, at the REAL engine start (`GeckoEngine.create` -> `GeckoPrefs.a11yEngineStarting`), never by the config warm-up (which runs in every process start, also one that only does a background job) and never by an optimizer step (`OptimizerApply.write` clears the mark like the drawing trial's). The net only catches a start that does not settle: the engine ending within its first 15 s of drawing, twice in a row (the third start is the first protected one). A failure that appears later (for example an accessibility service switched on while Kestrel runs, or a page that needs it) is NOT caught; Always on is the way out, and `gecko onCrash` / `gecko onKill` in the next upload's histogram next to `a11y_engine` would show it.
   - **Who loses:** a helper app that reads the TEXT of a page in Kestrel G (Voice Access, Switch Access, an automation service) sees nothing of the page while it is off. The browser's own screens (address bar, menus, Settings) stay readable: those are ordinary Android views. A screen reader (touch exploration on) keeps the page accessible in Automatic; one switched on while Kestrel runs gets a short message (close Kestrel and open it again). Always on gives the engine's own rule back.
2. **Clock readings at scroll starts (evidence, always on, nothing to switch).** At the first move of a drag (at most one scroll in 4 s, 80 a run, never while a private tab is in front) the fastest core's clock and the chip's top clock are read from cpufreq, and once more 300 ms later: two small file reads on the IO lane each. The sums ride in the uploads as `scrollClkN / scrollClkStart / scrollClkLater / scrollClkSlow / scrollClkTop` (MHz and counts) and the Health line `cpu scroll-clocks` says it in words after the 6th, 20th and 60th scroll. This answers the question YT Lite could not: does the clock lag at the start of a scroll in THIS browser? (`core/perf/ScrollBoost.kt`, `ScrollBoostTest`.)
3. **"Keep the processor fast while scrolling (experiment)", OFF by default** (Settings > Network lab). One lowest-priority thread that does plain arithmetic while a finger drags and for 1.5 s of glide after it; the cores share one clock, so one busy core holds it up (YT Lite: 7.8 % late screen updates at the clock the tablet chose, 2.5 % held). Stops by itself after 40 s, under Android's battery saver, from thermal status moderate, and when the app leaves the screen; the battery-saver and heat questions are asked by the thread itself every 2 s (never the screen thread); a thread that cannot start is swallowed and counted. Costs: one core's worth of idle-time work while scrolling (heat, battery), nothing otherwise. The uploads carry `scrollBoostRuns` and `scrollBoostSec` so the price is visible.
   - **NOT proven:** that it helps a finger scroll in Firefox at all (YT Lite's gain was for a scroll the app drove itself, in Compose; a finger may already get the maker's touch boost); that it does not cost more than it gains on this tablet's battery. That is why it is a switch, default OFF, and why item 2 exists: the next upload says whether the clock lags at scroll starts, and the SETTING A/B (`lab_boost`) says whether the switch helped.

## 11. Considered and NOT done

- **Make the scroll experiment the default.** No finger measurement from YT Lite yet (its 1.6.0 finger step is for the owner to run), none in a browser. The default is decided from the numbers in item 2 and the A/B.
- **Slim the page's accessibility tree instead of switching it off** (what YT Lite tried with its card semantics): Gecko builds the tree inside the engine, there is no switch for its size; the one lever is the preference above.
- **Narrowing the owner's two accessibility services** (event types, window-content capability): they are his own apps in other repositories, not touched here. If the services' side is the main cost, narrowing them helps every app on the tablet; the A/B in this note says how big the part Kestrel can remove is.
- **The WebView build (Kestrel, Chromium 74):** its accessibility switch is Chromium's own and has no preference hook in an app; nothing to change there.
- **Compile state, video-open hitch:** see section 9 (already covered / not applicable).

## 12. How to read the next upload (owner uses alpha125 for a day, then `python3 -B -I tools/diag_digest.py`)

1. FOCUS REPORT > "1. SPEED OF THE APP": the line `engine accessibility (alpha125+)`: uploads say off / on / none; `give-up(s)` greater than 0 means the safety net fired (read the `engine a11y` lines around it before anything else: it is a start problem, not a speed result). The `engine a11y` Health line in Diagnostics names the counts and the choice, never an app.
2. The line `clock at the start of a scroll`: a start well under the top clock that is still low 300 ms later = the governor lags behind scrolls here; a start already near the top = nothing to gain from the experiment.
3. SETTING A/B: `a11y_engine` (off against default = the uploads before alpha125, a before/after of everything else too: read it as a hint), `a11y_mode` (only appears once the owner tries Always on for a day: the real A/B), `lab_boost` (the experiment).
4. The owner can do the clean test by hand: Settings > Network lab > Page accessibility > Always on for one day, then back to Automatic, and (separately) the scroll experiment on for one day. The digest does the rest.

## 13. YL3 (2026-12-05): what YT Lite 1.9.0 to 1.15.0 added, what was ported, what was not

Owner request 2026-12-05 (TASKS.md YL3, given in the YT Lite session): consider whether the "own sharp picture" and the rest of what YT Lite learned improves Kestrel's video playback or anything else; implement and release it. Provenance: github.com/tjshea90/yt-lite, `docs/TEXTUREVIEW-TUNING.md` (sections 7 to 16), `docs/perf/*.txt` (the owner's reports). Nothing here ran in Kestrel; Gecko's own page video is a different path (no ExoPlayer, no surface choice) and is NOT touched.

### 13.1 Ported: the own renderer as the fourth picture choice (opt-in, default stays Automatic)
- What: Settings > "Picture of Kestrel's own player" > "Sharp without redrawing the window (experimental, Android 13 or older)" = `VideoPicture.OWN`. Files: `geckoapp/.../web/GlPicture.kt` (EGL ES2 thread, external-OES shader, `eglPresentationTimeANDROID`, crash marker `glpicture.trying`, failure counter), `GlStats.kt` (the numbers that go to the log when the film ends), `EvenRelease.kt` (paced release: a 48+ fps film's pictures are released with their time 32 ms early; core `PacedRelease` has the tested arithmetic), `PictureSurface.kt` (the one place that decides), `PlayerFactory.create(..., pic)` (wraps the stock codec factory only when the choice is OWN; Kestrel keeps Media3's own video renderer, YT Lite replaced it).
- Why: YT Lite measured it pixel-identical to the TextureView (likeness 0.9997, three reports) and 58 of 59 pictures a second at 60 fps against 31 to 46 for the TextureView; the window is not redrawn per picture, so a 30 fps film also costs the GPU less than on the TextureView Automatic gives it.
- Fallbacks: any GL failure puts the film on the plain SurfaceView for the rest of that player (`glFailed`); an app stop while the renderer starts or draws its first picture is found by the marker file next run and the choice is put back to Automatic (`modeReset`); SDK 34 and newer never use it; a film that is not 48+ fps gets no paced release (an HLS film that does not state its frame rate is one of those: it then draws about 52 of 59 pictures a second as in YT Lite 1.11.0).
- Slip fix carried over (YT Lite 1.15.0): every new codec gets a fresh external texture (`GlPicture.newTexture`: detach, new texture, attach, `releaseTexImage`), because three reports showed the first H.264 picture after a VP9 stream of the same size drawn with VP9's colours. In Kestrel it is asked for in the codec factory, when a codec is made (old one released, new one has released nothing). INF, not run.
- What the next report/owner must show: the choice is tried on a 720p60 and a 30 fps film in the full-screen player and in the page; the log lines `picture: own renderer ...` and the summary at the end (pictures drawn, ms per step, replaced, errors); a stopped renderer says `picture: the own renderer stopped (...)`.

### 13.2 NOT done, with the reason
- H.264-only as Automatic: VP9 saves a third of the bytes on a 5 Mbit/s hotspot; the VF3 reports say the page film is render-bound, not decode-bound; the VP9 colour tint is about 1.8 % of the range. The owner can already choose "H.264 only" in Settings.
- A 720p cap for page MSE video: the evidence (YT Lite's picture reports) is about Media3 films; HLS already has the cap (PictureCap).
- The scroll boost as a default: Kestrel's own A/B on the lagging film site showed no change (VF3 section 8); YT Lite's gain was in a Compose list.
- The viewport fix of YT Lite 1.14.1: not needed, Kestrel pins a quality by `TrackSelectionOverride`.
- YT Lite's other 60 fps ladders (half-rate, processor hold on the TextureView, GPU probe): YT Lite deleted them in 1.15.0, they bought nothing.

