#!/usr/bin/env bash
# check-gecko-prefs.sh - every preference named in geckoapp/src/main/assets/gecko-prefs.txt must EXIST in the bundled GeckoView.
# A pref that the engine no longer knows is a silent no-op (16 popular names are already gone in GeckoView 160), so CI fails the Kestrel G build instead.
# Needs the GeckoView AAR in the Gradle cache (any geckoapp build puts it there). Reads the engine's strings only; runs no engine code.
#   bash tools/check-gecko-prefs.sh            exit 0 = all names found
set -uo pipefail
D="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"; cd "$D" || exit 1
# the engine the build PINS (geckoapp/build.gradle.kts geckoVersion), not whichever version the Gradle cache happens to hold first (a bump leaves the old AAR there too)
PIN="$(sed -n 's/^val geckoVersion = "\([^"]*\)".*/\1/p' geckoapp/build.gradle.kts | head -1)"
AAR="$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1/org.mozilla.geckoview" -name "geckoview-armeabi-v7a-${PIN:-*}.aar" 2>/dev/null | head -1)"
[ -n "$AAR" ] || { echo "  note  no GeckoView AAR in the Gradle cache yet - build :geckoapp first"; exit 2; }
W="$(mktemp -d)"; trap 'rm -rf "$W"' EXIT
unzip -q -o "$AAR" 'jni/armeabi-v7a/libxul.so' 'assets/omni.ja' -d "$W/aar" || { echo "  FAIL  could not unpack $AAR"; exit 1; }
mkdir -p "$W/omni" && unzip -q -o "$W/aar/assets/omni.ja" -d "$W/omni" 2>/dev/null
MISSING=0; N=0
while IFS= read -r line; do
  case "$line" in ''|'#'*) continue ;; esac
  name="$(printf '%s' "${line%%=*}" | tr -d ' ')"
  case "$name" in kestrel.*) continue ;; esac
  N=$((N+1))
  if grep -a -q -F -- "$name" "$W/aar/jni/armeabi-v7a/libxul.so" || grep -r -a -q -F -- "$name" "$W/omni" 2>/dev/null; then :; else echo "  MISSING  $name (not in this GeckoView: remove it from gecko-prefs.txt)"; MISSING=$((MISSING+1)); fi
done < geckoapp/src/main/assets/gecko-prefs.txt
# the names the Kotlin code sets or clears LIVE (setGeckoPref / clearGeckoUserPref / the video rule's tri() and triInt() / the proxy's setStringPref and setIntPref) are held to the same rule
# (AUD7 N13: triInt, setStringPref and setIntPref used to slip past this check)
while IFS= read -r name; do
  [ -n "$name" ] || continue
  N=$((N+1))
  if grep -a -q -F -- "$name" "$W/aar/jni/armeabi-v7a/libxul.so" || grep -r -a -q -F -- "$name" "$W/omni" 2>/dev/null; then :; else echo "  MISSING  $name (set live from the Kotlin code, but not in this GeckoView)"; MISSING=$((MISSING+1)); fi
done < <(grep -rhoE '\b(setGeckoPref|clearGeckoUserPref|tri|triInt|setStringPref|setIntPref|setBoolPref)\("[A-Za-z0-9_.-]+"' geckoapp/src/main/kotlin | sed -E 's/^[A-Za-z]+\("//; s/"$//' | sort -u)
# the prefs GeckoPrefs.kt writes into the config file from the Settings switches (labLines, drawLines: `append("  name: value`) are held to the same rule
while IFS= read -r name; do
  [ -n "$name" ] || continue
  N=$((N+1))
  if grep -a -q -F -- "$name" "$W/aar/jni/armeabi-v7a/libxul.so" || grep -r -a -q -F -- "$name" "$W/omni" 2>/dev/null; then :; else echo "  MISSING  $name (written by GeckoPrefs.kt from a Settings switch, but not in this GeckoView)"; MISSING=$((MISSING+1)); fi
done < <( { grep -hoE 'append\("  [A-Za-z0-9_.-]+:' geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt | sed -E 's/^append\("  //; s/:$//'; grep -hoE '\bline\("[A-Za-z0-9_.-]+"' geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt | sed -E 's/^line\("//; s/"$//'; } | sort -u)   # drawLines writes through line("name", "value") since HWA1d
# the prefs the Network lab experiments override (GeckoPrefs.labOverrides: `add("name=value")`) are held to the same rule
while IFS= read -r name; do
  [ -n "$name" ] || continue
  N=$((N+1))
  if grep -a -q -F -- "$name" "$W/aar/jni/armeabi-v7a/libxul.so" || grep -r -a -q -F -- "$name" "$W/omni" 2>/dev/null; then :; else echo "  MISSING  $name (overridden by GeckoPrefs.labOverrides from a Settings switch, but not in this GeckoView)"; MISSING=$((MISSING+1)); fi
