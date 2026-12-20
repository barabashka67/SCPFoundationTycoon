# SCP: Foundation Tycoon

Standalone single-player SCP Foundation management game for Minecraft Java 1.21.1 (Fabric).

## Projects
- `mod/` — Fabric mod, Java 21.
- `launcher/` — Windows launcher (.NET 8 WPF).

## Build
GitHub Actions builds the Fabric mod JAR and Windows launcher on every push to `main`.
Artifacts are published on the Actions run.

## Design goals
- Dedicated single-player Foundation experience.
- Separate game directory and managed profile.
- First-run Foundation world setup.
- No multiplayer or unrelated game modes exposed by the launcher.

The launcher can restrict its own interface and managed installation, but cannot prevent a computer owner from starting or modifying another Minecraft installation.
