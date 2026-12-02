# How to Play Dungeon Crawl

You're a crawler in a dungeon ten floors deep. Every floor is a maze of rooms full of monsters,
and a timer counts down until the floor collapses. Kill the floor's guardian, step onto its
glowing stairwell before time runs out, and do it ten times. A sarcastic announcer, **the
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
| `/crawl status` | See every crawl in progress: who's in it, which floor, lives left |
| `/crawl stats` | Your level, kills, deaths, deepest floor and achievements |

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

The bar at the top of the screen counts down. The Overseer warns you at 5 minutes, 1 minute and
30 seconds, and the last 10 seconds count down in red. **When it hits zero the floor collapses,
and everyone still on it is eliminated**, whatever lives they have left.

Bigger floors get more time:

| Floors | Theme | Rooms | Time | Guardian |
| --- | --- | --- | --- | --- |
| 1–2 | The Cellars | 9 | 16:15 | Grubwick the Unwashed (a giant zombie) |
| 3–4 | The Mossworks | 16 | 25:00 | Mother Skitter (a giant spider) |
| 5–6 | The Foundry | 25 | 36:15 | Foreman Krull (a giant vindicator) |
| 7–8 | The Furnace | 36 | 50:00 | The Cinder Baron (a giant wither skeleton) |
| 9–10 | The Hollow | 36 | 50:00 | The Hollow King (a ravager) |

Monsters get about 25% more health and 12% more damage with every floor. Guardians get much
tougher: Grubwick has 100 health on floor 1, and the Hollow King has 460 on floor 10.

## Reading the screen

- **Top bar:** the floor, its theme, and time left before collapse. It turns yellow when time is
  getting short and red in the last minute.
- **Red bar** (during a boss fight): the guardian's health.
- **Line above your hotbar:** `Floor 3 | Rooms 4/14 | Lives 4 | Lv.6 (120/607 xp) | STAIRS OPEN`.
  That's rooms cleared out of rooms with monsters, your lives, your crawler level and XP, and
  whether the stairwell is open.
- **[OVERSEER] messages in chat:** warnings, jokes, and news about your party.

## Rooms

| Room | How to spot it | What's there |
| --- | --- | --- |
| **Start room** | White quartz floor, where you arrive | A **Quartermaster** shop. You heal here, and monsters can't stay |
| **Safe room** | White quartz floor, floors 3 and deeper (one per floor) | Another Quartermaster, healing, no monsters |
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

Right-click the **Quartermaster** in a start or safe room to trade:

| Item | Price (emeralds) | Available |
| --- | --- | --- |
| 4 bread | 2 | always |
| 4 cooked beef | 4 | always |
| 16 arrows | 4 | always |
| Potion of Healing | 6 | always |
| Shield | 8 | always |
| Bow | 10 | always |
| Golden apple | 12 | always |
| Bronze Loot Box | 15 | always |
| Silver Loot Box | 40 | always |
| Totem of Undying | 64 | floor 4 and deeper |
| Gold Loot Box | 100 | floor 5 and deeper |

## Loot boxes

Loot boxes look like coloured shulker boxes with a shimmer. **Hold one and right-click** to open
it. What's inside goes straight into your inventory.

| Box | Where it comes from | What's inside |
| --- | --- | --- |
| **Bronze** | Early achievements, level-ups, floor 1–2 treasure | A basic weapon or armour piece, some food or a healing potion, 3–6 emeralds |
| **Silver** | Achievements, every 5th level, floor 3–5 treasure | Enchanted iron gear, a crossbow or iron armour, a golden apple or strong potion, a splash healing potion, 8–15 emeralds |
| **Gold** | Achievements, every 10th level, floor 6–8 treasure | Enchanted diamond gear, golden apples or a strength potion, sometimes a Totem of Undying, 20–31 emeralds |
| **Platinum** | Big achievements, floor 9–10 treasure, winning | Enchanted netherite gear, a mace or a Power V bow, a Totem of Undying, golden apples, 40–63 emeralds |

Guardians also drop a loot box for everyone on the floor, one tier better than that floor's
treasure.

## Crawler levels

You earn XP for:

- **kills** (the player who lands the killing blow gets full XP; everyone else on the floor gets half),
- **clearing rooms**,
- **killing guardians** (big XP for everyone on the floor).

Deeper floors are worth more.

Each level up:

- adds **half a heart** of max health inside the dungeon, up to 10 extra hearts,
- heals you a little,
- gives you a **loot box**: Bronze, Silver every 5th level, Gold every 10th.

**Your level, stats and achievements stay with the world**, even if you die or leave. Every run
makes you stronger for the next one, so a run that goes badly still counts.

## Achievements

Each achievement is earned once per player and pays out a loot box. `/crawl stats` shows the ones
you have; the rest show as `???`.

<details>
<summary>Show all 18 achievements (spoilers)</summary>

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
| No Way But Down | Reach floor 5 | Gold |
| Deep End | Reach floor 8 | Platinum |
| Dungeon Champion | Clear floor 10 | Platinum |

</details>

## Controls you'll need

| Action | How |
| --- | --- |
| **Eat** | Select the food in your hotbar (number keys **1–9** or scroll), then **hold right-click** until you've finished eating. You can only eat when your food bar isn't full. |
| **Block with the shield** | With the shield in your off-hand (left hand), **hold right-click**. You move slowly while blocking, but arrows and hits from the front do nothing. |
| **Move an item to your off-hand** | Hold it and press **F**. |
| **Wear armour** | Press **E** to open your inventory, then **shift-click** the armour piece. |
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
7. **Watch the clock.** Floor 1 gives you 16 minutes. If time is under 5 minutes and the
   guardian is still alive, stop clearing rooms and go for the guardian.
8. **Kill the guardian's helpers first,** then focus on the guardian.
9. **Keep eating.** Fighting burns hunger fast, and you only heal naturally on a full food bar.
10. **Losing still makes you stronger.** Levels carry over between runs, so each attempt gets a
    little easier.

## Make it easier (or practise)

These need **Allow Commands** turned on for the world.

- **Keep your items when you die:** `/gamerule keep_inventory true`
- **Softer monsters:** `/difficulty easy`. The dungeon still scales them up floor by floor, but
  they hit less hard.
- **Get a loot box to try out:** `/crawl box silver` (or `bronze`, `gold`, `platinum`).
- **Skip to the next floor:** `/crawl skip`, to see the deeper themes without fighting through.

## Good to know

- Inside the dungeon you're in **Adventure mode**: you can't break or place blocks.
- You go in with your normal inventory plus a starter kit: a stone sword, a shield, a set of
  leather armour, 8 bread and 4 emeralds. The shield and armour go straight onto you if those
  slots are empty. For a fair run, use a fresh world or empty your pockets first.
- The dungeon is in its own dimension; your normal world is untouched.
- Party members can't hurt each other.
- More players means more monsters per room and tougher guardians.
- A crawl doesn't survive closing the world. Anyone still inside is sent home the next time they
  join.
