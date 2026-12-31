#!/bin/bash
# How loud the equalizer makes music, measured on the phone itself: LoudTest.kt. suara.sh <folder of the APKs>
mkdir -p shots; for a in $(find "$1" -name "app-debug*.apk"); do adb install -r -g "$a"; done; adb logcat -c
adb shell am instrument -w -e class com.vickvam.lumimusic.LoudTest com.vickvam.lumimusic.test/androidx.test.runner.AndroidJUnitRunner | tail -30
adb logcat -d -s KENCANG:I | grep -o "KENCANG .*" | tee shots/suara.txt
