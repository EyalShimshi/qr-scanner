# SPEC-02 — Design

The look follows [DESIGN-PHILOSOPHY.md](DESIGN-PHILOSOPHY.md) (Material 3, calm, native). This file maps it onto a scanner.

## 1. Principles for a scanner

1. **The camera is the home.** The app opens on a live viewfinder; scanning needs zero taps.
2. **Feedback you can feel.** A firm vibration, the viewfinder snapping onto the code, the result sliding in. Every press reacts at once.
3. **See before you act.** A code is a stranger's message: show what it is and where it goes, then offer the action.
4. **One obvious action.** Each content type has a primary action; the rest are secondary.
5. **Quiet chrome over the camera.** Translucent tonal buttons; no clutter over the picture.

## 2. Design system

- **Colors:** dynamic (wallpaper) colors on Android 12+, otherwise the accent pick (default `#6750A4`), generated with DESIGN-PHILOSOPHY §2.2 (Shidur's `SeedScheme`). Theme: System · Light · Dark, plus Pure black. Over the camera, controls use `surfaceContainerHigh` at 80% with `onSurface` icons, so they read on any picture.
- **Type:** Roboto, the M3 scale; tabular figures for timings and counts.
- **Shapes:** content-type icon in a squircle (28% corners); grouped settings 24/4 dp, 2 dp gaps; code preview on a white 20 dp card; viewfinder corners 28 dp radius.
- **Icons:** Material Icons Round, bundled as vectors (Apache-2.0, `AppIcons.kt`); outlined for unselected tabs.
- **Content-type identity:** every type has an icon and a short name (Link, Wi-Fi, Contact…); the icon sits in a `secondaryContainer` squircle, the "artwork" of this app.

## 3. Information architecture

```mermaid
flowchart TD
    Launch([Launcher icon / Quick Settings tile]) --> Scan
    Shortcuts([Launcher shortcuts]) --> ScanImage[Photo picker] & History & Create
    ShareImage([Share / Open with: image]) --> ImageResult[Result screen: codes in the image]
    ShareText([Share: text or link]) --> Editor
    subgraph Tabs[Bottom navigation]
      Scan[Scan]
      History[History]
      Create[Create]
    end
    Scan -->|code found: camera off| Card[Result screen] -->|action| Apps([Browser, Wi-Fi dialog, Contacts, Calendar…])
    Card -->|Back / Scan again: camera on| Scan
    Scan -->|continuous| Tray[Session tray] --> SessionList[Session list] --> Detail
    Scan --> ScanImage --> ImageResult
    History --> Detail[Details] --> FullScreen[Full-screen code]
    Create --> Editor[Template editor] --> FullScreen
    Editor -->|Choose on the map| PlacePicker[Place picker: map, search, My location] -->|Use this place| Editor
    Editor -->|Choose a contact / number| ContactsApp([Android's contact picker])
    Editor -->|Share / Save| Apps
    Scan & History & Create --> Settings[Settings] --> Licenses[Open-source licenses]
```

## 4. Navigation and layout

- **Bottom navigation** (compact widths): Scan · History · Create, with labels; a **navigation rail** at 600 dp and wider. Settings is a gear icon at the top end of each tab.
- **Edge to edge.** The camera runs under the status bar; lists scroll under the navigation bar.
- **Back:** predictive back everywhere (`enableOnBackInvokedCallback`); the result screen and the editor close first, then the tab returns to Scan.
- **Tabs keep their place:** switching tabs in the navigation bar brings back the screen that was open there. Launcher shortcuts, the tile and content shared from other apps open their tab at its first screen.
- **Rotation and large screens:** the camera keeps working in landscape; lists cap their width at 640 dp.

## 5. Screens

### 5.1 Scan

```
┌────────────────────────────────┐
│ (⚡) (≡∞)            (🖼) (⚙) │  flashlight · continuous · scan image · settings
│                                │
│        ╭─        ─╮            │
│                                │  live camera, edge to edge
│        ╰─        ─╯            │  corners spring onto a found code
│                                │
│      [ Point at a code ]       │  hint pill (or "2.0×" zoom chip)
│ ┌────────────────────────────┐ │
│ │ 3 codes · example.com   ›  │ │  continuous-mode tray
│ └────────────────────────────┘ │
├────────────────────────────────┤
│   [Scan]    History    Create  │
└────────────────────────────────┘
```

- The viewfinder is a soft frame of four rounded corners, 70% of the shorter side; everything visible on screen is scanned, not only the frame.
- Tap to focus shows a ring that shrinks and fades; pinch zooms; a "1.0×" chip appears while zoomed and resets on tap.
- **Edge Zoom** (SPEC.md D-35): no visible control. A finger resting on either side makes a small bulge peek in from the edge; once it moves 12 dp up or down, the bulge reaches 28 dp in (more when dragging fast), follows the finger, and a "1.8×" readout shows beside it, above the thumb; on release both spring back and fade. The bulge is a bell of two cubic Béziers in `surfaceContainerHigh` at 85%:

```
 │╲
 │ ╲          ┌──────┐
 │  )  ←tip   │ 1.8× │   readout, while dragging
 │ ╱          └──────┘
 │╱
```

- **Save where you scan?** (D-38), once, when the app opens after the update (or once the camera is allowed): a `secondaryContainer` card above the hint, with a pin, "Places stay on this phone and are never sent anywhere", *Not now* and *Turn on*; scanning goes on behind it.
- **A code that's hard to read** (found but not read): the focus ring plays where it is, and after 0.7 s the hint reads *Hard to read: hold steady or move closer*; small codes near the middle are zoomed in (the zoom chip shows it).
- **No permission:** a centered card: camera icon, "Scan with your camera", "QR Scanner reads codes with the camera. Nothing leaves your phone.", *Allow camera* (or *Open settings*), *Scan an image instead*.
- **No camera:** the same card without the camera buttons.

### 5.2 Result screen (full screen)

```
┌────────────────────────────────┐
│ ←                          ☆  │  back to the camera · star
│ ╭──╮ Wi-Fi network             │  type (icon squircle + name)
│ ╰──╯ HomeNet                   │  main value, large
│  Security   WPA/WPA2           │  details
│  Password   ••••••••   (👁)    │
│ ┌────────────────────────────┐ │
│ │       Join network         │ │  primary action (filled)
│ └────────────────────────────┘ │
│ (Copy password) (Share)        │  secondary actions (tonal)
│  QR code · found in 0.4 s      │  metadata
│                                │
│ ┌────────────────────────────┐ │
│ │  ⌗  Scan again             │ │  outlined, at the bottom
│ └────────────────────────────┘ │
└────────────────────────────────┘
```

- **The camera is off** while a result shows (its light goes out); Back or *Scan again* turns it on, and the code just read is ignored until it has been out of view for 1.5 s.
- It slides in over the camera in 250 ms (fade and a short rise); Back reverses it, following the predictive back gesture.
- **Links:** host in `titleLarge`, full link below in `bodyMedium` (LTR, selectable); warnings as `errorContainer` rows with an icon and one line ("Shortened link: the real address is hidden"). Primary: *Open link*.
- **Several codes in an image:** chips above the content ("1 of 3") to switch.
- **Blocked link types:** no open action; a warning row says why.

### 5.3 History

```
┌────────────────────────────────┐
│ ( 🔍 Search history     ) (⚙) │  search pill + settings
│ [★ Starred] [Links] [Wi-Fi] ›  │  filter chips (scroll)
│ Today                          │
│ ╭──╮ example.com           ☆   │  row: type squircle, title,
│ ╰──╯ Link · 12:04              │  "type · time", star
│ ╭──╮ HomeNet               ★   │
│ ╰──╯ Wi-Fi · 11:58             │
│ Yesterday                      │
│ …                              │
├────────────────────────────────┤
│    Scan    [History]   Create  │
└────────────────────────────────┘
```

- Overflow menu: *Export as CSV*, *Clear history*. Long-press a row: *Copy*, *Share*, *Delete*.
- **Empty:** "No scans yet. Codes you scan show up here." + *Scan a code*. **History off:** "History is off" + *Turn on*. **No matches:** "Nothing matches “…”".
- **On a map** (D-39, D-42): the map/list button next to the search switches to a map that fills the screen, under the status bar; the search, the buttons (on `surfaceContainerHigh` circles) and the chips (on `surfaceContainerHigh`) float over it on a fade from `surface` at 92% to clear. Search and filters apply. The map is MapLibre's: OpenFreeMap's Liberty style, or on a dark map theme the Dark style lifted toward `surfaceContainer` (D-42, D-43); labels in the app's language.

```
┌────────────────────────────────┐
│ ( 🔍 Search history  ) (🗺) (⋮) │  map ↔ list
│ [★ Starred] [Links] [Wi-Fi] ›  │
│                          (⤢)  │  show all places
│      (🔗)        ⑫             │  a scan's marker (its type) · a group (how many)
│            (📶)                │
│ ┌────────────────────────────┐ │
│ │╭──╮ example.com         ☆ │ │  the tapped scan (or the scans at one spot)
│ │╰──╯ Link · Dec 30, 14:32   │ │
│ └────────────────────────────┘ │
│ [© OpenStreetMap contributors] │
├────────────────────────────────┤
│    Scan    [History]   Create  │
└────────────────────────────────┘
```

  - Markers: 36 dp circles in `primaryContainer` with the type's icon (`primary` when selected), groups 40 dp in `primary` with the count, both with a 2 dp `surface` ring and a soft shadow; 48 dp touch targets; screen readers hear "Link: example.com" or "12 scans here".
  - A group zooms in to frame its scans (gliding 350 ms; at once with motion off); when they're at one spot, the card lists them.
  - **Empty:** places off: "Your scans on a map" + *Turn on*; none yet: "No places yet" + *Scan a code*; none matching: "No matches", "No scans with a place match your search or filter." + *Show all*.

### 5.4 Details

- Top bar: back, type name, star, share, delete.
- The code on a white card (tap for full screen), then the result card's content and actions, then, for a camera scan with a place, **Where it was scanned**: a 160 dp still map with a pin (tap: History's map, centered there), "32.0779, 34.774 · within about 15 m" (with approximate location: "… · approximate, within about 2 km"), *Open in maps* and *Remove place* (with Undo); then metadata (date, format, source) and *Raw text* (expandable, monospace, selectable).

