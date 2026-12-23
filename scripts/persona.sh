#!/usr/bin/env bash
# מכשיר אחד, פרסונה אחת: הגדרות המכשיר שלה, מסלול שימוש מלא, בדיקות פריסה אוטומטיות,
# בדיקת "כמה מהמסך העוזרת רואה", ולוח צילומים מוקטן ביומן.
# שימוש: persona.sh <name> <locale> <font_scale> <light|dark> [flaky|daltonize|contrast]
set -uo pipefail
NAME=$1; LOC=$2; FONT=$3; THEME=$4; EXTRA=${5:-}
P=com.mami.app; mkdir -p out; N=0; FAIL=0
for i in $(seq 1 90); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 2; done
adb shell settings put global hide_error_dialogs 1
adb shell settings put system screen_off_timeout 1800000; adb shell svc power stayon true
API=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
DENS=$(adb shell wm density | tail -1 | grep -o '[0-9]*$'); SIZE=$(adb shell wm size | tail -1 | grep -o '[0-9]*x[0-9]*')
echo "M device $NAME api=$API size=$SIZE density=$DENS locale=$LOC font=$FONT theme=$THEME extra=$EXTRA"
if [ "$LOC" != "en-US" ]; then
  adb root >/dev/null 2>&1; sleep 3
  adb shell "setprop persist.sys.locale $LOC; setprop ctl.restart zygote"; sleep 25
  for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 2; done; sleep 10
fi
adb shell settings put system font_scale "$FONT"
[ "$THEME" = dark ] && adb shell cmd uimode night yes || adb shell cmd uimode night no
[ "$EXTRA" = daltonize ] && { adb shell settings put secure accessibility_display_daltonizer_enabled 1; adb shell settings put secure accessibility_display_daltonizer 12; }
[ "$EXTRA" = contrast ] && adb shell settings put secure high_text_contrast_enabled 1
sleep 15
adb install -r -t app-debug.apk >/dev/null || { echo "FAIL install"; exit 1; }
for p in RECORD_AUDIO POST_NOTIFICATIONS; do adb shell pm grant $P android.permission.$p 2>/dev/null; done
adb logcat -c

shot() { N=$((N+1)); F=$(printf 'out/%02d-%s' "$N" "$1"); sleep 1; adb exec-out screencap -p > "$F.png"
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > "$F.xml" 2>/dev/null
  python3 scripts/layout_audit.py "$F.xml" "$DENS" "$1"; }
tap() { read -r X Y < <(python3 scripts/find.py "$F.xml" "$1"); if [ -n "${X:-}" ]; then adb shell input tap "$X" "$Y"; sleep 1.5; return 0; else echo "FAIL [$NAME] not found: $1"; FAIL=1; return 1; fi; }

T=0; for i in 1 2 3; do adb shell am force-stop $P; v=$(adb shell am start -W -n $P/.MainActivity | grep TotalTime | grep -o '[0-9]*'); T=$((T+${v:-0})); done
echo "M cold_start_ms=$((T/3))"; sleep 4
shot onboarding
tap "מתחילים" && echo "PASS [$NAME] start button reachable without scrolling" || adb shell input keyevent BACK; sleep 3
shot home
adb shell dumpsys meminfo $P | grep -m1 "TOTAL" | awk '{print "M memory_pss_mb=" int($2/1024)}'
tap "שאל את מאמי" && { adb shell input text "Lorem%sipsum%sdolor%ssit%samet%sconsectetur%sadipiscing%selit%ssed%sdo%seiusmod%stempor%sincididunt%sut%slabore%set%sdolore%smagna%saliqua%sUt%senim%sad%sminim%sveniam"; shot typing-long; grep -q 'content-desc="שליחה"' "$F.xml" && echo "PASS [$NAME] send reachable with keyboard" || { echo "FAIL [$NAME] send hidden by keyboard"; FAIL=1; }; }
if [ "$EXTRA" = flaky ]; then
  adb shell svc wifi disable; adb shell svc data disable; sleep 2
  adb shell input keyevent ENTER; sleep 12; shot offline-reply
  adb shell svc wifi enable; adb shell svc data enable
