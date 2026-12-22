# RTS AUDIO

A fast, standalone Android audio engine for **RTS: 3D** spatial sound. Import a track from your device, press play, and shape the 3D dome in real time.

The RTS UI and DSP are reused from [BarrMusic](https://github.com/hanzeroe-lang/Barr-Music) (v1.11.75):

- `SpatialAudioProcessor.kt` (plus `PeakLimiter`, `AudioBlock`, `PcmBoundary`, `PcmEncoding`) is copied **verbatim**, package included.
- The RTS: 3D controls — mode chooser, Auto Rotate switch, direction dome, Closeness slider, DTS:X width — are ported from BarrMusic's `SettingsSheet.kt`, including `BarrxDirectionPad`.
- The launcher icon is BarrMusic's adaptive icon (`ic_launcher_background` + `ic_launcher_foreground`).

## Features

- **Import a track** with Android's document picker (MP3, M4A/AAC, FLAC, WAV, OGG and other formats ExoPlayer decodes). The last track is remembered.
- **Open with RTS AUDIO** from a file manager for `audio/*` files.
- **Real-time RTS 3D controls** — every drag, slider move and mode change writes straight to the processor, so it is audible immediately.
- **Other BarrMusic spatial modes** are still available under *Change*: Dolby Atmos, Spatial Audio, Cinema 4DX and DTS:X.
- **Playback controls** — play/pause, seek bar, ±10 seconds.
- Same black-and-green visual language as BarrMusic's spatial panel, with the BarrMusic logo in the header.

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

```bash
export JAVA_HOME="/path/to/jdk-21"
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`.

## Install

Download `RTS-AUDIO-v1.0.0.apk` from the Releases page and install it on your Android device (Android 8.0+).

## Notes

- Release APKs are signed with the standard Android debug key so they can be installed directly; this is not a Play Store signing key.
- Spatial processing is tuned for headphones.
- Runtime audio behaviour has been verified by compilation and APK inspection; no physical Android device was attached during this build.

## License

MIT
