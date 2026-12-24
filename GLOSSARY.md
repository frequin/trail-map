# Trail Map

Minecraft (Fabric) mod in which containers found in structures may hold a map that leads to another structure nearby.

## Language

**Trail Map**:
Map found in structure containers that leads to a nearby structure. Unopened, it is an item of the mod; opened, a vanilla filled map.
_Avoid_: treasure map, explorer map

**Destination**:
Structure an opened **Trail Map** leads to, always in the Overworld.
_Avoid_: target, goal

**Looted Structure**:
Structure of which at least one container has generated its loot, even if that loot is empty. Only the containers that can hold a **Trail Map** count: those in the tags `#trail_map:containers` and `#trail_map:container_entities`. It can no longer be a **Destination**, for any player.
_Avoid_: visited, explored, cleared

**Targeted Structure**:
Structure an opened **Trail Map** leads to, or has led to: it stays targeted if the map is lost. It can no longer be the **Destination** of another map, for any player.
_Avoid_: claimed, reserved, skipped

**Structure Type**:
A `structure_set`: structures of the same set count as one type when the **Destination** is drawn.
_Avoid_: category, kind

**Candidate Type**:
One of the nearest **Structure Types** (three by default) the **Destination** is drawn from.
_Avoid_: option, choice
