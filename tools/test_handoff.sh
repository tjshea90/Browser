#!/usr/bin/env bash
# test_handoff.sh - hermetic self-test of the handoff/checkpoint/release tooling itself (~10 seconds).
# Runs as a fast check inside ckpt.sh, as a ship.sh gate, and as the first gate of the android.yml workflow. It builds a throwaway
# clone with a fake remote and never touches the real settings file or the real remote.
#   bash tools/test_handoff.sh        # exit 0 = all green
set -uo pipefail
unset KESTREL_SYNC # the tests below try the merging itself
D="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
T="$(mktemp -d)"; trap 'rm -rf "$T"' EXIT
PASS=0; FAIL=0
ok(){ PASS=$((PASS+1)); }
bad(){ FAIL=$((FAIL+1)); echo "  FAIL  $1"; }
check(){ if eval "$2" >/dev/null 2>&1; then ok; else bad "$1"; fi; }
unset CLAUDE_PROJECT_DIR KESTREL_ALLOW_MAIN

# ---------------------------------------------------------------- workflow minute rules (the owner's rule on all repos: minutes are scarce)
for W in "$D"/.github/workflows/*.yml; do
  [ -f "$W" ] || continue
  # No `push:` trigger that is not tags-only (autosave pushes after every tool call).
  if python3 -I - "$W" <<'PY'
import sys, re
t = open(sys.argv[1]).read()
m = re.search(r'^on:\n((?:[ \t]+.*\n|\n)+)', t, re.M)
block = m.group(1) if m else ''
bad = False
lines = block.splitlines()
for i, l in enumerate(lines):
    if re.match(r'^  push:\s*$', l):
        nxt = lines[i+1] if i+1 < len(lines) else ''
        if 'branches' in nxt or 'paths' in nxt or not nxt.strip().startswith('tags'):
            bad = True
    if re.match(r'^  push:\s*\{', l):
        bad = True
sys.exit(1 if bad else 0)
PY
  then ok; else bad "$(basename "$W") has a non-tag push trigger (would burn Actions minutes)"; fi
done

# A workflow file that does not parse silently LOSES its triggers (GitHub then says "Workflow does not have 'workflow_dispatch' trigger"): a colon inside a step name does it.
if python3 -I -c "import yaml" >/dev/null 2>&1; then
  for W in "$D"/.github/workflows/*.yml; do
    [ -f "$W" ] || continue
    if python3 -I - "$W" <<'PY'
import sys, yaml
d = yaml.safe_load(open(sys.argv[1]))
on = d.get(True, d.get('on')) or {}
name = sys.argv[1].rsplit('/', 1)[-1]
if name == 'android.yml':
    wd = on.get('workflow_dispatch') if isinstance(on, dict) else None
    if not isinstance(wd, dict) or 'app' not in (wd.get('inputs') or {}) or 'full_build' not in (wd.get('inputs') or {}):
        sys.exit(1)
sys.exit(0)
PY
    then ok; else bad "$(basename "$W") does not parse as YAML or lost its workflow_dispatch inputs (a colon inside a step name does that)"; fi
  done
fi
check "android.yml publishes with 'gh release create --target' (a tag PUSH from the sandbox is refused with 403)" 'grep -q "gh release create" "$D/.github/workflows/android.yml" && grep -q -e "--target" "$D/.github/workflows/android.yml"'
check "android.yml can write the Release (permissions: contents: write)" 'grep -q "contents: write" "$D/.github/workflows/android.yml"'
check "android.yml uploads no APK as an artifact (RX4-X4a: the signed APK of a failed build used to be public for 7 days)" '! grep -q "upload-artifact" "$D/.github/workflows/android.yml"'
check "every action the workflows use is pinned to a 40-hex commit (RX4-X4b: a moving tag such as @v5 can be re-pointed by whoever owns that repository)" 'python3 -I - "$D" <<"PYX"
import glob, re, sys
bad = []
for f in glob.glob(sys.argv[1] + "/.github/workflows/*.yml") + glob.glob(sys.argv[1] + "/.github/actions/*/action.yml"):
    for n, l in enumerate(open(f, encoding="utf-8").read().splitlines(), 1):
        m = re.search(r"uses:\s*([^\s#]+)", l)
        if m and not m.group(1).startswith("./") and not re.search(r"@[0-9a-f]{40}$", m.group(1)):
            bad.append("%s:%d %s" % (f, n, m.group(1)))
if bad:
    print("\n".join(bad)); sys.exit(1)
PYX'
check "emu-lab.yml exists, is read-only (no contents: write) and its artifacts hold no APK (RX4-E1)" '[ -f "$D/.github/workflows/emu-lab.yml" ] && ! grep -q "contents: write" "$D/.github/workflows/emu-lab.yml" && ! sed -n "/upload-artifact/,\$p" "$D/.github/workflows/emu-lab.yml" | grep -qi "[.]apk"'
check "android.yml starts the lab with app = lab (the lab file is only on this branch, GitHub dispatches the workflow it already knows)" 'grep -q "uses: ./.github/workflows/emu-lab.yml" "$D/.github/workflows/android.yml" && grep -q "options: \[gecko, web, courier, both, lab\]" "$D/.github/workflows/android.yml"'

# ---------------------------------------------------------------- the repo's own wiring
check "every tools/*.sh and ship.sh passes bash -n" 'for f in "$D"/tools/*.sh "$D"/ship.sh "$D"/bootstrap.sh; do bash -n "$f" || exit 1; done'
check ".claude/settings.json is valid JSON and every hook command points at an existing tools/ script" 'python3 -I - "$D" <<PY
import json, re, sys, os
d = sys.argv[1]
s = json.load(open(os.path.join(d, ".claude/settings.json")))
n = 0
for ev in s["hooks"].values():
    for e in ev:
        for h in e["hooks"]:
            m = re.search(r"tools/([A-Za-z_.-]+\.sh)", h["command"])
            assert m and os.path.isfile(os.path.join(d, "tools", m.group(1))), h["command"]
            n += 1
