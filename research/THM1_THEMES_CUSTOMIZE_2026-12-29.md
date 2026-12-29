# THM1: themes and a customize screen (plan, findings, results)
Started 2026-12-29. The owner's order stands word for word in TASKS.md (section THM1). First condition: no regression, nothing slower, nothing broken.
Branch claude/kestrel-themes-customize-t5h2w8, made from the released alpha175 (19626d91); every other branch is contained in it. No other session is at work (newest commit of any other branch: 2026-12-27).

## 0. How to resume
`export KESTREL_SYNC=off` before `tools/ckpt.sh`, so no other branch is merged into the release candidate. This container has no Android SDK (Google's and Mozilla's download hosts are closed to it): core tests run here, the app is built and tested on GitHub Actions (`app=lab`, `lab_suite=...`).

**A local test bench without the Android SDK** (works in this container): `research/thm1/harness/` is a small Gradle project that compiles `core` + `app` (the shared screens) on the JVM and runs the app's Robolectric tests, native pictures included. Copy it to `/home/user/work/harness`, get Robolectric's `android-all` jars from `https://maven-central.storage-download.googleapis.com/maven2/` (Maven Central itself answers 429; the 14 jar goes to `/home/user/work/dl/android-all-14.jar`), `apt-get install aapt rsync`, then `bash sync.sh; bash res.sh; gradle test --tests '*Name'`. Own test sources go to `extra/`. It does NOT compile `geckoapp` (BrowserActivity): GeckoView's host is closed here, so that part is compiled by GitHub Actions only.
Result on the unchanged alpha175 code: 595 tests, 1 failure that belongs to the bench only (`DownloadServiceWifiLockTest.diagnosticsSays...`: a native call Robolectric 4.14 lacks), green in the repo's own CI.

## 1. What draws what (code map, alpha175)
- `ui/Ui.kt` `Pal(ctx, isPrivate)`: every colour of the app's own screens. Built in BrowserActivity.onCreate (regular + private), and again by TabGrid for its cards. Private = violet.
- `ui/Chamfer.kt`: `ChamferDrawable.path` is the one place that turns a rectangle into the app's shape (cut corners); every button, card, sheet, field, tab card and preview uses it. `GlossDrawable` = the dock's glass.
- `ui/BottomDock.kt`: address row + 7 buttons; two 56 dp rows, one row from 760 dp. `ui/Neon.kt`: glows (10 Hz alpha steps), the 2 dp progress line with its halo, Home's flames. `ui/HomeView.kt`, `ui/PinsRow.kt`, `ui/TabGrid.kt`, `ui/Sheet.kt` (menu tiles), `ui/Panels.kt` (find bar, suggestions, lists), `ui/SettingsView.kt`, `ui/MiniNav.kt` (one-hand panel, own dark key colours), `ui/DownloadPopup.kt`, `ui/ErrorView.kt`.
- `BrowserActivity.buildUi`: root > column [content (weight 1; holds the ONE GeckoView, attached once, never removed), progress 2 dp, dock]; find bar, suggestions, download window, tab grid, sheet, full screen lie over it in root. The keyboard lifts the dock with translationY, the page is never resized for it.
- Colours a theme cannot reach today (hard coded): TabGrid background, ThumbView fill, MiniNav keys, page covers. Android's own parts (switches, dialogs, text cursor) come from `res/values/themes.xml`.

## 2. How other browsers do it (looked up 2026-12-29)
| Browser | Looks | What can be moved, added, removed |
| :- | :- | :- |
| Firefox for Android | light, dark, follow system | Settings > Customize: simple or expanded (two-row) toolbar, address bar top or bottom, tab bar on or off, one toolbar shortcut to choose (new tab, share, bookmark, translate, home, back) (support.mozilla.org/kb/toolbar-firefox-android) |
| Vivaldi Android | light, dark, accent from the page | address bar top or bottom, tab bar; menu: ready-made layouts plus "Custom layout": long press and drag to order, the first five become the quick row (help.vivaldi.com) |
| Samsung Internet | light, dark | Settings > Layout and menu > Customise menu: drag buttons between toolbar and menu; address bar top or bottom; tab bar and bookmark bar (samsung.com support) |
| Opera Android | several colour themes | long press a bottom button > Edit toolbar: the first icons can be replaced (blogs.opera.com, 2024-05) |
| Brave Android | light, dark | Customize menu: show, hide and order entries; Settings > Appearance: toolbar shortcut, address bar at the bottom (brave.com/whats-new) |
| Chrome Android | light, dark | address bar top or bottom; tablets: everything in one top row (blog.google) |
| Edge Android | light, dark | order and choice of the entries in the bottom menu |
| Android's own guidance | | touch targets 48 dp (never under 44 here), a navigation rail at the side for medium and wide windows |
What repeats everywhere: address at top OR bottom; a list with drag handles and add / remove; a small set of ready-made looks rather than free colours; a reset; the menu button and Settings can never be lost. Taken over as ideas only: no name, logo, icon set or exact look of another browser.

