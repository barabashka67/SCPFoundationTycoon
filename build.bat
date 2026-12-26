@echo off
setlocal
where java >nul 2>nul || (echo JDK 17 is required.& exit /b 1)
where gradle >nul 2>nul || (echo Gradle 8.5 is required.& exit /b 1)
where dotnet >nul 2>nul || (echo .NET 8 SDK is required.& exit /b 1)
where python >nul 2>nul || (echo Python 3.12 is required.& exit /b 1)
python -m pip install pillow
if errorlevel 1 exit /b 1
gradle -p mod --no-daemon clean build
if errorlevel 1 exit /b 1
for %%F in (mod\build\libs\scp-foundation-tycoon-*.jar) do (
  if not "%%~nF"=="" if /I not "%%~xF"==".jar" goto :next
  copy /Y "%%F" "launcher\mod.jar" >nul
  goto :publish
)
:next
echo Fabric mod JAR was not found.
exit /b 1
:publish
dotnet publish launcher\Launcher.csproj -c Release -r win-x64 --self-contained true -o dist -p:PublishSingleFile=true -p:IncludeNativeLibrariesForSelfExtract=true
if errorlevel 1 exit /b 1
echo Build complete: dist\SCP-Foundation-Launcher.exe
endlocal
