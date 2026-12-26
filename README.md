# Lotus Jellyfin

A fork of [Lotus](https://github.com/dn0ne/lotus) by dn0ne that also streams music from a
[Jellyfin](https://jellyfin.org/) server. Based on Lotus 1.2.0 and modified in December 2026.
Licensed under GPL-3.0, like the original.

**What this fork adds**
- Jellyfin tracks appear in the same tabs, search, queue and playlists as local files
- Stream quality: original, 320, 192 or 128 kbps. Formats the phone can't play are converted by the server
- Cover art and lyrics from the server, and playback reporting for play counts
- The library list is cached, and refreshed on launch or from Settings > Jellyfin

It installs next to the original app, because it has its own application ID.

**Building with GitHub Actions**

Pushing to a fork builds the APK (Actions > Build APK > Artifacts). To let new builds install over
older ones, create a signing key once and store it as the repository secret `SIGNING_KEYSTORE_BASE64`:

```bash
keytool -genkeypair -keystore lotus.keystore -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Lotus Jellyfin"
base64 < lotus.keystore | tr -d '\n'
```

Keep `lotus.keystore` private and backed up.

---

<div align="center">
  <img src="fastlane/metadata/android/en-US/images/icon-fit.png" width="200px" />

  # Lotus

  ### Music player for Android
  
</div>

## Screenshots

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
- Enjoy your favorite music in a variety of formats, including MP3, FLAC, OGG, WAV, and more
- Easily browse tracks, albums, artists, and genres, and create custom playlists
- Enhance your listening experience with synchronized lyrics from [LRCLIB](https://lrclib.net/)
- Manually update track details or fetch accurate info from [MusicBrainz](https://musicbrainz.org/)
- Designed with [Material You](https://m3.material.io/) and supports dynamic color palettes

## Download
Latest stable version is available on [GitHub releases](https://github.com/dn0ne/lotus/releases/latest)

Stable releases are also available on [F-Droid](https://f-droid.org/packages/com.dn0ne.lotus)

## Support
If you enjoy using Lotus, consider [buying me a coffee](https://en.liberapay.com/dn0ne/donate)!

## Build
1. **Get the Source Code**  
   - Clone the repository or download the source code:
     ```bash
     git clone https://github.com/dn0ne/lotus.git
     ```

2. **Open project in Android Studio**  
   - Launch Android Studio.  
   - Select **File > Open** and navigate to the project's folder.  
   - Click **OK** to open the project.

3. **Run the project**  
   - Wait for the project to sync and build (Gradle sync may take some time).  
   - Ensure a device or emulator is connected.  
   - Click the **Run** button or press `Shift + F10` to build and launch the app.  

That's it! The app should now be running. 

## Credits
Some UI elements are inspired by [Vanilla](https://github.com/vanilla-music/vanilla)

Lyrics UI is inspired by [Beautiful Lyrics](https://github.com/surfbryce/beautiful-lyrics)

[MaterialKolor](https://github.com/jordond/materialkolor)

[kmpalette](https://github.com/jordond/kmpalette)

[Reorderable](https://github.com/Calvin-LL/Reorderable)

[jaudiotagger](https://bitbucket.org/ijabz/jaudiotagger/src/master/)

## License
Lotus is licensed under [GPLv3](LICENSE.md)
