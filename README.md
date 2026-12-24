# lite-tv-launcher

A tiny home screen for low-RAM TV sticks and TVs. No ads, no autoplaying trailers, no recommendation rows, no dependencies, and an APK of about 25 KB.

There is one build per device family, each with its own device-specific code:

| Build | For | APK | RAM |
|---|---|---|---|
| Google TV | Google TV / Android TV sets (built on a TCL 32V4C, 1 GB RAM, Android 14) | `lite-tv-launcher-google-tv.apk` | ~20 MB (stock home: ~107 MB) |
| Fire TV | Amazon Fire TV on Fire OS 7/8 (built on a Fire TV Stick 4K Max 2nd Gen) | `lite-tv-launcher-fire-tv.apk` | ~45 MB at 1080p (Amazon home: ~160 MB) |
| XGIMI | XGIMI projectors on Android TV (built on a Horizon S Pro, Android TV 11) | `lite-tv-launcher-xgimi.apk` | stock home: ~158 MB |

## Features

- Clock (with seconds) and date at the top, with a **Settings** shortcut (and **Inputs** for the HDMI/source menu on Google TV and XGIMI)
- Live network status beside Settings: Wi-Fi (or Wired) in green, a red crossed-out icon when there's no network, and **VPN on** in green when any VPN app is connected
- A grid of every installed TV app, using each app's banner. Tiles resize to fill the whole screen without scrolling (from 90 dp up to 260 dp wide); past that it scrolls
- Long-press OK on an app to move it, hide it, open App info (force stop, clear cache) or uninstall it
- Hidden apps are kept under a "Hidden apps" tile at the end of the grid
- Pressing Home while already home jumps back to the first app

The first-run order and hidden set are in `DEFAULT_ORDER` and `DEFAULT_HIDDEN` in each build's `Device.java`.

## Download

Every release has a ready-to-install APK per device. These links always point to the newest ones:

- Google TV: https://github.com/mannam95/lite-tv-launcher/releases/latest/download/lite-tv-launcher-google-tv.apk
- Fire TV: https://github.com/mannam95/lite-tv-launcher/releases/latest/download/lite-tv-launcher-fire-tv.apk
- XGIMI: https://github.com/mannam95/lite-tv-launcher/releases/latest/download/lite-tv-launcher-xgimi.apk

Releases up to v1.0.0 had a single `lite-tv-launcher.apk`, which is the Google TV build.

To install it without a computer:

1. On the TV, install **Downloader** (by AFTVnews) from the Play Store or the Amazon Appstore.
2. Open it and enter the link for your device. When asked, allow Downloader to install unknown apps.
3. Install the APK. Lite TV now appears in your app list.

