# CarToon

**Spotify, YouTube, lyrics and live car data on your Android Auto screen.**
By [@SlowCD7](https://www.instagram.com/slowcd7/) · Public beta

![OBD gauges on Android Auto](docs/screenshots/obd-cluster.png)

## The CarToon family

| App | Runs on | What it does |
|---|---|---|
| **CarToon** (this one) | Android phone and Android Auto | Music, video, lyrics and live car data in the car |
| [**CarToon Desktop**](https://github.com/Dappermanphoto/CarToonDesktop) | Windows | Opens the drives CarToon records as graphs, gauges and a route map, and can read the car live |

## Features

### Music and video

- **Playing**: a big Now Playing card with synced lyrics for whatever is playing on the phone (Spotify,
  YouTube Music, SoundCloud or any music app). Lyrics come from your own `.lrc` / `.txt` files or,
  if you turn it on, from LRCLIB online. Three lyric sizes.
- **Spotify** (Premium): play, skip, seek, shuffle, repeat and like. Your playlists, saved albums and
  liked songs with cover art. Search songs, albums, playlists and artists. Up next: hold a song to queue it.
- **YouTube**: search by keyboard or voice. "Recommended for you" is built from what you search and
  watch in CarToon and stays on your phone; "Popular now" fills in until you have some history.
- **Your own files**: pick a folder on the phone and play your videos and music from it, with lyrics
  from files of the same name.
- **Driving lock**: when the OBD adapter says the car is moving, video is blocked.

![Spotify on the car screen](docs/screenshots/spotify.png)

### Live car data (OBD-II)

Plug a Bluetooth OBD-II adapter into the car and the OBD tab becomes a set of instruments.

**Live**
- **Cluster**: gauges you arrange yourself. Each one can be a radial sweep, a digital readout or a
  mini sparkline. Pick a gauge colour to match your dash lighting, flip it for a windshield HUD, and
  copy a layout from one phone to another.
- **Split**: what's playing next to two gauges.
- **Graph** and **Overlay**: live graphs. Overlay puts two or three sensors on top of each other so
  their shapes can be compared. Drag to read values, pause, zoom.
- **List**: every sensor the car reports, in groups you can fold. Pin favourites, hide the ones you
  don't care about, show range bars, 1 to 3 columns.
- **Voltage**: battery and charging at a glance, with a low-voltage warning and a count of dips.
- **Drive**: fuel economy and fuel used (measured from air flow, or estimated on cars without that
  sensor), plus a 0-60 and quarter-mile timer.

**Check**
- **Codes**: check-engine light status; stored, pending and permanent codes explained in plain
  English, offline; freeze frame; clear codes; look a code up for your vehicle or watch repair videos;
  share a plain-text report with your mechanic.
- **Smog**: the readiness tests an emissions check looks at, each Ready, Not ready or N/A.
- **Health**: save what "normal" looks like at warm idle and see how far today's readings have
  drifted.

**Logs**
- **Trips**: every drive logged by itself, per vehicle: distance, time, average and top speed.
- **Record**: saves your sensors to a CSV twice a second, even with the screen off. Record one drive
  or **every drive automatically**. Open a drive as a chart or as a **route map** (drive logs include
  GPS if you allow location). **Share new drives** sends everything you haven't shared yet in one tap.
  The files open in Excel, Google Sheets and [CarToon Desktop](https://github.com/Dappermanphoto/CarToonDesktop).
- **Terminal**: talk to the adapter directly, and build your own sensors (command, header and formula).

**Also**
- **Alerts**: overheat and low-voltage warnings on every screen, with beeps if you want them.
- **Vehicles**: several vehicle profiles. CarToon reads the VIN, switches to the right vehicle and can
  fill in year, make, model and engine. Mileage follows the car's odometer, or adds up speed.
- **Maintenance**: service reminders by distance and time, a service log with notes and cost, and a
  banner when something comes due.
- **GM / S-10 extras**: transmission temperature, knock retard, misfire counts, injector pulse,
  commanded gear, converter slip and A/C pressure on the 2001 Chevy S-10.
- **Unknown sensors**: shows what your car reports that CarToon doesn't know yet, and offers an
  optional report so support can be added.
- **Demo truck**: try everything without an adapter.

![Trouble codes in plain English](docs/screenshots/obd-codes.png)

### Adapters

- Bluetooth LE and Bluetooth Classic ELM327-style adapters. See [COMPATIBILITY.md](COMPATIBILITY.md)
  for the list by brand.
- Connects by itself to the adapter that worked last time, and reconnects after a drop.
- Tries every channel an adapter offers and all nine OBD-II protocols, and shows which one it is trying.
- Reads fast-changing sensors more often than slow ones. Voltage can be calibrated to match a meter.

### Easy to live with

- Themes: Wallpaper, Night, Day, Night red and Custom gradients, with five accent colours.
- Your own wallpaper, with a backdrop and card opacity so text stays readable.
- Show or hide tabs (Playing, Spotify, YouTube, OBD, Profile). Open on Now Playing in the car.
- Miles or kilometres. Scales to any car screen.
- Step-by-step setup guides for Spotify, YouTube and Android Auto, and **Check your setup** to see
  what's missing.
- Updates install from inside the app. A Feedback button opens a pre-filled report.

## Install

1. On your phone, download the latest APK from [Releases](../../releases).
2. Open it and tap **Install** (allow it when asked).
3. Turn it on for Android Auto: **Settings > Apps > Android Auto > Additional settings** > tap **Version** 10 times > **⋮ > Developer settings** > tick **Unknown sources**.

Needs Android 11 or newer. Samsung blocking it? Turn off **Auto Blocker** first.

## Quick start

**Just looking?** OBD tab > **Demo: 2001 S-10 LS**.

**Got an adapter?** Plug it in, ignition on, then **Settings > OBD adapter > Scan** > pick it > **Connect**.
Works with most Bluetooth ELM327-style adapters. See [COMPATIBILITY.md](COMPATIBILITY.md) for the list by brand.

**Spotify?** Make a free app at [developer.spotify.com/dashboard](https://developer.spotify.com/dashboard):
- Redirect URI: `cartoon://callback`
- Package: `com.slowcd7.cartoon` + the SHA1 shown in CarToon **Settings > Spotify**
- Add your email under **User Management**
- Paste the **Client ID** into CarToon and tap **Sign in with Spotify**

**YouTube?** Paste a free YouTube Data API v3 key into **Settings > YouTube**.

**Drives on your PC?** Turn on **Settings > Drive logs > Record every drive**, share your drives to a
OneDrive, Google Drive or Dropbox folder, and point [CarToon Desktop](https://github.com/Dappermanphoto/CarToonDesktop) at that folder.

## Problems?

- **Not in the car's app list:** re-tick *Unknown sources*, then reconnect.
- **Update didn't apply:** the new APK needs a higher version number than the installed one.
- **No sensors / odd gauges:** cars only report what they have.
- **Adapter or car won't connect:** CarToon tries every OBD-II protocol, then offers to send a report so support can be added.
- Anything else: **Settings > Feedback** or open an [issue](../../issues).

## Permissions

- **Bluetooth** to talk to your OBD adapter. **Notifications** for the connection and "Drive saved" messages.
- **Location** (optional) for drive logs. Drive logs now include where you drove. Anyone you share a log with can see the route, including where it starts and ends. CarToon only reads location while a drive is recording and never asks for "all the time" access.
- **Microphone** for voice search. **Install apps** so updates can install from inside the app. **Display over other apps** for car stereos that launch CarToon at boot.

## Privacy

No server, no tracking. Your keys and settings stay on your phone.

*Hobby project, not affiliated with Google, Spotify or any car maker. OBD tools are use-at-your-own-risk.*
