# Cool Launcher

An Android home screen built with Jetpack Compose and Material 3 Expressive. It has
big clock faces, a music card with a live bars visualizer, and no bottom tray.

<p>
  <img src="screenshots/home_tall_playing.png" width="200" alt="Tall clock with music playing">
  <img src="screenshots/home_dial_playing.png" width="200" alt="Dial clock with music playing">
  <img src="screenshots/home_wide_idle.png" width="200" alt="Wide clock, nothing playing">
  <img src="screenshots/drawer.png" width="200" alt="App drawer">
</p>

## What's in 0.1

- **Three clock faces.** Swipe the clock sideways to change it, or tap it to open alarms.
  - *Tall*: stacked condensed digits, using Roboto Flex's width, counter and figure-height axes.
  - *Dial*: an analog face inside a 12-sided cookie shape.
  - *Wide*: one extended, light line.
- **Music card.** Shows and controls whatever is playing, in any app. The album art spins
  in a cookie shape, the progress bar is wavy while playing, and the play button morphs
  between a circle and a square.
- **Bars visualizer.** Reacts to the phone's real audio output when the microphone
  permission is granted. Without it, the bars follow a beat pattern while music plays.
- **Favourites**: up to 10 apps on the home screen, each in a different Material shape,
  with themed (monochrome) icons when the app provides one.
- **App drawer.** Swipe up to open it, with search at the bottom. Long-press an app for
  Add to home, App info or Uninstall.
- **Gestures**: swipe down for notifications, long-press empty space for settings.
- **Colours** come from your wallpaper (Material You), or use the built-in olive palette.

## Install

1. Install `base.apk`.
2. Press Home and choose **Cool Launcher**, or long-press the home screen → **Make default**.
3. Allow **notification access** from the music card so it can show what's playing.
   Notifications aren't read.
   On Android 13+, a sideloaded app may show this setting greyed out. Open
   *App info → ⋮ → Allow restricted settings*, then try again.
4. Optional: allow the **microphone** in settings so the bars react to sound. Nothing is recorded.

## Build

Needs JDK 21 and the Android SDK (platform 37.2).

```bash
./gradlew assembleRelease
```

Release builds are signed with `signing/keystore.properties` if present. Signing files are
never committed. Without them the release is signed with the debug key.

Screenshots are rendered on the JVM with Robolectric and Roborazzi:

```bash
./gradlew :app:testDebugUnitTest
```

## Next

- A right-edge gesture bar (swipe up and down to switch apps), using Shizuku and an
  accessibility service.

Roboto Flex is licensed under the SIL Open Font License; see `licenses/`.
