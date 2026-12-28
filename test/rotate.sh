#!/bin/bash
# Transfer form -> automatic PIN -> manual confirm. Emulator only, with the fake carrier app.
# Args: PIN saved in the app (fake carrier accepts 1234 only).
PIN=${1:-1234}; T=$2
A="timeout 20 adb -s emulator-5554"
D=$($A shell dumpsys window displays | grep -oE "mDisplayId=[1-9][0-9]*" | head -1 | cut -d= -f2)
C=$($A shell dumpsys SurfaceFlinger --display-id | grep Overlay | grep -oE "[0-9]{8,}" | head -1)
waitlog(){ for i in $(seq 25); do [ "$($A logcat -d -s UssdCover | grep -c "$1")" -ge $2 ] && return; sleep 0.4; done; echo "TIMEOUT $1 x$2"; $A exec-out screencap -p -d $C > shots/t${T}_timeout.png; $A logcat -d -s UssdCover MockUssd AndroidRuntime:E | tail -20; exit 1; }
tap(){ $A shell input -d $D tap $1 $2; }
shot(){ $A exec-out screencap -p -d $C > shots/t$T$1.png; }
key(){ case $1 in 1) tap 298 32;; 2) tap 384 32;; 3) tap 469 32;; 4) tap 298 97;; 5) tap 384 97;; 6) tap 469 97;; 7) tap 298 162;; 8) tap 384 162;; 9) tap 469 162;; 0) tap 384 227;; esac; }
keys(){ for ((i=0;i<${#1};i++)); do key ${1:i:1}; done; }
$A shell am force-stop ps.mockussd; $A logcat -c
$A shell am start --display $D -n ps.ussdcover/.MainActivity >/dev/null; sleep 3
tap 192 224; sleep 1; shot _more; tap 256 30; sleep 1; keys $PIN; shot _pin; tap 64 224; sleep 1
keys 99123456; keys 50; shot _form; tap 64 224
waitlog "dialog pkg" 2; sleep 1; shot _step2
if [ "$PIN" = 1234 ]; then
  echo "replies before my tap (must be the PIN only):"; $A logcat -d -s MockUssd | grep -c reply
  $A shell wm fixed-to-user-rotation -d $D enabled; $A shell wm user-rotation -d $D lock $R; sleep 2; shot _turned; tap $TX $TY; waitlog "dialog pkg" 3; sleep 1; shot _done; tap 64 224; sleep 2; $A shell wm user-rotation -d $D lock 0; sleep 3; shot _home
else sleep 5; fi
$A logcat -d -s UssdCover MockUssd AndroidRuntime:E | grep -vE "no dialog|event " | cut -c34-230
