# Notices

## Upstream projects

- The GTAmodding team's **re3** and **reVC** provide the engine base. This port uses [nosro1/re3](https://github.com/nosro1/re3) branches `sdl2` and `miami-sdl2`. The [hottabxp mirror](https://github.com/hottabxp/re3) supplied a reference history.
- Rendering uses [aap/librw](https://github.com/aap/librw) through the pinned [nosro1/librw fork](https://github.com/nosro1/librw), MIT.
- Input and platform integration use [SDL2](https://github.com/libsdl-org/SDL), zlib. Audio uses [OpenAL Soft](https://github.com/kcat/openal-soft), LGPL-2.0-or-later, and [mpg123](https://www.mpg123.de/), LGPL-2.1. OpenAL Soft includes [fmt](https://github.com/fmtlib/fmt) and [PFFFT](https://bitbucket.org/jpommier/pffft/).
- The Adreno driver loader uses [libadrenotools](https://github.com/bylaws/libadrenotools) and [liblinkernsbypass](https://github.com/bylaws/liblinkernsbypass), BSD-2-Clause.
- The launcher uses [AndroidX](https://github.com/androidx/androidx) and [Material Components for Android](https://github.com/material-components/material-components-android), Apache-2.0.
- CI installs the Android SDK with [setup-android](https://github.com/android-actions/setup-android), MIT.
- The live map is an Android feature inspired by [Menu Map](https://github.com/gennariarmando/menu-map). The launcher artwork credits GTAmodding and hottabxp. The RE app icon was supplied by the project owner.

Exact source pins and archive checksums are in [the source bootstrap script](scripts/fetch-sources.sh). Applicable native dependency license texts are included in [the app notices](android/app/src/main/assets/third_party/). Build sources are available at the pinned upstream repositories and through the patches here.

## Game data and distribution

Use your own legally obtained PC game files. The engine is fetched separately. The [upstream engine's license note](https://github.com/nosro1/re3#license) does not grant a general redistribution license. Confirm distribution rights for the engine and artwork before publishing APKs.

## Release signing

For a signed GitHub release, configure the repository secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_STORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`. Reuse the same signing key for app updates. A pushed `vMAJOR.MINOR.PATCH` tag runs the signed release build and publishes the APK and its SHA-256 checksum as the latest regular release.
