# Changelog

These notes describe each version as it was. The Expressive look, its clocks and its cards were
removed in 0.7.

## 0.7.24

- **Home stays when you leave a game.** Game mode was still on as home opened, so home closed itself and had to be
  opened again. It now stays the first time.
- **Less asking during a game.** If the phone doesn't tell the edge bar that the screen was turned, the check for which
  app is in front now waits by itself while the screen is sideways.

## 0.7.23

- **The drawer opens without a hitch.** All of it was built in the first frame of the swipe, every time. It's now built
  out of sight just after home settles, with its picture ready, so a swipe only has to move it. It still opens as new
  each time, and it's let go as soon as you leave home. The pictures of home's clock, signs and music deck are kept
  ready as well, and cover only what they show.

## 0.7.22

- **A smoother drawer.** The glitch on the way up cuts the drawer into 14 slices, and every slice drew the whole drawer
  again, on every frame. It's now drawn once and the slices are cut from that picture. The same goes for home's gauges,
  clock and signs as they fade behind it.
- **Asks to be your home app again if Android forgets.** That can happen after a crash. Android goes on saying Cool
  Launcher holds the home role, so the launcher now checks what the home button really opens. "Not now" is
  remembered until it has been your home app again. "Make default" in Ripperdoc works in this case too.

## 0.7.21

- **Music costs less.** Every move of the music bars had the whole home screen drawn again, 24 times a second. While
  music plays and home rests, everything behind the bars is now kept as a finished picture, and so is the music deck.
  The bars are copied from one image instead of drawn cell by cell. They look and move the same.

## 0.7.20

- **Home stops drawing when you leave it alone.** While the phone was plugged in, the light running along the health
  bar redrew home about 94 times a second, for as long as it was on screen. It now rests 15 seconds after the last
  touch, along with the health bar faults, the clock's glitch, the ad's tear and the traffic. One touch starts them again.
- **120 Hz only when it shows.** Home asks for it while you touch it and for 2.5 seconds after, then lets the phone
  choose. The edge panel asks only while it is open.
- Home's timers stop as soon as another window is in front. The Tower clock, which has no seconds, updates once a minute at rest.

## 0.7.19

- **Less battery on the home screen.** Rain, lightning, traffic and the music bars move at 24 fps, and the city
  rests after 15 seconds without a touch instead of three minutes. One touch, or coming back home, starts it again.
  Swipes, the drawer and every other animation still ask for 120 Hz.
- Lightning can no longer stay lit when the city rests in the middle of a flash.

## 0.7.18

- The settings that Cool Launcher re-applies after a reboot (V-Appstore, Link to Windows) are now only for the
  vivo I2301. Every other phone is left alone, including by the V-Appstore block from 0.7.16.

## 0.7.17

- **More settings survive a reboot.** Each time Shizuku starts, V-Appstore also loses its phone and
  notification permissions again, and Link to Windows is switched off again. The edge bar log says how it went.
- Clearing RAM leaves V-Appstore alone, since it comes back within seconds.

## 0.7.16

- **V-Appstore stays offline.** It updates itself and then takes over Play Store links. Each time Shizuku
  starts, Cool Launcher blocks its internet again, since Android forgets that on reboot.
- Shizuku commands can no longer get stuck on their own error messages, and one that takes too long is always
  stopped.

## 0.7.15

- **The card drawer is back, rebuilt.** Each group is a lit shopfront in its own colour, two to a row: three
  apps to tap straight away and the rest as small signs. Tap a group's sign and the whole group tears open out
  of its card, with names.
- **Three drawers to choose from.** Cards (the default), Signs (the drawer up to 0.7.14) and A to Z, in
  Ripperdoc under Apps or in the drawer's own menu.

## 0.7.14

- **The app switcher is a chrome spine.** One vertebra per recent app, Home at the tail. It arches towards
  the app beside your finger, which draws a blade with its name. Slide fast and it leaves afterimages; let
  go and the blade flies across.
- **Lit means go.** The app you're already in shows a hollow blade, because letting go there changes nothing.
- **New guides on the screen edges.** The same spine folded away, in your own accent colour. They tuck in
  while the switcher is out.
- **Steadier.** One canvas instead of dozens of parts: a normal frame costs about what it did, the slowest
  ones less than half. Nothing is redrawn while your finger is still.

## 0.7.13

- **Backup and restore.** One file with every setting: swipe apps, groups, hidden apps, games, colours.
  Ripperdoc, System, Memory shard. It takes your fingerprint when there are hidden apps in it.
- **Give a friend your setup.** The same file without your hidden apps or your weather district. Theirs
  stay as they are when they use it.

## 0.7.12

- **Back is a monowire now.** You pull a live wire off the screen edge. Current runs along it to an arrow
  plate, which follows your finger up and down and lights when letting go means Back.
- **Letting go has an ending.** The plate snaps home through its own afterimages and the wire rings. Pull
  too little and it just falls slack.
- **It no longer misleads you.** Back fired at 44 dp of pull but only looked ready at 56.

## 0.7.11

- **The app switcher shows what's open now.** It reads the list the moment your finger lands. It used to
  open with the list from last time and catch up late, so apps you had just used were missing and
  a slide could land on the wrong one.
- **Empty after clearing RAM.** It used to fill up with everything from the last three days.
- **One slide is enough.** If Android refuses a switch, or says yes and does nothing, the launcher
  notices and opens the app anyway. The edge bar's log in Settings says when that happened.
