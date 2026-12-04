#!/usr/bin/env bash
# Fails when the vendored keyboard engine differs from KEYBOARD_PIN (see tools/sync-keyboard-core.sh).
set -euo pipefail
here="$(cd "$(dirname "$0")/.." && pwd)"
want="$(grep '^engine_sha256=' "$here/KEYBOARD_PIN" | cut -d= -f2)"
wantlist="$(grep '^word_list_sha256=' "$here/KEYBOARD_PIN" | cut -d= -f2)"
base="$here/core/src/main/kotlin/app/kestrel/core"
got="$( ( cd "$base" && find input -type f -name '*.kt' | LC_ALL=C sort | while read -r f; do printf '%s %s\n' "$f" "$(sha256sum "$f" | cut -d' ' -f1)"; done ) | sha256sum | cut -d' ' -f1)"
gotlist="$(sha256sum "$here/geckoapp/src/main/assets/glide/en.klx" | cut -d' ' -f1)"
[ "$got" = "$want" ] || { echo "the keyboard engine in core/input differs from KEYBOARD_PIN: edit it in the Keyboard repo and run tools/sync-keyboard-core.sh" >&2; exit 1; }
[ "$gotlist" = "$wantlist" ] || { echo "the word list differs from KEYBOARD_PIN" >&2; exit 1; }
# R40-6: the trained shape network (when the pin names one) is part of the engine too
wantshape="$(grep '^shape_sha256=' "$here/KEYBOARD_PIN" | cut -d= -f2 || true)"
if [ -n "$wantshape" ]; then
  gotshape="$(sha256sum "$here/geckoapp/src/main/assets/glide/swipe_encoder.bin" 2>/dev/null | cut -d' ' -f1)"
  [ "$gotshape" = "$wantshape" ] || { echo "the shape network differs from KEYBOARD_PIN (or is missing): run tools/sync-keyboard-core.sh" >&2; exit 1; }
fi
# R44: the language model (when the pin names one) is part of the engine too
wantmodel="$(grep '^model_sha256=' "$here/KEYBOARD_PIN" | cut -d= -f2 || true)"
if [ -n "$wantmodel" ]; then
  gotmodel="$(sha256sum "$here/geckoapp/src/main/assets/glide/en.klm" 2>/dev/null | cut -d' ' -f1)"
  [ "$gotmodel" = "$wantmodel" ] || { echo "the language model differs from KEYBOARD_PIN (or is missing): run tools/sync-keyboard-core.sh" >&2; exit 1; }
fi
echo "keyboard engine matches the pin"
