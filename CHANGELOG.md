# Changelog

## v2.6.4
- **Record every drive** (Settings > Drive logs): drives start by themselves when the engine has been running for about 5 seconds and stop when the engine is off, the adapter goes quiet for 30 seconds, or it has been gone for 2 minutes. A short drop-out keeps the same file. Works with the screen off. Drives under 1 minute are thrown away. Keep the last 50, the last 200, or all automatic drives; drives you record yourself are never removed.
- **Share new drives** (Settings > Drive logs): one tap opens the share sheet with every drive you haven't shared yet. A "Drive saved" notification with a Share button appears when an automatic drive ends. Share to a OneDrive, Google Drive or Dropbox folder and CarToon Desktop can watch that folder on your PC.
- **Where you drove**: drive logs now end with `lat` and `lon` columns (decimal degrees, blank when there is no fix). CarToon asks for Android's location permission once, the first time a recording starts with the app on screen; if you say no it records without GPS and won't ask again by itself (Settings > Drive logs > Turn on location). Location is only read while a drive is recording. CarToon never asks for "all the time" location. Anyone you share a log with can see the route, including where it starts and ends.
- **Route map** in OBD > Record: open a saved drive and tap Map for the route as a line with Start and End markers and a dot that follows your finger. Uses OpenStreetMap (no key needed; pictures are cached for 7 days). Without internet the line still draws on a plain background. Drives without GPS say "No GPS in this drive".
- Each new CSV starts with note lines (`# CarToon drive log: 2`, app version, start time, vehicle name, units). No VIN and no Bluetooth address. The built-in viewer skips them. The column layout is otherwise unchanged.
- The `time` column now shows milliseconds (`HH:mm:ss.SSS`).

## v2.6.3
- Fixed: the vehicle report prompt could still appear for standard vehicle-info items (calibration IDs, CVN, ECU name). It now only appears for things that are not part of the standard OBD-II set.

## v2.6.2
- Fixed: the drive log viewer showed raw km/h with no unit, so 52 mph looked like 84. It now follows your unit setting (mph or km/h), shows the unit on every value, and shows each sensor's range. The CSV file itself stays metric, as its column names say.
- Unknown PIDs screen now explains standard status codes in plain English (secondary air status, oxygen sensors present, OBD standard, auxiliary input). Standard items CarToon can already decode are no longer offered in the vehicle report.

## v2.6.1
- Adapter connection rebuilt for more adapters: CarToon now lists every serial channel an adapter offers (not just FFF0/FFE0), tries each one until the adapter answers, and falls back from Bluetooth LE to Bluetooth Classic. A more patient hello handles adapters that ignore the usual reset.
- All nine OBD-II protocols: if automatic detection fails, CarToon tries each protocol one by one (CAN 11/29-bit at 500k and 250k, KWP fast/slow, ISO 9141, J1850 VPW/PWM) and shows which one it is trying.
- Carista, BlueDriver and FIXD are no longer blocked. CarToon tries them the standard way and only shows a note if they don't answer.
- If the adapter or the car won't answer, a dialog offers **Try Again** or an optional pre-filled GitHub report (adapter name, Bluetooth service list, replies to each protocol; no Bluetooth address, no VIN). "See what would be sent" shows it first.
- Vehicle report now also asks the engine and transmission computers a few read-only Mode 22 questions on CAN cars (VIN and serial answers are never kept).
- Added COMPATIBILITY.md: adapters by brand.
- Versions now go 2.6.1, 2.6.2 ... 2.6.9, then 2.7.

## v2.6
- Settings: new **Tabs** card (show or hide Playing, Spotify, YouTube, OBD, Profile), right under Feedback and App updates.
- Settings: **Check your setup** tests your YouTube key and Spotify setup and says what's missing.
- Settings: **Show CarToon in Android Auto** walks through the one-time setup, with a button that opens Android Auto's settings.
- Friendlier errors for YouTube search and Spotify sign-in.
- If CarToon closes unexpectedly, it offers to open a pre-filled GitHub crash report next time (VIN and Bluetooth addresses hidden).

