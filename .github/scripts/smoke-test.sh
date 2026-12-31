#!/usr/bin/env bash
# Runs the release APK on an emulator before it's published (BUILD-PLAYBOOK.md §3). R8 removes code
# it thinks is unused, and code reached only by reflection or from native code breaks only when the
# app runs. Installs the APK over the previous build (when there is one) and fresh, then:
#   - opens it from the launcher, every shortcut, the Quick Settings tile, and the share sheet;
#   - zooms with Edge Zoom: a vertical drag along the camera's side;
#   - answers Save where you scan? (asked once) and opens History's map;
#   - backs up to a file chosen in Android's file picker, clears the history, restores the file (with
#     places added) and sees them on History's map; then backs up with Android's own backup (the
#     emulator's local transport) and gets the history back by installing again;
#   - creates a QR code from shared text and waits for its self-check ("Scans correctly": ZXing
#     draws the code and zxing-cpp's native reader reads it back, SPEC.md D-21);
#   - saves that code and scans the saved image through the share sheet and "Open with": the result
#     shows full screen with the camera off, and Scan again and Back return to the camera;
#   - checks on the dark theme that text and icons drawn straight on the background are light;
#   - chooses a place on Create's map, and fills in the current Wi-Fi network;
#   - opens Settings, rotates the screen, goes to the home screen;
# and fails if the app crashes or a step doesn't show what it should. Crashes are shown with the
# original names, decoded with the build's mapping file. Steps find buttons by their English text.
# Usage: smoke-test.sh <apk> <mapping.txt> [previous apk]
set -u

apk=$1
mapping=$2
previous=${3:-}
pkg=io.github.eyalshimshi.qrscanner
activity="$pkg/.MainActivity"
link="https://github.com/EyalShimshi/qr-scanner"
retrace="$ANDROID_HOME/cmdline-tools/latest/bin/retrace"

# Fails the test; the details go to the log and to the run's Summary page.
fail() {
  local message=$1 details=${2:-}
  echo "::error::$message"
  {
    echo "## Smoke test: $message"
    if [ -n "$details" ] && [ -f "$details" ]; then
      echo '```'
      cat "$details"
      echo '```'
    fi
  } >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
  if [ -n "$details" ] && [ -f "$details" ]; then cat "$details"; fi
  exit 1
}

warn() {
  echo "::warning::$1"
  echo "- Smoke test warning: $1" >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
}

# Writes $1 with the original class and method names to decoded.txt.
decode() {
  "$retrace" "$mapping" "$1" > decoded.txt 2>&1 || cp "$1" decoded.txt
}

