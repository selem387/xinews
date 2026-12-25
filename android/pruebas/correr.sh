#!/bin/bash
# Prepara el emulador en español de México y corre las pruebas de uso real.
set -u
APK=$1; SALIDA=$2; mkdir -p "$SALIDA"
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
adb shell 'setprop persist.sys.locale es-MX; setprop persist.sys.timezone America/Mexico_City; setprop ctl.restart zygote' || true
sleep 12; adb wait-for-device
for i in $(seq 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && adb shell pm path android >/dev/null 2>&1 && adb shell dumpsys window 2>/dev/null | grep -q mCurrentFocus && break; sleep 2; done
sleep 15
adb shell 'settings put global window_animation_scale 1; settings put secure show_ime_with_hard_keyboard 0; settings put global hide_error_dialogs 1; input keyevent 82; svc power stayon true' || true
# En Android 9 la herramienta que lee la pantalla no soporta animaciones continuas.
[ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" -lt 30 ] && adb shell 'settings put global animator_duration_scale 0'
python3 "$(dirname "$0")/${GUION:-e2e.py}" "$APK" "$SALIDA"; r=$?
adb logcat -d -t 4000 > "$SALIDA/logcat.txt" 2>/dev/null
exit $r
