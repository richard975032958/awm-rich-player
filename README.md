# AWM RICH Player

Android video player (Kotlin, Jetpack Compose, Media3 ExoPlayer).

## Make the APK from your phone (no Android Studio)

1. Create a new repository on github.com and upload all files from this zip (keep the folders, including `.github`).
2. Open the **Actions** tab, choose **Build APK**, tap **Run workflow** (it also runs on every upload).
3. Wait about 5 to 8 minutes until it turns green.
4. Open the finished run, scroll to **Artifacts**, download **AWM-RICH-Player-APK**, unzip it and install `app-debug.apk`.
5. If the run is red, open it, copy the error text and send it to Claude to fix.

## Included in this version

- Permission for videos (Android 13+ and older)
- Video list with thumbnail, title, duration, size, resolution
- Folder view, search, sort (date, name, size), dark and light theme
- Player: play/pause, seek bar, next/previous, resume from last position,
  speed 0.25x to 4x, aspect ratio (fit, fill, 16:9, 4:3), screen lock,
  auto rotation, long press for 2x
- Gestures: swipe right side for volume, left side for brightness,
  swipe sideways to seek, double tap to skip 10 s, pinch to zoom
- "Open with" support for video files from other apps

## Next steps

Subtitles and audio, HDR and codecs, background play and PiP, private folder, and the extra features can be added step by step.
