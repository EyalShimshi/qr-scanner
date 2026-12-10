## Round 2 (v0.2): full-screen results and a firmer vibration

**What's new**
- **Results open full screen.** A scanned code's result fills the screen, and the camera turns off while you read it: the camera light in the status bar goes out.
- **Back, or the new *Scan again* button, turns the camera on again.** The code you just read is ignored until it's been out of view for a moment, so it doesn't pop up again.
- **A firmer vibration when a code is found:** one strong pulse instead of the light tick, so you feel it even through a case. *Settings → Vibrate* still turns it off.
- **QR Scanner has a page on [www.shimshii.com/qr-scanner](https://www.shimshii.com/qr-scanner/)**, with a download button that always offers the newest build.

**Fixed**
- Tapping a back arrow (or *Scan again*) twice quickly could also close the screen below it and leave the app empty.
- Deleting a code from its details went back to the Scan tab instead of History.
- Health certificates showed a plain square instead of their lock icon.

**To test**
1. Install this build over 0.1: it updates in place and keeps your history.
2. Scan any QR code: you feel a firm buzz, and the result fills the screen. The green camera dot in the status bar goes away.
3. Press Back (or *Scan again*): the camera comes back. Keep pointing at the same code: it doesn't open again until you point away for a moment.
4. Scan a screenshot with the photos button on the Scan screen: its result opens full screen too.
5. Turn on continuous scanning (the burst button): codes still collect in the tray, and the camera stays on.
6. Turn off Settings → Vibrate: the next scan doesn't vibrate.

**Heads-up**
- Android now lists "control vibration" among the app's permissions. It's granted at install and never asked about; the camera is still the only permission the app asks for.
- Android may ask to allow installs from your browser, and Play Protect may warn about an unknown app: tap *Install anyway*.
