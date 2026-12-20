@echo off
REM Требуется: JDK 17+, Gradle 8.5+ (в PATH), Python 3.10+
cd /d %~dp0
python tools\gen_assets.py
cd mod && call gradle build || exit /b 1
cd ..
del /q launcher\mods\*.jar 2>nul
for %%f in (mod\build\libs\scp-foundation-tycoon-*.jar) do (
  echo %%f | findstr /i "sources dev" >nul || copy "%%f" launcher\mods\
)
cd launcher
pip install -r requirements.txt
pyinstaller --noconfirm --onefile --windowed --name SCP-Foundation-Launcher --icon assets\logo.png --add-data "assets;assets" --add-data "mods;mods" launcher.py
echo Готово: launcher\dist\SCP-Foundation-Launcher.exe
