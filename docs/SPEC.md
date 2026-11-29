# Couch launcher: spec

## Screens and navigation

### Home (default)
- Full-screen wallpaper: a mountain landscape in layers. The big clock is drawn between the back ridge and the front ridges, so the peaks cover the bottom of the digits.
- Top left: date (THU 26 NOV), location with a red dot (LISBON, PORTUGAL), weather line (8° LIGHT RAIN · H 10° L 5°).
- Top right: profile switch, two pills, Alex and Sam. The active one is filled off-white.
- Bottom: the dock, six round app icons in this order: Stremio, Disney+, Prime Video, YouTube, YouTube Music, BBC iPlayer. There is no "All" button.
- Under the dock: a small hint button, "↓ KEEP WATCHING · ALL APPS" (or "· DISNEY+" when an app is selected).

### Dock behaviour
- Moving focus along the dock selects that app: its circle turns off-white, scales to 1.14 and gets a red ring; its name appears under it. The others show no labels.
- OK on a focused app opens the app.
- When focus is not on any app (e.g. on the profile switch), Keep watching shows every app.

### Keep watching (press Down from the dock)
- The whole screen slides up 480 px (420 ms ease-out). The clock leaves the top, the dock stays visible, the Keep watching shelf appears below it.
- Shelf header: KEEP WATCHING, a chip saying ALL APPS or IN <APP>, and on the right WATCHING AS <NAME>.
- Four 16:9 cards, newest first: artwork, app name top right, thin red progress bar, title, one meta line (e.g. S4 E7 · 24 MIN LEFT · ENDS 09:27). A red NEW EPISODE badge when there is one waiting.
- Filter: with an app focused in the dock, only that app's items; with none, all apps except music.
- YouTube Music focused: the shelf is titled KEEP LISTENING.
- OK on a card resumes it. Back or Up from the shelf returns to Home.

### Profiles
- Alex and Sam each have their own history. Whatever plays is recorded against the active profile.
- Switching profile updates the shelf immediately. Remember the last profile.

## Data
- History item: profile, package, title, subtitle, artwork uri, position ms, duration ms, deep link (nullable), updatedAt, isNewEpisode.
- "Ends at" = now + (duration - position).
- Weather: Open-Meteo current + daily high/low for Lisbon, Portugal.

## Out of scope for v1
Search, settings screen, wallpaper picker, more than two profiles.
