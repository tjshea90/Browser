# AUD1e: how Firefox, Chrome and Brave get speed, and what Kestrel G does with it (owner request 2026-12-11)

Owner: "do deep research on how Firefox, chrome, and brave browsers optimize their code and features for speed, page caching, page loading and drawing, pre loading pages, etc. Especially for low ram Android 10, considering the hardware i have. Implement the best techniques ..."

Read first, not redone: `BROWSER_TECHNIQUES.md` (the per-technique HAVE / SKIP table of PERF18), `LOW_END_PLAYBOOK.md`, `GECKO_SPEED.md`, `HW_SPEED.md`, `RAM_FOR_SPEED.md`, `SCROLL.md`. This file only adds what a new round of searching (2026-12-11) and a re-read of the tablet's numbers found, and says what was done about it.

## 1. What the tablet's numbers say (so the research is aimed at the right wall)
- Cold start to first picture 775 ms, engine ready 971 ms, a live-tab switch 193 ms: start-up and tab switching are not the problem.
- Page loads are CPU bound: the engine is late 60 to 96 % of a load (google.com 84 %, github 67 %, claude.ai 96 %: load 21 s, first paint 5.7 s). 4 x Cortex-A53 at a low clock, 32-bit userland, drawn by the graphics chip with the engine's text-band fixes (the default since 2026-12-05; the tablet's newest upload shows it in use; saved choices are kept, and Software drawing stays one switch away because the raw GPU path once lost bands of text). Memory is usually fine and the tablet has never been thermally throttled.
- So the techniques that matter here are the ones that make the engine DO LESS WORK on a load (fewer scripts, cached compiled code, no re-parse, no redundant layout) and the ones that hide the wait (show the old picture, start earlier). Techniques that cost RAM or background CPU (prerender of whole pages, extra processes, big speculative caches) are the wrong direction on 2 GB.

