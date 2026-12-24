package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** One level of the dungeon: a grid of rooms joined by corridors, a countdown, and a guardian on the stairs. */
public final class Floor {
    /** Distance between the corners of neighbouring rooms. */
    static final int CELL = 45;
    /** Outer width of a room, walls included. */
    static final int ROOM = 33;
    static final int MID = ROOM / 2;
    /** Y of the floor blocks; players stand one above. */
    static final int BASE_Y = 64;
    /** Clear height inside a room and inside a corridor. */
    static final int ROOM_HEIGHT = 14;
    static final int HALL_HEIGHT = 7;
    /** Half the inside width of a corridor: corridors are 7 blocks wide inside. */
    static final int HALL_HALF = 3;
    /** Height of the walkway that runs round the walls of bigger fight rooms. */
    static final int LEDGE_Y = 6;
    public static final String MOB_TAG = "dungeoncrawl_mob";

    public enum RoomType { START, SAFE, MONSTER, TREASURE, BOSS }

    public final class Room {
        final int cx, cz;
        final BlockPos min;
        RoomType type = RoomType.MONSTER;
        boolean activated;
        boolean cleared;
        /** A room with a district boss: a named mini-boss that carries a map to the stairs. */
        boolean district;
        /** How many monsters this room will hold, decided when the floor is made so the total is known. */
        int planned;
        /** Someone from the party has stood in it, so it shows on the Crawler's Map. */
        boolean seen;
        /** Part of Floor 5's flooded Sea Quarter. */
        boolean sea;
        /** Pool style (see {@link Wilds}), 0 for a dry room. */
        int pool;
        /** Event room kind on deeper floors (see {@link Wilds}), 0 for none. */
        int event;
        /** Has the raised walkway round its walls. */
        boolean ledge;
        final Set<UUID> mobs = new HashSet<>();

        Room(int cx, int cz) {
            this.cx = cx;
            this.cz = cz;
            this.min = origin.offset(cx * CELL, 0, cz * CELL);
        }

        BlockPos center() {
            return min.offset(MID, 1, MID);
        }

        boolean isHaven() {
            return type == RoomType.START || type == RoomType.SAFE;
        }

        boolean isCombat() {
            return !isHaven();
        }
    }

    public final Run run;
    public final int number;
    public final Theme theme;
    final ServerLevel level;
    final BlockPos origin;
    final int grid;
    final Room[][] rooms;
    final boolean[][] east;
    final boolean[][] south;
    /** Corridors that are instead knocked through full width, joining two rooms into one cavern (cave floors). */
    final boolean[][] openEast, openSouth;
    Room start;
    Room bossRoom;

    public final int totalTicks;
    public int ticksLeft;
    public boolean closed;
    public boolean stairsOpen;
    int age;

    private final ServerBossEvent timerBar;
    ServerBossEvent bossBar;
    UUID bossId;
    final Map<UUID, Room> mobRooms = new HashMap<>();
    final List<UUID> traders = new ArrayList<>();
    final RandomSource rng;
    /** Monsters that belong to no room's count: roaming Hunters and Lusca's pups, with the room they started in. */
    final Map<UUID, Room> extras = new HashMap<>();
    UUID kiwiId;
    /** The Crawler's Map for this floor, and a fingerprint of what it last showed. */
    net.minecraft.world.level.saveddata.maps.MapId mapId;
    int mapState;
    boolean drained;
    boolean seaAnnounced;
    int huntersSpawned;

    /** Tag on every monster and trader this floor object spawned; anything tagged by an older copy is cleared away. */
    public static final String GEN_PREFIX = "dcgen_";
    public final String genTag = GEN_PREFIX + Long.toHexString(RandomSource.create().nextLong());
    final int slot;
    final long seed;

    /** Rooms per side: 4x4 on floor 1, one more every two floors, up to 12x12 (144 rooms) on floors 17 and 18. */
    public static int gridFor(int number) {
        // Five times wider than the old 4-to-12 grid of small rooms: 11 by 11 big rooms on floor 1
        // (about 500 blocks across) up to 26 by 26 on floor 18 (about 1,170 blocks).
        return Math.min(11 + (number - 1) * 15 / 17, 26);
    }

    /** Room for the widest floor plus a margin, so neighbouring floors never touch. */
    static final int SPACING = 2048;

    /**
     * Seconds before a floor collapses: 15 minutes plus 20 seconds a room, scaled by /crawl timer.
     * About 55 minutes on floor 1, two and a half hours around floor 10 and about four hours on floor 18.
     */
    public static int secondsFor(int number) {
        int grid = gridFor(number);
        return (int) ((15 * 60 + grid * grid * 20) * (Store.timerPercent() / 100.0));
    }

    public Floor(Run run, int number) {
        this(run, number, null);
    }

    /** With {@code saved}, rebuilds the floor object exactly as it was left: same place, same rooms, same timer. */
    public Floor(Run run, int number, Store.SavedFloor saved) {
        this.run = run;
        this.number = number;
        this.theme = Theme.forFloor(number);
        this.level = run.level;
        this.seed = saved != null ? saved.seed : RandomSource.create().nextLong();
        this.rng = RandomSource.create(seed);
        this.grid = gridFor(number);
        // Every floor this run builds gets its own patch of ground, even a rebuilt one, so leftovers of an
        // old floor (blocks or monsters in unloaded chunks) can never turn up inside a new one.
        this.slot = saved != null ? saved.slot : run.nextSlot();
        this.origin = new BlockPos(slot * SPACING, BASE_Y, run.index * SPACING);
        this.rooms = new Room[grid][grid];
        this.east = new boolean[grid][grid];
        this.south = new boolean[grid][grid];
        this.openEast = new boolean[grid][grid];
        this.openSouth = new boolean[grid][grid];
        for (int x = 0; x < grid; x++) for (int z = 0; z < grid; z++) rooms[x][z] = new Room(x, z);

        layout();
        boolean resumed = saved != null && saved.planned.size() == grid * grid;
        if (resumed) {
            restore(saved);
        } else {
            build();
        }

        this.totalTicks = resumed ? saved.totalTicks : secondsFor(number) * 20;
        this.ticksLeft = resumed ? Math.max(20 * 60, saved.ticksLeft) : totalTicks;
        start.seen = true;
        Atmosphere.apply(this);
        Minimap.create(this);
        Minimap.update(this);
        this.timerBar = new ServerBossEvent(UUID.randomUUID(), Component.literal("Floor " + number),
                BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_10);
    }

    /** Marks this floor's monsters and traders, so leftovers from before a restart can be told apart. */
    public void tag(Entity e) {
        e.addTag(MOB_TAG);
        e.addTag(genTag);
    }

    public Store.SavedFloor save() {
        Store.SavedFloor s = new Store.SavedFloor();
        s.number = number;
        s.slot = slot;
        s.seed = seed;
        s.ticksLeft = ticksLeft;
        s.totalTicks = totalTicks;
        s.stairsOpen = stairsOpen;
        s.monstersKilled = monstersKilled;
        s.deaths = deaths;
        for (int z = 0; z < grid; z++) {
            for (int x = 0; x < grid; x++) {
                s.planned.add(rooms[x][z].planned);
                s.cleared.add(rooms[x][z].cleared);
                s.seen.add(rooms[x][z].seen);
            }
        }
        return s;
    }

    /**
     * Picks a saved floor back up. The blocks are still in the world (cleared rooms keep their treasure
     * chests); rooms that were mid-fight fill up again when someone walks in.
     */
    private void restore(Store.SavedFloor saved) {
        totalMonsters = 0;
        int i = 0;
        for (int z = 0; z < grid; z++) {
            for (int x = 0; x < grid; x++, i++) {
                Room r = rooms[x][z];
                r.planned = saved.planned.get(i);
                totalMonsters += r.planned;
                if (saved.seen != null && saved.seen.size() == grid * grid && saved.seen.get(i)) r.seen = true;
                if (r.isCombat() && saved.cleared.get(i)) {
                    r.seen = true;
                    r.cleared = true;
                    r.activated = true;
                }
            }
        }
        monstersKilled = saved.monstersKilled;
        deaths = saved.deaths;
        BlockPos table = start.min.offset(MID, 1, MID - 4);
        if (!level.getBlockState(table).is(Blocks.CRAFTING_TABLE)) {
            // The world wasn't saved with the floor in it (a crash, or a copied save): put the blocks back.
            build();
        }
        // Anything still standing from before the break (in chunks that stayed loaded) goes; rooms refill on entry.
        int span = grid * CELL;
        net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(origin.getX() - 8, BASE_Y - 4, origin.getZ() - 8,
                origin.getX() + span + 8, BASE_Y + ROOM_HEIGHT + 10, origin.getZ() + span + 8);
        for (Entity e : level.getEntitiesOfClass(Entity.class, area, e -> e.entityTags().contains(MOB_TAG) && !e.entityTags().contains(genTag))) {
            e.discard();
        }
        if (saved.stairsOpen) {
            bossRoom.cleared = true;
            bossRoom.activated = true;
            stairsOpen = true;
            setStairs(true);
        }
    }

    // ---------------------------------------------------------------- layout

    private void layout() {
        // Depth-first maze so every room is reachable, then a few extra doors so it is not a pure tree.
        boolean[][] seen = new boolean[grid][grid];
        ArrayDeque<int[]> stack = new ArrayDeque<>();
        int sx = rng.nextInt(grid), sz = rng.nextInt(grid);
        seen[sx][sz] = true;
        stack.push(new int[]{sx, sz});
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!stack.isEmpty()) {
            int[] cur = stack.peek();
            List<int[]> options = new ArrayList<>();
            for (int[] d : dirs) {
                int nx = cur[0] + d[0], nz = cur[1] + d[1];
                if (nx >= 0 && nz >= 0 && nx < grid && nz < grid && !seen[nx][nz]) options.add(new int[]{nx, nz});
            }
            if (options.isEmpty()) {
                stack.pop();
                continue;
            }
            int[] next = options.get(rng.nextInt(options.size()));
            connect(cur[0], cur[1], next[0], next[1]);
            seen[next[0]][next[1]] = true;
            stack.push(next);
        }
        for (int x = 0; x < grid; x++) {
            for (int z = 0; z < grid; z++) {
                if (x + 1 < grid && !east[x][z] && rng.nextInt(5) == 0) east[x][z] = true;
                if (z + 1 < grid && !south[x][z] && rng.nextInt(5) == 0) south[x][z] = true;
            }
        }

        // The guardian sits as far from the entrance as the maze allows.
        int[][] dist = distancesFrom(sx, sz);
        start = rooms[sx][sz];
        start.type = RoomType.START;
        Room far = start;
        int max = 0;
        for (int x = 0; x < grid; x++) {
            for (int z = 0; z < grid; z++) {
                if (dist[x][z] > max) {
                    max = dist[x][z];
                    far = rooms[x][z];
                }
            }
        }
        bossRoom = far;
        bossRoom.type = RoomType.BOSS;

