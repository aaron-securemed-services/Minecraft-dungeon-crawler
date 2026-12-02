package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** One trip into the dungeon by one party, from the first floor to victory or a full wipe. */
public final class Run {
    public static final int FINAL_FLOOR = 10;
    /** Lives in a party run, where friends can carry a ghost to the next floor. */
    public static final int PARTY_LIVES = 3;
    /** Solo crawlers get more lives, because nobody can revive them. */
    public static final int SOLO_LIVES = 5;
    private static final Identifier LEVEL_BONUS = Identifier.fromNamespaceAndPath(DungeonCrawl.MOD_ID, "level_bonus");

    public static final class Member {
        final UUID id;
        final String name;
        int lives;
        boolean ghost;
        int floor = 1;
        int kills;

        Member(ServerPlayer player) {
            this.id = player.getUUID();
            this.name = player.getScoreboardName();
        }
    }

    public final MinecraftServer server;
    public final ServerLevel level;
    public final int index;
    public final UUID leader;
    public final String leaderName;
    /** A solo run is closed to other players and ends the moment its crawler runs out of lives. */
    public final boolean solo;
    public final int maxLives;
    public final Map<UUID, Member> members = new LinkedHashMap<>();
    final Map<Integer, Floor> floors = new TreeMap<>();
    private final List<Runnable> nextTick = new ArrayList<>();
    public int deepest;
    public boolean over;
    private int age;

    public Run(MinecraftServer server, ServerLevel level, ServerPlayer leader, boolean solo) {
        this.server = server;
        this.level = level;
        this.index = Store.nextRunIndex();
        this.leader = leader.getUUID();
        this.leaderName = leader.getScoreboardName();
        this.solo = solo;
        this.maxLives = solo ? SOLO_LIVES : PARTY_LIVES;
    }

    // ---------------------------------------------------------------- who is where

    public ServerPlayer online(Member m) {
        ServerPlayer p = server.getPlayerList().getPlayer(m.id);
        return p != null && !p.hasDisconnected() ? p : null;
    }

    public List<ServerPlayer> onlinePlayers() {
        List<ServerPlayer> out = new ArrayList<>();
        for (Member m : members.values()) {
            ServerPlayer p = online(m);
            if (p != null) out.add(p);
        }
        return out;
    }

    /** Members currently on the given floor; with aliveOnly, ghosts and players on the death screen are left out. */
    public List<ServerPlayer> playersOnFloor(int floor, boolean aliveOnly) {
        List<ServerPlayer> out = new ArrayList<>();
        for (Member m : members.values()) {
            if (m.floor != floor) continue;
            ServerPlayer p = online(m);
            if (p == null) continue;
            if (aliveOnly && (m.ghost || !p.isAlive() || p.level() != level)) continue;
            out.add(p);
        }
        return out;
    }

    public int aliveCount() {
        int n = 0;
        for (Member m : members.values()) if (!m.ghost && online(m) != null) n++;
        return n;
    }

    public boolean isMember(UUID id) {
        return members.containsKey(id);
    }

    private Floor floor(int number) {
        Floor floor = floors.get(number);
        if (floor != null && !floor.closed) return floor;
        floor = new Floor(this, number);
        floors.put(number, floor);
        DungeonCrawl.LOG.info("Generated floor {} ({} rooms, {}): {}", number, floor.roomCount(), floor.theme.title, floor.describe());
        if (number > deepest) {
            boolean first = deepest == 0;
            deepest = number;
            if (!first) onNewDepth(floor);
        }
        return floor;
    }

    private Floor deepestFloor() {
        return floor(Math.max(1, deepest));
    }

    // ---------------------------------------------------------------- joining and leaving

