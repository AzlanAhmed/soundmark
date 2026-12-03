# Soundmark

A minimal Android app that catches Instagram links via the share sheet and files song names into playlist folders.

## How it works

1. **Share a reel or audio page:** Instagram → Share → **Soundmark**. Soundmark tries to fill in the title/artist.
2. Confirm the details, pick a playlist from the dropdown, and tap **Save song**.
3. On the homepage, create new playlists with **New** and tap a playlist to see its songs.
4. Copy a song name or search for it in SimpMusic from the song card.

Before the first share, open **Settings** (gear icon) and paste your IGramAPI key. It is stored only on your device, never in the app source or on GitHub. If you don't enter a key, the form still opens — just type the song name yourself.

No accounts, no tracking.

## Build

GitHub Actions builds the APK automatically on every push to `main`. The finished APK is attached to the latest GitHub Release as `app-debug.apk`.

To build locally (needs Android SDK 35 + JDK 17):

```
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`