### 5.5 Create

```
┌────────────────────────────────┐
│ Create                    (⚙) │
│ QR code                        │
│ [Text] [Link] [Wi-Fi] [Contact]│  tiles: icon + label (20 dp)
│ [Email] [Phone] [SMS] [Place]  │
│ [Event]                        │
│ 2D codes                       │
│ [Data Matrix] [Aztec] [PDF417] │  barcode tiles: the code's shape
│ [Micro QR] [rMQR] [MicroPDF417]│
│ [MaxiCode]                     │
│ Products and books             │
│ [EAN-13] [EAN-8] [UPC-A] …     │
│ Shipping and industry          │
│ [Code 128] [GS1-128] [ITF] …   │
├────────────────────────────────┤
│    Scan     History  [Create]  │
└────────────────────────────────┘
```

- **Icons shaped like the code** (`FormatIcons`), so a format is found by its look: the QR family's finder squares (one for Micro QR, a long strip for rMQR), Data Matrix's L-shaped border, Aztec's square bullseye, PDF417's stacked rows, MaxiCode's rings among dots, retail codes' long guard bars (an open book over ISBN), DataBar's short wide bars, ITF-14's bearer frame, and each linear code's own rhythm of bars. They're drawn on the 24-unit icon grid; the dots are a fixed pattern, not real data. Barcode tiles show the icon larger (78% of the tile's icon box, against 50% for the QR templates' symbols).
- Barcode tiles are labeled with the symbology's own name, the same in every language.