- The phone's Settings app shows up in the switcher too.

## 0.7.10

- **Clearing RAM also stops the phone's own launcher** (`com.android.launcher3`), which stays loaded
  behind Cool Launcher. Needs Shizuku, and Cool Launcher as your default home app.

## 0.7.9

- **Far less buzzing.** One soft tick when a back or side swipe is far enough to count, and when you
  hold an app. Sliding through the app switcher or the drawer's jump strip, clearing RAM and Do Not
  Disturb no longer vibrate, and nothing buzzes twice.
- **Vibration off** is one switch: Ripperdoc, Screen.

## 0.7.8

Same launcher, every feature and effect kept, much lighter to carry.

- **Far less memory.** App signs take a sixteenth of what they did. Behind other apps and games the
  launcher now hands back the painted city and the graphics memory Android had left with it.
- **Less work per frame** while you pull the drawer or swipe to an app: it only redraws, where it used
  to rebuild parts of the screen every time.
- **Back closes the drawer and settings** with the system's own back key or gesture. On Android 15 it
  did nothing.
- **Tidier inside.** The two thousand-line files are split up, unused code is gone, and the unused
  "Modify system settings" permission with it.

## 0.7.7

- **Tap the tower three times for Do Not Disturb.** Works on the tallest building of every district.
  The city blinks and a red crossed-out ring lights up on it. Three more taps end it.
- **Quiet means quiet.** No holograms while Do Not Disturb is on, however you turned it on.

## 0.7.6

- **The Vault locks.** Hidden apps open with your fingerprint, face or PIN. It locks again when you
  leave, and hidden apps stay out of the game, food and RAM lists. Android does the checking.
- **Hold an app for its shortcuts**, like a new chat or an incognito tab. Up to four, above the rest
  of the menu.
- **Notification dots.** A lit corner on the app in the drawer, and the icons of waiting apps beside
  the date on home. The launcher looks only while home is in front, and only at which app.
- **Smarter search.** Initials (cod), sums (18% of 2400), people to call or text, and the web.

## 0.7.5

- **Edge bar switch in Quick Settings.** One tap takes every edge window away, so sites and apps can
  ask for the camera again; one more brings it back. Ripperdoc, Edge bar adds the tile for you.
- **Holograms that do what they say.** Tap DON'T LOOK UP! for the forecast, with the city under the
  real sky for five seconds. BREATHE LESS reads the air quality, YOU BLINKED your screen time, OWN
  NOTHING the apps you never open. Others skip the song, open alarms or your food app, or turn on Do
  Not Disturb until morning. The ✕ waves one away.
- **Only when it's true:** RUNNING TOO HOT, EDGE BAR OFFLINE and NEW CHROME IN STOCK.
- **Less battery.** The edge strip no longer asks for 120 Hz over every other app.

## 0.7.4

- **Pick your games.** Ripperdoc, Screen, Your games: every app with a switch. The ones Android
  labels as games are already on.
- **Upright games work too.** Game mode now runs whenever a game is open, not only sideways. The
  check runs just after you leave home and while a game is open upright, never in a sideways game.

## 0.7.3

- **The city no longer freezes after a game.** A warm phone or battery saver now slows it to half
  speed; only real overheating or under 15% battery pauses it, and settings say so when it does.
- It rests three minutes after your last touch instead of one, any touch starts it again, and the
  rain fades out as it stops instead of hanging in the air.
- **Snow and sakura.** Snow settles on roofs, wires and cranes. Lantern Row gets cherry trees and
  falling petals. Each district goes through its own four kinds of weather.

## 0.7.2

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

## 0.7.1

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

## 0.7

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

## 0.6

- **New app icon**: a chamfered yellow frame around a glitched, colour-split C.
- **Unlock animation**: each unlock plays one of two at random. *Braindance boot* splits into red, green and blue layers, scanlines roll, BD SYNC climbs to 100% and it snaps into focus. *Cyberpsychosis spike* draws a red heart trace across a dark screen while neural load drops from 117% to 34%. Set it to Off, Subtle or Full in settings, and use Preview to play one now. It never blocks touches.
- **Game mode**: when you open a game, the launcher removes all its overlay windows, drops its caches and closes its home screen in the background. Everything comes back when you leave.
- **Double tap to sleep** (0.6.1): double tap empty home space and the screen collapses like an old CRT into a line, then a dot, with "JACKING OUT" underneath, then turns off. Needs Shizuku.
- **Unlock animation without the delay** (0.6.1): the animation is prepared while the screen is off and waits behind the lock screen, so it covers home the moment you unlock.
- **Split side swipes**: sideways swipes on the lower half of the home screen can open two other apps. Until you pick them, they do the same as the upper half.

## 0.5

- **Edge bar no longer uses an accessibility service.** It's now a "display over other apps"
  overlay driven by Shizuku, so Google Pay and other UPI apps stop blocking payments. Back,
  home, recents and app switch are sent through Shizuku. It also runs as a foreground service,
  so it survives aggressive background killing and comes back after a reboot.

## 0.4 (Night City look)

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

## 0.3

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

## 0.2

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

## 0.1

- Tall, Dial and Wide clock faces in Roboto Flex. Tap the clock for alarms.
- A music card for whatever is playing, with a live bars visualizer.
- Up to 10 favourite apps on the home screen in Material shapes, with themed icons.
- Colours from your wallpaper, or a built-in olive palette.
