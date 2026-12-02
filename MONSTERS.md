# Making Monsters

Dungeon Crawl's custom monsters are plain text files (JSON). You don't need to know Java or rebuild
the mod to add one: write a file, drop it in a folder, restart the world, and it starts turning up
in the dungeon. Type `/crawl monsters` in game to see every monster the dungeon knows.

- [How monsters work](#how-monsters-work)
- [Make your first monster in 5 steps](#make-your-first-monster-in-5-steps)
- [Every field explained](#every-field-explained)
- [Abilities](#abilities)
- [Floor themes](#floor-themes)
- [Base mobs you can build on](#base-mobs-you-can-build-on)
- [Examples](#examples)
- [The plan: as many monsters as possible](#the-plan-as-many-monsters-as-possible)
- [Troubleshooting](#troubleshooting)

## How monsters work

Every monster room is filled with the floor theme's normal mobs (zombies in the Training Tunnels,
vindicators in the War Funnel and so on). About **4 in 10** of those spawns are swapped for a
custom monster: one that's allowed on that floor and theme, picked at random with its `weight`.

A custom monster is a normal Minecraft mob (its **base**) with changes on top: a name, size,
health, damage, speed, gear, permanent effects, special abilities and extra drops. The floor's
own difficulty scaling is applied first, then the monster's multipliers, so a monster with
`"health": 1.5` always has 50% more health than an ordinary mob on the same floor.

Monsters come from two places:

1. **Built in:** `src/main/resources/dungeoncrawl/monsters.json` inside the mod (11 monsters).
2. **Yours:** every `.json` file in the **`config/dungeoncrawl/monsters/`** folder of your
   Minecraft folder (or of the server). The folder, with a `README.txt`, is created the first time
   the mod runs. A monster in your folder with the same `id` as a built-in one replaces it.

## Make your first monster in 5 steps

1. **Find the folder.** Open your Minecraft folder (in the launcher: **Installations → … → Edit →
   Browse**, or on a Mac `~/Library/Application Support/minecraft`, on Windows
   `%appdata%\.minecraft`). Open `config`, then `dungeoncrawl`, then `monsters`. If it isn't there,
   start a world with the mod once.
2. **Make a file.** Create a new text file called `my_monsters.json` (any name ending in `.json`).
   On a Mac use TextEdit and choose **Format → Make Plain Text**; on Windows use Notepad.
3. **Paste this in:**

   ```json
   [
     {
       "id": "sewer_rat_king",
       "name": "Sewer Rat King",
       "base": "minecraft:silverfish",
       "minFloor": 1,
       "maxFloor": 4,
       "weight": 6,
       "scale": 2.5,
       "health": 4.0,
       "damage": 1.5,
       "color": "#a1887f",
       "abilities": ["summoner"],
       "drops": [{"item": "minecraft:string", "count": 2, "chance": 0.7}],
       "description": "A rat the size of a dog with a tiny crown. It brings friends."
     }
   ]
   ```

4. **Restart the world** (or the server). Monsters are read when the world starts.
5. **Check it loaded:** type `/crawl monsters`. Your monster should be in the list. Then go and
   meet it on floors 1 to 4. If it isn't listed, see [Troubleshooting](#troubleshooting).

One file can hold as many monsters as you like: keep adding `{ ... }` blocks inside the `[ ]`,
with a comma between them.

## Every field explained

Only `id` and `name` are required. Everything else has a sensible default.

| Field | Default | What it does |
| --- | --- | --- |
| `id` | (required) | A unique code name: lowercase, no spaces, e.g. `"frost_wraith"`. |
| `name` | (required) | The name shown above its head and in its health bar. |
| `base` | `"minecraft:zombie"` | Which Minecraft mob it's built on. Decides its model, AI and attacks. See [the list](#base-mobs-you-can-build-on). |
| `minFloor` / `maxFloor` | `1` / `18` | The floors it can appear on. |
| `themes` | `[]` (any) | Limit it to certain floor themes, e.g. `["FROSTVAULT"]`. Empty means every theme. See [Floor themes](#floor-themes). |
| `weight` | `10` | How often it's picked compared with other monsters allowed on the same floor. 20 is twice as common as 10. |
| `scale` | `1.0` | Size. `0.5` is half size, `2.0` is double. Bigger mobs are easier to hit. |
| `health` | `1.0` | Health multiplier. `2.0` = twice the health. |
| `damage` | `1.0` | Melee damage multiplier (bows and spells aren't affected). |
| `speed` | `1.0` | Movement speed multiplier. Above `1.4` gets very fast. |
| `equipment` | `{}` | Gear it wears. Slots: `mainhand`, `offhand`, `head`, `chest`, `legs`, `feet`. Values are item ids like `"minecraft:iron_axe"`. It never drops this gear. |
| `armorColor` | none | A colour like `"#4e6b2a"` for leather armour. |
| `effects` | `[]` | Permanent effects, e.g. `["minecraft:fire_resistance", "minecraft:speed"]`. |
| `abilities` | `[]` | Special powers. See [Abilities](#abilities). |
| `drops` | `[]` | Extra loot on death: `{"item": "minecraft:bone", "count": 2, "chance": 0.5}` (`chance` is 0 to 1). |
| `color` | `"#ffffff"` | The colour of its name. |
| `description` | `""` | One line shown in `/crawl monsters`. |

## Abilities

| Ability | What it does |
| --- | --- |
| `poison` | Its hits poison you for 4 seconds. |
| `burn` | Its hits set you on fire. |
| `slow` | Its hits slow you down a lot for 3 seconds. |
| `weaken` | Its hits give you Weakness for 4 seconds (you deal less damage). |
| `explode_on_death` | Blows up when it dies, hurting players within 3 blocks. |
| `summoner` | While fighting, calls in two cave spider minions every 10 seconds. Minions don't count toward clearing the room. |

The on-hit abilities only work for melee mobs (zombies, husks, vindicators, spiders and so on).

## Floor themes

Each floor has its own theme, modelled on the floors in the books. Use these codes in `themes`:

| Floor | Code | Name |
| --- | --- | --- |
| 1 | `TUNNELS` | The Training Tunnels |
| 2 | `UNDERTUNNELS` | The Lower Tunnels |
| 3 | `RED_SUN_CITY` | The Red Sun City |
| 4 | `RAIL_YARDS` | The Rail Yards |
| 5 | `FOUR_QUARTERS` | The Four Quarters |
| 6 | `OVERGROWN_CITY` | The Overgrown City |
| 7 | `GLASS_MAZE` | The Glass Maze |
| 8 | `HAUNTED_REPLICA` | The Haunted Replica |
| 9 | `WAR_FUNNEL` | The War Funnel |
| 10 | `SPEEDWAY` | The Speedway |
| 11 | `PARADE_GROUNDS` | The Parade Grounds |
| 12 | `PROVING_HALLS` | The Proving Halls |
| 13 | `ARCHIVE` | The Drowned Archive |
| 14 | `FROSTVAULT` | The Frost Vault |
| 15 | `ECHOES` | The Echoing Deep |
| 16 | `FURNACE` | The Furnace |
| 17 | `GILDED` | The Gilded Court |
| 18 | `HOLLOW` | The Hollow |

Since each theme is one floor, `"themes": ["SPEEDWAY"]` does the same as `"minFloor": 10, "maxFloor": 10`.

## Base mobs you can build on

Any Minecraft mob id works, but these behave best in the dungeon because they hunt players:

- **Melee:** `zombie`, `husk`, `drowned`, `zombie_villager`, `vindicator`, `piglin_brute`,
  `zoglin`, `hoglin`, `spider`, `cave_spider`, `silverfish`, `endermite`, `wither_skeleton`,
  `ravager`, `slime`, `magma_cube`, `warden` (very strong; use a low health multiplier).
- **Ranged:** `skeleton`, `stray`, `bogged`, `pillager`, `blaze`, `breeze`, `witch`, `ghast` (needs big rooms).
- **Spellcasters:** `evoker`, `illusioner`.
- **Flying:** `vex`, `phantom`, `bee` (bees only attack when angry, so they're poor monsters).

Write them with the `minecraft:` prefix, e.g. `"base": "minecraft:bogged"`. Passive animals
(cows, sheep) won't attack.

## Examples

**A fast glass-maze assassin:**

```json
{"id": "mirror_stalker", "name": "Mirror Stalker", "base": "minecraft:vindicator", "themes": ["GLASS_MAZE"],
 "speed": 1.3, "health": 0.8, "damage": 1.4, "effects": ["minecraft:invisibility"], "color": "#f8bbd0",
 "equipment": {"mainhand": "minecraft:iron_sword"},
 "description": "You can only see its sword."}
```

**A frost-floor tank that slows you:**

```json
{"id": "glacier_ogre", "name": "Glacier Ogre", "base": "minecraft:zombie", "themes": ["FROSTVAULT"], "weight": 5,
 "scale": 1.8, "health": 3.0, "damage": 1.5, "speed": 0.8, "abilities": ["slow"], "color": "#81d4fa",
 "equipment": {"head": "minecraft:leather_helmet", "chest": "minecraft:leather_chestplate"}, "armorColor": "#e1f5fe",
 "drops": [{"item": "minecraft:bone", "count": 3, "chance": 1.0}],
 "description": "Big, slow and cold. Don't let it catch you."}
```

**A speedway kamikaze:**

```json
{"id": "derby_bomber", "name": "Derby Bomber", "base": "minecraft:zombie", "themes": ["SPEEDWAY"],
 "scale": 0.8, "speed": 1.5, "health": 0.6, "abilities": ["explode_on_death"], "color": "#ffeb3b",
 "drops": [{"item": "minecraft:gunpowder", "count": 2, "chance": 0.9}],
 "description": "Runs straight at you and goes off when hit."}
```

## The plan: as many monsters as possible

The goal is a large, varied bestiary without anyone writing Java. Here's the plan, in stages.

**Stage 1: done in 0.7.0.** The JSON monster system above, 11 built-in monsters, six abilities,
user folder, and `/crawl monsters`.

**Stage 2: fill every floor (target: 4 to 6 monsters per floor, ~90 total).** For each floor,
read its row in the table below and write monsters that fit the books' version of that floor. A
good set per floor is: one common weak mob (weight 12+), two normal ones, one tough one (health
2+, weight 4), and one oddball with an ability. Work through it a floor at a time and test each
floor with `/crawl skip` (operators).

| Floor | Theme | Monster ideas |
| --- | --- | --- |
| 1–2 | Tunnels | goblins, rats, cockroaches (silverfish), tunnel slimes, sewer zombies |
| 3 | Red Sun City | circus performers (illusioners), strongmen (brutes), clowns, village bandits |
| 4 | Rail Yards | train robbers (pillagers), coal goblins, steam golems, rail spiders |
| 5 | Four Quarters | castle guards, knights, siege engineers, moat creatures |
| 6 | Overgrown City | hunters, jungle beasts (hoglins), vine spiders, trappers |
| 7 | Glass Maze | fairytale witches, mirror stalkers, wolves, gingerbread golems |
| 8 | Haunted Replica | ghosts (vexes), possessed furniture, poltergeists, haunted dolls |
| 9 | War Funnel | soldiers of rival factions, war beasts, standard bearers |
| 10 | Speedway | kamikaze racers, pit crews, wreck golems |
| 11 | Parade Grounds | parade floats (ravagers), marching bands, arena champions |
| 12 | Proving Halls | gods' champions, trial guardians, illusions |
| 13–18 | Deeper floors | drowned scholars, ice wraiths, echo bats, fire imps, gilded nobles, the hollow ones |

**Stage 3: more abilities** (Java, small additions to `Monsters.java`): `teleport` (blinks
behind you), `heal_allies`, `shield` (blocks the first hit), `leap`, `split_on_death` (spawns two
small copies), `steal` (takes emeralds), `web` (puts cobweb under you), `charge`. Each one is a
few lines in `onHit`, `onDeath` or a tick hook, and then every JSON monster can use it.

**Stage 4: named bosses from JSON.** Add `"role": "boss"` so district bosses and floor guardians
can also come from JSON, with phases (`"phases": [{"below": 0.5, "effects": [...], "abilities": [...]}]`).

**Stage 5: looks.** Custom skins for monsters, using a resource pack and the same `item_model`/
texture tricks the companions use, plus `"model"` for re-skinning a base mob.

### How to design a monster that's fun

1. **Start with a job.** Is it a swarm, a tank, a sniper, a trickster or a support? One job each.
2. **Pick the base** that already does that job (vindicator for a hard hitter, stray for a sniper).
3. **Change one or two numbers a lot**, not every number a little. A tiny fast goblin
   (`scale 0.7, speed 1.3, health 0.7`) feels different; `health 1.1, damage 1.1` doesn't.
4. **Give it a tell.** A colour, a helmet or a size that lets players recognise it at a glance.
5. **Reward it.** Tough or annoying monsters should drop something useful: bomb parts, bones for
   potions, spider eyes for meals.
6. **Test it** on its floor, alone and with a party, and adjust `weight` until it shows up as
   often as you want.

## Troubleshooting

- **It's not in `/crawl monsters`.** The file has a typo. Open `logs/latest.log` and search for
  `monster`: the mod says which file it couldn't read and why. Common mistakes: a missing comma
  between monsters, a comma after the last one, curly quotes from a word processor, or a missing
  `id` or `name`.
- **"unknown base".** The `base` must be a real mob id with the `minecraft:` prefix.
- **I never meet it.** Check `minFloor`/`maxFloor` and `themes`, and raise `weight`. Only about 4
  in 10 normal spawns are custom monsters, shared among all the monsters allowed there.
- **Multiplayer.** Monsters live on the server (or the host's world when playing over LAN), so put
  the files there. Friends joining don't need them.
