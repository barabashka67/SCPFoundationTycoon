#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 tools/gen_assets.py
(cd mod && gradle build --no-daemon)
mkdir -p launcher/mods
rm -f launcher/mods/*.jar
cp mod/build/libs/scp-foundation-tycoon-1.0.0.jar launcher/mods/
(cd launcher && pip install -r requirements.txt && pyinstaller --noconfirm --clean --onefile --windowed --name SCP-Foundation-Launcher --icon assets/logo.png --add-data "assets:assets" --add-data "mods:mods" launcher.py)
