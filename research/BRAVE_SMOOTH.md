# BRAVE_SMOOTH: "When i go to the parlayapi site in brave browser , it is smooth" (owner, 2026-11-24, PERF25)
Owner, verbatim: "When i go to the parlayapi site in brave browser , it is smooth". Sent right after alpha104 (one clip at a time, none while scrolling).
Public repo: the site is named only by kind (a sports-odds developer site: a sideways strip of 60 small looping clips; research/DECORATIVE_VIDEO.md). Tags: [M] measured on the owner's tablet, [V] verified in the engine or a primary source, [S] a secondary source, [E] estimate, [N] not found / not proven.

## 1. Which device? (asked in the reply)
Not stated. If Brave ran on THIS tablet it proves that a browser that draws on the graphics chip copes with the page here. If it ran on the owner's Android 16 phone it proves little (a far faster chip). The work below is valid either way: the tablet's own numbers (section 2) already say that CPU drawing is the main cost on every busy page.

## 2. What Brave / Chrome do and Kestrel G does not
| | Brave (Chromium) | Kestrel G today |
| :- | :- | :- |
| Drawing | GPU rasterising and a compositor thread; animations of `transform` / `opacity` run on the graphics chip [S] | **the PROCESSOR draws** (Software drawing, ON since 2026-11-23) because hardware drawing lost bands of text on this Mali-G52 (research/PAINT_GLITCH.md) |
| Video clips | hardware decoder output is composited by the graphics chip, no copy | with CPU drawing every video frame is copied and drawn by the same four weak cores that run the page's scripts [E] |
| Measured here [M] | not measured | frame callbacks a second after a page load: **median 6.4** (60 = keeps up), late frames 78.9 % over 14 pages; heavy chat app first paint **2.0 s hardware -> 14.6 s software**; typing waits for the page's next frame up to 1.2 s (alpha103 uploads, 2026-11-24) |
So the best explanation of "Brave is smooth, Kestrel G is not" is the drawing path, not Shields, not the clips alone. The clip limits of alpha102 and alpha104 only remove load from an overloaded processor; they cannot make CPU drawing as fast as a graphics chip.