    public void start(List<ServerPlayer> players) {
        for (ServerPlayer p : players) enroll(p);
        Floor first = floor(1);
        for (ServerPlayer p : players) place(p, first);
        Announcer.say(players, String.format(Announcer.pick(Announcer.RUN_START), FINAL_FLOOR));
        Announcer.say(players, Announcer.pick(Announcer.FLOOR_START));
        for (ServerPlayer p : players) {
            Announcer.info(p, solo
                    ? "Solo crawl: you have " + maxLives + " lives and nobody to revive you. Lose them all and the run is over."
                    : "Party crawl: you each have " + maxLives + " lives. Ghosts are revived when the party reaches the next floor.");
            Announcer.info(p, "Starter kit: a sword, a shield (hold right-click to block), leather armour and bread (hold right-click to eat).");
            Announcer.info(p, "Emeralds are coins; spend them at the Quartermaster in safe rooms.");
            Announcer.info(p, "Kill the floor guardian, then stand on the glowing stairwell before the floor collapses.");
        }
    }

    public void join(ServerPlayer player) {
        enroll(player);
        place(player, deepestFloor());
        Announcer.say(onlinePlayers(), player.getScoreboardName() + " has joined the crawl. Fresh meat is always welcome.");
    }

    private void enroll(ServerPlayer player) {
        Member member = new Member(player);
        member.lives = maxLives;
        members.put(player.getUUID(), member);
        Store.PlayerData data = Store.get(player.getUUID());
        if (!data.inDungeon) {
            data.inDungeon = true;
            data.returnDim = player.level().dimension().identifier().toString();
            data.returnX = player.getX();
            data.returnY = player.getY();
            data.returnZ = player.getZ();
            data.returnGameMode = player.gameMode().getName();
        }
        player.setGameMode(GameType.ADVENTURE);
        applyLevelBonus(player);
        player.setHealth(player.getMaxHealth());
        Loot.giveStarterKit(player);
        Achievement.grant(player, Achievement.FIRST_STEPS);
    }

    private void place(ServerPlayer player, Floor floor) {
        Member m = members.get(player.getUUID());
        if (m == null) return;
        m.floor = floor.number;
        BlockPos c = floor.start.center();
        player.teleport(new TeleportTransition(level, new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 0.5), Vec3.ZERO,
                player.getYRot(), 0f, TeleportTransition.DO_NOTHING));
        player.setRemainingFireTicks(0);
        Announcer.title(player, Component.literal("Floor " + floor.number).withColor(floor.theme.color),
                Component.literal(floor.theme.title).withStyle(ChatFormatting.GRAY));

