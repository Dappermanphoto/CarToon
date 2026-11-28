# Changelog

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
