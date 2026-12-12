#!/bin/bash
# Renders the inbox, setup and reader screens at the Manta's size into android/preview/out/*.png.
# Needs Gradle, the Android SDK (as for build.sh) and a network connection.
#   ./preview.sh -Dpreview.post=2   opens the third post in the feed instead of the first.
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-$HOME/Android/Sdk}
BT=$SDK/build-tools/35.0.0
mkdir -p build/config/com/android/tools build/res out
"$BT/aapt2" compile --dir ../res -o build/res/res.zip
"$BT/aapt2" link -I "$SDK/platforms/android-35/android.jar" --manifest ../AndroidManifest.xml -A ../assets -o build/res/base.apk build/res/res.zip
cat > build/config/com/android/tools/test_config.properties <<P
android_merged_manifest=$PWD/../AndroidManifest.xml
android_merged_assets=$PWD/../assets
android_resource_apk=$PWD/build/res/base.apk
android_custom_package=io.github.gofishygo.superstack
P
# A real feed to draw: Substack's own newsletter. It is fetched, not kept in the repository.
[ -e build/sample-feed.xml ] || curl -fsSL -A "Mozilla/5.0" -o build/sample-feed.xml https://on.substack.com/feed
# Robolectric needs these two Android libraries; plain Gradle can't unpack .aar files, so do it here.
for lib in monitor/1.7.2/monitor-1.7.2 annotation/1.0.1/annotation-1.0.1; do
    jar=build/aar/$(basename $lib).jar
    if [ ! -e "$jar" ]; then
        mkdir -p build/aar
        curl -fsSL -o build/aar/tmp.aar "https://dl.google.com/android/maven2/androidx/test/$lib.aar"
        unzip -p build/aar/tmp.aar classes.jar > "$jar"
        rm build/aar/tmp.aar
    fi
done
ANDROID_HOME=$SDK gradle --console=plain -q test "$@"
ls out