## 3. Design
### 3.1 Five looks (today's plus four)
| id | Name | Colours | Shape | Where things are | Size |
| :- | :- | :- | :- | :- | :- |
| kestrel | Kestrel (default, exactly alpha175) | glossy black, neon cyan, glow | cut corners | address over the buttons, both at the bottom | 56 dp rows |
| daylight | Daylight | light, white bars, deep blue | rounded | everything in ONE row at the top, like on a computer | 56 dp |
| graphite | Graphite | neutral dark grey, silver accent, flat | full pills | everything in ONE slim row at the bottom: most room for the page | 48 dp |
| ember | Ember | warm brown-black, amber | nearly square | address at the top, big buttons WITH their names at the bottom | 64 dp |
| tide | Tide | deep sea blue, mint | leaf (two round corners) | address at the top, buttons in a strip down the left side | 56 dp |
- A look changes colours, shape, size and places, never what a button does. Every look starts with the same seven buttons and the same address-bar items as today.
- The glow, the gloss and Home's flames belong to Kestrel only. In the other four nothing pulses, so they draw FEWER frames than today, never more. No picture files, no fonts, no library, no animation.
- Private tabs stay violet on near-black in every look (they must never be mistaken for normal tabs); only shape and places follow the look.
- The one-row looks fall back to two rows by themselves when the address would get less than 220 dp (split screen, or many added buttons), and the address widens over the whole row while it is typed in.
### 3.2 Customize (kept per look: each look remembers its own changes)
- Bars: address bar top / bottom; buttons bottom / top / left / right; one row or two; size small / normal / large; names under the buttons; the order of the buttons by dragging; take buttons off, add others (Reload, Shields, Bookmarks, Add bookmark, History, Share, Find in page, New private tab, Desktop site, Downloads, Settings); Shields and Reload inside the address bar on / off.
- Menu: order by dragging, show / hide each entry.
- Home: logo and name, pinned sites, the blocked-ads line, background flames (Kestrel only) on / off.
- Locks: the Menu button is always on a bar; Settings is always in the menu and cannot be hidden; Back, Forward, Home, Tabs, Reload and Shields come up in the menu by themselves when they are on no bar; "Update available" and "Download video" keep showing at the top of the menu; at most 10 buttons. One tap resets a look (with Undo); one tap puts everything back to the first look.
- The editor sits in the PAGE area with the real bars around it: every change shows at once on the real bars (they do not react to touches meanwhile). No second copy of the bars is built.
### 3.3 How it is built
- `core/look/`: `Look.kt` (themes as plain numbers, `Feature`, `Layout`, bar maths) and `LookCodec.kt` (text form; anything damaged, unknown, doubled or missing is repaired or falls back to the theme's own layout). No Android in it: unit tested, contrast (WCAG AA) and touch sizes included.
- `ui/Looks.kt`: the look in force (UI thread, two field reads); `Pal` takes its regular colours from it, `ChamferDrawable.path` its shape. The default look takes the same code path and resources as alpha175.
- `ui/Bars.kt`: puts dock, progress line and button strip around the page; GeckoView is never detached or re-parented (only bars are moved around it; the side strip is a margin of the column).
- `ui/LookScreen.kt`: the picker and the editor. Built when opened, gone when closed.
- `res/values/themes.xml`: one small style per look for Android's own parts (switches, dialogs, cursor), applied with `setTheme` only when the look is not the default.
- Saved in the app's own preferences: `look_theme`, `look_l_<id>`; also in Backup and restore (checked like everything else in a backup file).
### 3.4 What must be proven before release
Default look pixel for pixel alpha175; every feature in every look; customized layouts; turning, split widths; restart, update over alpha175 with data; start time, page load, tab switch, scrolling, memory, processor time, battery (frames while idle), app size against alpha175; the whole test set; a fresh review.

## Lab run 52467853457 (d6d201ed, after the review fixes), 2026-12-29 06:52-07:05Z
- `cust` 32/32, `feat-daylight` 51/51, `feat-tide` 51/51, `update` 12/12. The update part: page, menu, settings, tabs, home, shields, sideways = the SAME PIXELS as alpha175; screens stand still after the same time (menu 0.3 s, settings 0.3, tabs 0.3-0.4, home 0.3-0.4, shields 0.3-0.4 in both builds). The late Settings/Shields pictures of run 52461532112 were the lab's: first opening of a screen after an install, pictured too early.
- "KEEP IT THIS WAY" dialog in the lab: a start that is force-stopped while Home is in front counts as one that never settled (rule older than THM1, code unchanged: BrowserActivity drawTrialSteady / onStop); a person leaving the app ends in onStop and clears it.

## Whole test set, all looks, first comparison with alpha175 (2026-12-29)
- Test set on GitHub (run 52467873490, d6d201ed): test-jvm and test-js green. (Run 52460874665 had one chance failure, StreamEnginePairsTest seed 27, in code THM1 does not touch.)
- Lab: kestrel, daylight, graphite, ember, tide, left, right, apart 51/51; all 48/48 (runs 52467853457, 52468108653, 52470019207). `top` 49/51: the same lab fault as in kestrel/graphite/apart before (the first node named like the tab was the page behind the list); being run again.
- REG run 52468089103 (4 rounds; old = alpha175, new = this code with the first look, newq = Tide with everything moved), medians:
  start cold 1978 / 1996 / 1686 ms, warm 2036 / 2006 / 1634 ms; engine ready cold 1905 / 1870 / 1560; page loaded cold 3366 / 3366 / 3161; longest stop at start 1394 / 1380 / 1001 ms; page's 300 requests 160 / 161 / 158 s; rows drawn 1256 / 1247 / 1223 ms;
  processor per load, browser 1560 / 1550 / 1429 ms; memory 575 / 574 / 601 MB; tab switch live 54.5 / 64 / 55.5 ms (n = 36, spreads overlap), revive 176 / 181 / 150 ms. Two numbers to look at again with more rounds: the live tab switch of the first look and the memory of Tide.
- `feat-top` 51/51 (run 52471998500). Release build over alpha175 by finger (run 52471946070) 20/21, the one failure = tab count / breathing glow in the pixel comparison (lab).
- COST (run 52468108653, per 30 s; alpha175 | first look | the four new ones): page at rest processor 1.4 s | 1.4 s | 0.16-0.23 s, frames 302 | 303 | 0; Home at rest 2.3 s | 2.35 s | 0.10-0.15 s; 12 swipes 5.4 s | 5.7 s | 4.5-5.5 s; memory 389-427 | 420-423 | 412-428 MB. One of two starts of the first look had no breathing glow (0 frames): looked into by lab part `glow`.
- REG again (runs 52472467385 look4, 52472546819 look5): memory, tab switch, page load the same (within 1.3 standard errors); start of the FIRST look in the debug build 1830 -> 1865 ms median cold, 1734 -> 1832 warm, means +88 and +61 ms (2.2 and 1.4 standard errors): measured exactly by lab parts `starts` and `starts-speed` (release builds, 66 starts each).
- GLOW (run 52475396354): the first look's glow stands still after 3 of 16 starts in alpha175 AND in this code (Neon.status says "pulsing", its steps go on, but the window draws no frame). Older than THM1, seen on the emulator only; not changed here (owner's rule: report, don't build).
- STARTS, the two RELEASE builds, 64 / 66 starts each, alternating (run 52477925152, part `starts`), alpha175 -> this code with the first look: first picture 1408 -> 1390 ms (-18, 1.6 standard errors), page there after it 1012 -> 1006 ms, processor of the app 4.28 -> 4.06 s: NOT slower. The +2-5 % of the debug builds in REG (three runs, never above 2.2 standard errors) is not there in what is shipped. (The one "crash" in that log is the emulator image's own launcher.)
- RELEASE part again: buttons and address bar of the release build = the same pixels as alpha175's release build (compared picture by picture: rows of the buttons and the inside of the address field: no difference); only the breathing glow stands at another moment.
- REG, all three runs together (n = 36 to 117 per number), alpha175 / first look / Tide with everything moved: memory 579 / 582 / 588 MB; tab switch live 56 / 57 / 52 ms, revive 173 / 155 / 147 ms; pages the same; starts of the debug build 1882 / 1964 / 1594 ms cold.

## What goes into the release (decisions)
- Five themes, all kept: none cost speed. Four draw no frame at rest (no glow), so they use LESS processor than the first look.
- Left out on purpose: a blur or see-through bar, animated backgrounds, theme-coloured pages, a free colour picker (contrast can't be promised), hiding Menu and Settings (nothing essential may become unreachable).
- Not changed, noticed: the first look's glow sometimes stands still after a start (also alpha175); Android's launch window stays black in every look.
- STARTS-SPEED, the same two release builds compiled by Android first (64 / 66 starts, a slower runner): first picture median 2320 -> 2401, mean 2359 -> 2405 ms (1.3 standard errors; by round +231, +3, +54, +80, -31, -47: the first round alone makes it), page there after it the same, processor the same. No slowdown that can be told from chance; both parts together: -18 and +45 ms. (Its one crash line is alpha175's block, a process Android ended while it was starting: am force-stop.)
