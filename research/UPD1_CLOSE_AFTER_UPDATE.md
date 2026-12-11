# UPD1 - "Why does the app always close the first time i open it after an update" (owner, 2026-12-11)

Same fault as ND4 / DG1 (`research/DG1_FIRST_RUN_AFTER_INSTALL.md`). alpha114's cure (the app steps out of the way of Android's installer dialog) did NOT end it.

## What the tablet says (Kestrel-Private diag/, 71 uploads, `python3 -B -I tools/diag_digest.py` > FIRST START AFTER AN INSTALL)
- 22 first starts after an install (alpha107 to alpha146) ended by themselves, with no crash note and no engine report, 12 to 41 s after the install (median 23). The start after that one always lived.
- Every one of the newest (alpha133 to alpha146) started 7 to 13 s after the install time, ran 2 to 10 s, and at its start this app's own install session was still there: `inst{... active=false committed=true progress=90%}`.
- Android's progress of a committed session: 80 % = the file is written and Android waits for the person's Install tap (a session that was never answered sits there for days: alpha114's upload shows one beside an ordinary run); 90 % = the package manager has the install; then the session ends. So all of these starts happened while Android was still installing the very build that was running.
- `life install-result status=0` (success) was never seen in any upload: the success arrives in a process that is started only for it and ends before its note is written. Not evidence that it is missing.

## Why the app closes (Android's own rule; from the Android 10 sources, not seen in a tablet log - the app cannot read the system log)
1. The package manager replaces the app (new path, new version, `lastUpdateTime` set) and stops the running copy (that was the stop alpha114 dealt with).
2. It then compiles the app (`executePostCommitSteps`). Since alpha67 the whole app is compiled at install (LAB7, the owner: "make the install and updates take even longer, but the browser run faster"): about 10 to 20 s on the tablet. The launcher already shows the new build and can start it.
3. When it is done it announces the update: `ACTION_PACKAGE_REMOVED` with `EXTRA_REPLACING`, then ADDED, REPLACED, MY_PACKAGE_REPLACED, then the session's result. The activity manager answers the first one by force-stopping every process of the package (`forceStopPackageLocked`, "pkg removed") unless `EXTRA_DONT_KILL_APP` is set, which a normal app cannot ask for on a full install.
4. So the copy the person opened in step 2 is stopped in step 3: on the tablet 7 to 13 s after the install time the person opens it, 12 to 41 s after the install it is gone. A force stop leaves no crash note, so it looked like a crash.

Nothing an app does can stop step 3. On Android 10 an app also cannot reopen itself afterwards: a screen started from the background (a receiver, an alarm) is refused unless the app may draw over other apps, which Kestrel does not ask for.

## What alpha148 does
- `core InstallWait`: a start is "inside the install" when one of this app's own sessions is committed at 85 % or more AND this build was installed less than 5 minutes ago (a session left behind can never hold the app). `InstallWaitTest` pins it with the tablet's own numbers.
- `UpdateWait.needed` is the first thing `BrowserActivity.onCreate` asks. An ordinary start pays one file date (the APK file of a build older than a day = no install in progress) and no system call. Inside the install: nothing is started (no engine, no ad-block lists, no tabs, nothing loaded to be thrown away, the cores stay free for Android's compile) and `UpdateWaitActivity` says in plain words what happens: "Finishing the update ... When Android is done, it closes Kestrel once. That is Android's own rule for every app update, and nothing is lost". It counts the seconds, goes on into the browser by itself when the install has ended and Android did not stop the app (newer Android versions, or a wrong guess) or after 2 minutes, and has "Open Kestrel now anyway". A link that opened the app is handed on.
- When Android is done: ONE notification "Kestrel <version> is installed - Android has finished. Tap to open it." (installer success in `InstallResultReceiver`, and Android's own `MY_PACKAGE_REPLACED` in the new `UpdatedReceiver` as the second messenger; once per build, only for an update this app installed itself (`installing_code`), never while a screen of the app is open; gone after an hour or when the browser starts). `InstalledNoticeTest` (Robolectric) pins it.
- Diagnostics: `life update-wait` / `life update-wait-done how=done|tapped|gave-up`, counter `update.waitStart`, `life update-installed how=installer|replaced`. The next report says "Last run waited on the "Finishing the update" screen and Android closed it when its install was done (... expected, not a crash)" instead of "ended WHILE ON SCREEN" (`LastRunTest.upd1...`). The digest's FIRST START section counts waited runs apart (`[waited]`).

## Options NOT taken (the owner can choose them)
- **Android's own installer screens** ("Installing..." until really done, then "App installed - Open"): the app would hand the APK to Android's installer instead of writing the install itself. Then the close would never be seen, but the start-up profile (`.dm`, LAB6) cannot ride along, so the update would no longer be compiled during the install (LAB6/LAB7, both the owner's choice).
- **Compile less at install** (only the start-up methods, as before alpha67): roughly halves Android's work after the Install tap, so the time in which an open is closed gets shorter but does not go away; it undoes LAB7.

## Not run on the tablet
Everything above: JVM and Robolectric tests, a compile of the Kestrel G module. Android's own install cannot be reproduced here. The next update after alpha148 is the test: open Kestrel right after tapping Install; it should show "Finishing the update", close once, then the notification; the following Diagnostics upload should show the run as `[waited]` in the digest.
