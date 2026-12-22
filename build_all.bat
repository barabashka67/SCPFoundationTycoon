@echo off
REM Нужны: JDK 17+, Gradle 8.5+, .NET 8 SDK, Python 3.10+ (pillow). Результат: dist\SCP-Foundation-Launcher-win-x64.zip
cd /d %~dp0
python tools\gen_assets.py || exit /b 1
pushd mod && call gradle build || exit /b 1 && popd
if exist launcher-cs\App\Resources\mod.jar del launcher-cs\App\Resources\mod.jar
for %%f in (mod\build\libs\scp-foundation-tycoon-*.jar) do (
  echo %%f | findstr /i "sources dev" >nul || copy "%%f" launcher-cs\App\Resources\mod.jar
)
dotnet publish launcher-cs\App -c Release -r win-x64 --self-contained true -o dist\SCP-Foundation-Launcher || exit /b 1
powershell -Command "Compress-Archive -Force dist\SCP-Foundation-Launcher\* dist\SCP-Foundation-Launcher-win-x64.zip; Get-FileHash dist\SCP-Foundation-Launcher-win-x64.zip -Algorithm SHA256 | Format-List"
echo Готово: dist\SCP-Foundation-Launcher-win-x64.zip
