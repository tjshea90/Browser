# AOT2 - "Can you make it so that every new update fully compiles the app on Android so that it runs as fast as possible" (owner, 2026-12-11)

## What already happens (LAB6 + LAB7, since alpha67)
- Every release publishes `kestrel-g-<version>.dm` next to the APK: the start-up profile, whose last rule `HL**;->**(**)**` marks EVERY method of the app hot (14,996 of 14,996; the release gate `tools/check-profile-coverage.sh` fails a build that loses it).
- The in-app updater writes it into the install session next to the APK (`kestrel-update.dm`). Android 10 then compiles the app DURING the install with `speed-profile` and that profile: the whole app (12.3 MB of machine code) plus an app image of the classes. On the lab emulator that is the same code as `speed`, the most an app can be compiled (research/LAB7_RESULTS.md). An app cannot choose the compile filter itself or start Android's compiler: this file is the only way in.
- Android's idle job (charging + idle) later recompiles with the same profile plus what the app used: a profile that already marks everything keeps everything compiled.
- `androidx.profileinstaller` also writes the profile at the first start, so a build that was NOT compiled during its install is compiled by that idle job later (usually overnight while charging).

## What the tablet says (Kestrel-Private diag/, all 71 uploads, the `start art` line 30 s into every run)
- 204 runs carry it (the digest counts a line that a later upload sent again once; 260 lines before that): 203 say `profile-code=1 compiled=yes` (the app ran fully compiled), ONE says `profile-code=2 compiled=no` (the profile was waiting for Android's idle job): the first run of **alpha143** (code 244) after its install. That run's engine took **7.4 s** to be ready; the compiled runs around it 0.9 to 1.6 s.
- Why alpha143 went without: the install's own lines were thinned out of the upload (they are RAM-only `update` lines), so it is not proven. What is there: the `.dm` was fetched 3 s before the install, and the space check said `free=966 MB need=898 MB` (other updates had 1.3 to 4 GB free). That `need` is the room needed when the app's own copy is deleted (`StoragePlan.needDrop`); keeping it needs one APK more, about 994 MB. 966 MB lies between the two = `fitsDropping` = the low-storage path: when there is only room if the app's own downloaded copy is deleted, the updater left the `.dm` out on purpose (a refused `.dm` could then not be retried without downloading the APK again).

## What alpha149 changes
1. **The `.dm` rides along on the low-storage path too.** It is 4.5 KB and checked against the release's own SHA-256 before use, so a refusal is not expected (never seen on the tablet); if Android ever refuses it there, the updater says the file is gone and the update is downloaded again (a few minutes on the hotspot), instead of every low-storage update running uncompiled until the idle job.
2. **The install says what it did in the run's own note** (`life install-start dm=attached|none: <why>`), so it survives into the next Diagnostics ("last events" of the run the update ended) instead of only the RAM ring.
3. **The digest says it per build** (`tools/diag_digest.py` section COMPILED AT INSTALL): runs fully compiled vs not, and the builds whose first run was not, so a missed compile is seen at once.

## What is not possible
- A hand install (the APK from the Release page opened in a file manager) carries no `.dm`: Android compiles little during it and the idle job does the rest later. Updates from inside the app are the fully compiled ones.
- Forcing Android to compile now (`cmd package compile -m speed -f`) needs the shell or the system; no app permission exists for it.

## Not run on the tablet
The change is unit-tested and compiled only. Proof will be the next uploads: every first run after an update should say `compiled=yes`, and the digest section should list no build as not compiled.
