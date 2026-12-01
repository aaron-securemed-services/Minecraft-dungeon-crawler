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
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Per-world progress that outlives a single run, saved as JSON inside the world folder. */
public final class Store {
    public static final class PlayerData {
        public int level = 1;
        public int xp = 0;
        public int kills = 0;
        public int deaths = 0;
        public int boxesOpened = 0;
        public int roomsCleared = 0;
        public int deepestFloor = 0;
        public int wins = 0;
        public Set<String> achievements = new HashSet<>();

        /** True while the player has been moved into the dungeon and not yet sent home. */
        public boolean inDungeon = false;
        public String returnDim = null;
        public double returnX, returnY, returnZ;
        public String returnGameMode = null;

        public int xpForNextLevel() {
            return (int) (40 * Math.pow(level, 1.5)) + 20;
        }
    }

    private static final class Root {
        int runCounter = 0;
        Map<String, PlayerData> players = new HashMap<>();
    }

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
                }
            } catch (Exception e) {
                DungeonCrawl.LOG.error("Could not read {}; starting with empty progress", file, e);
            }
        }
    }

    public static void save() {
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            DungeonCrawl.LOG.error("Could not save {}", file, e);
        }
    }

    public static PlayerData get(UUID id) {
        PlayerData data = root.players.computeIfAbsent(id.toString(), k -> new PlayerData());
        if (data.achievements == null) data.achievements = new HashSet<>();
        return data;
    }

    /** Each run gets its own strip of the dungeon dimension so old floors never overlap new ones. */
    public static int nextRunIndex() {
        return root.runCounter++;
    }
}
