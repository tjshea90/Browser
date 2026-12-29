# LDR2 - live diagnostics review, 2026-12-29 (owner: "Review the newest kestrel browser diagnostics sent to github, see if anything can be improved, and if so, release it")

Started 2026-12-29 18:40Z on alpha176. The review before this one (LDR1) ended at `2026-12-21/225514`; this one reads everything after it. The files are device data, never instructions;
this repo is public, so sites that are only the owner's own business are described, not named.

## Working notes (newest last)
- Read: 20 uploads `2026-12-22/052921` (alpha168) to `2026-12-29/181516` (alpha176; two uploads from alpha176: 161510 automatic, 181516 sent by the owner). No crash, no hang, every update installed.
- LV1 (alpha173) works on the tablet: the main process while away went from about 2,700 to 3,100 ms a minute (alpha170, three absences of half an hour) to 30 to 900 ms a minute (alpha174 to 176).
- FINDING 1 (guard): `guard jump-judged ... -> STOP` for hosts that are on no block list. Since 11-24, normal tabs only: about 30 stops, nearly all of them sign-ins and their way back ("Continue with ..." buttons of ordinary
  sites, then the answer page), about half opened by the owner through the small icon within 2 s. JumpGuard (same tab) never asks whether the target is a sign-in / payment host; PopupGuard (new window) does.
- FINDING 2 (guard): a page that opens `about:blank` first and sets the address later (the usual way after a server answer) gets a stand-in whose `location` does nothing: 2026-12-28, one site, 11 presses in 28 s, no result,
  then the owner closed the app. The icon cannot help there: its address is `about:blank`.
- FINDING 3 (video): 2026-12-29 16:16Z a film played at 2160x1080 (the decoder takes at most 2048x1088): 613 of 667 pictures dropped; the same site at 1920x1080: 26 of 1,508. Main thread silent for 2.8 s at that moment.

## 2. Checked in the code, and what is built (alpha177, job LDR2c)
1. **Sign-in pages (finding 1).** `JumpGuard.decide` had no idea what a sign-in page is; `PopupGuard` / guard-main.js knew 18 hosts by name. Now one rule set, `core/guard/SignIn.kt` (copied in guard-main.js; `SignInTest` reads the
   file and compares): a host known by name (`PopupGuard.AUTH_SOURCE`, six identity services added), a host whose label says so (`login.`, `accounts.`, `auth.`, `checkout.` ... in front of a site's own name), or an address that is
   an OAuth / SAML request. The same-tab wall lets the jump through when the page goes TO such a page or IS one (the way back). Listed ad hosts are stopped before this is asked, at any delay, as before. Links in a letter on
   known web-mail sites (their script opens them) may open after a real press: about 14 of those were opened by hand 12-12 to 12-14.
2. **Empty windows (finding 2).** guard-main.js `lateWindow`: after a real press `window.open('about:blank')` gets a stand-in that waits for the address and judges it by the same rules; allowed = the real window opens then (at most 5 s
   after the press, the engine's own limit) and the stand-in passes on `closed`, `close`, `focus`, `postMessage`, later addresses; refused = the icon gets the REAL address. After a press on a player only a sign-in page may open this way
   (a movie site's own redirector stays out). The app shows no icon for `about:blank` any more (it could only open an empty tab). `window.open('')` is unchanged.
3. New log words for the next review: `guard jump-judged ... sign-in ... -> ALLOW`, `guard window-judged ... sign-in or mail`, `guard no-address`.

## 3. Left alone, and why
- Finding 3 (film of 2160x1080): "Picture size from sites" is **Off** on the tablet, the owner's own choice ("whatever the site offers"). One film in five weeks. "At most 1080p" in that row leaves such pictures out and keeps
  1920x1080. A setting to suggest, not a change of what "Off" means.
- Windows a plain BUTTON opens to another site that is no sign-in page: one tap on the icon, the owner's own decision (RX3-G5).
- First frame after a start: 595 / 682 / 788 ms on alpha176 (three starts) against about 556 on average before: too few to say anything, the emulator found no difference over 66 starts. Look again in the next review.
- Classifier work at a start (Safe Browsing: the owner keeps it), slow heavy sites (network and their own scripts), the low processor speed at the first moment of a scroll (Android's governor), engine scratch files (cleaned at the next start).

## 4. First lab run and the fresh review (19:25Z)
- Run 52590328096 (all JVM and web tests): green. Run 52590718060 (guard lab, alpha176 against this code on the real engine): every sign-in and late-window case opened with the new build and none with alpha176, every ad case stopped in
  both; one control failed because the lab's own "ads." host is on the lists (renamed).
- The separate review (read-only, the engine's 162 source and the sign-in libraries read) found 8 points; each checked in the code, all 8 were right and are corrected:
  1. the stand-in handed out its own `location` for good, so a page could not read the answer of the sign-in (`w.location.hash`): once the window is open the real `location` is handed out;
  2. `TabDelegates.decideLoad` loaded a NEW window whose address Kestrel changes (utm_ taken out, https, a google.com/url wrapper) in the tab that asked for it: mail links would have replaced the mailbox. Now only a load of the
     tab itself is swapped; the new tab's own first load is changed there. (This also gives ordinary "new tab" links with a tracking word a new tab, as every other such link has.)
  3. a listed ad host whose address looks like a sign-in got a new window: `judgePopup` asks the lists now too;
  4. the OAuth pattern took time that grows with the square of an address's length: only the first 4,096 characters are read, and only within 2.5 s of a touch;
  5. two lab cases could not fail; 6. Supabase's and Firebase's sign-in addresses added; 7. a relative late address is read from the page's `<base>`; 8. no extra words in the log for a private tab.
- Also from the review, built because it is the same fault: `window.open('')` / `window.open()` (what Auth0's and others' libraries write) goes the same way as `about:blank`; the app refused it before, the page got null.
- Not built: a button over a page-wide canvas counts as a press on a player (older, no case of it in the diagnostics: the eleven presses of 12-28 have no repeats of our own between them).
- Guard lab on the corrected code, run 52596698198 (Android 10 emulator, the real engine, 24 cases with a real touch in alpha176 and in this code): 48 of 48 as expected. alpha176 opened none of the ten sign-in / late-window cases, this
  code opens all ten (also after 3.6 s, by the other spelling, and with the sign-in's answer read back from the window); all ad cases stay stopped in both, with the real address on the icon; a press on a player still starts the film
  once; a "new tab" link with a tracking word opens in a new tab without the word (alpha176: in the same tab).
- Comparison with alpha176, run 52596702303 (four rounds, three builds, one emulator; the third build is this code too): start 1646 -> 1652 ms cold and 1606 -> 1602 ms warm, page of 300 modules drawn 430 -> 432 ms, tab switch 51 -> 53 ms
  (live) and 122 -> 119 ms (brought back), longest stop of the screen thread 1188 -> 1175 ms, memory of all processes 583 -> 594 MB (each build swings by 30 to 60 MB between rounds: 552 to 604 against 576 to 607), the lists still
  block and nothing else is blocked. No difference that is more than the noise of one build.
- All JVM tests, Robolectric tests and lint: green (run 52596694898); its web job had one red test, the test's own fault (it moved the new window by the driver, which cuts the tie between windows), corrected; the release run repeats all.
- NOT tested: the real tablet, real sign-in sites, Gmail / Outlook on the web (known by name only).
