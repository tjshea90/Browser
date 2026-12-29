#!/bin/bash
# copy the app's sources next to the harness (one line is patched: Robolectric's framework jar shows a hidden View.getWindow that hides an outer property)
R=${1:-/home/claude/browser}; W=${2:-/home/user/work/harness}
mkdir -p $W/src/app
rsync -a --delete --exclude DownloadPopup.kt $R/app/src/main/kotlin/ $W/src/app/
sed 's/ev\.y <= window\.top/ev.y <= this@DownloadPopup.window.top/' $R/app/src/main/kotlin/app/kestrel/browser/ui/DownloadPopup.kt > /tmp/dp.$$ 
D=$W/src/app/app/kestrel/browser/ui/DownloadPopup.kt; cmp -s /tmp/dp.$$ $D || cp /tmp/dp.$$ $D; rm /tmp/dp.$$
