# Soundmark

A minimal Android app that catches Instagram audio links via the share sheet and keeps a list of song names for later.

## How it works

1. **Share a reel directly:** Instagram → Share → **Soundmark**. Soundmark finds the song used in the reel and saves it to your list automatically.
2. **Or share an audio page:** tap the audio name to open the audio page, then Share → **Soundmark**. The title/artist are filled in and you confirm before saving.
3. Later, open Soundmark, see all saved songs, copy a name or search for it in SimpMusic.

Before the first share, open **Settings** (gear icon) and paste your IGramAPI key. It is stored only on your device, never in the app source or on GitHub. If you don't enter a key, the form still opens — just type the song name yourself.

No accounts, no tracking.

## Build

GitHub Actions builds the APK automatically on every push to `main`. The finished APK is attached to the latest GitHub Release as `app-debug.apk`.

To build locally (needs Android SDK 35 + JDK 17):

```
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`
