# re3 Android

An Android launcher for GTA III and Vice City. Bring your own classic PC installation of each game. Game data and drivers are supplied by the player.

## Play

1. Install the APK from [Releases](https://github.com/rzrbld/re3_android/releases) or build it below.
2. Copy your PC game folders to the device. Keep the game data together with `gta3.exe` or `gta-vc.exe`.
3. Open **re3 Launcher**, grant **All files access** so it can read the selected game folders, and open the game's gear menu.
4. Choose **Select folder** and select that game's folder. When the card says **Ready**, press **Play**.

Each game creates `userfiles` inside the folder selected in the launcher. GTA III uses `userfiles/GTA3sf1.b` and Vice City uses `userfiles/GTAVCsf1.b` for slot 1. To move your progress, copy the whole game folder, including `userfiles`, then select the copied folder. Two installations have separate saves. If a slot is missing, check the selected path before saving again.

## Options

- **Display and performance** lets you choose the screen, render scale, frame limit, and FPS counter per game. Gameplay graphics settings are in each game's menu.
- **OpenGL ES** is the default renderer. **Vulkan (Alpha)** is available on compatible devices.
- **Vulkan driver** on supported ARM64 Adreno devices accepts a local ZIP or an unpacked Android driver folder. Choose **Import driver**, then select the driver for that game. The system driver is available for recovery.
- **Controllers** lets you choose a controller, remap buttons and axes, and tune each stick's dead zone separately.
- **Live map on second screen** works in both games. It follows the player and shows active radar markers. Drag to pan, pinch to zoom, and tap to place or move a waypoint. **Clear waypoint** removes it from the map and in-game radar. This feature was inspired by [Menu Map by gennariarmando](https://github.com/gennariarmando/menu-map).

## Tested devices

| Device | Verified |
| --- | --- |
| Retroid Pocket Duo Lite, Android 15, Adreno 610 | Both games on OpenGL ES and Vulkan (Alpha). Live map, touch waypoints, and local driver import and recovery. |
| Retroid Pocket Duo, Android 16 | Both games reached their main menus on OpenGL ES. |

## Build locally

Use Linux x86-64, JDK 17, Gradle 8.7, Python 3, Git, and the Android SDK command-line tools. Set `ANDROID_HOME` to your SDK directory and install the pinned SDK packages.

```sh
sdkmanager "platforms;android-34" "build-tools;34.0.0" "ndk;26.3.11579264" "cmake;3.22.1"
git clone https://github.com/rzrbld/re3_android.git
cd re3_android
./scripts/build-android.sh
adb install -r android/app/build/outputs/apk/release/app-release.apk
```

The build script fetches the pinned build sources. For a local test build it uses your Android debug key. For release signing and source credits, see [Notices](NOTICES.md).
