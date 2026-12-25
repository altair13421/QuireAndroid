#!/usr/bin/env bash
#
# build.sh — full Quire build pipeline, no Android Studio required.
#
#   1. Ensures the Gradle wrapper exists (calls ./setup.sh if missing).
#   2. Ensures the Android SDK is available — installs command-line tools
#      into $ANDROID_HOME (or ~/.android-sdk) if necessary.
#   3. Accepts the SDK licenses.
#   4. Runs ./gradlew assembleDebug and prints the APK path.
#
# Re-runnable. Run it after every code change.
#
# Usage:
#   ./build.sh               # build debug APK
#   ./build.sh release       # build release APK (with debug signing fallback)
#   ./build.sh clean         # clean build outputs
#   ./build.sh --no-sdk      # skip the SDK auto-install step
#
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_DIR"

BUILD_TYPE="debug"
DO_SDK=1
ACTION="build"

while [[ $# -gt 0 ]]; do
  case "$1" in
    release|Release|RELEASE) BUILD_TYPE="release" ;;
    clean|Clean|CLEAN)       ACTION="clean" ;;
    --no-sdk)                DO_SDK=0 ;;
    *) die "Unknown argument: $1" ;;
  esac
  shift
done

# --- helpers ---------------------------------------------------------------

log()  { printf '\033[1;34m→\033[0m %s\n' "$*"; }
ok()   { printf '\033[1;32m✓\033[0m %s\n' "$*"; }
err()  { printf '\033[1;31m✗\033[0m %s\n' "$*" >&2; }
die()  { err "$*"; exit 1; }

install_sdk() {
  local target="$1"
  local tmp; tmp="$(mktemp -d)"
  trap 'rm -rf "$tmp"' RETURN

  local platform arch
  case "$(uname -s)" in
    Linux)  platform="linux" ;;
    Darwin) platform="mac" ;;
    *)      die "Unsupported OS for SDK auto-install: $(uname -s). Install Android SDK manually." ;;
  esac
  case "$(uname -m)" in
    x86_64|amd64) arch="" ;;
    aarch64|arm64) arch="-arm" ;;
    *)             die "Unsupported CPU: $(uname -m)" ;;
  esac

  local url="https://dl.google.com/android/repository/commandlinetools-${platform}${arch}-11076708_latest.zip"
  log "Downloading Android command-line tools…"
  curl --fail --location --silent --show-error \
       --output "$tmp/cmdtools.zip" \
       "$url"

  mkdir -p "$target/cmdline-tools"
  unzip -q "$tmp/cmdtools.zip" -d "$tmp"
  # The package extracts as cmdline-tools/ — Android Studio expects
  # the layout to be cmdline-tools/latest/ for sdkmanager to work.
  mv "$tmp/cmdline-tools" "$target/cmdline-tools/latest"

  log "Installing required SDK packages…"
  "$target/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$target" \
    "platform-tools" \
    "platforms;android-34" \
    "build-tools;34.0.0"

  ok "Android SDK installed at $target"
  echo
  echo "Add this to your shell profile (~/.bashrc, ~/.zshrc) for future sessions:"
  echo "    export ANDROID_HOME=$target"
  echo "    export PATH=\$ANDROID_HOME/cmdline-tools/latest/bin:\$ANDROID_HOME/platform-tools:\$PATH"
  echo
}

# --- 1. ensure gradle wrapper -----------------------------------------------

if [[ ! -f "$PROJECT_DIR/gradlew" || ! -f "$PROJECT_DIR/gradle/wrapper/gradle-wrapper.jar" ]]; then
  log "Gradle wrapper missing — running ./setup.sh"
  bash "$PROJECT_DIR/setup.sh"
fi

# --- 2. ensure Android SDK -------------------------------------------------

ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$ANDROID_HOME" && "$DO_SDK" -eq 1 ]]; then
  ANDROID_HOME="$HOME/.android-sdk"
fi

if [[ -n "$ANDROID_HOME" && ! -d "$ANDROID_HOME" ]]; then
  if [[ "$DO_SDK" -eq 1 ]]; then
    log "ANDROID_HOME not set or invalid — installing SDK into $ANDROID_HOME"
    install_sdk "$ANDROID_HOME"
  else
    die "ANDROID_HOME not set. Install the Android SDK command-line tools and rerun, or drop --no-sdk."
  fi
fi

export ANDROID_HOME
export ANDROID_SDK_ROOT="$ANDROID_HOME"

# --- 3. accept SDK licenses (idempotent) -----------------------------------

if [[ -n "$ANDROID_HOME" && -d "$ANDROID_HOME" ]]; then
  LICENSES_DIR="$ANDROID_HOME/licenses"
  mkdir -p "$LICENSES_DIR"
  echo -e "\n24333f8a63b6825ea9c5514f83c2829b004d1fee" > "$LICENSES_DIR/android-sdk-license"
  echo -e "\n84831b9409646a918e30573bab4c9c91346d8abd" > "$LICENSES_DIR/android-sdk-preview-license"
fi

# --- 4. clean --------------------------------------------------------------

if [[ "$ACTION" == "clean" ]]; then
  log "Running ./gradlew clean"
  ./gradlew clean --no-daemon
  ok "Clean done."
  exit 0
fi

# --- 5. build --------------------------------------------------------------

log "Building $BUILD_TYPE APK…"
if [[ "$BUILD_TYPE" == "release" ]]; then
  # Release builds need a signing config; for local use, fall back to the
  # debug signer so the APK is still installable.
  DEBUG_KEYSTORE="$HOME/.android/debug.keystore"
  if [[ -f "$DEBUG_KEYSTORE" ]]; then
    ./gradlew assembleRelease --no-daemon \
      -Pandroid.injected.signing.store.file="$DEBUG_KEYSTORE" \
      -Pandroid.injected.signing.store.password=android \
      -Pandroid.injected.signing.key.alias=androiddebugkey \
      -Pandroid.injected.signing.key.password=android \
      || die "Release build failed — see Gradle output above."
  else
    log "No debug keystore found at $DEBUG_KEYSTORE — building unsigned release APK"
    ./gradlew assembleRelease --no-daemon \
      || die "Release build failed — see Gradle output above."
  fi
  APK="$PROJECT_DIR/app/build/outputs/apk/release/app-release-unsigned.apk"
  if [[ ! -f "$APK" ]]; then
    APK="$PROJECT_DIR/app/build/outputs/apk/release/app-release.apk"
  fi
else
  ./gradlew assembleDebug --no-daemon \
    || die "Debug build failed — see Gradle output above."
  APK="$PROJECT_DIR/app/build/outputs/apk/debug/app-debug.apk"
fi

# --- 6. report -------------------------------------------------------------

if [[ -f "$APK" ]]; then
  ok "Built APK:"
  echo "    $APK"
  echo
  SIZE=$(du -h "$APK" | awk '{print $1}')
  echo "    Size: $SIZE"
  echo
  echo "Install on a connected device with USB debugging on:"
  echo "    adb install -r \"$APK\""
else
  die "Expected APK not found at $APK"
fi
