HomeStream

An Android music player for your own Navidrome server. No ads and no subscription: your music, streamed from your machine.

HomeStream is only the app. It doesn't include any music or a hosted server, so you need your own Navidrome.

Features

Playback

Background playback with notification and lock-screen controls
Queue, repeat, endless radio and fades between songs
Equaliser, volume levelling (ReplayGain), playback speed and sleep timer
Lyrics, section looping and driving mode

Discovery

Home shelves, daily mixes and smart playlists
Typo-tolerant search
Recommendations that learn from your listening, with "Why this song?"

Your stats

Time listened, streaks, top songs and artists, monthly and yearly recaps
Listening history is kept on your phone (Android's own backup may include it)

Look and fun

Several themes, live audio visualiser and a home screen widget
Ratings, song notes, tap tempo, torch and vibration to the beat
Requirements
Android 8.0 or newer
A Navidrome server (other Subsonic servers are untested)
Install

Download the APK from the Releases page, open it on your phone and allow the install when Android asks.

Server setup
Sort your music into Genre/Artist/Song folders. HomeStream reads genre and artist from these.
Run Navidrome. If you don't have it yet, server/docker-compose.yml is an example: change /srv/music to your music folder, then run docker compose up -d.
Sign in to HomeStream with your server address, username and password.
Turn on Report Real Path for HomeStream in Navidrome under Settings > Players. The example compose file does this automatically for new players.

If your folders are messy, server/organise.py can make a sorted copy without changing your originals (needs Python and ffmpeg):

bash
python3 server/organise.py /srv/music /srv/music-sorted          # preview
python3 server/organise.py /srv/music /srv/music-sorted --apply  # make the copy
Staying secure

Use HTTPS or a private network such as Tailscale. Don't sign in over plain HTTP across the open internet, because someone watching the network could reuse your login.

Build from source
Install the current version of Android Studio.
Open this folder and let Gradle sync.
Connect your phone (with USB debugging on) or start an emulator, then press Run.
Credits

The app uses the Manrope font under the SIL Open Font License (see FONT_LICENSE.txt).
