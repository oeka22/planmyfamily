#!/bin/bash
# App-Store-Fassung bauen: PMF_VERSION = Versionsnummer, PMF_BUILD = laufende Nummer. Unterschrieben wird erst beim Hochladen.
set -euo pipefail
cd "$(dirname "$0")"
xcodebuild archive -quiet -project PlanMyFamily.xcodeproj -scheme PlanMyFamily -configuration Release \
  -destination 'generic/platform=iOS' -archivePath build/PlanMyFamily.xcarchive \
  MARKETING_VERSION="${PMF_VERSION:-1.0}" CURRENT_PROJECT_VERSION="${PMF_BUILD:-1}" CODE_SIGNING_ALLOWED=NO
app=build/PlanMyFamily.xcarchive/Products/Applications/PlanMyFamily.app
for f in PrivacyInfo.xcprivacy wecker.wav Assets.car www/index.html www/bridge.js www/fonts/fonts.css; do [ -s "$app/$f" ] || { echo "::error::Fehlt in der App: $f"; exit 1; }; done
if strings "$app/PlanMyFamily" | grep -q PMF_SEED; then echo "::error::Testcode in der App-Store-Fassung"; exit 1; fi
plutil -p "$app/Info.plist" | grep -E 'ShortVersion|CFBundleVersion|MinimumOS|DTSDKName|CFBundleIdentifier'
du -sh "$app"
