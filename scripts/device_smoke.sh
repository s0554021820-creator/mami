#!/usr/bin/env bash
# הרצה אמיתית על אמולטור: מסך פתיחה, צ'אט, מקלדת, הגדרות, חלונית העוזרת ומסך נעול.
set -uo pipefail
P=com.mami.app; mkdir -p out; FAIL=0; N=0
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > "$F.xml" 2>/dev/null; }
shot() { N=$((N+1)); F=$(printf 'out/%02d-%s' "$N" "$1"); dump
  # חלון "X isn't responding" של המערכת (לא של מאמי) מסתיר את המסך: לוחצים Wait ומצלמים שוב.
  for _ in 1 2 3; do grep -q "isn't responding" "$F.xml" || break
    read -r X Y < <(python3 -c "import re,sys;s=open(sys.argv[1],encoding='utf8',errors='ignore').read();n=[x for x in re.findall(r'<node[^>]*>',s) if 'text=\"Wait\"' in x];a=list(map(int,re.findall(r'\d+',re.search(r'bounds=\"([^\"]*)\"',n[0])[1]))) if n else [0,0,0,0];print((a[0]+a[2])//2,(a[1]+a[3])//2)" "$F.xml")
    echo "NOTE system ANR dialog dismissed"; adb shell input tap "$X" "$Y"; sleep 3; dump; done
  adb exec-out screencap -p > "$F.png"; }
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

# הסביבה של האמולטור איטית: מחכים שתסיים לעלות, ומסתירים חלונות "לא מגיב" של המערכת.
for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 2; done
adb shell settings put global hide_error_dialogs 1; sleep 25
adb install -r -t app-debug.apk || exit 1
adb logcat -c
adb shell am start -W -n $P/.MainActivity; sleep 6
shot onboarding; has "ברוכים הבאים" "onboarding first, no permission popup over it"
tap "מתחילים"; sleep 3
adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell pm grant $P android.permission.RECORD_AUDIO
adb shell am force-stop $P; adb shell am start -W -n $P/.MainActivity; sleep 5
shot home; for l in הגדרות "שיחה חדשה" "תפריט והיסטוריה" "צירוף קובץ" דיבור; do has "content-desc=\"$l\"" "label: $l"; done
tap "שאל את מאמי"; sleep 3; adb shell input text hello; sleep 2; shot keyboard; has 'content-desc="שליחה"' "send button visible above keyboard"
adb shell input keyevent BACK; sleep 1
shot home2; tap "הגדרות"; sleep 2; shot settings; has 'text="הגדרות"' "settings open"
adb shell input keyevent BACK; sleep 1

for i in 1 2 3; do
  adb shell cmd role add-role-holder android.app.role.ASSISTANT $P 2>&1 | head -2
  sleep 3; adb shell settings get secure voice_interaction_service | grep -q mami && break
done
adb shell settings put secure assist_structure_enabled 1; adb shell settings put secure assist_screenshot_enabled 1
sleep 3
echo "assistant: $(adb shell settings get secure voice_interaction_service)"; echo "recognizer: $(adb shell settings get secure voice_recognition_service)"
adb shell am force-stop $P
adb shell am start -W -a android.settings.DISPLAY_SETTINGS; sleep 3
adb shell input keyevent KEYCODE_ASSIST; sleep 3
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
grep -iE "MamiSession|VoiceInteraction|AssistActivity|ActivityTaskManager: (START|Displayed)|SpeechRecognizer|ActivityManager.*mami" out/logcat.txt | tail -40 | sed 's/^/LOG /'
# לוח צילומים מוקטן ביומן, לצפייה בלי להוריד את הקבצים.
pip install -q pillow --break-system-packages 2>/dev/null || pip install -q pillow
python3 - <<'PY'
import glob,io,base64,textwrap
from PIL import Image
ims=[]
for f in sorted(glob.glob('out/*.png')):
    try: i=Image.open(f).convert('RGB'); i.thumbnail((300,680)); ims.append(i)
    except Exception as e: print(f,e)
w=Image.new('RGB',(6*306,((len(ims)+5)//6)*690),'#999')
for k,i in enumerate(ims): w.paste(i,(k%6*306,k//6*690))
b=io.BytesIO(); w.save(b,'JPEG',quality=60)
for l in textwrap.wrap(base64.b64encode(b.getvalue()).decode(),3000): print('IMG64 '+l)
PY
exit $FAIL
