#!/usr/bin/env bash
set -euxo pipefail
mkdir -p demo-output
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant pe.todoenuno.app android.permission.RECORD_AUDIO
adb shell pm grant pe.todoenuno.app android.permission.POST_NOTIFICATIONS || true
adb shell settings put system screen_off_timeout 600000
adb shell am start -a android.intent.action.VIEW -d 'todoenuno://tool/recorder' -p pe.todoenuno.app
sleep 5
adb shell input tap 540 875
sleep 5
adb shell screencap -p /sdcard/recorder-active.png
adb pull /sdcard/recorder-active.png demo-output/
adb shell dumpsys activity services pe.todoenuno.app > demo-output/recorder-service.txt
adb shell screenrecord --time-limit 25 /sdcard/recorder.mp4 &
REC=$!
sleep 3
adb shell input keyevent 3
sleep 3
adb shell cmd statusbar expand-notifications
sleep 6
adb shell cmd statusbar collapse
adb shell am start -a android.intent.action.VIEW -d 'todoenuno://tool/recorder' -p pe.todoenuno.app
sleep 5
adb shell input tap 540 875
sleep 4
wait "$REC" || true
adb pull /sdcard/recorder.mp4 demo-output/
adb shell am start -a android.intent.action.VIEW -d 'todoenuno://tool/audio' -p pe.todoenuno.app
sleep 5
adb shell screencap -p /sdcard/audio.png
adb pull /sdcard/audio.png demo-output/
adb shell input tap 540 860
sleep 4
adb shell uiautomator dump /sdcard/picker.xml
adb pull /sdcard/picker.xml demo-output/
adb shell screencap -p /sdcard/picker.png
adb pull /sdcard/picker.png demo-output/
