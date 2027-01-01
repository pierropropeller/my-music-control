#!/bin/bash
export PATH=/home/box/android-sdk/platform-tools:$PATH
export ADB_VENDOR_KEYS=/home/box/.android
for n in $(seq 1 60); do
  st=$(adb get-state 2>/dev/null || echo none)
  boot=$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')
  echo "n=$n state=$st boot=$boot"
  if [ "$st" = "device" ] && [ "$boot" = "1" ]; then
    echo READY
    adb shell dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | head -6
    exit 0
  fi
  sleep 10
done
echo TIMEOUT
exit 1
