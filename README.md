# Dynamic Island for Android

A small island around the front camera. It shows music, alerts and charging. Tap it and it opens into a card with your recent apps, your chosen apps or quick tools.

| | |
|---|---|
| Package name | `com.dynamicisland`, or `com.dynamicisland.lite` for Lite |
| Version | 1.2.1 (version code 4) |
| Android | 13 (API 33) or newer |
| Language | Java 17, no app libraries |
| Installer size | About 100 KB |
| Internet access | None |

## Two editions

The same code builds two apps. They can be installed side by side.

| | Full | Lite |
|---|---|---|
| File | `DynamicIsland.apk` | `DynamicIslandLite.apk` |
| Recent apps, my apps, charging, themes | Yes | Yes |
| Tools | All | Torch, volume and camera |
| Music and alerts | Yes | No |
| Liquid Glass theme | Yes | No |
| Position | Around the camera | Just under the status bar |
| How it draws over other apps | Accessibility | Display over other apps |

Google Play Protect blocks the full edition on some phones, because it uses Accessibility and Notification access. Lite asks for neither, so it is the one to send to other people. Play Protect may still warn about it, because it does not come from the Play Store.

## Contents

1. [Install](#1-install)
2. [Using the app](#2-using-the-app)
3. [Folder setup](#3-folder-setup)
4. [What is inside the APK](#4-what-is-inside-the-apk)
5. [How the source becomes an APK](#5-how-the-source-becomes-an-apk)
6. [What Android does when you install and start it](#6-what-android-does-when-you-install-and-start-it)
7. [How the code works](#7-how-the-code-works)
8. [Saved settings](#8-saved-settings)
9. [Battery use](#9-battery-use)
10. [Permissions and privacy](#10-permissions-and-privacy)
11. [Build it yourself](#11-build-it-yourself)
12. [Change or extend it](#12-change-or-extend-it)
13. [Problems and fixes](#13-problems-and-fixes)
14. [Known limits](#14-known-limits)

---

## 1. Install

1. Copy `DynamicIsland.apk` or `DynamicIslandLite.apk` to the phone and open it.
2. Android asks to allow installing from the app you opened it with. Allow it.
3. Android may warn that the app is unknown, because it does not come from the Play Store. If it says "App not installed", see [Problems and fixes](#13-problems-and-fixes).
4. Open **Dynamic Island** and allow what you want under **Permissions**.

| Permission in the app | Android's name | Used for | Needed? |
|---|---|---|---|
| Show the island | Accessibility. In Lite: Display over other apps | Drawing the island over other apps. In full also quick tools and the Liquid Glass picture | Yes |
| Music and notifications (full only) | Notification access | Music controls and alerts | Optional |
| Recent apps | Usage access | The recent apps row | Optional |

If a switch is greyed out, open App info → ⋮ → **Allow restricted settings**, then try again. Android does this for apps installed from a file.

## 2. Using the app

| Do this | Result |
|---|---|
| Tap the island | Opens the card |
| Hold the island | Opens the settings screen |
| Tap outside the card | Closes it |
| Wait 6 seconds | The card closes by itself |
| Tap an alert | Opens the app that sent it |
| Plug in the charger | Shows the charging card, then a moving pill until you unplug |
| Turn the phone sideways | Hides the island |
| Switch off **Island on** | Removes the island |

---

## 3. Folder setup

```
dynamic-island/
├── README.md                     This file
├── DynamicIsland.apk             Ready-to-install full edition (not stored in Git)
├── DynamicIslandLite.apk         Ready-to-install Lite edition (not stored in Git)
├── settings.gradle               Project name, its modules, where build tools are downloaded from
├── build.gradle                  Version of the Android build plugin
├── gradle.properties             Build speed settings
├── gradlew, gradlew.bat          Start the build (Mac/Linux, Windows)
├── gradle/wrapper/               Downloads the right Gradle version by itself
├── .gitignore                    Files that Git leaves out
│
└── app/                          The app, the project's only module
    ├── build.gradle              Package name, version, editions, signing
    └── src/
        ├── main/                 Shared by both editions
        │   ├── AndroidManifest.xml
        │   ├── java/com/dynamicisland/     The code
        │   └── res/                        Layouts, icons, colours, texts
        ├── full/                 Only in the full edition
        ├── lite/                 Only in the Lite edition
        └── test/                 Tests that run on the computer, never in the APK
```

These folders are created by the build. They can be deleted at any time and are not in Git:

| Folder | Contents |
|---|---|
| `.gradle/` | Gradle's own cache |
| `build/` | Project-wide build reports |
| `app/build/` | Compiled code, test reports and the finished APK |

### The code: `app/src/main/java/com/dynamicisland/`

The folder path matches the package name, which Java requires.

| File | What it does |
|---|---|
| `IslandService.java` | The island itself: its window, opening and closing, the app row, tools, alerts and charging |
| `MainActivity.java` | The settings screen |
| `MediaAndAlerts.java` | Finds the playing music and decides which notifications are worth showing |
| `Slab.java` | A rounded shape painted by a shader. Every theme and charging animation is built on it |
| `Texture.java` | The themes, apart from Liquid Glass |
| `LiquidGlass.java` | The glass theme, which bends a picture of the screen behind it |
| `Charge.java` | The charging animations |
| `Halo.java` | The light around charging and chrome cards |
| `LinesView.java` | The moving music lines |
| `ShareApk.java` | Gives the installer file to the share sheet |

### The editions: `app/src/full/` and `app/src/lite/`

Gradle adds one of these folders to `main` for each app it builds.

| File | Full | Lite |
|---|---|---|
| `java/.../Host.java` | The service base: an accessibility service | The service base: a foreground service |
| `java/.../Restart.java` | None | Starts the island after a reboot or an app update |
| `AndroidManifest.xml` | Declares the accessibility and notification services | Declares the foreground service and its permissions |
| `res/` | `xml/island_service.xml` tells Android what the accessibility service may do | The app's name and help text |

`IslandService` extends `Host`, so the shared code does not need to know how each edition stays alive. Where a feature is missing in Lite, the code checks `Host.LITE`.

### The resources: `app/src/main/res/`

| Folder | Contents |
|---|---|
| `layout/` | `island.xml` is the pill and card, `main.xml` the settings screen, `theme.xml` one preview tile |
| `drawable/` | Icons (`ic_*.xml`) and shapes: card, buttons, selection ring |
| `color/` | Text colours that change when a button is selected |
| `values/` | Texts, light-mode colours and styles |
| `values-night/` | Dark-mode colours. Android picks this folder by itself in dark mode |

All icons are vector drawings, so there are no image files and they stay sharp on every screen.

---

## 4. What is inside the APK

An APK is a ZIP file with a fixed structure. Rename a copy to `.zip` and you can open it.

```
DynamicIsland.apk
├── AndroidManifest.xml     What the app is and which parts it has
├── classes.dex             All Java code, compiled for Android (the largest part, about 70 KB)
├── resources.arsc          Table of texts, colours and styles, and where each resource file is
├── res/                    Layouts, icons and shapes
├── META-INF/               Build information
└── (signature)             Proves who built the file. Stored between the ZIP's parts, so it is not listed as a file
```

| In the project | In the APK |
|---|---|
| `src/main/AndroidManifest.xml` and the edition's own | `AndroidManifest.xml`, merged and in a compact binary form |
| `java/**/*.java` of `main` and the edition | `classes.dex` |
| `res/values`, `res/values-night` | `resources.arsc` |
| `res/layout`, `res/drawable`, `res/xml` | `res/`, in binary form with short names such as `res/4A.xml` |
| Shaders (text inside the Java files) | `classes.dex`. The phone compiles them when they are first used |
| `src/test` | Not included |

### The manifest

Android reads the manifest before it runs any code. This app declares:

| Entry | Type | Who may start it |
|---|---|---|
| `MainActivity` | Screen with a launcher icon | Anyone, usually the home screen |
| `IslandService` | Accessibility service. In Lite: foreground service | Only Android. In Lite: only the app itself |
| `MediaAndAlerts` (full only) | Notification listener | Only Android |
| `Restart` (Lite only) | Receiver for reboots and updates | Only Android |
| `ShareApk` | File provider | Only an app the user picked in the share sheet |

It also declares:

- `PACKAGE_USAGE_STATS`, which makes the app appear in the Usage access list.
- A `<queries>` entry, which lets it see the names and icons of apps with a launcher icon.

---

## 5. How the source becomes an APK

```
 .java files ──► Java compiler ──► .class ──► R8 (shrinks) ──► classes.dex ──┐
                                                                             ├─► ZIP ──► sign ──► APK
 res/ + manifest ──► AAPT2 (compiles) ──► resource shrinker ──► resources ───┘
```

1. **Gradle** reads `settings.gradle` and `app/build.gradle` to learn what to build.
2. **AAPT2** turns the XML files into Android's binary form and gives each resource a number. Code uses these as `R.id.island`, `R.string.share` and so on.
3. The **Java compiler** turns the code into `.class` files.
4. **R8** removes unused code, shortens names and writes `classes.dex`, the format Android runs.
5. The **resource shrinker** removes resources that nothing uses.
6. Everything is packed into one ZIP and **signed**.

### Signing

Android only installs signed apps, and only accepts an update signed with the same key as the installed version.

This project signs with the debug key that the Android tools create on each computer (`.android/debug.keystore` in your user folder). This means:

- Sharing the file directly works.
- **Keep a copy of that key file.** If it is lost, new versions cannot update installed ones. People would have to uninstall first and set the app up again.
- An APK built on another computer has a different key, so it cannot update this one either.
- A Play Store release needs its own private key.

---

## 6. What Android does when you install and start it

1. **Check.** Android verifies the signature and that the phone runs Android 13 or newer.
2. **Install.** The APK is copied to a protected folder. The app gets its own user ID and private storage, so other apps cannot read its settings.
3. **Settings screen.** Tapping the icon starts `MainActivity`. No island shows yet.
4. **Permission.** When you allow **Show the island**, Android starts `IslandService` and stays connected to it.
5. **Island.** `connected()` runs and adds the island's window.
6. **Music and alerts.** If you allowed them, Android also connects `MediaAndAlerts`.

From then on Android keeps the service alive. Swiping the app from recents closes only the settings screen. After a reboot, Android starts the service again.

Force stop in App info is different: Android then turns the accessibility permission off, and it has to be allowed again.

Lite differs in one way: the app starts `IslandService` itself and Android restarts it if it is ended. Android requires a notification for such a service. Lite does not ask to show notifications, so it stays out of the notification shade.

---

## 7. How the code works

### Overview

```
      ┌──────────────┐  saves a choice   ┌───────────────────────────────┐
      │ MainActivity ├──────────────────►│         IslandService         │
      └──────────────┘                   │                               │
      ┌────────────────┐  music, alerts  │  settle()      closed pill    │
      │ MediaAndAlerts ├────────────────►│  openIsland()  apps and music │
      └────────────────┘                 │  onAlert()     notification   │
      Charger in or out ────────────────►│  onCharging()  charging card  │
                                         └───────────────┬───────────────┘
                                                         │ paints with
                             ┌───────────────────────────┼──────────────┐
                             ▼                           ▼              ▼
                   Texture, LiquidGlass               Charge           Halo
                             └──────── use Slab ─────────┘
```

All parts run in one process. `IslandService` and `MediaAndAlerts` each keep a static `instance`, so they can call each other directly. It is `null` while that service is not connected.

### The window

`addWindow()` creates the island:

1. It asks Android where the camera hole is and sets the pill's height and position to match.
2. It loads `island.xml` and applies the chosen theme.
3. It adds a window of type `TYPE_ACCESSIBILITY_OVERLAY`, which sits above all apps. Lite uses `TYPE_APPLICATION_OVERLAY`. The status bar takes the touches on its own strip there, so Lite places the island under it.

The window is wider than the island. Resizing a window makes its content jump for a moment, so the width stays fixed and only the view inside changes. `setWindow()` marks only the island's own area as touchable, and taps beside it reach the app underneath.

If the phone is sideways, no window is added. When the phone is turned or the text size changes, `rebuild()` creates the window again.

### The views in `island.xml`

```
root                      Whole window. Its background is the glow (Halo)
└── island                The visible shape. Its background is the theme
    ├── charge            Charging animation, covers the theme while it shows
    ├── pill              Row beside the camera: cover, bolt or percentage, bars
    └── card              Hidden while closed
        ├── info          Picture, title, text and music buttons
        ├── charge_info   "Charging" and the percentage
        ├── lines         Music lines
        ├── recents       App or tool row
        └── recent_name   Name of the app in the middle
```

### Opening and closing

| Method | What it does |
|---|---|
| `settle()` | Returns to the closed pill. Every card ends here |
| `openCard()` | Shows the card, measures its height and starts the closing timer |
| `resize()` | Animates the size in 260 ms |
| `settleIn()` | Restarts the closing timer |

How long each card stays:

| Card | Time |
|---|---|
| Opened by tapping | 6 seconds after the last scroll or button press |
| Notification | 4 seconds |
| Charging | 5 seconds, then the moving pill |

### The app row

`loadRow()` fills the row with one of three things:

- **Recent apps:** apps used in the last 24 hours, newest first, up to 12. Android's usage statistics provide the list.
- **My apps:** the apps picked in settings.
- **Tools:** quick settings, screenshot, torch, lock screen, volume, camera and power menu. Lite has torch, volume and camera.

App names and icons load on a separate thread, so opening stays smooth. If the card is opened again before that thread finishes, the older results are ignored.

`shapeCarousel()` runs on every scroll. It makes the app in the middle large and turns and fades the others. `snapCarousel()` then glides to the nearest app.

### Music

`MediaAndAlerts` watches Android's media sessions, which music and video apps publish. It works with any player that does this, without special support for each app.

It only reacts when music starts, stops or the track changes. Players also report every position change, and those are ignored. The buttons send previous, pause, play and next back to the player.

### Alerts

A new notification is shown only if all of these are true:

- It has normal or higher importance, and Do Not Disturb allows it.
- It is not ongoing, such as a download, and not a group summary.
- It is not a call, an alarm or a media notification. Android's own banner has the buttons for those.
- The screen is on and unlocked, and the user is not already using the card.

The rule is in `worthShowing()` and is covered by the tests in `WorthShowingTest.java`.

### Themes and shaders

A shader is a small program that the graphics chip runs for every pixel. These are written in AGSL, Android's shader language, as text inside the Java files.

`Slab` gives every shader the same inputs:

| Input | Meaning |
|---|---|
| `size` | Width and height in pixels |
| `radius` | Corner radius |
| `dp` | Pixels per dp, so it looks the same on every screen |
| `time` | Seconds since the movement started, 0 while still |

It also provides shared helpers for the distance to the edge, light on the rim, and noise.

`setMoving(true)` lets `time` run, and each frame asks for the next. `setMoving(false)` sets `time` back to 0, and nothing is drawn until something changes. `setPill(true)` lowers the speed to 20 frames a second for the closed island.

| Number | Theme | Look |
|---|---|---|
| 0 | Midnight | Near-black with a band of soft light passing over it |
| 1 | Liquid Glass | Bends the screen behind it and ripples slowly. Full edition only |
| 2 | Aurora | Green and violet northern lights over a night sky |
| 3 | Ocean | Sunlight moving on the sea floor |
| 4 | Pulsar | A spinning dead star with two beams, inside the gas of its explosion |
| 5 | Prism | Dark silk with neon folds |
| 6 to 9 | Silver, Gold, Black, Rose Chrome | Liquid metal with a glow |
| 10 | Lava | Warm blobs that melt into each other |
| 11 | Galaxy | A black hole that bends the stars behind it |
| 12 | Pixel | Waves drawn with small squares |

Galaxy follows each ray of light in small steps and bends it by the black hole's gravity. That is why the far side of the glowing disk appears above the hole. Galaxy and Pulsar take the most drawing, so they run at 30 frames a second when open.

### Liquid Glass

1. On tap, `pictureThenOpen()` takes one screenshot before the card covers the screen.
2. The picture is shrunk to 1/16 of its width and height. This makes the soft, frosted look.
3. The brightness behind the card decides between dark glass with white text and light glass with dark text.
4. The shader bends the picture near the edges, and red and blue slightly differently from green. That gives the coloured fringe of real glass.
5. The picture is dropped when the card closes.

If the screenshot takes longer than 400 ms, the card opens without it, so a tap never feels slow.

### Charging

```
Plugged in ──► onCharging() ──► card for 5 s ──► settle() ──► showLive(): moving pill
                                                                  │  updates the level each minute
Unplugged ──────────────────────────────────────► settle() ◄──────┘
```

| Number | Style | Card | Pill |
|---|---|---|---|
| 0 | Battery | Battery that fills | Fills from the left with sliding light |
| 1 | Dots | Dots light up by column | Waving dots |
| 2 | Bars | Bars stand up in turn | Moving bars |
| 3 | Ring | Ring closes around a bolt | Light runs around the edge |
| 4 | Orb | Glass ball with moving colours | Flowing colours |
| 5 | Small | None | Bolt and percentage for 4 seconds, no movement |

### Settings screen

`MainActivity` shows the same shaders as live previews, and all of them move. A change is saved at once and applied to the running island. Tapping a charging style also plays it, so no charger is needed to see it.

### Sharing the app

Android keeps an installed app's APK on the phone. `ShareApk` opens that file for the app you pick in the share sheet. It can only read this one file, and other apps have no access unless you share it with them.

---

## 8. Saved settings

Settings are in the app's private storage, in a preferences file named `island`:

| Key | Value | Default |
|---|---|---|
| `on` | Island on or off | on |
| `texture` | Theme number | 1, Liquid Glass. In Lite: 2, Aurora |
| `charge` | Charging style number | 0, Battery |
| `row` | 0 recent apps, 1 my apps, 2 tools | 0 |
| `apps` | Package names of chosen apps, separated by commas | empty |

Uninstalling the app deletes them. Android backup is turned off for this app.

## 9. Battery use

- The app waits for events from Android. It holds no wake lock and does not check anything on a timer while on battery.
- The closed island moves at 20 frames a second while the screen is on. This costs some battery. In battery saver it becomes a still picture, and with the screen off nothing is drawn.
- The service asks for no accessibility events, so using other apps does not wake it.
- Silent and ongoing notifications are filtered by Android before they reach the app.
- The charging pill draws about 30 frames a second, only on the charger and with the screen on.
- **Island off** removes the window and disconnects the notification listener.

## 10. Permissions and privacy

- **No internet permission.** Android blocks all network access, so the app cannot send anything itself.
- **Accessibility (full only):** it cannot read text or buttons on the screen, because `canRetrieveWindowContent` is off. It can take screenshots, and does so only when the island is opened with Liquid Glass. The picture stays in memory and is never saved.
- **Notifications (full only):** the title and text are shown and not stored. Nothing is shown on the lock screen.
- **Usage access:** read only when the recent apps row opens.

---

## 11. Build it yourself

You need:

- JDK 17 or newer
- The Android SDK with platform 36. Android Studio installs both.

Open the folder in Android Studio, or use a terminal:

| Task | Windows | Mac or Linux |
|---|---|---|
| Run the tests | `gradlew.bat testFullDebugUnitTest` | `sh gradlew testFullDebugUnitTest` |
| Check for problems | `gradlew.bat lintFullRelease lintLiteRelease` | `sh gradlew lintFullRelease lintLiteRelease` |
| Build both APKs | `gradlew.bat assembleRelease` | `sh gradlew assembleRelease` |

The first build downloads Gradle and the build tools, so it needs internet.

The APKs are written to:

- `app/build/outputs/apk/full/release/app-full-release.apk`
- `app/build/outputs/apk/lite/release/app-lite-release.apk`

With USB debugging on, install it with:

```
adb install -r app/build/outputs/apk/full/release/app-full-release.apk
```

If the build cannot find the SDK, create `local.properties` in the main folder with one line:

```
sdk.dir=/path/to/Android/Sdk
```

### New version

Raise `versionCode` and `versionName` in `app/build.gradle` before you share a new APK. Android refuses to replace a higher version code with a lower one.

## 12. Change or extend it

### Add a theme

1. Write the shader in `Texture.java`.
2. Add a `case` with the next number in `create()`, and raise `COUNT` by one.
3. Add the name at the end of `themes` in `res/values/strings.xml`. The order must match the numbers.
4. For a glow around the card, add a colour in `glow()`.

A minimal shader:

```
half4 main(float2 p) {                       // p is the pixel's position
    float3 color = float3(0.1, 0.1, 0.2);
    color += 0.1 * sin(time + p.x / size.x * 6.0);
    return half4(half3(color), 1.0);
}
```

Keep it dark behind the content, because the text is white.

### Add a charging style

In `Charge.java`, add the card version in `create()`, the pill version in `live()` and a colour in `GLOW`. Add the name to `charges` in `strings.xml`. `SMALL` must stay last, so raise its number too.

### Other changes

| To change | Look in |
|---|---|
| How long cards stay open | `ALERT_MS`, `CHARGE_MS`, `OPEN_MS` in `IslandService.java` |
| Card width | `cardWidth()` in `IslandService.java` |
| App icon size | `APP_DP` in `IslandService.java`, and the height of `recents` in `island.xml` |
| Number of recent apps | `MAX_RECENTS` in `IslandService.java` |
| Which alerts are shown | `worthShowing()` in `MediaAndAlerts.java` |
| Texts | `res/values/strings.xml` |
| Settings screen colours | `colors.xml` in `res/values/` and `res/values-night/` |

## 13. Problems and fixes

| Problem | Fix |
|---|---|
| Permission switch is greyed out | App info → ⋮ → Allow restricted settings |
| "App not installed" on Android 13 or newer | Often Google Play Protect. In some countries, including India, it blocks apps opened from a chat, browser or file manager if they use Accessibility or Notification access. Use the Lite edition, or install from a computer over USB: `adb install -r DynamicIsland.apk` |
| "App not installed" when updating | The installed copy was signed with a different key. Uninstall it first |
| "Problem parsing the package" | The phone needs Android 13 or newer |
| Island does not show | Check **Island on** and **Show the island**, and hold the phone upright |
| Island is gone after a force stop | Allow **Show the island** again |
| Tapping the island opens settings | There is nothing to show yet. Allow **Recent apps**, or pick some under **My apps** |
| Music does not show | Lite has no music. In full, allow **Music and notifications**. The player must publish media controls |
| Recent apps do not show | Allow **Recent apps** |
| No charging animation | The screen must be on, and the style must not be **Small** |
| Themes do not move | Battery saver stops the closed island. Animations may be turned off in Android's accessibility settings. The app follows that setting |
| Mail app refuses the APK | Some mail services block APK files. Use Quick Share or a file link |

## 14. Known limits

- The island assumes a camera hole in the centre of the screen.
- Battery percentage on the pill updates once a minute.
- It has been tested on Android 17. The code supports Android 13 to 16, but it has not been tried on them.
