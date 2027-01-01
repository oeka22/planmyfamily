#!/bin/bash
# App im Simulator starten, Brücke zu iOS prüfen und Bilder für den App Store aufnehmen: simulator.sh iphone|iphone-klein|ipad
set -euo pipefail
cd "$(dirname "$0")/.."
case "$1" in iphone) typ='iPhone \d+ Pro Max';; iphone-klein) typ='iPhone \d+ Pro(?! Max)';; ipad) typ='iPad Pro 13-inch';; *) exit 2;; esac
read -r dt rt < <(xcrun simctl list -j | node test/geraet.mjs "$typ")
echo "Gerät: $dt, System: $rt"
id=$(xcrun simctl create PMF "$dt" "$rt"); trap 'xcrun simctl delete "$id"' EXIT
xcodebuild build -quiet -project PlanMyFamily.xcodeproj -scheme PlanMyFamily -configuration Debug -destination "generic/platform=iOS Simulator" -derivedDataPath build/sim CODE_SIGNING_ALLOWED=NO
xcrun simctl bootstatus "$id" -b >/dev/null
app=de.planmyfamily.app
xcrun simctl install "$id" build/sim/Build/Products/Debug-iphonesimulator/PlanMyFamily.app
xcrun simctl privacy "$id" grant calendar $app
xcrun simctl ui "$id" appearance light
xcrun simctl status_bar "$id" override --time 9:41 --batteryState charged --batteryLevel 100 --wifiBars 3 --cellularBars 4 || true
seed=$(node --input-type=module -e "import {demo} from './test/demo.mjs';console.log(JSON.stringify(demo('auto',{nSystem:false})))")
mkdir -p bilder
out="$(xcrun simctl get_app_container "$id" $app data)/Documents/selftest.json"
run(){ # $1 = Name, $2 = JavaScript; die Antwort steht danach in $res
  rm -f "$out"; SIMCTL_CHILD_PMF_SEED="$seed" SIMCTL_CHILD_PMF_JS="$2" xcrun simctl launch --terminate-running-process "$id" $app >/dev/null
  for _ in $(seq 120); do [ -s "$out" ] && break; sleep 1; done
  res=$(cat "$out" 2>/dev/null || echo '{"error":"keine Antwort"}'); sleep 2
  xcrun simctl io "$id" screenshot --type=png "bilder/$1.png" 2>/dev/null; echo "$1: $res"
  case "$res" in *'"error"'*) fehler=1; echo "Bis dahin: $(head -c 900 "${out%/Documents/*}/Library/Application Support/data.json")"; xcrun simctl spawn "$id" launchctl list | grep -i planmyfamily || echo "App läuft nicht mehr"; ls -t ~/Library/Logs/DiagnosticReports/PlanMyFamily* 2>/dev/null | head -1 | xargs -I{} head -c 3000 {} || true;; esac; }
fehler=0
run pruefung "$(cat test/selftest.js)"
node -e 'const r=JSON.parse(process.argv[1]),bad=Object.entries(r).filter(([k,v])=>v===false||k==="error");if(bad.length||Object.keys(r).length<10){console.log("::error::Prüfung im Simulator: "+JSON.stringify(bad));process.exit(1)}' "$res"
go='document.querySelector("#amb").click();await new Promise(r=>setTimeout(r,500));document.querySelector("[data-v=VIEW]").click();await new Promise(r=>setTimeout(r,500));return true'
run 1-ruhebild 'return true'
n=2; for v in today cal board tasks shop meals; do run "$n-$v" "${go/VIEW/$v}"; n=$((n+1)); done
rm bilder/pruefung.png
for f in bilder/*.png; do sips -g pixelWidth -g pixelHeight "$f" | tail -2 | tr '\n' ' '; echo "$f"; done
[ "$fehler" = 0 ] || { echo "::error::Mindestens eine Ansicht kam nicht, siehe oben"; exit 1; }
