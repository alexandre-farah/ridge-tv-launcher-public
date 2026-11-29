# Couch launcher: spec

A minimal home screen for Google TV / Android TV that any household can set up. It was first built for Alex and Sam, so their setup (two profiles, Lisbon, the six-app dock, the mountain wallpaper) is the example used throughout and the default in the mockup. In the app, nothing about them is hardcoded.

## Screens and navigation

### Home (default)
- Full-screen wallpaper (see Wallpapers). With a layered scene, the big clock is drawn between the back and front layers, so the landscape covers the bottom of the digits.
- Top left: date (THU 26 NOV), location with a red dot (LISBON, PORTUGAL), weather line (8° LIGHT RAIN · H 10° L 5°). The location and weather lines are hidden when weather is off.
- Top right: the profile switch (one pill per profile, the active one filled off-white), then a round settings button with a gear icon. With only one profile, the switch is hidden and only the gear shows.
- Bottom: the dock, 1 to 7 round app icons chosen in settings. There is no "All" button.
- Under the dock: a small hint button, "↓ KEEP WATCHING · ALL APPS" (or "· DISNEY+" when an app is selected).

### Focus on Home
- Two rows: the top row (profile pills, then the gear) and the dock.
- Up from the dock moves to the top row, landing on the active profile (or the gear when there is one profile). Down returns to the dock.
- In the top row, Left and Right move focus without switching. OK on a pill switches to that profile; OK on the gear opens Settings.
- A focused pill or gear gets the red focus ring.

### Dock behaviour
- Moving focus along the dock selects that app: its circle turns off-white, scales to 1.14 and gets a red ring; its name appears under it. The others show no labels.
- OK on a focused app opens the app.
- Left from the first app clears the selection. When no app is selected (for example, while focus is in the top row), Keep watching shows every app.

### Keep watching (press Down from the dock)
- The whole screen slides up 480 px (420 ms ease-out). The clock leaves the top, the dock stays visible, the Keep watching shelf appears below it.
- Shelf header: KEEP WATCHING, a chip saying ALL APPS or IN <APP>, and on the right WATCHING AS <NAME>.
- Four 16:9 cards, newest first: artwork, app name top right, thin red progress bar, title, one meta line (e.g. S4 E7 · 24 MIN LEFT · ENDS 09:27). A red NEW EPISODE badge when there is one waiting.
- Filter: with an app selected in the dock, only that app's items. With none selected, items from every app (in the dock or not) except music apps. An app counts as music when its `ApplicationInfo.category` is `CATEGORY_AUDIO`.
- With a music app selected, the shelf is titled KEEP LISTENING.
- OK on a card resumes it. Back or Up from the shelf returns to Home.
- Empty states, in the shelf's place, as one dashed box:
  - Media access not granted: "KEEP WATCHING NEEDS MEDIA ACCESS. TURN IT ON IN SETTINGS › KEEP WATCHING."
  - No history for this profile: "NOTHING HERE YET. WHAT <NAME> PLAYS WILL SHOW UP HERE."
  - No history for the selected app: "NOTHING FROM <APP> YET FOR <NAME>."

### Profiles
- 1 to 5 profiles. Each has its own history; whatever plays is recorded against the active profile.
- Switching profile updates the shelf immediately. Remember the last active profile.

### Settings
Opened from the gear. A full-screen page: section list on the left, the selected section on the right.

Navigation:
- In the section list, Up and Down change section, and the right side shows that section straight away. Right or OK moves into it. Back closes Settings and returns focus to the gear.
- Inside a section, controls sit in rows. Up and Down move between rows; Left and Right move within a row. Left from the first control in a row goes back to the section list. Back also goes back to the section list (or cancels whatever is in progress, such as a search or a dock move).
- Every change saves immediately. There is no Save button.

Sections:
1. **Profiles.** One row per profile: initial, name, ACTIVE tag on the active one, then RENAME and REMOVE. Rename and Add open the TV's on-screen keyboard; names are trimmed and capped at 12 characters. Remove needs a second OK: the button turns red and reads "OK AGAIN TO REMOVE"; moving away cancels. Removing a profile deletes its history; removing the active one switches to the first profile. Remove is not shown when only one profile is left. The ADD PROFILE row disappears at 5.
2. **Dock.** At the top, the current dock as a row of circles. OK on one picks it up (it turns red and lifts), Left and Right move it, OK or Back drops it. Below, a grid of every launchable app (5 columns) with its icon, name and state: IN DOCK · <position>, ADD, or DOCK FULL. OK adds an app to the end of the dock or removes it. At least one app stays in the dock; at most 7.
3. **Weather.** Location row with a CHANGE button: it opens the keyboard, searches Open-Meteo's geocoding API and lists up to five matches ("Paris, Île-de-France, France"); OK picks one, Back cancels. The home screen shows it as "<place>, <region or country>". Units: °C or °F. Show weather: on or off.
4. **Wallpaper.** A row of thumbnails, each showing the scene with the clock in place: Mountains, Dunes, Skyline, Sea, Your photo. OK applies one; the one in use has an off-white outline and "· IN USE" after its name.
5. **Clock.** 24 hour or 12 hour (12 hour shows no AM/PM, like 9:03). The time zone is always the TV's own.
6. **Keep watching.** Media access status (GRANTED, or NOT GRANTED with a red dot) and a CHECK AGAIN button. When not granted, show the steps to grant it (see Open questions).

### First run
On first launch, walk through four steps, each skippable and each the same screen as its settings section, with NEXT and SKIP: name your profiles, set your location, pick your dock apps, grant Keep watching access. Defaults if skipped: one profile called "Home", weather off, a dock of the first few installed video apps, the Mountains wallpaper, 24 hour clock. (Not in the mockup yet.)

## Wallpapers
- **Scenes** are built from layers: a sky gradient, a back layer (with the red sun), the clock, then front layers that cover the bottom of the digits. They're vector, so they scale to any resolution. Exact shapes and colours are in `design/mockup.html`.
- **Your photo** fills the screen (cover crop) with the clock in front of it, plus a dark scrim at the top and bottom so the text and dock stay readable. There's no depth effect.

## Data
- Settings (DataStore): profiles (id, name), active profile id, dock (ordered package names), location (name, latitude, longitude), units, weather on/off, wallpaper (scene id or photo uri), clock format, first run done.
- History item (Room): profile id, package, title, subtitle, artwork uri, position ms, duration ms, deep link (nullable), updatedAt, isNewEpisode. Deleted with its profile.
- "Ends at" = now + (duration - position).
- Weather: Open-Meteo forecast (current temperature and weather code, daily high and low) for the chosen location, refreshed every 30 minutes; keep the last reading if a refresh fails. Location search: Open-Meteo geocoding. Neither needs a key.

## Open questions
- **Media access without ADB.** On many Google TV builds the notification access screen is not reachable from Settings, so granting it may need ADB, which is too much to ask of most people. Check on a real Google TV whose settings expose it, and whether opening `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` from our app works. Until then, the settings page shows the ADB steps.
- **Getting a photo onto the TV.** Google TV has no general photo picker. Options: read the Pictures folder (needs a storage permission), a USB drive, or a small page served by the launcher on the local network that a phone can upload to. Decide before building Your photo.
- **App package and listener names** for the ADB command, once the project exists.

## Out of scope for v1
Search, more than 5 profiles, a different dock or wallpaper per profile, profile PINs, animated wallpapers.
