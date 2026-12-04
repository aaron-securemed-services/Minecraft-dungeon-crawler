package dungeoncrawl;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** Per-world progress that outlives a single run, saved as JSON inside the world folder. */
public final class Store {
    public static final class PlayerData {
        public int level = 1;
        public int xp = 0;
        public int kills = 0;
        public int huntersKilled = 0;
        public int deaths = 0;
        public int boxesOpened = 0;
        public int roomsCleared = 0;
        public int deepestFloor = 0;
        public int wins = 0;
        public Set<String> achievements = new HashSet<>();

        /** Stat points spent on each stat, on top of the base of 5. Points come from levels: 3 per level. */
        public int str, con, dex, intel, cha;
        /** Audience size. Milestones pay out fan boxes; big audiences attract sponsors. */
        public int followers;
        public int fanMilestones;
        public List<String> sponsors = new ArrayList<>();
        /** Spells learned from tomes, kept between runs, and how often each spell has been cast. */
        public Set<String> learnedSpells = new HashSet<>();
        public Map<String, Integer> spellCasts = new HashMap<>();
        /** Personal locker in safe rooms: slots owned (0 = none) and contents as saved item text. */
        public int lockerSize;
        public List<String> locker = new ArrayList<>();
        public boolean bedroll;
        /** Owns an Alchemy Table: can brew potions at the brewing stand in safe rooms. */
        public boolean alchemy;
        public int potionsBrewed;
        /** Safe-room tables you own (sapper, armorer, kitchen) and their level, 1 to 5. */
        public Map<String, Integer> tables = new HashMap<>();
        public int tableUses;
        /** Show the side panel in the dungeon. */
        public boolean hud = true;

        /** Explosives Handling skill experience. */
        public int explosivesXp;

        /** Companions that fight alongside you in the dungeon. */
        public List<CompanionDef> companions = new ArrayList<>();

        /** When each crawler level was reached, for the journal. */
        public List<LevelUp> levelHistory = new ArrayList<>();
        /** Best results per floor number, for the journal. */
        public Map<String, FloorRecord> floorRecords = new HashMap<>();

        /** Vanilla experience, set aside while the XP bar shows mana. */
        public int returnXpLevel;
        public float returnXpProgress;
        public int returnXpTotal;

        public int spentPoints() {
            return str + con + dex + intel + cha;
        }

        public int unspentPoints() {
            return Math.max(0, 3 * (level - 1) - spentPoints());
        }

        public int explosivesLevel() {
            return Math.min(15, 1 + (int) Math.sqrt(explosivesXp / 6.0));
        }

        /** True while the player has been moved into the dungeon and not yet sent home. */
        public boolean inDungeon = false;
        public String returnDim = null;
        public double returnX, returnY, returnZ;
        public String returnGameMode = null;

        public int xpForNextLevel() {
            return (int) (40 * Math.pow(level, 1.5)) + 20;
        }
    }

    /** A companion: what kind, its name, and its look (see SKINS.md). */
    public static final class CompanionDef {
        public String type;
        public String name;
        public String skin = "";
    }

    public static final class LevelUp {
        public int level;
        public int floor;
        public String date;
        public int str, con, dex, intel, cha;
    }

    public static final class FloorRecord {
        public int timesCleared;
        public int bestSeconds;
        public int mostKills;
    }

    /** A crawler's place in a paused run. */
    public static final class SavedMember {
        public String id;
        public String name;
        public int lives;
        public boolean ghost;
        public int kills;
        public String race;
        public String cls;
        public int raceChanges;
        public int classChanges;
        public boolean kitGiven;
    }

    /** A run that was going when the world closed or everyone logged off, kept so it can carry on later. */
    public static final class SavedRun {
        public boolean solo;
        public String leader;
        public String leaderName;
        public int deepest;
        public List<SavedMember> members = new ArrayList<>();
        /** Where this run's strip of the dungeon is, so a resumed run comes back to the same floor. 0.9.0+. */
        public Integer index;
        public int slots;
        /** The deepest floor as it was left: layout seed, timer, which rooms are done. Null in older saves. */
        public SavedFloor floor;
    }

    /** A floor's progress, so a long floor isn't lost when everyone logs off. */
    public static final class SavedFloor {
        public int number;
        public int slot;
        public long seed;
        public int ticksLeft;
        public int totalTicks;
        public boolean stairsOpen;
        public int monstersKilled;
        public int deaths;
        /** One entry per room, row by row: how many monsters it holds and whether it is done. */
        public List<Integer> planned = new ArrayList<>();
        public List<Boolean> cleared = new ArrayList<>();
        /** Which rooms the party has found, for the Crawler's Map. */
        public List<Boolean> seen = new ArrayList<>();
    }

    private static final class Root {
        int runCounter = 0;
        /** Collapse timer as a percentage of normal, set by an operator with /crawl timer. */
        int timerPercent = 100;
        Map<String, PlayerData> players = new HashMap<>();
        List<SavedRun> savedRuns = new ArrayList<>();
    }

    /** Supplies the runs to write on every save: paused ones plus a snapshot of each active one. */
    public static Supplier<List<SavedRun>> runs = List::of;
    /** Lets other parts write their live state into player data just before a save. */
    public static Runnable beforeSave = () -> {};

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Root root = new Root();
    private static Path file;

    private Store() {}

    public static void load(MinecraftServer server) {
        file = server.getWorldPath(LevelResource.ROOT).resolve("dungeoncrawl").resolve("progress.json");
        root = new Root();
        if (Files.isRegularFile(file)) {
            try {
                Root loaded = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Root.class);
                if (loaded != null) {
                    root = loaded;
                    if (root.players == null) root.players = new HashMap<>();
                    if (root.savedRuns == null) root.savedRuns = new ArrayList<>();
                }
            } catch (Exception e) {
                DungeonCrawl.LOG.error("Could not read {}; starting with empty progress", file, e);
            }
        }
    }

    public static void save() {
        if (file == null) return;
        try {
            beforeSave.run();
            root.savedRuns = new ArrayList<>(runs.get());
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            DungeonCrawl.LOG.error("Could not save {}", file, e);
        }
    }

    /** The runs that were saved last time; read once when the world opens. */
    public static List<SavedRun> savedRuns() {
        return new ArrayList<>(root.savedRuns);
    }

    public static PlayerData get(UUID id) {
        PlayerData data = root.players.computeIfAbsent(id.toString(), k -> new PlayerData());
        if (data.achievements == null) data.achievements = new HashSet<>();
        if (data.sponsors == null) data.sponsors = new ArrayList<>();
        if (data.learnedSpells == null) data.learnedSpells = new HashSet<>();
        if (data.spellCasts == null) data.spellCasts = new HashMap<>();
        if (data.locker == null) data.locker = new ArrayList<>();
        if (data.levelHistory == null) data.levelHistory = new ArrayList<>();
        if (data.companions == null) data.companions = new ArrayList<>();
        if (data.floorRecords == null) data.floorRecords = new HashMap<>();
        if (data.tables == null) data.tables = new HashMap<>();
        return data;
    }

    /** Each run gets its own strip of the dungeon dimension so old floors never overlap new ones. */
    public static int timerPercent() {
        return root.timerPercent <= 0 ? 100 : root.timerPercent;
    }

    public static void setTimerPercent(int percent) {
        root.timerPercent = percent;
        save();
    }

    public static int nextRunIndex() {
        return root.runCounter++;
    }
}
