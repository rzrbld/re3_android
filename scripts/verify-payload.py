#!/usr/bin/env python3
"""Check that the tracked source and release APK contain only expected inputs."""
import argparse
from pathlib import Path, PurePosixPath
import re
import subprocess
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
MAIN = "android/app/src/main/"
NOTICES = {
    "sa_modern.LICENSE", "SilentPatch.LICENSE", "glad.LICENSE", "libjpeg.LICENSE",
    "libogg.LICENSE", "libpng.LICENSE", "libvorbis.LICENSE", "zlib.LICENSE",
    "SDL2.LICENSE", "OpenAL-Soft.LICENSE", "mpg123.LICENSE", "librw.LICENSE",
    "libadrenotools.LICENSE", "liblinkernsbypass.LICENSE", "fmt.LICENSE", "PFFFT.LICENSE",
}
ARTWORK = {
    "bg_main_image.png", "cover_gta3.png", "cover_vc.png", "cover_sa.png",
    "ic_launcher_artwork.png",
}
ROOT_FILES = {
    ".gitignore", ".github/workflows/android.yml", "README.md", "NOTICES.md",
    "docs/launcher.webp",
    "android/build.gradle", "android/settings.gradle", "android/gradle.properties",
    "android/app/build.gradle", "android/app/proguard-rules.pro",
    MAIN + "AndroidManifest.xml",
}
BASE_LIBRARIES = {
    "libSDL2.so", "libc++_shared.so", "libmpg123.so", "libopenal.so", "libre3.so",
    "libre3_vk.so", "libreVC.so", "libreVC_vk.so", "librw.so", "librw_vk.so",
    "libsyn123.so", "libre3sa.so",
}
DRIVER_HELPERS = {
    "libadrenotools.so", "libfile_redirect_hook.so", "libgsl_alloc_hook.so",
    "libhook_impl.so", "libmain_hook.so",
}
GAME_SUFFIXES = {
    ".asi", ".b", ".bak", ".cfg", ".dff", ".dir", ".dll", ".exe", ".gxt",
    ".ide", ".ifp", ".img", ".ipl", ".mp3", ".raw", ".scm", ".sdt", ".txd", ".wav",
}


def source_file(name):
    path = PurePosixPath(name)
    if name in ROOT_FILES:
        return True
    if name.startswith("scripts/"):
        return path.parent == PurePosixPath("scripts") and path.suffix in {".py", ".sh"}
    if name.startswith("patches/"):
        return name in {"patches/gta3.patch", "patches/vc.patch", "patches/librw.patch", "patches/sa.patch"}
    if name.startswith("android/third_party/libadrenotools/"):
        return path.name in {"LICENSE", "CMakeLists.txt"} or path.suffix in {
            ".c", ".cpp", ".h", ".in", ".s",
        }
    if name.startswith(MAIN + "java/"):
        return path.suffix == ".java"
    if name.startswith(MAIN + "cpp/"):
        return path.name == "CMakeLists.txt" or path.suffix in {".cpp", ".h", ".inc"}
    if name.startswith(MAIN + "res/"):
        return path.suffix == ".xml" or name in {
            MAIN + "res/drawable-nodpi/" + item for item in ARTWORK
        }
    return name in {MAIN + "assets/third_party/" + item for item in NOTICES}


SA_PATCH_FILES = {
    "port/linux/renderer/glue/rwmbr_custompipes.cpp",
    "port/linux/renderer/RWMBR/SDK/rq/RenderQueue.h",
    "port/linux/renderer/RWMBR/SDK/rq/RenderQueue.cpp",
    "src/Game/FrontEnd/Menus.h",
    "src/Game/FrontEnd/Menus.cpp",
    "src/Game/Core/Renderer.h",
    "src/Game/Core/Renderer.cpp",
    "port/linux/renderer/RWMBR/SDK/rq/vulkan/RQVKTexture.cpp",
    "port/linux/renderer/RWMBR/SDK/rq/vulkan/RQVKState.cpp",
    "port/linux/renderer/RWMBR/SDK/rq/vulkan/RQVKDevice.cpp",
    "port/linux/renderer/RWMBR/SDK/rq/vulkan/RQVKBuffer.cpp",
    "port/linux/renderer/RWMBR/SDK/rq/vulkan/RQVK.h",
    "port/linux/platform/window_sdl2.cpp",
    "port/linux/renderer/RWMBR/SDK/rq/es2/RQES2Texture.cpp",
    "port/linux/renderer/glue/rwmbr_os.cpp",
    "port/linux/renderer/glue/renderer_glue.h",
    "port/linux/renderer/RWMBR/SDK/driver/mbr/bawines2.cpp",
    "src/Game/Core/UserSettings.cpp",
    "src/Game/Core/UserSettings.h",
    "src/Game/FrontEnd/Frontend_PC.cpp",
    "src/Game/FrontEnd/Radar.h",
    "src/Game/FrontEnd/hud.cpp",

    "port/linux/renderer/glue/smooth_glsl.h",
    "port/linux/renderer/glue/rwmbr_gl.cpp",
    "port/linux/renderer/RWMBR/SDK/plugin/skin2/mbr/skinmbr.cpp",

    "port/linux/CMakeLists.txt", "port/linux/android.cmake",
    "port/linux/platform/android.cpp", "port/linux/platform/android_map.cpp",
    "port/linux/platform/osw_linux.cpp", "port/linux/platform/pads_sdl2.cpp",
    "port/linux/platform/win32.cpp", "src/Game/FrontEnd/Frontend.cpp", "src/Game/Text/text.cpp",
}


