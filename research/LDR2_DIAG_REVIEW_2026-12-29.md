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
