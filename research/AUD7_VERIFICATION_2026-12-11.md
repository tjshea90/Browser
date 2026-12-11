# AUD7 - verification of two outside audits of alpha149 (2026-12-11)

Reports (other models' claims, NOT facts): `research/EXTERNAL_AUDIT_alpha149_2026-12-11.md` (P1-1..P3-3),
`research/EXTERNAL_AUDIT_muse_fresh_2026-12-11.md` (N1-N14). Code read at `124fe25c` (alpha149 + checkpoint), branch `claude/audit-alpha149-fixes`.
Rule: build only what the code proves and cannot make anything worse; tablet A/B items are DEFERRED.

## Resume here
Status column: TODO / AGREE-DONE / AGREE-DEFERRED / PARTLY / DISAGREE. Work top to bottom; ckpt after each row.

| ID | Verdict | Status | Note |
| --- | --- | --- | --- |
| P1-1 | AGREE | DONE (BrowserActivity/ShieldsBridge.detach/LiveDiag.letGo; LiveDiagTest.aClosedScreenIsLetGoButANewerScreensSuppliersStay) | orientation delegate, ShieldsBridge message delegate and LiveDiag suppliers keep a destroyed BrowserActivity reachable while the process lives on (2 min exit window, KeepReady up to 1 h). configChanges covers turns, so it is the system-destroy case. Fix: let go in onDestroy, only if still ours (identity checks). |
| P1-2 | PARTLY | DONE (background.js; 2 new background.test.js tests fail on the old code) | guardAnswer returns the old cfgFlags while the main_frame askCfg is in flight (race real but narrow). Deleting cfgFlags (their fix) would also blank the synchronous readers (sub_frame tap gate, stand-ins) for that window, so instead guardAnswer waits for the in-flight answer. procCache: per-site switch + reload and a new list generation leave old procedural rules up to 60 s: delete on main_frame, clear on generation change. |
| P2-1 | AGREE | DONE (NativePlayerActivity onPause/onResume) | ticker re-posts itself at 1 s / 250 ms after onPause until onDestroy. Fix: removeCallbacks(ticker) in onPause, re-post in onResume when a player exists. controlsTick is one-shot: left alone. |
| P2-2 | AGREE (smaller fix) | DONE (DownloadController kestrel-probe lane) | fetchTextFinal/fetchBytes do 15 s + 20 s network I/O on the one shared kestrel-io thread. Fix: own single-thread lane, same priority (keeps probes one at a time on the hotspot: no new concurrency, only no head-of-line blocking of disk work). |
| P2-3 | AGREE | DONE (FilterUpdater.compile helper) | builder (pending NetRules, cosmetic HashMaps) stays live until ScriptletSummary at the end, beside fs + active + data + the round-trip set. Fix: compile in a helper that returns the set and the summary. The OOM point: the outer catch already turns OOM into Failed (keeps the current lists), so that part is cosmetic; build() is moved inside the OOM catch anyway. |
| P2-4 | PARTLY | DONE (background.js; background.test.js) | Reuse one TextDecoder; keep at most JSON_SCAN_MAX bytes (only that much is ever searched) while still counting to JSON_MAX for the over-rule. REJECTED: narrowing JSON_WORDS (would lose video discovery; no data). |
| P2-5 | AGREE (cost) | DEFERRED | The full-tree chromeIn walk every 900 ms is real, but backing off lets page controls that are re-made late show for seconds (owner: no function loss for efficiency). Needs the tablet's `pc` (report cost) numbers first. |
| P2-6 | AGREE | DONE (decoclips.js soon()) | scroll/visibility call soon() with no clips at all: one timer + empty tick per scroll event on every page and frame. Fix: soon() only when a clip is active or parked (tick is a no-op otherwise). |
| P2-7 | DISAGREE | - | Android 10 mounts /proc with hidepid: other apps' (and Gecko's isolated) processes are not even listed (CLAUDE.md: the page process is invisible to our /proc readings), so there are no hundreds of failing opens. short() runs only in busy-moment lines. |
| P3-1 | PARTLY | NO CHANGE | The second enforceLiveLimit only happens on a revive (a new session), costs one getMemoryInfo + one meminfo read (~1 ms) next to a page restore of hundreds of ms; removing either call changes when the limit is checked. Not worth the risk. |
| P3-2 | DISAGREE | - | Android builds the codec list once per process (static cache); by onVideoDecoderInitialized the player has already enumerated it, so this is an array copy, not Binder IPC. |
| P3-3 | AGREE (tiny) | DONE (ScrollClocks: stops after 3 unreadable, nothing read) | up to 80 x 4 failing sysfs opens a run where cpufreq is unreadable. Fix: stop after 3 unreadable reads. |
| N1 | PARTLY | DEFERRED | pageIsPrivate is conservative (any private tab on the host = drop), so mixed same-host tabs only lose data; the real gap is a late message after the private tab closed or moved on. A tab+incognito field in every message kind is a protocol change across 40 handlers that needs per-kind canary tests and a compile environment; this session has no Android SDK (cannot compile Kotlin locally). Recorded for a dedicated task. |
| N2 | DEFERRED | - | PERF19 profile + private canary first is an owner decision; skipping toLowerCase on lowercase URLs saves nothing measurable (the engine scans the string either way). |
| N3 | DEFERRED | - | INFERRED race; needs StartTimeline numbers from the tablet. |
| N4 | DEFERRED | - | Lazy views: needs a measured activityCreated->frame cost first (skip if < 50 ms, the report's own rule). |
| N5 | AGREE | DONE (verify catch + installRunning) | An exception in the verify thread (sha256 read) escapes the try/finally: the thread dies (uncaught = app crash) and the phase stays DOWNLOADING. Fix: catch -> fail("Tap Try again"). install(): two calls run two threads and the second abandons the first's session mid-write. Fix: one install thread at a time (a flag held only while the thread runs, so a later retry is never blocked). |
| N6 | AGREE | DONE (a, b, c: ID_INSTALLED 4714) | (a) proceed() finishes even when startActivity failed: fixed, the screen stays with its button. (b) the 1 s tick runs while the screen is away: stopped in onStop, restarted in onStart. (c) UpdateNotifier.ID_INSTALLED and KeepReadyService use the same id 4713: installed notice gets its own id. |
| N7 | DEFERRED | - | RAM caps A/B, owner chose liberal RAM; one-knob A/B judged by kill counters, not a blind cut. |
| N8 | DEFERRED | - | Parse cost unmeasured; moving scripts to document_idle risks missing first events. |
| N9 | PARTLY | DONE (part: closed tab / background app); private probing left to owner | lookNow/verifyNow fire from anonymous timers and only check loading/new tab. Fix: also skip when the tab has no live session (closed or asleep) or the app is not on screen. Private-tab probing as a whole: owner decision (video discovery in private tabs vs. no app-made request), not changed. |
| N10 | DEFERRED | - | Keeping the APK until the result is the low-storage trade the owner made (alpha143 path); the .dm read is from the app's own folder. |
| N11 | DEFERRED | - | Per-run cancel token touches compile/swap ordering; needs tests that this session cannot compile. |
| N12 | DEFERRED | - | Fingerprint back-off before fetch: design change, not a bug fix. |
| N13 | AGREE | DONE (regex) | check-gecko-prefs.sh misses triInt / setStringPref / setIntPref names (6 prefs). Fix: extend the regex. |
| N14 | PARTLY | DONE (part: two Health.log lines) | writeConfig's asset catch and a11yEngineStarting's catch swallow silently: add a Health.log line. DrawTrial lab-only paths, prune race (unproven), MiniNav drag-only allocations, BRIEF wording: no change. |
| X1/X7/X9/X10/Y2/Y3 | prior verdicts stand | - | Re-listed from earlier audits; AUD6 verdicts (research/AUD6_VERIFICATION_2026-12-11.md rows M-X1, M-X7, M-Y7/X9, M-Y5/X10, M-Z2/Y2, M-Y3) still hold at alpha149; nothing new in the code. |

## Found along the way (not in either report, NOT changed)
- Notification number 4712 is used by both UpdateNotifier.ID and download Notifier.ID_TIME_LIMIT (same kind of clash as N6c). Left for the owner to decide; logged in TASKS.

## Ship
- All agreed fixes are in branch claude/audit-alpha149-fixes. Kotlin could not be compiled in this session (no Android SDK reachable); CI test-jvm/test-js/build-gecko are the gate.
