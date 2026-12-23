# Cool Launcher

A cyberpunk Android home screen, built with Jetpack Compose. High tech, low life: the city on
your home screen is run by your phone, and everything in it wants something from you.

<p>
  <img src="screenshots/home_night_rain.png" width="180" alt="Home at night: health and RAM panel, clock, hologram ad, corporate tower over the slums, music deck">
  <img src="screenshots/home_critical.png" width="180" alt="Battery critical: everything turns crimson with hazard stripes">
  <img src="screenshots/home_dusk_orbit.png" width="180" alt="Dusk with the Orbit clock">
  <img src="screenshots/drawer_groups.png" width="180" alt="App drawer: groups under bilingual neon signs">
</p>

## What's new in 0.7.7

- **Tap the tower three times for Do Not Disturb.** Works on the tallest building of every district.
  The city blinks and a red crossed-out ring lights up on it. Three more taps end it.
- **Quiet means quiet.** No holograms while Do Not Disturb is on, however you turned it on.

## What's new in 0.7.6

- **The Vault locks.** Hidden apps open with your fingerprint, face or PIN. It locks again when you
  leave, and hidden apps stay out of the game, food and RAM lists. Android does the checking.
- **Hold an app for its shortcuts**, like a new chat or an incognito tab. Up to four, above the rest
  of the menu.
- **Notification dots.** A lit corner on the app in the drawer, and the icons of waiting apps beside
  the date on home. The launcher looks only while home is in front, and only at which app.
- **Smarter search.** Initials (cod), sums (18% of 2400), people to call or text, and the web.

## What's new in 0.7.5

- **Edge bar switch in Quick Settings.** One tap takes every edge window away, so sites and apps can
  ask for the camera again; one more brings it back. Ripperdoc, Edge bar adds the tile for you.
- **Holograms that do what they say.** Tap DON'T LOOK UP! for the forecast, with the city under the
  real sky for five seconds. BREATHE LESS reads the air quality, YOU BLINKED your screen time, OWN
  NOTHING the apps you never open. Others skip the song, open alarms or your food app, or turn on Do
  Not Disturb until morning. The ✕ waves one away.
- **Only when it's true:** RUNNING TOO HOT, EDGE BAR OFFLINE and NEW CHROME IN STOCK.
- **Less battery.** The edge strip no longer asks for 120 Hz over every other app.

## What's new in 0.7.4

- **Pick your games.** Ripperdoc, Screen, Your games: every app with a switch. The ones Android
  labels as games are already on.
- **Upright games work too.** Game mode now runs whenever a game is open, not only sideways. The
  check runs just after you leave home and while a game is open upright, never in a sideways game.

## What's new in 0.7.3

- **The city no longer freezes after a game.** A warm phone or battery saver now slows it to half
  speed; only real overheating or under 15% battery pauses it, and settings say so when it does.
- It rests three minutes after your last touch instead of one, any touch starts it again, and the
  rain fades out as it stops instead of hanging in the air.
- **Snow and sakura.** Snow settles on roofs, wires and cranes. Lantern Row gets cherry trees and
  falling petals. Each district goes through its own four kinds of weather.

## What's new in 0.7.2

The city moves.

- **Four districts.** Every hour the view changes to another part of town: the corporate core, the
  harbour, the housing stacks or Lantern Row. Each has its own landmark, and each landmark carries
  your battery as its light column.
- **Weather every 15 minutes.** Clear, acid rain, storm and smog take turns. Turn on Real weather in
  Ripperdoc to follow the sky outside instead.
- **Eight advertisers.** The hologram now has eight companies with their own marks, and lines for the
  district, the weather, the hour, your battery and the song that's playing.
- **No extra cost.** One view is in memory at a time, painted off the main thread and only while home
  is on screen. In game mode none of it exists.

## What's new in 0.7.1

Six side swipes, and lighter, above all behind games.

- **Three apps on each side.** The home screen is split into three equal bands. Swipe right or left
  in the top, middle or bottom third to open a different app: six in all. Choose them in
  Ripperdoc, Apps. Marks on the edge
  show which third you're in. An empty slot does what the top one does.
