# SCP: Foundation Tycoon — Playable Alpha

Minecraft Java 1.21.1 • Fabric • Java 21 • Singleplayer

## Install
Use the Windows launcher artifact from GitHub Actions. Its current setup action downloads the mod and Fabric API into its isolated profile. The launcher is still a setup shell: Microsoft sign-in and full Minecraft/Fabric bootstrapping are not yet implemented. For this alpha, install Fabric Loader 1.21.1 and Fabric API 0.116.0+1.21.1 in a Minecraft instance, then add the mod JAR from Actions.

## In-game controls
Press **M** to open the Foundation Director interface. No chat commands are required for normal gameplay.

### Construction
- Starter Foundation site
- Modular rooms (7×7, 11×11, 15×15)
- Research laboratory
- Generator room
- SCP-173 containment chamber (visual prototype)
- O5 Council meeting room

### Staff
- Researchers, security personnel, engineers, medics and D-Class can be hired from the Personnel tab.
- Hired staff are represented by named villagers in this alpha.
- Hiring costs are charged to the Foundation budget.

### Management and operations
- World-saved Foundation budget, staff counts, research points, alert level, lockdown state and completed operations.
- Director status report.
- Training operation: consumes credits, builds a small operation site, awards credits and research.
- Supply contract and research analysis actions.
- Facility lockdown toggle.

## Important alpha limitations
This is a playable management/building prototype, not a finished commercial-scale tycoon. SCP-173 is currently a containment-room prototype, not a custom animated SCP entity. Staff are named villager placeholders and do not yet have job schedules or advanced AI. Operations are currently scripted training tasks, not a full tactical mission system. Power is a displayed management value; a full electrical simulation is planned. O5 currently has a meeting room and management tab, not a multi-character AI council. Save data is stored in the world.

Back up test worlds before trying new builds. Report crashes with `latest.log` and any crash report.
