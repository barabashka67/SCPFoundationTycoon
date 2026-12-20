# SCP: Foundation Tycoon — Alpha 0.1.0

Minecraft Java 1.21.1 • Fabric • Java 21 • Singleplayer

## First test
1. Install the Fabric Loader for Minecraft 1.21.1 and Fabric API 0.116.0+1.21.1.
2. Put the mod JAR from the GitHub Actions artifact into your instance's `mods` folder.
3. Launch Minecraft with Fabric 1.21.1 and create/open a singleplayer world.
4. After entering a local world, type `/scp start` once in chat to create the starter Foundation compound.
5. If automatic setup did not run, type `/scp start` in chat.

## Alpha features
- Automatic starter site generation in local singleplayer.
- Industrial starter compound: entrance checkpoint, internal divisions, lighting and SCP-173 containment-cell placeholder.
- `/scp status` — alpha status.
- `/scp room 5..15` — build a room near the player.
- `/scp help` — command help.

## Current limitations
This is a playable technical prototype, not the complete tycoon. SCP-173 is currently represented by a containment-cell build marker, not a custom animated entity. Economy, staff AI, research, custom models, and full launcher authentication are not implemented yet. Back up worlds before testing.

## Build artifacts
Open Actions → latest successful run → Artifacts. Download `SCP-Foundation-Tycoon-Mod` (JAR) and `SCP-Foundation-Launcher-Windows` (ZIP containing the EXE).
