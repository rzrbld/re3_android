#!/usr/bin/env bash
# Fetch the pinned build sources into the ignored work directory.
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD

# Reuse a tree produced from the same source recipe. Never modify a local tree.
recipe=$(sha256sum scripts/fetch-sources.sh patches/*.patch | sha256sum | cut -d ' ' -f1)
if [[ -f work/.source-recipe && $(cat work/.source-recipe) == "$recipe" ]]; then
    exit 0
fi
if [[ -e work ]]; then
    printf '%s\n' 'Move the existing work directory aside before fetching a clean source tree.' >&2
    exit 1
fi

stage=$(mktemp -d "$root/.sources.XXXXXX")
trap 'rm -rf -- "$stage"' EXIT

fetch_git() {
    local url=$1 revision=$2 destination=$3
    shift 3
    local checkout
    checkout=$(mktemp -d "$stage/git.XXXXXX")
    git -C "$checkout" init --quiet --bare
    git -C "$checkout" fetch --quiet --depth=1 --no-tags "$url" "$revision"
    [[ $(git -C "$checkout" rev-parse FETCH_HEAD) == "$revision" ]]
    mkdir -p "$destination"
    git -C "$checkout" archive FETCH_HEAD "$@" |
        tar -x -C "$destination" --exclude='src/skel/win/*.ico' --exclude='src/Game/win/*.ico'
}

fetch_tar() {
    local url=$1 digest=$2 destination=$3
    local archive
    archive=$(mktemp "$stage/archive.XXXXXX")
    curl --fail --location --silent --show-error --retry 3 "$url" -o "$archive"
    printf '%s  %s\n' "$digest" "$archive" | sha256sum --check --status
    mkdir -p "$destination"
    tar -xf "$archive" --strip-components=1 -C "$destination"
}

sources=$stage/work
engine=https://github.com/nosro1/re3.git
fetch_git "$engine" ead2747eadbbdbf0e134eea6679364153dd6c4b8 "$sources/gta3" src
fetch_git "$engine" b9f0b23466ab4db76615cc2c761df9013a838184 "$sources/vc" src
fetch_git https://github.com/nosro1/librw.git 81c9426cdde73717b04ae4dfc0f6c255f74a3a8a \
    "$sources/gta3/vendor/librw" CMakeLists.txt LICENSE args.h rw.h cmake src tools

# Android uses SA's own RenderWare and bundled codecs. Vulkan uses the pinned precompiled shader table.
fetch_git https://github.com/Almamu/sa_modern.git 31319d32a8189b4870c819669834ed42b75c428a \
    "$sources/sa" LICENSE src port/linux port/windows/renderer/vk_spirv_table.cpp tools/libsource.py thirdparty

apply_patch() {
    local source=$1 patch=$2
    # Prevent Git from treating the fetched tree as a subdirectory of this repository.
    GIT_CEILING_DIRECTORIES="$stage" git -C "$source" apply --whitespace=nowarn "$patch"
}

apply_patch "$sources/gta3" "$root/patches/gta3.patch"
apply_patch "$sources/vc" "$root/patches/vc.patch"
apply_patch "$sources/gta3/vendor/librw" "$root/patches/librw.patch"
apply_patch "$sources/sa" "$root/patches/sa.patch"
# Android builds GTA III and Vice City against the same librw headers and library.
mkdir -p "$sources/vc/vendor"
ln -s ../../gta3/vendor/librw "$sources/vc/vendor/librw"

fetch_tar https://github.com/libsdl-org/SDL/releases/download/release-2.32.10/SDL2-2.32.10.tar.gz \
    5f5993c530f084535c65a6879e9b26ad441169b3e25d789d83287040a9ca5165 "$sources/deps/src/sdl2"
fetch_git https://github.com/kcat/openal-soft.git b621b5fce739525418f36e0474a46f9e1cab5e64 \
    "$sources/deps/src/openal-soft"
fetch_tar https://www.mpg123.de/download/mpg123-1.32.7.tar.bz2 \
    3c8919243707951cac0e3c39bbf28653bcaffc43c98ff16801a27350db8f0f21 "$sources/deps/src/mpg123"

printf '%s\n' "$recipe" > "$sources/.source-recipe"
mv -T "$sources" "$root/work"
