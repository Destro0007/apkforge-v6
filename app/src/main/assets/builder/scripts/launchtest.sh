#!/usr/bin/env bash
# usage: launchtest.sh <apk> <outdir>  -> writes result.txt (first line PASS/FAIL) and shot.png
APK="$1"; OUT="$2"; mkdir -p "$OUT"; R="$OUT/result.txt"
AAPT=$(ls "$ANDROID_HOME"/build-tools/*/aapt | tail -1)
PKG=$($AAPT dump badging "$APK" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")
adb logcat -c
adb install -r "$APK" >/dev/null 2>&1 || { echo "FAIL: APK did not install" > "$R"; exit 0; }
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; sleep 7
adb exec-out screencap -p > "$OUT/shot.png"; convert "$OUT/shot.png" -resize 360x "$OUT/shot.png" 2>/dev/null
FG=$(adb shell dumpsys window | grep -c "mCurrentFocus.*$PKG")
adb shell monkey -p "$PKG" --throttle 100 -s 11 300 >/dev/null 2>&1
CR=$(adb logcat -d | grep -E "FATAL EXCEPTION|ANR in $PKG" | head -3)
if [ -n "$CR" ]; then { echo "FAIL: app crashed while running"; echo "$CR" | cut -c1-200; } > "$R"
elif [ "$FG" = "0" ]; then echo "FAIL: app did not open on screen" > "$R"
else echo "PASS: app installed, opened, and survived 300 random taps with no crash" > "$R"; fi
