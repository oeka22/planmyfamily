#!/bin/bash
# Web-Teil bauen und das Xcode-Projekt erzeugen (nur auf einem Mac).
set -euo pipefail
cd "$(dirname "$0")"
npm install --no-audit --no-fund --no-package-lock
node build-web.mjs
command -v xcodegen >/dev/null || HOMEBREW_NO_AUTO_UPDATE=1 brew install xcodegen
xcodegen generate
xcodebuild -version
