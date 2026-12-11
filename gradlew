#!/bin/sh
#
# Gradle wrapper bootstrap for SMFTA Apps Build.
# Uses the standard Gradle distribution when the official wrapper JAR is present,
# and otherwise falls back to a downloader that fetches the same Gradle version.

set -eu

APP_HOME=$(cd "$(dirname "$0")" && pwd)
GRADLE_VERSION=8.9
DIST_URL="https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"
WRAPPER_JAR="${APP_HOME}/gradle/wrapper/gradle-wrapper.jar"

if [ -f "$WRAPPER_JAR" ] && command -v java >/dev/null 2>&1; then
  CLASSPATH="$WRAPPER_JAR"
  exec java -Xmx64m -Xms64m -Dorg.gradle.appname=gradlew -classpath "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
fi

if command -v gradle >/dev/null 2>&1 && gradle --version 2>/dev/null | grep -q "Gradle ${GRADLE_VERSION}"; then
  exec gradle "$@"
fi

GRADLE_HOME_DIR="${GRADLE_USER_HOME:-${HOME}/.gradle}/wrapper/dists/gradle-${GRADLE_VERSION}"
GRADLE_BIN="${GRADLE_HOME_DIR}/gradle-${GRADLE_VERSION}/bin/gradle"
if [ ! -x "$GRADLE_BIN" ]; then
  mkdir -p "$(dirname "$GRADLE_HOME_DIR")"
  TMP_DIR="$(mktemp -d)"
  trap 'rm -rf "$TMP_DIR"' EXIT INT TERM
  ARCHIVE="$TMP_DIR/gradle-${GRADLE_VERSION}-bin.zip"
  if command -v curl >/dev/null 2>&1; then
    curl -fL --retry 3 --connect-timeout 20 "$DIST_URL" -o "$ARCHIVE"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "$ARCHIVE" "$DIST_URL"
  else
    echo "curl or wget is required to download Gradle." >&2
    exit 1
  fi
  if command -v unzip >/dev/null 2>&1; then
    unzip -q "$ARCHIVE" -d "$TMP_DIR"
  else
    echo "unzip is required to install Gradle." >&2
    exit 1
  fi
  rm -rf "$GRADLE_HOME_DIR"
  mkdir -p "$(dirname "$GRADLE_HOME_DIR")"
  mv "$TMP_DIR/gradle-${GRADLE_VERSION}" "$GRADLE_HOME_DIR"
fi

exec "$GRADLE_BIN" "$@"
