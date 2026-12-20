@echo off
setlocal
cd /d "%~dp0.."
python tools\gen_assets.py
cd mod
gradle build --no-daemon
if errorlevel 1 exit /b 1
cd ..
if not exist launcher\mods mkdir launcher\mods
del /q launcher\mods\*.jar 2>nul
copy /y mod\build\libs\scp-foundation-tycoon-1.0.0.jar launcher\mods\
cd launcher
pip install -r requirements.txt
pyinstaller --noconfirm --clean --onefile --windowed --name SCP-Foundation-Launcher --icon assets\logo.png --add-data "assets;assets" --add-data "mods;mods" launcher.py
