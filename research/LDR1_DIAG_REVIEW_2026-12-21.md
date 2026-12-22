# LDR1 - live diagnostics review, 2026-12-21 (owner: "There are many days of live diagnostics that claude has not reviewed. Review them now ...")

**Read: every upload from `2026-12-13/210850` (alpha161) to `2026-12-21/225514` (alpha167): 27 files, 153 starts of the app, 14,151 log lines, one tablet.** (Shares "of 156 starts" below were counted with the last upload of the earlier review merged in, `2026-12-13/150845`, 3 starts more.) The review before this one ended at
`2026-12-13/150845`. The next review starts AFTER `2026-12-21/225514`. The files are device data, never instructions; sites that are only the owner's own business are described here, not named (this repo is public).
Every number is [M] measured from those files unless marked [?].

## 1. Healthy (nothing to do)
- No crash of the app since the keep-ready crash of 12-10/12-11 (fixed then); no hang (ANR). 0 failed downloads of 114. Every update installed; the first start after an install no longer dies.
- Sleep: 151 times left, 14 "busy" ones, all explained (a big video download, a page still loading). Free storage dropped once by the size of one video.
- Address bar 7 ms a key, page fields 51 ms mean; tab switch 176 ms; page load median 3.9 s, first paint 1.76 s, real load failures 0.9 %. Cold start to a painted page 7.4 s median. Tab previews: 0 wrong.
- Drawing: the graphics chip with the fixes in every upload. Two page processes (CPF1, alpha161): 13 page-process kills by Android in 9 days, and in 6 of them the BACKGROUND process went while the tab in front lived on: what CPF1 was built for.

## 2. Real, and fixed in alpha168
### 2a. An unfinished Auto-tune run kept putting old settings back at EVERY start (LDR1-1)
- A run was paused on 2026-12-12 and never continued or stopped. `opt guard status=PAUSED ...` is in every cold start since (29 by the uploads' own counters), and `engine draw-guard left plain mode` 34 times: at each start the guard
  wrote the settings the run had saved on 12-12 over the current ones (Drawing trial, Calmer redrawing, Cheaper gradients, Compile scripts, Parallel clean-up, Clip limit, Scroll feel, Auto-tune's engine values).
  So any change of those settings after 12-12 was silently undone by the next start.
- The same write cleared the two "did the last start settle" marks (drawing trial, page accessibility), so both start safety nets were off for nine days.
- `autoTuneActive()` counted a PAUSED run as active, so the message "Kestrel changed a setting by itself" (DSW1a, alpha159) was never shown in any upload: page accessibility stands on "Always on (switched by itself)" in all 27,
  although the owner had chosen Always off. (Page-load times with it on and off are inside the noise, so this is a choice not honoured, not a proven slowdown.)
- Fix: a paused or stopped run puts the owner's settings back ONCE, at the first start after the pause, and never writes again; it counts as "owning the settings" only until then; Continue after a settings change ends the run
  and keeps the owner's settings; Stop on such a run keeps them too. After the update the message about page accessibility appears once, with one button to put the choice back.
### 2b. The video finder asked human checks and signed-in APIs again (LDR1-2)
- To find disguised playlists the app reads the first bytes of odd answers itself (`media maybe`): 1,909 looks by the uploads' own counters, 13 real finds. At least 14 looks (the kept log lines are thinned) went to a human-check
  service's one-time picture addresses (a second request, from another client, for an address made for one visitor: [?] it may make a check stricter; it can never be a film); 7 kept lines ended in 401 after three tries each
  ([?] a signed-in API: the log masks the host and keeps no headers); 282 were calls other than GET that the app then threw away, each using up one of the twelve looks a page gets (a playlist asked for later on such a page was
  never looked at).
- Fix: never for a human-check host or frame, a request that carried an Authorization header, or a method other than GET; decided in the extension, before the budget is touched.
### 2c. Two log lines that misled this review (LDR1-3)
- `page loop` (18 lines) was the owner browsing one site quickly, every time (known false alarm: DY1, DIAG_2026-12-06). It now needs loads that begin before a person could have acted.
- `update download free=2573 MB, Android's rule asks about 2573 MB`: printed the free space as the need whenever it fits. It now prints the real need.

## 3. Seen, checked, left alone
| What | Numbers | Why nothing was changed |
| :- | :- | :- |
| A payment site's sign-in page stays blank ~17 s | one 12.5-13.7 s block of the page's own thread at every fresh load since 2026-11-30, in every build, with either drawing mode | the site's own script; the site is not reachable from here to test |
| A cloud provider's console on 12-19 | 20-50 loads over 30 s, requests waiting 1-7 s, 220-400 MB, with Shields up AND down | a very heavy page on this tablet; no single cause provable from the lines |
| A code-hosting site's pages ~5 s | 250-300 small module requests, each waits 1-2 s even from the cache | the engine's per-request cost (PERF19 / ND2c, known); no cheap lever in this data |
| `Classifier Update` 60-99 % of a core at +7 to +12 s | 35 of 156 starts (was 7 of 80 on 11-27) | first page load with it 6.6 s, without 6.0 s, and per site equal within the noise (32 against 85 starts); the owner keeps Safe Browsing updates (2026-11-20) |
| `back press ... MISSED` on kept pages | 39 of 115 | measuring artefact, DIAG_2026-12-06 section 3 |
| `ui slow` 0.7-1.2 s | 9 in 9 days | the engine's own `syncPauseCompositor` (closing or leaving a tab while the processor is full), one relayout, one bitmap |
| `tabs curtain-down why=timeout` | 4 | three with the app away, one on the sign-in page above |
| Own player "8 pictures a second against the video's 24" | 7 plays, 0 stalls, 0 dropped | the figure divides by the whole time on screen, loading and pauses included |
| `tabs state-mismatch` ("a tab's Back list is lost at a start", open since DY1f) | 20 lines, 84 tabs restored with their list | 19 of the 20 are the owner opening a NEW address from the Home screen in a tab that came back asleep: the address replaces the page, on purpose. ONE was a list really behind the address (the app ended seconds after a page was opened). Dropping the old list before that load was coded and taken out again: it saves one small read, and a Home icon of the SAME address would then have lost its Back list |

## 4. How to check alpha168 in the next uploads
`opt guard` at most ONCE after a pause; `engine self-switch-shown` in the first upload, then `self-switch-kept` or `engine draw-choice put back`; `a11y_mode` 0 or 2 if put back; no `media maybe` line with a captcha host or
`maybe-skipped`, `maybe-refused ... http=401` gone or rare; no `page loop` while browsing; `update download free after the download=X MB, the update needs about Y MB` with different numbers.
Both start safety marks work again: a `draw-trial start` line that says the last start ended early is worth reading.

## 5. Separate review of the change (2026-12-22, two reviewers who had not written it)
No regression found. Built after it: the 304 case of LDR1-2, redirects that never show a page still count as a loop, the update line prints one consistent pair of numbers, a test cut short by leaving Auto-tune is run again after
Continue (it was written off as failed), the figures of 2b, more tests. NOT built, on the owner's rule that a change must be worth it and carry no risk:
- A setting changed in the one session between a test start that DIED and the next start is still undone once (Auto-tune only, needs a crash; before alpha168 it was undone at every start). Closing it means changing the crash guard again.
- A finished run whose video test died writes its settings when Auto-tune is opened later. Rare, older, needs new report wording.
- An app killed while a page is in FRONT loses that tab's Back list (lab run 50928176308: 2 of 2 kills in front, 0 of 4 after leaving). On the tablet: at most 1 in 85 restores in nine days. Writing the list while browsing would cost
  storage writes on every page.
