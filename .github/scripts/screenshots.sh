#!/bin/bash
# Runs inside the Android emulator job: installs the APK, opens the dashboard in preview
# (landscape, no live map) with a fake GPS position and speed, and takes screenshots.
# Results in shots/: dashboard-1.png, dashboard-2.png (1 s apart, the seconds drop moves),
# crash.txt (empty when nothing crashed).
set -x
mkdir -p shots
# a car-like landscape shape (about 1.8 : 1) once the dashboard turns the screen
adb shell wm size 1080x1950
adb shell settings put system accelerometer_rotation 0
adb install -r anyauto.apk
adb shell pm grant com.mag.anyauto android.permission.ACCESS_FINE_LOCATION
adb shell pm grant com.mag.anyauto android.permission.ACCESS_COARSE_LOCATION
adb logcat -c

# a GPS fix in Paris at 45 knots (about 83 km/h), as an NMEA sentence with its checksum
nmea() {
  local body="GPRMC,$(date -u +%H%M%S).00,A,4851.000,N,00221.000,E,45.0,90.0,$(date -u +%d%m%y),,,A"
  local sum
  sum=$(python3 -c "import sys,functools;print('%02X'%functools.reduce(lambda a,c:a^ord(c),sys.argv[1],0))" "$body")
  adb emu geo nmea "\$$body*$sum"
}

adb shell am start -n com.mag.anyauto/.DashboardActivity --ez preview true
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
