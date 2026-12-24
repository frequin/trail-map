## Unreleased
#### Fabric 26.3
- The Trail Map item: used in the Overworld, it searches for nearby structures without slowing the game down, then becomes a filled map that leads to one of them, drawn among the three nearest structure types.
- A map never leads to a structure that is already looted (one of its containers has generated its loot) or that another map already leads to. This memory is shared by all players and saved with the world.
- Tag `#trail_map:excluded_destinations`: structures a map never leads to.
- Chests, trapped chests, barrels and chest minecarts of structures have a 10% chance to hold a Trail Map in addition to their loot, in every dimension.
- Settings in a datapack: map chance, search radius and number of candidate types.
