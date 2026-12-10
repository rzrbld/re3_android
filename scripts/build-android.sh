#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

scripts/fetch-sources.sh
gradle -p android --no-daemon :app:assembleRelease -Pre3Vulkan=true "$@"
