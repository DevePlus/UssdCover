#!/bin/bash
# End-to-end check on an emulator: wrong PIN, right PIN, confirm "1", result.
# Usage: flow.sh  (emulator-5554 only; never talks to a real phone)
A="timeout 20 adb -s emulator-5554"
D=$($A shell dumpsys window displays | grep -oE "mDisplayId=[1-9][0-9]*" | head -1 | cut -d= -f2)
C=$($A shell dumpsys SurfaceFlinger --display-id | grep Overlay | grep -oE "[0-9]{8,}" | head -1)
echo "display=$D"
waitlog(){ for i in $(seq 20); do [ "$($A logcat -d -s UssdCover | grep -c "$1")" -ge $2 ] && return; sleep 0.4; done; echo "TIMEOUT $1 x$2"; exit 1; }
tap(){ $A shell input -d $D tap $1 $2; }
shot(){ $A exec-out screencap -p -d $C > shots/$1.png; }
$A shell am force-stop ps.mockussd; sleep 2; $A logcat -c
$A shell am start -n ps.mockussd/.MockActivity >/dev/null
waitlog "dialog pkg" 1; sleep 0.6; tap 298 162; tap 298 162; shot 1_wrong; tap 43 224
waitlog "dialog pkg" 2; sleep 0.6; tap 298 32; tap 384 32; tap 469 32; tap 298 97; shot 2_pin; tap 43 224
waitlog "dialog pkg" 3; sleep 0.6; tap 298 32; shot 3_confirm; tap 43 224
waitlog "dialog pkg" 4; sleep 0.6; shot 4_result; tap 60 224; sleep 1
$A logcat -d -s UssdCover MockUssd AndroidRuntime:E | cut -c34-240