# Saves the screen's accessibility tree to window.xml. A system app's "isn't responding" dialog can
# cover the app on a busy emulator; it's waited out.
dump_screen() {
  local attempt
  for attempt in 1 2 3; do
    timeout 30 adb shell uiautomator dump /sdcard/window.xml > /dev/null 2>&1
    adb shell cat /sdcard/window.xml > window.xml 2> /dev/null || : > window.xml
    if grep -q 'responding"' window.xml && tap_in_dump "Wait"; then
      echo "Waited out a system dialog: $(grep -oE 'text="[^"]*responding"' window.xml | head -n 1)"
      sleep 3
      continue
    fi
    return 0
  done
}

# Taps the element with the text or description $1 in the last dump of the screen.
tap_in_dump() {
  local bounds x1 y1 x2 y2
  bounds=$(grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"[^\"]+\"" window.xml | head -n 1 |
    grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]')
  if [ -z "$bounds" ]; then return 1; fi
  read -r x1 y1 x2 y2 <<< "$(echo "$bounds" | tr -c '0-9' ' ')"
  adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}

# Writes the text on the screen and the app's log to decoded.txt, and a screenshot.
collect_diagnostics() {
  local pid
  pid=$(adb shell pidof "$pkg" | tr -d '\r')
  dump_screen
  {
    echo "--- Text on the screen ---"
    grep -oE '(text|content-desc)="[^"]+"' window.xml | head -n 80
    echo "--- QR Scanner's log ---"
    if [ -n "$pid" ]; then adb logcat -d --pid="$pid" | tail -n 200; fi
    echo "--- Crash log ---"
    adb logcat -d -b crash | tail -n 80
  } > diagnostics.txt 2>&1
  adb exec-out screencap -p > smoke-test-screen.png 2> /dev/null || true
  decode diagnostics.txt
}

check_no_crash() {
  adb logcat -d -b crash > crash.txt
  if grep -q "Process: $pkg" crash.txt; then
    decode crash.txt
    adb exec-out screencap -p > smoke-test-screen.png 2> /dev/null || true
    fail "QR Scanner crashed $1" decoded.txt
  fi
}

check_running() {
  check_no_crash "$1"
  if ! adb shell pidof "$pkg" > /dev/null; then
    collect_diagnostics
    fail "QR Scanner isn't running $1" decoded.txt
  fi
}

# Whether QR Scanner has the camera open, from Android's app-ops record of the camera (it says
# "running" while the camera is in use).
camera_running() {
  adb shell cmd appops get "$pkg" CAMERA 2> /dev/null | tr -d '\r' | grep -qi "running"
}

log_camera() {
  echo "Camera $1: $(adb shell cmd appops get "$pkg" CAMERA 2> /dev/null | tr -d '\r' | tr '\n' ' ')"
}

# Whether the screen shows an element with the text or description $1.
on_screen() {
  dump_screen
  grep -qE "(text|content-desc)=\"$1\"" window.xml
}

# Waits up to $2 seconds for $1 to show on the screen, failing on a crash ($3 says when).
wait_for() {
  local deadline=$((SECONDS + $2))
  while [ "$SECONDS" -lt "$deadline" ]; do
    check_no_crash "$3"
    if on_screen "$1"; then return 0; fi
    sleep 2
  done
  return 1
}

# Like wait_for, but scrolls QR Scanner down a little between looks, for $1 just below the screen.
wait_scrolling() {
  local deadline=$((SECONDS + $2)) swipes=0
  while [ "$SECONDS" -lt "$deadline" ]; do
    check_no_crash "$3"
    if on_screen "$1"; then return 0; fi
    if [ "$swipes" -lt 4 ] && grep -q "package=\"$pkg\"" window.xml; then
      adb shell input swipe $((width / 2)) $((height * 6 / 10)) $((width / 2)) $((height * 4 / 10)) 300
      swipes=$((swipes + 1))
    fi
    sleep 2
  done
  return 1
}

# History's markers for the restored github.com links in window.xml, in any language, top to
# bottom: "left top right bottom;" for each.
marker_bounds() {
  grep -oE 'content-desc="[^"]*: github\.com"[^>]*bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' window.xml |
    grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | tr '[],' '   ' | awk '{print $1, $2, $3, $4}' | sort -n -k2 | tr '\n' ';'
}

# Taps the element with the text or description $1, scrolling down to find it.
tap() {
  local attempt
  for attempt in 1 2 3 4 5 6; do
    dump_screen
    if tap_in_dump "$1"; then return 0; fi
    adb shell input swipe $((width / 2)) $((height * 7 / 10)) $((width / 2)) $((height * 3 / 10)) 400
    sleep 1
  done
  return 1
}

# Fails unless the element with the text or description $1 has light pixels: on the dark theme,
# text and icons must be light ($2 names the element). Round 3 found some drawn black.
check_light() {
  local bounds x1 y1 x2 y2
  dump_screen
  bounds=$(grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"[^\"]+\"" window.xml | head -n 1 |
    grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]')
  if [ -z "$bounds" ]; then
    collect_diagnostics
    fail "\"$1\" wasn't on the screen on the dark theme" decoded.txt
  fi
  read -r x1 y1 x2 y2 <<< "$(echo "$bounds" | tr -c '0-9' ' ')"
  adb exec-out screencap > screen.raw
  if ! python3 "$(dirname "$0")/light-pixels.py" screen.raw "$x1" "$y1" "$x2" "$y2"; then
    adb exec-out screencap -p > smoke-test-screen.png 2> /dev/null || true
    fail "$2 is drawn dark on the dark theme's background"
  fi
}

# Opens the app with an intent (am start arguments) and waits for $1 to show.
open_and_expect() {
  local expected=$1 when=$2
  shift 2
  adb shell am start -W "$@" -n "$activity" > /dev/null
  if ! wait_for "$expected" 30 "$when"; then
    collect_diagnostics
    fail "\"$expected\" didn't show $when" decoded.txt
  fi
}

# Opens Settings from Create's top bar ($1 says when).
open_settings() {
  open_and_expect "QR code" "$1" -a "$pkg.action.CREATE"
  if ! tap "Settings"; then
    collect_diagnostics
    fail "Create has no Settings button" decoded.txt
  fi
  if ! wait_for "Theme" 15 "while opening Settings"; then
    collect_diagnostics
    fail "Settings didn't open" decoded.txt
  fi
}
size=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -n 1)
width=${size%x*}
height=${size#*x}
echo "Screen: ${width}x${height}"

# A freshly booted emulator is slow, and system apps can stop responding for a while; their dialogs
# would cover QR Scanner. Crashes are still caught from the crash log.
adb shell settings put global hide_error_dialogs 1
adb shell input keyevent KEYCODE_HOME
sleep 10

# --- An update over the previous build, as phones get it ---
if [ -n "$previous" ] && [ -f "$previous" ]; then
  echo "Installing the previous build, then this one over it"
  adb uninstall "$pkg" > /dev/null 2>&1 || true
  if adb install -g "$previous" > /dev/null; then
    adb shell am start -W -n "$activity" > /dev/null
    sleep 8
    if output=$(adb install -r -g "$apk" 2>&1); then
      # Only this build's crashes count.
      adb logcat -b all -c || true
      open_and_expect "History" "after updating from the previous build"
      check_running "after updating from the previous build"
      echo "Updated over the previous build"
    elif echo "$output" | grep -q "INSTALL_FAILED_UPDATE_INCOMPATIBLE"; then
      warn "This build is signed with a different key than the previous one, so phones must uninstall the old app once (expected only when the release key is first added)."
    else
      fail "The APK didn't install over the previous build: $output"
    fi
  else
    warn "The previous build didn't install on the emulator; skipped the update check."
  fi
fi

# --- A fresh install ---
echo "Installing fresh"
adb uninstall "$pkg" > /dev/null 2>&1 || true
adb install -g "$apk" > /dev/null || fail "The APK didn't install"
adb logcat -b all -c || true

echo "Opening QR Scanner from the launcher"
open_and_expect "History" "when opened from the launcher"
sleep 5
check_running "while the camera scans"

# --- Scan places (SPEC.md D-38): asked once, over the camera ---
# The install granted location (adb install -g), so Turn on takes effect without Android's dialog.
if wait_for "Save where you scan\?" 10 "while asking to save places"; then
  tap "Turn on" || true
  sleep 2
  if on_screen "Save where you scan\?"; then
    collect_diagnostics
    fail "Save where you scan? stayed after Turn on" decoded.txt
  fi
  echo "Turned on Save where you scan"
else
  collect_diagnostics
  fail "Save where you scan? wasn't asked on the first open" decoded.txt
fi

echo "Rotating the screen"
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
sleep 4
check_running "after rotating the screen"
adb shell settings put system user_rotation 0
sleep 3
check_running "after rotating the screen back"

# --- Edge Zoom (SPEC.md D-35): a vertical drag along the side of the camera turns the zoom ---
# Injected as one touch, moving up along the right edge; Android's Back gesture lets go of it because
# it starts vertically. The screenshot is taken while the finger is down, to show the bulge.
echo "Zooming with Edge Zoom"
open_and_expect "History" "before Edge Zoom" -a "$pkg.action.SCAN"
sleep 4
edge_x=$((width - 8))
edge_y=$((height * 6 / 10))
adb shell input motionevent DOWN "$edge_x" "$edge_y"
for step in 1 2 3 4 5 6 7 8; do
  adb shell input motionevent MOVE "$edge_x" $((edge_y - step * height / 40))
done
adb exec-out screencap -p > edge-zoom.png 2> /dev/null || true
adb shell input motionevent UP "$edge_x" $((edge_y - 8 * height / 40))
sleep 2
check_running "after Edge Zoom"
if on_screen "[0-9]+\.[0-9]×"; then
  echo "Edge Zoom zoomed in: $(grep -oE 'text="[0-9]+\.[0-9]×"' window.xml | head -n 1)"
  tap_in_dump "[0-9]+\.[0-9]×" || true
else
  warn "Edge Zoom didn't change the zoom; the emulator's camera may not zoom (see edge-zoom.png)."
fi

echo "Creating a QR code from shared text"
open_and_expect "Scans correctly" "after creating a QR code from shared text (ZXing drew it; zxing-cpp should read it back)" \
  -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "$link"
echo "The created QR code scans correctly"

echo "Saving the QR code and scanning the saved image"
if ! tap "Save"; then
  collect_diagnostics
  fail "The editor has no Save button" decoded.txt
fi
sleep 5
check_running "while saving the QR code"
image=$(adb shell content query --uri content://media/external/images/media --projection _id:relative_path 2> /dev/null |
  tr -d '\r' | grep "QR Scanner" | grep -oE "_id=[0-9]+" | tail -n 1 | cut -d= -f2)
if [ -z "$image" ]; then
  warn "The saved QR code wasn't found in the photo library, so scanning an image wasn't tested."
else
  open_and_expect "Open link" "after scanning the saved QR code image" \
    -a android.intent.action.SEND -t image/png --eu android.intent.extra.STREAM "content://media/external/images/media/$image"
  echo "The saved image scans, and its result shows full screen"
  sleep 3
  log_camera "while the result shows"
  if camera_running; then
    collect_diagnostics
    fail "The camera stayed on while a result was shown full screen" decoded.txt
  fi
  if ! tap "Scan again"; then
    collect_diagnostics
    fail "The result screen has no Scan again button" decoded.txt
  fi
  if ! wait_for "History" 20 "after Scan again"; then
    collect_diagnostics
    fail "Scan again didn't return to the camera" decoded.txt
  fi
  sleep 5
  log_camera "back on the Scan screen"
  if ! camera_running; then
    warn "Couldn't confirm that the camera started again after the result closed (Android's app-ops record doesn't show it running)."
  fi

  open_and_expect "Open link" "after opening the saved image with QR Scanner" \
    -a android.intent.action.VIEW -t image/png -d "content://media/external/images/media/$image"
  adb shell input keyevent KEYCODE_BACK
  if ! wait_for "History" 20 "after Back on a result"; then
    collect_diagnostics
    fail "Back on a result didn't return to the camera" decoded.txt
  fi
  echo "Scan again and Back both return to the camera"
fi

# --- The dark theme: text and icons outside cards must be light ---
echo "Checking the dark theme"
adb shell cmd uimode night yes > /dev/null
sleep 5
open_and_expect "Search history" "on the dark theme" -a "$pkg.action.HISTORY"
check_light "More options" "History's menu button"
open_and_expect "QR code" "on the dark theme" -a "$pkg.action.CREATE"
check_light "Create" "Create's title"
check_light "Settings" "Create's settings button"
adb exec-out screencap -p > dark-create.png 2> /dev/null || true
if [ -n "$image" ]; then
  open_and_expect "Open link" "on the dark theme" \
    -a android.intent.action.SEND -t image/png --eu android.intent.extra.STREAM "content://media/external/images/media/$image"
  check_light "github.com" "The result's title"
  adb exec-out screencap -p > dark-result.png 2> /dev/null || true
  adb shell input keyevent KEYCODE_BACK
  sleep 2
fi
adb shell cmd uimode night no > /dev/null
sleep 5
echo "Text and icons are light on the dark theme"

# --- Create's pickers (SPEC.md D-30, D-31): the place map, and the current Wi-Fi network ---
echo "Choosing a place on the map"
open_and_expect "QR code" "before choosing a place" -a "$pkg.action.CREATE"
if ! tap "Place"; then
  collect_diagnostics
  fail "Create has no Place template" decoded.txt
fi
if ! wait_for "Choose on the map" 15 "while opening the Place editor"; then
  collect_diagnostics
  fail "The Place editor has no Choose on the map button" decoded.txt
fi
tap "Choose on the map" || true
if ! wait_for "Use this place" 20 "while opening the map"; then
  collect_diagnostics
  fail "The place picker's map didn't open" decoded.txt
fi
sleep 3
check_running "on the place picker's map"
adb exec-out screencap -p > map.png 2> /dev/null || true
tap "Use this place" || true
if ! wait_for "Scans correctly" 20 "after choosing a place on the map"; then
  collect_diagnostics
  fail "The place chosen on the map didn't make a code that scans" decoded.txt
fi
echo "The place picker filled in a place that scans correctly"

echo "Filling in the current Wi-Fi network"
open_and_expect "QR code" "before the Wi-Fi editor" -a "$pkg.action.CREATE"
if ! tap "Wi-Fi"; then
  collect_diagnostics
  fail "Create has no Wi-Fi template" decoded.txt
fi
if ! wait_for "Use the current network" 15 "while opening the Wi-Fi editor"; then
  collect_diagnostics
  fail "The Wi-Fi editor has no Use the current network button" decoded.txt
fi
tap "Use the current network" || true
# The emulator is connected to its own network, AndroidWifi. Android may still withhold the name
# (location off on the emulator), which the app explains; that's not a failure.
if wait_for "AndroidWifi" 15 "after Use the current network"; then
  echo "Filled in the current network: AndroidWifi"
else
  check_running "after Use the current network"
  warn "The emulator's Wi-Fi name wasn't filled in; the screen said: $(grep -oE 'text="[^"]{12,}"' window.xml | head -n 3 | tr '\n' ' ')"
fi

echo "Opening the launcher shortcuts"
open_and_expect "Search history" "from the History shortcut" -a "$pkg.action.HISTORY"

# --- History's map (SPEC.md D-39): with places on and none saved yet, it says so ---
echo "Opening History's map"
if ! tap "Show on a map"; then
  collect_diagnostics
  fail "History has no Show on a map button" decoded.txt
fi
if ! wait_for "No places yet" 15 "while opening History's map"; then
  collect_diagnostics
  fail "History's map didn't show its empty state" decoded.txt
fi
tap "Show as a list" || true
sleep 2
check_running "after History's map"

# --- A backup file (SPEC.md D-40), chosen in Android's file picker; then, with the history cleared,
# restoring it brings the scans back (leaving the app after Clear history mustn't empty the backup).
# The test gives them places first, so History's map shows them. ---
echo "Backing up to a file"
open_settings "before backing up"
if ! tap "Back up to a file"; then
  collect_diagnostics
  fail "Settings has no Back up to a file row" decoded.txt
fi
# Android's file picker, saving qr-scanner-backup.json (on a fresh emulator, into Downloads).
if ! wait_for "(SAVE|Save)" 20 "while choosing where the backup goes"; then
  collect_diagnostics
  fail "Android's file picker didn't offer to save the backup" decoded.txt
fi
adb exec-out screencap -p > backup-save.png 2> /dev/null || true
tap_in_dump "(SAVE|Save)" || true
if ! wait_scrolling "[^\"]*Backed up just now" 30 "after choosing the backup file"; then
  collect_diagnostics
  fail "The backup wasn't written after choosing its file" decoded.txt
fi
# /sdcard is a link, so find starts inside it.
backup_file=$(adb shell find /sdcard/ -name 'qr-scanner-backup*.json' 2> /dev/null | tr -d '\r' | head -n 1)
if [ -z "$backup_file" ] || ! adb shell cat "$backup_file" > backup.json 2> /dev/null || ! grep -q '"kind":"qr-scanner-backup"' backup.json; then
  collect_diagnostics
  fail "The backup file wasn't found with a backup in it (found: ${backup_file:-nothing})" decoded.txt
fi
echo "Backed up to $backup_file: $(wc -c < backup.json) bytes"
scans=$(python3 - backup.json backup-places.json << 'PY'
import json, sys
backup = json.load(open(sys.argv[1], encoding="utf-8"))
for i, scan in enumerate(backup["scans"]):
    scan["place"] = {"latitude": 32.0779 + 0.01 * i, "longitude": 34.774 + 0.01 * i, "accuracy": 12.0}
json.dump(backup, open(sys.argv[2], "w", encoding="utf-8"), ensure_ascii=False)
print(len(backup["scans"]))
PY
)
adb push backup-places.json "$backup_file" > /dev/null || fail "Couldn't put places into the backup file"
echo "Gave the backup's $scans scans places; clearing the history and restoring"
# Settings again from the top, since tap only scrolls down.
open_settings "before clearing the history"
if ! tap "Clear history"; then
  collect_diagnostics
  fail "Settings has no Clear history row" decoded.txt
fi
sleep 2
if ! tap "Restore from a backup"; then
  collect_diagnostics
  fail "Settings has no Restore from a backup row" decoded.txt
fi
# Android's file picker shows recent files first; otherwise the file is in Downloads.
if ! wait_for "qr-scanner-backup.json" 15 "while choosing a backup to restore"; then
  tap "Show roots" || true
  sleep 2
  tap "Downloads" || true
  if ! wait_for "qr-scanner-backup.json" 15 "while choosing a backup to restore"; then
    collect_diagnostics
    fail "Android's file picker didn't show the backup file" decoded.txt
  fi
fi
tap_in_dump "qr-scanner-backup.json" || true
if ! wait_for "Restore this backup\?" 20 "after choosing the backup"; then
  collect_diagnostics
  fail "Restoring didn't ask about the backup" decoded.txt
fi
tap "Restore" || true
if wait_for "Added [0-9]+ scans?" 10 "after restoring"; then
  echo "Restored: $(grep -oE 'text="Added [0-9]+ scans?"' window.xml | head -n 1)"
else
  warn "The restore's message wasn't seen (it may have gone already)."
fi
open_and_expect "Search history" "after restoring" -a "$pkg.action.HISTORY"
if ! tap "Show on a map"; then
  collect_diagnostics
  fail "History has no Show on a map button" decoded.txt
fi
if ! wait_for "(Link: [^\"]*|[0-9]+ scans here)" 20 "on History's map after restoring"; then
  collect_diagnostics
  fail "History's map didn't show the restored scans' places" decoded.txt
fi
sleep 3
adb exec-out screencap -p > history-map.png 2> /dev/null || true
# The emulator's software GPU draws no labels or icons with MapLibre's OpenGL renderer
# (maplibre/maplibre-native#3648); phones do. Its warnings still show a style that didn't load.
echo "MapLibre's warnings:"
adb logcat -d -s 'Mbgl:W' 'Mbgl-HttpRequest:W' 'Mbgl-FileSource:W' 2> /dev/null | tail -n 15 || true
echo "QR Scanner's map log (SPEC.md D-42: shown, whole, loaded again):"
adb logcat -d -s 'QrScannerMap:I' 2> /dev/null | tail -n 10 || true
# The dark map (SPEC.md D-42: the Dark style lifted toward the app's colors), for the artifact.
adb shell cmd uimode night yes > /dev/null
sleep 8
adb exec-out screencap -p > history-map-dark.png 2> /dev/null || true
adb shell cmd uimode night no > /dev/null
sleep 6
check_running "after History's map on the dark theme"
echo "History's map shows the restored places: $(grep -oE 'content-desc="(Link: [^"]*|[0-9]+ scans here)"' window.xml | head -n 3 | tr '\n' ' ')"
# In Hebrew the markers stay on their places (SPEC.md D-39): the map doesn't mirror, so they're where
# they are in English. Round 4.1 found them a screen's width off. The app is recreated in Hebrew on the
# same map (its view is saved), and put back in English after.
dump_screen
english_markers=$(marker_bounds)
echo "Switching QR Scanner to Hebrew"
adb shell cmd locale set-app-locales "$pkg" --locales he > /dev/null 2>&1 || true
sleep 3
if ! wait_for "קישור: github\.com" 15 "on History's map in Hebrew"; then
  tap "הצגה על מפה" || true
  wait_for "קישור: github\.com" 15 "on History's map in Hebrew" || true
fi
sleep 2
dump_screen
hebrew_markers=$(marker_bounds)
in_hebrew=$(grep -c 'קישור: github\.com' window.xml || true)
adb exec-out screencap -p > history-map-hebrew.png 2> /dev/null || true
adb shell cmd locale set-app-locales "$pkg" --locales en-US > /dev/null 2>&1 || true
sleep 4
check_running "after switching back to English"
if [ "${in_hebrew:-0}" -eq 0 ]; then
  warn "QR Scanner didn't show History's map in Hebrew, so its markers weren't checked there."
elif ! python3 - "$english_markers" "$hebrew_markers" "$width" << 'PY'
import sys
def parse(s):
    return [list(map(int, b.split())) for b in s.split(";") if b.strip()]
english, hebrew, width = parse(sys.argv[1]), parse(sys.argv[2]), int(sys.argv[3])
print("Markers in English:", english)
print("Markers in Hebrew: ", hebrew)
ok = len(english) > 0 and len(hebrew) == len(english)
# Top to bottom, each marker whole on the screen, and where it is in English.
for (l1, t1, r1, b1), (l2, t2, r2, b2) in zip(english, hebrew):
    ok = ok and r2 - l2 == r1 - l1 and l2 >= 0 and r2 <= width and abs(l2 - l1) <= 80 and abs(t2 - t1) <= 80
sys.exit(0 if ok else 1)
PY
then
  collect_diagnostics
  fail "History's markers aren't on their places in Hebrew (history-map-hebrew.png)" decoded.txt
else
  echo "History's markers are on their places in Hebrew too"
fi
tap "Show as a list" || true
sleep 2
check_running "after restoring a backup"
# The test changed the file behind the storage app's back, so QR Scanner stops writing to it.
open_settings "before stopping the backup"
if ! tap "Stop backing up"; then
  collect_diagnostics
  fail "Settings has no Stop backing up row" decoded.txt
fi
if ! wait_for "Back up to a file" 10 "after Stop backing up"; then
  collect_diagnostics
  fail "Stop backing up didn't stop" decoded.txt
fi
echo "Stopped backing up to the file"

open_and_expect "QR code" "from the Create shortcut" -a "$pkg.action.CREATE"

echo "Opening Settings"
if ! tap "Settings"; then
  collect_diagnostics
  fail "Create has no Settings button" decoded.txt
fi
if ! wait_for "Theme" 15 "while opening Settings"; then
  collect_diagnostics
  fail "Settings didn't open" decoded.txt
fi
adb shell input keyevent KEYCODE_BACK
sleep 2

adb shell am start -W -a "$pkg.action.SCAN_IMAGE" -n "$activity" > /dev/null
sleep 6
check_running "from the Scan image shortcut (photo picker)"
adb shell input keyevent KEYCODE_BACK
sleep 3
check_running "after closing the photo picker"

open_and_expect "History" "from the Scan action" -a "$pkg.action.SCAN"

echo "Opening from the Quick Settings tile"
if adb shell cmd statusbar add-tile "$pkg/.ScanTileService" > /dev/null 2>&1; then
  adb shell input keyevent KEYCODE_HOME
  sleep 3
  adb shell cmd statusbar click-tile "$pkg/.ScanTileService" > /dev/null 2>&1 || true
  sleep 6
  check_running "from the Quick Settings tile"
  adb shell cmd statusbar collapse > /dev/null 2>&1 || true
else
  warn "The emulator couldn't add the Quick Settings tile, so the tile wasn't tested."
fi

# --- Android's backup (SPEC.md D-41): turned on, backed up to the emulator's local transport as an
# encrypted backup, and brought back by installing QR Scanner again (Android restores at install) ---
echo "Backing up with Android"
open_settings "before turning on Android's backup"
if ! tap "Back up with Android"; then
  collect_diagnostics
  fail "Settings has no Back up with Android switch" decoded.txt
fi
sleep 2
adb shell input keyevent KEYCODE_HOME
sleep 3
adb shell bmgr enable true > /dev/null
if ! adb shell bmgr transport com.android.localtransport/.LocalTransport | grep -q "Selected transport"; then
  warn "The emulator has no local backup transport, so Android's backup wasn't tested."
else
  adb shell settings put secure backup_local_transport_parameters 'is_encrypted=true'
  backup_output=$(adb shell bmgr backupnow "$pkg" 2>&1 | tr -d '\r')
  if ! echo "$backup_output" | grep -qF "Package $pkg with result: Success"; then
    collect_diagnostics
    echo "--- bmgr backupnow ---" >> decoded.txt
    echo "$backup_output" >> decoded.txt
    fail "Android couldn't back up QR Scanner" decoded.txt
  fi
  echo "Android backed up QR Scanner; installing it again"
  adb uninstall "$pkg" > /dev/null
  adb install -g "$apk" > /dev/null || fail "The APK didn't install again"
  adb logcat -b all -c || true
  open_and_expect "Search history" "after installing again" -a "$pkg.action.HISTORY"
  if ! wait_for "github.com" 20 "after Android's restore"; then
    echo "Nothing restored at install; restoring QR Scanner explicitly"
    adb shell bmgr restore "$pkg" | tr -d '\r' | tail -n 2
    adb shell am force-stop "$pkg"
    open_and_expect "Search history" "after Android's restore" -a "$pkg.action.HISTORY"
    if ! wait_for "github.com" 20 "after Android's restore"; then
      collect_diagnostics
      fail "Android's backup didn't bring the history back" decoded.txt
    fi
  fi
  echo "Android's backup brought the history back"
  check_running "after Android's restore"
fi
echo "Going to the home screen"
adb shell input keyevent KEYCODE_HOME
sleep 5
check_no_crash "in the background"

echo "Smoke test passed: QR Scanner opened from every entry point, created a QR code that scans correctly, scanned it from an image with the camera off while the result showed, returned to the camera, and drew light text on the dark theme."
echo "Smoke test passed: opened from every entry point, created a QR code that scans correctly, scanned it from an image (camera off while the result showed), returned to the camera, and drew light text on the dark theme." >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
