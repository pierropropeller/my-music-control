#!/bin/bash
set -euo pipefail
export PATH=/home/box/android-sdk/platform-tools:$PATH
export ADB_VENDOR_KEYS=/home/box/.android
OUT=/workspace/mollymusic-app/screenshots
APK=/workspace/mollymusic-app/release-out/mollymusic-0.1.0-debug.apk
mkdir -p "$OUT"

echo "Waiting for device..."
for n in $(seq 1 90); do
  st=$(adb get-state 2>/dev/null || echo none)
  boot=$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
  echo "n=$n state=$st boot=$boot"
  if [ "$st" = device ] && [ "$boot" = 1 ]; then
    # dismiss setup/ANR if any
    adb shell input keyevent KEYCODE_HOME || true
    sleep 2
    focus=$(adb shell dumpsys window 2>/dev/null | grep mCurrentFocus || true)
    echo "focus=$focus"
    if echo "$focus" | grep -qiE 'ANR|Error|Not Responding'; then
      adb shell input tap 540 1400 || true
      sleep 2
      adb shell input keyevent KEYCODE_HOME || true
    fi
    break
  fi
  sleep 10
  if [ "$n" = 90 ]; then echo TIMEOUT; exit 1; fi
done

adb install -r -t "$APK"
adb shell am force-stop io.molly.music || true
# Grant notification listener is manual; continue
adb shell am start -n io.molly.music/.MainActivity
sleep 4

shot() {
  local name="$1"
  adb exec-out screencap -p > "$OUT/$name.png"
  echo "saved $name $(stat -c %s "$OUT/$name.png")"
}

# Page 01 records (seeded)
shot page-01-records
# Calendar via tapping week title area (approx)
adb shell input tap 300 220
sleep 1
shot page-02-calendar-time
adb shell input tap 700 200
sleep 1
shot page-03-calendar-count
adb shell input keyevent KEYCODE_BACK
sleep 1

# Record settings
adb shell input tap 980 160
sleep 1
shot page-04-record-settings
adb shell input keyevent KEYCODE_BACK
sleep 1

# Search
adb shell input tap 880 160
sleep 1
shot page-05-search
adb shell input keyevent KEYCODE_BACK
sleep 1

# Playlists tab
adb shell input tap 400 2280
sleep 1
shot page-08-playlists

# Scenes tab
adb shell input tap 680 2280
sleep 1
shot page-14-scenes

# Mute edit
adb shell input tap 270 500
sleep 1
shot page-26-mute-edit
adb shell input keyevent KEYCODE_BACK
sleep 1

# Settings
adb shell input tap 950 2280
sleep 1
shot page-25-settings

# Notifications
adb shell input tap 540 900
sleep 1
shot page-29-notifications
adb shell input keyevent KEYCODE_BACK

# Empty states: clear data
adb shell run-as io.molly.music sh -c 'rm -f files/mollymusic.json' || adb shell rm -f /data/data/io.molly.music/files/mollymusic.json || true
adb shell am force-stop io.molly.music
# Prevent reseed: write empty seeded file
adb shell "run-as io.molly.music sh -c 'mkdir -p files; echo "{\"seeded\":true,\"plays\":[],\"playlists\":[],\"scenes\":[],\"apps\":[],\"genres\":[],\"recent\":[],\"accounts\":{},\"muteEnabled\":true,\"muteAlwaysMode\":\"media\",\"muteKeepRinger\":true,\"muteRestoreMin\":8,\"mutePlaces\":[{\"id\":\"c\",\"name\":\"公司\",\"wifi\":\"Office-HK\",\"mode\":\"dnd\",\"restoreMin\":1}],\"weekStart\":1,\"stripShows\":\"count\",\"skipSec\":30,\"showSkipped\":false,\"showPlayApp\":false,\"autoBackup\":false,\"lastBackupMs\":0,\"notifPrompt\":true,\"notifCover\":true,\"notifSound\":false,\"appearance\":\"system\",\"playlistGrid\":true}" > files/mollymusic.json'" || true
adb shell am start -n io.molly.music/.MainActivity
sleep 3
shot page-33-records-empty
adb shell input tap 400 2280
sleep 1
shot page-34-playlists-empty
adb shell input tap 680 2280
sleep 1
shot page-32-scenes-empty

ls -la "$OUT"
echo DONE
