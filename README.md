# CarToon

**Spotify, YouTube, lyrics and live car data on your Android Auto screen.**
By [@SlowCD7](https://www.instagram.com/slowcd7/) · Public beta

![OBD gauges on Android Auto](docs/screenshots/obd-cluster.png)

## Features

**Music and video**
- Spotify controls, playlists, search and Up next (Premium)
- YouTube search by keyboard or voice
- Now Playing card and synced lyrics

**Car data (OBD-II)**
- Live gauges, graphs and a sensor list you can pin and hide
- Trouble codes in plain English, freeze frame, smog readiness
- Record a drive to a CSV and view it as a chart
- Alerts, MPG, 0-60 timer, maintenance reminders
- Multiple vehicles, VIN auto-fill, GM / S-10 sensors
- Demo truck: try everything without an adapter

**Easy to live with**
- Auto-connects to your adapter
- Your own wallpaper, with readability controls
- Updates from inside the app

## Install

1. On your phone, download the latest APK from [Releases](../../releases).
2. Open it and tap **Install** (allow it when asked).
3. Turn it on for Android Auto: **Settings > Apps > Android Auto > Additional settings** > tap **Version** 10 times > **⋮ > Developer settings** > tick **Unknown sources**.

Needs Android 11 or newer. Samsung blocking it? Turn off **Auto Blocker** first.

## Quick start

**Just looking?** OBD tab > **Demo: 2001 S-10 LS**.

**Got an adapter?** Plug it in, ignition on, then **Settings > OBD adapter > Scan** > pick it > **Connect**.

**Spotify?** Make a free app at [developer.spotify.com/dashboard](https://developer.spotify.com/dashboard):
- Redirect URI: `cartoon://callback`
- Package: `com.slowcd7.cartoon` + the SHA1 shown in CarToon **Settings > Spotify**
- Add your email under **User Management**
- Paste the **Client ID** into CarToon and tap **Sign in with Spotify**

**YouTube?** Paste a free YouTube Data API v3 key into **Settings > YouTube**.

## Problems?

- **Not in the car's app list:** re-tick *Unknown sources*, then reconnect.
- **Update didn't apply:** the new APK needs a higher version number than the installed one.
- **No sensors / odd gauges:** cars only report what they have.
- Anything else: **Settings > Feedback** or open an [issue](../../issues).

## Privacy

No server, no tracking. Your keys and settings stay on your phone.

*Hobby project, not affiliated with Google, Spotify or any car maker. OBD tools are use-at-your-own-risk.*
