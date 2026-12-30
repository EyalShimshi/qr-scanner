## Round 4 (v0.4): Edge Zoom, and hard codes read better

**What's new**
- **Edge Zoom.** Slide a finger up or down along either side of the camera to zoom: up zooms in, down zooms out, from wherever the zoom was. A soft bulge follows your finger, the zoom shows beside it, and you feel a light tick every 10% and a firmer one at 1×, 2×, 3× and 5×, like a dial. Tap to focus and pinch work as before, and swiping in from the side is still Back. *Settings → Edge zoom* turns it off.
- **Hard codes read better:**
  - a newer scanning engine (zxing-cpp 3.2.3) finds blurry QR codes it used to miss;
  - sharper camera frames (1920×1080 instead of 1280×720);
  - frames take turns at different ways of reading, such as filling small gaps for dotted or worn print;
  - a code that's seen but not read gets a second, closer look; the camera focuses on it and says *Hold steady*, and zooms in on small codes (up to 3×, *Settings → Zoom in on small codes*);
  - pictures and screenshots try harder too.

**To test**
1. On the camera, rest a thumb on the right or left edge and slide up: a bulge appears, the zoom counts up beside it and you feel ticks. Slide down to zoom out. Tap the "2.0×" chip to go back to 1×.
2. Swipe in from the side: Back still works.
3. Scan a small QR code from a distance, or a worn or dotted one: it reads, or the camera zooms in and says *Hold steady*.
4. *Settings → Performance → Camera frames* shows 1920 × 1080 (1280 × 720 if your phone was too slow for it).

**Heads-up**
- 1920×1080 frames take about twice the work to read. If a phone takes more than 0.14 s per frame on average, QR Scanner switches to 1280×720 by itself from the next time the camera starts.
- More of round 4 is coming: where you scanned, on a map, and backups to Google Drive.
- Android may ask to allow installs from your browser, and Play Protect may warn about an unknown app: tap *Install anyway*.