- **Quiet in the background.** The clock, gauges, weather and music timers stop the moment you
  leave home, instead of ticking behind other apps.
- **Game mode lets go of more.** It drops every cached picture, stops listening for display changes
  (games switch refresh rate a lot) and hands memory back once, two seconds in.
- **Less memory.** App icons take about half of what they did or less, and the city lives in graphics
  memory only.
- **Smoother drawer.** Icons are prepared while loading, not as you scroll.
- City motion also rests on battery saver and while the phone is throttling.

## What's new in 0.7

The Material 3 Expressive look is gone. There is one look now, rebuilt from the ground up.

- **A city run by your phone.** Battery lights the windows and fills the corporate tower's column.
  Memory in use is the air traffic. Your weather falls on it and the hour colours it. Clearing RAM
  blacks it out. Below the tower: patched-up shacks, tangled wires, market stalls, a wet street.
- **Health and RAM panel**, back from 0.6 and larger, with a danger mark at 15% and the time to
  full while charging.
- **Targeted ads.** A hologram reads your gauges and sells you the problem. Tap for the next one;
  the low-battery and full-memory ads open battery saver and clear RAM. Nothing leaves the phone.
  It shows with the Skyline clock, and can be turned off.
- **Three clocks**: Skyline, Orbit and Tower. Double-tap to switch.
- **Drawer**: groups under neon signs in English and Kanji, large groups fold, and a strip above
  the search bar scrubs through groups or letters.
- **Side swipes** pull a shutter across with the app's name on it.
- **Settings** are a full page with five tabs.
- **City motion** runs at 30 fps, rests after a minute, stops under 15% battery, and has a switch.

## What's new in 0.6

- **New app icon**: a chamfered yellow frame around a glitched, colour-split C.
- **Unlock animation**: each unlock plays one of two at random. *Braindance boot* splits into red, green and blue layers, scanlines roll, BD SYNC climbs to 100% and it snaps into focus. *Cyberpsychosis spike* draws a red heart trace across a dark screen while neural load drops from 117% to 34%. Set it to Off, Subtle or Full in settings, and use Preview to play one now. It never blocks touches.
- **Game mode**: when you open a game, the launcher removes all its overlay windows, drops its caches and closes its home screen in the background. Everything comes back when you leave.
- **Double tap to sleep** (0.6.1): double tap empty home space and the screen collapses like an old CRT into a line, then a dot, with "JACKING OUT" underneath, then turns off. Needs Shizuku.
- **Unlock animation without the delay** (0.6.1): the animation is prepared while the screen is off and waits behind the lock screen, so it covers home the moment you unlock.
- **Split side swipes**: sideways swipes on the lower half of the home screen can open two other apps. Until you pick them, they do the same as the upper half.

## Older versions

These notes describe each version as it was. The Expressive look, its clocks and its cards were
removed in 0.7.

### 0.5

- **Edge bar no longer uses an accessibility service.** It's now a "display over other apps"
  overlay driven by Shizuku, so Google Pay and other UPI apps stop blocking payments. Back,
  home, recents and app switch are sent through Shizuku. It also runs as a foreground service,
  so it survives aggressive background killing and comes back after a reboot.

### 0.4 (Night City look)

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

### 0.3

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

### 0.2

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

### 0.1

- Tall, Dial and Wide clock faces in Roboto Flex. Tap the clock for alarms.
- A music card for whatever is playing, with a live bars visualizer.
- Up to 10 favourite apps on the home screen in Material shapes, with themed icons.
- Colours from your wallpaper, or a built-in olive palette.

## Install

1. Install [`dist/CoolLauncher.apk`](dist/CoolLauncher.apk).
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

Screenshots are rendered on the JVM with Robolectric and Roborazzi:

```bash
./gradlew :app:testDebugUnitTest
```

Tektur and Chakra Petch are licensed under the SIL Open Font License; see `licenses/`.
