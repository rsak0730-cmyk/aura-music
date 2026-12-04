# Aura Music

Offline liquid-glass music player for Android (Capacitor + plain HTML/CSS/JS, no bundler).

## Get the APK
1. Create a GitHub repo and push this whole folder (`git init && git add . && git commit -m "Aura Music" && git push`).
2. Open the repo's **Actions** tab. The *Build Android APK* workflow runs on every push (or press **Run workflow**).
3. When it finishes, download the **aura-music-apk** artifact, unzip it and install `app-debug.apk`.

## Using the app
- Tap **Import music** (Home, Library → Downloaded, or Premium) and pick audio files. They are copied into the app's private storage, so everything works offline.
- ID3 tags (title, artist, album, cover art, embedded lyrics) are read automatically; otherwise `Artist - Title.mp3` file names are used.
- Playlists, Liked Songs, categories (Chill / Workout / Focus / Party via a song's ⋮ menu), 5-band equalizer + bass boost, sleep timer, playback speed, synced `.lrc` lyrics, lock-screen controls.

## Background play
A native foreground service (`native/*.java`, installed by `scripts/patch-android.js` during CI) keeps music playing with the screen off or the app closed from recents view, and shows a notification player (cover, previous / play-pause / next, seek bar). Lock-screen and Bluetooth headset buttons use the same session. On Android 13+ the app asks for notification permission the first time you play a song.

## Layout
- `www/` – the whole app (`index.html`, `style.css`, `js/core.js`, `js/player.js`, `js/ui.js`)
- `scripts/patch-android.js` – generates launcher icon, splash and dark theme during CI
- `.github/workflows/build-apk.yml` – CI build
