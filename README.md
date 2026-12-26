# HomeStream

A local-first Android music player for your own **Navidrome** server. No ads, no subscriptions, and no cloud lock-in—just your music, streamed from hardware you control[cite: 7, 8].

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
