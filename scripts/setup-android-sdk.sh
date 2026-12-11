#!/usr/bin/env bash
# Install the Android command-line tools and the SDK packages this app needs
# into $ANDROID_HOME (set by pixi to .android-sdk in the project). Idempotent.
set -euo pipefail

: "${ANDROID_HOME:?run this through pixi (pixi run sdk)}"
CMDLINE_TOOLS_ZIP="commandlinetools-linux-9862592_latest.zip"
PACKAGES=("platforms;android-37.2" "build-tools;36.0.0" "platform-tools")

sdkmanager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$sdkmanager" ]]; then
  echo "Downloading Android command-line tools into $ANDROID_HOME"
  tmp=$(mktemp -d)
  curl -fsSL -o "$tmp/tools.zip" "https://dl.google.com/android/repository/$CMDLINE_TOOLS_ZIP"
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  (cd "$tmp" && unzip -q tools.zip)
  rm -rf "$ANDROID_HOME/cmdline-tools/latest"
  mv "$tmp/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
  rm -rf "$tmp"
fi

missing=()
for p in "${PACKAGES[@]}"; do
  [[ -d "$ANDROID_HOME/${p//;//}" ]] || missing+=("$p")
done
if (( ${#missing[@]} )); then
  # `yes` exits with SIGPIPE once sdkmanager stops reading; that is expected.
  yes | "$sdkmanager" --licenses >/dev/null || true
  "$sdkmanager" "${missing[@]}"
fi