## 2. New sources of this round, mapped
| Source | What it says | Kestrel G | Verdict |
| :- | :- | :- | :- |
| Mozilla bug 2087406, fixed in 161 (present in our GeckoView 162) | the engine pre-connects at an Android cold start | in the engine we ship | HAVE (free) |
| Mozilla child-process preallocation changes (serial, delayed while only the home screen shows) and the revert of preallocating WebExtension / GPU processes (bug 1966109, a regression) | fewer processes started early on purpose | we run 1 content process, no extensions process (`extensionsProcessEnabled(false)`), `fissionEnabled(false)` | HAVE; do not "add" a spare process: it was reverted upstream as a regression |
| `GeckoRuntimeSettings.appZygoteProcessEnabled` / `isolatedProcessEnabled` (Firefox 146) | starts child processes from a zygote, a few hundred ms less per process | would lose hardware video (the Java decoders only run in a non-isolated process, `GECKO_SPEED.md`) | SKIP, stays off |
| Mozilla perf guidance: Galaxy A51-class device as the low-end test target; tabs left inactive hang the UI on a Redmi 12 with ~15 tabs | the upstream problem is many tabs on a weak CPU | we keep ONE live engine view, sessions of other tabs are hibernated, the oldest dropped first (PERF24 live budget) | HAVE |
| Chrome M87 to M89: back/forward cache on Android, tab throttling, occlusion tracking, memory-based discarding up to 100 MiB a tab, PartitionAlloc | Chrome pays RAM for instant Back and discards the rest | bfcache on (`max_total_viewers = 6`, 1 h, Instant Back), Back pictures and last look cover the rest, `setActive(false)` throttles hidden tabs | HAVE |
| Chrome team: on extremely low-memory Android devices "trade performance for memory" | the same trade we make | we keep the 64 MB memory cache and 3-minute decoded-image life because the owner usually has 800 MB free | HAVE (owner's call, measured) |
| Chrome 2025: `PageDiscardingHelper` enabled on Android | the browser discards whole idle pages under pressure | our hibernation + KeepReady | HAVE |
| Brave 1.85: adblock memory down 75 % by FlatBuffers | a flat, mmap-style rules image instead of parsed objects | `engine.js` already reads a flat typed-array image (`KEX1`) | HAVE |
| Mozilla startup docs (Fenix `startup-performance`): move work off the first frame, lazy-init, baseline profiles | start-up discipline | `LAB5_STARTUP.md`, ProfileInstaller, lazy init, config pre-warm on a thread (`GeckoEngine.prewarmConfig`) | HAVE |
| Fenix: a new tab's engine window costs 200 to 400 ms | one shared engine view | HAVE (a revive is 0.6 s) | HAVE |

Nothing in this round beats what `BROWSER_TECHNIQUES.md` already records, and Mozilla itself warns against pref tuning of GeckoView beyond what it ships. The honest result of "implement the best techniques" is: the techniques of the three browsers that pay off on this tablet are already in the app; what was found wanting is below.

## 3. What was done in this round for speed (small, safe, measurable)
1. **Nothing competes with the page for the 5 Mbit link at launch (AUD1f).** The new launch-time look at the ad-block lists (a changed list is several MB) waits, 15 s at a time and at most 8 times, while the page in front is still loading; it runs on a lowest-priority thread and starts only 20 s after the app comes to the front. The app download of a new release yields to page loads (`DownloadController.effectiveKBps`, `yieldToPages`).
2. **`cache/gecko_temp` no longer grows without bound (AUD1b-1).** 561 MB of dead scratch files of killed runs sat in the app cache (the engine's TMPDIR); they are unlinked at every cold start. That is storage, not speed, but it also keeps the cache walk short and the install of an update possible on a 16 GB tablet (an update needs free room).
3. **No crash on swipe away (AUD1a).** A crash while leaving costs the next start a cold engine (the owner sees a slow start and a lost tab picture): removing it protects the 775 ms start the numbers show.
4. **Sleep is measured (AUD1c-1).** Without a measured number "does it sleep" is a feeling; the next uploads carry it.

## 4. Candidates NOT done, with the reason (each one needs an A/B on the tablet through the Optimizer lab (`research/OPTIMIZER.md`, `LAB5_PREFSWEEP.md`), never a guess)
| Candidate | Why it could matter | Why not now |
| :- | :- | :- |
| "Lighter Google results" ON for the owner's tablet | Google is the owner's most loaded site (202 loads, 9.3 s typical, CPU bound) | it changes what the owner sees; the owner's switch |
| `network.http.rcwn.enabled` (race the cache against the network) | helps when the disk cache is slow and the network fast | the hotspot is the slow side; the eMMC cache hit is already fast; no evidence; `research/GECKO_SPEED.md` lists this pref as ABSENT in GeckoView 160 and it was not re-checked on 162 (run `tools/check-gecko-prefs.sh` before proposing any pref) |
| `javascript.options.*` JIT thresholds | CPU is the wall | upstream tunes these per device class itself; wrong settings cost more than they gain; no tablet evidence |
| More speculative preconnect to links on a page | hides a handshake | each costs hotspot bytes and radio time; PERF18 measured the existing set (typing, touch, results, look-ahead DNS) |
| Whole-page prerender (Chrome) | instant next page | 2 GB: cannot afford a second page in memory (`BROWSER_TECHNIQUES.md` row 12) |
| GPU drawing | the biggest drawing win in every browser | already on: the graphics chip with fixes is the default since 2026-12-05 (about 2.5 times the renders per second in the recordings, nothing cut off so far); Software drawing is the fallback the app switches to by itself after two failed starts (`DrawTrial`) |

## 5. What to read next time
After the owner installs the next build: `python3 -B -I tools/diag_digest.py` and the new away numbers (`awayCpuMs`, `awayNetKb`, `awayBusy`), the `storage engine-temp` line (what the 561 MB were), and whether `cache/gecko_temp` stays small. If a page-load number stays CPU bound, the next real lever is a script-weight rule per site (the Shields lists already cut the third-party part), not another pref.
