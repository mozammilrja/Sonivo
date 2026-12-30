#!/usr/bin/env bash
# Creates YOUR release key, outside the repository. Run it yourself in a terminal: keytool asks for the password, nothing prints or stores it.
# Usage: scripts/create-release-key.sh [target file]     default: ~/sonivo-signing/sonivo-release.jks
set -euo pipefail
source "$(dirname "$0")/env.sh"
[ -t 0 ] || { echo "Run this yourself in a terminal; it asks for a password."; exit 1; }
KEY="${1:-$HOME/sonivo-signing/sonivo-release.jks}"
case "$(realpath -m "$KEY")" in "$ROOT"/*) echo "Choose a place outside the project."; exit 1;; esac
[ ! -e "$KEY" ] || { echo "$KEY exists already and is left alone."; exit 1; }
mkdir -p "$(dirname "$KEY")"; chmod 700 "$(dirname "$KEY")"
echo "Pick a long, unique password and save it in your password manager first."
keytool -genkeypair -v -keystore "$KEY" -storetype PKCS12 -alias sonivo -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 10950
chmod 600 "$KEY"
echo; echo "SHA-256 fingerprint (asks for the password again; the fingerprint itself is public):"
keytool -list -v -keystore "$KEY" -alias sonivo | grep 'SHA256:'
echo "Next: back up $KEY (docs/SIGNING.md), then run scripts/build-release.sh"
