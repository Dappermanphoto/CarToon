# CarToon

**Spotify, YouTube, lyrics and live OBD-II car data on your Android Auto screen.**
Made by [@SlowCD7](https://www.instagram.com/slowcd7/)

CarToon runs on your phone and appears on your car's Android Auto screen as a parked app. Use it while
you're stopped; Android Auto closes it when you start driving.

> A hobby project, still in public testing. Not affiliated with Google, Spotify, YouTube, Samsung or any
> car maker. Found a bug or want a feature? Tap **Feedback** inside the app, or open an
> [issue](../../issues).

---

## Features

### Music and video
- **Now Playing:** a big card for whatever is playing (Spotify, YouTube Music and others), with controls and a wavy seek bar.
- **Spotify** (Premium): play, skip, seek, shuffle, repeat, like. Browse playlists, albums and liked songs as cover grids, search, and see Up next. The screen takes on the album's colours.
- **YouTube:** search with an on-screen keyboard or your voice, plus trending videos.
- **Lyrics** that follow the song.

### Live car data (OBD-II)
- **Several ways to watch:** a digital **cluster**, **split** view, **graphs**, a **sensor list**, a **voltage** view and a **drive** screen with the basics.
- **Sensor list you can tidy:** grouped (Engine, Temperatures, Fuel and air, Electrical, Emissions, GM extras), with pinned favourites, hide-what-you-don't-need, range bars and 1 to 3 columns.
- **Trouble codes:** plain-English names, a web look-up, freeze-frame data, clear codes, and a shareable report.
- **Smog readiness:** a clear ready / not-ready checklist for the emissions monitors.
- **Health and trips:** an engine health check and trip log, with live and trip MPG and a 0 to 60 timer.
- **Drive recorder:** record a drive to a **CSV file** (a copy lands in Downloads/CarToon), view it as a chart inside the app, share it, or open it in Excel or Google Sheets.
- **Alerts:** set limits for any sensor and get warned, plus a low-voltage warning on every screen.
- **Voltage calibration:** nudge the reading so it matches a meter on the battery.
- **GM and S-10 extras:** 2001 Chevy S-10 profile with GM-specific sensors (transmission temp, knock retard, misfire counts and more). Sensors your car doesn't have are skipped automatically.
- **Several vehicles:** profiles with a VIN read, auto-fill (year, make, model, engine) and a **maintenance tracker** with service history and reminders.
- **Demo truck:** try every screen with no adapter plugged in.

### Connecting
- **Auto-connects** to your saved adapter, even in the background when you get in the car (you choose in Settings).
- Works with **Bluetooth LE and Bluetooth Classic** ELM327-style adapters (designed around the Vgate iCar Pro BLE).
- A **Cancel, Demo mode and Switch adapter** choice while connecting, so it never traps you.

### Look and feel
- Night, Day, Material You or custom themes, and gauge colours.
- **Your own wallpaper** (separate portrait and landscape photos), with a one-tap **Remove wallpaper**.
- **Readability controls:** a dark backdrop box and card opacity sliders so text stays easy to read over a busy photo.
- A **driving lock** hides video while the car is moving.

### Help it get better
- **In-app updates** from GitHub.
- **Vehicle report:** if your car reports sensors CarToon doesn't know, it can offer (while parked, only if you say yes) to open a pre-filled GitHub issue so support can be added. The VIN is shortened and no Bluetooth address is included.

---

## What it looks like

**OBD gauges**

![OBD cluster gauges on Android Auto](docs/screenshots/obd-cluster.png)

**Trouble codes**

![Trouble code list on Android Auto](docs/screenshots/obd-codes.png)

**Spotify**

![Spotify player with the Up next queue on Android Auto](docs/screenshots/spotify.png)

---

## What you need
- An Android phone on **Android 11 or newer**.
- A car or head unit with **Android Auto**. Parked-app support varies by phone and Android Auto version.
- **Spotify Premium** for the Spotify tab (optional).
- For OBD (optional): a Bluetooth ELM327-style adapter and a 1996-or-newer car. BlueDriver, FIXD and Carista use their own apps and don't work with CarToon.

---

## Install

CarToon isn't on the Play Store, so you install it yourself.

**1. Download.** On your phone, open [Releases](../../releases) and download the newest `CarToon-v….apk`.

**2. Install.**
1. Open the downloaded file and allow installs from that app when asked.
2. **Samsung:** if it's blocked, turn off Auto Blocker (Settings > Security and privacy > Auto Blocker). You can turn it back on afterwards.
3. If Play Protect warns you, tap **More details > Install anyway**.

**3. Show it in Android Auto.**
1. Phone Settings > Apps > Android Auto > **Additional settings in the app**.
2. Tap **Version** about 10 times to turn on developer mode.
3. Tap the **⋮** menu > **Developer settings** and tick **Unknown sources**.
4. Reconnect your phone to the car. CarToon appears in the app list.

Android Auto updates sometimes switch Unknown sources off. If CarToon disappears, repeat step 3.

### Updating
CarToon checks GitHub when you open it and offers **Install now** or **Later**. You can also use **Settings > App updates**. Android always asks you to confirm. Installing a newer APK over the old one keeps all your settings.
If an update says it was signed with a different key, you have an older test build: uninstall once, then install from Releases.

---

## Quick start

**No adapter yet?** Open the **OBD** tab and tap **Demo: 2001 S-10 LS** to try everything.

**With an adapter**
1. Plug it into the OBD-II port and turn the ignition on.
2. **Settings > OBD adapter > Scan**, allow Bluetooth, pick your adapter (a Vgate iCar Pro shows up as *IOS-Vlink*). Classic adapters must be paired in Android's Bluetooth settings first.
3. Open **OBD** and tap **Connect**. Next time it connects by itself.

**Spotify** (optional, Premium): Spotify requires you to register your own free app.
1. [developer.spotify.com/dashboard](https://developer.spotify.com/dashboard) > **Create app**.
2. **Redirect URI:** `cartoon://callback`. Tick **Android** (and **Web API** if offered).
3. Add an Android package: name `com.slowcd7.cartoon` and the SHA1 from CarToon **Settings > Spotify** (use its Copy button).
4. Under **User Management** add your Spotify email.
5. Paste the **Client ID** into CarToon **Settings > Spotify**, then tap **Sign in with Spotify** on the Spotify tab.

Library access lasts about an hour, then shows **Sign in with Spotify** again. Playback controls keep working.

**YouTube search** (optional): create a free API key for **YouTube Data API v3** at [console.cloud.google.com](https://console.cloud.google.com) and paste it into **Settings > YouTube**. The free quota is roughly 100 searches a day. Treat the key like a password.

---

## Using the OBD tab

The top bar has three groups, each with its own row of views:

| Group | Views |
|---|---|
| **Live** | Cluster, Split, Graph, List, Voltage, Overlay, Drive |
| **Check** | Codes, Smog, Health |
| **Logs** | Trips, Record, Terminal |

**Record a drive:** Logs > Record > Start recording. It keeps going with the screen off. Stop to save a CSV.
**Tidy the sensor list:** Live > List > Customize, then star or hide sensors.
**Fix the voltage reading:** Settings > Voltage calibration.
**Make text readable over a wallpaper:** Settings > Readability.

---

## Troubleshooting

| Problem | Try this |
|---|---|
| Install blocked | Turn off Samsung Auto Blocker and allow installs from your browser or Files app. |
| Not in the car's app list | Re-check **Unknown sources** in Android Auto's developer settings, then reconnect. |
| Update didn't change anything | The new APK must have a higher version than the installed one. Check the file name, and don't reuse an older download. |
| Spotify asks for authorization | Tap **Sign in with Spotify**; check the package name, SHA1 and your email in the dashboard. |
| YouTube search says no key | Add your API key in Settings. |
| OBD scan finds nothing | Ignition on, adapter plugged in, Bluetooth allowed; unplug and replug the adapter. |
| Some sensors are missing | Cars only report what they have. CarToon hides the rest. The vehicle report can ask for more. |
| Codes won't clear | Clear with ignition on and engine off. If the fault is still present, the code returns. |

---

## Permissions

| Permission | Why |
|---|---|
| Bluetooth scan and connect (Android 12+), or Bluetooth and location (Android 11) | Find and talk to your OBD adapter. On Android 11, location is only what Android requires for Bluetooth scanning; CarToon doesn't track your position. |
| Internet | Lyrics, Spotify, YouTube, VIN look-up and update checks. |
| Install unknown apps | Lets the updater hand a download to Android's installer. You confirm every install. |
| Start at boot, foreground service, notifications | The quiet service that finds your adapter when you get in the car. |
| Microphone, display over other apps | Declared for features under development. CarToon doesn't currently use them. |

## Privacy
- CarToon has **no server and no analytics**. Your keys, profiles, wallpapers, recordings and settings stay on your phone.
- Network requests go only to YouTube, Spotify, obd-codes.com (code names), lrclib.net (lyrics), NHTSA (VIN decoding) and GitHub (updates).
- Sign-in tokens, vehicle IDs and recordings are left out of Android cloud backup.
- The vehicle report only opens when you tap **Yes**, and you can read and edit the GitHub issue before sending.

## Safety
OBD tools can read and clear codes on your car. Use them at your own risk, and never operate a phone while driving.

---

## Build it yourself
You need [Android Studio](https://developer.android.com/studio) and [Git](https://git-scm.com).
1. `git clone https://github.com/Dappermanphoto/CarToon.git`, then **File > Open** in Android Studio and let Gradle sync.
2. Turn on **USB debugging** on your phone, pick the **mobile** configuration and press **Run**.
3. No car? Use the Android Auto **Desktop Head Unit** from the SDK Manager.

Your own keys never go in the code; you type them into the app's Settings.

## Credits
Built with Jetpack Compose, Media3, the Spotify App Remote and Auth libraries, android-youtube-player and Material icons (Apache 2.0). Code names from [obd-codes.com](https://www.obd-codes.com): only the short title is read and cached.

Made by [@SlowCD7](https://www.instagram.com/slowcd7/). Feedback and ideas welcome.
