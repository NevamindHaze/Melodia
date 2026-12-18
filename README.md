# Melodia

A small Android music player built with Jetpack Compose and Media3. It plays the music stored on your phone and streams songs from YouTube Music.

## Features

- **Library**: every song on the phone, with a quick filter
- **Search**: finds songs on YouTube Music and streams them
- **Swipe gestures**: swipe a song right to play it next, or left to add it to the queue
- **Mini player**: swipe it left for the next song or right for the previous one
- **Full player**: artwork, seek bar, shuffle and repeat
- **Queue**: tap a song to jump to it, remove one with Undo
- Background playback with a media notification and lock-screen controls
- Material You colours on Android 12+

## Download

Every push to `main` publishes a signed APK on the [Releases page](../../releases). All releases are signed with the same key, so each one installs over the last.

### Updates with Obtainium

In [Obtainium](https://github.com/ImranR98/Obtainium), choose **Add app** and paste `https://github.com/NevamindHaze/Melodia`. Obtainium then notifies you about new releases and installs them.

Signing certificate SHA-256:
`FD:AF:4A:75:16:52:57:49:01:DD:83:4D:9E:7D:19:B7:55:EC:A1:1D:E2:53:AA:CA:2C:C3:12:1C:12:82:3D:DA`

## Build it yourself

You need JDK 17, the Android SDK (platform 35) and Gradle 8.11:

```bash
gradle assembleDebug
```

You can also open the folder in Android Studio.

## How YouTube playback works

Search and stream lookup use [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor). A YouTube song goes into the queue as `ytm://<videoId>`, and the real audio URL is fetched only when playback reaches it, so queued songs don't expire.

Melodia isn't affiliated with YouTube or Google. Streaming through an unofficial client may go against YouTube's Terms of Service.

When YouTube changes its site, streaming can break until NewPipeExtractor ships a fix. To keep that window short:

- Dependabot checks daily for a new NewPipeExtractor release and opens a pull request. Merge it, and Actions builds a fixed APK.
- The app explains failures in plain words: rate-limited, region-locked, Premium-only, no connection, or "YouTube changed something", which means an update is needed.
- If YouTube rejects a cached stream link, Melodia drops it, and tapping play fetches a fresh one.

## License

GPL-3.0, the same license as NewPipeExtractor, which Melodia depends on.
