# Starter Foundation facility

On a player's first join, the mod generates a persistent starter headquarters in the Overworld near world spawn. It searches for a dry, relatively flat site, builds a reinforced structure and places the Director inside it. Existing worlds that already have player data but no facility receive the same one-time setup.

## Included in the starter building
- Director control room with the Director Console and CCTV monitor.
- Research room with terminal and generator.
- First containment room with a containment terminal, camera, monitor and dedicated generator.
- Guard post, cafeteria, medical point, reinforced windows, hazard markings and industrial lighting.
- Four scientist NPCs, four Foundation guards and twelve Class-D NPCs.

The personnel are real persistent entities, not just menu counters. Hiring Class-D creates Class-D entities; hiring staff creates scientists; requesting an MTF squad creates four guards, with the squad leader tracked separately. NPC deaths update the personnel/casualty records. Experiment and breach casualties remove corresponding loaded NPCs where possible.

## Director Console → Object tab
| Button | Effect | Cost |
|---|---|---:|
| East research wing | Builds a connected laboratory/scanner wing | $85,000 |
| Containment chamber | Adds one of up to five connected containment modules, each with CCTV equipment | $65,000 |
| Staff wing | Builds a connected cafeteria/medical/ventilation wing | $55,000 |
| Power upgrade | Adds a generator to the power room, up to level 3 | $90,000 then $180,000 |
| Change style | Cycles concrete, industrial steel and bright laboratory finishes | $15,000 |

Facility coordinates, style, wings, chambers and generator level are stored in the world's persistent Foundation data. The generated blocks themselves are saved by Minecraft's world storage.

## Current limitations
This is a first playable construction pass, not a completed building editor. Room dimensions and locations are currently fixed templates; free-form drag/drop building, proper access-control doors, cable-based power distribution, live CCTV monitor feeds, staff duty rosters, medical treatment and room validation still need implementation. The camera prototype checks for a nearby camera, monitor and generator plus a clear ray to SCP-173; it is not yet a full camera network simulation.


## Expanded anomaly roster (development build)
The current extended registry adds 15 additional physical entity IDs:
- SCP-106, SCP-682, SCP-939, SCP-999
- SCP-008, SCP-035, SCP-131, SCP-076
- SCP-087-1, SCP-1048, SCP-1048-A, SCP-457
- SCP-3199, SCP-966, SCP-1507

These entries are registered as real world entities, receive their own generated texture palettes and renderer registrations, and are included in field recovery operations. Their current visual implementation shares the humanoid Minecraft model with distinct textures; this is an interim implementation, not a claim that every anomaly already has a bespoke sculpted 3D model. Behavior profiles include passive healing for SCP-999/SCP-131, regeneration for SCP-682, faster pursuit for SCP-939, proximity effects for SCP-008/SCP-035/SCP-1048-A and fire proximity for SCP-457.

Admin testing: `/scp test scp <id>` supports 173, 049, 096, 106, 682, 939, 999, 008, 035, 131, 076, 087-1, 1048, 1048-A, 457, 3199, 966 and 1507.