fi
adb shell input keyevent BACK; sleep 1; adb shell input keyevent BACK; sleep 1
adb shell am start -n $P/.MainActivity >/dev/null; sleep 2; shot home2
tap "תפריט והיסטוריה" && { shot drawer; adb shell input keyevent BACK; sleep 1.5; shot after-drawer-back; grep -q 'package="com.mami.app"' "$F.xml" && echo "PASS [$NAME] back closes the menu, stays in Mami" || { echo "FAIL [$NAME] back from menu left Mami"; FAIL=1; adb shell am start -n $P/.MainActivity >/dev/null; sleep 2; }; }
shot home3; tap "הגדרות" && { shot settings-1; for k in 2 3 4; do adb shell input swipe 500 1600 500 400 400; shot settings-$k; done; adb shell input keyevent BACK; sleep 1; }
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 3; shot landscape; adb shell settings put system user_rotation 0; sleep 2

# ---- העוזרת הדיגיטלית: כמה מהמסך היא רואה ----
if [ "$API" -lt 29 ]; then adb shell settings put secure voice_interaction_service $P/.MamiInteractionService; adb shell settings put secure assistant $P/.MamiInteractionService; fi
for i in 1 2 3; do adb shell cmd role add-role-holder android.app.role.ASSISTANT $P >/dev/null 2>&1; sleep 2; adb shell settings get secure voice_interaction_service | grep -q mami && break; done
adb shell settings put secure assist_structure_enabled 1; adb shell settings put secure assist_screenshot_enabled 1
check_screen() { # $1 name, then the page must already be open
  shot "page-$1"; cp "$F.xml" out/truth-$1.xml
  adb logcat -c; adb shell input keyevent KEYCODE_ASSIST; sleep 4; shot "assist-$1"
  adb logcat -d -s MAMI_QA:I MAMI_QA_TEXT:I > out/qa-$1.txt
  python3 scripts/coverage.py out/truth-$1.xml out/qa-$1.txt "$NAME/$1"
  adb shell input keyevent BACK; sleep 2; shot "after-back-$1"
  if grep -q 'package="com.mami.app"' "$F.xml"; then echo "FAIL [$NAME] back did not close the assistant sheet"; FAIL=1; adb shell input keyevent BACK; sleep 1; else echo "PASS [$NAME] back closes the sheet"; fi
}
adb shell am start -W -a android.settings.SETTINGS >/dev/null; sleep 3; check_screen settings
adb shell am start -W -a android.settings.DEVICE_INFO_SETTINGS >/dev/null; sleep 3; check_screen long-page
if adb shell pm list packages | grep -q com.android.chrome; then
  adb shell 'echo "chrome --disable-fre --no-default-browser-check --no-first-run" > /data/local/tmp/chrome-command-line'
  adb shell am set-debug-app --persistent com.android.chrome; adb shell am force-stop com.android.chrome
  adb shell am start -W -a android.intent.action.VIEW -d "https://en.wikipedia.org/wiki/Israel" com.android.chrome >/dev/null; sleep 12; check_screen web
else echo "M no chrome on this image"; fi

adb shell am start -n $P/.MainActivity >/dev/null; sleep 2
adb logcat -d > out/logcat.txt
if grep -B2 -A20 "FATAL EXCEPTION" out/logcat.txt | grep -q "Process: $P"; then echo "FAIL [$NAME] crash"; grep -A20 "FATAL EXCEPTION" out/logcat.txt | grep -A18 "Process: $P" | head -22 | sed 's/^/CRASH /'; FAIL=1; HARD=1; fi
grep -q "VerifyError.*com.mami.app" out/logcat.txt && { echo "FAIL [$NAME] VerifyError"; FAIL=1; HARD=1; }
grep -q "ANR in $P" out/logcat.txt && { echo "FAIL [$NAME] ANR"; FAIL=1; HARD=1; }
pip install -q pillow --break-system-packages 2>/dev/null || pip install -q pillow
python3 scripts/contact_sheet.py
# בעיות תצוגה נרשמות כ-FAIL בלוג בלבד; קריסה, VerifyError או ANR מכשילים את הבדיקה.
exit ${HARD:-0}