        Store.PlayerData data = Store.get(player.getUUID());
        if (!m.ghost && floor.number > data.deepestFloor) data.deepestFloor = floor.number;
        if (!m.ghost) {
            if (floor.number >= 3) Achievement.grant(player, Achievement.DEEPER);
            if (floor.number >= 5) Achievement.grant(player, Achievement.MUCH_DEEPER);
            if (floor.number >= 8) Achievement.grant(player, Achievement.ABYSS);
        }
    }

    public void leave(ServerPlayer player) {
        members.remove(player.getUUID());
        sendHome(player);
        Announcer.say(onlinePlayers(), player.getScoreboardName() + " has left the crawl. Quitters are, technically, survivors.");
    }

    /** Called when a member reconnects while the run is still going. */
    public void onRejoin(ServerPlayer player) {
        nextTick.add(() -> {
            Member m = members.get(player.getUUID());
            if (m == null || over) return;
            Floor f = floors.get(m.floor);
            if (player.level() != level || f == null || f.closed) place(player, deepestFloor());
            if (!m.ghost) applyLevelBonus(player);
        });
    }

    // ---------------------------------------------------------------- the loop

    public void tick() {
        if (over) return;
        age++;
        if (!nextTick.isEmpty()) {
            List<Runnable> tasks = new ArrayList<>(nextTick);
            nextTick.clear();
            for (Runnable r : tasks) r.run();
            if (over) return;
        }

        List<ServerPlayer> online = onlinePlayers();
        if (online.isEmpty()) {
            end(null);
            return;
        }

        for (Floor f : new ArrayList<>(floors.values())) {
            if (f.closed) continue;
            f.tick();
            if (over) return;
            // A floor everyone has moved on from is shut down early.
            if (!f.closed && f.number < deepest && membersOn(f.number) == 0) f.close();
        }
        floors.values().removeIf(f -> f.closed);

        if (age % 10 == 0) for (ServerPlayer p : online) hud(p);

        if (age % 20 == 0) {
            boolean anyAlive = false;
            for (Member m : members.values()) if (!m.ghost && online(m) != null) anyAlive = true;
            if (!anyAlive) {
                Announcer.say(online, Announcer.pick(solo ? Announcer.SOLO_DEFEAT : Announcer.DEFEAT));
                end("Defeat on floor " + deepest);
            }
        }
    }

    private int membersOn(int floor) {
        int n = 0;
        for (Member m : members.values()) if (m.floor == floor && !m.ghost && online(m) != null) n++;
        return n;
    }

    private void hud(ServerPlayer player) {
        Member m = members.get(player.getUUID());
        if (m == null) return;
        Floor f = floors.get(m.floor);
        Store.PlayerData data = Store.get(player.getUUID());
        Component bar;
        if (m.ghost) {
            bar = Component.literal("GHOST — you return when the party reaches the next floor").withStyle(ChatFormatting.GRAY);
        } else if (f == null) {
            return;
        } else {
            bar = Component.literal("Floor " + f.number).withColor(f.theme.color)
                    .append(Component.literal("  |  Rooms " + f.clearedRooms() + "/" + f.combatRooms()).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("  |  Lives " + m.lives).withStyle(m.lives > 1 ? ChatFormatting.GREEN : ChatFormatting.RED))
                    .append(Component.literal("  |  Lv." + data.level + " (" + data.xp + "/" + data.xpForNextLevel() + " xp)").withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(f.stairsOpen ? "  |  STAIRS OPEN" : "").withStyle(ChatFormatting.YELLOW));
        }
        player.sendSystemMessage(bar, true);
    }

    // ---------------------------------------------------------------- progress

    public void descend(ServerPlayer player, Floor from) {
        Member m = members.get(player.getUUID());
        if (m == null || m.ghost) return;

        if (from.ticksLeft > from.totalTicks / 2) Achievement.grant(player, Achievement.SPEED_DEMON);
        if (from.ticksLeft < 60 * 20) Achievement.grant(player, Achievement.CLOSE_CALL);
        if (members.size() >= 2 && aliveCount() == 1) Achievement.grant(player, Achievement.LAST_STANDING);

        if (from.number >= FINAL_FLOOR) {
            victory();
            return;
        }
        boolean opening = from.number + 1 > deepest;
        Floor next = floor(from.number + 1);
        place(player, next);
        Announcer.sound(player, SoundEvents.PLAYER_LEVELUP, 0.7f);
        if (opening) {
            Announcer.say(onlinePlayers(), player.getScoreboardName() + " has reached floor " + next.number + ": " + next.theme.title + ". "
                    + Announcer.pick(Announcer.FLOOR_START));
        } else {
            Announcer.info(player, "You catch up with the party on floor " + next.number + ".");
        }
    }

    public void skipFloor(ServerPlayer player) {
        Member m = members.get(player.getUUID());
        Floor f = m == null ? null : floors.get(m.floor);
        if (f != null && !f.closed) descend(player, f);
    }

    /** First arrival on a new floor: ghosts come back and everyone gets a life topped up. */
    private void onNewDepth(Floor floor) {
        boolean revivedAny = false;
        for (Member m : members.values()) {
            ServerPlayer p = online(m);
            if (m.ghost) {
                m.ghost = false;
                m.lives = 1;
                revivedAny = true;
                if (p != null && p.isAlive()) {
                    p.setGameMode(GameType.ADVENTURE);
                    applyLevelBonus(p);
                    p.setHealth(p.getMaxHealth());
                    nextTick.add(() -> {
                        if (over || !members.containsKey(p.getUUID())) return;
                        place(p, floor);
                        Achievement.grant(p, Achievement.GHOST_STORY);
                    });
                } else {
                    m.floor = floor.number;
                }
            } else if (m.lives < maxLives) {
                m.lives++;
            }
        }
        if (revivedAny) Announcer.say(onlinePlayers(), Announcer.pick(Announcer.REVIVED));
    }

    public void addXp(ServerPlayer player, int amount) {
        Store.PlayerData data = Store.get(player.getUUID());
        data.xp += amount;
        while (data.xp >= data.xpForNextLevel()) {
            data.xp -= data.xpForNextLevel();
            data.level++;
            Announcer.say(onlinePlayers(), String.format(Announcer.pick(Announcer.LEVEL_UP), player.getScoreboardName(), data.level));
            Announcer.sound(player, SoundEvents.PLAYER_LEVELUP, 1.0f);
            applyLevelBonus(player);
            player.heal(6f);
            Loot.Tier reward = data.level % 10 == 0 ? Loot.Tier.GOLD : data.level % 5 == 0 ? Loot.Tier.SILVER : Loot.Tier.BRONZE;
            Loot.give(player, Loot.box(reward));
            Announcer.info(player, "Level-up reward: " + reward.label + " Loot Box. Max health is now " + (int) player.getMaxHealth() + ".");
        }
    }

    /** Each crawler level adds one point of max health (half a heart), up to ten extra hearts. */
    public static void applyLevelBonus(ServerPlayer player) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        int bonus = Math.min(20, Store.get(player.getUUID()).level - 1);
        health.removeModifier(LEVEL_BONUS);
        if (bonus > 0) health.addPermanentModifier(new AttributeModifier(LEVEL_BONUS, bonus, AttributeModifier.Operation.ADD_VALUE));
    }

    public static void removeLevelBonus(ServerPlayer player) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.removeModifier(LEVEL_BONUS);
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    // ---------------------------------------------------------------- death

    public boolean onEntityDeath(LivingEntity entity, DamageSource source) {
        for (Floor f : floors.values()) {
            if (!f.closed && f.onMobDeath(entity, source)) return true;
        }
        return false;
    }

    public void onKill(Floor floor, LivingEntity victim, DamageSource source, boolean wasBoss) {
        List<ServerPlayer> here = playersOnFloor(floor.number, true);
        ServerPlayer killer = source.getEntity() instanceof ServerPlayer p && isMember(p.getUUID()) ? p : null;
        if (killer != null) {
            Member m = members.get(killer.getUUID());
            m.kills++;
            Store.PlayerData data = Store.get(killer.getUUID());
            data.kills++;
            Achievement.grant(killer, Achievement.FIRST_KILL);
            if (data.kills >= 50) Achievement.grant(killer, Achievement.EXTERMINATOR);
            if (data.kills >= 250) Achievement.grant(killer, Achievement.CATASTROPHE);
            if (source.getDirectEntity() == killer && killer.getMainHandItem().isEmpty()) Achievement.grant(killer, Achievement.PUNCH_DRUNK);
        }
        int xp = wasBoss ? 40 * floor.number : 4 + 2 * floor.number;
        for (ServerPlayer p : here) addXp(p, wasBoss || p == killer ? xp : xp / 2);
        if (wasBoss) {
            for (ServerPlayer p : here) {
                Achievement.grant(p, Achievement.BOSS_BASHER);
                Loot.give(p, Loot.box(Loot.Tier.forFloor(floor.number + 2)));
                Announcer.info(p, "The guardian dropped a loot box for you.");
            }
        }
    }

    public void onPlayerDeath(ServerPlayer player) {
        Member m = members.get(player.getUUID());
        if (m == null || m.ghost) return;
        m.lives--;
        Store.PlayerData data = Store.get(player.getUUID());
        data.deaths++;
        List<ServerPlayer> online = onlinePlayers();
        if (m.lives <= 0) {
            m.ghost = true;
            Announcer.say(online, String.format(Announcer.pick(Announcer.OUT_OF_LIVES), m.name));
        } else {
            Announcer.say(online, String.format(Announcer.pick(Announcer.DEATH), m.name) + " (" + m.lives + (m.lives == 1 ? " life" : " lives") + " left)");
        }
        if (data.deaths >= 5) Achievement.grant(player, Achievement.FREQUENT_DIER);
    }

    public void onRespawn(ServerPlayer player) {
        nextTick.add(() -> {
            Member m = members.get(player.getUUID());
            if (m == null || over) return;
            Floor f = floors.get(m.floor);
            if (f == null || f.closed) f = deepestFloor();
            if (m.ghost) {
                player.setGameMode(GameType.SPECTATOR);
            } else {
                player.setGameMode(GameType.ADVENTURE);
                applyLevelBonus(player);
                player.setHealth(player.getMaxHealth());
            }
            place(player, f);
        });
    }

    /** The floor fell on them. No lives, no totems, no appeal. */
    public void eliminate(ServerPlayer player) {
        Member m = members.get(player.getUUID());
        if (m == null || m.ghost) return;
        m.lives = 1;
        player.hurtServer(level, player.damageSources().genericKill(), Float.MAX_VALUE);
        if (player.isAlive()) {
            // Something refused the damage (creative mode, another mod). Make them a ghost directly.
            m.lives = 0;
            m.ghost = true;
            player.setGameMode(GameType.SPECTATOR);
        }
    }

    // ---------------------------------------------------------------- endings

    private void victory() {
        List<ServerPlayer> online = onlinePlayers();
        Announcer.say(online, String.format(Announcer.pick(Announcer.VICTORY), FINAL_FLOOR));
        for (ServerPlayer p : online) {
            Store.get(p.getUUID()).wins++;
            Achievement.grant(p, Achievement.CHAMPION);
            Loot.give(p, Loot.box(Loot.Tier.PLATINUM));
            Announcer.title(p, Component.literal("DUNGEON CLEARED").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                    Component.literal("All " + FINAL_FLOOR + " floors").withStyle(ChatFormatting.YELLOW));
            Announcer.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f);
        }
        end("Victory");
    }

    /** Stops the run and sends everyone back where they came from. */
    public void end(String result) {
        if (over) return;
        over = true;
        for (Floor f : floors.values()) f.close();
        floors.clear();
        for (ServerPlayer p : onlinePlayers()) {
            if (result != null) {
                Member m = members.get(p.getUUID());
                Announcer.info(p, "Run over: " + result + ". You reached floor " + deepest + " with " + m.kills + " kills.");
            }
            sendHome(p);
        }
        members.clear();
        DungeonCrawl.onRunEnded(this);
        Store.save();
    }

    /**
     * Undoes everything entering the dungeon did to a player. Safe to call for anyone at any time;
     * a player on the death screen is finished off when they respawn.
     */
    public static void sendHome(ServerPlayer player) {
        Store.PlayerData data = Store.get(player.getUUID());
        if (!data.inDungeon) return;
        if (!player.isAlive()) return;
        removeLevelBonus(player);
        GameType mode = GameType.byName(data.returnGameMode == null ? "" : data.returnGameMode, GameType.SURVIVAL);
        player.setGameMode(mode);
        MinecraftServer server = player.level().getServer();
        if (player.level().dimension().equals(DungeonCrawl.DUNGEON)) {
            ServerLevel target = null;
            if (data.returnDim != null) {
                for (ServerLevel l : server.getAllLevels()) {
                    if (l.dimension().identifier().toString().equals(data.returnDim) && !l.dimension().equals(DungeonCrawl.DUNGEON)) target = l;
                }
            }
            if (target != null) {
                player.teleport(new TeleportTransition(target, new Vec3(data.returnX, data.returnY, data.returnZ), Vec3.ZERO,
                        player.getYRot(), 0f, TeleportTransition.DO_NOTHING));
            } else {
                player.teleport(player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
            }
        }
        data.inDungeon = false;
        data.returnDim = null;
        data.returnGameMode = null;
    }
}
