#!/bin/bash
# Fertiges Archiv unterschreiben, prüfen und zu App Store Connect schicken. Zertifikat und Profil legt apple.mjs an;
# dafür muss der API-Schlüssel die Rolle „Admin“ haben. Nichts über den Namen ausgeben: Das Protokoll ist öffentlich.
set -euo pipefail
cd "$(dirname "$0")"
umask 077
tmp=$(mktemp -d "$RUNNER_TEMP/pmf.XXXXXX"); kc="$tmp/pmf.keychain-db"; pw=$(uuidgen); ssl=/usr/bin/openssl
trap 'security delete-keychain "$kc" 2>/dev/null || true; rm -rf "$tmp"' EXIT
printf '%s\n' "$ASC_KEY" > "$tmp/AuthKey.p8"

$ssl genrsa -out "$tmp/key.pem" 2048 2>/dev/null
$ssl req -new -key "$tmp/key.pem" -subj "/CN=PlanMyFamily GitHub" -out "$tmp/csr.pem"
node apple.mjs "$tmp"
$ssl x509 -inform DER -in "$tmp/cert.cer" -out "$tmp/cert.pem"
$ssl pkcs12 -export -inkey "$tmp/key.pem" -in "$tmp/cert.pem" -passout "pass:$pw" -out "$tmp/id.p12"
sha=$($ssl x509 -in "$tmp/cert.pem" -noout -fingerprint -sha1 | sed 's/.*=//; s/://g')
uuid=$(cat "$tmp/uuid")

security create-keychain -p "$pw" "$kc"
security set-keychain-settings -t 3600 "$kc"
security unlock-keychain -p "$pw" "$kc"
security import "$tmp/id.p12" -k "$kc" -P "$pw" -T /usr/bin/codesign -T /usr/bin/security >/dev/null
security set-key-partition-list -S apple-tool:,apple: -s -k "$pw" "$kc" >/dev/null
security list-keychains -d user -s "$kc" "$HOME/Library/Keychains/login.keychain-db"
security find-identity -v -p codesigning "$kc" | grep -q "$sha" || { echo "::error::Das Zertifikat ist auf diesem Mac nicht gültig (fehlt das Zwischenzertifikat von Apple?)"; exit 1; }
for d in "$HOME/Library/Developer/Xcode/UserData/Provisioning Profiles" "$HOME/Library/MobileDevice/Provisioning Profiles"; do mkdir -p "$d"; cp "$tmp/app.mobileprovision" "$d/$uuid.mobileprovision"; done

export_as(){ # $1 = export (nur Datei) oder upload
  cat > "$tmp/export.plist" <<X
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>method</key><string>app-store-connect</string>
<key>destination</key><string>$1</string>
<key>signingStyle</key><string>manual</string>
<key>signingCertificate</key><string>$sha</string>
<key>provisioningProfiles</key><dict><key>de.planmyfamily.app</key><string>$uuid</string></dict>
<key>teamID</key><string>$APPLE_TEAM_ID</string>
<key>manageAppVersionAndBuildNumber</key><false/>
</dict></plist>
X
  xcodebuild -exportArchive -archivePath build/PlanMyFamily.xcarchive -exportPath "build/$1" -exportOptionsPlist "$tmp/export.plist" \
    -authenticationKeyPath "$tmp/AuthKey.p8" -authenticationKeyID "$ASC_KEY_ID" -authenticationKeyIssuerID "$ASC_ISSUER_ID"; }

export_as export
unzip -q build/export/PlanMyFamily.ipa -d "$tmp/ipa"
codesign --verify --strict "$tmp/ipa/Payload/PlanMyFamily.app" || { echo "::error::Die Unterschrift der App ist ungültig, nichts hochgeladen"; exit 1; }
echo "Unterschrift gültig, lade hoch …"
export_as upload
echo "Hochgeladen. In 10 bis 30 Minuten erscheint die Version in App Store Connect unter „TestFlight“."