def patch_source(name, patch):
    if patch == "patches/sa.patch":
        return name in SA_PATCH_FILES
    path = PurePosixPath(name)
    return name in {"CMakeLists.txt", "rw.h"} or (
        name.startswith("src/") and ".." not in path.parts
        and (path.name == "CMakeLists.txt"
             or path.suffix in {".cpp", ".h", ".inc", ".glsl", ".vert", ".frag"})
    )


def check_sources():
    entries = subprocess.check_output(["git", "ls-files", "-s", "-z"], cwd=ROOT)
    rejected = []
    for entry in entries.decode().split("\0"):
        if not entry:
            continue
        metadata, name = entry.split("\t", 1)
        if metadata.split()[0] not in {"100644", "100755"} or not source_file(name):
            rejected.append(name)
        elif name.startswith("patches/"):
            patch = (ROOT / name).read_bytes()
            patch_paths = re.findall(rb"^diff --git a/(\S+) b/(\S+)$", patch, re.MULTILINE)
            if (not patch_paths or b"GIT binary patch" in patch or b"Binary files " in patch
                    or any(not patch_source(path.decode(), name) for pair in patch_paths for path in pair)):
                rejected.append(name)
    if rejected:
        raise SystemExit("Unexpected tracked source files:\n" + "\n".join(rejected))
    print("Tracked source payload passed")


def check_apk(path):
    expected_libs = {"lib/" + abi + "/" + library
                     for abi in ("arm64-v8a", "x86_64") for library in BASE_LIBRARIES}
    expected_libs |= {"lib/arm64-v8a/" + library for library in DRIVER_HELPERS}
    expected_notices = {"assets/third_party/" + name for name in NOTICES}
    with ZipFile(path) as apk:
        files = [entry for entry in apk.namelist() if not entry.endswith("/")]
        names = set(files)
        if len(files) != len(names):
            raise SystemExit("Duplicate entries in APK")
        libs = {name for name in names if name.startswith("lib/")}
        assets = {name for name in names if name.startswith("assets/")}
        # AndroidX produces these optimization profiles in non-debuggable builds.
        baseline_profiles = {"assets/dexopt/baseline.prof", "assets/dexopt/baseline.profm"}
        notices = assets - baseline_profiles
        if libs != expected_libs or notices != expected_notices:
            delta = (libs ^ expected_libs) | (notices ^ expected_notices)
            raise SystemExit("Unexpected APK libraries or assets:\n" + "\n".join(sorted(delta)))
        unexpected = {
            name for name in names
            if (name.startswith("/") or "\\" in name or ".." in PurePosixPath(name).parts
                or PurePosixPath(name).suffix.lower() in GAME_SUFFIXES
                or (name.startswith("res/") and PurePosixPath(name).suffix not in {".png", ".xml"})
                or not (name in libs or name in assets
                        or name in {"AndroidManifest.xml", "resources.arsc", "DebugProbesKt.bin"}
                        or re.fullmatch(r"classes\d*\.dex", name)
                        or name.startswith(("META-INF/", "res/", "kotlin/"))))
        }
        if unexpected:
            raise SystemExit("Unexpected APK entries:\n" + "\n".join(sorted(unexpected)))
    print("APK payload passed")


parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--apk", type=Path)
args = parser.parse_args()
if args.apk:
    check_apk(args.apk)
else:
    check_sources()
