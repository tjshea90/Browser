#!/bin/bash
# resources for the harness: aapt2 (Ubuntu package) against Robolectric's Android 10 framework
set -e
R=${1:-/home/claude/browser}; O=/home/user/work/harness/res-out; mkdir -p $O/java $O/testres/com/android/tools; J=/home/user/work/dl/android-all-14.jar
rm -f $O/res.zip; aapt2 compile --dir $R/app/src/main/res -o $O/res.zip
sed 's/<manifest /<manifest package="app.kestrel.browser" /' $R/app/src/main/AndroidManifest.xml > $O/AndroidManifest.xml
aapt2 link -o $O/app.apk -I $J --manifest $O/AndroidManifest.xml --java $O/java --custom-package app.kestrel.browser --min-sdk-version 29 --target-sdk-version 36 --version-code 2 --version-name 0.1.1 --rename-manifest-package app.kestrel.browser.debug -A $R/app/src/main/assets $O/res.zip --auto-add-overlay
cat > $O/testres/com/android/tools/test_config.properties <<X
android_merged_assets=$R/app/src/main/assets
android_merged_manifest=$O/AndroidManifest.xml
android_custom_package=app.kestrel.browser
android_resource_apk=$O/app.apk
X
ls -la $O
