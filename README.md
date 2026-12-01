# Dungeon Crawl

A Minecraft: Java Edition mod (Fabric, Minecraft 26.3) that turns your world into a co-op,
timed, multi-floor dungeon crawl, in the spirit of "contestants dropped into a deadly game-show
dungeon" stories. All names, text and characters in the mod are original.

You and your friends are dropped into a dungeon ten floors deep. Every floor is a freshly
generated maze of rooms full of monsters, with a countdown running. Find the floor guardian, kill
it, and get down the stairwell before the floor collapses, while a smug announcer called the
Overseer comments on your performance.

## What's in it

- **10 floors, 5 themes** (The Cellars, The Mossworks, The Foundry, The Furnace, The Hollow).
  Floors get bigger (9 rooms up to 36) and monsters get tougher as you go down.
- **Collapse timer** on every floor, shown as a bar at the top of the screen. Anyone still on the
  floor when it hits zero is eliminated.
- **Floor guardians**: a named boss sits on the stairwell of every floor.
- **Lives and ghosts**: everyone has 3 lives. Run out and you become a spectating ghost until the
  party reaches the next floor, where you are revived with 1 life. The run ends if the whole party
  is dead at once.
- **Loot boxes** (Bronze, Silver, Gold, Platinum): right-click to open. Earned from achievements,
  level-ups, treasure rooms and guardians.
- **Achievements** with remarks from the Overseer, each paying out a loot box.
- **Crawler levels**: kills and cleared rooms give XP. Each level adds half a heart of max health
  while you are in the dungeon. Levels, stats and achievements are saved with the world.
- **Safe rooms** with a Quartermaster who sells food, gear and loot boxes for emeralds (the
  dungeon's coins). Monsters can't stay in safe rooms, and you regenerate there.
- **Built for friends**: more players means more monsters and tougher guardians, and party
  members can't hurt each other.

## Installing

You need Minecraft: Java Edition 26.3.

1. Install the **Fabric Loader** for Minecraft 26.3 with the installer from
   <https://fabricmc.net/use/installer/>. It adds a "fabric-loader-26.3" profile to the
   Minecraft Launcher.
2. Download **Fabric API** for 26.3 from <https://modrinth.com/mod/fabric-api>.
3. Put both the Fabric API jar and `dungeon-crawl-0.1.0.jar` in your `mods` folder
   (`%appdata%\.minecraft\mods` on Windows, `~/Library/Application Support/minecraft/mods` on
   Mac). Create the folder if it does not exist.
4. Start the game with the Fabric profile.

### Playing with friends

All of the mod's logic runs on the server side and it only uses vanilla blocks, items and mobs.
The player who hosts (a "Open to LAN" world or a Fabric server) needs the mod; friends who join
should be able to connect with an unmodded 26.3 game. If a friend can't connect, have them
install Fabric, Fabric API and the mod as well.

## Playing

Set the difficulty to Easy or harder, get everyone online, then run:

| Command | What it does |
| --- | --- |
| `/crawl start` | Takes everyone online into the dungeon and starts the run |
| `/crawl join` | Joins a run that is already going |
| `/crawl leave` | Leaves the run and returns you to where you were |
| `/crawl stop` | Ends the run for everyone (the player who started it, or an operator) |
| `/crawl status` | Shows the party, floors and lives |
| `/crawl stats` | Shows your level, stats and achievements |
| `/crawl box <tier>` | Operators only: gives a loot box |
| `/crawl skip` | Operators only: jumps to the next floor |

Good to know:

- You keep your normal inventory when you enter, and get a small starter kit. For a fair run,
  start a fresh world or empty your pockets first.
- You are in Adventure mode inside the dungeon (no breaking or placing blocks), and your old game
  mode and position are restored when you leave.
- When you die you drop your items as usual (unless the `keepInventory` game rule is on) and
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
(`DUNGEONCRAWL_SELFTEST=1 ./gradlew runServer --args=nogui`). A fake player clears all ten floors
and the log ends with `SELFTEST RESULT PASS` or `FAIL`.
