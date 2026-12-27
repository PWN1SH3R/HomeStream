# HomeStream
[![Download APK](https://shields.io)](https://github.com/PWN1SH3R/HomeStream/releases/tag/v0.1.0)


A local-first Android music player for your own **Navidrome** server. No ads, no subscriptions, and no cloud lock-in—just your music, streamed from hardware you control

HomeStream is **only the Android client**. It does not include music files or host a server; you bring your own Navidrome instance.

## Features

### Playing Music
- Background playback with notification and lock-screen controls, plus a home screen widget
- Mini player and full Now Playing screen with swipe gestures
- Queue, play next, repeat, shuffle all, Surprise me, and endless radio
- Fades between songs, volume levelling (ReplayGain), and playback speed control
- 15-band equaliser with presets and APO / AutoEq import
- Sleep timer and autoplay next
- Lyrics support (requires matching `.lrc` files)

### Your Library
- Browse songs, artists, genres, and liked songs with typo-tolerant search and recent searches
- Custom playlists, smart playlists, and a saved monthly Top 50
- Pin songs, hide tracks, or block artists
- Offline cover art caching (audio streams from your server)

### Recommendations
- Home shelves, 48-hour auto mixes, Discover Mix, My Supermix, and Replay Mix
- "Why this song?" explanations and a variety setting

### Stats & Analytics
- Time listened, play counts, skip rate, and streaks
- Charts, listening heatmap, leaderboards, and top songs/artists
- Monthly and yearly recaps plus persistent local listening history

### Now Playing Extras
- Live visualiser in three styles, plus full-screen mode with shake-to-skip and colour choices
- Driving mode, section looping, and 10-second skips
- Double-tap to like, ratings, song notes, and tap tempo
- Bookmarks, restart song, random jump, and song end time
- Share or copy a song, or share a moment
- Quick lookup for lyrics, artist info, or YouTube
- Torch or vibration synced to the beat, plus fade-out-and-pause
- Volume, mute, and Bluetooth shortcuts

### Personalisation
- Themes, animated colour backgrounds, and custom greetings

## Requirements
- **Android:** Android 8.0 or newer
- **Server:** A Navidrome server (other Subsonic-compatible servers are untested)
- **Folder layout:** `Genre/Artist/Song` (HomeStream reads genre and artist structure from these folders; see `server/organise.py` if your library is unsorted)

## Install the App
1. Download the APK from the **Releases** page.
2. Open the file on your Android device and allow installation from unknown sources when prompted.
3. Open HomeStream and enter your Navidrome server URL, username, and password.

## Setting Up Navidrome

### Option A: Linux (Docker Compose — Recommended)
1. Install Docker Engine and the Compose plugin on your Linux host (Debian/Ubuntu/Kali/etc.).
2. Create a Navidrome directory and copy `server/docker-compose.yml` (or use the standard Navidrome service definition):

 ```bash
mkdir -p ~/navidrome
cd ~/navidrome
```Example `docker-compose.yml`:

```yaml
services:
  navidrome:
    image: deluan/navidrome:latest
    container_name: navidrome
    restart: unless-stopped
    ports:
      - "4533:4533"
    environment:
      ND_MUSICFOLDER: /music
      ND_DATAFOLDER: /data
      ND_LOGLEVEL: info
      ND_DEFAULTREPORTREALPATH: "true"
    volumes:
      - /srv/music:/music:ro
      - ./data:/data
```

3. Replace `/srv/music` with your actual music folder path, then start Navidrome:

```bash
docker compose up -d
```

4. Open `http://<linux-ip>:4533` in a browser and create your admin account.

### Option B: Linux (Native Binary)
1. Download the latest Linux release tarball from the official Navidrome releases page.
2. Extract it and place the `navidrome` binary in `/usr/local/bin` (or a local folder).
3. Create a config file (e.g. `navidrome.toml`) setting `MusicFolder` and `DataFolder`, then run:

```bash
navidrome --configfile /path/to/navidrome.toml
```

### Option C: Windows (Docker Desktop — Recommended)
1. Install **Docker Desktop** for Windows and enable WSL 2 backend support.
2. Create a folder (for example `C:\Navidrome`) and place your `docker-compose.yml` inside it.
3. Update the volume path to match your Windows music folder (for example `D:\Music:/music:ro`).
4. Open PowerShell or Command Prompt in `C:\Navidrome` and run:

```powershell
docker compose up -d
```

5. Open `http://localhost:4533` (or `http://<windows-lan-ip>:4533` from other devices) to finish setup.

### Option D: Windows (Native Binary)
1. Download the Windows `amd64` `.zip` from Navidrome's releases and extract it to `C:\Navidrome\`.
2. Create `navidrome.toml` in that folder with your `MusicFolder` and `DataFolder` paths.
3. Run `navidrome.exe` from Command Prompt or PowerShell (or register it as a service/scheduled task if you want auto-start on boot).

### Organising Messy Folders First
If your existing library isn't sorted into `Genre/Artist/Song`, `server/organise.py` can generate a sorted copy without touching your originals (requires Python and `ffmpeg`):

```bash
python3 server/organise.py /srv/music /srv/music-sorted          # preview
python3 server/organise.py /srv/music /srv/music-sorted --apply  # make the copy
```

### Navidrome Player Setting
In Navidrome, go to **Settings > Players** and ensure **Report Real Path** is enabled for HomeStream (the Docker Compose example above enables `ND_DEFAULTREPORTREALPATH` by default).

## Networking & Security
- Prefer **HTTPS** (via a reverse proxy) or a private mesh network like **Tailscale** for remote access.
- Avoid signing in over plain `http://` across untrusted or public networks.
- If using a local/Tailscale IP over HTTP on Android, verify your network/cleartext policy matches your deployment setup.

## Build from Source
1. Install a current version of **Android Studio** with the Android SDK.
2. Clone this repository and open the `HomeStream` project folder so Gradle syncs.
3. Connect a device with USB debugging enabled (or start an emulator) and click **Run**.
Markdown

## Screenshots
| Home | Home Alt | Home 2 | Now Playing |
| :---: | :---: | :---: | :---: |
| ![Home](screenshots/home.png) | ![Home Alt](screenshots/home1.png) | ![Home 2](screenshots/home2.png) | ![Now Playing](screenshots/nowplaying.png) |

| Now Playing Alt | Now Playing 2 | Search | Search Alt |
| :---: | :---: | :---: | :---: |
| ![Now Playing Alt](screenshots/nowplaying1.png) | ![Now Playing 2](screenshots/nowplaying2.png) | ![Search](screenshots/search.png) | ![Search Alt](screenshots/search1.png) |

| Equalizer | Stats | Recap | Settings |
| :---: | :---: | :---: | :---: |
| ![Equalizer](screenshots/eq.png) | ![Stats](screenshots/stats.png) | ![Recap](screenshots/recap.png) | ![Settings](screenshots/settings.png) |
| Settings Alt |
| :---: |
| <img src="screenshots/settings1.png" alt="Settings Alt" width="220" /> |
## Credits & Licenses
- Bundled Manrope fonts are distributed under the SIL Open Font License (see `FONT_LICENSE.txt`).## Downloads

Pick the build that matches your device:

| Platform | Latest Version | Download |
| :--- | :--- | :--- |
| **Android Phone** | `v0.2.0` | [Download APK](https://github.com/PWN1SH3R/HomeStream/releases/tag/v0.2.0) |
| **Tablet & Android Auto** | `v0.3.0-tablet-auto` | [Download APK](https://github.com/PWN1SH3R/HomeStream/releases/tag/v0.3.0-tablet-auto) |
| **Android TV** | Coming soon | — |
- 

