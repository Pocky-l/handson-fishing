# Changelog

All notable changes to this mod are documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.1.0+1.21.1] - 2026-12-04
### Changed
- Aquaculture 2 is no longer required: the mod is complete on its own and even better with Aquaculture 2.
- On its own, you fish vanilla's cod, salmon, pufferfish and tropical fish with the same fight, stars, weights, journal and fish life.
- String goes on the rod as its plain line. Bread, sweet and glow berries, spider eyes and rotten flesh are baits, each with its own effect.
- Without Aquaculture 2, the mod's items are in the Pocky Mods creative tab, and a fish's tooltip shows its weight.
- Rods built with Aquaculture 2 keep all their parts.
- Aquaculture 2's tackle box no longer takes the rod: change its parts on the rod itself (sneak and use it).
- Before removing Aquaculture 2 from a world, play it once with Aquaculture and open the chests that hold rods or caught fish: rods and fish in your inventory and in opened chests keep their parts and weights.

### Added
- Bone, iron and gold hooks. The bone hook is a bone and a flint, for the first rod. With Aquaculture 2 its own iron and gold hooks are used instead.
- Tide 2 support: where vanilla's fish would bite, Tide's fish of that water come to the rod, with the same fight, stars and weights by their size. Fish caught on the rod unlock Tide's journal entries with their length, and Tide's baits work as bait.
- Tide 2's hooks, lines, bobbers and baits go on the rod as its parts, each with its own stats and look. The fiery, permafrost and twilight hooks still change which of Tide's fish bite.
- Tide 2's rods are retired like vanilla's: no recipe makes them, and loot gives a Rod Blank of the nearest material instead. Its void hook is retired with them for now. A Tide rod already in your inventory (and vanilla's rod, which Tide makes its own) becomes a Rod Blank of its material with its line, hook, bobber and bait on it, so Tide's minigame no longer runs.
- A villager or wandering trader that would sell a retired fishing rod sells a Rod Blank of the same material instead.
- Starcatcher support: where vanilla's fish would bite (and Tide has not taken their place), Starcatcher's fish of that water come to the rod by its own chances, the bait on the hook counted as its bait. They swim in as Starcatcher's fish, weigh by its sizes, unlock its fishing guide with their size and weight, and its baits work as bait.
- Starcatcher's hooks, bobbers and baits go on the rod as its parts, each with its own stats and look. The echoing hook and the seeking worm bring fish not yet in its guide more often, and the meteorological bait brings fish of any hour and weather.
- Starcatcher's rods are retired: no recipe makes them, and loot gives a Rod Blank instead. A Starcatcher's Rod in your inventory becomes a Rod Blank with its hook, bobber, bait, enchantments and name.
- With Starcatcher, its fishing guide comes with your first fish on the rod, and a book with any fish makes one.
- The Angler's Journal lists every fish the rod can catch, Tide 2's and Starcatcher's too, each with where it lives and, when its mod says, the hours and weather it bites in. The fish are grouped by water, with an index of waters to jump to.
- Tide 2's and Starcatcher's fish live in the water as the mod's own do: small kinds swim in schools, predators (pike, bass, sharks, tuna and more) dash into schools of smaller fish, carp and catfish feed at the bottom, and they gulp air, leap and come to thrown food.
- Lava fishing: with a lava-proof hook on the line the float rides lava as it rides water, and the fight is the same. Without one, a cast onto lava hisses and the line comes back. Nothing of the mod itself lives in lava: the fish come from mods that add lava fish.
- Lava Fishing support: its obsidian, double obsidian, glowstone, quartz, soul sand and obsidian note hooks go on the rod and fish lava, each with its own stats and look. Its lava fish, junk and treasure come from lava and the Nether's lava, with weights of their own. Its two rods are retired: no recipe makes them, and one you have still works as before.
- Tide 2's lavaproof hook goes on the rod and fishes lava: Tide's lava fish of that place come to it. Starcatcher's amethyst hook fishes lava too.
- A hooked fish sometimes runs to the side: the rod is dragged over after it and the line cuts through the water. Sweep the mouse the other way and the rod comes round and turns the fish, tiring it; let it run and the fight goes on longer, the line near its limit.
- A hooked fish takes fright when a player swims at it: it tears off with the bait and bolts. Standing still in the water, fishing from the bank or from a boat never scares it.

### Fixed
- Aquaculture 2's nether star hook no longer claims to fish in lava: it never did.
- Memory use kept growing while fishing: after landing fish or changing dimension with a line out, the old world stayed in memory.
- Less stutter while reeling in: the bending rod no longer makes new objects for every vertex on every frame.
- A possible crash ("Pose stack not empty") with mods that cancel drawing a fish.
- The line sometimes left from beside the hand instead of the rod's tip, after the rod took a bait from the off hand or lost one to a fish.

## [1.0.1+1.21.1] - 2026-12-02
### Fixed
- Fish further than 16 blocks from you often stopped deciding what to do and only drifted: they swim, school, gulp and leap again.

## [1.0.0+1.21.1] - 2026-12-02
### Added
- Initial release for Minecraft 1.21.1 (NeoForge). An addon for Aquaculture 2 (2.7.22 or newer), which it requires.
- Build your own rod: craft a Rod Blank, then Shift + right click with it and put on the reel, line, hook, float and bait piece by piece.
- The rod turns in your hands while you build it, each part goes on with its own motion and sound, and the line and float can be dyed right on the rod.
- Rod blanks from wood to neptunium, six reels, three lines, six floats and three spoons, each with a look of its own.
- Every part changes how the rod fishes, over ten stats shown in tooltips and in a strip beside the rod while you build.
- The rod is a 3D spinning rod in the hand, in slots, on the ground and in item frames, with a line that hangs and swings from its tip.
- Without a reel the rod swings the float out a few blocks; with one it casts over the shoulder, and holding the button casts further.
- Real fish come to the bait: the float twitches as one nibbles and dives as it takes, and you strike. No bar on the screen.
- A hooked fish fights by its weight: it runs, shakes its head and tires, the rod bends toward it and the line reddens as it strains.
- A fish played badly can get away. A server config turns that off.
- A landed fish hangs from the rod's tip until your free hand takes it off the hook.
- Spoons fly further than a float and catch predators only while you reel them in.
- Every fish has stars and a weight and looks as big as it weighs. Experienced anglers meet giants, up to twelve blocks long.
- Angler experience and ten levels: a beginner meets small fish, an old hand meets big ones.
- The Angler's Journal: your level, a guide to fishing in moving pictures, and every fish you caught. Your first Rod Blank brings one.
- Fish live in the water: they swim in schools, gulp air, feed on the bottom, leap, hunt smaller fish and come up to bread thrown in.
- Let a fish go with Shift + right click on water. Bigger fish give more fillets.
- Rings, drips, splashes and sounds on the water, and in first person the view follows the rod a little.
- Short hints the first time something matters, and the /angler command.

### Changed
- Aquaculture's and vanilla's fishing rods are no longer crafted and are hidden from creative tabs and JEI. Loot gives a Rod Blank instead, and rods you have keep working.
- Rods never wear out.
- Other fishing mods leave this rod alone. Vanilla's and Aquaculture's rods work with them as before.
- The mod's items are in Aquaculture's creative tab.
