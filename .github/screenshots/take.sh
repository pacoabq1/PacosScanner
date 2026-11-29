#!/bin/bash
# Installs the test APK on the emulator, fills it with sample PDFs and takes screenshots.
set -x
PKG=com.paco.scanner
OUT=shots
mkdir -p "$OUT"
adb wait-for-device
adb shell settings put global window_animation_scale 0
# Let the emulator settle, and keep its own "isn't responding" pop-ups out of the pictures.
adb shell settings put global hide_error_dialogs 1
sleep 25
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS
adb install -r app/build/outputs/apk/debug/app-debug.apk

python3 .github/screenshots/sample_pdfs.py /tmp/pdfs
for f in a b c d; do adb push /tmp/pdfs/$f.pdf /data/local/tmp/$f.pdf; adb shell chmod 644 /data/local/tmp/$f.pdf; done
adb shell "run-as $PKG mkdir -p files/documents/Receipts files/documents/Home files/documents/Insurance files/documents/Inbox shared_prefs"
put() { adb shell "run-as $PKG cp /data/local/tmp/$1.pdf '$2'"; sleep 1.5; }
put d "files/documents/Inbox/Warranty - dishwasher.pdf"
put c "files/documents/Insurance/Car insurance card.pdf"
put a "files/documents/Receipts/Hardware store receipt.pdf"
put b "files/documents/Home/Lease renewal.pdf"

prefs() { # file name, xml body
  printf '%s' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>$2</map>" > /tmp/$1
  adb push /tmp/$1 /data/local/tmp/$1; adb shell chmod 644 /data/local/tmp/$1
  adb shell "run-as $PKG cp /data/local/tmp/$1 shared_prefs/$1"
}
prefs site_upload.xml '<string name="client_id">sample</string><string name="client_secret">sample</string><boolean name="auto" value="false" /><set name="uploaded"><string>/data/user/0/com.paco.scanner/files/documents/Home/Lease renewal.pdf</string></set>'

shot() { sleep 2.5; adb exec-out screencap -p > "$OUT/$1.png"; }
tap_desc() { # taps the first element whose content-desc or text matches
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null
  xy=$(python3 - "$1" <<'PY'
import re, sys
x = open('/tmp/ui.xml', encoding='utf-8').read()
for m in re.finditer(r'<node [^>]*>', x):
    n = m.group(0)
    if f'content-desc="{sys.argv[1]}"' in n or f'text="{sys.argv[1]}"' in n:
        a, b, c, d = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups())
        print((a + c) // 2, (b + d) // 2); break
PY
)
  [ -n "$xy" ] && adb shell input tap $xy
}
home() { # theme
  adb shell am force-stop $PKG
  prefs HomeActivity.xml "<string name=\"theme\">$1</string>"
  adb shell am start -n $PKG/.HomeActivity
}

for theme in dark light; do
  home $theme; sleep 5; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS; shot home-$theme
  adb shell input swipe 540 1900 540 700 400; shot home-$theme-scrolled
  adb shell input swipe 540 700 540 1900 400; sleep 1
  tap_desc "Photos"; shot workspace-$theme
  adb shell input keyevent KEYCODE_BACK; sleep 1.5
  adb shell input swipe 540 1900 540 900 400; sleep 1.5
  tap_desc "Rename"; shot rename-$theme
  adb shell input keyevent KEYCODE_BACK
done
ls -la "$OUT"
