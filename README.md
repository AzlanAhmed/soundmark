# Soundmark

A minimal Android app that catches Instagram links via the share sheet and files song names into playlist folders.

## How it works

1. **Share a reel or audio page:** Instagram → Share → **Soundmark**. Soundmark tries to fill in the title/artist and downloads the song artwork.
2. Confirm the details, tap one or more playlist chips, and tap **Save song**. A song can live in several playlists at once. Playlists that already contain the same song (matched by name + artist) are greyed out so it can't be added twice.
3. On the homepage, create new playlists with **New playlist** and tap a playlist to see its songs.
4. Tap the **search icon** in the top bar to find any song or artist without leaving Soundmark. Tap a result to play it instantly, or tap the playlist icon to save it to one or more playlists. Search results show YouTube artwork, channel, and duration.
5. Tap a saved song to play it inside Soundmark. It uses the remembered YouTube match, or searches for the title + artist the first time. Copy the name or open SimpMusic from the player if playback fails.
6. In the player, tap **Download for offline** to keep a song on your device. Use the download icon on a playlist card or in the playlist header to download all of its songs. Downloaded songs play without internet and show a **Downloaded** label. Tap **Remove** in the player to delete the offline copy.
7. Deleting a song inside a playlist removes it from that playlist only; it is deleted completely when it has no playlists left.

Artwork comes from the Instagram link and is saved on your device, because Instagram's image links expire. Songs saved from search use their YouTube thumbnail. Songs added manually without artwork show a music-note placeholder.

Downloads are stored in the app's private storage, so no storage permission is needed. They are removed when you uninstall the app or clear its data. Downloads run while Soundmark is open and stop if the app is closed mid-download; start the download again afterward.

Playback and in-app search are powered by public **Invidious/Piped** instances (open YouTube front-ends). Stream links expire after a few hours, so Soundmark resolves a fresh one each time playback starts; tap **Retry** if a link has gone stale. This is an unofficial YouTube lookup, not an official API, so it can occasionally break when YouTube changes something. An internet connection is required to search and play.

Before the first share, open **Settings** (gear icon) and paste your IGramAPI key. It is stored only on your device, never in the app source or on GitHub. If you don't enter a key, the form still opens — just type the song name yourself.

On launch, Soundmark checks the latest GitHub release. If a newer version exists, a popup shows the new version number and its changelog, with a **Download** button.

No accounts, no tracking.

## Build

GitHub Actions builds the APK automatically on every push to `main`. The finished APK is attached to the latest GitHub Release as `app-debug.apk`.

### Signing and updates

Android only installs an update if it is signed with the same key as the installed app. Earlier releases were signed with a random per-build debug key, which caused `App not installed as package conflicts with an existing package`.

From v1.6.0 onward, `keystore/soundmark.jks` is used for both debug and release builds. The keystore is committed so cloud builds are reproducible. It is a personal, non-Play-Store app; if you ever publish it more widely, move the keystore and its passwords into GitHub Actions secrets instead.

Because of the old random signatures, **v1.6.0 needs a one-time uninstall/reinstall**. Updates after that install normally.

To build locally (needs Android SDK 35 + JDK 17):

```
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`
