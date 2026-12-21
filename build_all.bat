@echo off
setlocal
REM Требуется: JDK 17+, Gradle 8.5+ (в PATH), Python 3.10+
cd /d %~dp0
python tools\gen_assets.py || exit /b 1
cd mod && call gradle build || exit /b 1
cd ..
del /q launcher\mods\*.jar 2>nul
for %%f in (mod\build\libs\scp-foundation-tycoon-*.jar) do (
  echo %%f | findstr /i "sources dev" >nul || copy "%%f" launcher\mods\
)
cd launcher
pip install -r requirements.txt || exit /b 1
pyinstaller --noconfirm --clean --onedir --windowed --name SCP-Foundation-Launcher --icon assets\logo.png --add-data "assets;assets" --add-data "mods;mods" launcher.py || exit /b 1
copy README.txt dist\SCP-Foundation-Launcher\README.txt >nul
python -c "import hashlib,pathlib; p=pathlib.Path('dist/SCP-Foundation-Launcher'); fs=sorted(x for x in p.rglob('*') if x.is_file() and x.name!='SHA256SUMS.txt'); (p/'SHA256SUMS.txt').write_text(''.join(hashlib.sha256(x.read_bytes()).hexdigest()+'  '+x.relative_to(p).as_posix()+'\n' for x in fs),encoding='utf-8')"
echo.
echo Готово: launcher\dist\SCP-Foundation-Launcher\
echo Для запуска используйте SCP-Foundation-Launcher.exe внутри этой папки.
endlocal
