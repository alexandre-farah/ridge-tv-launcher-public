# Ridge

A calm home screen for Google TV and Android TV. A big clock tucked behind a landscape that follows the weather outside, round app icons, and a Keep watching shelf one press down. Up to five profiles, each with their own history.

![Ridge's scenes](design/screens/scenes-new.png)

## What it does
- **Wallpapers that follow the weather.** Four drawn scenes (Mountains, Dunes, Skyline, Sea) with the clock tucked behind the landscape, 61 photos that change with the time of day and the weather, or a plain colour. Rain, snow, mist, clouds, stars and a moon at night, from the live forecast.
- **A dock of up to seven apps.** Choose them in Settings. Press Right past the last app for every app on the TV.
- **Keep watching.** Press Down from the dock: what you were watching, newest first, with a picture and how much is left. Select an app first to see only that app. When you finish an episode, an "Up next" card for the next one appears.
- **Profiles.** Up to five, each with their own Keep watching.
- **Style.** Accent colour, four clock faces, and app icons as the originals or in matching line, dot and colour styles.
- **Remote first.** Everything works with the arrows, OK and Back.

## Install on your TV
You need a Google TV or Android TV running Android 11 or newer (Chromecast with Google TV, Google TV Streamer, most smart TVs with Google TV). No computer is needed for steps 1 to 4.

**1. Allow apps from outside the Play Store.** On the TV, install **Downloader** (by AFTVnews) from the Play Store. Then go to Settings › Apps › Security & restrictions › Unknown sources and switch on **Downloader**. If you don't see that menu: Settings › System › About, press OK on **Android TV OS build** seven times to turn on developer options, then try again.

**2. Download and install Ridge.** Open Downloader and enter this address:

```
https://github.com/crispyastrologer/RidgeTVLauncher/releases/latest/download/Ridge.apk
```

Press **Install** when it's downloaded, then **Done**. (You can delete the downloaded file afterwards.)

**3. Open Ridge.** It's in your apps list. A short walkthrough sets up profiles, your location for the weather and the dock. You can skip any step and change everything later in Settings (the gear, top right).

**4. Make the Home button open Ridge.** Google TV always sends the Home button to its own home screen, so Ridge comes with a small helper that brings Ridge back instead. Settings › System › Accessibility › **Ridge Home button** › On. It only notices when Google TV's home screen opens; it doesn't read anything on screen. (The walkthrough has a button that takes you there.)

**5. Optional: turn on Keep watching.** Android only lets an app read what other apps are playing after a one-time permission that the TV has no menu for, so it's given once over the network from a computer or an Android phone:
1. On the TV: Settings › System › Developer options › **Wireless debugging** › On, then **Pair device with pairing code**. Note the address and code it shows.
2. On a computer with [Android platform tools](https://developer.android.com/tools/releases/platform-tools) (or an ADB app on an Android phone), run, using your TV's numbers:
   ```
   adb pair 192.168.1.50:37000 123456
   adb connect 192.168.1.50:41000
   adb shell cmd notification allow_listener app.ridge.launcher/app.ridge.launcher.media.MediaListener
   ```
   The first address is the pairing one; the second is the one shown on the Wireless debugging screen itself.
3. In Ridge: Settings › Keep watching › **Check again**. You can switch Wireless debugging off afterwards.

### Updating
Download the new version the same way (step 2) and install it over the old one. Your settings and history stay.

### Going back to Google TV's home
Switch off Settings › System › Accessibility › Ridge Home button, or uninstall Ridge (Settings › Apps › Ridge › Uninstall). Google TV's own home is never changed or disabled, so it's always there to go back to.

## How well each app works with Keep watching
Ridge can only show what each app reports while it plays:

| App | What Ridge gets |
|---|---|
| Stremio, Disney+, YouTube, BBC iPlayer | Title, episode, picture and progress |
| Prime Video | Title and picture (looked up on Prime Video's site from the id it sends) |
| Netflix, Channel 4, ITVX | Nothing: a card that just reopens the app |
| YouTube Music | No song names; a "Continue listening" line under the clock with the cover |

Other apps that publish a media session usually work too. Settings › Keep watching lets you hide apps from the shelf, pause recording, or clear a profile's history. Long-press OK on a card to remove it.

## Privacy
- Everything Ridge records stays on the TV. There are no accounts and no analytics.
- Ridge contacts: **Open-Meteo** for the weather (the location you pick), **TVmaze** for the next episode and missing episode pictures (the show's title only), and **Prime Video's website** for titles (the content id Prime sends). Nothing else.

## Credits
- Weather: [Open-Meteo](https://open-meteo.com) (CC BY 4.0). Episode data: [TVmaze](https://www.tvmaze.com) (CC BY-SA 4.0).
- Photos: 61 photos from Wikimedia Commons, credited one by one in [docs/PHOTO-CREDITS.md](docs/PHOTO-CREDITS.md) and in Settings › Wallpaper.
- Line icons: [Lawnicons](https://github.com/LawnchairLauncher/lawnicons) by the Lawnchair team and contributors (Apache License 2.0).
- Colour icons: [minimal-tv-icons](https://github.com/Mortisshadow/minimal-tv-icons) by Mortisshadow (MIT License). App logos belong to their owners.
- Fonts: [Doto](https://fonts.google.com/specimen/Doto), [Inter](https://rsms.me/inter/) and [Space Mono](https://fonts.google.com/specimen/Space+Mono), all under the SIL Open Font License.
- Ridge is not affiliated with Google, YouTube or any of the apps it works with.

## Licence
Ridge's code is under the [MIT License](LICENSE). The photos, icons and fonts it bundles keep their own licences, listed under Credits.

## For developers
Kotlin and Jetpack Compose, minSdk 30. Build with JDK 17 and the Android SDK:

```
./gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. Release builds are signed with the key described in a git-ignored `keystore.properties`; without that file they're signed with your debug key, which is fine for your own TV (it won't install over the published release, so uninstall that first).

- `docs/SPEC.md`: how everything behaves, per-app findings and the to-do list.
- `docs/DESIGN.md` and `design/mockup.html`: the visual language and the original design (open the mockup in a browser; arrows, Enter and Esc act as the remote).
- `tools/scenes.py`, `tools/lawnicons.py`, `tools/tv_icons.py`, `tools/photo_masks.py`: generate the scene art, icons and photo masks.

The project was built with [Claude Code](https://claude.com/claude-code); `CLAUDE.md` holds its working notes if you want to continue it the same way.
