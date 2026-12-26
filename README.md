# HomeStream

An Android music player for your own Navidrome server. No ads and no subscription: your music, streamed from your machine.

HomeStream is only the app. It doesn't include any music or a hosted server, so you need your own Navidrome.

## Features

### Playback
- Background playback with notification and lock-screen controls
- Queue, repeat, endless radio, and fades between songs
- Equaliser, volume levelling (ReplayGain), playback speed, and sleep timer
- Lyrics, section looping, and driving mode

### Discovery
- Home shelves, daily mixes, and smart playlists
- Typo-tolerant search
- Recommendations that learn from your listening, with "Why this song?"

### Your stats
- Time listened, streaks, top songs and artists, monthly and yearly recaps
- Listening history is kept on your phone (Android's own backup may include it)

### Look and fun
- Several themes, live audio visualiser, and a home screen widget
- Ratings, song notes, tap tempo, torch and vibration to the beat

## Requirements
- Android 8.0 or newer
- A Navidrome server (other Subsonic servers are untested)

## Install
Download the APK from the Releases page, open it on your phone, and allow the install when Android asks.

## Server setup
Sort your music into `Genre/Artist/Song` folders. HomeStream reads genre and artist from these.

Run Navidrome. If you don't have it yet, `server/docker-compose.yml` is an example: change `/srv/music` to your music folder, then run:

```bash
docker compose up -d
