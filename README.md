<p align="center">
  <img src="docs/showcase/title.png" alt="Hands-On Fishing" width="834">
</p>

<p align="center">
  <a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-fishing"><img alt="CurseForge" src="https://img.shields.io/badge/CurseForge-Hands--On%20Fishing-F16436"></a>
  <a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-fishing/files"><img alt="Minecraft 1.21.1" src="https://img.shields.io/badge/Minecraft-1.21.1-62B47A"></a>
  <a href="https://neoforged.net"><img alt="NeoForge" src="https://img.shields.io/badge/Loader-NeoForge-D7742F"></a>
  <a href="https://www.curseforge.com/minecraft/mc-mods/aquaculture"><img alt="Better with Aquaculture 2" src="https://img.shields.io/badge/Better%20with-Aquaculture%202-2F7FA6"></a>
  <a href="https://discord.gg/mGkPKccJEf"><img alt="Discord: Pocky's Kitchen" src="https://img.shields.io/badge/Discord-Pocky's%20Kitchen-5865F2?logo=discord&logoColor=white"></a>
  <a href="LICENSE"><img alt="License MIT" src="https://img.shields.io/badge/License-MIT-blue"></a>
</p>

<p align="center"><i>By Pocky: fish with your own hands. Complete on its own, and even better with <a href="https://www.curseforge.com/minecraft/mc-mods/aquaculture">Aquaculture 2</a> by Shadow and Girafi.</i></p>

<p align="center"><b>You build your fishing rod yourself, fitting the reel, the line and the float onto a rod blank. Then you fish with it: a fish from the lake swims up to your bait, the float dips when it bites, and you reel it in against its runs until it comes out of the water and your hand takes it off the hook.</b></p>

<p align="center"><img src="docs/showcase/build.gif" alt="A rod blank turned in front of the player while a reel, a line and a float are put on it" width="720"></p>

<p align="center"><img src="docs/showcase/fight.gif" alt="A hooked fish pulling the float under while the rod bends and the line is reeled in" width="720"></p>

<p align="center"><b>No minigame</b>, the float and the rod show everything &middot; <b>Real fish</b> of the lake take the bait &middot; <b>Every part</b> changes how the rod fishes &middot; <b>Rods never break</b></p>