done < <(grep -hoE 'add\("[A-Za-z0-9_.-]+=' geckoapp/src/main/kotlin/app/kestrel/browser/GeckoPrefs.kt | sed -E 's/^add\("//; s/=$//' | sort -u)
# the prefs of the hardware drawing trial (core DrawTrial: `"name" to "value"`) are held to the same rule
while IFS= read -r name; do
  [ -n "$name" ] || continue
  N=$((N+1))
  if grep -a -q -F -- "$name" "$W/aar/jni/armeabi-v7a/libxul.so" || grep -r -a -q -F -- "$name" "$W/omni" 2>/dev/null; then :; else echo "  MISSING  $name (named by core DrawTrial, but not in this GeckoView)"; MISSING=$((MISSING+1)); fi
done < <(grep -hoE '"(gfx|layers)\.[a-z0-9_.-]+" to "' core/src/main/kotlin/app/kestrel/core/gfx/DrawTrial.kt | sed -E 's/^"//; s/" to "$//' | sort -u)
# the engine preferences of the automatic optimizer's experiments (core Catalog: `p("name", "value")` and `Change.Flip("name")`) are held to the same rule
while IFS= read -r name; do
  [ -n "$name" ] || continue
  N=$((N+1))
  if grep -a -q -F -- "$name" "$W/aar/jni/armeabi-v7a/libxul.so" || grep -r -a -q -F -- "$name" "$W/omni" 2>/dev/null; then :; else echo "  MISSING  $name (an Auto-tune experiment names it, but it is not in this GeckoView)"; MISSING=$((MISSING+1)); fi
done < <(grep -hoE '(\bp\("|Change\.Flip\(")[A-Za-z0-9_.-]+' core/src/main/kotlin/app/kestrel/core/optimizer/Catalog.kt | sed -E 's/^(p\("|Change\.Flip\(")//' | sort -u)
# CPF1 F1 (research/CPF1_CLAUDE_PROTON_FREEZE.md section 6): the Shields extension lists the engine's request types itself (SUB_TYPES in background.js: every type except the two frame types) so that a tab
# whose page is Shields-off can get no listener at all. A type the engine adds later and the list lacks would never be judged: compare the list with this engine's own web_request.json.
WR="$(find "$W/omni" -name web_request.json 2>/dev/null | head -1)"
if [ -z "$WR" ]; then echo "  MISSING  web_request.json (the engine's request types) not found in omni.ja"; MISSING=$((MISSING+1))
elif ! python3 -B -I - "$WR" geckoapp/src/main/assets/kestrel-shields/background.js <<'PY'
import json, re, sys
src = open(sys.argv[1], encoding='utf-8').read()
src = '\n'.join(l for l in src.splitlines() if not l.lstrip().startswith('//'))
def find(o):
    if isinstance(o, dict):
        if o.get('id') == 'ResourceType' and 'enum' in o: return o['enum']
        for v in o.values():
            r = find(v)
            if r is not None: return r
    elif isinstance(o, list):
        for v in o:
            r = find(v)
            if r is not None: return r
    return None
enum = find(json.loads(src))
if not enum: print('  MISSING  ResourceType enum in web_request.json'); sys.exit(1)
engine = set(e['name'] if isinstance(e, dict) else e for e in enum) - {'main_frame', 'sub_frame'}
m = re.search(r"var SUB_TYPES = \[([^\]]*)\]", open(sys.argv[2], encoding='utf-8').read())
ours = set(re.findall(r"'([a-z_]+)'", m.group(1))) if m else set()
lack = sorted(engine - ours)
if lack: print('  MISSING  request types of this engine that SUB_TYPES in background.js lacks (they would never be judged): ' + ', '.join(lack)); sys.exit(1)
print('  request types: SUB_TYPES covers all %d sub-resource types of this engine' % len(engine))
PY
then MISSING=$((MISSING+1)); fi
echo "  checked $N pref names against $(basename "$AAR"): $MISSING missing"
[ "$MISSING" -eq 0 ]
