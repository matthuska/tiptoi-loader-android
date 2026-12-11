#!/usr/bin/env bash
# Fetches the Material Symbols (rounded) the app uses into app/src/main/res/drawable/ as ic_<name>.xml.
# Source: https://github.com/google/material-design-icons (Apache License 2.0).
# Run from the repository root:  tools/fetch_icons.sh
set -euo pipefail
base=https://raw.githubusercontent.com/google/material-design-icons/master/symbols/android
icons=(
  search close add check check_circle_fill1 schedule download error_fill1 eject usb
  library_add library_add_fill1 stylus stylus_fill1 hard_drive update power_settings_new
  lock_open folder_open pause_circle cancel_fill1 sort delete barcode_scanner help arrow_back
)
for icon in "${icons[@]}"; do
  name=${icon%_fill1}
  # Android Studio's tint attribute isn't needed: Compose tints icons itself.
  curl -sfL "$base/$name/materialsymbolsrounded/${icon}_24px.xml" \
    | sed 's/ *android:tint="[^"]*"//' \
    > "app/src/main/res/drawable/ic_${icon}.xml"
done