## 3. What Mozilla's own bug reports say about Mali and this fault family (read 2026-11-24)
| Bug | GPU | What it says | Pref |
| :- | :- | :- | :- |
| 1689064 [V] | Mali-T628 | "optimized" shader variants give completely broken rendering; Mozilla blocked them on all Mali-T6xx | `gfx.webrender.use-optimized-shaders=false` |
| 1669960 [V] | Mali-G72 | blurry / corrupt text after bug 1669494 used glBlitFramebuffer to resize picture-cache textures; the real cause was GL_LINEAR not supported for blitting RGBAF32 (bug 1677757); fix: Mali-G goes back to glCopyImageSubData | none (code) |
| 1685276 [V] | Mali-G77 | display corruption: `eglSetDamageRegion` after offscreen passes without a driver flush; fixed in code; partial present kept for Mali-Gxx | none (code); `max-partial-present-rects` already off here |
| 1558374 [S] | Mali-G71 | black squares; scissored `glClear` avoided on Mali-Gxx | `scissored-cache-clears` already off here |
| 1607335 (wr-mali tracking) [V] | Mali family | still open: 1736299 pages corrupted on Mali-G71, 1814665 black / white tiles on Pixel 6 Pro, 1872745 pages gray or flickering | none named |
| (this fault) | Mali-G52 | **no report found** for Mali-G52 text bands [N] | - |
The engine itself carries Mali-specific code (strings in libxul 160: renderer-name checks for `Mali-T` / `Mali-G`, a `u_mali_workaround_dummy` shader uniform) and two switches that earlier sessions never tried: `gfx.webrender.use-optimized-shaders` (and `gfx.blacklist.webrender.optimized-shaders`) and `gfx.webrender.draw-calls-for-texture-copy` (the texture copy done with draw calls instead of the driver's copy call; the bug that added it was not read, the Bugzilla search was blocked [N]). Mozilla's fixes always went into code paths for ONE driver family; this tablet's driver (Android 10, patch 2021-07) may be one nobody reported. So whether hardware drawing can be made safe here is an experiment, not a certainty.

## 4. What alpha105 builds: the hardware drawing trial (core DrawTrial, Settings > Network lab > "Hardware drawing trial (experiment)")
- Off (default) = exactly what the tablet runs now. 1 = hardware drawing with `use-optimized-shaders=false`, `draw-calls-for-texture-copy=true`, `program-binary-disk=false` (the driver's saved compiled programs), on top of Safe drawing (already on). 2 = the same plus `layers.gpu-process.enabled=false` and `precache-shaders=false` (no separate renderer helper process, no compile-everything at start).
- While a trial runs Software drawing is not written (they exclude each other); the choice applies at the next start.
- It cannot trap the person: a start mark is written when a trial start begins and taken away after the engine has drawn 15 s (or the app is left after its first picture); a mark still there at the next start means that start never steadied (the driver killed the app) and the trial switches itself off, with a line in Settings and in the Diagnostics (`engine draw-trial`). A page-process crash within 3 minutes of the app's start also ends it.
- The Diagnostics `engine draw-prefs` line now reads back the five trial prefs and `software.opengl`; every upload records `draw_trial`, and the digest's drawing A/B (`drawing=hardware trial 1`, `software`, ...) compares page animation (`fm=`), first paint and typing.
- The owner's test, 3 minutes: Settings > Network lab > Hardware drawing trial > 1 > restart Kestrel (close it from recent apps) > open a chat page with a table (claude.ai) and YouTube > scroll for a minute. Bands of missing text (a thin line through some words, blocks that go away on scroll): try 2; bands again: set Off. No bands: leave it on for a day, then send diagnostics.

## 5. What it changes if it works / what is next if it does not
- Works: the digest numbers (fm=, first paint, typing) say how much; then a bisect (one switch at a time) finds the smallest set, and the heavy page, the clip strip, typing and scrolling all get the graphics chip's speed. The clip limiter stays as a safety net for CPU drawing.
- Fails (bands in both 1 and 2): the known Mali paths are ruled out; hardware drawing stays closed on this tablet and the work goes to making CPU drawing cheaper (fewer simultaneous page animations, a lower frame rate for pages with animation strips).

## 6. NOT proven
- Nothing here has run on the tablet: no GPU in this sandbox, so the trial is code-reviewed, unit-tested (the rule, the guards) and compiled, not drawn.
- Whether any of these switches touches the Mali-G52 band fault is an hypothesis from other GPUs' bug reports.
- Which device Brave ran on.

## 7. claude.ai, December 2026 (BRV2)
Owner, verbatim (2026-12-12, after alpha153): "Brave browser runs claude.ai sites much smoother than kestrel. See if you can figure out why". Tags as at the top. Numbers from every live-diagnostics upload in the private repo (2026-11-21 to 2026-12-12; read with two throwaway scripts outside the repo that split the `page timing ... fm=` lines and the `win typing-page` lines by site and by the upload's settings). Only claude.ai is named here.

### 7.1 What Brave is here
A whole browser with its own Chromium (Blink layout, V8 scripts, a network service and its ad-block outside the UI thread [S]). It cannot be put under Kestrel's own UI: research/ENGINES.md section 1 (no embeddable arm32 Chromium; the tablet's WebView provider cannot be replaced). So the question is what Kestrel G does differently, and which of those differences are ours.

### 7.2 What the tablet measured on claude.ai [M]
The page's own frames in the 2.5 s after a load (`fm=`), 72 claude.ai loads:
| Settings of the upload | loads | frames a second, median (p25 to p75) | share of late frames | longest gap, median |
| :- | -: | :- | :- | :- |
| 60 a second, processor drawing | 28 | 4.4 (2.4 to 6.0) | 100 % | 755 ms |
| 60 a second, graphics chip | 17 | 3.2 (0.8 to 4.0) | 100 % | 967 ms |
| Calmer redrawing (30), graphics chip | 25 | 4.4 (2.4 to 13.6) | 88 % | 633 ms |
Reading: right after a load claude.ai gets 3 to 4 frames a second whatever the drawing mode or the cap. The page's own main thread is full (the alpha113 recording, PROFILE_CLAUDE_AI.md section 9: 100 % busy for the whole 20 s, a thousand small modules each opened, streamed, instantiated and evaluated on one Cortex-A53). That part is the engine doing the site's work, not a switch.

A typed character to the page's next frame (`win typing-page resp=`), claude.ai only:
| Settings of the upload | keys | mean | median of the runs | keys that waited 150 ms or more |
| :- | -: | -: | -: | -: |
| 60 a second, processor drawing | 816 | 37 ms | 25 ms | 3.7 % |
| 60 a second, graphics chip | 243 | 89 ms | 21 ms | 5.8 % |
| Calmer redrawing (30), processor drawing | 271 | 41 ms | 38 ms | 4.1 % |
| **Calmer redrawing (30), graphics chip (the tablet since 2026-12-05)** | 99 | **183 ms** | **112 ms** | **29.3 %** |
Other pages, graphics chip: 60 a second median 23 ms, mean 32 ms (151 keys) against Calmer redrawing median 44 ms, mean 75 ms (927 keys). Caution: the settings changed together with the calendar (since 2026-12-05 the tablet runs Calmer redrawing + graphics chip + Calm pages + engine accessibility off, all at once) and claude.ai itself changes; the claude.ai row of the current settings has only 16 runs. The direction agrees with Auto-tune's two measured losses of Calmer redrawing (research/HWA1_AUDIT_2026-12-11.md G1).

### 7.3 The causes, ranked by what they cost and whether they are ours
1. **Calmer redrawing is ON on the tablet (ours, the owner's switch)** [V code, M]. `layout.frame_rate: 30` (GeckoPrefs.labLines). Firefox's gfxPlatform::Init (read verbatim on the GitHub mirror of mozilla-firefox/firefox, 2026-12-12) creates the global vsync source as `ForceSoftwareVsync() ? GetSoftwareVsyncSource() : GetGlobalHardwareVsyncSource()`, and the refresh driver takes its rate from that dispatcher: the whole engine ticks at 30 a second, so scrolling, animations and the echo of a typed key wait for a 33 ms tick, where Brave draws 60. That the compositor in the graphics helper process follows the same source was not read [N] (research/BROWSER_TECHNIQUES.md says it does). It is the one cost the owner can remove at once: Settings > Network lab > Calmer redrawing off, then Restart Kestrel now (the alpha153 advisor already suggests it).
2. **The engine itself on a heavy script page (not ours)** [M on our side, S on Chromium's]. Every module request of the page crosses the parent process's main thread (IPC, the HTTP channel, the cache, Firefox's tracking classifier and our blocking `onBeforeRequest` dispatch, which runs even with Shields down for the site: PROFILE_CLAUDE_AI.md sections 5 and 8), and the page process then works through a thousand modules on one core. Chromium's network service and Brave's ad-block run outside the UI thread [S]; V8 and SpiderMonkey on a 32-bit A53 were not compared here [N]. The only lever of ours left is the per-tab blocker design (ND2c: a Shields-down tab pays no dispatch), still open.
3. **Calm pages is ON on the tablet (ours, the owner's switch)** [V]. It tells claude.ai "prefers less motion" (sites cut their own transitions), plays GIFs once and, from alpha154, stops smooth scrolls. Brave does none of that: the same page moves more smoothly there because it is allowed to move. Not a speed cost; a look.
4. **Smooth scrolling was fixed OFF for every page (ours, gecko-prefs.txt since alpha3)** [V for the check, S for the call site]. `nsLayoutUtils::IsSmoothScrollingEnabled()` (verbatim) returns `StaticPrefs::general_smoothScroll()` (only a resist-fingerprinting case returns true), and Firefox's own default is `true` (StaticPrefList.yaml, verbatim). The scroll code asks that function for every smooth scroll a PAGE requests (ScrollToWithOrigin: `aParams.IsSmooth() && nsLayoutUtils::IsSmoothScrollingEnabled()`; read through a summary of the file, not verbatim). So `scrollTo` / `scrollIntoView` with `behavior: 'smooth'` and CSS `scroll-behavior: smooth` JUMPED in Kestrel G while Brave animates them. GECKO_SPEED.md, SCROLL.md and LAB5_PREFSWEEP.md said "wheel and keyboard only": wrong for page-requested scrolls (corrected there). Touch flings were never affected. Whether claude.ai asks for smooth scrolls was not read [N]. alpha154: the line is gone from the config file and the pref follows Calm pages (on = false, off = the engine's own default).
5. **The graphics chip runs with three Mali fixes and five shortcuts off (ours)** [V]: `use-optimized-shaders=false` (Firefox's default is true, blocked by Mozilla only on Mali-T6xx), the whole screen presented every frame, plain texture uploads. Each was a guess against the bands of missing text (PAINT_GLITCH.md), never tested alone. Cost on this tablet unmeasured [N]: Auto-tune now has one test for each (HWA1d five + BRV2 `wr_optshaders`), each asking about missing text afterwards.
6. **A bigger pre-drawn area (ours, Scroll feel "Smoother")** [V values, E cost]: skate 4.0 / stationary 3.0 and 180 s expiry against Firefox Android's 1.5 / 1.5 and 15 s (StaticPrefList.yaml, verbatim). More page is kept painted around the screen, so a page that changes under it (an answer that streams in) has more to repaint. An A/B candidate (HWA1_VERIFICATION_2026-12-11.md "displayport expiry"), not changed.

### 7.4 What alpha154 builds
- general.smoothScroll follows Calm pages (gecko-prefs.txt config v12 no longer fixes it; GeckoEngine.applyVideo sets it live; Diagnostics reads it back; Settings text says it). Test: OwnerRulesTest `brv2SmoothScrollingFollowsCalmPagesInsteadOfBeingFixedOff`.
- Auto-tune: `wr_optshaders` ("Optimized drawing programs"), graphics chip only, one engine start, the glitch question. Test: OptimizerPartsTest `brv2TheOptimizedDrawingProgramsAreTestedAlone` (the plan still fits an evening).

### 7.5 What the owner can do, in order
1. Settings > Network lab > Calmer redrawing OFF, then Restart Kestrel now. Type and scroll on claude.ai for a day; the next upload says whether typing goes back toward 20 to 40 ms.
2. To compare looks with Brave: Settings > Video > Calm pages OFF (claude.ai's own transitions and smooth scrolls come back).
3. Auto-tune once with the graphics chip on (the seven graphics tests).
4. The missing recording: Settings > Live diagnostics > "Record 25 seconds of what I do now" on claude.ai while an answer streams in and while scrolling the conversation. All three claude.ai recordings so far are page LOADS (alpha111 to alpha113, before the graphics chip became the default); nothing shows what the engine does while the page is in use.

### 7.6 Not proven
- Nothing of alpha154 ran on the tablet. The numbers in 7.2 are the tablet's own, but each row mixes days, builds and versions of claude.ai.
- Brave was not measured with our tools (and the device it ran on was not stated this time either).
- That the compositor follows the 30-a-second source; that claude.ai uses smooth scrolls; the cost of each Mali fix.