Built on [Diegesis](https://www.curseforge.com/minecraft/mc-mods/diegesis), from the maker of
[Hands-On Delight](https://www.curseforge.com/minecraft/mc-mods/hands-on-delight),
[Hands-On Vanilla](https://www.curseforge.com/minecraft/mc-mods/hands-on-vanilla),
[Hands-On Furniture](https://www.curseforge.com/minecraft/mc-mods/hands-on-furniture) and
[Hands-On Let's Do](https://www.curseforge.com/minecraft/mc-mods/hands-on-lets-do).

## Features

- **Build your rod.** Hold a rod blank and press sneak (Shift) + right click. The rod comes out of your hand and turns in front
  of you, with the parts you carry in a row below it. Put on a reel, a line, a float, a hook and bait, and swap them
  whenever you like.
- **Every part counts.** Six reels, three lines, six floats, three spoons and five blank materials, from wood to
  neptunium. Each part shows what it adds to the rod's strength, drag, cast, stealth and six more stats, and a strip at
  the side sums them up while you build. Three ingots or diamonds make a blank stronger, at a crafting table or in your
  hands, and its parts stay on.
- **Cast and watch the float.** Bait in your off hand goes on the hook as you cast. The float lands with a splash and
  bobs on the water. The fish you see in the water are the ones that bite: one swims up to the bait, and when it takes,
  the float goes under.
- **The fight.** Click when the float goes under to strike. Hold right click to reel, and the rod bends under the fish.
  When the line goes tight it locks: let go until it eases, then pull again. The fish bolts, shakes its head and drags
  the float under, and the line reddens as it strains. Keep cranking against a locked line and the hook tears out.
- **Land it by hand.** A tired fish comes up, hangs from the tip of the rod, and your free hand takes it off the hook.
- **Weights and stars.** Every fish has its own weight and stars and is as big as it weighs, in the water, on the line
  and on the ground. The biggest come only to experienced anglers: landed fish give angler experience, and each new
  level wants new kinds in the journal.
- **Spoons.** A spoon casts a third further than a float and catches only predators, and only while you reel it in.
- **Fish that live in the water.** Fish keep together in schools and rise to gulp air at the surface. Now and then one
  leaps out of the water, and a predator's dash scatters a school. Throw bread on the water and the fish come up under
  it.
- **The Angler's Journal.** It comes with your first rod blank. Its first chapters show each step in moving drawings,
  and every kind of fish you land gets its place in it.
- **Rods never break.** These rods take the place of the vanilla rod (and Aquaculture's).
- **By hand in VR.** With [Vivecraft](https://www.curseforge.com/minecraft/mc-mods/vivecraft), playing standing, the rod is
  in your hand. Swing it and let go in time to cast, lift it to strike, turn the crank with your other hand (or raise a rod
  that has no reel), and take the fish off the hook yourself. Parts, dyes and bait go onto the rod by hand too, and the
  journal hangs in the air before you.
- **Alone or with Aquaculture 2.** On its own the mod fishes vanilla's fish with its own bone, iron and gold hooks and
  vanilla baits (bread, berries, spider eyes, rotten flesh); with Aquaculture 2 its fish, hooks, baits, fillets and fish
  mounts join in.

## Controls

| Action | How |
|---|---|
| Build or change the rod | Hold the rod, sneak (Shift) + right click |
| Put a part on | Click it in the row below the rod, then the rod |
| Take a part off | Click it on the rod |
| Turn the rod | Drag with the mouse; the wheel zooms |
| Cast | Right click with the rod (bait in the off hand goes on the hook) |
| Strike | Right click when the float goes under |
| Reel in | Hold right click; let go when the line locks |
| Take the fish | Nothing to press: your free hand takes it off the hook |

## Configuration

`serverconfig/handson_fishing-server.toml` in the world folder: `trophy_weights` (every fish keeps its weight and stars),
`hints` (one-time hints on the action bar), `lose_fish` (a fish gets away when the line is forced or left slack) and
`fish_life` (schools, gulps, leaps and hunts).

`config/handson_fishing-client.toml`, section `vr`: how the rod lies in a tracked hand and how strongly it is felt.

## Compatibility

[![Aquaculture 2](https://raw.githubusercontent.com/Pocky-l/handson-fishing/main/docs/compat/aquaculture.png)](https://www.curseforge.com/minecraft/mc-mods/aquaculture) ✅ **[Aquaculture 2](https://www.curseforge.com/minecraft/mc-mods/aquaculture)** (optional) - its fish come to your bait and fight on your rod, its hooks, baits, line and bobber go on it, its fillets and fish mounts follow the fish's weight; its own rods are retired

[![Diegesis](https://raw.githubusercontent.com/Pocky-l/handson-fishing/main/docs/compat/diegesis.png)](https://www.curseforge.com/minecraft/mc-mods/diegesis) ✅ **[Diegesis](https://www.curseforge.com/minecraft/mc-mods/diegesis)** (required) - the scene where the rod is built and the journal's pages

[![Aquaculture Delight](https://raw.githubusercontent.com/Pocky-l/handson-fishing/main/docs/compat/aquaculture-delight.png)](https://www.curseforge.com/minecraft/mc-mods/aquaculture-delight) ✅ **[Aquaculture Delight](https://www.curseforge.com/minecraft/mc-mods/aquaculture-delight)** (optional) - its recipes take our weighed fish like any other

[![Farmer's Delight](https://raw.githubusercontent.com/Pocky-l/handson-fishing/main/docs/compat/farmers-delight.png)](https://www.curseforge.com/minecraft/mc-mods/farmers-delight) ✅ **[Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight)** (optional) - the bigger the fish, the more slices it gives on the cutting board.

[![Hybrid Aquatic](https://raw.githubusercontent.com/Pocky-l/handson-fishing/main/docs/compat/hybrid-aquatic.png)](https://modrinth.com/mod/hybrid-aquatic) ✅ **[Hybrid Aquatic](https://modrinth.com/mod/hybrid-aquatic)** (optional) - its five hooks go on your rod: the barbed one gets bites sooner by day, the glowing one at night, the magnetic one brings luck, and the CreeperMagnet and ominous hooks bring up a creeper or Karkinos instead of the catch, used up when they do.

[![Vivecraft](https://raw.githubusercontent.com/Pocky-l/handson-fishing/main/docs/compat/vivecraft.png)](https://www.curseforge.com/minecraft/mc-mods/vivecraft) ✅ **[Vivecraft](https://www.curseforge.com/minecraft/mc-mods/vivecraft)** (optional) - cast, reel and build the rod with your own hands in VR

Minecraft 1.21.1 with [NeoForge](https://neoforged.net) only.

## Installation

1. Minecraft 1.21.1 with [NeoForge](https://neoforged.net).
2. [Diegesis](https://www.curseforge.com/minecraft/mc-mods/diegesis) and this mod in the `mods` folder of the server and
   the client; [Aquaculture 2](https://www.curseforge.com/minecraft/mc-mods/aquaculture) too if you like (optional).
3. Craft a rod blank from three sticks, or in the shape of a fishing rod. A first rod needs a wooden reel, string for its
   line and a cork float, all of wood and string, and a bone hook from a bone and a flint.

Bug reports, questions and ideas are welcome in [Pocky's Kitchen](https://discord.gg/mGkPKccJEf), our Discord server.

## Building

```sh
./gradlew build
```

The jar is written to `neoforge/build/libs/`.

## Credits

- Author: **Pocky**.
- Built on [Diegesis](https://www.curseforge.com/minecraft/mc-mods/diegesis). With [Aquaculture 2](https://www.curseforge.com/minecraft/mc-mods/aquaculture) by Shadow and Girafi
  its fish, hooks, baits and fishing line join in; the rods, hooks,
  reels, lines, floats and spoons of this mod are its own.
- Thanks to Hybrid Labs for [Hybrid Aquatic](https://modrinth.com/mod/hybrid-aquatic): its hooks go on the rod.
- The title font is [Fraunces](https://fonts.google.com/specimen/Fraunces) (SIL Open Font License).

## License

MIT, see [LICENSE](LICENSE).

<!-- more-mods:start -->
## More mods by Pocky

**🌦️ Weather & nature**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hoarfrost-snow-blizzards"><img src="docs/more-mods/hoarfrost.png" width="48" alt="Hoarfrost: Snow & Blizzards"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hoarfrost-snow-blizzards"><b>Hoarfrost: Snow & Blizzards</b></a> - seven kinds of snowfall, a living wind and soft snow on the land (<a href="https://github.com/Pocky-l/hoarfrost">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/petrichor-rain-storms"><img src="docs/more-mods/petrichor.png" width="48" alt="Petrichor: Rain & Storms"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/petrichor-rain-storms"><b>Petrichor: Rain & Storms</b></a> - realistic rain, puddles, drips and branching lightning (<a href="https://github.com/Pocky-l/petrichor">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/rustling-leaves"><img src="docs/more-mods/rustling_leaves.png" width="48" alt="Rustling Leaves"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/rustling-leaves"><b>Rustling Leaves</b></a> - falling leaves and leaf piles you can wade through and rake, client-side (<a href="https://github.com/Pocky-l/rustling-leaves">source</a>)</td>
  </tr>
</table>

**🎨 Graphics & performance**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/turbo-for-distant-horizons"><img src="docs/more-mods/dhturbo.png" width="48" alt="Turbo for Distant Horizons"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/turbo-for-distant-horizons"><b>Turbo for Distant Horizons</b></a> - Distant Horizons terrain generated several times faster (<a href="https://github.com/Pocky-l/dhturbo">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/shaders/pocky-shaders"><img src="docs/more-mods/pocky_shaders.png" width="48" alt="Pocky Shaders"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/shaders/pocky-shaders"><b>Pocky Shaders</b></a> - a cosy, natural shader pack that shows the weather of these mods (<a href="https://github.com/Pocky-l/pocky-shaders">source</a>)</td>
  </tr>
</table>

**🔮 Magic**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hextale"><img src="docs/more-mods/hextale.png" width="48" alt="HexTale"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hextale"><b>HexTale</b></a> - hextech magic to research, distil and bind with runes, inspired by Arcane and Thaumcraft (<a href="https://github.com/Pocky-l/HexTale">source</a>)</td>
  </tr>
</table>

**⚡ Tech & energy**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/mekanism-advancedgenerators"><img src="docs/more-mods/mekanismadvancedgenerators.png" width="48" alt="Mekanism Advanced Generators"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/mekanism-advancedgenerators"><b>Mekanism Advanced Generators</b></a> - nine tiers of solar panels, big solar generators, cubes and cables for Mekanism (<a href="https://github.com/Pocky-l/Mekanism-MoreSolarPanels">source</a>)</td>
  </tr>
</table>

**🛠️ Server tools**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/inventory-backups"><img src="docs/more-mods/inventorybackups.png" width="48" alt="Inventory Backups"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/inventory-backups"><b>Inventory Backups</b></a> - inventory and ender chest backups with one-click restore for admins (<a href="https://github.com/Pocky-l/inventory-backups">source</a>)</td>
  </tr>
</table>

**🧩 Libraries & addons**

<table>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/diegesis"><img src="docs/more-mods/diegesis.png" width="48" alt="Diegesis"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/diegesis"><b>Diegesis</b></a> - a library for interfaces you work with right on the block, with no menu screen (<a href="https://github.com/Pocky-l/diegesis">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-delight"><img src="docs/more-mods/handson_delight.png" width="48" alt="Hands-On Delight"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-delight"><b>Hands-On Delight</b></a> - cook in Farmer's Delight with your own hands, right on its blocks (<a href="https://github.com/Pocky-l/handson-delight">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-furniture"><img src="docs/more-mods/handson_furniture.png" width="48" alt="Hands-On Furniture"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-furniture"><b>Hands-On Furniture</b></a> - open MrCrayfish's fridges, cabinets and drawers by hand and put food anywhere on their shelves (<a href="https://github.com/Pocky-l/handson-furniture">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-lets-do"><img src="docs/more-mods/handson_letsdo.png" width="48" alt="Hands-On Let's Do"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-lets-do"><b>Hands-On Let's Do</b></a> - work at the Let's Do stations with your own hands, right where they stand (<a href="https://github.com/Pocky-l/handson-letsdo">source</a>)</td>
  </tr>
  <tr>
    <td width="56"><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-vanilla"><img src="docs/more-mods/handson_vanilla.png" width="48" alt="Hands-On Vanilla"></a></td>
    <td><a href="https://www.curseforge.com/minecraft/mc-mods/hands-on-vanilla"><b>Hands-On Vanilla</b></a> - craft and smelt with your own hands, right on the crafting table and the furnace, client-side (<a href="https://github.com/Pocky-l/handson-vanilla">source</a>)</td>
  </tr>
</table>

<!-- more-mods:end -->
