#!/bin/sh
set -e
DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
GRADLE_HOME_WRAPPER="$HOME/.gradle/wrapper/dists/gradle-8.7-bin"
mkdir -p "$GRADLE_HOME_WRAPPER"
ZIP_PATH="$GRADLE_HOME_WRAPPER/gradle-8.7-bin.zip"
if [ ! -f "$ZIP_PATH" ]; then
  curl -fsSL "https://services.gradle.org/distributions/gradle-8.7-bin.zip" -o "$ZIP_PATH"
fi
UNPACK_DIR="$GRADLE_HOME_WRAPPER/unpacked"
if [ ! -d "$UNPACK_DIR/gradle-8.7" ]; then
  mkdir -p "$UNPACK_DIR"
  unzip -qo "$ZIP_PATH" -d "$UNPACK_DIR"
fi
exec "$UNPACK_DIR/gradle-8.7/bin/gradle" "$@"
