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
