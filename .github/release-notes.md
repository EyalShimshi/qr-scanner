## Round 3 (v0.3): readable in dark mode, quicker, Create fills things in for you, every kind of barcode, and updates itself

**What's new**
- **Readable in dark mode.** Text and icons that were black on the dark background are light now: the result's text, History's ⋮ button, Create's title and settings button.
- **Much quicker screens.** Tabs and screens change with a 150 ms fade instead of 0.7 seconds.
- **Animations off means off.** With *Settings → Animations* off nothing moves: screens, switches, menus and buttons change at once.
- **Choose instead of typing in Create:**
  - *Contact:* **Choose a contact** fills in the name, number, email, company, address and the rest.
  - *Phone* and *SMS:* the contacts button in the number field picks a number.
  - *Email:* while you type an address, chips finish it: @gmail.com, @outlook.com, @walla.co.il…
  - *Wi-Fi:* **Use the current network** fills in the network you're connected to and its security.
  - *Place:* **Choose on the map** opens a map: drag it under the pin, search for a place, or jump to your location.
- **26 kinds of codes besides QR,** in three groups (2D codes; products and books; shipping and industry), each with an icon shaped like the code. New: Micro QR, rMQR, MicroPDF417, MaxiCode, ISBN, GS1 DataBar (and Limited and Expanded), GS1-128, ITF-14, Code 39 Full ASCII, Telepen, Code 32 and PZN. Every code is still scanned back before you share it.
- **Fixed:** UPC-E codes made in Create were wrongly marked as not scanning correctly.
- **Updates from inside the app.** Once a day QR Scanner checks whether a new version is out. When there is one, it tells you once, puts a dot on the settings button, and offers it at the top of Settings: *Update* opens it in your browser, and Android installs it over this version. *Settings → About → Check for updates* turns the daily check off.

**To test**
1. Set the phone (or *Settings → Theme*) to dark: Create's title and gear, History's ⋮ and a result's text are white.
2. Switch tabs and open Settings: screens change almost at once. Turn off *Settings → Animations*: nothing moves at all.
3. Create → Contact → *Choose a contact*: allow contacts access once, and the fields fill in.
4. Create → Phone: tap the contacts button in the number field and pick a number (no permission needed).
5. Create → Email: type a name and tap *@gmail.com*.
6. Create → Wi-Fi → *Use the current network*: allow location once; the network's name and security fill in. Type the password yourself.
7. Create → Place → *Choose on the map*: search for a place or tap the target button, drag the map, then *Use this place*.
8. Settings → About → *Check now*: it says *Up to date* (this is the newest build). From the next build on, the app offers it by itself.
9. Create: the tiles are grouped, and each barcode's icon looks like its code. Make a MaxiCode, a Micro QR and a GS1 DataBar (*0950110153000*): each says *Scans correctly*. Scan them from the screen with another phone running QR Scanner.

**Heads-up**
- **New permissions, each asked only when you tap its button:** contacts (*Choose a contact*) and location (*Use the current network*, *My location* on the map). Android shows a Wi-Fi network's name only to apps allowed location, and no app can read saved Wi-Fi passwords.
- **QR Scanner now uses the internet,** only for the daily update check (a list of releases from GitHub) and the map's pictures from OpenStreetMap (about 0.5 to 1 MB the first time you look at an area, then kept on the phone). Map search uses Android's own place search. What you scan or create is never sent.
- Some of the new codes (MaxiCode, Telepen, Code 32, PZN, DataBar) are read by few other scanner apps; QR Scanner reads them all.
- Android may ask to allow installs from your browser, and Play Protect may warn about an unknown app: tap *Install anyway*.
