# Couch launcher

A minimal home screen (launcher) for Google TV / Android TV that any household can set up: 1 to 5 profiles, their own dock, location and wallpaper, all set in an in-app Settings screen. It was first built for Alex and Sam; their setup is the example in the docs and the mockup, never hardcoded in the app.

Read these before writing code:
- `docs/SPEC.md`: what the launcher does and how it behaves with a TV remote.
- `docs/DESIGN.md`: the visual language, tokens and exact layout.
- `design/mockup.html`: the approved design. Open it in a browser. It is the source of truth for look and behaviour; match it.

## Stack (proposed, confirm with the user before scaffolding)
- Kotlin, Jetpack Compose for TV (`androidx.tv:tv-material`), minSdk 30 (Android 11), target latest.
- One `HomeActivity` registered for `android.intent.action.MAIN` with categories `HOME`, `DEFAULT` and `LEANBACK_LAUNCHER`.
- Local storage: Room (watch history per profile), DataStore (settings, active profile).
- Weather: Open-Meteo forecast and geocoding (no API key) for the location chosen in Settings, refresh every 30 min.

## The hard part: Keep watching across apps
A sideloaded launcher cannot read other apps' Watch Next rows: only apps in the privileged system partition can read the whole TV Provider database. Do not build on `TvContract.WatchNextPrograms` for other apps' data.

Plan instead, in this order:
1. **Media sessions.** A `NotificationListenerService` lets the launcher call `MediaSessionManager.getActiveSessions()`. Record each session's package, title, subtitle, artwork, position and duration into Room, against the active profile. This builds our own history for any app that publishes a media session (most do, including YouTube, YouTube Music, Prime Video, Disney+, iPlayer and Stremio's player). The listener can be enabled once over ADB: `adb shell cmd notification allow_listener <pkg>/<service>`.
2. **Resume.** Opening a card launches the app's deep link where one is known, otherwise the app's main activity. Store deep links when a session exposes one.
3. **Optional later:** Trakt sync for Stremio.

Verify each app actually publishes usable metadata on the user's TV before promising it; report gaps honestly.

## Working rules
- Remote first: everything must work with D-pad, OK and Back. Every focusable thing needs a visible focus state.
- No emoji, no brand logos drawn by hand: use each app's real icon from `PackageManager` inside the round mask.
- Keep the home screen empty apart from wallpaper, clock, weather, profile switch, the settings gear and dock.
- Nothing household-specific in code: names, location, dock apps and wallpaper come from settings.
- Small, reviewable commits.