To make it the home screen you still need a computer once. See [Google TV](#google-tv), [Fire TV](#fire-tv) or [XGIMI](#xgimi).

## Code layout

```
app/src/main/       shared home screen (grid, app menu, clock)
app/src/googleTv/   Google TV: Device.java (defaults, Inputs), registers as the HOME app
app/src/fireTv/     Fire TV: Device.java (defaults), HomeGuardService (Home button takeover)
app/src/xgimi/      XGIMI: Device.java (defaults, XGIMI source menu), registers as the HOME app
```

To support another device, add a flavor to `productFlavors` in `app/build.gradle` and an `app/src/<flavor>/` folder with its own `Device.java` and `AndroidManifest.xml`. CI then publishes `lite-tv-launcher-<flavor>.apk` with every release, with no workflow change.

## Releasing

Releases are automatic. Every push to `main` makes CI work out the next version from the commit messages ([Conventional Commits](https://www.conventionalcommits.org)), build a signed APK for every device, tag the commit and publish a GitHub release:

| Commit prefix | Release |
|---|---|
| `feat!:`, `fix!:` or `BREAKING CHANGE` | major (1.2.3 → 2.0.0) |
| `feat:` | minor (1.2.3 → 1.3.0) |
| `fix:`, `perf:` | patch (1.2.3 → 1.2.4) |
| anything else (`chore:`, `docs:`, `ci:` …) | no release |

To force a bump, run the **release** workflow manually from the Actions tab.

CI signs with the keystore stored in the repo secrets `LTV_KEYSTORE_BASE64`, `LTV_KEYSTORE_PASSWORD`, `LTV_KEY_ALIAS` and `LTV_KEY_PASSWORD`. Every release must use the same key, or installed copies can't update.

## Build

You need JDK 17 and the Android SDK (platform 35).

```sh
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew assembleRelease          # every device
./gradlew assembleFireTvRelease    # just one
```

The APKs land in `app/build/outputs/apk/<flavor>/release/`. Without the `LTV_*` signing env vars, local release builds are signed with the debug key. They can't update a copy installed from a GitHub release, so uninstall that copy first.

## Google TV

1. On the TV, open **Settings → System → About** and press OK on **Android TV OS build** 7 times.
2. Open **Developer options** and turn on **Wireless debugging**. Choose **Pair device with pairing code**.
3. On the laptop:

```sh
adb pair <tv-ip>:<pairing-port> <code>
adb connect <tv-ip>:<port>
adb install -r lite-tv-launcher-google-tv.apk
adb shell cmd package set-home-activity com.litetv.launcher/.HomeActivity
```

On Google TV, the stock home screen is a privileged system app and wins the Home button anyway. To make Lite TV the home screen, disable the stock one and the setup app that restores it:

```sh
adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
adb shell pm disable-user --user 0 com.google.android.tungsten.setupwraith
```

Undo:

```sh
adb shell pm enable com.google.android.tungsten.setupwraith
adb shell pm enable com.google.android.apps.tv.launcherx
adb uninstall com.litetv.launcher
```

## Fire TV

Fire OS always sends the Home button to Amazon's home screen, and that app also holds the Settings menu, so it can't be disabled. Instead, Lite TV has a small accessibility service that opens Lite TV the moment Amazon's home screen appears. It only watches which screen is open and reads nothing on it. You may see Amazon's screen for a split second on each Home press.

1. On the Fire TV, open **Settings → My Fire TV → About** and press OK on the first line 7 times.
2. Open **My Fire TV → Developer options** and turn on **ADB debugging**. The IP is under **About → Network**.
3. On the laptop (accept the prompt on the TV the first time):

```sh
adb connect <tv-ip>:5555
adb install -r lite-tv-launcher-fire-tv.apk
adb shell settings put secure enabled_accessibility_services com.litetv.launcher.firetv/com.litetv.launcher.HomeGuardService
adb shell settings put secure accessibility_enabled 1
```

Fire OS turns the service off whenever the app is updated, so run the two `settings put` lines again after each update. If Amazon's home screen is already showing when the service turns on, open Lite TV once from the app list; from then on (and after every reboot) the Home button lands on Lite TV.

Undo:

```sh
adb shell settings delete secure enabled_accessibility_services
adb uninstall com.litetv.launcher.firetv
```

## XGIMI

1. On the projector, open **Settings → Device Preferences → About** and press OK on **Build** 7 times.
2. Open **Device Preferences → Developer options** and turn on **USB Debugging**. This also opens ADB over the network on port 5555. The IP is under **Network & Internet**.
3. On the laptop (accept the prompt on the projector the first time):

```sh
adb connect <projector-ip>:5555
adb install -r lite-tv-launcher-xgimi.apk
adb shell cmd package set-home-activity com.litetv.launcher.xgimi/com.litetv.launcher.HomeActivity
```

The stock Android TV home screen declares a higher priority and wins the Home button anyway, so disable it (it stays installed):

```sh
adb shell pm disable-user --user 0 com.google.android.tvlauncher
```

Undo, even without a computer: first **Settings → Apps → See all apps → Show system apps → Android TV Home → Enable**, then uninstall Lite TV from **Settings → Apps**. With a computer:

```sh
adb shell pm enable com.google.android.tvlauncher
adb uninstall com.litetv.launcher.xgimi
```

## Troubleshooting

- If Gradle downloads time out on a network with broken IPv6, run the build with `GRADLE_OPTS="-Djava.net.preferIPv4Stack=true"`.
