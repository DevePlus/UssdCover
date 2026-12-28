#!/bin/bash
# Nothing may be read before the disclosure is accepted. Emulator only, with the fake carrier app.
A="timeout 20 adb -s emulator-5554"
D=$($A shell dumpsys window displays | grep -oE "mDisplayId=[1-9][0-9]*" | head -1 | cut -d= -f2)
C=$($A shell dumpsys SurfaceFlinger --display-id | grep Overlay | grep -oE "[0-9]{8,}" | head -1)
tap(){ $A shell input -d $D tap $1 $2; sleep 1; }
shot(){ $A exec-out screencap -p -d $C > shots/k_$1.png; }
$A logcat -c; $A shell am start -W --display $D -n ps.ussdcover/.MainActivity >/dev/null; sleep 3; shot disclosure
tap 384 224; shot declined
$A shell am start -n ps.mockussd/.MockActivity >/dev/null; sleep 7
echo "before consent, service log lines about dialogs: $($A logcat -d -s UssdCover | grep -cE 'dialog pkg|event ')"
$A shell am force-stop ps.mockussd; $A shell am start --display $D -n ps.ussdcover/.MainActivity >/dev/null 2>&1; sleep 1
tap 128 224; shot review; tap 128 224; sleep 1; shot accepted