assert n >= 6, n
PY'
check "a PostToolUse hook with matcher * (every tool, MCP included) is registered in settings and template" 'python3 -c "import json,sys; [sys.exit(0 if any(e.get(\"matcher\")==\"*\" and \"posttool.sh\" in json.dumps(e) for e in json.load(open(p))[\"hooks\"][\"PostToolUse\"]) else 1) for p in sys.argv[1:]]" "$D/.claude/settings.json" "$D/tools/session-root-hooks.json"'
check "the hook template is valid JSON with the Kestrel marker on every command" 'python3 -I -c "
import json,sys
t=json.load(open(sys.argv[1]))
cmds=[h[\"command\"] for ev in t[\"hooks\"].values() for e in ev for h in e[\"hooks\"]]
assert cmds and all(\"kestrel-checkpoint-hooks\" in c for c in cmds)
" "$D/tools/session-root-hooks.json"'
check "the built-in extension's manifest version equals 1.0.<Kestrel G versionCode> (else an updated background.js never reaches existing installs)" 'bash "$D/tools/sync-ext-version.sh" --check'
check "the extension manifest declares the pop-up guard and the scriptlet library for the PAGE world, from a document's first moment (RX3-G1: a script registered only at run time misses a document that starts first)" 'python3 -I - "$D" <<PY
import json, os, sys
m = json.load(open(os.path.join(sys.argv[1], "geckoapp/src/main/assets/kestrel-shields/manifest.json")))
cs = m["content_scripts"]
for f in ("guard-main.js", "scriptlets-main.js"):
    e = [c for c in cs if f in c.get("js", [])]
    assert e, f + " is not declared"
    assert e[0].get("world") == "MAIN" and e[0].get("run_at") == "document_start" and e[0].get("all_frames") is True, f + " must be world MAIN, document_start, all frames"
PY'
check "signing/CERT_SHA256 pins a 64-hex certificate" 'grep -Eq "^[0-9a-f]{64}$" "$D/signing/CERT_SHA256"'
check "tools/MIRROR_MAIN is on or off" 'grep -Eq "^(on|off)$" "$D/tools/MIRROR_MAIN"'
check "HANDOFF.md, BRIEF.md, TASKS.md, BUILDLOG.md and CLAUDE.md exist" '[ -f "$D/HANDOFF.md" ] && [ -f "$D/BRIEF.md" ] && [ -f "$D/TASKS.md" ] && [ -f "$D/BUILDLOG.md" ] && [ -f "$D/CLAUDE.md" ]'
check "both apps are readable through appinfo.sh (version, tag, asset)" '[ -n "$(bash "$D/tools/appinfo.sh" web tag)" ] && [ -n "$(bash "$D/tools/appinfo.sh" gecko asset)" ] && [ "$(bash "$D/tools/appinfo.sh" of-tag kestrel-g-v1.0)" = gecko ] && [ "$(bash "$D/tools/appinfo.sh" of-tag kestrel-v1.0)" = web ] && ! bash "$D/tools/appinfo.sh" of-tag v1.0'
check "the Courier (phone app) is wired through appinfo.sh, the workflow and verify-apk.sh" '[ "$(bash "$D/tools/appinfo.sh" courier prefix)" = kestrel-courier-v ] && [ "$(bash "$D/tools/appinfo.sh" of-tag kestrel-courier-v1.0)" = courier ] && [ "$(bash "$D/tools/appinfo.sh" courier dir)" = courier ] && grep -q "build-courier:" "$D/.github/workflows/android.yml" && grep -q "app.kestrel.courier" "$D/tools/verify-apk.sh"'
check "BUILDLOG.md lines have the format the gates read (| tag | app | code N | time | note)" '! grep -E "^\| " "$D/BUILDLOG.md" | grep -vqE "^\| kestrel(-g|-courier)?-v[^ |]+ \| (web|gecko|courier) \| code [0-9]+ \| "'

# ---------------------------------------------------------------- fixture repo + fake remote
git init -q --bare "$T/remote.git"
git clone -q "$T/remote.git" "$T/work" 2>/dev/null
mkdir -p "$T/work/tools" "$T/work/app" "$T/work/geckoapp" "$T/work/signing"
cp "$D"/tools/*.sh "$D"/tools/session-root-hooks.json "$D"/tools/MIRROR_MAIN "$T/work/tools/" 2>/dev/null
echo off > "$T/work/tools/MIRROR_MAIN"
cp "$D"/ship.sh "$D"/signing/CERT_SHA256 "$T/work/" 2>/dev/null
cp "$D/.gitattributes" "$T/work/.gitattributes" 2>/dev/null
mv "$T/work/CERT_SHA256" "$T/work/signing/CERT_SHA256"
cd "$T/work" || exit 1
rm -f tools/test_handoff.sh   # the fixture must not recurse into this test via ckpt.sh
git config user.email t@t; git config user.name t
printf '        versionCode = 1\n        versionName = "0.1.0"\n' > app/build.gradle.kts
printf '        versionCode = 100\n        versionName = "0.2.0-gecko-alpha1"\n' > geckoapp/build.gradle.kts
printf '# BUILDLOG\n' > BUILDLOG.md
# AH3 F40: ship.sh stops when sync-ext-version.sh fails, so the fixture needs the manifest it reads
mkdir -p geckoapp/src/main/assets/kestrel-shields; printf '{ "version": "1.0.100" }\n' > geckoapp/src/main/assets/kestrel-shields/manifest.json
printf '# TASKS\n- [ ] first task\n' > TASKS.md
git checkout -q -b sess1
export CLAUDE_HOOK_SETTINGS="$T/settings.json" CLAUDE_REPO_ROOT="$T"   # never the real file

# ---------------------------------------------------------------- hooks installer
echo '{"permissions":{"allow":["Bash"]},"hooks":{"Stop":[{"hooks":[{"type":"command","command":"echo other # launcher-checkpoint-hooks"}]}]}}' > "$CLAUDE_HOOK_SETTINGS"
check "install-hooks reports MISSING before install" '! bash tools/install-hooks.sh --check'
check "install-hooks installs"                      'bash tools/install-hooks.sh --quiet && bash tools/install-hooks.sh --check'
check "install-hooks is idempotent (no change)"     'B=$(cat "$CLAUDE_HOOK_SETTINGS"); bash tools/install-hooks.sh --quiet; [ "$B" = "$(cat "$CLAUDE_HOOK_SETTINGS")" ]'
check "install-hooks keeps permissions + a sibling repo's hook" 'python3 -I -c "
import json,os
d=json.load(open(os.environ[\"CLAUDE_HOOK_SETTINGS\"]))
assert d[\"permissions\"][\"allow\"]==[\"Bash\"]
assert any(\"launcher-checkpoint-hooks\" in h[\"command\"] for e in d[\"hooks\"][\"Stop\"] for h in e[\"hooks\"])
assert any(\"kestrel-checkpoint-hooks\" in h[\"command\"] for e in d[\"hooks\"][\"Stop\"] for h in e[\"hooks\"])
"'
check "hooks point only at this repo's tools/" 'python3 -I -c "
import json,os
d=json.load(open(os.environ[\"CLAUDE_HOOK_SETTINGS\"]))
cmds=[h[\"command\"] for ev in d[\"hooks\"].values() for e in ev for h in e[\"hooks\"] if \"kestrel-checkpoint-hooks\" in h[\"command\"]]
assert cmds and all(\"$PWD/tools/\" in c and \"*\" not in c for c in cmds), cmds
"'
# the single-repo case: the repo IS the session root, its committed settings are read directly and nothing else is written
mkdir -p .claude; cp "$D/.claude/settings.json" .claude/settings.json
check "install-hooks: when the repo is the session root it only checks the committed settings (writes nothing elsewhere)" 'S0=$(cat "$CLAUDE_HOOK_SETTINGS"); unset CLAUDE_HOOK_SETTINGS; CLAUDE_PROJECT_DIR="$PWD" bash tools/install-hooks.sh --check && CLAUDE_PROJECT_DIR="$PWD" bash tools/install-hooks.sh --quiet; [ "$S0" = "$(cat "$T/settings.json")" ]'
rm -rf .claude

# ---------------------------------------------------------------- secret scan + path guard
printf '%s\n' "token=ghp_$(printf 'a%.0s' $(seq 1 36))" > leak.txt
git add -A >/dev/null 2>&1
check "secretscan blocks a GitHub token" '! bash tools/secretscan.sh'
git reset -q; rm -f leak.txt
mkdir -p signing/dev; echo pub > signing/dev/kestrel-dev.jks; echo priv > my-private.jks; truncate -s 91M huge.bin
git add -A >/dev/null 2>&1
bash tools/secretscan.sh >/dev/null 2>&1
check "path guard unstages a private keystore and a 91 MB file but keeps the public dev key" '[ -n "$(git diff --cached --name-only | grep -x signing/dev/kestrel-dev.jks)" ] && [ -z "$(git diff --cached --name-only | grep -e my-private.jks -e huge.bin)" ]'
git reset -q; rm -rf signing/dev my-private.jks huge.bin

# ---------------------------------------------------------------- autosave + push
echo hi > a.txt
check "autosave commits and pushes"  'bash tools/autosave.sh --text >/dev/null; git log -1 --format=%s | grep -q "^auto-checkpoint:" && [ "$(bash tools/unpushed.sh)" = 0 ]'
check "branch reached the remote"    'git ls-remote --heads origin sess1 | grep -q sess1'
check "main is NOT touched while MIRROR_MAIN=off" '! git ls-remote --heads origin main | grep -q main'
printf 'ghp_%s\n' "$(printf 'b%.0s' $(seq 1 36))" > leak2.txt
check "autosave refuses a credential"  'bash tools/autosave.sh --text | grep -q "AUTOSAVE BLOCKED"; ! git log --format=%s | head -1 | grep -q leak; ! git ls-tree -r HEAD --name-only | grep -q leak2'
rm -f leak2.txt
# a merge with unresolved conflicts is never auto-committed (`git add -A` would mark the files resolved and publish the conflict markers)
CONF_BR="$(git rev-parse --abbrev-ref HEAD)"
git checkout -q -b conf_other; echo other > conf.txt; git add conf.txt; git commit -q -m "conf other"; git checkout -q "$CONF_BR"
echo mine > conf.txt; git add conf.txt; git commit -q -m "conf mine"
git merge conf_other >/dev/null 2>&1
CONF_HEAD="$(git rev-parse HEAD)"
check "autosave does NOT commit a merge with unresolved conflicts" 'bash tools/autosave.sh --text | grep -q "AUTOSAVE PAUSED" && [ "$(git rev-parse HEAD)" = "$CONF_HEAD" ] && [ -n "$(git diff --name-only --diff-filter=U)" ]'
CONF_CK="$(bash tools/ckpt.sh "x" "y" 2>&1)"   # (captured first: ckpt exits 1 here and this script runs with pipefail)
check "ckpt does NOT commit a merge with unresolved conflicts either" 'echo "$CONF_CK" | grep -q "ckpt NOT committed" && [ "$(git rev-parse HEAD)" = "$CONF_HEAD" ] && [ -n "$(git diff --name-only --diff-filter=U)" ]'
echo resolved > conf.txt; git add -A >/dev/null 2>&1; git commit -q --no-edit >/dev/null 2>&1
echo more > a2.txt
check "autosave saves again once the conflict is resolved and committed" 'bash tools/autosave.sh --text >/dev/null; git log -1 --format=%s | grep -q "^auto-checkpoint:" && [ "$(bash tools/unpushed.sh)" = 0 ]'
# a session that is (wrongly) on main never pushes it by itself
git checkout -q -b main; echo m > m.txt; git add -A; git commit -q -m "on main"
check "push.sh never pushes main/master from a session" 'bash tools/push.sh; ! git ls-remote --heads origin main | grep -q main'
git checkout -q sess1; git branch -q -D main

# ---------------------------------------------------------------- ckpt numbering + CHECKPOINT.md
bash tools/ckpt.sh "did one" "do two" >/dev/null 2>&1
N1="$(sed -n '1s/^# CHECKPOINT \([0-9]*\).*/\1/p' CHECKPOINT.md)"
check "ckpt writes CHECKPOINT.md with did/next" '[ -n "$N1" ] && grep -q "did one" CHECKPOINT.md && grep -q "do two" CHECKPOINT.md'
bash tools/ckpt.sh "did two" "do three" >/dev/null 2>&1
N2="$(sed -n '1s/^# CHECKPOINT \([0-9]*\).*/\1/p' CHECKPOINT.md)"
check "ckpt numbers only go up"  '[ "${N2:-0}" -gt "${N1:-99}" ]'
check "ckpt pushed everything"   '[ "$(bash tools/unpushed.sh)" = 0 ]'

# ---------------------------------------------------------------- resume: briefing, interruption, stranded branch
OUT="$(bash tools/resume.sh --text 2>&1)"
check "resume prints CHECKPOINT + open task" 'printf "%s" "$OUT" | grep -q "do three" && printf "%s" "$OUT" | grep -q "first task"'
check "resume reports a clean state (no interruption warning)" '! printf "%s" "$OUT" | grep -q "INTERRUPTED MID-CHANGE"'
echo wip > b.txt; bash tools/autosave.sh --text >/dev/null
OUT="$(bash tools/resume.sh --text 2>&1)"
check "resume flags an interrupted session"  'printf "%s" "$OUT" | grep -q "INTERRUPTED MID-CHANGE"'
bash tools/ckpt.sh "finished wip" "next" >/dev/null 2>&1
git checkout -q -b sess2 2>/dev/null; echo more > c.txt; bash tools/ckpt.sh "other session work" "continue" >/dev/null 2>&1
git checkout -q sess1 2>/dev/null
OUT="$(bash tools/resume.sh --text 2>&1)"
check "resume MERGES another session's checkpointed work (sync), keeps its card, and lists its lane" 'printf "%s" "$OUT" | grep -q "merged sess2" && [ -f c.txt ] && [ -f .checkpoints/sess2.md ] && printf "%s" "$OUT" | grep -q "lane sess2"'
check "resume briefing fits the 10,000-char hook cap (with a long INBOX + TASKS + CHECKPOINT)" '
  for i in $(seq 1 80); do echo "- [ ] open task number $i with a reasonably long description of what must be done" >> TASKS.md; done
  head -c 6000 /dev/zero | tr "\0" "x" >> INBOX.md
  bash tools/ckpt.sh "$(head -c 7000 /dev/zero | tr "\0" "d")" "$(head -c 3000 /dev/zero | tr "\0" "n")" >/dev/null 2>&1
  [ "$(bash tools/resume.sh --text | wc -c)" -lt 10000 ]'

# ---------------------------------------------------------------- many sessions and accounts: cards, merge driver, union files, conflicts, claims, cold clone
check "ckpt keeps this session's own card in .checkpoints/" '[ -f .checkpoints/sess1.md ] && grep -q "^# CHECKPOINT" .checkpoints/sess1.md'
git checkout -q -b sess3; echo "from sess3" >> INBOX.md; bash tools/ckpt.sh "sess3 work" "sess3 next" >/dev/null 2>&1
git checkout -q sess1; echo "from sess1" >> INBOX.md; bash tools/ckpt.sh "sess1 later" "sess1 next" >/dev/null 2>&1
check "parallel sessions merge with NO conflict: INBOX keeps both lines, CHECKPOINT.md is the newest card, both cards survive, all pushed" 'grep -q "from sess1" INBOX.md && grep -q "from sess3" INBOX.md && ! grep -q "<<<<<<<" INBOX.md CHECKPOINT.md && grep -q "sess1 later" CHECKPOINT.md && [ -f .checkpoints/sess3.md ] && grep -q "sess3 next" .checkpoints/sess3.md && [ -z "$(git status --porcelain)" ] && [ "$(bash tools/unpushed.sh)" = 0 ]'
printf -- '- [ ] Z1 claim test item\n- [ ] Z2 second item\n' >> TASKS.md; bash tools/autosave.sh --text >/dev/null 2>&1
check "claim marks an item [~] with branch and time, release gives it back, done ticks it with evidence" 'bash tools/claim.sh Z1 >/dev/null && grep -Eq "^- \[~\] Z1 claim test item \{sess1 [0-9T:-]+Z\}$" TASKS.md && bash tools/claim.sh Z1 --release >/dev/null && grep -q "^- \[ \] Z1 claim test item$" TASKS.md && bash tools/claim.sh Z1 --done "proved by run 7" >/dev/null && grep -q "^- \[x\] Z1 claim test item - proved by run 7$" TASKS.md'
git push -q origin sess1:refs/heads/sess9 >/dev/null 2>&1
sed -i "s/^- \[ \] Z2 second item$/- [~] Z2 second item {sess9 2026-11-11T00:00Z}/" TASKS.md
check "an item claimed by a LIVE other session is refused; --force takes it over" '! bash tools/claim.sh Z2 >/dev/null 2>&1 && bash tools/claim.sh Z2 --force >/dev/null 2>&1 && grep -q "Z2 second item {sess1 " TASKS.md'
OUT="$(bash tools/resume.sh --text 2>&1)"
check "resume lists the claimed items" 'printf "%s" "$OUT" | grep -q "CLAIMED by sessions"'
git checkout -q -b sess4 sess1; echo "sess4 version" > a.txt; bash tools/ckpt.sh "sess4 edits a.txt" "n" >/dev/null 2>&1
git checkout -q sess1; echo "sess1 version" > a.txt; bash tools/ckpt.sh "sess1 edits a.txt" "n" >/dev/null 2>&1
check "a real conflict is reported, the merge is aborted and nothing is lost" 'OUTS="$(bash tools/sync.sh 2>&1)"; printf "%s" "$OUTS" | grep -q "SYNC CONFLICT" && [ -z "$(git status --porcelain)" ] && [ "$(cat a.txt)" = "sess1 version" ] && [ -z "$(git diff --name-only --diff-filter=U)" ]'
git merge -q -s ours --no-edit origin/sess4 >/dev/null 2>&1; bash tools/push.sh
git clone -q -b sess1 "$T/remote.git" "$T/cold" 2>/dev/null
NEXTWORD="$(sed -n '/^## Do this next/{n;p}' CHECKPOINT.md | cut -c1-12)"
check "a COLD clone with no context is told the exact next step" 'COUT="$(cd "$T/cold" && bash tools/resume.sh --text 2>&1)"; printf "%s" "$COUT" | grep -q "RESUMING KESTREL" && printf "%s" "$COUT" | grep -q "Do this next" && printf "%s" "$COUT" | grep -qF "$NEXTWORD"'

# ---------------------------------------------------------------- shallow clones (2026-12-07: a branch merged long ago showed as a SYNC CONFLICT, 6 files, at every start)
# Every fresh cloud container is a shallow clone. Work that is already merged then looks like commits this branch lacks. A branch that really is merged (sess4: merged above with -s ours,
# its a.txt differs from sess1's on purpose) must NOT be reported as a conflict, must NOT make a merge commit (HEAD does not move), and the clone must be deepened.
git clone -q --depth 1 -b sess1 "file://$T/remote.git" "$T/shallow" 2>/dev/null
SHHEAD="$(cd "$T/shallow" && git rev-parse HEAD 2>/dev/null)"
SHOUT="$(cd "$T/shallow" && bash tools/sync.sh 2>&1)"
check "a SHALLOW clone: an already-merged branch is no SYNC CONFLICT, no phantom merge (HEAD stays), the clone is deepened" '
  [ -n "$SHHEAD" ] && [ "$(cd "$T/shallow" && git rev-parse --is-shallow-repository)" = false ] &&
  ! printf "%s" "$SHOUT" | grep -q "SYNC CONFLICT" && ! printf "%s" "$SHOUT" | grep -q "MERGED" &&
  [ "$(cd "$T/shallow" && git rev-parse HEAD)" = "$SHHEAD" ] && [ -z "$(cd "$T/shallow" && git status --porcelain)" ]'
# the remote may refuse the full history (some proxies do): the clone stays shallow, an unsure branch is skipped with an honest line, never merged blind
git clone -q --depth 1 -b sess1 "file://$T/remote.git" "$T/shallow2" 2>/dev/null
mkdir -p "$T/fakebin"; REALGIT="$(command -v git)"
printf '#!/bin/sh\nfor a in "$@"; do [ "$a" = "--unshallow" ] && exit 1; done\nexec %s "$@"\n' "$REALGIT" > "$T/fakebin/git"; chmod +x "$T/fakebin/git"
SH2HEAD="$(cd "$T/shallow2" && git rev-parse HEAD 2>/dev/null)"
SH2OUT="$(cd "$T/shallow2" && PATH="$T/fakebin:$PATH" bash tools/sync.sh 2>&1)"
check "a shallow clone whose remote REFUSES the full history: no false SYNC CONFLICT, no blind merge (HEAD stays), still shallow" '
  [ -n "$SH2HEAD" ] && [ "$(cd "$T/shallow2" && git rev-parse --is-shallow-repository)" = true ] &&
  ! printf "%s" "$SH2OUT" | grep -q "SYNC CONFLICT" && [ "$(cd "$T/shallow2" && git rev-parse HEAD)" = "$SH2HEAD" ] && [ -z "$(cd "$T/shallow2" && git status --porcelain)" ]'

# ---------------------------------------------------------------- inbox capture
printf '{"prompt":"please build X, my key is ghp_%s ok"}' "$(printf 'c%.0s' $(seq 1 36))" | bash tools/capture_inbox.sh
check "inbox captures the message, redacts the key, and commits it" 'grep -q "please build X" INBOX.md && grep -q "REDACTED-KEY" INBOX.md && ! grep -q "ghp_c" INBOX.md && [ "$(bash tools/unpushed.sh)" = 0 ]'

printf '{"prompt":"<agent-message from=\"a1b2\">[Subagent hand-back] the report</agent-message>"}' | bash tools/capture_inbox.sh
printf '{"prompt":"<system-reminder>some harness note</system-reminder>"}' | bash tools/capture_inbox.sh
check "inbox ignores a subagent hand-back and a system reminder (ST1e), still keeps the owner's own message" '! grep -q "Subagent hand-back" INBOX.md && ! grep -q "harness note" INBOX.md && grep -q "please build X" INBOX.md'

# ---------------------------------------------------------------- outbox capture
OB_T="$T/ob.jsonl"
printf '%s\n' '{"type":"user","message":{"role":"user","content":"hi"}}' "{\"type\":\"assistant\",\"message\":{\"role\":\"assistant\",\"content\":[{\"type\":\"text\",\"text\":\"Finding: the answer is 42, my key is ghp_$(printf 'c%.0s' $(seq 1 36))\"}]}}" > "$OB_T"
printf '{"hook_event_name":"Stop","transcript_path":"%s"}' "$OB_T" | bash tools/autosave.sh >/dev/null 2>&1
check "outbox captures Claude's last reply on Stop, quoted, key redacted, and commits it" 'grep -q "^> Finding: the answer is 42" OUTBOX.md && grep -q "REDACTED-KEY" OUTBOX.md && ! grep -q "ghp_c" OUTBOX.md && [ -z "$(git status --porcelain OUTBOX.md)" ]'
printf '{"hook_event_name":"Stop","transcript_path":"%s"}' "$OB_T" | bash tools/capture_outbox.sh
check "outbox does not repeat an identical reply" '[ "$(grep -c "^## 20" OUTBOX.md)" = 1 ]'
printf '{"hook_event_name":"PostToolUse","transcript_path":"%s"}' "$OB_T" | bash tools/autosave.sh >/dev/null 2>&1
check "outbox: a tool-call hook adds nothing for the same short reply" '[ "$(grep -c "^## 20" OUTBOX.md)" = 1 ]'
printf '%s\n' "{\"type\":\"assistant\",\"message\":{\"role\":\"assistant\",\"content\":[{\"type\":\"text\",\"text\":\"Short narration\"}]}}" > "$OB_T"
printf '{"hook_event_name":"PostToolUse","transcript_path":"%s"}' "$OB_T" | bash tools/autosave.sh >/dev/null 2>&1
check "outbox: a tool-call hook skips short narration (under 200 characters)" '[ "$(grep -c "^## 20" OUTBOX.md)" = 1 ]'
printf '%s\n' "{\"type\":\"assistant\",\"message\":{\"role\":\"assistant\",\"content\":[{\"type\":\"text\",\"text\":\"Finding two, mid-turn: $(printf 'z%.0s' $(seq 1 260))\"}]}}" > "$OB_T"
printf '{"hook_event_name":"PostToolUse","transcript_path":"%s"}' "$OB_T" | bash tools/autosave.sh >/dev/null 2>&1
check "outbox: a tool-call hook keeps substantial text, so a chat that dies mid-turn still leaves its findings" '[ "$(grep -c "^## 20" OUTBOX.md)" = 2 ]'

# ---------------------------------------------------------------- release recording + the ship gate (two apps, one BUILDLOG)
check "record-release refuses a tag that is not Kestrel's"            '! bash tools/record-release.sh v0.1.0 "x"'
check "record-release refuses a tag whose version is not the Gradle one" '! bash tools/record-release.sh kestrel-v9.9.9 "x"'
check "record-release writes the web line and pushes it"              'bash tools/record-release.sh kestrel-v0.1.0 "first web" && grep -q "^| kestrel-v0.1.0 | web | code 1 | " BUILDLOG.md && [ "$(bash tools/unpushed.sh)" = 0 ]'
check "record-release is idempotent"                                  'bash tools/record-release.sh kestrel-v0.1.0 "again" | grep -q "already in BUILDLOG" && [ "$(grep -c "^| kestrel-v0.1.0 |" BUILDLOG.md)" = 1 ]'
check "record-release writes the gecko line with its own code"         'bash tools/record-release.sh kestrel-g-v0.2.0-gecko-alpha1 "first gecko" && grep -q "^| kestrel-g-v0.2.0-gecko-alpha1 | gecko | code 100 | " BUILDLOG.md'
check "the gates read each app separately (web code 1, gecko code 100)" '. tools/appinfo.sh; [ "$(app_last_code web)" = 1 ] && [ "$(app_last_code gecko)" = 100 ]'
SHIPOUT="$(bash ship.sh web "x" 2>&1)"
check "ship refuses a non-increased web versionCode" 'printf "%s" "$SHIPOUT" | grep -q "not higher" && ! printf "%s" "$SHIPOUT" | grep -q "ready for GitHub"'
SHIPOUT="$(bash ship.sh gecko "x" 2>&1)"
check "ship refuses a non-increased gecko versionCode" 'printf "%s" "$SHIPOUT" | grep -q "not higher" && ! printf "%s" "$SHIPOUT" | grep -q "ready for GitHub"'
check "ship refuses an unknown app name" '! bash ship.sh desktop "x" >/dev/null 2>&1'
OUT="$(bash tools/resume.sh --text 2>&1)"
check "resume shows the recorded codes of both apps" 'printf "%s" "$OUT" | grep -q "web code 1, gecko code 100"'

# ---------------------------------------------------------------- LD1d: the live-diagnostics digest (synthetic files; the real ones live in the private repo)
DG="$T/diag/$(date -u +%F)"; mkdir -p "$DG"
printf '%s' '{"v":1,"install":"abc123def456","app":"0.3.0-alpha81","code":182,"android":29,"model":"Alps 711","at":"2026-11-21T10:00:00Z","dropped":0,"snapshot":["Last run: ended abnormally (killed in the background after 61 s)","Counters: back.hit=4"],"events":["+10.000s page slow www.example.com took 9.4 s","+30.000s page slow www.example.com took 12.1 s","+40.000s video stall stall 4.2 s on cdn.example.net","+60.000s life crash native crash in content process"]}' > "$DG/100000-abc123def456.json"
printf '%s' 'not json at all {' > "$DG/110000-broken.json"
check "digest names the crash, the slow site and the playback stall" 'python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "native crash" && python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "www.example.com" && python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "stall N s"'
printf '%s' '{"v":2,"install":"abc123def456","app":"0.3.0-alpha83","code":184,"android":29,"model":"Alps 711","at":"2026-11-21T12:00:00Z","dropped":0,"settings":{"tabs_kept":"2"},"device":{"ramAvailMb":300,"thermal":1},"kinds":{"gecko onKill":3,"tabs hibernate":15},"sites":[{"site":"slow.example.net","loads":6,"failed":2,"medianMs":14000,"worstMs":31000,"paintMs":900}],"advice":["Settings > Appearance > Tabs kept ready: change Many (6) to Few (2). Why: the page engine was killed or crashed 3 times since the last report"],"snapshot":[],"events":[]}' > "$DG/120000-abc123def456.json"
check "digest v2 prints the settings advice, the site table and the device numbers" 'python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "SETTINGS TO CHANGE" && python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "Tabs kept ready" && python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "slow.example.net" && python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "ramAvailMb=300"'
check "digest --brief mentions the suggestions" 'python3 -B -I "$D/tools/diag_digest.py" --brief --dir "$T/diag" | grep -q "settings suggestion"'
mkdir -p "$T/diag2/$(date -u +%F)"
printf '%s' '{"v":2,"install":"abc123def456","app":"0.3.0-alpha169","code":270,"android":29,"model":"Alps 711","at":"2026-12-22T12:00:00Z","dropped":0,"settings":{"lab_jscache":"true"},"events":["+90.0s page timing host=a.example nt=1 fcp=900 load=2000 rn=140 js=100 at=5000 jm=90 | shields=up","+91.0s shields script-memory on, emptied 3x (start 1, Shields switched 0, new lists 0, once more after those 2)"]}' > "$T/diag2/$(date -u +%F)/130000-c.json"
printf '%s' '{"v":2,"install":"abc123def456","app":"0.3.0-alpha169","code":270,"android":29,"model":"Alps 711","at":"2026-12-22T11:00:00Z","dropped":0,"settings":{},"events":["+90.0s page timing host=a.example nt=1 fcp=900 load=5000 rn=140 js=100 at=8000 | shields=up"]}' > "$T/diag2/$(date -u +%F)/120000-d.json"
check "digest says how many scripts came from memory (SPD2)" 'python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag2" | grep -q "SCRIPTS FROM MEMORY (alpha169+): lab_jscache on in 1 upload(s); 1 timed page load(s) ran scripts from memory, median at least 90 % of a page" && python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag2" | grep -q "last word of the ad blocker: on, emptied 3x"'
check "digest ignores a damaged file" 'python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "2 file(s)"'
check "digest --brief is one line, and silent with no data" '[ "$(python3 -B -I "$D/tools/diag_digest.py" --brief --dir "$T/diag" | wc -l)" = 1 ] && [ -z "$(python3 -B -I "$D/tools/diag_digest.py" --brief --dir "$T/nothing")" ]'

# ---------------------------------------------------------------- LD3d: the digest reads the private repo's MAIN branch from git (a session clone sits on its own branch and goes stale), proves the history is add-only, and the clone is found in any letter case
LP="$T/ld3"; mkdir -p "$LP/par"; DAY="$(date -u +%F)"
git init -q --bare "$LP/origin.git" && git -C "$LP/origin.git" symbolic-ref HEAD refs/heads/main
git clone -q "$LP/origin.git" "$LP/writer" >/dev/null 2>&1
ldput(){ ( cd "$LP/writer" && git checkout -q -B main >/dev/null 2>&1; mkdir -p "diag/$DAY"; printf '{"v":2,"install":"abc","app":"0.3.0-alpha83","code":184,"at":"%sT%s:%s:%sZ","dropped":0,"snapshot":[],"events":["+1.000s page loaded host=%s paint=900ms done=%s ok=true blocked=0 visit=1"]}' "$DAY" "$1" "$2" "$3" "$4" "$5" | sed 's/paint=900ms done=\([0-9]*\) ok=true blocked=0 visit=1/paint=900ms done=\1ms blocked=0 visit=1 ok=true/' > "diag/$DAY/$1$2$3-abc.json"; git add -A; git -c user.name=t -c user.email=t@t commit -q -m diag; git push -q origin main ) >/dev/null 2>&1; }
ldput 10 00 00 first.example.com 9000
git clone -q "$LP/origin.git" "$LP/par/Kestrel-Private" >/dev/null 2>&1; git -C "$LP/par/Kestrel-Private" checkout -q -b claude/session >/dev/null 2>&1
ldput 11 00 00 second.example.com 4000
check "digest reads origin/main from git, so a file the tablet wrote after the session branch was made is seen" '[ ! -e "$LP/par/Kestrel-Private/diag/$DAY/110000-abc.json" ] && python3 -B -I "$D/tools/diag_digest.py" --repo "$LP/par/Kestrel-Private" | grep -q "2 file(s)" && python3 -B -I "$D/tools/diag_digest.py" --repo "$LP/par/Kestrel-Private" | grep -q "second.example.com"'
check "digest INTEGRITY says every file was added once and none was changed" 'python3 -B -I "$D/tools/diag_digest.py" --repo "$LP/par/Kestrel-Private" | grep -q "INTEGRITY.*OK: every file was added once"'
check "the digest left the session clone's working tree and branch alone" '[ "$(git -C "$LP/par/Kestrel-Private" branch --show-current)" = "claude/session" ] && [ -z "$(git -C "$LP/par/Kestrel-Private" status --porcelain)" ]'
( cd "$LP/writer" && printf ' ' >> "diag/$DAY/100000-abc.json" && git add -A && git -c user.name=t -c user.email=t@t commit -q -m overwrite && git push -q origin main ) >/dev/null 2>&1
check "digest INTEGRITY raises PROBLEM when an uploaded file was ever changed" 'python3 -B -I "$D/tools/diag_digest.py" --repo "$LP/par/Kestrel-Private" | grep -q "INTEGRITY.*PROBLEM" && python3 -B -I "$D/tools/diag_digest.py" --repo "$LP/par/Kestrel-Private" | grep -q "CHANGED: M"'
mkdir -p "$LP/rp/Browser/tools" "$LP/rp/Kestrel-Private/.git"; cp "$D/tools/private.sh" "$LP/rp/Browser/tools/"; : > "$LP/rp/Browser/tools/PRIVATE_ON"
check "private.sh finds the clone whatever its letter case (the cloud harness makes ../Kestrel-Private)" '[ "$(bash "$LP/rp/Browser/tools/private.sh" path)" = "$LP/rp/Kestrel-Private" ]'
check "private.sh: KESTREL_PRIVATE still wins" '[ "$(KESTREL_PRIVATE=/x/y bash "$LP/rp/Browser/tools/private.sh" path)" = "/x/y" ]'

# ---------------------------------------------------------------- LD4: the digest's LOAD ANALYSIS from the pages' own timing lines (synthetic)
T4="$T/ld4/diag/$(date -u +%F)"; mkdir -p "$T4"
python3 -I - "$T4" <<'PY'
import json, sys, datetime
d = sys.argv[1]
def line(host, load, fb, lag, rn, r3, shields='up', hid=0, slow='cdn.example.com:js:9000'):
    return ('+90.0s page timing host=%s nt=0 dns=40 con=300 tls=200 fb=%d ttfb=%d fcp=%d lcp=%d dcl=%d load=%d rn=%d rc=%d kb=4100 r1=12 r3=%d rsum=95000 h2=150 h1=12 h3=0 js=40 css=3 img=80 xhr=60 oth=5 lag=2400/%d/60 nodes=3400 scr=45 fr=3 rd=0 hid=%d pt=0 at=%d slow=%s | shields=%s ads=1 net=fast-wifi avail=420 cpuP=88 cpuT=95 tabs=1 live=1'
            % (host, fb, fb - 100, load // 2, load // 2 + 500, load // 2, load, rn, rn * 9 // 10, r3, lag, hid, load + 3000, slow, shields))
ev = []
for i in range(3): ev.append(line('busy.example.com', 28000, 900, 16800, 1000, 0))
for i in range(3): ev.append(line('far.example.net', 20000, 9000, 800, 120, 4, slow='slowcdn.example.org:xhr:8000'))
for i in range(3): ev.append(line('huge.example.org', 24000, 800, 1000, 2500, 0, shields='up'))
for i in range(2): ev.append(line('huge.example.org', 12000, 800, 900, 2500, 0, shields='down'))
ev.append(line('busy.example.com', 5000, 100, 4000, 10, 0, hid=1))
now = datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')
b = {'v': 3, 'install': 'abc123', 'app': '0.3.0-alpha85', 'code': 186, 'android': 29, 'model': '711', 'at': now, 'dropped': 0, 'thinned': 0, 'settings': {}, 'kinds': {}, 'sites': [], 'advice': [],
     'device': {'extReqCalls': 2425, 'extReqUs': 3948000, 'judgeAvgUs': 1242, 'judgeMaxUs': 53000, 'judgeOver2ms': 279, 'judged': 2423, 'memAvailMb': 420, 'cpuParentAvg': 24, 'cpuTabAvg': 70, 'coldPaint': 6456, 'manualSend': 0},
     'snapshot': ['Kestrel diagnostics'], 'events': ev}
json.dump(b, open(d + '/120000-abc123.json', 'w'))
PY
check "digest LOAD ANALYSIS calls the busy page CPU-bound, the far site NETWORK-bound and the 2500-request page SHIELDS-heavy" 'python3 -B -I "$D/tools/diag_digest.py" --dir "$T/ld4/diag" > "$T/ld4/out.txt"; grep -E "busy.example.com.*CPU-bound" "$T/ld4/out.txt" && grep -E "far.example.net.*NETWORK-bound" "$T/ld4/out.txt" && grep -E "huge.example.org.*SHIELDS-heavy" "$T/ld4/out.txt"'
check "digest LOAD ANALYSIS leaves out a load the person looked away from and prints the Shields A/B and the cost per request" 'grep -q "busy.example.com  *3 loads" "$T/ld4/out.txt" && grep -q "Shields A/B: up 24.0 s (3 loads) vs down 12.0 s (2 loads)" "$T/ld4/out.txt" && grep -q "Shields cost per request.*1.63 ms" "$T/ld4/out.txt" && grep -q "Sends: 1 automatic" "$T/ld4/out.txt" && grep -q "slowcdn.example.org (xhr) x3" "$T/ld4/out.txt"'
check "digest LOAD ANALYSIS says plainly when there are no timing lines yet" 'python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "no .page timing. lines yet"'

# ---------------------------------------------------------------- YL1b: the digest tells the app's own cold start from the owner's own time and from claude.ai's heavy cold load (synthetic)
TY="$T/yl1b/diag/$(date -u +%F)"; mkdir -p "$TY"
python3 -I - "$TY" <<'PY'
import json, sys, datetime
d = sys.argv[1]
ev = []
def run(host, marks, typed=None, home=False):
    ev.append('+0.2s run start utc=2026-12-03T00:00:00Z build=0.3.0-alpha999 code=999')
    if not home:
        ev.append('+0.4s tabs early-cover %s' % host); ev.append('+0.5s engine warm-start %s' % host)
    for name, ms in marks:
        ev.append('+%.3fs start %s cold %d ms' % (ms / 1000.0 - 0.1, name, ms))
        if typed is not None and name == 'runtime':
            ev.append('+%.3fs win typing-mode true' % typed)
# 1: claude.ai restored by the app, nothing typed: 20 s to the first paint (counted, claude.ai)
run('claude.ai', [('frame', 600), ('look', 800), ('runtime', 1000), ('open', 1050), ('stop', 3000), ('paint', 20000)])
# 2: github.com restored by the app, nothing typed: 6 s (counted, other pages)
run('github.com', [('frame', 500), ('look', 700), ('runtime', 900), ('open', 950), ('stop', 2500), ('paint', 6000)])
# 3: the app started on Home and the owner chose a page 12 s later: NOT the app's own time
run('x', [('frame', 600), ('runtime', 1000), ('open', 12000), ('stop', 12500), ('paint', 17000)], typed=3.0, home=True)
# 4: restored github.com but the owner began typing at 2 s, before the first paint: NOT counted
run('github.com', [('frame', 500), ('runtime', 900), ('open', 950), ('stop', 2500), ('paint', 9000)], typed=2.0)
now = datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')
b = {'v': 3, 'install': 'abc123', 'app': '0.3.0-alpha999', 'code': 999, 'android': 29, 'model': '711', 'at': now, 'dropped': 0, 'thinned': 0, 'settings': {}, 'kinds': {}, 'sites': [], 'advice': [],
     'device': {'coldPaint': 18138}, 'snapshot': ['Kestrel diagnostics'], 'events': ev}
json.dump(b, open(d + '/130000-abc123.json', 'w'))
PY
python3 -B -I "$D/tools/diag_digest.py" --dir "$T/yl1b/diag" > "$T/yl1b/out.txt" 2>&1
check "digest YL1b: the cold start to the first paint of claude.ai is its own line (20 s, not mixed with other pages)" 'grep -E "cold start to first paint, claude.ai +20000 ms" "$T/yl1b/out.txt"'
check "digest YL1b: other pages are their own line (6 s) and the owner typing or choosing a page is left out" 'grep -E "cold start to first paint, other pages +6000 ms" "$T/yl1b/out.txt" && grep -q "2 of 4 cold starts are not counted above" "$T/yl1b/out.txt"'
check "digest YL1b: the first picture (the last look) has a line of its own" 'grep -E "cold start to first picture \(median\) +[78]00 ms" "$T/yl1b/out.txt"'

# ---------------------------------------------------------------- YL1c: the digest reads the CPU clocks appended to the cpu busy lines (synthetic)
for K in yl1c yl1c2; do mkdir -p "$T/$K/diag/$(date -u +%F)"; done
python3 -I - "$T/yl1c/diag/$(date -u +%F)" "$T/yl1c2/diag/$(date -u +%F)" <<'PY'
import json, sys, datetime
now = datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')
def write(d, ev):
    b = {'v': 3, 'install': 'abc123', 'app': '0.3.0-alpha999', 'code': 999, 'android': 29, 'model': '711', 'at': now, 'dropped': 0, 'thinned': 0, 'settings': {}, 'kinds': {}, 'sites': [], 'advice': [],
         'device': {}, 'snapshot': ['Kestrel diagnostics'], 'events': ev}
    json.dump(b, open(d + '/140000-abc123.json', 'w'))
write(sys.argv[1], [
    '+10.000s cpu busy tab 99 % [GeckoMain 90, DOM Worker 5] | sys load 3.50 run 4 | clocks 1500/1500/1500/1500 of 2000 MHz',
    '+50.000s cpu busy tab 99 % [GeckoMain 95] | sys load 3.90 run 5 | clocks 2000/2000/2000/2000 of 2000 MHz',
    '+90.000s cpu busy parent 80 % [main 60] | sys load 2.00 run 3 | clocks 600/?/600/600 of 2000 MHz',
    '+120.000s cpu busy tab 90 % [GeckoMain 80] | sys load 1.00 run 2',
    '+150.000s cpu busy tab 95 % [GeckoMain 70] | sys load 2.50 run 3 | clocks unreadable'])
write(sys.argv[2], [
    '+10.000s cpu busy tab 99 % [GeckoMain 90] | sys load 3.50 run 4 | clocks unreadable',
    '+50.000s cpu busy tab 99 % [GeckoMain 95] | clocks unreadable'])
PY
python3 -B -I "$D/tools/diag_digest.py" --dir "$T/yl1c/diag" > "$T/yl1c/out.txt" 2>&1
python3 -B -I "$D/tools/diag_digest.py" --dir "$T/yl1c2/diag" > "$T/yl1c2/out.txt" 2>&1
check "digest YL1c: the median share of the top clock at the busy moments (fastest core: 75, 100, 30 -> 75 %, WATCH)" 'grep -E "WATCH +CPU clock at busy moments.* 75 %" "$T/yl1c/out.txt"'
check "digest YL1c: says how many busy moments had clocks, how many were unreadable, the top clock and the slowest moment" 'grep -E "3 busy moment.s. with clocks .1 unreadable.; the chip tops out at 2000 MHz; slowest busy moment 30 %" "$T/yl1c/out.txt"'
check "digest YL1c: the run-queue line still reads the busy lines that now end in clocks (5 readings with a run queue, 1 with 5 or more)" 'grep -E "median 3, most 5, 1 of 5 with 5 or more" "$T/yl1c/out.txt"'
check "digest YL1c: a tablet that does not let the app read the cpufreq files is said plainly, not guessed" 'grep -E "all 2 readings unreadable" "$T/yl1c2/out.txt"'
check "digest YL1c: without any clocks line the digest says they are not there yet" 'python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "CPU clocks at the busy moments: no readings yet"'

# ---------------------------------------------------------------- YL2: the digest reads the engine's accessibility lines, the clock at scroll starts and the new A/B keys (synthetic)
for K in yl2 yl2b; do mkdir -p "$T/$K/diag/$(date -u +%F)"; done
python3 -I - "$T/yl2/diag/$(date -u +%F)" "$T/yl2b/diag/$(date -u +%F)" <<'PY'
import json, sys, datetime
now = datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')
def write(d, ev, settings, device):
    b = {'v': 3, 'install': 'abc123', 'app': '0.3.0-alpha999', 'code': 999, 'android': 29, 'model': '711', 'at': now, 'dropped': 0, 'thinned': 0, 'settings': settings, 'kinds': {}, 'sites': [], 'advice': [],
         'device': device, 'snapshot': ['Kestrel diagnostics'], 'events': ev}
    json.dump(b, open(d + '/150000-abc123.json', 'w'))
write(sys.argv[1], [
    '+20.000s engine a11y mode=auto 2 accessibility services on (all event types: 2, may read window content: 2, speak or braille: 0), screen reader (touch exploration): no -> engine accessibility OFF (accessibility.force_disabled=1)',
    '+40.000s engine a11y steady: the engine ran with its accessibility off and drew for 15 s',
    '+95.000s engine a11y a service switched on while the browser runs; engine accessibility stays off (the preference was in force at the start)'],
    {'a11y_engine': 'off'},
    {'scrollClkN': 6, 'scrollClkStart': 900, 'scrollClkLater': 1400, 'scrollClkSlow': 4, 'scrollClkTop': 2001, 'scrollClkOnN': 3, 'scrollClkOnStart': 2001, 'scrollClkOnLater': 2001, 'scrollClkOnSlow': 0, 'scrollBoostRuns': 3, 'scrollBoostSec': 12})
write(sys.argv[2], [
    '+20.000s engine a11y gave up: two starts in a row with the engine accessibility switched off did not settle, so it was put back to Always on (the engine decides by itself again)'],
    {'a11y_engine': 'on'}, {})
PY
python3 -B -I "$D/tools/diag_digest.py" --dir "$T/yl2/diag" > "$T/yl2/out.txt" 2>&1
python3 -B -I "$D/tools/diag_digest.py" --dir "$T/yl2b/diag" > "$T/yl2b/out.txt" 2>&1
check "digest YL2: reads the upload's a11y_engine word and counts the steady start" 'grep -E "engine accessibility .alpha125\+.: uploads say off x1; 1 steady start.s., 0 give-up.s." "$T/yl2/out.txt"'
check "digest YL2: shows the engine line itself (counts, never a name)" 'grep -E "last line: mode=auto 2 accessibility services on .* engine accessibility OFF" "$T/yl2/out.txt"'
check "digest AX1c: a helper service switched on or off while the browser was in front is counted (alpha126), and does not replace the engine line" 'grep -E "1 time.s. a helper service was switched on or off while the browser was in front" "$T/yl2/out.txt" && grep -E "last line: mode=auto" "$T/yl2/out.txt"'
check "digest YL2: a give-up of the safety net is called out so the start problem is read first" 'grep -E "1 give-up.s. \(the safety net put the choice back to Always on" "$T/yl2b/out.txt"'
check "digest YL2: the clock at the start of a scroll, experiment off and on, with what the experiment cost" 'grep -E "clock at the start of a scroll .*off = 6 scrolls, 900 MHz at the first move, 1400 MHz 300 ms later, 4 started under 60 % of the top clock .2001 MHz" "$T/yl2/out.txt" && grep -E "experiment ON = 3 scrolls, 2001 MHz at the first move.*ran 3 time.s., 12 s in all" "$T/yl2/out.txt"'
check "digest YL2: without any line or number it says they are not there yet (alpha125 adds them)" 'python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "engine accessibility: no lines yet" && python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "clock at the start of a scroll: no readings yet"'

# ---------------------------------------------------------------- VD1: the digest's VIDEO PROBLEMS by site from the `video gate|codec-no|error` lines (synthetic)
TV="$T/vd1/diag/$(date -u +%F)"; mkdir -p "$TV"
python3 -I - "$TV" <<'PY'
import json, sys, datetime
d = sys.argv[1]
ev = ['+50.0s video gate reels.example.com held=0 kept=6 refused=14 opened=0 frame=top rule=on',
      '+51.0s video gate reels.example.com held=2 kept=0 refused=3 opened=0 frame=top rule=on',
      '+60.0s video codec-no sixty.example.org size=0 mode=0 fps=4 last=avc_60fps',
      '+61.0s video error sixty.example.org code=4 net=3 ready=0 src=blob frame=top el=v',
      '+70.0s video gate exempt.example.net held=0 kept=0 refused=2 opened=0 frame=top rule=off-for-site',
      '+71.0s video error exempt.example.net code=2 net=3 ready=0 src=http frame=top el=v',
      '+75.0s video error stuck.example.net code=99 net=2 ready=0 src=blob frame=top el=v paused=1 buf=0',
      '+78.0s win typing-address keys=20 avg=180ms worst=900ms over100=12',
      '+79.0s win typing-page keys=30 avg=20ms worst=60ms over150=0 frame=top resp=250ms respworst=900ms resp150=12',
      '+80.0s filepick picked type=image/png kb=811 size=600x973 decodes=1 ext=1 freeMb=300',
      '+81.0s filepick picked type=image/png kb=0 size=0x0 decodes=0 ext=1 freeMb=40',
      '+82.0s filepick page-got host=claude.ai n=1 type=image/png kb=119 bytes=png decode=ok 600x1024 canvas=flat reencode=ok(40kb) 55ms',
      '+83.0s filepick page-got host=claude.ai n=1 type=image/png kb=119 bytes=png decode=ok 600x1024 canvas=ok reencode=ok(40kb) 60ms',
      '+84.0s back press kind=cache dir=back loc=200 show=3400 paint=1600 y=991/5858 MISSED to=shop.example left=refused-loading',
      '+85.0s back press kind=other dir=back loc=30 show=-1 paint=-1 y=- to=app.example left=?',
      '+86.0s sec cert-error host=bad.example code=-2147483648',
      '+87.0s sec https-upgraded host=shop.example',
      '+88.0s sec popup-blocked kind=window host=shop.example',
      '+89.0s sec perm-asked kind=location host=map.example',
      '+90.0s tabs switch-done tab=3 kind=live first-frame=300ms',
      '+90.5s mem trim level=80 avail=442MB thr=144MB low=false trim=80@0s',
      '+90.6s mem trim level=15 avail=250MB thr=144MB low=false trim=15@0s',
      '+90.7s mem trim-held level=80 avail=442MB why=442 MB available: a false alarm',
      '+90.8s mem trim-sent level=15 avail=250MB why=only 250 MB available',
      '+91.0s page timing host=shop.example nt=0 dns=1 con=1 tls=1 fb=300 ttfb=200 fcp=1800 lcp=1900 dcl=2500 load=4000 rn=20 rc=5 kb=100 r1=0 r3=0 rsum=900 h2=10 h1=0 h3=0 js=5 css=2 img=3 xhr=2 oth=1 lag=100/200/3 nodes=300 scr=5 fr=0 rd=0 hid=0 pt=0 at=7000 fm=150/6/1/120 | shields=up',
      '+92.0s page timing host=shop.example nt=0 dns=1 con=1 tls=1 fb=300 ttfb=200 fcp=1800 lcp=1900 dcl=2500 load=4000 rn=20 rc=5 kb=100 r1=0 r3=0 rsum=900 h2=10 h1=0 h3=0 js=5 css=2 img=3 xhr=2 oth=1 lag=100/200/3 nodes=300 scr=5 fr=0 rd=0 hid=0 pt=0 at=7000 fm=100/20/4/400 | shields=up',
      '+93.0s page timing host=gate.example nt=0 dns=1 con=1 tls=1 fb=300 ttfb=200 fcp=-1 lcp=-1 dcl=2500 load=4000 rn=10 rc=1 kb=100 r1=0 r3=0 rsum=900 h2=5 h1=0 h3=0 js=3 css=1 img=1 xhr=1 oth=0 lag=500/900/9 nodes=30 scr=3 fr=0 rd=0 hid=0 pt=1 at=15000 ch=1 chs=14000 | shields=up']
now = datetime.datetime.now(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')
b = {'v': 3, 'install': 'abc123', 'app': '0.3.0-alpha87', 'code': 188, 'android': 29, 'model': '711', 'at': now, 'dropped': 0, 'thinned': 0, 'settings': {}, 'kinds': {}, 'sites': [], 'advice': [],
     'device': {'manualSend': 0}, 'snapshot': ['Kestrel diagnostics', 'Counters: videoclips.deco.bar=3 videoclips.deco.cap=5 videoclips.deco.off=9 videoclips.deco.back=4'], 'events': ev}
json.dump(b, open(d + '/120000-abc123.json', 'w'))
PY
check "digest VIDEO PROBLEMS names the site the press-to-play rule held back and points at the per-site switch" 'python3 -B -I "$D/tools/diag_digest.py" --dir "$T/vd1/diag" > "$T/vd1/out.txt"; grep -E "reels.example.com .*held 2, kept 6, refused 17" "$T/vd1/out.txt" && grep -q "cause 1: the press-to-play rule held/refused videos here" "$T/vd1/out.txt"'
check "digest VIDEO PROBLEMS ties a refused frame rate plus a failed element to the format policy, and says the rule is not the cause where the site was exempt" 'grep -q "cause 3: the format policy said no (size 0, H.264-only 0, 30 fps 4, last avc_60fps)" "$T/vd1/out.txt" && grep -q "the rule was OFF for this site and elements still failed" "$T/vd1/out.txt" && grep -q "code 2 http: network error" "$T/vd1/out.txt"'
check "digest VIDEO PROBLEMS says what an element stuck loading with no error means" 'grep -q "stuck.example.net" "$T/vd1/out.txt" && grep -q "never got data, with no error" "$T/vd1/out.txt"'
check "digest TYPING LATENCY calls the slow address bar slow and the quick page fine and says how to read it" 'grep -q "address bar / Home field (the app) .*20 keys, mean 180 ms, worst 900 ms -> SLOW" "$T/vd1/out.txt" && grep -q "page fields (the page and the engine) .*30 keys, mean 20 ms, worst 60 ms -> fine" "$T/vd1/out.txt" && grep -q "Reading it: slow in the ADDRESS BAR" "$T/vd1/out.txt" && grep -q "page RESPONSE (key to the next frame) .*30 keys, mean 250 ms, worst 900 ms, 12 waited 150 ms or more -> SLOW" "$T/vd1/out.txt"'
check "digest FILE PICKS counts the empty file and the unreadable picture and blames the file, not the page" 'grep -q "FILE PICKS.*2 file" "$T/vd1/out.txt" && grep -q "empty files 1, pictures Android cannot read 1" "$T/vd1/out.txt" && grep -q "the FILE or the tablet is a cause" "$T/vd1/out.txt"'
check "digest FILE PICKS names what the PAGE received and which side is at fault (a flat canvas = the engine; a good picture = claude.ai)" 'grep -q "what the PAGE received.*2 attach" "$T/vd1/out.txt" && grep -q "canvas refused or returned a blank / flat picture" "$T/vd1/out.txt" && grep -q "the file and the engine are fine: claude.ai" "$T/vd1/out.txt"'
check "digest FOCUS REPORT prints the page frame cadence and the bot-check time (PERF17c, PERF17d)" 'grep -q "PAGE ANIMATION: late frames" "$T/vd1/out.txt" && grep -q "frame callbacks a second after the load" "$T/vd1/out.txt" && grep -q "bot checks: 1 full-page (left after a median 15.0 s" "$T/vd1/out.txt" && grep -q "full-page bot check: time on the page" "$T/vd1/out.txt"'
check "digest FOCUS REPORT counts Android's critical memory signals and what the gate held (PERF20)" 'grep -q "memory signals: Android sent 2 critical ones" "$T/vd1/out.txt" && grep -q "the gate (alpha101+): 1 held as false alarms, 1 passed on" "$T/vd1/out.txt"'
check "digest FOCUS REPORT counts what the decorative clip limiter did (PERF21)" 'grep -q "decorative page clips (alpha102+): no bar on 3 taps, 5 parked for being too many, 9 parked out of sight, 4 played again" "$T/vd1/out.txt"'
check "digest BACK counts the presses by kind, the missed place and what the engine said when the page was left (PERF13)" 'grep -q "== BACK .*2 press" "$T/vd1/out.txt" && grep -q "kinds: cache x1, other x1" "$T/vd1/out.txt" && grep -q "place missed 1 of 1 measured" "$T/vd1/out.txt" && grep -q "refused-loading x1" "$T/vd1/out.txt" && grep -q "left before they finished loading" "$T/vd1/out.txt"'
check "digest FOCUS REPORT has the five areas and counts the security lines (PERF16)" 'grep -q "FOCUS REPORT" "$T/vd1/out.txt" && grep -q "1. SPEED OF THE APP" "$T/vd1/out.txt" && grep -q "2. PAGE LOADING SPEED" "$T/vd1/out.txt" && grep -q "3. VIDEO PLAYBACK" "$T/vd1/out.txt" && grep -q "4. PAGE COMPATIBILITY" "$T/vd1/out.txt" && grep -q "5. PRIVACY AND SECURITY" "$T/vd1/out.txt" && grep -q "addresses upgraded to https: 1" "$T/vd1/out.txt" && grep -q "certificate errors: 1" "$T/vd1/out.txt" && grep -q "permission questions from pages: location x1" "$T/vd1/out.txt" && grep -q "pop-ups and forced redirects blocked: 1" "$T/vd1/out.txt"'
check "digest FILE PICKS says plainly when there are no picked-file lines yet" 'python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "no .filepick picked. lines yet"'
check "digest VIDEO PROBLEMS says plainly when there are no video lines yet" 'python3 -B -I "$D/tools/diag_digest.py" --dir "$T/diag" | grep -q "no .video gate|codec-no|error. lines yet"'

# ---- ND1d: the profile reader (tools/profile_digest.py) reads synthetic Gecko profiles in both layouts the format has had; the digest has the SELF-CHECKS / KILLS sections and the newest-build advice
check "profile_digest reads synthetic profiles (schema rows and columns, gzip and plain, nested processes) and says where the time went (ND1d)" 'python3 -B -I "$D/tools/test_profile_digest.py"'
check "profile_ab decides Lighter motion style A/B runs by the written rule: gain beyond the noise in both primary numbers and in the neighbouring pairs, else not proven (VF2i-3)" 'python3 -B -I "$D/tools/test_profile_ab.py"'
# fixed-date fixtures (2026-11-27) read with --days 3650: the default window is the last 14 days, so these three went red by the calendar alone on 2026-12-12 (HWA1d)
check "digest SELF-CHECKS fails on a line that says must be 0 with a number above 0, and KILLS separates away from in front (ND1)" 'mkdir -p "$T/nd1/diag/2026-11-27" && python3 -I - "$T/nd1/diag/2026-11-27/051742-aaaaaaaaaaaa.json" <<PYEOF
import json, sys
open(sys.argv[1], "w").write(json.dumps({"v": 3, "install": "aaaaaaaaaaaa", "app": "0.3.0-alpha109", "code": 210, "android": 29, "model": "x", "at": "2026-11-27T05:17:42Z", "dropped": 0, "thinned": 0,
  "snapshot": ["Tab previews: 2 tabs, 1 with a preview, 1 for the WRONG page (must be 0); late pictures thrown away: 0"],
  "events": ["+10.0s life stop", "+20.0s gecko onKill claude.ai", "+20.1s gecko recover-after-kill n=1 state=true current=true avail=900MB thr=144MB low=false trim=80@2s claude.ai", "+30.0s life resume", "+40.0s gecko onKill example.org", "+40.1s gecko recover-after-kill n=1 state=true current=true avail=600MB thr=144MB low=false trim=5@30s example.org"],
  "settings": {}, "device": {}, "kinds": {}, "sites": [], "advice": []}))
PYEOF
python3 -B -I "$D/tools/diag_digest.py" --dir "$T/nd1/diag" --days 3650 > "$T/nd1/out.txt"; grep -q "FAILED .*Tab previews: 2 tabs, 1 with a preview, 1 for the WRONG page" "$T/nd1/out.txt" && grep -q "2 content-process kill(s): 1 while the app was away, 1 with the app in front" "$T/nd1/out.txt"'

check "digest KILLS does not count the task being swiped away as a memory kill (ND3d)" 'mkdir -p "$T/nd3/diag/2026-11-27" && python3 -I - "$T/nd3/diag/2026-11-27/205115-aaaaaaaaaaaa.json" <<PYEOF
import json, sys
open(sys.argv[1], "w").write(json.dumps({"v": 3, "install": "aaaaaaaaaaaa", "app": "0.3.0-alpha112", "code": 213, "android": 29, "model": "x", "at": "2026-11-27T20:51:15Z", "dropped": 0, "thinned": 0,
  "snapshot": [], "events": ["+10.0s life stop", "+20.0s gecko onKill h2.nexus", "+20.01s gecko kill-away held=true", "+20.02s gecko recover-after-kill n=1 state=true current=true avail=1300MB thr=144MB low=false trim=20@134s h2.nexus", "+20.05s gecko onKill claude.ai", "+20.06s gecko kill-away held=true", "+20.2s life destroy finishing=true",
             "+0.5s run start utc=2026-11-27T21:00:00Z build=0.3.0-alpha112 code=213", "+30.0s life stop", "+900.0s gecko onKill claude.ai", "+900.01s gecko kill-away held=true", "+900.02s gecko recover-after-kill n=1 state=true current=true avail=1100MB thr=144MB low=false trim=20@870s claude.ai"],
  "settings": {}, "device": {}, "kinds": {}, "sites": [], "advice": []}))
PYEOF
python3 -B -I "$D/tools/diag_digest.py" --dir "$T/nd3/diag" --days 3650 > "$T/nd3/out.txt"; grep -q "1 content-process kill(s): 1 while the app was away, 0 with the app in front; the newest builds said it themselves 1 time(s), 1 of them while keep-ready was holding" "$T/nd3/out.txt" && grep -q "2 more engine .kill(s). came with the app being swiped away" "$T/nd3/out.txt"'

check "digest HEAVY PAGES BY BUILD splits warm from cold full loads per build (ND3e)" 'mkdir -p "$T/nd3e/diag/2026-11-27" && python3 -I - "$T/nd3e/diag/2026-11-27/205115-aaaaaaaaaaaa.json" <<PYEOF
import json, sys
open(sys.argv[1], "w").write(json.dumps({"v": 3, "install": "aaaaaaaaaaaa", "app": "0.3.0-alpha112", "code": 213, "android": 29, "model": "x", "at": "2026-11-27T20:51:15Z", "dropped": 0, "thinned": 0,
  "snapshot": [], "events": ["+0.5s run start utc=2026-11-27T18:00:00Z build=0.3.0-alpha111 code=212",
    "+30.0s page timing host=claude.ai nt=2 fb=100 ttfb=50 fcp=12000 lcp=20000 dcl=9000 load=25000 rn=1200 rc=1100 kb=100 js=1000 css=2",
    "+0.5s run start utc=2026-11-27T19:00:00Z build=0.3.0-alpha112 code=213",
    "+40.0s page timing host=claude.ai nt=2 fb=100 ttfb=50 fcp=17000 lcp=30000 dcl=9000 load=41000 rn=1300 rc=17 kb=13000 js=1000 css=2",
    "+90.0s page timing host=claude.ai nt=2 fb=100 ttfb=50 fcp=300 lcp=300 dcl=100 load=500 rn=20 rc=10 kb=10 js=2 css=2"],
  "settings": {}, "device": {}, "kinds": {}, "sites": [], "advice": []}))
PYEOF
python3 -B -I "$D/tools/diag_digest.py" --dir "$T/nd3e/diag" --days 3650 > "$T/nd3e/out.txt"; grep -q "alpha111 .*warm 1: first paint 12.0 s, load 25.0 s .*| cold none" "$T/nd3e/out.txt" && grep -q "alpha112 .*warm none .*| cold 1: first paint 17.0 s, load 41.0 s" "$T/nd3e/out.txt"'

echo "handoff self-test: $PASS passed, $FAIL failed"
[ "$FAIL" -eq 0 ]
