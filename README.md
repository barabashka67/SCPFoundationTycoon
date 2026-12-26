# SCP: Foundation Tycoon

Fabric mod for Minecraft 1.20.1 and a Windows launcher with the mod embedded.

## Repository layout

- `mod/` — Gradle/Fabric project.
  - `src/main/java/dev/scp/tycoon/` — mod source.
  - `src/main/resources/` — Fabric metadata and mixin configuration.
- `launcher/` — .NET 8 WPF launcher.
- `gen_assets.py` — generated game textures/models.
- `.github/workflows/build.yml` — CI build and Windows EXE artifact.

## Build

GitHub Actions builds the Fabric JAR, embeds it into the launcher, and publishes a self-contained single-file Windows x64 executable.

Open **Actions → Build SCP Foundation Tycoon → latest successful run → Artifacts** and download `SCP-Foundation-Tycoon-Windows-x64`. The artifact contains the EXE and its SHA-256 checksum.

Local prerequisites: JDK 17, Gradle 8.5, .NET 8 SDK, Python 3.12 and Pillow.

## Game

Minecraft 1.20.1, Fabric Loader 0.15.11+, Fabric API. Start a world and use the in-game Foundation menu. Test commands are documented in the in-game help.

## Security

The launcher is self-contained and does not require administrator privileges. No packer or obfuscator is used. Antivirus false positives cannot be guaranteed against; report suspected false positives to the relevant vendor.
