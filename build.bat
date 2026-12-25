@echo off
REM Нужны: JDK 17, Gradle 8.5+, .NET 8 SDK, Python 3.10+
cd /d %~dp0
pip install -q pillow
pushd mod && call gradle build || exit /b 1
popd
del /q launcher\mod.jar 2>nul
for %%f in (mod\build\libs\scp-foundation-tycoon-*.jar) do (echo %%f | findstr /i "sources dev" >nul || copy "%%f" launcher\mod.jar)
dotnet publish launcher -c Release -r win-x64 --self-contained true -o dist || exit /b 1
echo Готово: dist\SCP-Foundation-Launcher.exe
