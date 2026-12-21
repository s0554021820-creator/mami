#!/usr/bin/env bash
# הרצה אמיתית על אמולטור: מסך פתיחה, צ'אט, מקלדת, הגדרות, חלונית העוזרת ומסך נעול.
set -uo pipefail
P=com.mami.app; mkdir -p out; FAIL=0; N=0
shot() { N=$((N+1)); F=$(printf 'out/%02d-%s' "$N" "$1"); adb exec-out screencap -p > "$F.png"
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > "$F.xml" 2>/dev/null; }
has() { if grep -q "$1" "$F.xml"; then echo "PASS $2"; else echo "FAIL $2"; FAIL=1; fi; }
hasnt() { if grep -q "$1" "$F.xml"; then echo "FAIL $2"; FAIL=1; else echo "PASS $2"; fi; }
tap() { # מקיש על רכיב לפי טקסט או תיאור
  read -r X Y < <(python3 - "$F.xml" "$1" <<'PY'
import re,sys
s=open(sys.argv[1],encoding='utf8',errors='ignore').read()
for n in re.findall(r'<node[^>]*>',s):
    if any(f'{k}="{sys.argv[2]}"' in n for k in('text','content-desc')):
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n)[1]))); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
); if [ -n "${X:-}" ]; then adb shell input tap "$X" "$Y"; else echo "FAIL tap $1"; FAIL=1; fi; }

adb install -r -t app-debug.apk || exit 1
adb logcat -c
adb shell am start -W -n $P/.MainActivity; sleep 6
shot onboarding; has "ברוכים הבאים" "onboarding first, no permission popup over it"
adb shell input swipe 500 1800 500 400 300; sleep 1; shot onboarding-end; tap "יאללה, בוא נתחיל"; sleep 3
adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell pm grant $P android.permission.RECORD_AUDIO
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; sleep 5
shot home; for l in הגדרות "שיחה חדשה" "תפריט והיסטוריה" "צירוף קובץ" דיבור; do has "content-desc=\"$l\"" "label: $l"; done
tap "שאל את מאמי"; sleep 3; adb shell input text hello; sleep 2; shot keyboard; has 'content-desc="שליחה"' "send button visible above keyboard"
adb shell input keyevent BACK; sleep 1
shot home2; tap "הגדרות"; sleep 2; shot settings; has 'text="הגדרות"' "settings open"
adb shell input keyevent BACK; sleep 1

adb shell cmd role add-role-holder android.app.role.ASSISTANT $P || adb shell cmd role add-role-holder --user 0 android.app.role.ASSISTANT $P 0
adb shell settings put secure assist_structure_enabled 1; adb shell settings put secure assist_screenshot_enabled 1
sleep 3
echo "assistant: $(adb shell settings get secure voice_interaction_service)"; echo "recognizer: $(adb shell settings get secure voice_recognition_service)"
adb shell am force-stop $P
adb shell am start -W -a android.settings.DISPLAY_SETTINGS; sleep 3
adb shell cmd voiceinteraction show || adb shell input keyevent KEYCODE_ASSIST; sleep 2
shot assist-listening; has "תרגום המסך" "assistant sheet opens"; hasnt "לא שמעתי" "no instant 'did not hear'"
sleep 7; shot assist-after-silence; has "תרגום המסך" "sheet still open after silence"; hasnt "לא שמעתי" "no scolding after silence"
tap "סיכום המסך"; sleep 5; shot assist-summary
hasnt "לא שיתפה את תוכן המסך" "screen content was captured without accessibility"
adb shell input keyevent BACK; sleep 1

adb shell am start -W -n $P/.MainActivity; sleep 2
adb shell locksettings set-pin 1234; adb shell input keyevent KEYCODE_SLEEP; sleep 2; adb shell input keyevent KEYCODE_WAKEUP; sleep 3
shot locked; hasnt 'package="com.mami.app"' "chat hidden over the lock screen"
adb shell locksettings clear --old 1234
adb logcat -d > out/logcat.txt
grep -A25 "FATAL EXCEPTION" out/logcat.txt | grep -A25 "$P" | head -60 && { echo "FAIL crash"; FAIL=1; } || echo "PASS no crash"
exit $FAIL
