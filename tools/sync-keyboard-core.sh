#!/usr/bin/env bash
# One engine, two apps (owner, 2026-11-17: the Kestrel keyboard must use the Swoop keyboard's improvements and "they should not diverge").
# The glide / typing engine (package app.kestrel.core.input) is DEVELOPED in the public repo tjshea90/Keyboard (core/). This repo carries a vendored copy:
#   core/src/main/kotlin/app/kestrel/core/input/**  and  core/src/test/kotlin/app/kestrel/core/input/**   (never edit them here: edit them in the Keyboard repo)
#   geckoapp/src/main/assets/glide/en.klx + LICENSE.txt   (the shared word list)
# KEYBOARD_PIN records which Keyboard commit the copy is from and the fingerprint of the engine sources.
# Update:  bash tools/sync-keyboard-core.sh <path to a checkout of tjshea90/Keyboard at the commit to take>   then run the tests, commit.
# Check:   bash tools/check-keyboard-core.sh   (fails when the vendored copy differs from the pin: run by tools/test_handoff.sh)
set -euo pipefail
k="${1:?usage: sync-keyboard-core.sh <Keyboard checkout>}"
here="$(cd "$(dirname "$0")/.." && pwd)"
# R44-6 (owner 2026-12-02: "There shouldn't be two different keyboards at all. The browser always uses swoop"): the panel's own keyboard is gone, the vendored engine below is FROZEN (kept only for the
# one-time hand-over of what the old panel keyboard learned). There is nothing to bring in from the Keyboard repo any more.
if grep -q '^mode=swoop-only' "$here/KEYBOARD_PIN" 2>/dev/null; then echo "KEYBOARD_PIN says mode=swoop-only: the browser has no keyboard of its own, nothing to sync"; exit 0; fi
sha="$(git -C "$k" rev-parse HEAD)"
if [ -n "$(git -C "$k" status --porcelain core ime/src/main/assets/glide)" ]; then echo "the Keyboard checkout has uncommitted changes in core/ or the word list: commit and push them there first" >&2; exit 1; fi
rm -rf "$here/core/src/main/kotlin/app/kestrel/core/input" "$here/core/src/test/kotlin/app/kestrel/core/input"
cp -r "$k/core/src/main/kotlin/app/kestrel/core/input" "$here/core/src/main/kotlin/app/kestrel/core/"
cp -r "$k/core/src/test/kotlin/app/kestrel/core/input" "$here/core/src/test/kotlin/app/kestrel/core/"
cp "$k/ime/src/main/assets/glide/en.klx" "$k/ime/src/main/assets/glide/LICENSE.txt" "$here/geckoapp/src/main/assets/glide/"
# the reference numbers of the shape network's parity test (a test resource, so the vendored ShapeNetParityTest runs here as in Swoop)
if [ -f "$k/core/src/test/resources/swipe_reference.bin" ]; then mkdir -p "$here/core/src/test/resources"; cp "$k/core/src/test/resources/swipe_reference.bin" "$here/core/src/test/resources/"; fi
# R40-6 (owner, 2026-11-28: "make the browser app always use the latest version of swoop ... identical at all times"): ONE engine means ONE trained shape network too. Swoop reads glides with it (R30); the mini keyboard must read them the same way.
if [ -f "$k/ime/src/main/assets/glide/swipe_encoder.bin" ]; then
  cp "$k/ime/src/main/assets/glide/swipe_encoder.bin" "$k/ime/src/main/assets/glide/swipe_encoder-LICENSE.txt" "$here/geckoapp/src/main/assets/glide/"
fi
# R44 (owner, 2026-12-02: "swoop and the browser keyboard identical at all times. Identical mirrors. The same app. The same keyboard"): the language model (Swoop alpha20, R42-5) is part of the engine too.
# The SAME file (CC BY-SA 4.0, notice next to it), committed ONCE here; its sha256 is in the pin so the two apps cannot drift. A missing file keeps the earlier behaviour (GlideLexicon.context == null).
if [ -f "$k/ime/src/main/assets/glide/en.klm" ]; then
  cp "$k/ime/src/main/assets/glide/en.klm" "$k/ime/src/main/assets/glide/en.klm-LICENSE.txt" "$here/geckoapp/src/main/assets/glide/"
fi
printf 'keyboard_repo=tjshea90/Keyboard\nkeyboard_commit=%s\nengine_sha256=%s\nword_list_sha256=%s\n' "$sha" "$(bash "$k/tools/core-input-hash.sh" "$k")" "$(sha256sum "$here/geckoapp/src/main/assets/glide/en.klx" | cut -d' ' -f1)" > "$here/KEYBOARD_PIN"
if [ -f "$here/geckoapp/src/main/assets/glide/swipe_encoder.bin" ]; then printf 'shape_sha256=%s\n' "$(sha256sum "$here/geckoapp/src/main/assets/glide/swipe_encoder.bin" | cut -d' ' -f1)" >> "$here/KEYBOARD_PIN"; fi
if [ -f "$here/geckoapp/src/main/assets/glide/en.klm" ]; then printf 'model_sha256=%s\n' "$(sha256sum "$here/geckoapp/src/main/assets/glide/en.klm" | cut -d' ' -f1)" >> "$here/KEYBOARD_PIN"; fi
echo "synced from $sha"; cat "$here/KEYBOARD_PIN"
