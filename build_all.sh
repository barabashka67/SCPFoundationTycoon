#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
python3 tools/gen_assets.py
(cd mod && gradle build)
rm -f launcher/mods/*.jar
cp $(ls mod/build/libs/scp-foundation-tycoon-*.jar | grep -v -e sources -e dev | head -1) launcher/mods/
cd launcher && pip install -r requirements.txt
pyinstaller --noconfirm --onefile --windowed --name SCP-Foundation-Launcher --add-data "assets:assets" --add-data "mods:mods" launcher.py
