# Soundmark

A minimal Android app that catches Instagram audio links via the share sheet and keeps a list of song names for later.

## How it works

1. In Instagram, tap the audio name on a reel/story to open its audio page.
2. Tap Share and choose **Soundmark**.
3. Soundmark reads the link (and tries to extract title/artist) and shows an editable form.
4. Confirm → the song is saved to your list.
5. Later, open Soundmark, see all saved songs, copy a name or search for it in SimpMusic.

No accounts, no API keys, no tracking.

## Build

GitHub Actions builds the APK automatically on every push to `main`. The finished APK is attached to a GitHub Release as `soundmark.apk`.

To build locally (needs Android SDK 35 + JDK 17):

```
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`
