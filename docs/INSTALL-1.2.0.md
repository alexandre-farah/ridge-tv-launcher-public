# Ridge 1.2.0: setup

This repository is [Ridge](https://github.com/crispyastrologer/RidgeTVLauncher) by crispyastrologer plus one update. No calendar link or personal settings are inside, and there is no ready-made app: you build it yourself.

## What's new

- Under each dock app: that app's suggestions, Down again for its Keep watching. Music apps: recently played, then playlists.
- Today (calendar) button and card, using your own Google Calendar.
- Optional lights button (OK switches on and off, hold OK for movie night).
- Music card with previous, play/pause and next.
- New header: city and date, temperature scale, air, UV, humidity.
- Home button caught before Google TV sees it.
- White pulsing selection and a faint pixel style.

## Step 1: get the code

If you already have the original Ridge folder (keep your `keystore.properties` in it, so the update installs over your current app and keeps history and settings):

```
cd RidgeTVLauncher
git pull https://github.com/alexandre-farah/ridge-tv-launcher-public.git main
```

Starting fresh:

```
git clone https://github.com/alexandre-farah/ridge-tv-launcher-public.git
cd ridge-tv-launcher-public
```

## Step 2: add your calendar (optional)

1. On a computer, open Google Calendar > Settings > pick your calendar > **Integrate calendar**.
2. Copy **Secret address in iCal format**.
3. Paste it into a new file `calendar-link.txt` in the project folder. One link per line for several calendars.

Keep it private: git ignores the file, but **an app built with it contains your link, so don't share or upload that app**. Without the file, the calendar button stays hidden.

## Step 3: build and install

```
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

If the install is refused because of a different signature, your TV has a Ridge signed with another key. Either build with that key, or run `adb uninstall app.ridge.launcher` first, which **deletes watch history and settings**.

Don't use Ridge Setup to update afterwards: it downloads the original release, not this one.

## Step 4: switch things on

Connect adb to your TV, then:

| What | How |
|---|---|
| App suggestions | `adb shell pm grant app.ridge.launcher android.permission.READ_TV_LISTINGS` |
| Keep watching and music card | `adb shell cmd notification allow_listener app.ridge.launcher/app.ridge.launcher.media.MediaListener` |
| Home button | TV: Settings > System > Accessibility > **Ridge Home button**. Switch it on (off and on again if it already shows on) |

**TCL TVs only**, if the Home button still opens Google TV:

```
adb shell cmd appops set app.ridge.launcher AUTO_START allow
adb shell cmd appops write-settings
```

Then switch **Ridge Home button** off and on again.

## Step 5: lights button (optional, off by default)

It asks Google TV's assistant to run three routines. In the Google Home app, make routines with these voice commands, each controlling your lights without a spoken reply:

- `normal lights`
- `movie night`
- `lights off`

Then switch it on in Ridge: Settings > Lights > On.

## Step 6: make it yours

In Ridge's Settings: your city (weather), dock apps, profiles, wallpaper, selection style.

## Good to know

- Tested on one TCL Google TV (Android 14).
- Not yet tested: after sleep or a power cut, and opening a suggestion card.
- Suggestions depend on each app. YouTube, Prime Video and Spotify share some. Netflix shares only part-watched shows. Others may share nothing.
- Google TV's own home is never changed or disabled.
