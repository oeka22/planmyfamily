#!/bin/bash
# Fertiges Archiv unterschreiben und zu App Store Connect schicken. Zertifikat und Profil legt Apple selbst an
# („Cloud Signing“); dafür muss der API-Schlüssel die Rolle „Admin“ haben.
set -euo pipefail
cd "$(dirname "$0")"
key="$RUNNER_TEMP/AuthKey.p8"
trap 'rm -f "$key"' EXIT
(umask 077; printf '%s\n' "$ASC_KEY" > "$key")
cat > build/export.plist <<X
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>method</key><string>app-store-connect</string>
<key>destination</key><string>upload</string>
<key>signingStyle</key><string>automatic</string>
<key>teamID</key><string>$APPLE_TEAM_ID</string>
<key>manageAppVersionAndBuildNumber</key><false/>
</dict></plist>
X
xcodebuild -exportArchive -archivePath build/PlanMyFamily.xcarchive -exportPath build/export -exportOptionsPlist build/export.plist \
  -allowProvisioningUpdates -authenticationKeyPath "$key" -authenticationKeyID "$ASC_KEY_ID" -authenticationKeyIssuerID "$ASC_ISSUER_ID"
echo "Hochgeladen. In 10 bis 30 Minuten erscheint die Version in App Store Connect unter „TestFlight“."
