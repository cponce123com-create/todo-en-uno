#!/usr/bin/env bash
set -euxo pipefail
mkdir -p demo-output
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant pe.todoenuno.app android.permission.RECORD_AUDIO
adb shell pm grant pe.todoenuno.app android.permission.POST_NOTIFICATIONS || true
adb shell settings put system screen_off_timeout 600000
adb shell am start -a android.intent.action.VIEW -d 'todoenuno://tool/recorder' -p pe.todoenuno.app
sleep 5
adb shell screenrecord --time-limit 32 /sdcard/recorder.mp4 &
REC=$!
sleep 2
adb shell input tap 540 875
sleep 5
adb shell screencap -p /sdcard/recorder-active.png
adb pull /sdcard/recorder-active.png demo-output/
adb shell dumpsys activity services pe.todoenuno.app > demo-output/recorder-service.txt
adb shell input keyevent 3
sleep 3
adb shell cmd statusbar expand-notifications
sleep 6
adb shell cmd statusbar collapse
adb shell am start -a android.intent.action.VIEW -d 'todoenuno://tool/recorder' -p pe.todoenuno.app
sleep 4
adb shell input tap 650 875
sleep 4
wait "$REC" || true
adb pull /sdcard/recorder.mp4 demo-output/
python3 -c 'import wave,math,struct; f=wave.open("sample.wav","wb"); f.setparams((1,2,22050,0,"NONE","not compressed")); f.writeframes(b"".join(struct.pack("<h",int(1500*math.sin(2*math.pi*440*n/22050))) for n in range(22050*50))); f.close()'
adb push sample.wav /sdcard/Download/Audio-de-prueba.wav
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/Audio-de-prueba.wav
adb shell am start -a android.intent.action.VIEW -d 'todoenuno://tool/audio' -p pe.todoenuno.app
sleep 5
adb shell screenrecord --time-limit 65 /sdcard/audio-demo.mp4 &
PLAY=$!
sleep 2
adb shell input tap 540 860
sleep 5
adb shell screencap -p /sdcard/picker-with-audio.png
adb pull /sdcard/picker-with-audio.png demo-output/
adb shell uiautomator dump /sdcard/picker.xml
adb pull /sdcard/picker.xml demo-output/
adb shell input tap 70 125
sleep 2
adb shell uiautomator dump /sdcard/drawer.xml
adb pull /sdcard/drawer.xml demo-output/
python3 - <<'PY'
import subprocess,xml.etree.ElementTree as ET,re
def tap(label, required=True, hold=False):
    subprocess.run(['adb','shell','uiautomator','dump','/sdcard/state.xml'],check=True,stdout=subprocess.DEVNULL)
    subprocess.run(['adb','pull','/sdcard/state.xml','demo-output/state.xml'],check=True,stdout=subprocess.DEVNULL)
    root=ET.parse('demo-output/state.xml')
    for el in root.iter('node'):
        if (el.get('text','').strip().lower() == 'select' if label == 'Select' else label.lower() in (el.get('text','')+' '+el.get('content-desc','')).lower()):
            nums=list(map(int,re.findall(r'\d+',el.get('bounds',''))))
            if len(nums)==4:
                x=str((nums[0]+nums[2])//2); y=str((nums[1]+nums[3])//2)
                action=['swipe',x,y,x,y,'1200'] if hold else ['tap',x,y]
                subprocess.run(['adb','shell','input']+action,check=True)
                return True
    if required: raise RuntimeError('No se encontró '+label)
    return False
import time
tap('Downloads')
time.sleep(4)
tap('Audio-de-prueba',hold=True)
time.sleep(3)
tap('Select')
time.sleep(3)
PY
sleep 6
adb shell screencap -p /sdcard/player-after-select.png
adb pull /sdcard/player-after-select.png demo-output/
adb shell dumpsys activity services pe.todoenuno.app > demo-output/audio-service.txt
adb shell input keyevent 3
sleep 3
adb shell cmd statusbar expand-notifications
sleep 6
adb shell cmd statusbar collapse
wait "$PLAY" || true
adb pull /sdcard/audio-demo.mp4 demo-output/
