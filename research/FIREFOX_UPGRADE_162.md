# FIREFOX_UPGRADE_162: "A new version of Firefox engine is out. Implement it into kestrel, make sure it is optimized for my hardware, keep it lightweight, and look at the diagnostics i sent to github" (owner, 2026-12-08, FF2)
Privacy note: this repo is PUBLIC; the owner's per-site numbers stay in the private diagnostics repo, this file names no sites.
Tags: [V] verified in a primary source or the engine's own files, [M] measured in the owner's uploads, [E] estimate, [N] not proven.

## 1. What is out [V]
- Mozilla Maven (`geckoview-armeabi-v7a/maven-metadata.xml`, checked 2026-12-08): newest = release = `162.0.20261204170453` (armeabi-v7a build exists: the only one this 32-bit tablet runs). 161 also got a rebuild `161.0.20261130185826`; the app was on `161.0.20261118180411`.
- `feature-webcompat` (Mozilla's site-fixes extension): `162.0` exists (also `161.0.1`); pinned `162.0` (was `161.0`).
- Release notes were not re-fetched (no page-fetch tool in this session); the changes below are read from the engine's own files.

## 2. What was changed
- `geckoapp/build.gradle.kts`: `geckoVersion = "162.0.20261204170453"`, `webcompatVersion = "162.0"`. Nothing else pins the engine (user agent, saved-state "same engine" checks and the in-app notice read `MOZ_APP_VERSION` at run time; a new engine drops saved page states and last-look pictures once, on purpose).
- Clean compile of `:geckoapp` against 162 with no source change.
- Weight: the AAR is 91.05 MB vs 90.56 MB (+0.5 MB, +0.5 %), `libxul.so` 119.16 MB vs 118.27 MB (+0.9 MB, +0.75 %) [V]. Nothing was added to the app; the APK grows by about the same amount.

## 3. The engine's preferences, 161 -> 162 [V]
- `tools/check-gecko-prefs.sh` against 162: 85 names Kestrel writes or reads, **0 missing**.
- Added in 162 (names of libxul strings in our families): `gfx.remote-texture.recycle.enabled` (replaces `gfx.remote-texture.recycle.disabled`: GPU-process texture sharing, relevant to the graphics-chip mode that is now the default), `javascript.options.ion.environment_specialization`, `javascript.options.experimental.regexp_buffer_boundaries`, `network.http.http2.max_header_list_size`, `network.http.http2.reject_duplicate_pseudo_headers`, `network.http.http2.send_max_header_list_size`, `network.http.http3.send_initial_priority_update`, `network.http.upgrade_use_https_rr`, `network.webtransport.http2.enabled`, `network.cookie.blockFileScheme`, `media.mediasource.mp3.enabled`, `dom.ipc.utilityProcess.startup_timeout_ms`, new CSS flags (`layout.css.border-shape`, `ident-function`, `inherit-function`, `random-item`).
- Removed in 162 (none is ours): `gfx.hdr.windows_display_colorspace_bitfield`, `gfx.linux_window_protocol`, `gfx.os_compositor`, `gfx.remote-texture.recycle.disabled`, `gfx.supports_hdr`, `media.peerconnection.sctp.use_dcsctp`.
- Defaults of the new names are compiled into the engine and are not in the strings. I changed none of them: a guess would be a guess.

## 4. Hardware (MT8168B, Mali-G52 MC2, 2 GB, Android 10 Go, 32-bit): what was checked, what was left
- The hardware file the owner sent (Alps 711 / tb8168p1_bsp, Android 10 patch 2021-07-05, low RAM, 128 MB class, 600x973 at 170 dpi, font scale 1.2) is the same device as docs/HARDWARE.md: nothing in the tuning has to move.
- Kept as is, still valid: armeabi-v7a engine only, one content process, memory caches sized for 2 GB, stored `omni.ja`, baseline profile, the graphics-chip-with-fixes default (owner decision 2026-12-05).
- Mozilla's armv7 build is profile-guided and link-time optimised; a custom build is not possible in CI.

## 5. The owner's diagnostics, 37 uploads 2026-12-01 to 2026-12-08, alpha119 to alpha141 [M]
All five focus areas are in their OK bands: cold start to first picture 724 ms; first paint of other pages after a cold start 6.8 s; engine ready 968 ms; typing in the address bar 9 ms; tab switch 176 ms; free memory median 806 MB; 0 engine kills; real load failures 3 of 978 (0.3 %); first paint median 1.26 s; load finished median 4.1 s; dropped video frames 1.5 %; 0 self-check failures; 0 certificate errors; the page cache is 171 MB (was 497 MB before alpha123).
Watch items, none is a setting: (a) pages are CPU-bound on this CPU (search results 85 % lateness, 9.2 s load; two heavy sites 93-96 %): the engine's own JS speed is the lever, so the engine bump is the change that can help; (b) memory by process: the graphics-chip mode costs a 106 MB GPU process (software drawing was 52 MB): the whole app is 384 MB of 2 GB, still inside the budget [E: worth the smoother drawing]; (c) typing latency inside page text fields is slow (mean 61 ms, 136 keys over 150 ms) and is the page's scripts, not the keyboard (address bar 9 ms); (d) one redirect loop of one adult-kind site (9 times); (e) 181 loads cut short = taps and Back, normal.
Nothing in the numbers supports a default change, so none was made.

## 6. NOT proven
Nothing here has run on the tablet. The first start after the update takes longer (new engine, rebuilt start-up caches, saved page states dropped once). Whether 162 is faster on this CPU is the next upload's job (compare `page loaded paint=` and the LOAD ANALYSIS lateness of the sites above against this week).
