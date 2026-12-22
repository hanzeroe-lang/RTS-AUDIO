# RTS AUDIO

A fast, standalone Android audio player for **RTS: 3D** spatial sound. Import a track from your device, press play, and shape the 3D dome in real time.

The RTS DSP is reused from [BarrMusic](https://github.com/hanzeroe-lang/Barr-Music) (v1.11.75):

- `SpatialAudioProcessor.kt` (plus `PeakLimiter`, `AudioBlock`, `PcmBoundary`, `PcmEncoding`) is copied **verbatim**, package included.
- The RTS: 3D direction mapping, Auto Rotate orbit maths and Closeness distance are the same values BarrMusic writes to the processor.

## Features

- **Minimal, symmetrical dark UI**: blue track pill, Auto Rotate capsule switch, white-outlined direction grid with a draggable blue dot, Closeness slider and playback controls.
- **RTS 3D in real time**: every drag and slider move writes straight to `SpatialAudioProcessor`, so changes are audible immediately.
- **Closeness slider**: left is farther/roomier, right is closer/in-head (internally mapped to the processor's `spatialDistance`).
- **Smooth pause/play fade**: audio fades out over 260 ms before pausing and fades in over 360 ms on resume; the direction grid and ambient halo softly fade with playback state.
- **Real music-app behavior**:
  - Foreground `MediaSessionService` keeps audio playing in the background and after swiping the app away from recents.
  - Lock screen, Control Centre / Quick Settings media player, notification shade, Bluetooth/headset buttons and Android Auto controls.
  - Title, artist and embedded cover art are published to the system media session.
  - Audio focus and "audio becoming noisy" (headphone unplug) are handled.
- **Built-in GitHub updates**: checks `hanzeroe-lang/RTS-AUDIO` releases, compares versions, downloads the matching APK and opens Android's package installer.
- **Open with RTS AUDIO** from a file manager for `audio/*` files.
- **Last track is remembered** between launches.

## How the audio path works

```
Imported URI -> ExoPlayer (Media3 1.5.1)
             -> DefaultAudioSink (PCM16 stereo)
             -> SpatialAudioProcessor (BarrMusic RTS: 3D engine)
             -> AudioTrack
```

`RtsPlayer` builds a `DefaultAudioSink` whose `DefaultAudioProcessorChain` contains the copied `SpatialAudioProcessor` and disables float output, matching the PCM16 stereo path the processor was written for.

## Build

Requires JDK 17+ (JDK 21 recommended) and Android SDK 36.

Create a local `keystore.properties` in the repository root (ignored by git):

```properties
storeFile=keystore/rtsaudio-release.jks
storePassword=...
keyAlias=rtsaudio
keyPassword=...
```

Then:

```bash
export JAVA_HOME="/path/to/jdk-21"
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`. If `keystore.properties` is missing, local builds fall back to the debug key; published releases must use the release key.

## Release signing & Android warnings

- Release builds are signed with a dedicated RTS AUDIO release key (not the debug key).
- The app requests only the permissions it uses: `INTERNET` (GitHub updates), `WAKE_LOCK`, media-playback foreground service, notifications, and `REQUEST_INSTALL_PACKAGES` solely to install updates downloaded from this repository's GitHub Releases.
- Cleartext traffic and Android backup are disabled.
- Because RTS AUDIO is sideloaded from GitHub rather than installed from Google Play, Android may still show the standard "install unknown apps" / Play Protect prompt the first time you install or update the APK. That is Android's normal warning for apps outside the Play Store; it does not mean the APK is malicious. Allow installs for the source you downloaded it from, and only install releases from `github.com/hanzeroe-lang/RTS-AUDIO/releases`.
- v1.2.0 is the first release signed with the dedicated release key. If you installed v1.0.0 or v1.1.0 (debug-key signed), uninstall that copy once before installing v1.2.0.

## License

MIT
