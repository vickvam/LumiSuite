#!/bin/bash
set -x
P=com.vickvam.lumitube; mkdir -p shots; adb logcat -c
chmod +x gradlew; timeout 900 ./gradlew --console=plain :app:connectedDebugAndroidTest 2>&1 | grep -vE "^> Task" | tail -60 > uji.txt; find app/build -name "logcat*Test*" -exec grep -h "LUMI" {} + >> uji.txt
grep -rhE "<testcase|<failure" app/build/outputs/androidTest-results --include=*.xml | cut -c1-240 >> uji.txt; cat uji.txt
cp uji.txt shots/ 2>/dev/null
adb logcat -d -b crash > shots/crash.txt; adb logcat -d -b all | grep "ANR in $P" > shots/macet.txt
# closed by itself, or stuck: that fails the run, and isn't only written down
if grep -q "Process: $P" shots/crash.txt || [ -s shots/macet.txt ] || ! grep -q 'name="refusalNeverHoldsTheScreen' uji.txt || grep -A1 'name="refusalNeverHoldsTheScreen' uji.txt | grep -q "<failure"; then echo "::error::aplikasi tertutup sendiri atau macet"; grep -A12 "Process: $P" shots/crash.txt; cat shots/macet.txt; exit 1; fi
