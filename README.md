# Cool Launcher

An Android home screen built with Jetpack Compose and Material 3 Expressive. It has
big clock faces, a music card with a live bars visualizer, and no bottom tray.

<p>
  <img src="screenshots/home_tall_playing.png" width="180" alt="Tall clock with music playing">
  <img src="screenshots/home_bubble_playing.png" width="180" alt="Bubble clock">
  <img src="screenshots/drawer_groups.png" width="180" alt="App drawer grouped by kind">
  <img src="screenshots/edge_rail.png" width="180" alt="Edge bar app switcher">
</p>

## What's new in 0.2

- **Edge bar.** A thin handle on the right edge replaces the gesture bar:
  - Slide up or down on it to scrub through recent apps, then let go to switch.
  - Swipe inward to go back.
  - Hold to open Recents.

  It runs as an accessibility service. With [Shizuku](https://shizuku.rikka.app/) it reads
  the real recent tasks and resumes them where you left off. Without Shizuku it falls back
  to the apps you've opened since the service started.
- **Swipes on the home screen** now follow your finger:
  - Swipe up to open the drawer.
  - Swipe down for notifications.
  - Swipe right to open the Google app.
  - Swipe left to open Stage Z-Tune, or any app you pick in settings.
- **App drawer.**
  - Apps can be grouped by kind (the default) or listed A to Z.
  - Groups come from on-device rules that use the app's Play category, package name and
    label. You can move apps between groups and rename groups.
  - Drawer icons are the apps' own icons.
  - Any app can be hidden. Long-press empty space in the drawer to see hidden apps.
- **Music card.** Drag or tap the progress bar to seek.
- **Clocks.** There's a new *Bubble* face. Tall has a seconds gear and an alarm chip, Dial
  pulses each minute, and Wide shows how much of the day has passed. Double-tap the clock
  to change the face.
- **120 Hz.** The launcher asks for the display's highest refresh rate.
- **Updates.** Settings → Updates checks this repo's GitHub releases and installs new versions.

## What's in 0.1

- Tall, Dial and Wide clock faces in Roboto Flex. Tap the clock for alarms.
- A music card for whatever is playing, with a live bars visualizer.
- Up to 10 favourite apps on the home screen in Material shapes, with themed icons.
- Colours from your wallpaper, or a built-in olive palette.

## Install

1. Install `base.apk`.
2. Press Home and choose **Cool Launcher**, or long-press the home screen → **Make default**.
3. Allow **notification access** from the music card so it can show what's playing.
   Notifications aren't read.
   On Android 13+, a sideloaded app may show this setting greyed out. Open
   *App info → ⋮ → Allow restricted settings*, then try again.
4. Optional: allow the **microphone** in settings so the bars react to sound. Nothing is recorded.
5. Optional, for the edge bar:
   - Turn on *Settings → Accessibility → Cool Launcher edge bar*. As with notification
     access, you may need *Allow restricted settings* first.
   - For real recent apps, start Shizuku and grant access from the launcher's settings.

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

Roboto Flex is licensed under the SIL Open Font License; see `licenses/`.
