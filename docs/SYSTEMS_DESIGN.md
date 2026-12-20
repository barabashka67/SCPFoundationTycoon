# SCP: Foundation Tycoon — gameplay systems contract

The project is a single-player management/simulation game inside Minecraft, not a multiplayer roleplay framework and not a menu-only tycoon. Every management system must have a physical in-world cause and effect. UI reports the world state; it must not replace it.

## Core gameplay loop
1. Explore the world, detect anomalies, secure them and transport them to the site.
2. Expand the site physically: foundations, corridors, checkpoints, staff areas, power, ventilation, labs, medical rooms, Class-D wing and specialized containment chambers.
3. Hire/deploy staff and assign actual jobs/areas.
4. Keep power, food, medical care, security and containment operating.
5. Research anomalies, unlock safer procedures and improve the facility.
6. Respond to incidents, repairs, escapes, injuries, raids and ethical/administrative choices.
7. Maintain the Foundation's budget, reputation, secrecy and O5 oversight.

## Single-player staffing
NPC roles must be autonomous because there is no second player to fill a post:
- Scientists: research, inspect anomalies, operate laboratory stations and report discoveries. They should not attack other staff.
- Guards: patrol assigned zones, protect staff and engage hostile SCP entities only. They must not target scientists, Class-D or the Director.
- Class-D: occupy assigned cells, eat, rest, attend approved tests and may panic/flee during incidents.
- Medical staff: treat injured NPCs and quarantine infected personnel.
- Engineers/technicians: repair damaged devices, restore power and maintain ventilation.
- Security/MTF response: respond to alarms, escort Class-D and recapture escaped SCPs.
NPCs need persistent identity, role, health, assignment, current task and schedule. Death, injury, morale and wages should matter.

## Power and facility infrastructure
Power is a network, not a decorative generator counter. Generators provide finite capacity; rooms and devices consume it. A failure should prioritize critical systems, trigger alarms and create repair tasks. CCTV, doors, lights, ventilation, laboratories and containment fields must each declare power demand and failure behavior. Backup generators/batteries and manual overrides should be buildable.

## CCTV and SCP-173
A working CCTV chain requires a camera with a clear view of the anomaly, a connected monitor/security post, available power and an assigned operator or automatic security protocol. A monitor must report signal, camera identity, visibility and fault state. For SCP-173, valid uninterrupted observation freezes it; loss of view, signal, power or operator coverage starts a short grace period, then the statue can move. The room should also have reinforced walls, controlled access and an emergency response plan. A camera placed through a wall must never count as observation.

Current implementation is only a prototype check: nearby camera + monitor + generator and an unobstructed ray. It does not yet simulate an actual live camera feed, network cabling, fuel/capacity, operator shifts or signal UI. These are explicit follow-up requirements, not features to falsely mark complete.

## SCP-specific containment
Every SCP must define:
- what detects/activates it;
- what stops or weakens it;
- what infrastructure it needs;
- what causes containment failure;
- escape behavior and countermeasures;
- test/research risks and recovery procedure.
Examples:
- SCP-173: continuous direct visual coverage; blind spots and power/signal loss are dangerous.
- SCP-096: face exposure triggers rage; cameras/monitors should not automatically count as a safe visual protocol unless the rules explicitly support it.
- SCP-049: contact/infection risk, isolation and medical quarantine; guards need protective response.
- Future SCP-106: corrosion/black slime signs, material damage and specialized containment.
- Future SCP-682: adaptive threat, heavy reinforced containment, escalating response rather than ordinary doors.

## Construction and validation
Rooms should be recognized from their actual blocks and dimensions, not from placing one decorative terminal. A chamber has a type, owner SCP, walls/floor/ceiling, door, access control, power, required devices and security rating. Invalid rooms should show missing requirements. Upgrades should physically change the room and its performance.

## Economy and simulation
Budgets must account for salaries, food, power, maintenance, medical supplies, research and construction. Staff count in the dashboard must reconcile with actual living NPCs. Security/containment percentages must be calculated from physical systems and incidents, not arbitrary static values. Offline/away simulation should be conservative and avoid punishing the player for unloaded chunks.

## Incident and alert system
Use a single event pipeline for containment breaches, power failures, camera outages, staff injuries, missing Class-D, damaged doors and escaped SCPs. Every alert should identify location, severity, cause, affected SCP/system and recommended response. Incidents should create world consequences and persistent logs.

## Save/load and performance
Persist facility ownership, room registration, device state, staff identity/assignments, SCP containment state, incident history and research. Avoid scanning huge block volumes every tick. Use cached room/device networks, bounded periodic checks and invalidate caches when relevant blocks change. No system should require another player or a permanently loaded chunk to be meaningful.

## Definition of done
A feature is not complete merely because its block, entity, menu row or counter exists. It is complete only when it has a working in-world loop, visible feedback, failure cases, save/load behavior and a successful CI build. Verify actual gameplay in a client before claiming it was play-tested.
