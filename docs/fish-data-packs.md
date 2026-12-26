# Fish from data packs

For pack makers, Minecraft 1.20.1. Everything here is data: put the files into a data pack and run `/reload`.

## Which fish bite

Hands-On Fishing rolls the game's own fishing table, `minecraft:gameplay/fishing`, and the tables it draws from. A fish added
there bites on our rod: a data pack replaces `data/minecraft/loot_tables/gameplay/fishing/fish.json`, a mod may add a loot modifier.
A location check on a biome keeps a fish to that biome, and the journal lists it under that water.

An item counts as a fish when it is in the item tag `minecraft:fishes` or has a file as below. Anything else in the table comes up
as a snag: no fight, no weight.

```json
// data/minecraft/tags/items/fishes.json
{ "values": ["mypack:silver_eel"] }
```

If an entity has the same id as the item (or the item is `raw_` and the entity's name), it swims to the hook and hangs on the line.
Without one the fish bites unseen and hangs as its item.

## Weight and place

A fish needs no file: it is weighed by the size of its entity's body, or as a middling fish (0.5 to 12 lb) when it has none.
To set it yourself, name the file after the item, `data/<namespace>/handson_fishing/fish/<item>.json`:

```json
{
  "min_weight": 1.0,
  "max_weight": 20.0,
  "habitat": "swamp"
}
```

| Field | Meaning |
|---|---|
| `min_weight`, `max_weight` | Pounds, required. Stars and size on the line go by where a catch lies between them. Level and rod decide who can land a heavy one. |
| `habitat` | Optional. Where the journal lists it: `any`, `fresh`, `cold_sea`, `cool_sea`, `sea`, `dry`, `jungle`, `swamp`, `mushroom`, `underground`, `lava`, `void`. Left out, it is read from the fishing table, else `any`. It does not change where the fish bites. |
| `place` | Optional. Translation key of a word the journal shows in place of the water's name. |

A file here also puts the fish into the Angler's Journal, even when a mod's code brings it and no table names it.

## Baits

Any item in the item tag `handson_fishing:baits` goes on the hook as a plain bait.

```json
// data/handson_fishing/tags/items/baits.json
{ "values": ["mypack:maggot"] }
```

## Fish in the water

Entity tags tell fish in the lake how to behave: `handson_fishing:schools` swim together, `handson_fishing:predators` hunt them and
take spoons, `handson_fishing:bottom_feeders` keep low.
