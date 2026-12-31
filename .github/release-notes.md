## Round 4.2 (hotfix): maps that load

**Fixed**
- **Maps load whole.** A piece of the map whose download broke off (common on mobile data) stayed empty for good; now each download is tried again, and pieces still missing are loaded again a few seconds later, until the map is complete.
- **No more blank map while it loads:** the map shows once its streets are in, behind a short loading veil, and opens sooner (its style is prepared ahead).
- **In Hebrew, the markers are on their places.** They were still a screen's width off. The map's credit reads the right way round too.

**To test**
1. In Hebrew, *History →* map button: the markers sit on their places and move with the map.
2. Open the map on mobile data, drag far and zoom: no squares stay empty or blurry.
3. *Settings → Performance*: how long the last map took to show and to complete, and how often maps were loaded again.

## Round 4.1 (hotfix): maps like Kav's

**What's new**
- **New maps**, drawn like Kav's: crisp vector maps (MapLibre, with OpenFreeMap's maps of OpenStreetMap data). Labels show one name in the app's language. The dark map is a little lighter than Kav's, with readable street names, and takes the app's colors, wallpaper colors included.
- **Map theme** in *Settings → Colors*: System, Light or Dark, separate from the app's theme.
- **History's map fills the screen**, with the search and filters floating over it.

**Fixed**
- In Hebrew, markers moved opposite to the map and drifted off the screen.
- History's map was cut off under the filters.

**To test**
1. *History →* map button: the map fills the screen; drag it and zoom. Markers stay on their places, in Hebrew too.
2. *Settings → Colors → Map theme*: try Dark and Light; then System, and switch the phone's dark mode.
3. *Create → Place → Choose on the map*, and a scan's details: the same new map.

**Heads-up**
- The app is bigger: about 18 MB instead of 7 MB, for the map library. You chose this.
- Maps load from OpenFreeMap (`tiles.openfreemap.org`) instead of OpenStreetMap's servers; it sees which areas are shown, never your scans.

## Round 4 (v0.4): Edge Zoom, hard codes, your scans on a map, and backups

**What's new**
- **Edge Zoom.** Slide a finger up or down along either side of the camera to zoom: up zooms in, down zooms out, from wherever the zoom was. A soft bulge follows your finger, the zoom shows beside it, and you feel a light tick every 10% and a firmer one at 1×, 2×, 3× and 5×, like a dial. Tap to focus and pinch work as before, and swiping in from the side is still Back. *Settings → Edge zoom* turns it off.
- **Hard codes read better:**
  - a newer scanning engine (zxing-cpp 3.2.3) finds blurry QR codes it used to miss;
  - sharper camera frames (1920×1080 instead of 1280×720);
  - frames take turns at different ways of reading, such as filling small gaps for dotted or worn print;
  - a code that's seen but not read gets a second, closer look; the camera focuses on it and says *Hold steady*, and zooms in on small codes (up to 3×, *Settings → Zoom in on small codes*);
  - pictures and screenshots try harder too.
- **Your scans on a map.** QR Scanner asks once: *Save where you scan?* If you turn it on, each camera scan keeps where it happened (your location is read for a moment after the scan, never tracked), and places stay on your phone.
  - History has a map button next to the search: markers show each scan's type and merge into numbered groups; tap one for the scan, tap a group to zoom in. Search and filters work on the map too.
  - A scan's details show where it was scanned on a small map, with *Open in maps* and *Remove place*.
  - *Settings → History*: turn it off, or delete all saved places (with Undo). *Export as CSV* adds latitude and longitude.
- **Backups** (*Settings → Backup*):
  - *Back up to a file*: choose where on Android's file screen, such as Google Drive. QR Scanner keeps that file up to date with your history (stars and places included) and settings whenever you leave the app after a change.
  - *Restore from a backup*: shows what a backup holds and adds the scans you don't have, on this phone or a new one; its settings too if you like.
  - *Back up with Android*: also puts them in Android's own backup to your Google account, only when it's end-to-end encrypted.

**To test**
1. On the camera, rest a thumb on the right or left edge and slide up: a bulge appears, the zoom counts up beside it and you feel ticks. Slide down to zoom out. Tap the "2.0×" chip to go back to 1×.
2. Swipe in from the side: Back still works.
3. Scan a small QR code from a distance, or a worn or dotted one: it reads, or the camera zooms in and says *Hold steady*.
4. *Settings → Performance → Camera frames* shows 1920 × 1080 (1280 × 720 if your phone was too slow for it).
5. Open the app: *Save where you scan?* appears over the camera. Tap *Turn on* and allow location (precise or approximate).
6. Scan a few codes in different places, then *History →* map button: markers where you scanned; tap one, then a group. Open a scan's details: its place is on a small map.
7. *Settings → Backup → Back up to a file*, choose Google Drive (or Downloads) and save. The row says *Backed up just now*. Scan something, leave the app, come back: it backed up again.
8. *Restore from a backup*, choose that file: it says how many scans it holds; *Restore* says *Nothing new* (they're all here). Clear the history first to see them come back.

**Heads-up**
- 1920×1080 frames take about twice the work to read. If a phone takes more than 0.14 s per frame on average, QR Scanner switches to 1280×720 by itself from the next time the camera starts.
- Map pictures come from OpenStreetMap while a map is open, so it sees which areas are shown (not your scans). An approximate location can be off by a couple of kilometers, so those markers are rough.
- The backup file isn't encrypted (you chose no password): it's as private as the place you keep it. Android's own backup may not restore apps installed outside the Play Store on a new phone; the backup file always works.
- Android may ask to allow installs from your browser, and Play Protect may warn about an unknown app: tap *Install anyway*.