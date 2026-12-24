# How to Play Dungeon Crawl

You're a crawler in a dungeon eighteen floors deep. Every floor is a maze of rooms full of
monsters, and a timer counts down until the floor collapses. Kill the floor's guardian, step onto
its glowing stairwell before time runs out, and keep going down. On floor 3 you choose a **race**
and a **class**, which change your size, look, strengths and give you a **spell**. A sarcastic announcer, **the
Overseer**, comments on everything you do.

New to the mod? Do the setup in the [README's Getting started](README.md#getting-started)
first.

## Starting and leaving

| Type in chat (press **T**) | What happens |
| --- | --- |
| `/crawl solo` | You go in alone |
| `/crawl party` | You and everyone online who isn't already crawling go in together |
| `/crawl join` | Join a party crawl that's already going (`/crawl join <leader>` if there are several) |
| `/crawl leave` | Walk out. You go back to exactly where you were, in your old game mode |
| `/crawl stop` | End the crawl for everyone in it (whoever started it, or an operator) |
| `/crawl choose` | On floor 3 and deeper: show the race and class menu |
| `/crawl race <name>` / `/crawl class <name>` | Pick a race or class by typing instead of clicking |
| `/crawl spell` | Get your spell items back if you lost or dropped them |
| `/crawl stats` | Your level, stats (with buttons to spend points), skills, followers, spells and achievements |
| `/crawl stat <stat> [points]` | Spend stat points, in a start or safe room |
| `/crawl hud` | Turn the side panel on or off |
| `/crawl organize` | Merge duplicates and sort your backpack (same as the Organize hopper) |
| `/crawl alchemy` / `/crawl brew <potion>` | Brew potions (needs an Alchemy Table, in a start or safe room) |
| `/crawl workshop <sapper/armorer/kitchen>` | Use one of your safe-room tables (or just right-click it) |
| `/crawl journal` | Get your Crawler's Journal: your progress level by level and floor by floor |
| `/crawl companion` | Add, dress and remove companions who fight beside you |
| `/crawl monsters` | List every kind of monster the dungeon knows |
| `/crawl look` | Offer the custom look (3D weapons, bombs, loot boxes and sounds) again |
| `/crawl version` | Show which version of the mod is running |
| `/crawl status` | See every crawl in progress: who's in it, which floor, lives left, race and class |
| `/crawl timer` | See how long each floor lasts before it collapses (operators: `/crawl timer <percent>` to change it) |

## The goal of each floor

1. **Explore.** You arrive in the start room. Corridors lead to other rooms.
2. **Fight.** Walking into a room wakes up its monsters, and they come straight for you. Kill them
   all to **clear** the room.
3. **Find the guardian.** It's a big, named boss, usually in the room farthest from the start.
   Its health shows as a red bar at the top of the screen. It brings a few helpers.
4. **Take the stairs.** Killing the guardian turns the dark 3×3 pad in the middle of its room
   into a **glowing white pad**, with sparkles above it. Stand on it to go down to the next
   floor.

You don't have to clear every room; only the guardian is required. Clearing rooms gives you
emeralds, XP and loot, but it costs time.

### The collapse timer

The bar at the top of the screen counts down. The Overseer warns you at 1 hour, 30 and 15
minutes, 5 minutes, 1 minute and 30 seconds, and the last 10 seconds count down in red. **When it hits zero the floor collapses,
and everyone still on it is eliminated**, whatever lives they have left. That includes anyone
who is on the death screen or offline at that moment.

Floors get much bigger as you go down, and bigger floors get much more time. In the books a floor
lasts days; here it's hours, which is enough to plan: split up, scout, pick which rooms are worth
clearing, stock up in a safe room, then go for the guardian together.

| Floors | Rooms | Safe rooms | District bosses | Time |
| --- | --- | --- | --- | --- |
| 1 | 121 (11×11) | 3 | 0 | 55 minutes |
| 2 | 121 (11×11) | 3 | 4 | 55 minutes |
| 3 | 144 (12×12) | 4 | 5 | 1 h 3 min |
| 4 | 169 (13×13) | 5 | 5 | 1 h 11 min |
| 5 | 196 (14×14) | 5 | 6 | 1 h 20 min |
| 6 | 225 (15×15) | 6 | 6 | 1 h 30 min |
| 7 | 256 (16×16) | 7 | 7 | 1 h 40 min |
| 8 | 289 (17×17) | 8 | 7 | 1 h 51 min |
| 9–10 | 324 (18×18) | 9 | 8 | 2 h 3 min |
| 11 | 361 (19×19) | 9 | 8 | 2 h 15 min |
| 12 | 400 (20×20) | 10 | 9 | 2 h 28 min |
| 13 | 441 (21×21) | 11 | 9 | 2 h 42 min |
| 14 | 484 (22×22) | 12 | 10 | 2 h 56 min |
| 15 | 529 (23×23) | 12 | 10 | 3 h 11 min |
| 16 | 576 (24×24) | 12 | 11 | 3 h 27 min |
| 17 | 625 (25×25) | 12 | 11 | 3 h 43 min |
| 18 | 676 (26×26) | 12 | 12 | 4 h 0 min |

`/crawl timer` shows the times. An operator can make every floor faster or slower with
`/crawl timer <percent>` (25 to 400; 50 halves the clock, 200 doubles it). It applies to floors
built from then on.

The timer only runs while someone in the crawl is online, and it's saved when everyone leaves
(see below), so a long floor can take several evenings.

### The eighteen floors

Every floor has its own theme, modelled on the floors in the books: its own blocks, lighting,
monster mix and guardian. The first two floors are the tutorial tunnels, and their safe rooms
have a red-and-white checkered diner floor.

Floors are **huge**: rooms are 31 blocks across with 14-block ceilings, joined by 7-wide halls,
and floor 1 is already about 500 blocks across (floor 18 is over 1,100). Many rooms have a
walkway ledge round the walls. Each floor is its own world:

| Floor | Theme | What it's like | Guardian |
| --- | --- | --- | --- |
| 1 | The Training Tunnels | Rough caverns with domed rock ceilings and dripstone, rooms knocked together | Grubwick the Unwashed (zombie) |
| 2 | The Lower Tunnels | Damp, mossy tunnels; drowned join in | Old Brinegut (drowned) |
| 3 | The Red Sun City | Open-sky city blocks with houses and lamp-lit streets under a red glow; bandits, witches | The Ringmaster (illusioner) |
| 4 | The Rail Yards | Rail tracks, girders and train cars; robbers and husks | The Stationmaster (vindicator) |
| 5 | The Four Quarters | Castle, jungle and fortress quarters, plus the flooded **Sea Quarter** with a sunken submarine | Lusca, the Brood Mother (elder guardian) |
| 6 | The Hunting Grounds | A jungle-swallowed ruined city with trees: **raptor packs**, and **Hunters** who track you down | Big Tina (ravager), with Kiwi |
| 7 | The Glass Maze | Glass rooms over the void, with glass screens that make each room a small maze | The Glass Witch (witch) |
| 8 | The Haunted Replica | A grey, cobwebbed copy of a home town under an open sky | The Collector (evoker) |
| 9 | The War Funnel | Army camps with tents in two armies' colours round the guardian's fortress | The Warlord (vindicator) |
| 10 | The Speedway | Race tracks with kerbs, tyre stacks and stands; ravagers on the loose | The Derby Champion (ravager) |
| 11 | The Parade Grounds | Parade routes between stands, with floats carrying giant figures | The Parade Beast (zoglin) |
| 12 | The Proving Halls | Temple halls twice as tall, each with a dais and gold braziers | The Bored God (blaze) |
| 13 | The Drowned Archive | Bookshelf stacks lit by sea lanterns | The Head Archivist (evoker) |
| 14 | The Frost Vault | Ice pillars, blue ice and snow | The Pale Warden (stray) |
| 15 | The Echoing Deep | Sculk floors and amethyst crystals | The Howling Hush (breeze) |
| 16 | The Furnace | Magma floors, basalt columns and fire pits | The Cinder Baron (wither skeleton) |
| 17 | The Gilded Court | Gold-trimmed columns, red carpet and chandeliers | Duchess Gorehoof (zoglin) |
| 18 | The Hollow | End-stone islands with purpur pillars and chorus plants | The Hollow King (ravager) |

A floor is built a piece at a time while you play, so arriving never freezes the game.

Floors 13 to 18 haven't been written in the books yet, so those are our own.

Floors 5 and 6 follow the books most closely; see [Floors 5 and 6: water and dinosaurs](#floors-5-and-6-water-and-dinosaurs).
From floor 7 on, a floor sometimes has an **event room**: a **flooded vault** (a deep pool with
sharks, and a treasure chest when you clear it) or a **raptor nest**.

Monsters get about 25% more health and 10% more damage with every floor. Guardians get much
tougher: Grubwick has 100 health on floor 1, and the Hollow King has 780 on floor 18.

### A long dungeon: save and continue

Eighteen floors take many hours, so a crawl doesn't have to be finished in one sitting. **Close
the world (or everyone logs off) and the crawl is saved.** The next time one of its crawlers joins
the world, it carries on from the deepest floor the crawl reached, **exactly where you left it**:
the same rooms, rooms you cleared stay cleared (and their treasure chests stay), an open stairwell
stays open, and the timer carries on from where it stopped. Rooms you were halfway through fill
up with monsters again when you walk back in. You start in the floor's start room. Lives, race,
class and levels are kept; ghosts come back with 1 life. (Crawls saved by versions before 0.9.0
continue on a fresh copy of the floor with a full timer.)
`/crawl status` lists saved crawls that are waiting.

## The Crawler's Map

On every floor you get a **Crawler's Map** (if you lose it, type `/crawl map`). It starts almost
empty and **only shows the rooms your party has been in**, plus the corridors leading out of them,
so you can see which exits you haven't tried yet. Everyone in the party shares the same map, and
party members holding theirs show up on it as arrows.

| Colour | Room |
| --- | --- |
| Light blue | Start or safe room |
| Red | Monsters still in it |
| Blue | Flooded (floor 5's Sea Quarter) |
| Green | Cleared |
| Purple | The guardian's room (the stairwell pad turns gold when it opens) |

**Hold it in your off-hand** (select it and press **F**) to keep it in the corner of the screen
while you fight with your sword. Hold it in your main hand for a big view. It's taken back when
you leave the floor, and you get the next floor's map when you arrive.

![The Crawler's Map: only the rooms you have been in are drawn](docs/screens/minimap.jpg)

## Reading the screen

- **Side panel (right of the screen):** your crawler interface. It shows the floor, time left
  before collapse, rooms cleared, **how many monsters are left on the floor** (for example
  "Monsters 13 left of 31"), whether the stairs are open, your lives, mana, level and followers,
  and any stat points waiting to be spent. It gets out of the way while a trade, locker or
  crafting window is open. At the bottom it explains **whatever you're
  holding**, in short lines, so you don't have to open your inventory to read a description.
  Type **`/crawl hud`** to switch it off or back on. (F1 hides everything, as usual.) With the
  panel off, a one-line summary shows above your hotbar instead.
- **Top bar:** the floor, its theme, and time left before collapse. It turns yellow when time is
  getting short and red in the last minute.
- **Red bar** (during a boss fight): the guardian's health.
- **Experience bar:** inside the dungeon it shows your **mana** (the number is how much you have,
  the bar how full it is). Your normal Minecraft experience is put aside and given back when you
  leave.
- **Health bars over monsters:** look at a monster to see its name and health bar,
  `■■■■■■■■■■ 14`, which goes green, then yellow, then red. Elites, district bosses and guardians
  show theirs all the time. Traders' names also show when you look at them.
- **[OVERSEER] messages in chat:** warnings, jokes, recaps between floors, and news about your
  party.

## Rooms

| Room | How to spot it | What's there |
| --- | --- | --- |
| **Start room** | White quartz floor, where you arrive | A **Quartermaster** shop. You heal here, and monsters can't stay |
| **Safe room** | White quartz floor; one on the first floors, up to five on the deepest, spread along the way to the stairs | Another Quartermaster, the safe-room tables, healing, no monsters |
| **Monster room** | Stone floor, often with pillars | A pack of monsters |
| **Treasure room** | Looks like a monster room, with one extra monster | Clear it and a **chest** appears with a loot box for each player, emeralds and food |
| **Guardian room** | Dark pad in the middle | The guardian, its helpers, and the stairwell |

Standing in a start or safe room gives you **Regeneration**. Any monster that chases you in gets
sent back to its own room, so these rooms are the place to catch your breath.

## Lives, death and ghosts

**Solo:** 5 lives. Nobody can revive you, so the run ends when the last one is gone.

**Party:** 3 lives each. When you're out, you become a **ghost**: you watch in spectator mode
and can't fight. When anyone in the party reaches a new floor, every ghost comes back with 1
life. The run ends only if the whole party is dead at the same time.

**In both modes**, you get 1 life back (up to your maximum) each time the run reaches a new floor.

When you die you respawn at the start of your current floor. **You drop your items like normal
Minecraft**, so run back and pick them up, or see "Make it easier" below.

## Emeralds and the Quartermaster

Emeralds are the dungeon's money. You get them for:

- clearing a room (every player on the floor gets some),
- monsters (half of them drop one or more),
- guardians (a big pile),
- treasure chests and loot boxes.

Every start and safe room has two traders, standing either side of the middle. Right-click them
to trade.

### The Quartermaster (buy)

His stock grows the deeper you are. Armour comes as **full sets** (helmet, chestplate,
leggings and boots, each sold separately).

| Floors | Armour | Weapons | Other |
| --- | --- | --- | --- |
| all | leather and copper sets | stone, copper and iron swords, copper spear, shield, bow, crossbow | food, arrows, healing potion, golden apple, bomb parts, Lobber Bombs, Smoke Curtains, loot boxes, Locker Deeds, Bedroll, all four safe-room tables |
| 2+ | chainmail set | | Mana Draught |
| 3+ | iron set, turtle helmet | iron axe, iron spear, Power I bow, spectral arrows | splash healing, Fire Jugs |
| 4+ | Unbreaking III shield | trident | Totem of Undying |
| 5+ | diamond set | diamond sword, axe and spear, Power II bow, Multishot crossbow | strength potion, Sticky Lobbers, Gold Loot Box |
| 7+ | Protection II diamond set | | Fuse Sticks |
| 9+ | netherite helmet and boots | Sharpness III diamond sword, mace, netherite sword and spear, Loyalty trident | |
| 12+ | netherite chestplate and leggings | | Platinum Loot Box |
| 15+ | Protection III netherite chestplate | | |

Prices over 64 emeralds take two stacks in the trade window.

### The Pawnbroker (sell)

The Pawnbroker buys spare weapons, armour, golden apples and totems for about a third of what the
Quartermaster charges: for example 3 for an iron sword, 8 for a diamond sword, 11 for a diamond
chestplate. Pick a trade in his list and put the item in the slot.

### What else can I do with emeralds?

Emeralds are for these two traders. The emeralds you carry home are normal emeralds, so you can
trade them with villagers or craft an emerald block in your own world.

## Your personal space: locker and bedroll

- **Locker Deed (15 emeralds):** gives you a **personal locker with 9 slots**. It installs itself
  the moment you buy it, so it never takes up a slot in your inventory. Open it
  at the **barrel** in any start or safe room. What you put in stays there between floors, deaths
  and runs, so keep a backup weapon and armour in it. **Locker Upgrades** take it to 27 slots (40)
  and then 54 slots (90).
- **Bedroll (20 emeralds):** unpacks itself for good the moment you buy it. After that, when you die
  you respawn in the **last start or safe room you walked through** on that floor, instead of the
  start room. Pair it with the locker: die, and wake up next to your backup gear.

## Safe-room tables

In the books, crawlers buy crafting tables for their personal space, and each table gets better
as they go deeper. Here you buy them from the Quartermaster. Like the locker, a table **installs
itself** the moment you buy it (buy one twice and you get your emeralds back). You use it at its
block in **any start or safe room**: right-click the block and a **window** opens with one icon per
recipe. **Hover** over an icon to see what it does and what it needs: each part shows ✔ or ✘ and
how many you have, plus where to find the parts you're missing. **Glowing icons are ready: click
one to make it.** Nothing in the window can be taken out, so you can't lose anything by clicking.

Every table starts at **level 1** and goes up **one level every floor you clear**, to level 5.
Higher levels unlock more recipes and make what the table makes better. Your table levels are in
your Crawler's Journal.

| Table | Price | Block in safe rooms | What it does |
| --- | --- | --- | --- |
| **Alchemy Table** | 25 | brewing stand | Brews potions from monster parts (see [Alchemy](#alchemy-brewing-potions)) |
| **Sapper's Table** | 30 | fletching table | Packs bombs from parts, more per batch at higher levels, and makes **every bomb you throw 8% stronger per level** |
| **Armorer's Table** | 35 | smithing table | **Repairs** the item in your hand and **reinforces** it with an enchantment |
| **Kitchen** | 20 | smoker | Cooks monster drops into **meals that give buffs** |

### Sapper's Table

| Bombs | Parts | Table level |
| --- | --- | --- |
| Lobber Bombs | 2 gunpowder, 2 iron nuggets | 1 |
| Smoke Curtains | 1 coal, 1 paper, 1 string | 1 |
| Fire Jugs | 1 glass bottle, 1 coal, 1 gunpowder | 2 |
| Sticky Lobbers | 1 slime ball, 2 gunpowder | 3 |
| Fuse Sticks | 3 gunpowder, 1 string, 1 paper | 4 |

A batch is 2 bombs at level 1 and 2, 3 at level 3 and 4, and 4 at level 5 (one fewer for Fuse
Sticks). Packing bombs also trains Explosives Handling.

### Armorer's Table

Right-click the smithing table: the window shows every piece of armour and every weapon you're
wearing or carrying, with its durability and what reinforcing it would cost. **Left-click** an item
to reinforce it, **right-click** it to repair it.

- **Repair** fixes all the damage. It costs 3 emeralds at level 1, 2 at level 2, 1 at level 3, and
  is free from level 4.
- **Reinforce** adds one level of an enchantment: **Protection** on armour, **Sharpness** on
  swords, axes and spears, **Power** on bows, **Quick Charge** on crossbows, **Impaling** on
  tridents, **Density** on maces, **Unbreaking** on shields. The table can go as high as its own
  level (a level 3 table up to Protection III). Each level costs 6 emeralds and 3 iron nuggets
  per level: Sharpness 2 costs 12 emeralds and 6 nuggets.

### Kitchen

| Meal | Parts | Table level | What it does |
| --- | --- | --- | --- |
| Goblin Jerky | 3 rotten flesh | 1 | Good food from rotten flesh, without the sickness |
| Bone Broth | 3 bones | 1 | Regeneration and an extra heart |
| Crawler's Breakfast | 2 rotten flesh, 1 spider eye, 1 bread | 2 | Strength and Speed for a minute |
| Spicy Spider Skewer | 2 spider eyes, 1 string, 1 coal | 3 | Fire Resistance, Haste and Night Vision |
| Safe Room Feast | 4 rotten flesh, 2 bones, 1 spider eye | 4 | Resistance, Regeneration and two extra hearts for two minutes |

Meals can be eaten even when you're full, and the buffs last 25% longer per table level.

## Alchemy: brewing potions

Buy an **Alchemy Table** from the Quartermaster (25 emeralds). It sets itself up the moment you buy
it. Then right-click the **brewing stand** in any start or safe room (or type `/crawl alchemy`
while standing in one). A window opens with every potion. **Glowing potions are ready: click one
to brew it.** Hover over any potion to see what it does and what it needs (✔ or ✘ for each part,
how many you have, and which monsters drop what you're missing). The table supplies the bottles,
so you only need monster parts.

The parts come from monsters: **rotten flesh** (zombies, husks, drowned), **bones** (skeletons
and their cousins), **spider eyes and string** (spiders), **blaze powder** (blazes, on The Furnace
floors), and **gunpowder** (bomb parts and the Quartermaster).

| Potion | Parts | What it does |
| --- | --- | --- |
| Healing Potion | 3 rotten flesh | Heals 2 hearts |
| Splash Healing | 3 rotten flesh, 1 gunpowder | Thrown: heals everyone in the splash |
| Strong Healing | 4 rotten flesh, 2 bones | Heals 4 hearts |
| Regeneration | 2 spider eyes, 1 bone | Heals slowly for 45 seconds |
| Swiftness | 3 string | Faster movement for 3 minutes |
| Strength | 4 bones | More melee damage for 3 minutes |
| Night Vision | 1 spider eye, 1 coal | See in the dark |
| Fire Resistance | 1 blaze powder, 1 coal | Immune to fire |
| **Mana Draught** | 2 string, 1 spider eye | Right-click to drink: refills 15 mana at once |

Mana Draughts are also sold by the Quartermaster from floor 2.

## Bombs and crafting

Like a certain crawler in the books, you can make your own bombs. Monsters drop **bomb parts**
(gunpowder, iron nuggets, string, coal, paper, glass bottles, slime balls), and the Quartermaster
sells them too. Craft in your inventory's 2×2 grid (**E**) or at the **crafting table** in every
start and safe room. The recipes show up in the green recipe book.

| Bomb | Recipe (any order) | What it does |
| --- | --- | --- |
| **Lobber Bomb** ×2 | 2 gunpowder, 1 iron nugget, 1 string | Bursts on impact; hurts monsters within 3 blocks |
| **Smoke Curtain** ×2 | 1 gunpowder, 1 coal, 1 paper | 8-second cloud: monsters inside can't see you, slow down and lose track of you |
| **Fire Jug** | 1 glass bottle, 1 gunpowder, 1 coal, 1 string | Small blast, then the ground burns for a few seconds and sets monsters on fire |
| **Sticky Lobber** | 2 gunpowder, 1 iron nugget, 1 slime ball | Sticks to the monster it hits and blows up on it 2 seconds later |
| **Fuse Stick** | 3 gunpowder, 1 paper | 3-second fuse, then a big blast (5 blocks). Get back! |

**Throw a bomb by holding it and right-clicking.** Blasts hurt every monster in range (less at the
edge) and push them back. They don't hurt your friends, but **they can hurt you** if you're
standing too close. Bombs scale with the floor, so they stay useful deep down.

**Explosives Handling** is a skill that grows every time you throw a bomb, and faster when a bomb
gets a kill. Each level makes your bombs hit harder and a bit wider, and hurts you less. It's kept
between runs and shows in `/crawl stats`.

## Stats and mana

Every crawler has five stats, starting at 5:

| Stat | What each point does |
| --- | --- |
| **Strength** | +0.4 melee damage |
| **Constitution** | +half a heart of max health |
| **Dexterity** | faster movement and faster swings (up to a limit) |
| **Intelligence** | +2 max mana, faster mana regeneration, +3% spell power |
| **Charisma** | +5% followers from everything you do |

Every crawler level gives **3 stat points**. As in the books, points pile up until you've picked a
race and class on floor 3, and you can **only spend them while standing in a start or safe room**.
**Spend them with the mouse:** right-click the **enchanting table** in the corner of any start or
safe room (or **sneak + right-click your journal**, or type `/crawl stats`). A window opens with
your five stats: **left-click** a stat to add 1 point, **right-click** to add 5. Hover over a stat to
see what it does. You can still type `/crawl stat strength 2` if you prefer. The side panel and
your journal remind you when you have points waiting. Stats are kept between runs.

**Mana** refills over time (faster with Intelligence) and is spent on spells. You start with 15.

## Spells and spell tomes

Spells are skills, not loot: **you never drop them when you die**, and they're back in your
inventory when you respawn. Your class gives you one spell (see the class table). You can learn more from **spell tomes**,
which turn up in Silver loot boxes and better (the Quartermaster also sells the **Magic Missile**,
**Arcane Shield** and **Bulwark Dome** tomes). Right-click a tome to learn its spell for good:
from then on its spell item appears in your inventory whenever you're in the dungeon.
**You can only learn a spell if its mana cost fits in your max mana**, so a big spell may need
some Intelligence first.

Spells **level up as you use them** (a level every 10 casts, up to 10). Each level makes the spell
stronger, and from level 5 it costs a quarter less mana. `/crawl stats` lists your spells and
their levels.

| Tome spell | Mana | Recharge | What it does |
| --- | --- | --- | --- |
| **Mending** | 8 | 8 s | Heals you and every crawler within 8 blocks |
| **Blink Step** | 6 | 6 s | Teleports you up to 12 blocks straight ahead along the floor, stopping before walls and gaps |
| **Lantern** | 4 | 20 s | Lights up every monster within 32 blocks through walls; you see in the dark |
| **Dread** | 7 | 12 s | Monsters within 7 blocks panic: pushed away, slowed and weakened |
| **Frost Storm** | 12 | 10 s | Ice storm where you look: damages and slows every monster within 4 blocks |
| **Clockwork Hounds** | 18 | 45 s | Two hounds fight for you for 45 seconds (needs Intelligence 7+ to learn) |
| **Magic Missile** | 4 | 2 s | A beam of magic at the monster nearest your crosshair, up to 24 blocks. It never misses. Tome sold by the Quartermaster (20) |
| **Arcane Shield** | 12 | 30 s | You take **no damage at all** for 5 seconds, plus half a second per spell level (9.5 s at level 10). Tome sold by the Quartermaster (35) |
| **Bulwark Dome** | 15 | 40 s | A dome 5 blocks wide stands where you cast it for 8 seconds (half a second longer per spell level): monsters are pushed out, their arrows and fireballs stop at the wall, and crawlers inside take less damage. Tome sold by the Quartermaster (45) |
| **Magma Walk** | 10 | 30 s | For 10 seconds you can't burn, and every monster within 2 blocks of you catches fire and is scorched |

Class spells cost mana too: Ground Slam 8, Arrow Volley 6, Iron Skin 10, Blink Dash 4, Hex Bolt 3,
Smoke Bomb 8.

## Magic weapons

Magic weapons fire on **right-click** and are paid for with **mana**, not ammo. Each one recharges
on its own, so you can carry several and switch between them. They hit harder on deeper floors
and with more spell power (Intelligence). You find them in Silver loot boxes and better, and the
Quartermaster sells them.

| Weapon | Mana a shot | Recharge | What it does | Quartermaster |
| --- | --- | --- | --- | --- |
| **Hexbore** | 3 | 1.2 s | A magic shotgun: 7 hex pellets in a cone, up to 12 blocks. Hits hardest up close and knocks monsters back | 60, from floor 3 |
| **Ripsaw Gauntlet** | 2 | 0.8 s | A whirling saw hits every monster within 4 blocks in front of you | 55, from floor 4 |
| **Endless Quiver** | 2 | 0.7 s | A glowing bolt flies straight through every monster in a line, up to 30 blocks | 40, from floor 2 |

With the custom look on, you can see when a weapon is ready: the Hexbore's crystal goes dark, the
Ripsaw's blade blurs and the Endless Quiver's bolt disappears until it has recharged.

## Monsters: elites, district bosses and guardians

- **Elites** have a gold title (*Elite Swift*, *Armored*, *Hulking* or *Frenzied*): much more health
  and a special trait. They drop more emeralds, always drop bomb parts, and are worth more XP and
  followers. They get more common deeper down.
- **District bosses** (floor 2 and deeper; one per floor, two on big floors) are glowing, named
  mini-bosses in an ordinary monster room. Kill one and everyone on the floor gets a **Boss Box**
  and a **Stairwell Map**: a compass that points at the floor's stairwell. The map disappears when
  you leave the floor.
- **Guardians** are the floor bosses on the stairwell, as before.

### Custom monsters

Besides each floor's normal mobs, the dungeon has its own monsters: Tunnel Goblins, Goblin
Sappers that blow up when they die, Plague Shamblers that poison you, Hive Mothers that call in
spiders, Clockwork Knights and more. Type `/crawl monsters` for the full list with descriptions.
You can **make your own** without any programming: see [MONSTERS.md](MONSTERS.md).

## Companions

Each crawler can bring up to **two companions** who follow you through the dungeon and fight for
you. They can't die, and they catch up with you if they get left behind.

- A **fighter** looks like a player, carries a sword that gets better each floor, and attacks
  monsters near you.
- A **cat** follows you and casts a magic bolt at a nearby monster every few seconds.
- A **raptor** (once you've reached floor 2) runs at your side and bites monsters that get close.
  It starts knee-high and **grows every floor**, up to pony size from floor 7. Call it Mongo.

| Command | What it does |
| --- | --- |
| `/crawl companion add fighter <name>` | Add a fighter called `<name>` |
| `/crawl companion add cat <name>` | Add a cat called `<name>` |
| `/crawl companion add raptor <name>` | Add a raptor called `<name>` (from floor 2) |
| `/crawl companion skin <name> <skin>` | Change its look: a player's skin (`player:Notch`), your own picture (`texture:knight`) or a cat coat (`persian`) |
| `/crawl companion remove <name>` | Send it home |
| `/crawl companion` | List your companions |

Name them whatever you like (a fan favourite, a pet, a friend). Use quotes for names with
spaces in the skin command: `/crawl companion skin "Sir Bonk" player:Notch`. To draw your own
skins, see [SKINS.md](SKINS.md).

Companions don't earn XP or loot of their own.

## Floors 5 and 6: water and dinosaurs

These two floors follow the books' Sea quadrant and Hunting Grounds.

### Floor 5: the Sea Quarter

One quarter of the Four Quarters (the one with the guardian in it) is **flooded**. Its rooms have
pools: shallow ones you can wade, deep ones three blocks down, and islands joined by bridges. The
pools step down one block at a time, so you can always climb out.

- **Locals:** Drowned Deckhands (some with tridents), Concierge Sharks (guardians) and Spite
  Puffers (pufferfish).
- **The Akula:** one room holds a sunken submarine with its deck at floor level. Its captain is
  the quarter's district boss, guarded by Sentinel Guns. On the conning tower is the **bilge pump
  lever**: pull it and every pool in the Sea Quarter **drains** (fish flop on the floor); pull it
  again to flood it.
- **Lusca, the Brood Mother**, guards the stairs. She lives in the moat around the island in the
  middle of her room and keeps having **Octo-Shark Pups**. The stairwell pad is on the island.
- **Get ready on floor 4:** the Quartermaster sells the **Scroll of Water Breathing** (3 minutes
  of breathing underwater) and the **Belt of Buoyancy** (leggings: hold your breath much longer,
  swim much faster). You can brew **Water Breathing** at the Alchemy Table from a pufferfish and
  string. The **Chum Bomb** (rotten flesh, gunpowder, paper) makes every monster within 10 blocks
  forget you and go for the bait for 8 seconds.

### Floor 6: the Hunting Grounds

- **Raptors** hunt in packs. They're fast, they bite, and they pounce from a few blocks away.
  (Yes, they look like very large chickens. The System has a sense of humour.)
- **Hunters.** For the first **5 minutes** you're left alone (the grace period; the Overseer warns
  you a minute before it ends). After that, **Hunters** arrive every 45 seconds or so, up to a few
  at a time, and **track the nearest crawler through the corridors, room by room**. They won't go
  into a safe room; they wait outside. Each one you kill drops a **Hunter's Hand**.
- **Prize counter:** the floor 6 Quartermaster trades **3 Hunter's Hands for a Gold Prize Box**.
  The Pawnbroker pays 6 emeralds a hand.
- **Big Tina** guards the stairs, with **Kiwi**, the glowing raptor pack mother, at her side.
  Every 10 seconds Tina sings **The Recital**: anyone who can see her is slowed, made dizzy and
  pulled toward her. **Break line of sight** behind a pillar or a doorway. Kill Kiwi and Tina gets
  angrier.
- **The kind ending:** buy **I Take It All Back** from the floor 6 Quartermaster (30 emeralds) and
  **right-click Kiwi with it** during the fight. Kiwi and Tina turn back into what they were (a
  bear and her cub), the fight ends without a kill, the stairs open, and everyone gets a **Gold
  Encore Box** and the **Encore** achievement.

## Your Crawler's Journal

Everyone gets a **Crawler's Journal** (a book) when they enter. Open it (right-click) to see:

- a summary: level, XP, deepest floor, wins, kills, rooms cleared;
- your **stats**, skills and table levels;
- **level by level**: the floor you were on and the date for every level you've reached, and
  your stats at that point;
- **floor by floor**: how often you've cleared each floor, your fastest time and most kills;
- your spells and achievements.

It updates every time you open it. Lost it? `/crawl journal` gives you a new one.

## Followers and sponsors

The audience is watching. You gain **followers** for kills (double for bomb kills, triple for
elites), clearing rooms, guardians, district bosses, achievements, and even for dying (it's good
television). Charisma makes every gain bigger.

- **Follower milestones** (100, 250, 500, 1k, 2.5k, 5k, 10k, 25k, 50k, 100k) each pay out a
  **Fan Box**, getting better as you get more famous.
- From **floor 4**, a big enough audience (1k, 5k and 25k followers) attracts **sponsors**, up to
  three. Each time you reach a new floor, each sponsor may send you a **Sponsor Box**.

Followers are kept between runs.

## Loot boxes

Loot boxes come in six tiers: **Bronze, Silver, Gold, Platinum, Legendary and Celestial**, and in
different kinds (Loot, Boss, Fan, Sponsor, Achievement). The tier decides what's inside; the kind
just says where it came from.

Loot boxes look like coloured shulker boxes with a shimmer. **Hold one and right-click** to open
it. What's inside goes straight into your inventory, and chat lists each item with a one-line
explanation of what it does. Every item from a loot box or the shop also has that explanation in
its tooltip: open your inventory (**E**) and hover over it.

| Box | Where it comes from | What's inside |
| --- | --- | --- |
| **Bronze** | Early achievements, level-ups, floor 1–3 treasure | A basic weapon or armour piece, some food or a healing potion, 3–6 emeralds |
| **Silver** | Achievements, every 5th level, floor 4–8 treasure | Enchanted iron gear, a crossbow or iron armour, a golden apple or strong potion, a splash healing potion, 8–15 emeralds |
| **Gold** | Achievements, every 10th level, floor 9–12 treasure | Enchanted diamond gear, golden apples or a strength potion, sometimes a Totem of Undying, 20–31 emeralds |
| **Platinum** | Big achievements, floor 13–15 treasure | Enchanted netherite gear, a mace or a Power V bow, a Totem of Undying, golden apples, 40–63 emeralds |

| **Legendary** | Floor 16–18 treasure, deep guardians, big follower milestones | Top-enchanted netherite gear, a totem, enchanted golden apples, Fuse Sticks, lots of emeralds, always a spell tome |
| **Celestial** | Clearing the whole dungeon | Everything in a Legendary box plus more netherite armour, another totem and another tome |

Smaller boxes also sometimes hold bombs and bomb parts; Silver and better can hold spell tomes.
Guardians drop a loot box for everyone on the floor, one tier better than that floor's treasure.

## Race and class (floor 3)

When you reach **floor 3**, a menu appears in chat. **Hover over a name** to read about it and
**click** to choose. You need both a race and a class before the floor 3 stairs will take you.

- **Changing your mind:** while you're still on floor 3 you can change your race up to **2
  times** and your class up to **2 times**.
- **Locked after floor 3:** once you go down to floor 4, your race and class are fixed for the
  rest of the run. Next run you choose again.
- **Joining late:** a player who joins the party below floor 3 picks once, then it's locked.

### Races

Your race changes your **size**, gives you a **coloured title** over your head and in the player
list, a **particle trail**, dyes your leather armour in the race's colour, and changes some stats.

| Race | Size | What it does |
| --- | --- | --- |
| **Holdout** | normal | You stay as you are. Plain and dependable, and you earn 15% more XP. |
| **Stoneborn** | short | +2 hearts, +3 armour, hard to knock back, a little slower. |
| **Sprite** | tiny | Much faster, jumps higher, never takes fall damage, but 2 fewer hearts. |
| **Ogrekin** | huge | +5 hearts, +2 damage, longer reach, steps over blocks, slower. |
| **Emberkin** | normal | Immune to fire and lava, +1 damage, a trail of sparks. |
| **Shadeling** | a bit small | Sees in the dark and moves faster, but 1 fewer heart. |

### Classes and spells

Your class changes some stats, gives you **starting gear once per run**, and gives you a **spell**.
The spell is an item in your inventory: **hold it and right-click to cast**. It recharges after
each use (you'll see the cooldown on the item). If you lose it, type `/crawl spell`.

| Class | What it does | Starting gear | Spell |
| --- | --- | --- | --- |
| **Brawler** | +3 damage with anything (fists too), +2 armour | 6 cooked beef | **Ground Slam** (12 s): hurts and throws back every monster within 4 blocks |
| **Sharpshooter** | A little faster | Power II bow, 64 arrows | **Arrow Volley** (10 s): fires a fan of 5 arrows; needs no arrows |
| **Bulwark** | +4 hearts, +4 armour, hard to knock back, a little slower | Iron chestplate | **Iron Skin** (30 s): much less damage and 4 extra hearts for 8 seconds; nearby monsters attack you instead of your friends |
| **Duelist** | Swings 40% faster, moves 12% faster | Sharpness I iron sword | **Blink Dash** (6 s): dash forward; you can't be hurt for a moment |
| **Hexer** | Clearing a room heals you 3 hearts | 3 splash potions of harming, 3 of healing | **Hex Bolt** (4 s): a bolt of magic hits the first monster you look at and slows it |
| **Scavenger** | Double emeralds from cleared rooms and guardians | 16 emeralds | **Smoke Bomb** (25 s): invisible and fast for 6 seconds; nearby monsters lose track of you |

Spells get stronger the deeper you are. They only work inside the dungeon.

### Will I look different?

Yes, within what Minecraft allows without new artwork: your **size** changes (Sprites are tiny,
Ogrekin are huge), your **title** shows your race and class in colour above your head and in the
player list (Tab), you leave a **particle trail**, and your **leather armour** is dyed your race's
colour. Your skin itself stays the same. When you leave the dungeon, all of this goes back to
normal.

## Crawler levels

You earn XP for:

- **kills** (the player who lands the killing blow gets full XP; everyone else on the floor gets half),
- **clearing rooms**,
- **killing guardians** (big XP for everyone on the floor).

Deeper floors are worth more.

Each level up:

- gives you **3 stat points** to spend (see Stats and mana),
- heals you a little,
- gives you a **loot box**: Bronze, Silver every 5th level, Gold every 10th.

**Your level, stats and achievements stay with the world**, even if you die or leave. Every run
makes you stronger for the next one, so a run that goes badly still counts.

## Achievements

Each achievement is earned once per player and pays out a loot box. `/crawl stats` shows the ones
you have; the rest show as `???`.

<details>
<summary>Show all 27 achievements (spoilers)</summary>

| Achievement | How to earn it | Reward |
| --- | --- | --- |
| Showed Up | Enter the dungeon | Bronze |
| It Was Self-Defence | Kill your first monster | Bronze |
| Room Service | Clear a room | Bronze |
| Punch Drunk | Kill a monster with your bare hands | Silver |
| Pest Control | 50 kills | Silver |
| Walking Catastrophe | 250 kills | Gold |
| Middle Management Removed | Be there when a guardian dies | Silver |
| Frequent Dier | Die 5 times | Bronze |
| Ghost Story | Get revived as a ghost (party) | Bronze |
| Unboxing Enthusiast | Open 10 loot boxes | Silver |
| Clean Sweep | Clear every room on a floor | Gold |
| Places To Be | Take the stairs with more than half the timer left | Silver |
| Cutting It Close | Take the stairs with under a minute left | Gold |
| Carrying The Team | Take the stairs as the only party member still alive | Gold |
| Getting Somewhere | Reach floor 3 | Silver |
| New Me, Who Dis | Pick a race and a class | Silver |
| Second Thoughts | Change your race or class | Bronze |
| Abracadabra | Cast your first spell | Bronze |
| No Way But Down | Reach floor 5 | Gold |
| Deep End | Reach floor 9 | Platinum |
| Unlucky Thirteen | Reach floor 13 | Platinum |
| Questionable Chemistry | Brew your first potion | Bronze |
| Demolitions Expert | Reach Explosives Handling 5 | Silver |
| Under New Management | Kill a district boss | Silver |
| Internet Famous | Reach 1,000 followers | Gold |
| Brought To You By | Get a sponsor | Gold |
| Turnabout | Kill a Hunter on floor 6 | Silver |
| Encore | End Big Tina's fight with the I Take It All Back potion | Gold |
| Bilge Rat | Pull the submarine's pump lever on floor 5 | Bronze |
| Dungeon Champion | Clear floor 18 | Celestial |

</details>

## Controls you'll need

| Action | How |
| --- | --- |
| **Eat** | Select the food in your hotbar (number keys **1–9** or scroll), then **hold right-click** until you've finished eating. You can only eat when your food bar isn't full. |
| **Block with the shield** | With the shield in your off-hand (left hand), **hold right-click**. You move slowly while blocking, but arrows and hits from the front do nothing. |
| **Move an item to your off-hand** | Hold it and press **F**. |
| **Wear armour** | Press **E** to open your inventory, then **shift-click** the armour piece. |
| **Organize your inventory** | Press **E** and click the gold **Organize** hopper in the crafting output slot (top right, next to the 2x2 grid). It merges duplicate stacks, tops up what's on your hotbar, and sorts your backpack: weapons, tools, armour, spells, bombs, potions, food, loot boxes, emeralds, blocks, then everything else. Your hotbar keeps its layout. The hopper hides while you're crafting; `/crawl organize` does the same thing. |
| **Mac trackpad right-click** | Click with two fingers. To *hold* right-click, press with two fingers and keep pressing. A mouse makes fighting much easier. |

If you're holding food in your main hand, right-click eats instead of blocking, so switch back to
your sword before a fight.

## Survival tips

1. **Open your loot box first.** You earn "Showed Up" the moment you arrive, and its Bronze box
   is in your inventory. Open it before you leave the start room.
2. **Shop before you go.** The start room has a Quartermaster. Spend your starting emeralds on
   bread, and save up for a **shield** (8), the best early buy.
3. **Fight in the doorway.** Rooms are open and monsters rush you all at once. Step back into the
   corridor so they come at you one or two at a time.
4. **Use the pillars against skeletons.** Break their line of sight, then close in.
5. **Retreat to heal.** If it goes badly, run back to a start or safe room. You regenerate there,
   and monsters that follow you in get sent home.
6. **Clear the treasure rooms.** A treasure room has one extra monster and pays out a loot box per
   player.
7. **Watch the clock.** Floor 1 gives you 39 minutes; the deep floors give hours. If time is
   under 15 minutes and the guardian is still alive, stop clearing rooms and go for the guardian.
8. **Make a plan on the big floors.** They're mazes of up to 144 rooms. Split up to scout, call
   out the safe rooms, kill the district bosses (their Stairwell Map points to the stairs), and
   meet up before the guardian.
9. **Kill the guardian's helpers first,** then focus on the guardian.
10. **Keep eating.** Fighting burns hunger fast, and you only heal naturally on a full food bar.
11. **Losing still makes you stronger.** Levels carry over between runs, so each attempt gets a
    little easier.

## Better graphics

**Every floor has its own atmosphere**, with nothing extra to install: its own fog colour and
distance, water colour, torchlight tint, things drifting in the air (dust, spores, ash, snow,
embers) and background sounds and music. The Sea Quarter's water is teal and murky, the Hunting
Grounds are green and full of spores, the Frost Vault snows and the Furnace glows orange.

**For shadows, reflections and glowing light, use the one-click modpack:**
[`downloads/dungeon-crawl-0.12.0.mrpack`](downloads/dungeon-crawl-0.12.0.mrpack). It installs
Dungeon Crawl with three well-known free mods, downloaded from their official Modrinth pages:
**Sodium** (a faster game), **Iris** (runs shaders) and the **Complementary Reimagined** shader
pack, already switched on.

1. Install the free [Modrinth App](https://modrinth.com/app) (Mac and Windows) and sign in with
   your Microsoft account.
2. Drag the `.mrpack` file onto the app (or click **+** and choose **Import**). It downloads
   Minecraft 26.3, Fabric and the mods.
3. Press **Play**.

Press **K** in game to switch shaders on or off. If it's too dark or too slow, open
**Options → Video Settings → Shader Packs → Shader Pack Settings** and change the profile or
brightness. Friends can join you with or without the modpack: shaders only change what's on the
screen of the computer that has them.

![Before, with the new atmosphere, and with shaders](docs/screens/look_compare.jpg)

## Make it easier (or practise)

These need **Allow Commands** turned on for the world.

- **Keep your items when you die:** `/gamerule keep_inventory true`
- **Softer monsters:** `/difficulty easy`. The dungeon still scales them up floor by floor, but
  they hit less hard.
- **Get a loot box to try out:** `/crawl box silver` (or `bronze`, `gold`, `platinum`).
- **Skip to the next floor:** `/crawl skip`, to see the deeper themes without fighting through.
  It still needs a race and class from floor 3 on.

## Good to know

- Inside the dungeon you're in **Adventure mode**: you can't break or place blocks. You can still
  craft bombs in your inventory or at the crafting tables in safe rooms.
- You go in with your normal inventory plus a starter kit: a stone sword, a shield, a set of
  leather armour, 8 bread and 4 emeralds. The shield and armour go straight onto you if those
  slots are empty. For a fair run, use a fresh world or empty your pockets first.
- The dungeon is in its own dimension; your normal world is untouched.
- Party members can't hurt each other.
- **Potions and other things you drink or eat stack up to 16 in one slot**, like bread. Spells
  still take a slot each.
- More players means more monsters per room and tougher guardians.
- Closing the world saves the crawl. When a crawler joins again, it continues on a fresh copy of
  the deepest floor reached.