        List<Room> rest = new ArrayList<>();
        for (Room[] row : rooms) for (Room r : row) if (r.type == RoomType.MONSTER) rest.add(r);
        Collections.shuffle(rest, new java.util.Random(rng.nextLong()));
        int i = 0;
        // Rest stops spread along the way to the stairs: about one per 40 rooms, up to twelve.
        int stops = rest.size() < 10 ? 0 : Math.min(12, 1 + rest.size() / 40);
        for (int k = 1; k <= stops && !rest.isEmpty(); k++) {
            int want = max * k / (stops + 1);
            Room best = rest.get(0);
            for (Room r : rest) {
                if (Math.abs(dist[r.cx][r.cz] - want) < Math.abs(dist[best.cx][best.cz] - want)) best = r;
            }
            best.type = RoomType.SAFE;
            rest.remove(best);
        }
        int treasures = Math.max(1, rest.size() / 5);
        for (; i < treasures && i < rest.size(); i++) rest.get(i).type = RoomType.TREASURE;
        if (number >= 2) {
            int districts = Math.max(1, (grid - 2) / 2);
            for (int d = 0; d < districts && i < rest.size(); d++, i++) rest.get(i).district = true;
        }
        Wilds.plan(this);
        if (theme.caves() || theme.openSky()) {
            // Half the links between fight rooms are knocked through, so rooms run together into big caverns.
            for (int x = 0; x < grid; x++) {
                for (int z = 0; z < grid; z++) {
                    if (x + 1 < grid && east[x][z] && fights(rooms[x][z]) && fights(rooms[x + 1][z]) && rng.nextInt(2) == 0) openEast[x][z] = true;
                    if (z + 1 < grid && south[x][z] && fights(rooms[x][z]) && fights(rooms[x][z + 1]) && rng.nextInt(2) == 0) openSouth[x][z] = true;
                }
            }
        }
        int party = Math.max(1, run.aliveCount());
        double partyScale = 1.0 + 0.4 * (party - 1);
        for (Room[] row : rooms) {
            for (Room r : row) {
                if (r.type == RoomType.MONSTER || r.type == RoomType.TREASURE) {
                    int count = 3 + number / 2 + rng.nextInt(3) + (r.type == RoomType.TREASURE ? 1 : 0);
                    r.planned = Math.min(18, (int) Math.round(count * 1.3 * partyScale)) + (r.district ? 1 : 0);
                } else if (r.type == RoomType.BOSS) {
                    r.planned = 1 + Math.min(8, (int) Math.round((1 + number / 3) * partyScale));
                }
                totalMonsters += r.planned;
            }
        }
    }

    /** On open-sky floors: walls stop at this height and an invisible barrier roof sits at {@link #SKY_Y}. */
    static final int CITY_WALL_Y = BASE_Y + 7;
    static final int SKY_Y = BASE_Y + ROOM_HEIGHT + 8;

    private static boolean fights(Room r) {
        return (r.type == RoomType.MONSTER || r.type == RoomType.TREASURE) && r.pool == 0;
    }

    /**
     * Height of the ceiling over one spot of a room. Flat for most floors; cave floors get a rough dome
     * up to 10 blocks higher in the middle.
     */
    private int ceilingAt(Room room, int x, int z) {
        int top = BASE_Y + ROOM_HEIGHT + 1;
        if (theme.openSky() && !room.isHaven()) return SKY_Y;
        if (theme.temple() && !room.isHaven()) return top + 10;
        if (!theme.caves() || room.isHaven()) return top;
        double dx = (x - MID) / (double) MID, dz = (z - MID) / (double) MID;
        double d = Math.min(1.0, Math.sqrt(dx * dx + dz * dz) / 1.15);
        // A cheap, repeatable lumpiness so the dome isn't a perfect bowl.
        int h = ((room.cx * 31 + room.cz * 17 + x * 7 + z * 13) * 2654435761L >>> 28) % 3 == 0 ? 1 : 0;
        return top + (int) Math.round(10 * (1 - d * d)) + h;
    }

    private void connect(int ax, int az, int bx, int bz) {
        if (bx == ax + 1) east[ax][az] = true;
        else if (bx == ax - 1) east[bx][bz] = true;
        else if (bz == az + 1) south[ax][az] = true;
        else south[bx][bz] = true;
    }

    int[][] distancesFrom(int sx, int sz) {
        int[][] dist = new int[grid][grid];
        for (int[] row : dist) java.util.Arrays.fill(row, -1);
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        dist[sx][sz] = 0;
        queue.add(new int[]{sx, sz});
        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            int x = c[0], z = c[1];
            if (x + 1 < grid && east[x][z]) visit(dist, queue, x + 1, z, dist[x][z]);
            if (x > 0 && east[x - 1][z]) visit(dist, queue, x - 1, z, dist[x][z]);
            if (z + 1 < grid && south[x][z]) visit(dist, queue, x, z + 1, dist[x][z]);
            if (z > 0 && south[x][z - 1]) visit(dist, queue, x, z - 1, dist[x][z]);
        }
        return dist;
    }

    private static void visit(int[][] dist, ArrayDeque<int[]> queue, int x, int z, int from) {
        if (dist[x][z] >= 0) return;
        dist[x][z] = from + 1;
        queue.add(new int[]{x, z});
    }

    // ---------------------------------------------------------------- building

    private void set(BlockPos.MutableBlockPos pos, int x, int y, int z, BlockState state) {
        pos.set(x, y, z);
        // The dungeon is built in empty void, so most air is already air: skipping it keeps the much
        // bigger rooms quick to build.
        if (state.isAir() && level.getBlockState(pos).isAir()) return;
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    /** Floor 5's quarters, other than the Sea Quarter: each has its own look. */
    static final int CASTLE = 1, JUNGLE = 2, FORTRESS = 3;
    private static final List<Block> CASTLE_WALLS = List.of(Blocks.CALCITE, Blocks.QUARTZ_BRICKS, Blocks.SMOOTH_QUARTZ, Blocks.QUARTZ_BRICKS);
    private static final List<Block> CASTLE_FLOORS = List.of(Blocks.POLISHED_DIORITE, Blocks.QUARTZ_BRICKS, Blocks.SMOOTH_QUARTZ);
    private static final List<Block> JUNGLE_WALLS = List.of(Blocks.MOSSY_STONE_BRICKS, Blocks.MOSS_BLOCK, Blocks.MOSSY_COBBLESTONE, Blocks.JUNGLE_PLANKS);
    private static final List<Block> JUNGLE_FLOORS = List.of(Blocks.MOSS_BLOCK, Blocks.ROOTED_DIRT, Blocks.MOSS_BLOCK, Blocks.MUD);
    private static final List<Block> FORTRESS_WALLS = List.of(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);
    private static final List<Block> FORTRESS_FLOORS = List.of(Blocks.POLISHED_BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.POLISHED_BASALT);

    /** The style of the room being built right now, so wall() and ground() pick its blocks. */
    private int styling;

    /** A quarter's style on floor 5 (by which quarter of the grid the room is in), or 0. */
    int quarterStyle(Room room) {
        if (!theme.quarters() || room.sea || room.isHaven()) return 0;
        int half = grid / 2;
        int q = (room.cx < half ? 0 : 1) + (room.cz < half ? 0 : 2);
        int sea = (bossRoom.cx < half ? 0 : 1) + (bossRoom.cz < half ? 0 : 2);
        int[] styles = {CASTLE, JUNGLE, FORTRESS};
        int i = 0;
        for (int k = 0; k < 4; k++) {
            if (k == sea) continue;
            if (k == q) return styles[i];
            i++;
        }
        return 0;
    }

    private static List<Block> wallsFor(int style) {
        return style == CASTLE ? CASTLE_WALLS : style == JUNGLE ? JUNGLE_WALLS : FORTRESS_WALLS;
    }

    private BlockState wall() {
        if (styling != 0) {
            List<Block> w = wallsFor(styling);
            return w.get(rng.nextInt(w.size())).defaultBlockState();
        }
        return theme.walls.get(rng.nextInt(theme.walls.size())).defaultBlockState();
    }

    private static final List<Block> ROCK = List.of(Blocks.STONE, Blocks.STONE, Blocks.ANDESITE, Blocks.TUFF, Blocks.COBBLESTONE, Blocks.DEEPSLATE);

    /** Raw cavern rock, for the upper walls and domes of cave floors. */
    private BlockState rock() {
        return ROCK.get(rng.nextInt(ROCK.size())).defaultBlockState();
    }

    private BlockState ground(Room room) {
        if (room != null && room.isHaven()) return Blocks.SMOOTH_QUARTZ.defaultBlockState();
        if (styling != 0) {
            List<Block> g = styling == CASTLE ? CASTLE_FLOORS : styling == JUNGLE ? JUNGLE_FLOORS : FORTRESS_FLOORS;
            return g.get(rng.nextInt(g.size())).defaultBlockState();
        }
        return theme.floors.get(rng.nextInt(theme.floors.size())).defaultBlockState();
    }

    /** Blocks still to place, built a few at a time each tick so a huge floor never freezes the game. */
    private final ArrayDeque<Runnable> pendingBuild = new ArrayDeque<>();
    private boolean[][] built;

    /** True while parts of the floor are still being built. */
    public boolean building() {
        return !pendingBuild.isEmpty();
    }

    /** Builds everything still waiting, at once. */
    public void finishBuilding() {
        while (!pendingBuild.isEmpty()) pendingBuild.poll().run();
    }

    /**
     * Builds the start room straight away and queues the rest, nearest rooms first. A corridor is carved only
     * once the rooms at both ends stand, so nobody can walk into a part that isn't there yet.
     */
    private void build() {
        pendingBuild.clear();
        built = new boolean[grid][grid];
        int[][] dist = distancesFrom(start.cx, start.cz);
        List<Room> order = new ArrayList<>();
        for (Room[] row : rooms) for (Room r : row) order.add(r);
        order.sort(java.util.Comparator.comparingInt(r -> dist[r.cx][r.cz]));
        for (Room r : order) pendingBuild.add(() -> {
            buildRoom(r);
            Wilds.buildRoom(this, r);
            built[r.cx][r.cz] = true;
            int cx = r.cx, cz = r.cz;
            if (cx + 1 < grid && east[cx][cz] && built[cx + 1][cz]) buildHall(cx, cz, true);
            if (cx > 0 && east[cx - 1][cz] && built[cx - 1][cz]) buildHall(cx - 1, cz, true);
            if (cz + 1 < grid && south[cx][cz] && built[cx][cz + 1]) buildHall(cx, cz, false);
            if (cz > 0 && south[cx][cz - 1] && built[cx][cz - 1]) buildHall(cx, cz - 1, false);
        });
        pendingBuild.poll().run();
        // The automated tests and the screenshot tour jump all over the floor straight away.
        // (DUNGEONCRAWL_GRADUAL keeps the gradual build on for them, to test it.)
        if ((System.getenv("DUNGEONCRAWL_SELFTEST") != null || Demo.enabled()) && System.getenv("DUNGEONCRAWL_GRADUAL") == null) finishBuilding();
    }

    /** Places queued parts of the floor for up to {@code budgetNanos} of this tick. */
    private void buildSome(long budgetNanos) {
        long until = System.nanoTime() + budgetNanos;
        while (!pendingBuild.isEmpty() && System.nanoTime() < until) pendingBuild.poll().run();
    }

    private void buildRoom(Room room) {
        styling = quarterStyle(room);
        try {
            buildRoomShell(room);
        } finally {
            styling = 0;
        }
        // The ceiling is too high up for its lamps to reach the floor, so unseen lights hang above head height.
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 4; x < ROOM; x += 6) {
            for (int z = 4; z < ROOM; z += 6) hiddenLight(pos.set(room.min.getX() + x, BASE_Y + HIDDEN_LIGHT_Y, room.min.getZ() + z));
        }
    }

    private static final int HIDDEN_LIGHT_Y = 5;

    /** An invisible light at full strength, if nothing else stands there. */
    private void hiddenLight(BlockPos pos) {
        if (level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.LIGHT.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Nothing in the way here: air, or one of the invisible lights hanging in it. */
    static boolean isOpen(net.minecraft.world.level.Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.is(Blocks.LIGHT);
    }

    private void buildRoomShell(Room room) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState light = theme.light.defaultBlockState();
        int top = BASE_Y + ROOM_HEIGHT + 1;
        int ox = room.min.getX(), oz = room.min.getZ();
        for (int x = 0; x < ROOM; x++) {
            for (int z = 0; z < ROOM; z++) {
                boolean edge = x == 0 || z == 0 || x == ROOM - 1 || z == ROOM - 1;
                if (room.isHaven() && theme.dinerSafeRooms()) {
                    // Diner-style checkerboard floor in the early safe rooms.
                    set(pos, ox + x, BASE_Y, oz + z, ((x + z) % 2 == 0 ? Blocks.CONCRETE.red() : Blocks.CONCRETE.white()).defaultBlockState());
                } else {
                    set(pos, ox + x, BASE_Y, oz + z, ground(room));
                }
                boolean cave = theme.caves() && !room.isHaven();
                boolean sky = theme.openSky() && !room.isHaven();
                if (sky) {
                    // City blocks: a wall round the block, open above, with an invisible roof high up so
                    // nobody can climb or blink out of the dungeon.
                    BlockState barrier = Blocks.BARRIER.defaultBlockState();
                    set(pos, ox + x, SKY_Y, oz + z, barrier);
                    for (int y = BASE_Y + 1; y < SKY_Y; y++) {
                        set(pos, ox + x, y, oz + z, !edge ? air : y <= CITY_WALL_Y ? (y == CITY_WALL_Y ? Blocks.STONE_BRICK_WALL.defaultBlockState() : wall()) : barrier);
                    }
                    continue;
                }
                int roof = edge ? (cave ? top + 11 : theme.temple() && !room.isHaven() ? top + 10 : top) : ceilingAt(room, x, z);
                set(pos, ox + x, roof, oz + z, cave ? rock() : wall());
                // Cave rooms: built walls up to the old ceiling height, raw rock above, as if dug into a cavern.
                for (int y = BASE_Y + 1; y < roof; y++) set(pos, ox + x, y, oz + z, edge ? (cave && y >= top ? rock() : wall()) : air);
            }
        }
        // Ceiling lights every 8 blocks, wall lights low and high, and the old corner floor lights.
        boolean skyRoom = theme.openSky() && !room.isHaven();
        int lightStep = theme.caves() && !room.isHaven() ? 6 : 8;
        for (int x = 4; x < ROOM - 2 && !skyRoom; x += lightStep) {
            for (int z = 4; z < ROOM - 2; z += lightStep) set(pos, ox + x, ceilingAt(room, x, z), oz + z, light);
        }
        for (int a = 4; a < ROOM - 2; a += 6) {
            for (int y : skyRoom ? new int[]{BASE_Y + 3} : new int[]{BASE_Y + 3, BASE_Y + LEDGE_Y + 3}) {
                set(pos, ox + a, y, oz, light);
                set(pos, ox + a, y, oz + ROOM - 1, light);
                set(pos, ox, y, oz + a, light);
                set(pos, ox + ROOM - 1, y, oz + a, light);
            }
        }
        for (int[] c : new int[][]{{1, 1}, {1, ROOM - 2}, {ROOM - 2, 1}, {ROOM - 2, ROOM - 2}}) {
            set(pos, ox + c[0], BASE_Y, oz + c[1], light);
        }
        if (room.isHaven()) {
            BlockState beacon = Blocks.SEA_LANTERN.defaultBlockState();
            for (int[] c : new int[][]{{MID, 2}, {MID, ROOM - 3}, {2, MID}, {ROOM - 3, MID}}) set(pos, ox + c[0], BASE_Y, oz + c[1], beacon);
            // The crawlers' corner: a crafting table for bombs and a barrel that opens your locker.
            set(pos, ox + MID, BASE_Y + 1, oz + MID - 4, Blocks.CRAFTING_TABLE.defaultBlockState());
            set(pos, ox + MID, BASE_Y + 1, oz + MID + 4, Blocks.BARREL.defaultBlockState());
            set(pos, ox + MID - 3, BASE_Y + 1, oz + MID - 4, Blocks.BREWING_STAND.defaultBlockState());
            // The other safe-room tables you can buy: sapper's bench, armorer's table and kitchen.
            set(pos, ox + MID + 3, BASE_Y + 1, oz + MID - 4, Blocks.FLETCHING_TABLE.defaultBlockState());
            set(pos, ox + MID - 3, BASE_Y + 1, oz + MID + 4, Blocks.SMITHING_TABLE.defaultBlockState());
            set(pos, ox + MID + 3, BASE_Y + 1, oz + MID + 4, Blocks.SMOKER.defaultBlockState());
            // The level-up altar: right-click to spend stat points with the mouse.
            set(pos, ox + MID - 5, BASE_Y + 1, oz + MID - 5, Blocks.ENCHANTING_TABLE.defaultBlockState());
        } else if (room.type == RoomType.MONSTER || room.type == RoomType.TREASURE) {
            BlockState pillar = theme.pillar.defaultBlockState();
            if (theme.warCamp()) {
                warCamp(pos, room);
                return;
            }
            if (theme.speedway()) {
                raceTrack(pos, room);
                return;
            }
            if (theme.parade()) {
                paradeGround(pos, room);
                return;
            }
            if (theme.openSky()) {
                cityBlock(pos, room);
                return;
            }
            // Two rings of tall columns to fight around.
            boolean rails = theme.railYard();
            for (int[] c : new int[][]{{9, 9}, {ROOM - 10, 9}, {9, ROOM - 10}, {ROOM - 10, ROOM - 10},
                    {MID, 6}, {MID, ROOM - 7}, {6, MID}, {ROOM - 7, MID}}) {
                // Rail yards: only the four outer columns, which stand between the tracks, and always.
                if (rails ? c[0] == MID || c[1] == MID : rng.nextInt(3) == 0) continue;
                for (int dx = 0; dx <= 1; dx++) {
                    for (int dz = 0; dz <= 1; dz++) {
                        int roof = ceilingAt(room, c[0] + dx, c[1] + dz);
                        for (int y = BASE_Y + 1; y < roof; y++) set(pos, ox + c[0] + dx, y, oz + c[1] + dz, theme.caves() ? rock()
                                : styling == JUNGLE ? Blocks.JUNGLE_LOG.defaultBlockState() : styling == FORTRESS ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                                : styling == CASTLE ? Blocks.QUARTZ_PILLAR.defaultBlockState() : pillar);
                    }
                }
            }
            if (theme.caves()) {
                caveDressing(pos, room);
            } else if (rails) {
                railYard(pos, room, top);
            } else if (theme.temple()) {
                temple(pos, room, top);
            } else if (theme.deep()) {
                deepDressing(pos, room, top);
            } else if (theme.glassMaze()) {
                glassMaze(pos, room);
            } else if (styling == JUNGLE) {
                jungle(pos, room, top);
            } else if (styling == FORTRESS) {
                fortress(pos, room);
            } else if (styling == CASTLE && room.pool == 0) {
                // The castle quarter: every hall has its gallery.
                room.ledge = true;
                ledge(pos, room, top);
            } else if (rng.nextInt(2) == 0 && room.pool == 0) {
                room.ledge = true;
                ledge(pos, room, top);
            }
        } else if (room.type == RoomType.BOSS) {
            if (theme.openSky()) lampPosts(pos, room);
            if (theme.warCamp()) fortress(pos, room);
            setStairs(stairsOpen);
        }
    }

    /**
     * Stalactites hanging from the dome and rock heaps along the walls, kept clear of the doorways and the
     * middle of the room so the fighting space stays open.
     */
    private void caveDressing(BlockPos.MutableBlockPos pos, Room room) {
        int ox = room.min.getX(), oz = room.min.getZ();
        BlockState drip = Blocks.DRIPSTONE_BLOCK.defaultBlockState();
        for (int i = 0; i < 10; i++) {
            int x = 3 + rng.nextInt(ROOM - 6), z = 3 + rng.nextInt(ROOM - 6);
            int roof = ceilingAt(room, x, z);
            int len = 2 + rng.nextInt(5);
            int y = roof - 1;
            for (; y >= roof - len && y > BASE_Y + 4; y--) set(pos, ox + x, y, oz + z, drip);
            // Every other stalactite ends in a glowing tip, so the domes aren't pitch dark.
            if (i % 2 == 0 && y > BASE_Y + 4) set(pos, ox + x, y, oz + z, Blocks.OCHRE_FROGLIGHT.defaultBlockState());
        }
        BlockState rock = Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        BlockState rock2 = Blocks.COBBLESTONE.defaultBlockState();
        for (int i = 0; i < 5; i++) {
            boolean alongX = rng.nextBoolean();
            int along = 3 + rng.nextInt(ROOM - 6);
            if (Math.abs(along - MID) <= HALL_HALF + 3) continue;
            int in = 2 + rng.nextInt(3);
            int side = rng.nextBoolean() ? in : ROOM - 1 - in;
            int cx = alongX ? along : side, cz = alongX ? side : along;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int x = cx + dx, z = cz + dz;
                    if (x < 1 || z < 1 || x > ROOM - 2 || z > ROOM - 2) continue;
                    int h = (dx == 0 && dz == 0) ? 2 + rng.nextInt(2) : rng.nextInt(2);
                    for (int y = BASE_Y + 1; y <= BASE_Y + h; y++) set(pos, ox + x, y, oz + z, rng.nextInt(3) == 0 ? rock2 : rock);
                }
            }
        }
    }

    private static BlockState leaves(Block b) {
        return b.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
    }

    /** A blob of leaves (never decaying), roughly round. */
    private void canopy(BlockPos.MutableBlockPos pos, int cx, int cy, int cz, int r, Block leaf) {
        BlockState l = leaves(leaf);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx * dx + dz * dz + dy * dy * 4 > r * r + rng.nextInt(2)) continue;
                    BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(cx + dx, cy + dy, cz + dz);
                    if (level.getBlockState(at).isAir()) set(pos, cx + dx, cy + dy, cz + dz, l);
                }
            }
        }
    }

    /** Floor 5's jungle quarter: a leaf canopy under the roof round each trunk, hanging leaves and bushes. */
    private void jungle(BlockPos.MutableBlockPos pos, Room room, int top) {
        int ox = room.min.getX(), oz = room.min.getZ();
        for (int[] c : new int[][]{{9, 9}, {ROOM - 10, 9}, {9, ROOM - 10}, {ROOM - 10, ROOM - 10}}) {
            canopy(pos, ox + c[0], top - 2, oz + c[1], 5, Blocks.JUNGLE_LEAVES);
        }
        BlockState hang = leaves(Blocks.JUNGLE_LEAVES);
        for (int i = 0; i < 14; i++) {
            int x = 2 + rng.nextInt(ROOM - 4), z = 2 + rng.nextInt(ROOM - 4);
            int len = 2 + rng.nextInt(4);
            for (int y = top - 1; y >= top - len; y--) set(pos, ox + x, y, oz + z, hang);
        }
        for (int i = 0; i < 6; i++) {
            int x = 3 + rng.nextInt(ROOM - 6), z = 3 + rng.nextInt(ROOM - 6);
            if (Math.abs(x - MID) < 4 && Math.abs(z - MID) < 4) continue;
            canopy(pos, ox + x, BASE_Y + 1, oz + z, 1 + rng.nextInt(2), Blocks.AZALEA_LEAVES);
        }
    }

    /** Floor 5's fortress quarter: rings of chest-high battle walls to fight from behind, and fire bowls. */
    private void fortress(BlockPos.MutableBlockPos pos, Room room) {
        int ox = room.min.getX(), oz = room.min.getZ();
        BlockState low = Blocks.POLISHED_BLACKSTONE_BRICK_WALL.defaultBlockState();
        BlockState block = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        for (int ring : new int[]{6, 11}) {
            for (int a = ring; a <= ROOM - 1 - ring; a++) {
                if (Math.abs(a - MID) <= 2) continue;
                for (int[] p : new int[][]{{a, ring}, {a, ROOM - 1 - ring}, {ring, a}, {ROOM - 1 - ring, a}}) {
                    set(pos, ox + p[0], BASE_Y + 1, oz + p[1], block);
                    set(pos, ox + p[0], BASE_Y + 2, oz + p[1], low);
                }
            }
        }
        for (int[] c : new int[][]{{4, 4}, {ROOM - 5, 4}, {4, ROOM - 5}, {ROOM - 5, ROOM - 5}}) {
            set(pos, ox + c[0], BASE_Y + 1, oz + c[1], Blocks.POLISHED_BLACKSTONE.defaultBlockState());
            set(pos, ox + c[0], BASE_Y + 2, oz + c[1], Blocks.SHROOMLIGHT.defaultBlockState());
        }
    }

    /**
     * Floor 7's glass rooms: the middle of the floor is clear glass over the void, and four glass screens
     * stand in an offset ring, so the room is a small maze you can see straight through.
     */
    private void glassMaze(BlockPos.MutableBlockPos pos, Room room) {
        int ox = room.min.getX(), oz = room.min.getZ();
        BlockState clear = Blocks.GLASS.defaultBlockState();
        for (int x = 9; x < ROOM - 9; x++) {
            for (int z = 9; z < ROOM - 9; z++) {
                if (Math.abs(x - MID) <= 1 && Math.abs(z - MID) <= 1) continue;
                set(pos, ox + x, BASE_Y, oz + z, clear);
            }
        }
        BlockState pane = Blocks.STAINED_GLASS_PANE.pink().defaultBlockState();
        BlockState pane2 = Blocks.STAINED_GLASS_PANE.white().defaultBlockState();
        // Screens: each runs along one side of the middle, leaving a gap at alternate ends.
        int a0 = 6, a1 = ROOM - 7;
        for (int i = a0; i <= a1; i++) {
            boolean gapA = i < a0 + 4, gapB = i > a1 - 4;
            for (int y = BASE_Y + 1; y <= BASE_Y + 4; y++) {
                if (!gapA && Math.abs(i - MID) > 2) set(pos, ox + i, y, oz + a0, (i + y) % 3 == 0 ? pane2 : pane);
                if (!gapB && Math.abs(i - MID) > 2) set(pos, ox + i, y, oz + a1, (i + y) % 3 == 0 ? pane2 : pane);
                if (!gapB && Math.abs(i - MID) > 2) set(pos, ox + a0, y, oz + i, (i + y) % 3 == 0 ? pane2 : pane);
                if (!gapA && Math.abs(i - MID) > 2) set(pos, ox + a1, y, oz + i, (i + y) % 3 == 0 ? pane2 : pane);
            }
        }
    }

    /**
     * Floor 9's army camps: tents in rows, campfires and weapon racks, inside the walled block. The
     * guardian's block is the fortress the armies fight over.
     */
    private void warCamp(BlockPos.MutableBlockPos pos, Room room) {
        lampPosts(pos, room);
        int ox = room.min.getX(), oz = room.min.getZ();
        // The two armies wear different colours: by which half of the floor the camp is in.
        boolean west = room.cx < grid / 2;
        BlockState cloth = (west ? Blocks.WOOL.red() : Blocks.WOOL.black()).defaultBlockState();
        BlockState trim = (west ? Blocks.WOOL.white() : Blocks.WOOL.red()).defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int[] c : new int[][]{{3, 3}, {3, ROOM - 8}, {ROOM - 8, 3}, {ROOM - 8, ROOM - 8}, {3, MID - 9}, {ROOM - 8, MID + 4}}) {
            if (rng.nextInt(4) == 0) continue;
            // A ridge tent, 5 wide and 5 deep: two sloping sides and an open front.
            for (int dz = 0; dz < 5; dz++) {
                for (int dx = 0; dx < 5; dx++) {
                    int rise = 2 - Math.abs(dx - 2);
                    int y = BASE_Y + 1 + rise;
                    set(pos, ox + c[0] + dx, y, oz + c[1] + dz, dx == 2 ? trim : cloth);
                    if (dx == 0 || dx == 4) set(pos, ox + c[0] + dx, BASE_Y + 1, oz + c[1] + dz, cloth);
                }
                if (dz == 0 || dz == 4) {
                    for (int dx = 1; dx <= 3; dx++) {
                        for (int y = BASE_Y + 1; y < BASE_Y + 1 + (2 - Math.abs(dx - 2)); y++) {
                            set(pos, ox + c[0] + dx, y, oz + c[1] + dz, dz == 0 && dx == 2 ? air : cloth);
                        }
                    }
                }
            }
        }
        BlockState fire = Blocks.CAMPFIRE.defaultBlockState();
        set(pos, ox + MID - 5, BASE_Y + 1, oz + MID, fire);
        set(pos, ox + MID + 5, BASE_Y + 1, oz + MID, fire);
        for (int i = -2; i <= 2; i += 2) set(pos, ox + MID + i, BASE_Y + 1, oz + 2, Blocks.BARREL.defaultBlockState());
    }

    /** Stepped seats along one wall (north if {@code north}, else south), leaving the doorway clear. */
    private void stands(BlockPos.MutableBlockPos pos, Room room, boolean north, BlockState seat) {
        int ox = room.min.getX(), oz = room.min.getZ();
        for (int x = 1; x < ROOM - 1; x++) {
            if (Math.abs(x - MID) <= HALL_HALF + 1) continue;
            for (int row = 0; row < 3; row++) {
                int z = north ? 1 + row : ROOM - 2 - row;
                for (int y = BASE_Y + 1; y <= BASE_Y + 3 - row; y++) set(pos, ox + x, y, oz + z, seat);
            }
        }
    }

    /**
     * Floor 10's race track: an asphalt loop with yellow kerbs and a dashed white line round a grass infield,
     * stacks of tyres at the corners for cover, and stands along the north wall.
     */
    private void raceTrack(BlockPos.MutableBlockPos pos, Room room) {
        int ox = room.min.getX(), oz = room.min.getZ();
        BlockState asphalt = Blocks.CONCRETE.black().defaultBlockState();
        BlockState kerb = Blocks.CONCRETE.yellow().defaultBlockState();
        BlockState line = Blocks.CONCRETE.white().defaultBlockState();
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        int in0 = 4, in1 = ROOM - 5, lane = 5;
        for (int x = 1; x < ROOM - 1; x++) {
            for (int z = 1; z < ROOM - 1; z++) {
                int edgeDist = Math.min(Math.min(x - in0, in1 - x), Math.min(z - in0, in1 - z));
                if (x < in0 || z < in0 || x > in1 || z > in1) continue;
                BlockState b = edgeDist == 0 || edgeDist == lane ? kerb
                        : edgeDist < lane ? (edgeDist == lane / 2 + 1 && (x + z) % 4 < 2 ? line : asphalt) : grass;
                set(pos, ox + x, BASE_Y, oz + z, b);
            }
        }
        BlockState tyre = Blocks.COAL_BLOCK.defaultBlockState();
        for (int[] c : new int[][]{{in0 + lane + 2, in0 + lane + 2}, {in1 - lane - 2, in0 + lane + 2}, {in0 + lane + 2, in1 - lane - 2}, {in1 - lane - 2, in1 - lane - 2}}) {
            for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) for (int y = BASE_Y + 1; y <= BASE_Y + 2; y++) set(pos, ox + c[0] + dx, y, oz + c[1] + dz, tyre);
        }
        lampPosts(pos, room);
        stands(pos, room, true, Blocks.STONE_BRICKS.defaultBlockState());
    }

    /**
     * Floor 11's parade ground: a red route down the middle, stands of seats either side, and a parade float
     * (a coloured platform with a giant figure on it) to fight round.
     */
    private void paradeGround(BlockPos.MutableBlockPos pos, Room room) {
        int ox = room.min.getX(), oz = room.min.getZ();
        BlockState route = Blocks.WOOL.red().defaultBlockState();
        for (int x = 1; x < ROOM - 1; x++) {
            for (int z = MID - 2; z <= MID + 2; z++) set(pos, ox + x, BASE_Y, oz + z, Math.abs(z - MID) == 2 ? Blocks.WOOL.yellow().defaultBlockState() : route);
        }
        stands(pos, room, true, Blocks.DYED_TERRACOTTA.blue().defaultBlockState());
        stands(pos, room, false, Blocks.DYED_TERRACOTTA.white().defaultBlockState());
        lampPosts(pos, room);
        // The float sits on the route, off to one side of the middle.
        int fx = rng.nextBoolean() ? 5 : ROOM - 14;
        BlockState[] colours = {Blocks.WOOL.orange().defaultBlockState(), Blocks.WOOL.magenta().defaultBlockState(),
                Blocks.WOOL.lime().defaultBlockState(), Blocks.WOOL.lightBlue().defaultBlockState()};
        BlockState deck = colours[rng.nextInt(colours.length)];
        for (int x = fx; x < fx + 9; x++) {
            for (int z = MID - 3; z <= MID + 3; z++) {
                boolean wheel = (x == fx || x == fx + 8) && Math.abs(z - MID) == 3;
                set(pos, ox + x, BASE_Y + 1, oz + z, wheel ? Blocks.COAL_BLOCK.defaultBlockState() : deck);
            }
        }
        // The giant figure: legs, body, arms and a glowing head.
        BlockState body = colours[rng.nextInt(colours.length)];
        int cx = fx + 4;
        for (int y = BASE_Y + 2; y <= BASE_Y + 4; y++) { set(pos, ox + cx - 1, y, oz + MID, body); set(pos, ox + cx + 1, y, oz + MID, body); }
        for (int y = BASE_Y + 5; y <= BASE_Y + 8; y++) for (int dx = -1; dx <= 1; dx++) set(pos, ox + cx + dx, y, oz + MID, body);
        for (int dx = -3; dx <= 3; dx++) set(pos, ox + cx + dx, BASE_Y + 7, oz + MID, body);
        for (int dx = -1; dx <= 1; dx++) for (int dy = 9; dy <= 10; dy++) set(pos, ox + cx + dx, BASE_Y + dy, oz + MID, Blocks.GLOWSTONE.defaultBlockState());
    }

    /**
     * Floor 12's trial halls: twice as tall as elsewhere, with a stepped dais in the middle, gold braziers
     * at its corners and a gold band round the walls.
     */
    private void temple(BlockPos.MutableBlockPos pos, Room room, int top) {
        int ox = room.min.getX(), oz = room.min.getZ();
        BlockState step = Blocks.SMOOTH_QUARTZ.defaultBlockState();
        for (int x = MID - 6; x <= MID + 6; x++) {
            for (int z = MID - 6; z <= MID + 6; z++) {
                int d = Math.max(Math.abs(x - MID), Math.abs(z - MID));
                if (d >= 5) set(pos, ox + x, BASE_Y + 1, oz + z, step);
            }
        }
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();
        for (int[] c : new int[][]{{MID - 6, MID - 6}, {MID + 6, MID - 6}, {MID - 6, MID + 6}, {MID + 6, MID + 6}}) {
            set(pos, ox + c[0], BASE_Y + 2, oz + c[1], gold);
            set(pos, ox + c[0], BASE_Y + 3, oz + c[1], Blocks.SOUL_CAMPFIRE.defaultBlockState());
        }
        int band = BASE_Y + 12;
        for (int a = 0; a < ROOM; a++) {
            set(pos, ox + a, band, oz, gold);
            set(pos, ox + a, band, oz + ROOM - 1, gold);
            set(pos, ox, band, oz + a, gold);
            set(pos, ox + ROOM - 1, band, oz + a, gold);
        }
        if (rng.nextInt(2) == 0 && room.pool == 0) {
            room.ledge = true;
            ledge(pos, room, top);
        }
    }

    /** A solid column from the floor up to {@code yTop} (inclusive). */
    private void column(BlockPos.MutableBlockPos pos, int x, int z, int yTop, BlockState b) {
        for (int y = BASE_Y + 1; y <= yTop; y++) set(pos, x, y, z, b);
    }

    /**
     * Floors 13 to 18 each get their own room dressing, kept to the middle of the room so the doorways,
     * the ledge and the walls stay clear:
     * 13 bookshelf stacks with lecterns and sea lanterns, 14 ice pillars and snow, 15 sculk and amethyst,
     * 16 magma floors and basalt columns round fire pits, 17 gold-trimmed columns, red carpet and chandeliers,
     * 18 end-stone islands with purpur pillars and chorus plants.
     */
    private void deepDressing(BlockPos.MutableBlockPos pos, Room room, int top) {
        int ox = room.min.getX(), oz = room.min.getZ();
        int lo = 7, hi = ROOM - 8;
        switch (theme) {
            case ARCHIVE -> {
                BlockState shelf = Blocks.BOOKSHELF.defaultBlockState();
                for (int x = lo; x <= hi; x += 4) {
                    if (Math.abs(x - MID) <= HALL_HALF) continue;
                    for (int z = lo; z <= hi; z++) {
                        if (Math.abs(z - MID) <= 1) continue;
                        column(pos, ox + x, oz + z, BASE_Y + 4, shelf);
                    }
                    set(pos, ox + x, BASE_Y + 5, oz + lo, Blocks.SEA_LANTERN.defaultBlockState());
                    set(pos, ox + x, BASE_Y + 5, oz + hi, Blocks.SEA_LANTERN.defaultBlockState());
                }
                set(pos, ox + MID, BASE_Y + 1, oz + MID, Blocks.LECTERN.defaultBlockState());
                for (int x = 2; x < ROOM - 2; x++) if (rng.nextInt(3) == 0) set(pos, ox + x, BASE_Y, oz + MID, Blocks.PRISMARINE.defaultBlockState());
            }
            case FROSTVAULT -> {
                for (int i = 0; i < 6; i++) {
                    int x = lo + rng.nextInt(hi - lo + 1), z = lo + rng.nextInt(hi - lo + 1);
                    if (Math.abs(x - MID) <= HALL_HALF || Math.abs(z - MID) <= HALL_HALF) continue;
                    int h = 3 + rng.nextInt(8);
                    column(pos, ox + x, oz + z, BASE_Y + h, Blocks.PACKED_ICE.defaultBlockState());
                    set(pos, ox + x, BASE_Y + h + 1, oz + z, Blocks.SNOW.defaultBlockState());
                }
                for (int x = 2; x < ROOM - 2; x++) {
                    for (int z = 2; z < ROOM - 2; z++) {
                        int r = rng.nextInt(10);
                        if (r == 0) set(pos, ox + x, BASE_Y, oz + z, Blocks.BLUE_ICE.defaultBlockState());
                        else if (r == 1) set(pos, ox + x, BASE_Y, oz + z, Blocks.SNOW_BLOCK.defaultBlockState());
                    }
                }
            }
            case ECHOES -> {
                for (int x = 2; x < ROOM - 2; x++) {
                    for (int z = 2; z < ROOM - 2; z++) {
                        if (rng.nextInt(4) == 0) set(pos, ox + x, BASE_Y, oz + z, Blocks.SCULK.defaultBlockState());
                    }
                }
                for (int i = 0; i < 5; i++) {
                    int x = lo + rng.nextInt(hi - lo + 1), z = lo + rng.nextInt(hi - lo + 1);
                    if (Math.abs(x - MID) <= HALL_HALF || Math.abs(z - MID) <= HALL_HALF) continue;
                    int h = 2 + rng.nextInt(4);
                    column(pos, ox + x, oz + z, BASE_Y + h, Blocks.AMETHYST_BLOCK.defaultBlockState());
                    set(pos, ox + x, BASE_Y + h + 1, oz + z, Blocks.AMETHYST_CLUSTER.defaultBlockState());
                }
                for (int x = lo; x <= hi; x += 6) {
                    for (int z = lo; z <= hi; z += 6) {
                        if (Math.abs(x - MID) > HALL_HALF && Math.abs(z - MID) > HALL_HALF) set(pos, ox + x, BASE_Y, oz + z, Blocks.SHROOMLIGHT.defaultBlockState());
                    }
                }
            }
            case FURNACE -> {
                for (int x = 2; x < ROOM - 2; x++) {
                    for (int z = 2; z < ROOM - 2; z++) {
                        if (rng.nextInt(5) == 0) set(pos, ox + x, BASE_Y, oz + z, Blocks.MAGMA_BLOCK.defaultBlockState());
                    }
                }
                for (int[] c : new int[][]{{lo, lo}, {hi, lo}, {lo, hi}, {hi, hi}}) {
                    column(pos, ox + c[0], oz + c[1], top - 1, Blocks.BASALT.defaultBlockState());
                    set(pos, ox + c[0] + (c[0] < MID ? 2 : -2), BASE_Y + 1, oz + c[1] + (c[1] < MID ? 2 : -2), Blocks.CAMPFIRE.defaultBlockState());
                }
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    set(pos, ox + MID + dx, BASE_Y + 1, oz + MID + dz, Math.abs(dx) + Math.abs(dz) == 0 ? Blocks.CAMPFIRE.defaultBlockState() : Blocks.NETHER_BRICKS.defaultBlockState());
                }
            }
            case GILDED -> {
                BlockState carpet = Blocks.CARPET.red().defaultBlockState();
                for (int x = 2; x < ROOM - 2; x++) for (int z = MID - 1; z <= MID + 1; z++) set(pos, ox + x, BASE_Y + 1, oz + z, carpet);
                for (int z = 2; z < ROOM - 2; z++) for (int x = MID - 1; x <= MID + 1; x++) set(pos, ox + x, BASE_Y + 1, oz + z, carpet);
                for (int[] c : new int[][]{{lo, lo}, {hi, lo}, {lo, hi}, {hi, hi}, {MID, lo}, {MID, hi}, {lo, MID}, {hi, MID}}) {
                    if (c[0] == MID || c[1] == MID) {
                        set(pos, ox + c[0], top - 1, oz + c[1], Blocks.IRON_CHAIN.defaultBlockState());
                        set(pos, ox + c[0], top - 2, oz + c[1], Blocks.GOLD_BLOCK.defaultBlockState());
                        set(pos, ox + c[0], top - 3, oz + c[1], Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
                        continue;
                    }
                    column(pos, ox + c[0], oz + c[1], top - 1, Blocks.QUARTZ_PILLAR.defaultBlockState());
                    set(pos, ox + c[0], BASE_Y + 1, oz + c[1], Blocks.GOLD_BLOCK.defaultBlockState());
                    set(pos, ox + c[0], top - 1, oz + c[1], Blocks.GOLD_BLOCK.defaultBlockState());
                }
            }
            case HOLLOW -> {
                for (int i = 0; i < 4; i++) {
                    int cx = lo + rng.nextInt(hi - lo + 1), cz = lo + rng.nextInt(hi - lo + 1);
                    if (Math.abs(cx - MID) <= HALL_HALF + 2 || Math.abs(cz - MID) <= HALL_HALF + 2) continue;
                    for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                        if (dx * dx + dz * dz <= 5) set(pos, ox + cx + dx, BASE_Y + 1, oz + cz + dz, Blocks.END_STONE.defaultBlockState());
                    }
                    if (rng.nextBoolean()) {
                        column(pos, ox + cx, oz + cz, BASE_Y + 4 + rng.nextInt(4), Blocks.PURPUR_PILLAR.defaultBlockState());
                    } else {
                        set(pos, ox + cx, BASE_Y + 2, oz + cz, Blocks.CHORUS_FLOWER.defaultBlockState());
                    }
                    set(pos, ox + cx + 2, BASE_Y + 2, oz + cz, Blocks.END_ROD.defaultBlockState());
                }
            }
            default -> { }
        }
        if (rng.nextInt(2) == 0 && room.pool == 0) {
            room.ledge = true;
            ledge(pos, room, top);
        }
    }

    /** Track lines across a rail-yard room, as distances from its north wall. */
    static final int[] TRACKS = {5, 13, ROOM - 14, ROOM - 6};

    /**
     * A rail-yard shed: four tracks on gravel beds running east to west, iron girders under the roof, and
     * two or three stranded train cars standing on the tracks as cover. Cars keep clear of the doorways.
     */
    private void railYard(BlockPos.MutableBlockPos pos, Room room, int top) {
        int ox = room.min.getX(), oz = room.min.getZ();
        BlockState bed = Blocks.GRAVEL.defaultBlockState();
        BlockState rail = Blocks.RAIL.defaultBlockState();
        BlockState girder = Blocks.IRON_BARS.defaultBlockState();
        for (int t : TRACKS) {
            for (int x = 1; x < ROOM - 1; x++) {
                set(pos, ox + x, BASE_Y, oz + t, bed);
                set(pos, ox + x, BASE_Y + 1, oz + t, rail);
            }
        }
        for (int x = 4; x < ROOM - 2; x += 6) {
            for (int z = 1; z < ROOM - 1; z++) set(pos, ox + x, top - 1, oz + z, girder);
        }
        BlockState[] paint = {Blocks.CONCRETE.red().defaultBlockState(), Blocks.CONCRETE.blue().defaultBlockState(),
                Blocks.CONCRETE.gray().defaultBlockState(), Blocks.CONCRETE.green().defaultBlockState()};
        BlockState roofBlock = Blocks.IRON_BLOCK.defaultBlockState();
        BlockState glass = Blocks.GLASS_PANE.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        int cars = 2 + rng.nextInt(2);
        for (int k = 0; k < cars; k++) {
            int t = TRACKS[rng.nextInt(TRACKS.length)];
            int len = 7 + rng.nextInt(3);
            // Either the west or east half of the room, never across the middle where the doors line up.
            int x0 = rng.nextBoolean() ? 2 : ROOM - 2 - len;
            BlockState body = paint[rng.nextInt(paint.length)];
            if (!level.getBlockState(pos.set(ox + x0 + 1, BASE_Y + 2, oz + t)).isAir()) continue;
            for (int x = x0; x < x0 + len; x++) {
                for (int z = t - 1; z <= t + 1; z++) {
                    boolean shell = x == x0 || x == x0 + len - 1 || z != t;
                    for (int y = BASE_Y + 1; y <= BASE_Y + 3; y++) {
                        BlockState b = !shell ? air : (y == BASE_Y + 2 && z != t && (x - x0) % 2 == 1 ? glass : body);
                        set(pos, ox + x, y, oz + z, b);
                    }
                    set(pos, ox + x, BASE_Y + 4, oz + z, roofBlock);
                }
            }
            // Open doors in the middle of each long side, so the car can be walked through.
            int dx = x0 + len / 2;
            for (int z : new int[]{t - 1, t + 1}) {
                set(pos, ox + dx, BASE_Y + 1, oz + z, air);
                set(pos, ox + dx, BASE_Y + 2, oz + z, air);
            }
        }
    }

    /** Lamp posts on a grid across an open-sky room: no ceiling to hang lights from. */
    private void lampPosts(BlockPos.MutableBlockPos pos, Room room) {
        int ox = room.min.getX(), oz = room.min.getZ();
        BlockState post = Blocks.DARK_OAK_FENCE.defaultBlockState();
        BlockState light = theme.light.defaultBlockState();
        for (int x = 11; x < ROOM - 2; x += 11) {
            for (int z = 11; z < ROOM - 2; z += 11) {
                for (int y = BASE_Y + 1; y <= BASE_Y + 4; y++) set(pos, ox + x, y, oz + z, post);
                set(pos, ox + x, BASE_Y + 5, oz + z, light);
            }
        }
    }

    /**
     * An open-sky city block: two to four small houses in the corners (cover to fight round, with a door
     * facing the square), lamp posts, and the square in the middle kept clear.
     */
    private void cityBlock(BlockPos.MutableBlockPos pos, Room room) {
        lampPosts(pos, room);
        int ox = room.min.getX(), oz = room.min.getZ();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState roofBlock = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState glass = Blocks.GLASS_PANE.defaultBlockState();
        int[][] corners = {{2, 2}, {ROOM - 2, 2}, {2, ROOM - 2}, {ROOM - 2, ROOM - 2}};
        for (int k = 0; k < 4; k++) {
            if (k >= 2 && rng.nextInt(2) == 0) continue;
            int w = 5 + rng.nextInt(3), d = 5 + rng.nextInt(3);
            int sx = corners[k][0] == 2 ? 1 : -1, sz = corners[k][1] == 2 ? 1 : -1;
            int x0 = corners[k][0] == 2 ? 3 : ROOM - 3 - w + 1;
            int z0 = corners[k][1] == 2 ? 3 : ROOM - 3 - d + 1;
            int h = 4;
            for (int x = x0; x < x0 + w; x++) {
                for (int z = z0; z < z0 + d; z++) {
                    boolean shell = x == x0 || z == z0 || x == x0 + w - 1 || z == z0 + d - 1;
                    for (int y = BASE_Y + 1; y <= BASE_Y + h; y++) set(pos, ox + x, y, oz + z, shell ? wall() : air);
                    set(pos, ox + x, BASE_Y + h + 1, oz + z, roofBlock);
                }
            }
            // Door on the side facing the square, a window either side, a light inside.
            int doorX = sx > 0 ? x0 + w - 1 : x0, doorZ = z0 + d / 2;
            set(pos, ox + doorX, BASE_Y + 1, oz + doorZ, air);
            set(pos, ox + doorX, BASE_Y + 2, oz + doorZ, air);
            int winZ = sz > 0 ? z0 + d - 1 : z0;
            set(pos, ox + x0 + w / 2, BASE_Y + 2, oz + winZ, glass);
            set(pos, ox + x0 + w / 2, BASE_Y + h + 1, oz + z0 + d / 2, theme.light.defaultBlockState());
            if (theme.haunted()) {
                // Nobody has lived here for a long time.
                for (int[] c : new int[][]{{x0 + 1, z0 + 1}, {x0 + w - 2, z0 + 1}, {x0 + 1, z0 + d - 2}, {x0 + w - 2, z0 + d - 2}}) {
                    if (rng.nextBoolean()) set(pos, ox + c[0], BASE_Y + h, oz + c[1], Blocks.COBWEB.defaultBlockState());
                }
            }
            if (theme.overgrown()) {
                // Ruins: chunks of wall and roof fallen in, moss over what's left.
                for (int i = 0; i < 10; i++) {
                    int x = x0 + rng.nextInt(w), z = z0 + rng.nextInt(d);
                    int y = BASE_Y + 3 + rng.nextInt(h - 1);
                    set(pos, ox + x, y, oz + z, air);
                }
                for (int x = x0; x < x0 + w; x++) {
                    for (int z = z0; z < z0 + d; z++) if (rng.nextInt(3) == 0) set(pos, ox + x, BASE_Y + h + 1, oz + z, Blocks.MOSS_BLOCK.defaultBlockState());
                }
            }
        }
        if (theme.overgrown()) {
            // A big tree or two growing up through the square.
            int trees = 1 + rng.nextInt(2);
            for (int t = 0; t < trees; t++) {
                int x = rng.nextBoolean() ? MID - 6 : MID + 6, z = rng.nextBoolean() ? MID - 6 : MID + 6;
                int h = 9 + rng.nextInt(5);
                for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) for (int y = BASE_Y + 1; y < BASE_Y + 1 + h; y++) set(pos, ox + x + dx, y, oz + z + dz, Blocks.JUNGLE_LOG.defaultBlockState());
                canopy(pos, ox + x, BASE_Y + h, oz + z, 5, Blocks.JUNGLE_LEAVES);
                canopy(pos, ox + x, BASE_Y + h + 2, oz + z, 3, Blocks.JUNGLE_LEAVES);
            }
        }
    }

    /** Knocks the wall between two cave rooms through, nearly full width, and roofs over the gap. */
    private void buildOpening(int cx, int cz, boolean eastward) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        int top = BASE_Y + ROOM_HEIGHT + 1;
        BlockPos min = rooms[cx][cz].min;
        int half = MID - 2;
        for (int a = ROOM - 1; a <= CELL; a++) {
            boolean doorway = a == ROOM - 1 || a == CELL;
            for (int w = -half - 1; w <= half + 1; w++) {
                int wx = eastward ? min.getX() + a : min.getX() + MID + w;
                int wz = eastward ? min.getZ() + MID + w : min.getZ() + a;
                boolean side = Math.abs(w) == half + 1;
                if (doorway && side) continue;
                if (theme.openSky()) {
                    BlockState barrier = Blocks.BARRIER.defaultBlockState();
                    if (!doorway) {
                        set(pos, wx, BASE_Y, wz, ground(null));
                        set(pos, wx, SKY_Y, wz, barrier);
                    }
                    for (int y = BASE_Y + 1; y < SKY_Y; y++) {
                        set(pos, wx, y, wz, !side ? air : y < CITY_WALL_Y ? wall() : y == CITY_WALL_Y ? Blocks.STONE_BRICK_WALL.defaultBlockState() : barrier);
                    }
                    continue;
                }
                if (!doorway) {
                    set(pos, wx, BASE_Y, wz, ground(null));
                    set(pos, wx, top, wz, wall());
                }
                for (int y = BASE_Y + 1; y < top; y++) set(pos, wx, y, wz, side ? wall() : air);
            }
        }
        for (int a = ROOM + 1; a < CELL; a += 6) {
            for (int w = -6; w <= 6; w += 6) {
                if (Math.abs(w) >= half) continue;
                hiddenLight(pos.set(min.getX() + (eastward ? a : MID + w), BASE_Y + HIDDEN_LIGHT_Y, min.getZ() + (eastward ? MID + w : a)));
            }
        }
        if (theme.openSky()) return;
        // Torches of the theme's light along the arch so the gap isn't a dark band.
        BlockState light = theme.light.defaultBlockState();
        int mid = (ROOM + CELL) / 2;
        for (int w : new int[]{-half + 3, 0, half - 3}) {
            int wx = eastward ? min.getX() + mid : min.getX() + MID + w;
            int wz = eastward ? min.getZ() + MID + w : min.getZ() + mid;
            set(pos, wx, top, wz, light);
        }
    }

    /** The corridor east (or south) out of the room in cell cx, cz. */
    private void buildHall(int cx, int cz, boolean eastward) {
        if (eastward ? openEast[cx][cz] : openSouth[cx][cz]) {
            buildOpening(cx, cz, eastward);
            return;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState light = theme.light.defaultBlockState();
        int hallTop = BASE_Y + HALL_HEIGHT + 1;
        BlockPos min = rooms[cx][cz].min;
        // On open-sky floors corridors are streets: open above (under the barrier roof), low walls either side.
        boolean street = theme.openSky() && !rooms[cx][cz].isHaven() && !(eastward ? rooms[cx + 1][cz] : rooms[cx][cz + 1]).isHaven();
        for (int a = ROOM - 1; a <= CELL; a++) {
            boolean doorway = a == ROOM - 1 || a == CELL;
            for (int w = -HALL_HALF - 1; w <= HALL_HALF + 1; w++) {
                int wx = eastward ? min.getX() + a : min.getX() + MID + w;
                int wz = eastward ? min.getZ() + MID + w : min.getZ() + a;
                boolean side = Math.abs(w) == HALL_HALF + 1;
                if (doorway && side) continue;
                if (street) {
                    BlockState barrier = Blocks.BARRIER.defaultBlockState();
                    if (!doorway) {
                        set(pos, wx, BASE_Y, wz, (w + a) % 4 == 0 ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
                        set(pos, wx, SKY_Y, wz, barrier);
                    }
                    for (int y = BASE_Y + 1; y < SKY_Y; y++) {
                        BlockState st = !side ? (doorway && y > CITY_WALL_Y ? wall() : air)
                                : y < CITY_WALL_Y - 3 ? wall() : y == CITY_WALL_Y - 3 ? Blocks.STONE_BRICK_WALL.defaultBlockState() : barrier;
                        if (doorway && !side && y < CITY_WALL_Y) st = air;
                        if (doorway && !side && y >= CITY_WALL_Y) st = barrier;
                        set(pos, wx, y, wz, st);
                    }
                    if (!doorway && side && a == (ROOM + CELL) / 2) set(pos, wx, BASE_Y + 4, wz, light);
                    continue;
                }
                if (!doorway) {
                    set(pos, wx, BASE_Y, wz, ground(null));
                    set(pos, wx, hallTop, wz, a == (ROOM + CELL) / 2 && w == 0 ? light : wall());
                }
                for (int y = BASE_Y + 1; y < hallTop; y++) set(pos, wx, y, wz, side ? wall() : air);
                if (theme.railYard() && w == 0 && !doorway) {
                    set(pos, wx, BASE_Y, wz, Blocks.GRAVEL.defaultBlockState());
                    set(pos, wx, BASE_Y + 1, wz, Blocks.RAIL.defaultBlockState());
                }
            }
        }
        for (int a = ROOM + 1; a < CELL; a += 5) {
            hiddenLight(pos.set(min.getX() + (eastward ? a : MID), BASE_Y + HIDDEN_LIGHT_Y, min.getZ() + (eastward ? MID : a)));
        }
    }

    /**
     * A walkway two blocks wide round the walls at {@link #LEDGE_Y}, reached by a staircase in one corner,
     * so ranged crawlers (and monsters) can fight from above. It stops short of the doorways.
     */
    private void ledge(BlockPos.MutableBlockPos pos, Room room, int top) {
        int ox = room.min.getX(), oz = room.min.getZ(), y = BASE_Y + LEDGE_Y;
        BlockState deck = theme.pillar.defaultBlockState();
        BlockState rail = Blocks.IRON_BARS.defaultBlockState();
        int gap = HALL_HALF + 2;
        for (int a = 1; a < ROOM - 1; a++) {
            for (int b = 1; b <= 3; b++) {
                boolean inner = b == 3;
                boolean nearDoor = Math.abs(a - MID) <= gap;
                if (nearDoor) continue;
                int[][] spots = {{a, b}, {a, ROOM - 1 - b}, {b, a}, {ROOM - 1 - b, a}};
                for (int[] p : spots) {
                    if (inner) {
                        if (p[0] < 3 || p[1] < 3 || p[0] > ROOM - 4 || p[1] > ROOM - 4) continue;
                        set(pos, ox + p[0], y + 1, oz + p[1], rail);
                    } else {
                        set(pos, ox + p[0], y, oz + p[1], deck);
                    }
                }
            }
        }
        // Stairs up along the west wall from the north-west corner, one step a block.
        BlockState step = Blocks.STONE_BRICK_STAIRS.defaultBlockState()
                .setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.NORTH);
        for (int i = 0; i < LEDGE_Y; i++) {
            int z = 3 + LEDGE_Y - i;
            for (int x = 1; x <= 2; x++) {
                set(pos, ox + x, BASE_Y + 1 + i, oz + z, step);
                for (int fill = BASE_Y + 1; fill < BASE_Y + 1 + i; fill++) set(pos, ox + x, fill, oz + z, deck);
                // Headroom: the walkway is cut away over the lower steps.
                if (i < LEDGE_Y - 1) set(pos, ox + x, y, oz + z, Blocks.AIR.defaultBlockState());
            }
        }
    }

    /** The stairwell is a 3x3 pad in the middle of the guardian's room. */
    private void setStairs(boolean open) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState state = (open ? Blocks.SEA_LANTERN : Blocks.CRYING_OBSIDIAN).defaultBlockState();
        BlockPos c = bossRoom.center();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) set(pos, c.getX() + dx, BASE_Y, c.getZ() + dz, state);
        }
    }

    // ---------------------------------------------------------------- queries

    /** The room whose interior contains this position, or null in corridors and outside the floor. */
    public Room roomAt(BlockPos p) {
        int rx = p.getX() - origin.getX(), rz = p.getZ() - origin.getZ();
        int cx = Math.floorDiv(rx, CELL), cz = Math.floorDiv(rz, CELL);
        if (cx < 0 || cz < 0 || cx >= grid || cz >= grid) return null;
        int lx = rx - cx * CELL, lz = rz - cz * CELL;
        if (lx < 1 || lz < 1 || lx > ROOM - 2 || lz > ROOM - 2) return null;
        return rooms[cx][cz];
    }

    /** The grid cell a position is in (corridors count with the room they lead out of), or null off the floor. */
    int[] cellOf(BlockPos p) {
        int cx = Math.floorDiv(p.getX() - origin.getX(), CELL), cz = Math.floorDiv(p.getZ() - origin.getZ(), CELL);
        if (cx < 0 || cz < 0 || cx >= grid || cz >= grid) return null;
        return new int[]{cx, cz};
    }

    /** The neighbouring cell on the shortest corridor route from one cell to another. */
    int[] stepToward(int fx, int fz, int tx, int tz) {
        int[][] dist = distancesFrom(tx, tz);
        int[] best = {fx, fz};
        int bestD = dist[fx][fz];
        if (fx + 1 < grid && east[fx][fz] && dist[fx + 1][fz] >= 0 && dist[fx + 1][fz] < bestD) { best = new int[]{fx + 1, fz}; bestD = dist[fx + 1][fz]; }
        if (fx > 0 && east[fx - 1][fz] && dist[fx - 1][fz] >= 0 && dist[fx - 1][fz] < bestD) { best = new int[]{fx - 1, fz}; bestD = dist[fx - 1][fz]; }
        if (fz + 1 < grid && south[fx][fz] && dist[fx][fz + 1] >= 0 && dist[fx][fz + 1] < bestD) { best = new int[]{fx, fz + 1}; bestD = dist[fx][fz + 1]; }
        if (fz > 0 && south[fx][fz - 1] && dist[fx][fz - 1] >= 0 && dist[fx][fz - 1] < bestD) best = new int[]{fx, fz - 1};
        return best;
    }

    public int combatRooms() {
        int n = 0;
        for (Room[] row : rooms) for (Room r : row) if (r.isCombat()) n++;
        return n;
    }

    public int clearedRooms() {
        int n = 0;
        for (Room[] row : rooms) for (Room r : row) if (r.isCombat() && r.cleared) n++;
        return n;
    }

    public int roomCount() {
        return grid * grid;
    }

    /** One letter per room, row by row: S start, R rest stop, M monsters, T treasure, B boss. */
    public String describe() {
        StringBuilder sb = new StringBuilder();
        for (int z = 0; z < grid; z++) {
            for (int x = 0; x < grid; x++) {
                RoomType t = rooms[x][z].type;
                sb.append(t == RoomType.SAFE ? 'R' : t.name().charAt(0));
            }
            sb.append(' ');
        }
        return sb.toString().trim();
    }

    // ---------------------------------------------------------------- ticking

    public void tick() {
        if (closed) return;
        // About a third of each tick goes to building whatever of the floor isn't up yet.
        if (!pendingBuild.isEmpty()) {
            buildSome(15_000_000L);
            if (pendingBuild.isEmpty()) DungeonCrawl.LOG.info("Floor {} finished building after {} ticks", number, age);
        }
        age++;
        ticksLeft--;
        List<ServerPlayer> here = run.playersOnFloor(number, false);

        if (age % 5 == 0) {
            for (ServerPlayer player : run.playersOnFloor(number, true)) {
                Room room = roomAt(player.blockPosition());
                if (room == null) continue;
                room.seen = true;
                if (!room.activated && ready(room)) activate(room, player);
                if (room.isHaven() && age % 40 == 0) {
                    player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1, true, false, true));
                }
                if (room == bossRoom && stairsOpen && onStairs(player)) {
                    run.descend(player, this);
                    if (closed) return;
                }
            }
        }

        if (age % 20 == 0) {
            Minimap.update(this);
            unstickClimbers();
            for (UUID id : mobRooms.keySet()) {
                Mob mob = loaded(id);
                if (mob != null) Monsters.tickSummoner(mob, level, age);
            }
            recentlyHurt.entrySet().removeIf(e -> {
                if (age - e.getValue() < 200) return false;
                Mob mob = loaded(e.getKey());
                if (mob != null) mob.setCustomNameVisible(false);
                return true;
            });
        }
        if (age % 10 == 0) {
            evictFromHavens();
            if (bossBar != null) {
                Mob boss = loaded(bossId);
                if (boss != null) bossBar.setProgress(Math.max(0f, Math.min(1f, boss.getHealth() / boss.getMaxHealth())));
                syncBar(bossBar, here);
            }
            if (stairsOpen) {
                BlockPos c = bossRoom.center();
                level.sendParticles(ParticleTypes.END_ROD, c.getX() + 0.5, c.getY() + 0.6, c.getZ() + 0.5, 6, 0.9, 0.5, 0.9, 0.01);
            }
        }

        if (age % 20 == 0) {
            int seconds = Math.max(0, ticksLeft / 20);
            float progress = Math.max(0f, Math.min(1f, ticksLeft / (float) totalTicks));
            timerBar.setProgress(progress);
            timerBar.setColor(seconds <= 60 ? BossEvent.BossBarColor.RED : progress < 0.35f ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.GREEN);
            timerBar.setName(Component.literal("Floor " + number + " · " + theme.title + " — collapse in " + clock(seconds))
                    .withColor(theme.color));
            syncBar(timerBar, here);

            if (seconds == 3600 || seconds == 1800 || seconds == 900 || seconds == 300 || seconds == 60 || seconds == 30) {
                Announcer.say(here, "Floor " + number + " collapses in " + (seconds >= 3600 ? "an hour" : seconds >= 60 ? seconds / 60 + " minute" + (seconds >= 120 ? "s" : "") : seconds + " seconds")
                        + ". " + (stairsOpen ? "The stairs are open. Use them." : "The guardian is still alive. Just saying."));
                for (ServerPlayer p : here) Announcer.sound(p, SoundEvents.BELL_BLOCK, 0.7f);
            } else if (seconds <= 10 && seconds > 0) {
                for (ServerPlayer p : here) {
                    p.sendSystemMessage(Component.literal("Collapse in " + seconds + "...").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
                    Announcer.sound(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.6f);
                }
            }
        }

        Wilds.tick(this);
        if (ticksLeft <= 0) collapse();
    }

    public static String clock(int seconds) {
        if (seconds >= 3600) return String.format("%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    private void syncBar(ServerBossEvent bar, List<ServerPlayer> here) {
        for (ServerPlayer p : new ArrayList<>(bar.getPlayers())) if (!here.contains(p)) bar.removePlayer(p);
        for (ServerPlayer p : here) bar.addPlayer(p);
    }

    private boolean onStairs(ServerPlayer player) {
        BlockPos c = bossRoom.center();
        BlockPos p = player.blockPosition();
        return Math.abs(p.getX() - c.getX()) <= 1 && Math.abs(p.getZ() - c.getZ()) <= 1 && p.getY() <= c.getY() + 1;
    }

    /**
     * Looks a tracked mob up by id. Chunks can unload and reload behind the party, which replaces the
     * entity object, so nothing here holds on to entity references.
     */
    Mob loaded(UUID id) {
        return id != null && level.getEntity(id) instanceof Mob mob && mob.isAlive() ? mob : null;
    }

    /**
     * Spiders climb walls, and in these rooms they end up clinging to the ceiling out of reach.
     * Any climber that gets high up is put back on the floor below it.
     */
    private void unstickClimbers() {
        for (UUID id : mobRooms.keySet()) {
            Mob mob = loaded(id);
            if (mob == null || !(mob instanceof net.minecraft.world.entity.monster.spider.Spider)) continue;
            if (mob.getY() < BASE_Y + 2.5) continue;
            BlockPos below = BlockPos.containing(mob.getX(), BASE_Y + 1, mob.getZ());
            if (level.getBlockState(below).isAir() && level.getBlockState(below.above()).isAir()) {
                mob.teleportTo(mob.getX(), BASE_Y + 1, mob.getZ());
            } else {
                Room home = mobRooms.get(id);
                BlockPos c = home.center();
                mob.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
            }
            mob.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        }
    }

    /** Monsters that wander into a safe room are put back where they came from. */
    private void evictFromHavens() {
        for (Map.Entry<UUID, Room> e : mobRooms.entrySet()) {
            Mob mob = loaded(e.getKey());
            if (mob == null) continue;
            Room in = roomAt(mob.blockPosition());
            if (in == null || !in.isHaven()) continue;
            BlockPos c = e.getValue().center();
            mob.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
            mob.setTarget(null);
        }
    }

    // ---------------------------------------------------------------- rooms coming alive

    /**
     * Right after a teleport the chunks under a room may not be ticking entities yet, and anything
     * spawned into them would be invisible until they catch up. Rooms wait for their chunks.
     */
    private boolean ready(Room room) {
        for (int[] c : new int[][]{{1, 1}, {1, ROOM - 2}, {ROOM - 2, 1}, {ROOM - 2, ROOM - 2}}) {
            if (!level.isPositionEntityTicking(room.min.offset(c[0], 1, c[1]))) return false;
        }
        return true;
    }

    private void activate(Room room, ServerPlayer trigger) {
        room.activated = true;
        Wilds.onEnter(this, room);
        int party = Math.max(1, run.aliveCount());
        double partyScale = 1.0 + 0.4 * (party - 1);

        switch (room.type) {
            case START, SAFE -> spawnTrader(room);
            case MONSTER, TREASURE -> {
                int count = room.planned - (room.district ? 1 : 0);
                for (int i = 0; i < count; i++) {
                    EntityType<? extends Mob> wild = Wilds.pick(this, room, rng);
                    spawnMob(room, wild != null ? wild : theme.mobs.get(rng.nextInt(theme.mobs.size())), trigger, false, party);
                }
                if (room.district) {
                    Mob boss = spawnMob(room, theme.mobs.get(rng.nextInt(theme.mobs.size())), trigger, false, party, Kind.DISTRICT);
                    if (boss != null) {
                        districtBosses.add(boss.getUUID());
                        Wilds.onDistrict(this, room, boss);
                        Announcer.say(run.playersOnFloor(number, false), "District boss: " + districtNames.get(boss.getUUID())
                                + ". Word is it carries a map to the stairs. Word is also that it bites.");
                    }
                }
            }
            case BOSS -> {
                Mob boss = spawnMob(room, theme.boss, trigger, true, party);
                bossId = boss == null ? null : boss.getUUID();
                int adds = room.planned - 1;
                for (int i = 0; i < adds; i++) {
                    spawnMob(room, theme.mobs.get(rng.nextInt(theme.mobs.size())), trigger, false, party);
                }
                if (boss != null) Wilds.onBoss(this, room, boss, trigger, rng);
                if (boss != null) {
                    bossBar = new ServerBossEvent(UUID.randomUUID(), Component.literal(theme.bossName).withStyle(ChatFormatting.RED),
                            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
                    List<ServerPlayer> here = run.playersOnFloor(number, false);
                    Announcer.say(here, String.format(Announcer.pick(Announcer.BOSS_SPAWN), theme.bossName));
                    for (ServerPlayer p : here) Announcer.sound(p, SoundEvents.WITHER_SPAWN, 1.0f);
                } else {
                    openStairs();
                }
            }
        }
        if (room.isCombat() && room.mobs.isEmpty()) clearRoom(room);
    }

    private void spawnTrader(Room room) {
        spawnTrader(room, 3.5, 90f, "Quartermaster", Loot.shopOffers(number, level));
        spawnTrader(room, -3.5, -90f, "Pawnbroker", Loot.pawnOffers());
    }

    private void spawnTrader(Room room, double dx, float yaw, String name, net.minecraft.world.item.trading.MerchantOffers stock) {
        WanderingTrader trader = EntityTypes.WANDERING_TRADER.create(level, EntitySpawnReason.EVENT);
        if (trader == null) return;
        BlockPos c = room.center();
        trader.snapTo(c.getX() + 0.5 + dx, c.getY(), c.getZ() + 0.5, yaw, 0f);
        trader.setNoAi(true);
        trader.setPermanentlyInvulnerable(true);
        trader.setPersistenceRequired();
        trader.setDespawnDelay(0);
        trader.setSilent(true);
        // Kept short: the trade window prints this name next to its own "Trades" label.
        trader.setCustomName(Component.literal(name).withStyle(ChatFormatting.GREEN));
        // Shown when you look at the trader; always-on tags are huge up close and cover the side panel.
        trader.setCustomNameVisible(false);
        tag(trader);
        trader.getOffers().clear();
        trader.getOffers().addAll(stock);
        level.addFreshEntity(trader);
        traders.add(trader.getUUID());
    }

    private BlockPos spawnSpot(Room room, ServerPlayer avoid) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int attempt = 0; attempt < 16; attempt++) {
            int x = room.min.getX() + 2 + rng.nextInt(ROOM - 4);
            int z = room.min.getZ() + 2 + rng.nextInt(ROOM - 4);
            pos.set(x, BASE_Y + 1, z);
            if (!level.getBlockState(pos).isAir()) continue;
            if (avoid != null && avoid.blockPosition().distSqr(pos) < 25 && attempt < 12) continue;
            return pos.immutable();
        }
        return room.center();
    }

    /** EXTRA: an ordinary monster of exactly the type asked for (never swapped for a custom one, never elite). */
    enum Kind { NORMAL, ELITE, DISTRICT, GUARDIAN, EXTRA }

    static final List<String> ELITE_TITLES = List.of("Swift", "Armored", "Hulking", "Frenzied");
    static final List<String> DISTRICT_NAMES = List.of("Gristle the Mean", "Old Mother Rot", "Spindleshanks", "Captain Bunions",
            "The Tax Man", "Big Ugly Dennis", "Lady Pustule", "Sir Reginald Gutworth", "Knuckles McGee", "The Damp Baron");

    final java.util.Set<UUID> districtBosses = new java.util.HashSet<>();
    final java.util.Set<UUID> elites = new java.util.HashSet<>();
    final Map<UUID, String> districtNames = new HashMap<>();
    /** Each monster's name without its health bar, so the bar can be redrawn as it takes damage. */
    final Map<UUID, Component> baseNames = new HashMap<>();
    /** Ordinary monsters showing their health bar because they were hit, and when. */
    final Map<UUID, Integer> recentlyHurt = new HashMap<>();
    /** For the Overseer's recap when the party moves on. */
    final Map<String, Integer> killsBy = new HashMap<>();
    int totalMonsters;
    int monstersKilled;
    int deaths;
    int startAge;

    private Mob spawnMob(Room room, EntityType<? extends Mob> type, ServerPlayer trigger, boolean isBoss, int party) {
        Kind kind = isBoss ? Kind.GUARDIAN : rng.nextDouble() < Math.min(0.2, 0.05 + 0.01 * number) ? Kind.ELITE : Kind.NORMAL;
        return spawnMob(room, type, trigger, isBoss, party, kind);
    }

    private Mob spawnMob(Room room, EntityType<? extends Mob> type, ServerPlayer trigger, boolean isBoss, int party, Kind kind) {
        // Some ordinary monsters come from the JSON monster list (see MONSTERS.md) instead of the theme's own mobs.
        Monsters.Def def = null;
        if ((kind == Kind.NORMAL || kind == Kind.ELITE) && !Wilds.ownRoster(room) && rng.nextInt(100) < 40) def = Monsters.pick(number, theme.name(), rng);
        Mob mob = def != null ? Monsters.create(def, level) : null;
        if (mob == null) {
            def = null;
            mob = type.create(level, EntitySpawnReason.EVENT);
        }
        if (mob == null) return null;
        BlockPos spot = isBoss ? room.center() : spawnSpot(room, trigger);
        mob.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, rng.nextFloat() * 360f, 0f);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), EntitySpawnReason.EVENT, null);
        mob.setPersistenceRequired();
        mob.setCanPickUpLoot(false);
        tag(mob);
        Wilds.prepare(this, room, mob, rng);

        double healthScale = 1.0 + 0.25 * (number - 1);
        // Damage grows a little more gently than health, so the deepest floors stay survivable.
        double damageScale = 1.0 + 0.10 * (number - 1);
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        AttributeInstance damage = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (isBoss) {
            if (health != null) health.setBaseValue((60 + 40 * number) * (1.0 + 0.5 * (party - 1)));
            if (damage != null) damage.setBaseValue(damage.getBaseValue() * damageScale * 1.5);
            AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
            if (scale != null) scale.setBaseValue(type == EntityTypes.RAVAGER ? 1.5 : type == EntityTypes.ELDER_GUARDIAN ? 1.3 : 1.8);
            AttributeInstance follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
            if (follow != null) follow.setBaseValue(48);
            baseNames.put(mob.getUUID(), Component.literal(theme.bossName).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            mob.setCustomNameVisible(true);
        } else if (kind == Kind.DISTRICT) {
            if (health != null) health.setBaseValue((30 + 20 * number) * (1.0 + 0.5 * (party - 1)));
            if (damage != null) damage.setBaseValue(damage.getBaseValue() * damageScale * 1.3);
            AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
            if (scale != null) scale.setBaseValue(1.4);
            String name = DISTRICT_NAMES.get(rng.nextInt(DISTRICT_NAMES.size()));
            districtNames.put(mob.getUUID(), name);
            baseNames.put(mob.getUUID(), Component.literal("District Boss ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(name).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)));
            mob.setGlowingTag(true);
            mob.setCustomNameVisible(true);
        } else {
            if (health != null) health.setBaseValue(health.getBaseValue() * healthScale);
            if (damage != null) damage.setBaseValue(damage.getBaseValue() * damageScale);
            MutableComponent name = Component.literal("Lv." + number + " ").withStyle(ChatFormatting.GRAY);
            if (kind == Kind.ELITE) {
                String title = ELITE_TITLES.get(rng.nextInt(ELITE_TITLES.size()));
                elites.add(mob.getUUID());
                mob.addTag("dungeoncrawl_elite");
                if (health != null) health.setBaseValue(health.getBaseValue() * 1.8);
                switch (title) {
                    case "Swift" -> mob.addEffect(new MobEffectInstance(MobEffects.SPEED, MobEffectInstance.INFINITE_DURATION, 1));
                    case "Armored" -> mob.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 0));
                    case "Frenzied" -> mob.addEffect(new MobEffectInstance(MobEffects.STRENGTH, MobEffectInstance.INFINITE_DURATION, 0));
                    default -> {
                        AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
                        if (scale != null) scale.setBaseValue(1.3);
                        if (health != null) health.setBaseValue(health.getBaseValue() * 1.3);
                    }
                }
                name.append(Component.literal("Elite " + title + " ").withStyle(ChatFormatting.GOLD));
                mob.setCustomNameVisible(true);
            }
            Component wildName = Wilds.label(room, mob);
            name.append(def != null ? Component.literal(def.name).withColor(Monsters.color(def))
                    : wildName != null ? wildName : type.getDescription().copy().withColor(theme.color));
            baseNames.put(mob.getUUID(), name);
        }
        if (def != null) Monsters.apply(mob, def);
        mob.setHealth(mob.getMaxHealth());
        updateHealthName(mob);

        level.addFreshEntityWithPassengers(mob);
        if (trigger != null && trigger.isAlive()) mob.setTarget(trigger);
        room.mobs.add(mob.getUUID());
        mobRooms.put(mob.getUUID(), room);
        return mob;
    }

    /** One more ordinary monster in a room that is already awake (Kiwi, for instance). */
    Mob spawnExtraInRoom(Room room, EntityType<? extends Mob> type, ServerPlayer trigger) {
        return spawnMob(room, type, trigger, false, Math.max(1, run.aliveCount()), Kind.EXTRA);
    }

    /** Big Tina's fight ends without a kill: everything in her room leaves, the stairs open, and everyone is rewarded. */
    void endPeacefully(ServerPlayer hero) {
        Room room = bossRoom;
        Vec3Holder at = new Vec3Holder();
        for (UUID id : new ArrayList<>(room.mobs)) {
            Mob mob = loaded(id);
            if (mob != null) {
                if (id.equals(kiwiId)) at.v = mob.position();
                mob.discard();
            }
            monstersKilled++;
            mobRooms.remove(id);
            baseNames.remove(id);
            elites.remove(id);
        }
        room.mobs.clear();
        kiwiId = null;
        bossId = null;
        if (bossBar != null) {
            bossBar.removeAllPlayers();
            bossBar = null;
        }
        Wilds.reunion(this, at.v != null ? at.v : net.minecraft.world.phys.Vec3.atBottomCenterOf(room.center().offset(3, 0, 3)));
        List<ServerPlayer> here = run.playersOnFloor(number, false);
        Announcer.say(here, hero.getName().getString() + " gave Kiwi the potion. Big Tina remembers her mother, and the show is over. "
                + "Not a single death. The audience is booing. I'm not. I'm not crying either. Stairs are open.");
        for (ServerPlayer p : run.playersOnFloor(number, true)) {
            Loot.give(p, Loot.box(Loot.Tier.GOLD, "Encore"));
            Achievement.grant(p, Achievement.RECITAL);
        }
        openStairs();
        if (!room.cleared) clearRoom(room);
    }

    private static final class Vec3Holder {
        net.minecraft.world.phys.Vec3 v;
    }

    /** Redraws the monster's name with a health bar after it. */
    void updateHealthName(Mob mob) {
        Component base = baseNames.get(mob.getUUID());
        if (base == null) return;
        float frac = Math.max(0, Math.min(1, mob.getHealth() / mob.getMaxHealth()));
        int filled = Math.round(frac * 10);
        ChatFormatting color = frac > 0.6 ? ChatFormatting.GREEN : frac > 0.3 ? ChatFormatting.YELLOW : ChatFormatting.RED;
        mob.setCustomName(base.copy().append(" ")
                .append(Component.literal("■".repeat(filled)).withStyle(color))
                .append(Component.literal("■".repeat(10 - filled)).withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(" " + (int) Math.ceil(mob.getHealth())).withStyle(ChatFormatting.WHITE)));
    }

    /** Called when a monster on this floor is hurt: show its health bar. */
    boolean onMobDamaged(LivingEntity entity) {
        if (!(entity instanceof Mob mob) || !baseNames.containsKey(mob.getUUID())) return false;
        // Ordinary monsters show their name and bar for a while after they're hit, so you see the ones
        // you're fighting without every monster in the room labelled. Elites, district bosses and
        // guardians show theirs all the time.
        updateHealthName(mob);
        if (mob.isAlive() && !mob.isCustomNameVisible()) {
            mob.setCustomNameVisible(true);
            recentlyHurt.put(mob.getUUID(), age);
        } else if (recentlyHurt.containsKey(mob.getUUID())) {
            recentlyHurt.put(mob.getUUID(), age);
        }
        return true;
    }

    /** A compass that points at this floor's stairwell. */
    ItemStack stairsCompass() {
        ItemStack compass = new ItemStack(Items.COMPASS);
        compass.set(net.minecraft.core.component.DataComponents.LODESTONE_TRACKER, new net.minecraft.world.item.component.LodestoneTracker(
                java.util.Optional.of(net.minecraft.core.GlobalPos.of(DungeonCrawl.DUNGEON, bossRoom.center())), false));
        compass.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Stairwell Map (Floor " + number + ")")
                .withStyle(st -> st.withItalic(false).withColor(ChatFormatting.YELLOW)));
        java.util.List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap("Points at this floor's stairwell, where the guardian waits. Only works on floor " + number + "."))
            lore.add(Component.literal(line).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GRAY)));
        compass.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(lore));
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putString(Run.FLOOR_ITEM_TAG, "map");
        compass.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        return compass;
    }

    // ---------------------------------------------------------------- things dying

    /** Returns true if the dead entity belonged to this floor. */
    public boolean onMobDeath(LivingEntity entity, DamageSource source) {
        if (extras.remove(entity.getUUID()) != null) {
            baseNames.remove(entity.getUUID());
            Wilds.onExtraDeath(this, entity, source);
            run.onKill(this, entity, source, false);
            return true;
        }
        if (entity.getUUID().equals(kiwiId)) {
            kiwiId = null;
            Wilds.onKiwiDeath(this);
        }
        Room room = mobRooms.remove(entity.getUUID());
        if (room == null) return false;
        room.mobs.remove(entity.getUUID());
        boolean wasBoss = entity.getUUID().equals(bossId);
        monstersKilled++;
        boolean elite = elites.remove(entity.getUUID());
        boolean district = districtBosses.remove(entity.getUUID());
        baseNames.remove(entity.getUUID());

        if (rng.nextInt(2) == 0 || wasBoss || elite || district) {
            int coins = wasBoss ? 10 + 5 * number : district ? 6 + 3 * number : 1 + number / 3;
            entity.spawnAtLocation(level, Loot.coins(elite ? coins * 3 : coins));
        }
        Monsters.onDeath(entity, level, number, rng);
        // Bomb parts: monsters carry odds and ends.
        if (elite || district || rng.nextInt(100) < 35) entity.spawnAtLocation(level, Bombs.randomPart(rng));
        run.onKill(this, entity, source, wasBoss);
        if (district) run.onDistrictBossKill(this, districtNames.getOrDefault(entity.getUUID(), "the district boss"));

        if (wasBoss) {
            bossId = null;
            if (bossBar != null) {
                bossBar.removeAllPlayers();
                bossBar = null;
            }
            Announcer.say(run.playersOnFloor(number, false), String.format(Announcer.pick(Announcer.BOSS_DEAD), theme.bossName));
            openStairs();
        }
        if (room.mobs.isEmpty() && !room.cleared) clearRoom(room);
        return true;
    }

    private void openStairs() {
        stairsOpen = true;
        setStairs(true);
        BlockPos c = bossRoom.center();
        level.playSound(null, c, SoundEvents.END_PORTAL_SPAWN, SoundSource.BLOCKS, 0.6f, 1.2f);
    }

    private void clearRoom(Room room) {
        room.cleared = true;
        List<ServerPlayer> alive = run.playersOnFloor(number, true);
        for (ServerPlayer p : alive) {
            run.roomReward(p, 2 + number / 2);
            run.addXp(p, 8 * number);
            Store.get(p.getUUID()).roomsCleared++;
            Achievement.grant(p, Achievement.ROOM_SERVICE);
            Announcer.sound(p, SoundEvents.PLAYER_LEVELUP, 1.6f);
        }
        if (rng.nextInt(3) == 0) Announcer.say(alive, Announcer.pick(Announcer.ROOM_CLEARED));

        if (room.type == RoomType.TREASURE) {
            BlockPos chestPos = room.center();
            level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
            if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                int slot = 11;
                for (int i = 0; i < Math.max(1, alive.size()); i++) chest.setItem(slot++ % 27, Loot.box(Loot.Tier.forFloor(number)));
                chest.setItem(slot++ % 27, Loot.coins(6 + 3 * number));
                chest.setItem(slot % 27, new ItemStack(Items.COOKED_BEEF, 6));
            }
            for (ServerPlayer p : alive) Announcer.info(p, "A treasure chest has appeared in the cleared room.");
        }
        if (clearedRooms() == combatRooms()) {
            for (ServerPlayer p : alive) Achievement.grant(p, Achievement.CLEAN_SWEEP);
        }
    }

    // ---------------------------------------------------------------- ending

    private void collapse() {
        List<ServerPlayer> here = run.playersOnFloor(number, false);
        Announcer.say(here, Announcer.pick(Announcer.COLLAPSE));
        for (ServerPlayer p : here) Announcer.sound(p, SoundEvents.GENERIC_EXPLODE.value(), 0.6f);
        List<ServerPlayer> doomed = run.playersOnFloor(number, true);
        close();
        for (ServerPlayer p : doomed) run.eliminate(p);
        // Crawlers who were on the death screen or offline when it fell are lost with it.
        run.loseAbsent(number);
    }

    /** Removes everything that lives on this floor. The blocks stay; nobody is coming back for them. */
    public void close() {
        if (closed) return;
        closed = true;
        timerBar.removeAllPlayers();
        if (bossBar != null) bossBar.removeAllPlayers();
        for (UUID id : mobRooms.keySet()) {
            Mob mob = loaded(id);
            if (mob != null) mob.discard();
        }
        for (UUID id : traders) {
            Entity trader = level.getEntity(id);
            if (trader != null) trader.discard();
        }
        for (UUID id : extras.keySet()) {
            Mob mob = loaded(id);
            if (mob != null) mob.discard();
        }
        extras.clear();
        mobRooms.clear();
        traders.clear();
    }
}
