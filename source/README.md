# Car Web: a parked web browser and tile launcher for Android Auto™ screens

Car Web is a free, open-source Android app that opens websites on your car's screen **while the car
is parked**. It has large tiles, tabs, a car-sized keyboard and full-screen video. It works with
Android Auto on phones with Android 15 or newer, and does not need root.

> **Use it only while parked, and at your own risk.** Follow the traffic laws where you are; some
> places restrict video screens near the driver. This is an unofficial personal project. It is not
> made, approved or supported by Google, YouTube, any streaming service or any car maker.

**Contents:** [Quick facts](#quick-facts) · [Features](#features) · [Install](#how-to-install-car-web) ·
[Video sites](#which-video-sites-work) · [FAQ](#faq) · [Troubleshooting](#troubleshooting) ·
[Privacy](#privacy) · [Build](#build-from-source) · [Author](#author) ·
[Licence](#licence)

## Quick facts

| | |
|---|---|
| **What it is** | Web browser and tile launcher for the car screen |
| **When it works** | Only while the car is parked |
| **Phone needed** | Android 15 or newer (API level 35+) |
| **Car needed** | A car or head unit that supports Android Auto and its parked apps |
| **Root needed** | No |
| **Price** | Free, with no ads and no account |
| **Where to get it** | The APK on this project's Releases page. It is not on Google Play |
| **App ID** | `app.carweb.launcher` |
| **Built with** | Java 17 and Android WebView, with no third-party libraries |
| **Licence** | Apache 2.0 |

## Features

- **Tile home screen:** large buttons for your favourite sites. Long-press to move, edit or remove them.
- **Full browser basics:** up to 8 tabs, bookmarks, history, downloads and file uploads.
- **Full-screen video:** made for small, wide car displays.
- **Large car keyboard:** big keys on the car screen, or type on your phone instead.
- **Desktop site mode:** for one tab, or always for the sites you choose. Popular video sites use it
  from the start.
- **720p on YouTube:** chosen when a video starts, because car screens are small. You can still pick
  another quality for each video.
- **Permission control:** asks before a site may use your location, camera, microphone or protected
  video.

## How to install Car Web

1. Download the APK from this project's Releases page to your phone and open it. Android will ask you
   to allow installs from the app you opened it with.
2. Open Car Web once on the phone and accept the safety notice.
3. In Car Web on the phone, open the menu and choose **Open Android Auto settings**. Tap **Version
   and permission info** 10 times and choose **OK**.
4. Open the three-dot menu, choose **Developer settings** and turn on **Unknown sources**.
5. Connect the phone to the car, park, and open **Car Web** from the car's app list.

## Which video sites work?

Car Web opens ordinary websites, so each service decides whether its videos play.

| Service | Status |
|---|---|
| YouTube | Plays |
| Prime Video | Plays, after you allow protected video |
| JioHotstar | Plays, after you allow protected video |
| Netflix | Opens and lets you browse, but **videos do not play** |
| Twitch, Vimeo, SonyLIV, ZEE5 and others | The sites open; playback has not been confirmed |

You need your own account for paid services. Any service can change or stop working at any time.

## FAQ

### Can I use Car Web while driving?
No. It is only for use while parked. Never use it while driving.

### Does Car Web need root?
No. You only need to allow the APK to be installed and turn on "Unknown sources" in Android Auto's
developer settings.

### Where is the Android Auto app on my phone?
Most phones have no icon for it, because it is part of the phone's settings. In Car Web on the phone,
open the menu and choose **Open Android Auto settings**. You can also search for "Android Auto" in
your phone's settings.

### Why is Car Web not on Google Play?
It is a personal project for direct installation. It uses the "game" app category so that Android
Auto lists it as a parked app, and that does not fit Google Play's rules for a browser.

### Why doesn't Netflix play?
Netflix shows an error when a video starts, even after signing in and allowing protected video. Its
list of supported browsers does not include browsers on Android phones. Car Web does not try to get
around this.

### Does it work on iPhone or Apple CarPlay?
No. Car Web is an Android app.

### Does Car Web block ads or download videos?
No. It shows websites as they are and does not bypass copy protection.

### How do I open a site as on a computer?
Tap the monitor button on the bar to change one tab. To always open a site that way, add it in
**Menu > Desktop sites**.

### Why does the video look less sharp than on my phone?
Many car screens have a low resolution, and Android Auto compresses the picture it sends to the car.
Choosing a higher video quality than the screen can show makes little difference.

## Troubleshooting

**Car Web is missing from the car's app list**
1. Check that "Unknown sources" is still on in Android Auto's developer settings.
2. Check that Car Web is switched on under "Customise launcher" in the Android Auto settings.
3. Open Car Web once on the phone, force stop Android Auto and reconnect the phone.
4. To see why Android Auto rejected the app, connect the phone to a computer and run:

   ```sh
   adb logcat -d | grep -iE "CAR.VALIDATOR|app.carweb.launcher"
   ```

**A site doesn't work properly:** switch between its desktop and phone versions with the monitor
button.

**A protected video won't start:** choose **Menu > Reset site permissions**, reload the page and
choose **Allow** when asked.

**It stopped working after an update:** Android Auto decides which apps may run and when, so a future
version could block this one.

## Privacy

Car Web has no account, ads or tracking, and sends nothing to its developers. History, bookmarks and
settings stay on your phone. The websites you visit have their own privacy policies.

## Build from source

You need JDK 17 or newer and the Android SDK. Open the folder in Android Studio, or run:

```sh
./gradlew assembleDebug
```

To sign a release, put a `signing.properties` file in a `CarWebSigning` folder in your home folder
with `storeFile`, `storePassword` and `keyAlias`, then run `./gradlew assembleRelease`. Never add your
key to the project.

| Path | What it holds |
|---|---|
| `app/src/main/java/app/carweb/launcher/MainActivity.java` | Browser, tabs, menu and full-screen video |
| `app/src/main/java/app/carweb/launcher/CarKeyboard.java` | Keyboard for the car screen |
| `app/src/main/java/app/carweb/launcher/Store.java` | Saved settings and the default desktop sites |
| `app/src/main/assets/home.html` | Tile page and default tiles |
| `app/src/main/assets/desktop.html` | Desktop sites page |

## Author

Built by **Pankaj Sharma** · [theencryptedone.com](https://theencryptedone.com)

## Licence

Copyright 2026 Pankaj Sharma. Released under the [Apache License 2.0](LICENSE).
The software comes without any warranty.

You may use, change and share Car Web, including in your own projects. If you share it or a modified
version, the licence asks you to:

- include a copy of the [LICENSE](LICENSE)
- keep the copyright and credit lines in the source files
- pass on the credits in the [NOTICE](NOTICE) file
- say which files you changed

This is only a summary. The [LICENSE](LICENSE) file has the full terms.

Android and Android Auto are trademarks of Google LLC. Other names belong to their owners and are used
only to describe what the app works with.
