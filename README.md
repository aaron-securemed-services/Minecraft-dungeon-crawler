# Dungeon Crawl

A Minecraft: Java Edition mod (Fabric, Minecraft 26.3) that turns your world into a co-op,
timed, multi-floor dungeon crawl, in the spirit of "contestants dropped into a deadly game-show
dungeon" stories. All names, text and characters in the mod are original.

Play it alone or with friends: you are dropped into a dungeon ten floors deep. Every floor is a freshly
generated maze of rooms full of monsters, with a countdown running. Find the floor guardian, kill
it, and get down the stairwell before the floor collapses, while a smug announcer called the
Overseer comments on your performance.

## What's in it

- **10 floors, 5 themes** (The Cellars, The Mossworks, The Foundry, The Furnace, The Hollow).
  Floors get bigger (9 rooms up to 36) and monsters get tougher as you go down.
- **Collapse timer** on every floor, shown as a bar at the top of the screen. Anyone still on the
  floor when it hits zero is eliminated.
- **Floor guardians**: a named boss sits on the stairwell of every floor.
- **Solo mode**: `/crawl solo` sends you in alone with 5 lives. There is nobody to revive you, so
  the run is over when they are gone. You regain one life each time you reach a new floor.
- **Party mode**: `/crawl party` takes everyone along with 3 lives each. Run out and you become a
  spectating ghost until the party reaches the next floor, where you are revived with 1 life. The
  run ends if the whole party is dead at once.
- **Both at once**: every run gets its own private dungeon, so on a shared server one player can
  crawl solo while others crawl as a party, or several solo crawlers can race each other.
- **Loot boxes** (Bronze, Silver, Gold, Platinum): right-click to open. Earned from achievements,
  level-ups, treasure rooms and guardians.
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
2. **Dungeon Crawl**, this mod: [`downloads/dungeon-crawl-0.2.0.jar`](downloads/dungeon-crawl-0.2.0.jar).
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

Every friend installs the same things (steps 1 to 5). Then:

- **On the same Wi-Fi:** the host opens their world, presses **Esc → Open to LAN**, turns
  **Allow Commands** on and clicks **Start LAN World**. Friends choose **Multiplayer** on the
  title screen; the world shows up in the list after a few seconds.
- **From different houses:** Open to LAN doesn't reach across the internet. You need a Minecraft
  server running Fabric 26.3 with Fabric API and this mod in its `mods` folder (a paid Minecraft
  server host works, as does a spare computer with port forwarding).

Once everyone is in the world, one player types `/crawl party` and everyone who isn't already in a
crawl comes along. Anyone who joins the world later types `/crawl join`.

The mod runs on the host's side and only uses normal Minecraft blocks, items and monsters, so in
theory friends could join without installing it. That hasn't been tested, so installing it on
every computer is the safe choice.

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
| `/crawl status` | Shows every run in progress with its players, floors and lives |
| `/crawl stats` | Shows your level, stats and achievements |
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
- A run does not survive a server or world restart; anyone left inside is sent home when they
  next join.

## Building from source

Requires JDK 25.

```
./gradlew build
```

The mod jar is written to `build/libs/`. If Maven Central answers with "429 Too Many Requests",
run the build again with `--max-workers=1`.

There is an automated playthrough for development: accept the Minecraft EULA in `run/eula.txt`,
then start a test server with the environment variable `DUNGEONCRAWL_SELFTEST=1`
(`DUNGEONCRAWL_SELFTEST=1 ./gradlew runServer --args=nogui`). A fake player clears all ten floors,
then solo and party scenarios are run with a second fake player, and the log ends with
`SELFTEST RESULT PASS` or `FAIL`.
