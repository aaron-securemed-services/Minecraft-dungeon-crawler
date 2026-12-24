# Dungeon Crawl

A Minecraft: Java Edition mod (Fabric, Minecraft 26.3) that turns your world into a co-op,
timed, multi-floor dungeon crawl, in the spirit of "contestants dropped into a deadly game-show
dungeon" stories. All names, text and characters in the mod are original.

Play it alone or with friends: you are dropped into a dungeon eighteen floors deep. Every floor is a freshly
generated maze of rooms full of monsters, with a countdown running. Find the floor guardian, kill
it, and get down the stairwell before the floor collapses, while a smug announcer called the
Overseer comments on your performance.

> **New here? Read the [Beginner's Guide](https://aaron-securemed-services.github.io/Minecraft-dungeon-crawler/)**: how to
> install it, your first crawl, and how to survive, on one easy page. (If that page doesn't open,
> the same information is in [HOW_TO_PLAY.md](HOW_TO_PLAY.md).)

## What's in it

- **New: our own look.** The magic weapons, bombs and loot boxes have their own 3D models, and the
  weapons and boxes their own sounds. Friends don't install anything: the game asks them once when
  they join, and downloads a small resource pack. It's optional; whoever says no sees normal items.
- **New: brighter floors.** Rooms and corridors are lit at walking height, so you can see where you're going.
- **New in 0.12.0: huge floors, and magic weapons.** Floors are about five times wider, with
  31-block rooms, 14-block ceilings and wide halls, and every one of the 18 floors is its own
  world: caverns, an open-sky city, rail yards, a glass maze over the void, army camps, race
  tracks, a temple, ice vaults and more. New magic weapons fire on right-click for mana: the
  **Hexbore** (a magic shotgun), the **Ripsaw Gauntlet** and the **Endless Quiver**. Two new
  spell tomes: **Bulwark Dome** and **Magma Walk**.
- **Fixed in 0.11.1: saved crawls survive closing the game.** Before, Save and Quit lost the crawl
  and you had to start again from floor 1 (your level, followers and items were kept).
- **New in 0.11.0: every floor looks different, and potions stack.** Each floor has its own
  atmosphere built in (fog, water colour, torchlight tint, drifting spores, ash or snow, ambient
  sounds and music), with no extra mods needed. A **one-click modpack**,
  [`downloads/dungeon-crawl-0.12.0.mrpack`](downloads/dungeon-crawl-0.12.0.mrpack), adds Sodium, Iris
  and the Complementary Reimagined shaders for shadows and reflections: open it in the free
  [Modrinth App](https://modrinth.com/app). Potions and other consumables now stack up to 16 per
  slot, like bread (spells still take one slot each).

  ![Before, with the new atmosphere, and with shaders](docs/screens/look_compare.jpg)
- **New in 0.10.0: floors 5 and 6 from the books.** Floor 5's **Sea Quarter** is flooded, with a
  sunken submarine whose pump lever drains it, and **Lusca** the brood mother as its guardian.
  Floor 6 is **the Hunting Grounds**: raptor packs, **Hunters** who track you through the maze
  after a grace period (bring back their hands for the prize counter), and **Big Tina**, whose
  Recital pulls you in, unless you end the fight with a potion on Kiwi. Flooded vaults and
  raptor nests turn up as event rooms deeper down, and you can bring a **raptor companion** that
  grows every floor.
- **Crawler's Map**: a map of each floor that only fills in as your party explores. Hold it in
  your off-hand as a minimap.
- **Spend stat points with the mouse**: click the enchanting table in any safe room (or sneak +
  right-click your journal) and click a stat.

- **18 floors, each with its own theme**, modelled on the floors in the books: the Training
  Tunnels, the Red Sun City, the Rail Yards, the Four Quarters, the Overgrown City, the Glass Maze,
  the Haunted Replica, the War Funnel, the Speedway, the Parade Grounds, the Proving Halls and six
  deeper floors of our own. Each has its own blocks, monsters and named guardian, and the tutorial
  floors' safe rooms have a checkered diner floor. Floors get huge as you go down (16 rooms
  on floor 1, 144 on floor 18), with hours on the clock for the deep floors, and monsters get
  tougher.
  See them: [floors 1–9](docs/floors/floors_01-09.jpg), [floors 10–18](docs/floors/floors_10-18.jpg)
  and [how big they get](docs/floors/floor_sizes_from_above.jpg).
- **Race and class on floor 3**: six races that change your size, title, particle trail and
  stats, and six classes with starting gear and a spell each. Change your mind up to twice on
  floor 3; after that it's locked for the run.
- **Save and continue**: closing the world saves the crawl, and it continues the next time one of
  its crawlers joins, on the same floor with the same rooms cleared and the clock where it stopped.
- **Collapse timer** on every floor (39 minutes on floor 1, nearly 4 hours on floor 18;
  operators can change it with `/crawl timer`), shown as a bar at the top of the screen. Anyone still on the
  floor when it hits zero is eliminated.
- **Floor guardians**: a named boss sits on the stairwell of every floor.
- **Solo mode**: `/crawl solo` sends you in alone with 5 lives. There is nobody to revive you, so
  the run is over when they are gone. You regain one life each time you reach a new floor.
- **Party mode**: `/crawl party` takes everyone along with 3 lives each. Run out and you become a
  spectating ghost until the party reaches the next floor, where you are revived with 1 life. The
  run ends if the whole party is dead at once.
- **Both at once**: every run gets its own private dungeon, so on a shared server one player can
  crawl solo while others crawl as a party, or several solo crawlers can race each other.
- **Loot boxes** in six tiers (Bronze to Celestial) and several kinds (Loot, Boss, Fan, Sponsor,
  Achievement): right-click to open. Every item explains what it does in its tooltip.
- **Bombs and crafting**: five bombs (Lobber Bomb, Smoke Curtain, Fire Jug, Sticky Lobber, Fuse
  Stick) crafted from parts monsters drop, and an Explosives Handling skill that levels up.
- **Stats, mana and spells**: five stats with 3 points per level, mana on the XP bar, spell tomes
  that teach new spells (including Magic Missile, Arcane Shield and Bulwark Dome), spells that level
  up with use, and magic weapons (Hexbore, Ripsaw Gauntlet, Endless Quiver) that fire for mana.
- **Followers and sponsors**: the audience grows as you play, paying out Fan Boxes and attracting
  sponsors who send gifts.
- **Elites and district bosses**: titled elite monsters, and named mini-bosses that drop a map to
  the stairs. Every monster shows a health bar.
- **Cheat sheet**: every spell, potion, recipe, shop item, monster and achievement in one place:
  [CHEATSHEET.md](CHEATSHEET.md), or as a spreadsheet: [docs/cheatsheet.xlsx](docs/cheatsheet.xlsx).
- **Safe-room tables**: buy a Sapper's Table (bombs, stronger blasts), an Armorer's Table (repair
  and enchant your gear), a Kitchen (buff meals from monster drops) and an Alchemy Table. Each
  levels up with every floor you clear.
- **Companions**: bring up to two companions: a fighter, a spell-casting cat or a raptor. Name them and
  give them any skin ([SKINS.md](SKINS.md)).
- **Crawler's Journal**: a book with your progress level by level and floor by floor.
- **Custom monsters**: goblins, sappers, shamblers, clockwork knights and more, defined in simple
  JSON files. Add your own without programming ([MONSTERS.md](MONSTERS.md)).
- **A bigger Quartermaster**: full armour sets from leather to netherite, and more weapons.
- **Alchemy**: buy an Alchemy Table and brew potions (healing, strength, mana and more) from
  monster parts at the brewing stand in safe rooms.
- **Personal space**: a Pawnbroker who buys your spare gear, a personal locker that keeps items
  between deaths and runs, and a bedroll so you respawn in a safe room.
- **Crawler interface**: a side panel with your floor, timer, lives, mana and followers, and a
  description of what you're holding. Toggle it with `/crawl hud`.
- **Achievements** with remarks from the Overseer, each paying out a loot box.
- **Crawler levels**: kills and cleared rooms give XP. Each level adds half a heart of max health
  while you are in the dungeon. Levels, stats and achievements are saved with the world.
- **Safe rooms** with a Quartermaster who sells food, gear and loot boxes for emeralds (the
  dungeon's coins). Monsters can't stay in safe rooms, and you regenerate there.
- **Scales with the party**: monster counts and guardian health are set for one crawler and grow
  with every extra player. Party members can't hurt each other.

## Getting started

New to mods? Follow these steps in order. It takes about 15 minutes the first time, and you only
do it once. Each friend who plays with you does the same steps on their own computer.

**You need:** Minecraft: Java Edition (the PC/Mac version from the Minecraft Launcher, not the
console or phone version), set to version **26.3**.

### Step 1: Install Java (Mac only, if asked)

The Fabric installer in step 2 is a Java program. The Minecraft Launcher brings its own Java for
the game, but not for other programs, so a Mac usually needs it installed once.

1. Find out which Mac you have: Apple menu → **About This Mac**. "Chip: Apple M…" means Apple
   Silicon; "Processor: Intel" means Intel.
2. Go to <https://adoptium.net/temurin/releases/> and choose **macOS**, **aarch64** (Apple
   Silicon) or **x64** (Intel), **JRE**, version **25**.
3. Download the **.pkg** file, open it and click through the installer.

On Windows, skip this step unless the Fabric installer asks for Java; then get the Windows
**.msi** from the same page.

### Step 2: Install Fabric

Fabric is the free mod loader that lets Minecraft run mods.

1. Open the Minecraft Launcher once and close it, so Minecraft's game folder exists.
2. Download the installer from <https://fabricmc.net/use/installer/>: **Download for Windows**
   (.exe) or, on a Mac, **Download universal jar** (.jar).
3. Open it.
   - **Mac says it can't be opened:** go to **System Settings → Privacy & Security**, scroll to
     **Security**, click **Open Anyway**, and open it again.
   - **Mac does nothing when you double-click:** right-click the file → **Open With → Jar
     Launcher**. If that isn't there, do step 1 first.
4. In the installer: **Client** tab, **Minecraft Version 26.3**, leave the loader version as it
   is and **Create profile** ticked, then click **Install**. Wait for the "installed
   successfully" message.

### Step 3: Download the two mod files

1. **Fabric API**, a helper library this mod needs. Go to
   <https://modrinth.com/mod/fabric-api>, open the **Versions** tab, filter to game version
   **26.3** and loader **Fabric**, and download the top file. Its name ends in `+26.3.jar`.
2. **Dungeon Crawl**, this mod: [`downloads/dungeon-crawl-0.12.0.jar`](downloads/dungeon-crawl-0.12.0.jar).
   On GitHub, open the file and click the download button (down arrow) at the top right of the
   file box.

Don't download the repository's green **Code → Download ZIP** button; that's the source code, not
the mod.

### Step 4: Put both files in the mods folder

1. Open Minecraft's folder:
   - **Mac:** in Finder press **Shift + Command + G**, paste
     `~/Library/Application Support/minecraft` and press Return.
   - **Windows:** press **Windows + R**, paste `%appdata%\.minecraft` and press Enter.
2. Open the **`mods`** folder. If there isn't one, create a new folder named exactly `mods`.
3. Drag in the two `.jar` files from step 3. Nothing else goes in there: not the Fabric
   installer, and not a source-code folder.

### Step 5: Start the game with Fabric

1. In the Minecraft Launcher, choose **Minecraft: Java Edition**.
2. In the version picker next to the green **Play** button, choose **fabric-loader-26.3**.
3. Click **Play**. If the launcher warns that it's modded, tick the box and click **Play** again.
4. The bottom-left of the title screen should read **Minecraft 26.3 (Modded)**.

### Step 6: Make a world and check the mod

1. **Singleplayer → Create New World**. Game Mode **Survival**, Difficulty **Normal** (not
   Peaceful: the dungeon needs monsters), and turn **Allow Commands** on.
2. Once you're in the world, press **T** and type `/crawl`. A purple **Dungeon Crawl** heading
   with a list of commands means everything works.
3. Type `/crawl solo` to start your first crawl.

Read [HOW_TO_PLAY.md](HOW_TO_PLAY.md) next: it explains the rules, the floors, loot and how to
survive.

### Playing with friends

#### In the same house (same Wi-Fi)

Everyone on the same home network can play together with no server and nothing extra to buy.
One computer hosts the world and the others join it. Macs and Windows PCs can mix freely.

**Before you start**

- **Each player needs their own Minecraft: Java Edition account.** One account can't be signed in
  on two computers at the same time.
- **All computers must be on the same Wi-Fi**, not a guest network.
- **Pick the fastest computer as the host.** It runs the dungeon for everyone.

**1. Set up every computer**

Each computer does steps 1 to 5 above. The differences between Mac and Windows:

| | Mac | Windows |
| --- | --- | --- |
| Java (step 1) | Install from adoptium.net: **aarch64** for Apple M-chip Macs, **x64** for Intel | Usually not needed; install only if the Fabric installer asks |
| Fabric installer (step 2) | **Download universal jar** | **Download for Windows** (.exe) |
| Mods folder (step 4) | Finder → **Shift + Command + G** → `~/Library/Application Support/minecraft/mods` | **Windows + R** → `%appdata%\.minecraft\mods` |
| What goes in `mods` | the Fabric API `.jar` and `dungeon-crawl-0.12.0.jar` | the same two files |

**Every computer must have exactly the same files in `mods`, including the same Dungeon Crawl
version**, or players can't join. The easiest way is to copy the two `.jar` files from the host's
`mods` folder to the others with AirDrop, a USB stick or a shared folder.

Each player then starts the game with **fabric-loader-26.3** and checks that the title screen
says **Minecraft 26.3 (Modded)** in the bottom-left corner.

**2. The host opens the world**

1. Open the world in **Singleplayer**. Make sure its difficulty isn't Peaceful.
2. Press **Esc → Open to LAN**.
3. Turn **Allow Commands** on and click **Start LAN World**.
4. If the computer asks whether Java may accept incoming network connections, click **Allow**.
   On Windows, tick **Private networks** and click **Allow**. If you deny it, nobody can join.
5. Chat shows a message like *Local game hosted on port 51234*. Note the number.

**3. Everyone else joins**

1. On the title screen, click **Multiplayer**.
2. After a few seconds, a **LAN World** entry with the host's name appears at the bottom of the
   list. Double-click it.
3. If it doesn't appear, click **Direct Connection** and type the host's IP address, a colon and
   the port, for example `192.168.1.23:51234`. To find the host's IP address:
   - **Mac:** **System Settings → Wi-Fi → Details…** next to the network → **IP Address**.
   - **Windows:** **Settings → Network & internet → Wi-Fi →** the network's properties →
     **IPv4 address**.

**4. Start the crawl together**

Once everyone is standing in the world, one player (usually the host) types `/crawl party`, and
everyone who isn't already in a crawl goes into the same dungeon. Anyone who joins later, or
dropped out, types `/crawl join`. When you're done, `/crawl leave` sends a player home, or
`/crawl stop` from the player who started it ends the crawl for everyone.

Party crawls give each player 3 lives. A player who runs out becomes a ghost and comes back on the
next floor, and the run only ends if everyone is dead at once. Monsters and guardians get tougher
for every extra player, and party members can't hurt each other.

**If players can't connect**

| Problem | Fix |
| --- | --- |
| "Incompatible mods" or a version error when joining | That computer's `mods` folder doesn't match the host's. Compare the file names and copy the host's files over. |
| The LAN world never shows up, and Direct Connection fails | Check everyone is on the same Wi-Fi (not a guest network). On a Mac host, check **System Settings → Network → Firewall** isn't blocking Java; on a Windows host, allow Java through **Windows Security → Firewall & network protection → Allow an app through firewall**. |
| "Failed to log in" or "Invalid session" | Each player needs their own Minecraft account signed in to the launcher. |

#### From different houses

Open to LAN doesn't reach across the internet. You have three options:

- **A free "LAN over the internet" mod**, such as e4mc or Essential, which gives the host an
  address to send to friends. Check on Modrinth that it has a version for 26.3, and put it in
  every player's `mods` folder. This hasn't been tested with Dungeon Crawl yet.
- **A paid Minecraft server host that offers Fabric.** Upload Fabric API and this mod to the
  server's `mods` folder.
- **A computer at home running a server**, with port forwarding set up on the router.

Minecraft Realms can't be used: Java Edition Realms don't run Fabric mods. [REALMS.md](REALMS.md)
explains what it would take, and the always-on alternatives with prices.

#### Do friends need the mod installed?

No. The mod runs on the host's side and only uses normal Minecraft blocks, items and monsters, so
friends can join with plain Minecraft 26.3. When they join, the game asks whether to download the
**custom look** (3D weapons, bombs, loot boxes and sounds, about 300 KB from this GitHub page):
click **Yes**. Anyone who clicks **No** can still play and sees normal Minecraft items instead.

Changed your mind? Type `/crawl look`. If nothing pops up, go to **Multiplayer**, select the
server, click **Edit**, set **Server Resource Packs** to **Prompt**, and join again.

### Something went wrong?

| Problem | Fix |
| --- | --- |
| No **fabric-loader-26.3** in the launcher's version picker | Close and reopen the launcher. Still missing: run the Fabric installer again and click Install. |
| The game crashes on start | Check the `mods` folder holds exactly the two `.jar` files, and that the Fabric API file ends in `+26.3.jar`. |
| `/crawl` says "Unknown command" | The game was started without Fabric, or the mod isn't in `mods`. Go back to steps 4 and 5. |
| `/crawl solo` says the dungeon needs monsters | The world is on Peaceful. Change it in **Options → Difficulty**, or type `/difficulty normal`. |

## Commands

Set the difficulty to Easy or harder, then pick a mode. [HOW_TO_PLAY.md](HOW_TO_PLAY.md) has
the full player guide.

| Command | What it does |
| --- | --- |
| `/crawl solo` | Starts a run for you alone |
| `/crawl party` | Starts a run with you and everyone online who is not already in one (`/crawl start` does the same) |
| `/crawl join [player]` | Joins a party run that is already going; name its leader if there is more than one |
| `/crawl leave` | Leaves your run and returns you to where you were |
| `/crawl stop` | Ends your run for everyone in it (the player who started it, or an operator) |
| `/crawl choose` | On floor 3 and deeper: shows the race and class menu |
| `/crawl race <name>` / `/crawl class <name>` | Picks a race or class by name |
| `/crawl spell` | Gives you your spell items again if you lost them |
| `/crawl stats` | Shows your level, stats (with buttons to spend points), skills, followers, spells and achievements |
| `/crawl stat <stat> [points]` | Spends stat points, in a start or safe room |
| `/crawl hud` | Turns the side panel on or off |
| `/crawl organize` | Merges duplicates and sorts your backpack (or click the Organize hopper in your inventory's crafting slot) |
| `/crawl alchemy` / `/crawl brew <potion>` | Brews potions (needs an Alchemy Table, in a start or safe room) |
| `/crawl workshop <sapper/armorer/kitchen>` | Uses one of your safe-room tables (or right-click its block in a safe room) |
| `/crawl journal` | Gives you your Crawler's Journal |
| `/crawl companion [add/skin/remove]` | Lists, adds, dresses or removes your companions |
| `/crawl monsters` | Lists every custom monster the dungeon knows |
| `/crawl look` | Offers the custom look (3D weapons, bombs, loot boxes and sounds) again, if you said no when you joined |
| `/crawl version` | Shows which version of the mod is running |
| `/crawl status` | Shows every run in progress (and saved runs waiting to continue) |
| `/crawl box <tier>` | Operators only: gives a loot box |
| `/crawl skip` | Operators only: jumps to the next floor |

Good to know:

- You keep your normal inventory when you enter, and get a small starter kit. For a fair run,
  start a fresh world or empty your pockets first.
- You are in Adventure mode inside the dungeon (no breaking or placing blocks), and your old game
  mode and position are restored when you leave.
- When you die you drop your items as usual (unless the `keep_inventory` game rule is on) and
  respawn at the start of your floor.
- The dungeon lives in its own dimension, so your overworld is untouched.
- Closing the world, or everyone logging off, saves the run. It continues on a fresh copy of its
  deepest floor when one of its crawlers joins again.

## Building from source

Requires JDK 25.

```
./gradlew build
```

The mod jar is written to `build/libs/`. If Maven Central answers with "429 Too Many Requests",
run the build again with `--max-workers=1`.

There is an automated playthrough for development: accept the Minecraft EULA in `run/eula.txt`,
then start a test server with the environment variable `DUNGEONCRAWL_SELFTEST=1`
(`DUNGEONCRAWL_SELFTEST=1 ./gradlew runServer --args=nogui`). A fake player clears all eighteen floors,
then solo and party scenarios are run with a second fake player, and the log ends with
`SELFTEST RESULT PASS` or `FAIL`.

There is also a screenshot tour for checking how things look in a real game window. Start the game
client with `DUNGEONCRAWL_DEMO=1` and `--quickPlaySingleplayer <world>`: the first player to join is
walked through the side panel, both traders, the locker, the alchemy menu, monster health bars, the
race and class menu and the stats sheet, and the log prints `DEMO SHOT <name>` whenever a scene is
ready to capture. On a headless Linux machine this works under Xvfb with Mesa's software drivers.

The custom look (models, textures, sounds) is drawn by a script, `tools/make_look.py`. After changing
it, run `python3 tools/make_look.py <minecraft-client.jar>` (needs `numpy`, `Pillow` and `ffmpeg`; Loom
keeps the jar at `~/.gradle/caches/fabric-loom/26.3/minecraft-client.jar`). It rewrites the assets, the
resource pack in `downloads/look/` and its checksum. Servers point players at the pack on the `main`
branch, so **raise `LOOK_VERSION` in the script for every change after a release, and never edit or
delete a pack that's already there**. `DUNGEONCRAWL_DEMO=look` tours the look, and `DUNGEONCRAWL_LOOK_URL`
points a test server at a pack that isn't online yet.

The cheat sheet is generated from the mod's data. After changing spells, recipes, the shop or
monsters, regenerate it: start a server with `DUNGEONCRAWL_CHEATSHEET=1`
(`DUNGEONCRAWL_CHEATSHEET=1 ./gradlew runServer --args=nogui`), which writes
`run/cheatsheet/CHEATSHEET.md` and `run/cheatsheet/cheatsheet.json` and stops. Copy the Markdown
file to `CHEATSHEET.md` and build the spreadsheet with
`python3 tools/cheatsheet_xlsx.py run/cheatsheet/cheatsheet.json docs/cheatsheet.xlsx` (needs `openpyxl`).
