#!/usr/bin/env bash
# בדיקת לחץ: אלפי פעולות אקראיות, סיבובים, טקסט ענק, הריגת תהליך, מחסור בזיכרון,
# ופתיחה/סגירה רצופה של חלונית העוזרת. בסוף: כל קריסה או "לא מגיב" של מאמי.
set -uo pipefail
P=com.mami.app; SEED=${1:-1}; EVENTS=${2:-6000}; mkdir -p out
for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 2; done
adb shell settings put global hide_error_dialogs 1; sleep 20
adb install -r -t app-debug.apk || exit 1
for p in RECORD_AUDIO POST_NOTIFICATIONS READ_CONTACTS CAMERA ACCESS_FINE_LOCATION; do adb shell pm grant $P android.permission.$p 2>/dev/null; done
adb shell cmd role add-role-holder android.app.role.ASSISTANT $P >/dev/null 2>&1
adb logcat -c; adb logcat -G 16M 2>/dev/null
start() { adb shell am start -W -n $P/.MainActivity >/dev/null 2>&1; }
step() { echo "== $1"; }

step "launch x15 (cold + warm)"
for i in $(seq 1 15); do [ $((i%3)) = 0 ] && adb shell am force-stop $P; start; sleep 0.7; adb shell input keyevent HOME; done
start; sleep 3; adb shell input tap 540 2200; sleep 1   # מסך הפתיחה

step "monkey $EVENTS events (seed $SEED)"
adb shell monkey -p $P -s $SEED --throttle 60 --pct-syskeys 0 --pct-anyevent 0 \
  --ignore-security-exceptions --kill-process-after-error -v $EVENTS > out/monkey-1.txt 2>&1
tail -3 out/monkey-1.txt

step "rotation x30 while typing"
start; sleep 2
for i in $(seq 1 30); do adb shell settings put system user_rotation $((i%4)); adb shell settings put system accelerometer_rotation 0; adb shell input text "x$i"; sleep 0.4; done
adb shell settings put system user_rotation 0

step "huge text + dark/light"
adb shell settings put system font_scale 2.0; adb shell cmd uimode night yes; start; sleep 2
adb shell monkey -p $P -s $((SEED+7)) --throttle 60 --pct-syskeys 0 --ignore-security-exceptions -v 2000 > out/monkey-2.txt 2>&1
adb shell cmd uimode night no; adb shell settings put system font_scale 1.0

step "process death + restore x8"
for i in $(seq 1 8); do start; sleep 1.5; adb shell input keyevent HOME; sleep 0.5; adb shell am kill $P; sleep 0.5; done
start; sleep 2

step "memory pressure"
for lvl in RUNNING_CRITICAL COMPLETE; do adb shell am send-trim-memory $P $lvl 2>/dev/null; sleep 1; done

step "assistant sheet open/close x25"
for i in $(seq 1 25); do adb shell input keyevent HOME; adb shell input keyevent KEYCODE_ASSIST; sleep 0.8
  [ $((i%5)) = 0 ] && adb shell input text "hello"; adb shell input keyevent BACK; sleep 0.3; done
adb shell input keyevent KEYCODE_ASSIST; sleep 1
adb shell monkey -p $P -s $((SEED+3)) --throttle 80 --pct-syskeys 0 --ignore-security-exceptions -v 800 > out/monkey-3.txt 2>&1

step "rapid chat sends x40"
start; sleep 2; adb shell input keyevent BACK
for i in $(seq 1 40); do adb shell input text "test$i"; adb shell input keyevent ENTER; done
sleep 5

adb logcat -d > out/logcat.txt
adb shell dumpsys activity processes $P | grep -m3 -iE "pid=|crash" > out/proc.txt
python3 - <<'PY'
import re
log=open('out/logcat.txt',encoding='utf8',errors='ignore').read().splitlines()
crashes=[];anrs=[]
for i,l in enumerate(log):
    if 'FATAL EXCEPTION' in l:
        blk=log[i:i+40]
        if any('com.mami.app' in b for b in blk[:3]): crashes.append(blk)
    if re.search(r'ANR in com\.mami\.app',l): anrs.append(log[i:i+8])
seen=set()
for c in crashes:
    sig=next((b for b in c if 'at com.mami.app' in b), c[2] if len(c)>2 else '')
    key=re.sub(r'^.*?: ','',c[2] if len(c)>2 else '')+'|'+re.sub(r'^.*?\s+at ','',sig)
    if key in seen: continue
    seen.add(key)
    print('CRASH', '\n'.join(re.sub(r'^.*?E AndroidRuntime: ','  ',b) for b in c[:18]))
for a in anrs: print('ANR', '\n'.join(a))
print(f'SUMMARY crashes={len(crashes)} unique={len(seen)} anrs={len(anrs)}')
PY
grep -h "CRASH\|NOT RESPONDING\|Events injected\|Monkey aborted" out/monkey-*.txt | head
