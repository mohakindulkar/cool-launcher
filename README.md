# Cool Launcher

A cyberpunk Android home screen, built with Jetpack Compose. High tech, low life: the city on
your home screen is run by your phone, and everything in it wants something from you.

### [⬇ Download the latest APK](https://github.com/mohakindulkar/cool-launcher/raw/claude/ecstatic-keller-eerrwb/dist/CoolLauncher.apk)

<p>
  <img src="docs/home_night_rain.webp" width="180" alt="Home at night: health and RAM panel, clock, hologram ad, corporate tower over the slums, music deck">
  <img src="docs/home_critical.webp" width="180" alt="Battery critical: everything turns crimson with hazard stripes">
  <img src="docs/home_dusk_orbit.webp" width="180" alt="Dusk with the Orbit clock">
  <img src="docs/drawer_groups.webp" width="180" alt="App drawer: groups under bilingual neon signs">
</p>

## What's new in 0.7.14

- The app switcher is a chrome spine that arches towards your finger and draws a blade with the app's name.
- New guides on the screen edges: the same spine, folded away, in your accent colour.
- Its slowest frames cost less than half of what they did, and it draws nothing while your finger is still.

Everything before it is in the [changelog](CHANGELOG.md).

## Install

1. Download [`CoolLauncher.apk`](https://github.com/mohakindulkar/cool-launcher/raw/claude/ecstatic-keller-eerrwb/dist/CoolLauncher.apk), open it, and allow installs from your browser if Android asks.
2. Press Home and choose **Cool Launcher**, or long-press the home screen → **Make default**.
3. Allow **notification access** from the music card so it can show what's playing.
   The dots use it too. The launcher looks at which app has a notification, never at what it says.
   On Android 13+, a sideloaded app may show this setting greyed out. Open
   *App info → ⋮ → Allow restricted settings*, then try again.
4. Optional: allow the **microphone** in settings so the bars react to sound. Nothing is recorded.
5. Optional, for the edge bar:
   - Allow **display over other apps** for Cool Launcher, then turn the edge bar on in settings.
   - Start **Shizuku** and grant access from the launcher's settings: back, home, recents and
     app switch are sent through it, and it supplies the real Recents list.

## Build

Needs JDK 21 and the Android SDK (platform 37.2).

```bash
./gradlew assembleRelease
```

Release builds are signed with `signing/keystore.properties` if present. Signing files are
never committed. Without them the release is signed with the debug key.

The tests also draw every screen on the JVM, with Robolectric and Roborazzi. The pictures land in
`app/build/screens`.

```bash
./gradlew :app:testDebugUnitTest
```

Tektur and Chakra Petch are licensed under the SIL Open Font License; see `licenses/`.
