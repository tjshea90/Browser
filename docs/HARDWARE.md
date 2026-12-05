# Target hardware and what it forces on the design

Source: `docs/hardware/hardware_.txt` (supplied by the owner) plus the owner's statements that the tablet reaches the
internet **only through a phone hotspot**, has **2 GB of RAM**, and has **no Google Play Store and no Google services**.

| Fact | Derived constraint |
|---|---|
| MediaTek MT8168B, Mali-G52 MC2 | Low-end quad-core in-order CPU class (public specs, not in the file). Keep main-thread work tiny, no startup JIT storms, ship a baseline profile if possible, keep hardware acceleration on. |
| Android 10 **Go** (API 29), "modified" build | `minSdk 29`. Anything newer must be behind `Build.VERSION.SDK_INT` guards (the same APK should still run on Android 16). Go = aggressive low-memory killer. |
| **2 GB RAM** (owner), `ro.config.low_ram=true`, memory class **128 MB** | Per-app Java heap cap 128 MB; no `largeHeap`; keep our own heap < ~25 MB. 1 live WebView (+1 for an opener), hibernate the rest. Handle `onRenderProcessGone`, `onTrimMemory`. |
| `sys_mssi_t_32_ago` system image | Likely 32-bit userspace (armeabi-v7a). Ship **no native code** so ABI does not matter. |
| Security patch 2021-07-05, kernel 4.14.141 | OS is years behind on patches; the app cannot fix that. WebView version unknown and may be old -> detect, show in About, warn on NTP. |
| `ro.crypto.state=unencrypted` | App data at rest is unencrypted: persist as little sensitive data as possible, `allowBackup=false`, private window leaves nothing, recommend a screen lock. |
| 600x973 @170 dpi, font scale 1.2 | ~564x916 dp portrait tablet (below `sw600dp`), mdpi resource bucket: vector icons, `sp` text, >=48 dp targets, honour font scale. |
| `getMaxSupportedUsers=1` | No multi-user handling needed. |
| Stock launcher Quickstep (Android 10) | Gesture navigation may be on: avoid edge-swipe gestures in our own UI. |
| **Internet only via phone hotspot** (owner) | Metered, variable latency, may drop or have "no internet"; carrier sits in the path. -> data-frugal defaults, cache-first when offline, never reload background tabs at start, HTTPS-first (cleartext can be tampered with), confirm large downloads, data-used counter, no background traffic except a tiny weekly conditional list refresh, helpful "hotspot has no internet" error page. |
| **No Google Play Store / Google services** (owner) | Never depend on GMS APIs. No Google Safe Browsing (our own malware list is the only protection), no Play-delivered WebView updates (the engine is frozen at the factory version unless the tablet's WebView provider accepts a sideloaded build), manual APK updates, frozen system CA store (July 2021) -> SSL error screen hints at wrong clock / old CA list, About page says plainly what is missing. |
| Search | Owner wants **Google** for anything typed in the address bar that is not an address (default engine, first in the list). |

Still unknown (read them from the in-app About page after the first install and update this file): WebView **package and version** (the single most important unknown: it sets how many
modern sites render, and a `com.android.webview` provider cannot be replaced by sideloading Google's build), free storage, true ABI.

## Measured on this tablet by another app (YT Lite 1.3.0, 2026-12-03; details and limits: `research/YTLITE_SAME_TABLET_2026-12-03.md`)

One run of YT Lite's built-in test on the same device (alps 711, Android 10, 1954 MB RAM, WebView 74.0.3729.186, 600x973 at 170 dpi). It measured the hardware, not Gecko; nothing here was run in Kestrel.

| Fact | Meaning for the design |
|---|---|
| Hardware decoders: H.264 `OMX.MTK.VIDEO.DECODER.AVC` 145 fps at 720p / 64 at 1080p (level 4.2); VP9 `...VP9` 68 at 720p / 30 at 1080p; HEVC 145 at 720p / 64 at 1080p. AV1: software only, below 1080p30. | Never plan on AV1. VP9 and HEVC are real hardware paths, H.264 is the widest. |
| 720p VP9 at 25 and at 60 fps through the hardware decoder: 0 dropped frames in 1511 and 2704, 0 stalls, decoder start 85 to 141 ms, frames ready 44 to 45 ms early. | The decoder is not what limits a 720p60 film on this tablet; the path after it (compositing) and the network are. |
| A film on a TextureView made the GPU redraw the whole window for every video frame: average frame 32 ms (about 30 a second), 17 times the window frames and 31 times the over-33 ms frames of the same film on a SurfaceView. A SurfaceView costs the window about 2 frames a second. | A full-window composited picture tops out near 30 fps on the Mali-G52 MC2. Own players stay on a SurfaceView (guard `OwnerRulesTest.yl1d...`). A 60 fps page video that the engine composites cannot be smooth; cap it at 30 or hand it over. |
| Asynchronous MediaCodec queueing: no difference (0.0 % dropped both ways). | Do not force it on Android 10 (guard). |
| 60 Hz screen: a frame over 17 ms is one missed refresh and is common; over 33 ms is a visible hitch. | Judge smoothness by frames over 33 ms (the Diagnostics `jank` and the digest `jankFrames` do). |
| 7 minutes of continuous scrolling and playing: battery 34.3 to 34.8 deg C, thermal status none. | Battery temperature did not throttle. CPU clocks at busy moments are read from alpha124 on (`cpu busy ... | clocks ...`). |

## Learned later from the same app (YT Lite 1.4.0 to 1.6.0, 2026-12-03; YL2; details, sources and limits: `research/YTLITE_SAME_TABLET_2026-12-03.md` sections 8 to 12)

One owner, one tablet, one run per report; the numbers are about the tablet and Android, not about Kestrel's code. The two accessibility services are the owner's own apps (their ids are not written in this public repository).

| Fact | Meaning for the design |
|---|---|
| Two accessibility services are switched on, touch exploration (the screen-reader flag) is off. In YT Lite's scroll parts the talk with them took about 37 / 31 / 8 % of its whole screen thread. | GeckoView turns the page engine's accessibility on for ANY enabled service, not only a screen reader, so Kestrel G very probably builds an accessibility tree of every page on this tablet. alpha125: Settings > Network lab > "Page accessibility (screen readers)", Automatic = off unless a screen reader is on (engine preference `accessibility.force_disabled`). Not run on the tablet; the digest's SETTING A/B is the measurement. |
| The four cores share ONE clock; a scroll that starts from a quiet tablet starts at the lowest clock and the governor catches up late: 16.0 % / 7.8 % of screen updates missed at an average 1307 / 1230 MHz, 2.5 % with one lowest-priority thread holding the clock at 2001 MHz (a scroll driven by the app, not a finger). | alpha125 reads the clock at the start of every scroll (`scrollClk*` numbers, `cpu scroll-clocks` line) and ships the hold as an experiment, OFF by default ("Keep the processor fast while scrolling"). The default is decided from the next uploads. |
| The first run after an install is slower: Android compiles the baseline profile only while idle and charging. | Already handled (LAB5 `ProfileVerifier` line, LAB7 install-time compile): nothing to do. |

## Learned still later from the same app (YT Lite 1.9.0 to 1.15.0, 2026-12-04 and 2026-12-05; YL3; details, sources and limits: `research/YTLITE_SAME_TABLET_2026-12-03.md` section 13)

Measured on the same tablet by YT Lite's Performance test and its picture comparison (nine reports, one owner). It measured Media3 and the graphics chip, not Gecko; nothing here has run in Kestrel.

| Fact | Meaning for the design |
|---|---|
| A 720p60 film through a TextureView reached 31 to 46 window frames a second (17 to 29 ms each); through a SurfaceView all 59 pictures a second. | Kestrel's own player keeps a SurfaceView above 30 frames a second (TV1). |
| YT Lite's own renderer (the decoder fills a SurfaceTexture, the GPU draws each picture bilinear onto a SurfaceView, stamped for its refresh, released 32 ms early) drew 58 of 59 pictures a second with 0 dropped, and its pictures were pixel-identical to the TextureView's (likeness 0.9997, PSNR 61.8 dB, three reports). | The sharp look is the GPU's bilinear sampling, not the TextureView itself: YL3 ports the renderer as an opt-in picture choice. |
| The MediaTek VP9 decoder reports its colour as "other" (0x1FFFF), so VP9 comes out about +4 red, +4.5 green (of 255) off in BOTH picture paths; H.264 is right. | A film on VP9 is slightly tinted whatever view shows it; not corrected anywhere. Page films through Gecko are not measured. |
| 720p H.264 keeps 97 % of the 1080p frame's edge and 93 % of its fine texture on the panel at half the data (2.3 against 4.6 Mbit/s); 480p loses fine texture first. | A 720p ceiling costs no visible sharpness here (Kestrel's HLS cap already sits there). |
| ExoPlayer's display-size rule made a PINNED 1080p lose to 720p on the panel (Media3 1.7.1, `isSuitableForViewport` in both constraint checks). | Kestrel pins a quality by `TrackSelectionOverride`, which is not subject to it (read in `PlayerQuality.pick`); a `setMaxVideoSize` cap above the viewport is. |

