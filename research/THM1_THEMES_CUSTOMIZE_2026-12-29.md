# THM1: themes and a customize screen (plan, findings, results)
Started 2026-12-29. The owner's order stands word for word in TASKS.md (section THM1). First condition: no regression, nothing slower, nothing broken.
Branch claude/kestrel-themes-customize-t5h2w8, made from the released alpha175 (19626d91); every other branch is contained in it. No other session is at work (newest commit of any other branch: 2026-12-27).

## 0. How to resume
`export KESTREL_SYNC=off` before `tools/ckpt.sh`, so no other branch is merged into the release candidate. This container has no Android SDK (Google's and Mozilla's download hosts are closed to it): core tests run here, the app is built and tested on GitHub Actions (`app=lab`, `lab_suite=...`).
