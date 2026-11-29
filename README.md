# Reel Matcha

A server-side [Polymer](https://polymer.pb4.eu/) mod for Minecraft 26.3 that turns fishing into a
Dredge-style minigame. It was made with [Matcha Flavoured](https://modrinth.com/datapack/matcha-flavoured)
in mind, but it works without it and pairs nicely with other mods or datapacks that change fishing loot tables.

## Reeling in a catch

When you get a bite on your fish hook, a reeling minigame pops up where you have to time your right clicks to hit the green zones.

![The minigame in a lukewarm ocean. A pointer sweeps around a ring with three green zones, and a progress bar to the right is nearly full](docs/images/dial-warm-saltwater.png)

- Hit green zones to fill up the progress bar
- Miss and the progress bar will drain
- When the progress bar fills, you reel in your loot
- If the progress bar runs out, your catch will get away!

Up to 8 ticks (400ms) of rollback for players with bad connections.

## Different waters, different minigames

| Waters | Biomes | Dial |
| --- | --- | --- |
| Cold freshwater | Snowy and frozen land biomes | Two wide zones, slow pointer |
| Cool freshwater | Taigas, birch and dark forests, windswept hills | Two zones of different sizes |
| Temperate freshwater | Forests, plains, rivers, cherry groves | Three medium zones |
| Hot, wet freshwater | Jungles | Four narrow zones, fast pointer |
| Hot, dry freshwater | Deserts, savannas, badlands | One wide zone, fast pointer that reverses on every hit |
| Cold saltwater | Frozen oceans | Two zones that drift around the dial |
| Cool saltwater | Cold oceans | Three zones, pointer that speeds up and slows down |
| Temperate saltwater | Oceans, beaches | Two zones, pointer reverses on every hit |
| Warm saltwater | Lukewarm oceans | Three zones that vanish as you hit them |
| Hot saltwater | Warm oceans | Four narrow zones that vanish as you hit them, fast pointer |
| Swamps | Swamps, mangrove swamps | One wide zone that jumps after every hit |
| Caves | Dripstone and lush caves | Three narrow zones that drift |
| Sulfur caves | Sulfur caves | Two narrow zones, pointer speed swings by 70% |
| Pale garden | Pale garden | Two zones drifting against a pointer that reverses on every hit |
| Deep dark | Deep dark | One narrow zone that jumps after every hit, 15% miss penalty, faster drain |
| Default | All other biomes | 6 equidistant narrow zones |

| Swamp | Deep dark | Anywhere else |
| --- | --- | --- |
| ![The swamp dial: a single wide zone on the ring](docs/images/dial-swamp.png) | ![The deep dark dial: a single narrow zone on the ring, in a dark sculk cave](docs/images/dial-deep-dark.png) | ![The default dial off a mushroom fields shore: six narrow zones spaced evenly around the ring](docs/images/dial-default.png) |
| One wide zone that jumps after every hit | One narrow zone that jumps after every hit, with a 15% miss penalty | Six narrow zones |

I took the biome groups from Matcha Flavoured, so if you're playing with that then different loot pools will have different minigames.

## Fish stocks

If you fish in one area for too long, you won't get any more items from it.

![The action bar reads "The waters teem with life." after casting into a mangrove swamp](docs/images/waters-teeming.png)

After you fish in an area, each chunk will have a chance to replenish itself every day.

![The action bar now reads "The waters are devoid of life." and the hotbar is full of items](docs/images/waters-devoid.png)

## Installing

Add the Reel Matcha jar to your Fabric server's mods folder, with [Fabric API](https://modrinth.com/mod/fabric-api). It also works in singleplayer.

Because of how Polymer works, players need a resource pack to be able to see the minigame. They can get this in one of two ways:

- **From the server.** Follow Polymer's [Hosting Resource Packs](https://polymer.pb4.eu/latest/user/resource-pack-hosting/) guide to turn auto-hosting on.
- **From the mod.** Players may also install the mod in their client.

Requires Minecraft 26.3, Fabric Loader 0.20.1 or newer, and Java 25.

## License

CC BY-NC-SA 4.0, see `LICENSE`. Code and one texture adapted from [Reel Fishing](https://modrinth.com/mod/reel) are credited in
`THIRD_PARTY_NOTICES.md`.

## Configuration

### Input settings

`config/reel_matcha.json`

| Setting | Default | Meaning |
| --- | --- | --- |
| `missStunTicks` | `12` | How long the pointer will ignore inputs for after the player misses |
| `hitToleranceDegrees` | `4.0` | How many extra degrees around either side of a zone are counted as a hit |

### Fish stocks

Configure stock settings via a datapack in `data/reel_matcha/reel_matcha/fishing_spots.json`. Every field is optional.

| Field | Default | Range | Meaning |
| --- | --- | --- | --- |
| `radius` | `1` | 0 to 4 | The radius (in chunks) that you can deplete when fishing |
| `stock` | `1` | 0 to 64 | Max fish for a regular chunk |
| `rich_stock` | `1` | 0 to 64 | Max fish for a rich chunk |
| `rich_biomes` | `reel_matcha:rich_waters` | | Tag to denote which biomes make a chunk rich. Includes rivers and oceans by default |
| `replenish_interval` | `24000` | 1 or more | Delay (in ticks) between replenish rolls |
| `replenish_chance` | `0.3` | 0 to 1 | Chance per roll that an ordinary chunk regains one fish |
| `rich_replenish_chance` | `0.5` | 0 to 1 | Chance per roll that a rich chunk regains one fish |
| `restock_certainty` | `0.99` | 0.5 to 0.9999 | If the algorithm is at or above this certainty that a chunk will be restocked given the number of rolls it is about to do, it will immediately restock the chunk |

### Minigame Patterns

Configure minigame patterns via a datapack in `data/<namespace>/reel_matcha/fishing_pattern/<name>.json`.

```json
{
  "biomes": ["#reel_matcha:waters/swamps", "minecraft:mushroom_fields"],
  "priority": 5,
  "speed": 7,
  "zones": [
    { "angle": 0, "width": 90 },
    { "angle": 180, "width": 40 }
  ],
  "shuffle_on_hit": true,
  "hit_progress": 20
}
```

Only `zones` is required.

| Field | Default | Range | Meaning |
| --- | --- | --- | --- |
| `biomes` | everywhere | | Biome ids, or biome tags prefixed with `#` |
| `priority` | `0` | | The matching pattern with the highest priority is used |
| `speed` | `9` | 1 to 40 | Degrees the pointer moves per tick |
| `zones` | | 1 to 8 zones | Target arcs. `angle` is the center, in degrees clockwise from the top. `width` is rounded to a multiple of 10 between 10 and 350 |
| `reverse_on_hit` | `false` | | Whether the pointer changes direction after each hit |
| `shuffle_on_hit` | `false` | | Whether zones jump to a new position after each hit |
| `consume_zones` | `false` | | Whether zones vanishe once hit. They all return when the last one is hit |
| `zone_drift` | `0` | -20 to 20 | Degrees the zones rotate per tick |
| `speed_wobble` | `0` | 0 to 0.9 | How far the pointer speed swings, as a fraction of `speed` |
| `wobble_period` | `60` | 1 to 1200 | Ticks for one full swing of the pointer speed |
| `start_progress` | `30` | 1 to 99 | Percent the catch bar starts at |
| `decay` | `3` | 0 to 100 | Percent the bar loses per second once the player has pressed |
| `hit_progress` | `18` | 0 to 100 | Percent gained by a hit |
| `miss_penalty` | `10` | 0 to 100 | Percent lost by a miss |

### Biome groups

Configure biome groups via a datapack in `data/reel_matcha/tags/worldgen/biome/waters/`. To add a biome to a group, add it to the relevant matching tag:

```json
// data/reel_matcha/tags/worldgen/biome/waters/freshwater_cold.json
{
  "values": ["mymod:glacier_lake"]
}
```
