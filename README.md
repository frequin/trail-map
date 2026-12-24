# Trail Map

Trail Map is a Minecraft (Fabric) mod that helps you go from structure to structure: chests found in structures may contain a map that leads to another one nearby.

It is written for the [Nomad](https://github.com/frequin/nomad-modpack) modpack, and also works on its own.

Status: in development. The spec is in the [issues](https://github.com/frequin/trail-map/issues).

## The Trail Map

- Every chest, trapped chest, barrel or chest minecart of a structure has a 10% chance to hold a **Trail Map** in addition to its loot. Unopened maps do not stack.
- Right-click it in the Overworld and keep it in hand: after a short search, it becomes a filled map centred on a structure within 2,500 blocks, with its name and position. The structure is drawn among the three nearest structure types.
- If nothing is found, in another dimension, or if the map leaves your hand during the search, it stays unopened.
- An opened map is a vanilla map: it can be copied for your team.

## Requirements

Minecraft 26.3 with [Fabric Loader](https://fabricmc.net/use/) and [Fabric API](https://modrinth.com/mod/fabric-api). Required on both the server and every client.

## Configuration

No config file. Settings are datapack content, in `data/trail_map/settings.json`, reread on `/reload`:

| Field | Default | Allowed values | Meaning |
|---|---|---|---|
| `chance` | `0.1` | 0 to 1 | Chance that a structure container receives a Trail Map |
| `search_radius` | `2500` | whole number, 1 to 100000 | Maximum distance to the destination, in blocks |
| `candidate_types` | `3` | whole number, 1 to 1000 | Number of nearest structure types the destination is drawn from |

A missing field takes its default value. If the file is invalid, the error is logged and the previous settings are kept.

Each container of a structure, in any dimension, draws once when it generates its loot, unless its loot table gives nothing. Loot tables are not modified. The containers concerned are listed in two tags:

| Tag | Default content |
|---|---|
| `#trail_map:containers` (blocks) | chest, trapped chest, barrel |
| `#trail_map:container_entities` (entity types) | chest minecart |

A container belongs to a structure when it is inside one of its pieces. Some structures have containers above or below their pieces; those listed in the structure tag `#trail_map:containers_at_any_height` (`data/trail_map/tags/worldgen/structure/containers_at_any_height.json`) only need the container to be at the horizontal position of a piece, at any height. By default: desert pyramids, jungle pyramids, igloos and ocean ruins. For these, any other container above or below, such as the chest of a dungeon, counts too.

A map can lead to any structure that generates in the Overworld, those of other mods included, except the ones in the structure tag `#trail_map:excluded_destinations` (`data/trail_map/tags/worldgen/structure/excluded_destinations.json`). By default: strongholds, ruined portals, buried treasures, monuments, swamp huts and trail ruins.

A map never leads to a looted structure (one where at least one of the containers above has generated its loot, even empty) or to a structure that another map already leads to, even if that map is lost. This memory is shared by all players and saved with the world, in `data/trail_map/structures.dat`. A structure emptied before the mod was installed is not known as looted.

The opened map takes the structure's name from the translation key `structure.<namespace>.<path>`. Without a translation, the name is made from the identifier.

## License

[MIT](LICENSE.md)

Origin of the copied code:

- [Stronghold Map](https://github.com/frequin/stronghold-map) (MIT): project base, container draw and map opening.
- [Adventurer's Compass](https://github.com/frequin/adventurers-compass): the search engine (`domain` package) and its tests only. Florent Requin wrote these files and places them here under MIT; the rest of that mod stays under CC BY-NC-SA and nothing else is taken from it.
