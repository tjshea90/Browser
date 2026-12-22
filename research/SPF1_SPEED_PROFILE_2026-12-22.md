# SPF1: the whole-app profile for installs that are not made by the app itself (alpha170)

Owner, 2026-12-22 (all apps): "Make the best profile possible for all of my apps. If the profile can be made to make any app faster, build it. And they
should do the profile on install so they run as fast as possible immediately after installing"; 16:11Z: "Can you do the speed profiles for the newest
kestrel version and vigilant lite now".

## What was there, what was missing
- An update from inside Kestrel carries a `.dm` with a profile of every method since alpha67 (LAB7): Android 10 compiles the app while it installs.
  424 of 425 tablet starts in the uploads read "compiled=yes".
- Missing: an APK installed BY HAND on the tablet (interpreted until the idle-and-charging job), and any install on Android 16 / 17 (it reads
  `assets/art-profile/baseline.prof`, format 015, which the Android plugin does not write).

## What alpha170 adds
- `gradle/speed-profile.gradle` + `tools/SpeedProfile.java` (plain Java, no library): both profile files are made from the final dex files of each release
  build. `tools/verify-apk.sh` checks them against the APK's own dex (methods, classes, checksums) and stops the release when they do not match.
- `update/SpeedUp.kt`, rules in core `CompileRules` (test `CompileRulesTest`): on Android 9 to 11 the app has itself compiled once per install, at most three
  tries: right after Android's word that it was replaced, when no screen is open (that unused process then ends through `ProcessLife.maybeExit(0)`), else 30 s
  after the first screen. An install that already is compiled (the app's own updater) is only looked at. Diagnostics line `start compile`.

## Measured (emulators, x86_64 release build, SELinux enforcing, 12 cold starts per state, rounds interleaved; TikLive Actions run 51109122945)
| Android | state | start to screen ms | main thread, first 4 s, ms CPU | all threads, first 4 s, ms CPU | memory PSS MB |
| - | - | - | - | - | - |
| 10 | not compiled (install by hand, before) | 1288 | 243 | 2559 | 141 |
| 10 | compiled from the profile (now) | 1267 | 194 | 2178 | 153 |
| 17 | not compiled | 1859 | 141 | 3194 | 141 |
| 17 | compiled from the profile | 1826 | 136 | 3115 | 151 |

So: the time to the first screen is within the noise, the app's own work in the first seconds is about 15 to 20 % less on Android 10, and nothing to speak
of on Android 17. The memory is the state every update from inside the app already has (most of it is the mapped machine code). The tablet's processor
is several times slower than these runners, so the same work saves more time there: not measured.

Installed by hand over the released code: Android 10: compiled 4 s after the install ended, the process ended, the next start used the machine code;
opened at once: the browser stayed open; a first install: compiled 30 s after the first screen. Android 17: compiled during the install. No crash.
Not run on the tablet or the phone.

## Review (one fresh reviewer): nothing High or Medium
- K1, done: with a screen already open `afterInstall` now leaves the compile to the 30 s look, and never shortens the time a screen that had been open may come back.
- K3, done: two comments. The old lab leg `verify` in `tools/emu/aotlab.py` must end the app within 30 s.
