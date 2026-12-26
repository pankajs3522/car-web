# Car Web

A tile launcher and small web browser for the car screen, for use **only while parked**.
It runs on phones with Android 15 or newer and appears in the app list of Android Auto™.

> **Use it only while the car is parked, and at your own risk.** Follow the traffic laws where you
> are; some places restrict video screens near the driver. This is an unofficial personal project.
> It is not made, approved or supported by Google, YouTube, any streaming service or any car maker.

## Features
- Large tiles for your favourite sites: long-press to move, edit or remove them
- Tabs, bookmarks, history, downloads and full-screen video
- A large keyboard for the car screen, or type on the phone instead
- Desktop site for one tab, or always for the sites you choose. Popular video sites are on the
  list from the start; change it in Menu > Desktop sites
- Asks before a site may use your location, camera, microphone or protected video
- Picks 720p on YouTube when a video starts, because car screens are small. You can still choose
  another quality for each video

## Install
1. Download the APK from this project's Releases page to your phone and open it. Android will ask
   you to allow installs from that app.
2. Open Car Web once on the phone and accept the safety notice.
3. Open the Android Auto settings on the phone, tap "Version and permission info" 10 times and
   choose OK.
4. Three-dot menu > Developer settings > turn on "Unknown sources".
5. Reconnect the phone to the car and look for Car Web in the app list. If it is missing, check
   "Customise launcher" in the Android Auto settings.

## Known limits
- Netflix opens and lets you browse, but refuses to play videos in this browser.
- Protected video depends on each service. A service may stop working at any time.
- Android Auto decides which apps may run and when. A future update could block this one.

## Privacy
Car Web has no account, ads or tracking, and sends nothing to its developers. History, bookmarks
and settings stay on your phone. The websites you visit have their own privacy policies.

## Build
Open the folder in Android Studio, or run `./gradlew assembleDebug` with JDK 17 or newer.

To sign a release, put a `signing.properties` file in a `CarWebSigning` folder in your home folder
with `storeFile`, `storePassword` and `keyAlias`, then run `./gradlew assembleRelease`.
Never add your key to the project.

If the car does not list the app, this shows why Android Auto rejected it:

    adb logcat -d | grep -iE "CAR.VALIDATOR|app.carweb.launcher"

## Licence
[Apache License 2.0](LICENSE). The software comes without any warranty.

Android and Android Auto are trademarks of Google LLC. Other names belong to their owners and are
used only to describe what the app works with.
