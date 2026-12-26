<div align="center">
  <img src="fastlane/metadata/android/en-US/images/icon-fit.png" width="160px" alt="Lotusfin icon" />

  # Lotusfin

  ### Music player for Android, with Jellyfin streaming

</div>

Lotusfin plays the music on your phone and the music on your own [Jellyfin](https://jellyfin.org/)
server from one library. It is a fork of [Lotus](https://github.com/dn0ne/lotus) by dn0ne.

## Screenshots

From the original Lotus app, which Lotusfin shares its interface with.

<div align="center">
  <div>
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="24%" />
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="24%" />
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="24%" />
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="24%" />
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="24%" />
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="24%" />
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" width="24%" />
    <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8.png" width="24%" />
  </div>
</div>

## Features

**Added in Lotusfin**
- Jellyfin tracks appear in the same tabs, search, queue and playlists as local files
- Stream quality: original, 320, 192 or 128 kbps. Formats the phone can't play are converted by the server
- Cover art and lyrics from the server, and playback reporting for play counts
- The library list is cached, and refreshed on launch or from Settings > Jellyfin

**From Lotus**
- Plays MP3, FLAC, OGG, WAV and more
- Browse tracks, albums, artists and genres, and create playlists
- Synchronized lyrics from [LRCLIB](https://lrclib.net/)
- Edit the tags of local files by hand or from [MusicBrainz](https://musicbrainz.org/)
- [Material You](https://m3.material.io/) design with dynamic colors

## Connect to Jellyfin

Open Settings > Jellyfin and enter the server address, username and password. The password is not
stored. Home network addresses such as `192.168.1.10:8096` work as they are. For a server on the
internet without https, type `http://` before the address.

## Build

Every push builds the APK with GitHub Actions: open Actions > Build APK, pick a run, and download
the artifact. To build it yourself, open the project in Android Studio or run
`./gradlew assembleRelease`.

To let new builds install over older ones, create a signing key once and store the output of the
second command as the repository secret `SIGNING_KEYSTORE_BASE64`:

```bash
keytool -genkeypair -keystore lotusfin.keystore -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Lotusfin"
base64 < lotusfin.keystore | tr -d '\n'
```

Keep `lotusfin.keystore` private and backed up.

## Credits and license

Lotusfin is based on [Lotus](https://github.com/dn0ne/lotus) 1.2.0 by dn0ne, and was modified
starting in December 2026. If you enjoy the app, consider
[supporting the original author](https://en.liberapay.com/dn0ne/donate).
Some UI elements are inspired by [Vanilla](https://github.com/vanilla-music/vanilla).

Licensed under [GPL-3.0](LICENSE.md), like the original. Lotusfin is not affiliated with the
Jellyfin project.
