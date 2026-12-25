#!/usr/bin/env bash
#
# setup.sh — generate the Gradle wrapper (gradlew + gradle-wrapper.jar) for the
# Quire Android project. Re-runnable: if the wrapper already exists, exits
# immediately. No Android Studio required.
#
# Requirements:
#   - bash 4+
#   - curl
#   - unzip
#   - Java JDK 17+ on PATH (gradle wrapper task needs a JDK to run)
#
# Usage:
#   ./setup.sh                # generate wrapper if missing
#   ./setup.sh --force        # regenerate even if already present
#
set -euo pipefail

GRADLE_VERSION="8.7"
GRADLE_DIST_URL="https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WRAPPER_JAR="$PROJECT_DIR/gradle/wrapper/gradle-wrapper.jar"
WRAPPER_PROPS="$PROJECT_DIR/gradle/wrapper/gradle-wrapper.properties"

FORCE=0
if [[ "${1:-}" == "--force" || "${1:-}" == "-f" ]]; then
  FORCE=1
fi

# --- helpers ---------------------------------------------------------------

log()  { printf '\033[1;34m→\033[0m %s\n' "$*"; }
ok()   { printf '\033[1;32m✓\033[0m %s\n' "$*"; }
err()  { printf '\033[1;31m✗\033[0m %s\n' "$*" >&2; }
die()  { err "$*"; exit 1; }

need() {
  command -v "$1" >/dev/null 2>&1 || die "missing required tool: $1 (install and put on PATH)"
}

# --- preflight -------------------------------------------------------------

need curl
need unzip
need java

JAVA_MAJOR=$(java -version 2>&1 | awk -F[\".] '/version/ {print $2; exit}')
if [[ "$JAVA_MAJOR" -lt 17 ]]; then
  die "Java 17+ required (you have $JAVA_MAJOR). Install a JDK and rerun."
fi

if [[ -f "$WRAPPER_JAR" && "$FORCE" -eq 0 ]]; then
  ok "Gradle wrapper already present — nothing to do."
  ok "Run: ./gradlew assembleDebug"
  exit 0
fi

if [[ "$FORCE" -eq 1 ]]; then
  log "Removing existing wrapper files (--force)"
  rm -f "$WRAPPER_JAR" "$WRAPPER_PROPS" \
        "$PROJECT_DIR/gradlew" "$PROJECT_DIR/gradlew.bat"
fi

mkdir -p "$PROJECT_DIR/gradle/wrapper"

# --- download gradle -------------------------------------------------------

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

ZIP="$TMP/gradle.zip"
log "Downloading Gradle $GRADLE_VERSION (~130 MB)…"
curl --fail --location --silent --show-error \
     --output "$ZIP" \
     "$GRADLE_DIST_URL"

log "Extracting…"
unzip -q "$ZIP" -d "$TMP"
GRADLE_BIN="$TMP/gradle-${GRADLE_VERSION}/bin/gradle"
[[ -x "$GRADLE_BIN" ]] || die "gradle binary not found in extracted distribution"

# --- generate wrapper ------------------------------------------------------

log "Running 'gradle wrapper'…"
cd "$PROJECT_DIR"
"$GRADLE_BIN" wrapper \
  --gradle-version "$GRADLE_VERSION" \
  --distribution-type bin

chmod +x "$PROJECT_DIR/gradlew"

# --- verify ----------------------------------------------------------------

if [[ -f "$WRAPPER_JAR" && -x "$PROJECT_DIR/gradlew" ]]; then
  ok "Wrapper generated successfully."
  ok "  gradlew script:        $PROJECT_DIR/gradlew"
  ok "  wrapper jar:           $WRAPPER_JAR"
  ok "  wrapper properties:    $WRAPPER_PROPS"
  echo
  ok "Next: ./gradlew assembleDebug   (or ./build.sh to do everything)"
else
  die "Wrapper generation failed — check the gradle output above."
fi