### 5.6 Editor

```
┌────────────────────────────────┐
│ ←  Wi-Fi network               │
│ ┌────────────────────────────┐ │
│ │        ▓▓ ▓▓▓ ▓▓           │ │  live preview on white
│ └────────────────────────────┘ │
│   ✓ Scans correctly            │  self-check line
│ Network name  [HomeNet      ]  │
│ Password      [••••••••  👁 ]  │
│ Security [WPA/WPA2|WPA3|WEP|None]│
│ Hidden network            ( ) │
│ (Share) (Save) (Full screen) (Copy text) │
└────────────────────────────────┘
```

- Errors appear under the field ("EAN-13 needs 12 digits; the 13th is the check digit").
- **Filled in from the phone** (D-30, D-31): a tonal button at the top of the fields, full width:
  - Contact: *Choose a contact* (Android's contact picker; contacts access asked on the first use, else only the name).
  - Wi-Fi: *Use the current network* (name, security, hidden; location asked on the first use). A message says to type the password.
  - Place: *Choose on the map* (§5.8). The coordinate fields stay for typing.
  - Phone and SMS: a contacts icon at the end of the number field (Android's number picker, no permission).
  - Email (To) and Contact (Email): suggestion chips under the field finish the address: *@gmail.com*, *@outlook.com*, *@walla.co.il*… (left to right also in Hebrew).
- **Full screen:** white background, the code as large as fits, full brightness, the content text below; back or tap to close.

### 5.7 Settings

Groups (24/4 dp grouped cards): **Colors** (Theme segmented, Map theme segmented (System, Light, Dark; D-43), Pure black, Wallpaper colors, Accent swatches) · **Interface** (Animations, Language on Android 13+, Add to Quick Settings on 13+) · **Scanning** (Vibrate, Beep, Continuous scanning, Edge zoom, Zoom in on small codes) · **History** (Save history, Save where you scan, Allow location when it was taken away, Delete saved places, Clear history) · **Backup** (*Back up to a file*; once chosen, *Back up now* with "qr-scanner-backup.json · Backed up 5 minutes ago" or what went wrong, and *Stop backing up*; *Restore from a backup*; Back up with Android) · **Performance** (Camera ready, Decoding a frame, Code found after, Camera frames) · **About** (Version, Check for updates switch, *Check now* / *Update to 0.3.N* with its status, Source code, Report a problem, Open-source licenses, privacy line, trademark notice).

**Backups** (D-40, D-41): *Back up to a file* and *Choose the backup file again* open Android's file picker to save `qr-scanner-backup.json`; *Restore from a backup* opens it to choose a file. A restore asks first:

```
┌──────────────────────────────────┐
│ Restore this backup?             │
│ Backed up Dec 30, 2026, 14:32    │
│ 142 scans · 37 with a place      │
│ Scans you already have stay as   │
│ they are; the rest are added.    │
│ [✓] Also restore its settings    │
│                 Cancel  Restore  │
└──────────────────────────────────┘
```

The checkbox starts on when the history is empty (a new phone). Afterwards a snackbar: "Added 105 scans", or "Nothing new: every scan in it is already here"; a file that isn't a backup: "This file isn't a QR Scanner backup". After Android's own restore, the first open says "Android's backup brought back 142 scans".

**A newer version** (D-29): announced once with a snackbar (*QR Scanner 0.3.N is out* · *Update*); a dot on the settings buttons (Scan, Create) until Settings is opened; a `primaryContainer` card at the top of Settings with *What's new* and *Update*. *Update* opens the APK in the browser.

### 5.8 Place picker

```
┌────────────────────────────────┐
│ (←) (🔍 Search for a place   ) │  over the map
│                                │
│             📍                 │  the pin's tip is the place
│                           (+)  │
│        OpenStreetMap      (−)  │
│        tiles              (◎)  │  My location
│ (© OpenStreetMap contributors) │  always visible, links to the copyright page
│╭──────────────────────────────╮│
││ Dizengoff Square, Tel Aviv   ││  the address under the pin (Geocoder)
││ 32.0779, 34.7742             ││
││ [✓ Use this place]           ││
│╰──────────────────────────────╯│
└────────────────────────────────┘
```

- Drag to move, pinch or double-tap to zoom; *+*/*−* for one hand and screen readers.
- Opens at the editor's coordinates, else where the map last looked, else (the first time) where the phone is if location is already allowed, else the whole world.
- Search results drop down under the field (up to 5); picking one moves the map there and names the place.
- On the dark theme the tiles are inverted with their hues kept, so the map doesn't glare.

## 6. States

| State | Treatment |
|---|---|
| Camera starting | Black with the viewfinder corners; no spinner |
| No permission / no camera | Card (§5.1) |
| Scanning | Hint pill "Point at a code" |
| Code found | A strong vibration; the result screen slides in and the camera turns off |
| Image without codes | Snackbar "No code found in that image. Try a sharper or closer picture." |
| Image can't be read | Snackbar "Can't open that image." |
| Action with no app | Snackbar "No app on this phone can do that." |
| Empty history / off / no matches | Cards (§5.3) |
| Invalid input when creating | The preview dims; the error is under the field |
| After a crash | Dialog: *Copy details* · *Report on GitHub* · *Close* |
| Map offline | A small *The map needs an internet connection* label beside the credit; cached tiles still show |
| Place search: nothing found / offline | *No places found* / *Searching needs an internet connection* in the results card |
| Permission denied (contacts, location) | A snackbar says what still works, with *Open settings* |
| Wi-Fi name hidden | *Turn on location: Android shows the network's name only then* (with *Turn on*), or *Connect to a Wi-Fi network first* |

## 7. Motion and haptics

Quick on purpose (D-34): scanning is a quick task.

| Moment | Treatment |
|---|---|
| Any screen change (tabs, Settings, details, editor) | The new screen fades in over 150 ms while the old one fades out over 90 ms |
| Code found | One 80 ms vibration at full strength (much firmer than a touch tick); corners spring (damping 0.7, medium stiffness) to the code's box; the result screen fades in and rises (150 ms) |
| Result closed | The result fades and drops (90 ms); the camera starts again behind the viewfinder corners |
| Tap to focus | A ring shrinks from 72 to 56 dp and fades (350 ms) |
| Edge Zoom | The bulge springs in (damping 0.6, stiffness 600: a slight overshoot) on touch and on engaging, stretches up to 8 dp with drag speed, and springs out on release; the readout fades in over 120 ms and out over 200 ms. Haptics: Android's *gesture start* on engaging; a light *segment frequent tick* (Android 14+; *clock tick* before) every 10% of zoom; a firmer *segment tick* (*context click* before) at lens stops and the dial's ends; never two within 30 ms. Android's touch-feedback setting applies |
| Continuous mode adds a code | Tray count bumps with a small scale spring |
| Star | Star fills with a pop and a light haptic |
| Reduced motion (system scale 0 or the *Animations* switch off) | Nothing moves: every animation, Material's own included (switches, ripples, menus), ends at once, because the app's animation scale is 0 |

## 8. Words

- Sentence case, verbs on buttons: *Join network*, *Open link*, *Add contact*, *Scan an image*.
- Errors say what happened and what to do.
- Settings state effect and cost: "Vibrate when a code is found", "Beep when a code is found (uses the notification volume)".
- One name per thing: "Scan" everywhere (tab, tile, shortcut); "Create a code"; "History".
- Disclaimers: "QR Code is a registered trademark of DENSO WAVE INCORPORATED."

## 9. Localization and RTL

- English and Hebrew (`values-iw`); per-app language through the system on Android 13+ (`locales_config.xml`).
- Codes' content (links, SSIDs, IBANs, numbers) is shown left-to-right (`TextDirection.Content` or forced LTR for links) and wrapped in Unicode isolates inside sentences.
- Back arrows mirror; the flashlight, camera and code icons don't.

## 10. Accessibility

- Every icon button has a label ("Turn on flashlight", "Scan an image").
- The result's title is a polite live region, so TalkBack reads the result.
- History rows read as one sentence: "Wi-Fi, HomeNet, 11:58, starred".
- Targets at least 48 dp; 200% text wraps; the code preview has a description ("QR code for: …").
