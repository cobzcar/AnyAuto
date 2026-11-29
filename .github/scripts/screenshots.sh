#!/bin/bash
# Runs inside the Android emulator job: installs the APK, opens the dashboard in preview
# (landscape, no live map) with a fake GPS position and speed, and takes screenshots.
# Results in shots/: dashboard-1.png, dashboard-2.png (1 s apart, the seconds drop moves),
# crash.txt (empty when nothing crashed).
set -x
mkdir -p shots
# French, 24 h, like the phone in the car (root is allowed on google_apis images)
adb root; sleep 3
adb shell setprop persist.sys.locale fr-FR
adb shell setprop ctl.restart zygote
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
sleep 5
adb shell settings put system time_12_24 24
# a car-like landscape shape (about 1.8 : 1) once the dashboard turns the screen
adb shell wm size 1080x1950
adb shell settings put system accelerometer_rotation 0
adb install -r anyauto.apk
adb shell pm grant com.mag.anyauto android.permission.ACCESS_FINE_LOCATION
adb shell pm grant com.mag.anyauto android.permission.ACCESS_COARSE_LOCATION
adb logcat -c

# a GPS fix in Paris moving at 45 knots (about 83 km/h): longitude latitude altitude satellites speed
nmea() {
  adb emu geo fix 2.35 48.85 35 8 45
}

# after the restart the phone may still be busy: unlock, then start until the dashboard is in front
sleep 15
adb shell input keyevent 82
adb shell wm dismiss-keyguard
for try in 1 2 3 4 5 6; do
  adb shell am start -W -n com.mag.anyauto/.DashboardActivity --ez preview true
  sleep 4
  adb shell dumpsys activity activities | grep -q "ResumedActivity.*com.mag.anyauto" && break
  echo "dashboard not in front yet (try $try)"
  sleep 5
done
for i in $(seq 1 20); do nmea; sleep 1; done   # time for the layout, the weather and the speed
adb exec-out screencap -p > shots/dashboard-1.png
nmea
sleep 1
adb exec-out screencap -p > shots/dashboard-2.png
adb logcat -d -b crash > shots/crash.txt || true
[ -s shots/crash.txt ] || echo "Aucun plantage." > shots/crash.txt   # (an empty file cannot be uploaded)
adb logcat -d | grep -iE "anyauto|AndroidRuntime" | tail -200 > shots/log.txt || true
[ -s shots/log.txt ] || echo "(vide)" > shots/log.txt
ls -la shots
