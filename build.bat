@echo off
setlocal
cd /d "%~dp0"

REM Требуются JDK 17, Gradle 8.5+, .NET 8 SDK, Python 3.10+.
python -m pip install --disable-pip-version-check pillow
if errorlevel 1 exit /b 1

call gradle --no-daemon clean build
if errorlevel 1 exit /b 1

set "MOD_JAR="
for %%f in (build\libs\scp-foundation-tycoon-*.jar) do (
  echo %%~nxf | findstr /i "sources dev" >nul
  if errorlevel 1 set "MOD_JAR=%%f"
)
if not defined MOD_JAR (
  echo Не найден собранный JAR мода.
  exit /b 1
)
copy /y "%MOD_JAR%" mod.jar >nul
if errorlevel 1 exit /b 1

dotnet publish Launcher.csproj -c Release -r win-x64 --self-contained true -p:PublishSingleFile=true -p:IncludeNativeLibrariesForSelfExtract=true -o dist
if errorlevel 1 exit /b 1

echo.
echo Готово: dist\SCP-Foundation-Launcher.exe
endlocal
