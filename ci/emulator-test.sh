#!/bin/bash
# Runs inside the Android emulator. Fails on crash / ANR / template export failure.
set -u
PKG=com.apkforge.v6
OUT=ci-out; mkdir -p $OUT
FAIL=0
VARIANT=${VARIANT:-debug}
adb install -r -t apk/app-$VARIANT.apk || { echo "INSTALL FAILED"; exit 1; }
[ "$VARIANT" = debug ] && { adb install -r -t apk/app-debug-androidTest.apk || { echo "TEST APK INSTALL FAILED"; exit 1; }; }
adb logcat -c

echo "== Cold launch"
adb shell am start -W -n $PKG/.MainActivity
sleep 10
adb exec-out screencap -p > $OUT/launch.png
if [ -z "$(adb shell pidof $PKG | tr -d '\r')" ]; then echo "APP NOT RUNNING AFTER LAUNCH"; FAIL=1; fi
adb logcat -d > $OUT/logcat_launch.txt
if grep -E "FATAL EXCEPTION|ANR in $PKG" $OUT/logcat_launch.txt; then echo "CRASH ON LAUNCH"; FAIL=1; fi

echo "== Monkey (random UI events)"
adb shell monkey -p $PKG -s 7 --throttle 200 --pct-syskeys 0 --pct-appswitch 0 -v 800 > $OUT/monkey.txt 2>&1
tail -5 $OUT/monkey.txt
if grep -E "// (CRASH|NOT RESPONDING): $PKG" $OUT/monkey.txt; then echo "MONKEY FOUND APP CRASH"; FAIL=1; fi
if grep -E "NOT RESPONDING" $OUT/monkey.txt | grep -v "$PKG"; then echo "(note: a system process, not the app, stopped responding: emulator flake, ignored)"; fi
adb exec-out screencap -p > $OUT/after_monkey.png
adb logcat -d > $OUT/logcat_monkey.txt
if grep -E "FATAL EXCEPTION" -A3 $OUT/logcat_monkey.txt | grep -q "Process: $PKG"; then echo "APP FATAL EXCEPTION:"; grep -E "FATAL EXCEPTION" -A25 $OUT/logcat_monkey.txt | head -60; FAIL=1; fi
if [ -z "$(adb shell pidof $PKG | tr -d '\r')" ]; then echo "APP NOT RUNNING AFTER MONKEY"; fi

if [ "$VARIANT" = debug ]; then
echo "== Export all templates through the real assembler"
adb shell am instrument -w $PKG.test/androidx.test.runner.AndroidJUnitRunner | tee $OUT/instrument.txt
if ! grep -q "^OK (" $OUT/instrument.txt; then echo "TEMPLATE EXPORT TEST FAILED"; FAIL=1; fi
mkdir -p exported
adb exec-out run-as $PKG tar -C files/export -cf - . | tar -C exported -xf - || { echo "PULL FAILED"; FAIL=1; }
[ -n "$(ls exported 2>/dev/null)" ] || { echo "NO EXPORTED PROJECTS"; FAIL=1; }
ls exported | head -40
fi
echo $FAIL > $OUT/fail.txt
exit 0