## v2.5
- Spotify and YouTube tabs now show a step-by-step setup guide with buttons that open the right web pages (and copy buttons for the redirect URI and package name).
- YouTube home shows "Recommended for you" built from what you search and watch in CarToon (stored only on your phone), and "Popular now" until you have some history.

## v2.4.1
- Test vehicle report never reaches GitHub (in-app preview only). One demo vehicle (S-10) instead of two.

## v2.4
- Works on Android 11 and newer (was Android 13+): older Bluetooth permissions, older Bluetooth write calls and theme colours handled.
- Vehicle report: after connecting while parked, CarToon can notice sensors it doesn't know and offer to open a pre-filled GitHub issue (VIN cut to 10 characters, no Bluetooth address). Per-vehicle "don't ask again". Settings > Vehicle report has a test button.
- Privacy and hardening: sign-in tokens, vehicle IDs and recordings are excluded from cloud backup; the boot receiver is no longer exported; sample VIN replaced; R8 keep rules added; README lists every permission.

## v2.3
- Cleaner OBD top bar: the 13 view buttons are now three groups (Live, Check, Logs) with a sub-row for each.
- Connecting screen has Cancel, Demo mode and Switch adapter buttons, and the Not connected screen has Switch adapter.
- Voltage calibration offset (Settings): add or subtract volts so the reading matches a meter on the battery.

## v2.2
- Drive recorder (OBD > Record): saves your sensors to a CSV file twice a second while you drive, keeps recording with the screen off, and copies the file to Downloads/CarToon when you stop. Key sensors or everything the car reports. Built-in chart viewer (pick up to 3 sensors, drag to read values), plus Share and Delete. Opens in Excel or Google Sheets.
- Sensor list redesign: grouped (Engine, Temperatures, Fuel & air, Electrical, Emissions, GM extras), foldable groups, pinned favourites, hide sensors you don't care about, range bars, 1-3 columns, roomy or compact.
- Readability over wallpaper: dark backdrop box behind the OBD, Profile and Settings pages and adjustable card opacity (Settings > Readability).
- Wallpaper: a clear "Remove wallpaper" button that removes it everywhere.
- Build and Share.bat: builds the APK and copies it to your OneDrive/Dropbox folder (edit share-folder.txt) so you can install it on your phone without a cable.

## v2.0
- More adapters: Bluetooth Low Energy and Bluetooth Classic (SPP), for Vgate iCar Pro, OBDLink, Veepeak, BAFX, generic ELM327 and more. Classic adapters must be paired in Android settings first.
- BlueDriver, FIXD and Carista are detected by name, shown as "Not supported", with a link to their own app.
- 2001 Chevy S-10 LS profile: J1850 VPW (tries ATSP2, falls back to automatic), GM Mode 22 sensors (trans temp, oil pressure, knock retard, misfire counts, injector pulse width, commanded gear, TCC slip, A/C pressure). Unsupported sensors are skipped automatically.
- New demo vehicle: 2001 S-10 LS, running through the real command parser. The Honda Accord demo is still there.
- VIN auto-detect: reads the VIN, matches it to a saved vehicle, or asks before creating a new profile and filling in year, make, model, engine, fuel, drive and transmission (NHTSA lookup with an offline fallback). Manual VIN entry and a Decode VIN button on the Profile tab.
- Live mileage: uses the car's odometer when it reports one, otherwise adds up speed. Type your real reading to correct it.
- Maintenance: default intervals (oil, transmission fluid and filter, air filter, spark plugs, brakes, tire rotation), service log with date, mileage, notes and cost, editable and custom intervals, Good / Due soon / Overdue status, and an in-app banner when one is crossed.

## v1.9
- New OBD tabs: Smog (readiness), Health (baseline), Trips (drive log), Split (now playing + 2 gauges).
- Watch repair videos button on trouble codes.
- Overheat alert with beeps; low-voltage beeps.
- Synced lyrics on the Playing tab (LRCLIB, optional).
- Multiple vehicles and service reminders in Profile.
- Gauge layouts can be copied and pasted between phones.
- Welcome screen and Spotify setup guide.

## v1.8
- Icon-only side menu that scales to any screen, clock in the menu, quiet update prompt (Install now / Later), car-screen system-bar fix.

## v1.7
- In-app updater and the Feedback button.

## v1.6
- First public release.
