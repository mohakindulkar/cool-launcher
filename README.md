# Cool Launcher

An Android home screen built with Jetpack Compose and Material 3 Expressive. It has
big clock faces, a music card with a live bars visualizer, and no bottom tray.

<p>
  <img src="screenshots/home_tall_playing.png" width="180" alt="Expressive look: tall clock with music playing">
  <img src="screenshots/neon_hud_playing.png" width="180" alt="Neon look: HUD clock with LED music meter">
  <img src="screenshots/drawer_groups.png" width="180" alt="Drawer with app groups as cards">
  <img src="screenshots/drawer_neon.png" width="180" alt="Neon drawer">
</p>

## What's new in 0.6

- **New app icon**: a chamfered yellow frame around a glitched, colour-split C.
- **Unlock animation**: each unlock plays one of two at random. *Braindance boot* splits into red, green and blue layers, scanlines roll, BD SYNC climbs to 100% and it snaps into focus. *Cyberpsychosis spike* brings tearing, scrambled warnings, red hazard frames on a heartbeat, then it stabilises. Set it to Off, Subtle or Full in settings, and use Preview to play one now. It never blocks touches.
- **Game mode**: when a game (CODM included) opens in landscape, the launcher removes all its overlay windows, drops its caches and closes its home screen in the background. Everything comes back in portrait.
- **Double tap to sleep** (0.6.1): double tap empty home space and the screen collapses like an old CRT into a line, then a dot, with "JACKING OUT" underneath, then turns off. Needs Shizuku.
- **Unlock animation without the delay** (0.6.1): the animation is prepared while the screen is off and waits behind the lock screen, so it covers home the moment you unlock.
- **Split side swipes**: sideways swipes on the lower half of the home screen can open two other apps. Until you pick them, they do the same as the upper half.

## What's new in 0.5

- **Edge bar no longer uses an accessibility service.** It's now a "display over other apps"
  overlay driven by Shizuku, so Google Pay and other UPI apps stop blocking payments. Back,
  home, recents and app switch are sent through Shizuku. It also runs as a foreground service,
  so it survives aggressive background killing and comes back after a reboot.

## What's new in 0.4 (Night City look)

- **Health and RAM bars.** Battery is a health bar, with battery temperature cells under it and
  "current max" beside it. Every ten seconds it glitches in one of five ways. Below it, RAM
  cells show memory in use.
- **Greeting and weather.** "Good evening, Night City" and the current weather from Open-Meteo.
  This needs approximate location, rounded to about 10 km before it's sent.
- **Palette that follows the phone (Auto).** Acid yellow and cyan normally. Crimson with warning
  stripes when the battery is under 15% or the phone runs hot. Dim emerald from 11 pm to 6 am.
- **Chakra Petch clock**, the status bar hidden, and the music panel (Radioport) at the bottom.
  The Quickhacks app bar is optional (Settings).
- **Glyph icons.** Every app is drawn as a single-colour glyph in a hex badge.
- **Target-lock launch.** A reticle snaps onto the app, a scanline flashes, and the frame expands
  into the app.
- **Glitch tears** when the drawer (Inventory) opens and closes, and when a group opens.
- **Sandevistan switcher.** A Neon-styled edge rail. It uses Shizuku's exact Recents list when
  Shizuku is connected, and shows any Shizuku error in Permissions.
- **Street names**, each with a plain description: Ripperdoc (settings), Vault (hidden apps),
  Inventory (drawer), Radioport (music), Patches (updates).

## What's new in 0.3

- **Two looks.** *Expressive* (Material 3, the default) or *Neon*, a dark, minimal HUD style
  with cut corners and one bright accent (Acid, Ice or Blood). Settings → Look.
  - Neon home: three clock faces (HUD, Ring, Stack) that glitch when the minute changes, a
    now-playing panel with an LED-style meter, and a dock.
- **Swipe up works anywhere.** The swipe detector now covers the whole screen, takes the
  gesture away from the widget under your finger, and stays alive while the drawer moves.
- **Tapping the clock does nothing.** Double-tap it to change the face.
- **Drawer as cards**, two per row, like Nothing OS. Each group card shows three apps and a
  tile of small icons. Tap the tile or the group's name to open the whole group. Your home
  apps sit in a card at the top. The ⋮ menu switches to A to Z, opens hidden apps, or opens
  settings. Hiding an app now tears it into slices that scatter.
- **Permissions checklist** (shown once on first run, and in Settings). It covers the
  edge bar overlay (display over other apps), notification access, usage access, modify
  system settings, Shizuku, the microphone and installing updates.
- **Edge bar without Shizuku** now lists your recent apps from usage access.

## What's new in 0.2

- **Edge bar.** A thin handle on the right edge replaces the gesture bar:
  - Slide up or down on it to scrub through recent apps, then let go to switch.
  - Swipe inward to go back.
  - Hold to open Recents.

  It runs as a "display over other apps" overlay service (not an accessibility service, so
  payment apps such as GPay don't block you), and performs back, home and recents through
  [Shizuku](https://shizuku.rikka.app/). With Shizuku it also reads the real recent tasks and
  resumes them where you left off; without it, it lists recents from usage access and can still
  switch apps and go home, but back and recents need Shizuku.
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

Screenshots are rendered on the JVM with Robolectric and Roborazzi:

```bash
./gradlew :app:testDebugUnitTest
```

Roboto Flex, Chakra Petch and JetBrains Mono are licensed under the SIL Open Font License; see `licenses/`.
