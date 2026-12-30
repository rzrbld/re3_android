# re3 Android

An Android launcher for GTA III, Vice City and San Andreas (experimental). Bring your own classic PC installation of each game. Game data and drivers are supplied by the player.

![re3 Launcher on a Retroid Pocket Duo with GTA III, Vice City and San Andreas ready to play](docs/launcher.webp)

## Play

1. Install the APK from [Releases](https://github.com/rzrbld/re3_android/releases) or build it below.
2. Copy your PC game folders to the device. For GTA III and Vice City, keep `gta3.exe` or `gta-vc.exe` alongside the game data. For San Andreas, copy the original PC 1.0 folders `anim`, `audio`, `data`, `models`, `movies` and `text`, plus `stream.ini`, into a writable folder such as `GTASA`. Include the scripts under `data/script`. SA does not require the PC executable.
3. Open **re3 Launcher**, grant **All files access** so it can read the selected game folders, and open the game's gear menu.
4. Choose **Select folder** and select that game's folder. When the card says **Ready**, press **Play**.

Each game creates `userfiles` inside the folder selected in the launcher. The first slot is `GTA3sf1.b`, `GTAVCsf1.b` or `GTASAsf1.b`, respectively. For example, San Andreas saves to `GTASA/userfiles/GTASAsf1.b`. To move your progress, copy the whole game folder, including `userfiles`, then select the copied folder. Two installations have separate saves. If a slot is missing, check the selected path before saving again.

## San Andreas

- Use **re3:SA** to launch the [sa_modern](https://github.com/Almamu/sa_modern) port. Video intros and custom music are unavailable in this build. In-engine cutscenes work.
- For Vulkan, open **re3:SA Settings → Renderer → Vulkan (Alpha)**. The selected driver must support Vulkan 1.3, dynamic rendering and push descriptors. On compatible Adreno devices, you can import a driver for SA in the same menu. Choose **System driver** or **GLES** if startup fails.
- Choose **Display → Screen** in the game to change resolution and frame limit.
- On Retroid Pocket Duo, try **Display → Graphics → 60 FPS preset → Yes** in San Andreas. It sets a 60 FPS cap, 1280×720 if available, Low visual effects, Mobile gradients and draw distance 1.2. It turns off extended draw distance, anti-aliasing, vertical sync and frame pacing. Distant objects may appear later. You can adjust each setting afterward. To keep your current resolution and effects, try turning off **Extended draw distance** by itself.
- In **Display → Graphics → Smooth Gradients**, choose **Mobile** on the Retroid Pocket Duo. It uses 10-bit colour and dithering. **Full** uses higher precision on supported GPUs and can help if you see transparency artifacts. **Off** uses 8-bit colour and can show banding. New Android profiles default to Mobile. Existing profiles keep their previous setting, with On now called Full.
- New Android SA profiles use **Display → HUD → HUD Aspect → Widescreen** and **HUD Scale → 80%**. The radar and player stats sit near the screen edges. Weapon icons keep their proportions and subtitle size stays independent. Existing profiles keep their settings. Choose those values to enable the new layout, or **4:3** and **100%** for the classic layout.
- **Joypad** is the Android default. If the right stick does not turn the on-foot camera, select **Controller → Controller Setup → Configuration → Joypad**.
- SA keeps settings and cache in private app storage. The separate SA Test app has its own private storage. Transfer any private test saves into `GTASA/userfiles` before uninstalling that app. Keep a backup and avoid overwriting existing slots.

## Options

- **Display and performance** lets you choose the screen for each game. GTA III and Vice City also offer render scale, frame limit and an FPS counter in the launcher. Gameplay graphics settings are in each game's menu.
- **OpenGL ES** is the default renderer. **Vulkan (Alpha)** is available for all three games on compatible devices.
- **Vulkan driver** on supported ARM64 Adreno devices accepts a local ZIP or an unpacked Android driver folder. Choose **Import driver**, then select the driver for that game. Only import drivers you trust. The app runs them as native code. The system driver is available for recovery.
- **Controllers** lets you choose a controller, remap buttons and axes, and tune each stick's dead zone separately.
- **Live map on second screen** is available for all three games. It follows the player and shows active radar markers. Drag to pan, pinch to zoom, and tap to place or move a waypoint. **Clear waypoint** removes it from the map and in-game radar. This feature was inspired by [Menu Map by gennariarmando](https://github.com/gennariarmando/menu-map).

## Tested devices

| Device | Verified |
| --- | --- |
| Retroid Pocket Duo Lite, Android 15, Adreno 610 | GTA III and Vice City on OpenGL ES and Vulkan (Alpha). Live map, touch waypoints, and local driver import and recovery. |
| Retroid Pocket Duo, Android 16 | All three games on Vulkan with the system driver. SA gameplay on imported Turnip, GLES gameplay and second-screen map support. |

## Engine sources

The GTAmodding team created **re3** and **reVC**. Our Android ports build on the SDL2 branches of [nosro1/re3](https://github.com/nosro1/re3). We also used the [hottabxp/re3 mirror](https://github.com/hottabxp/re3) as a reference for the original engine history.

| Game | Engine | Upstream source |
| --- | --- | --- |
| GTA III | re3 | [nosro1/re3 · `sdl2`](https://github.com/nosro1/re3/tree/sdl2) |
| Vice City | reVC | [nosro1/re3 · `miami-sdl2`](https://github.com/nosro1/re3/tree/miami-sdl2) |
| San Andreas | re3:SA | [Almamu/sa_modern](https://github.com/Almamu/sa_modern) |

The [build script](scripts/fetch-sources.sh) fetches specific commits and applies the [Android patches](patches/).

## Build locally

Use Linux x86-64, JDK 17, Gradle 8.7, Python 3, Git, and the Android SDK command-line tools. Set `ANDROID_HOME` to your SDK directory and install the pinned SDK packages.

```sh
sdkmanager "platforms;android-34" "build-tools;34.0.0" "ndk;26.3.11579264" "cmake;3.22.1"
git clone https://github.com/rzrbld/re3_android.git
cd re3_android
./scripts/build-android.sh
adb install -r android/app/build/outputs/apk/release/app-release.apk
```

If a previous build has a different recipe, move the generated `work/` aside and rerun the script. Local test builds use your Android debug key. For release signing and source credits, see [Notices](NOTICES.md).
