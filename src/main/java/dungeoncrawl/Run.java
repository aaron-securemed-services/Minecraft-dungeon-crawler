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
    /** The dungeon is eighteen floors deep. */
    public static final int FINAL_FLOOR = 18;
    /** Items that only make sense on one floor (stairwell maps). They're taken away when you leave it. */
    public static final String FLOOR_ITEM_TAG = "dungeoncrawl_flooritem";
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
        Persona.Race race;
        Persona.CrawlerClass cls;
        int raceChanges;
        int classChanges;
        boolean kitGiven;
        int lastNag = -1000;
        double mana;
        /** The last start or safe room this crawler walked through, for the bedroll. */
        int havenFloor;
        BlockPos havenPos;

        Member(ServerPlayer player) {
            this(player.getUUID(), player.getScoreboardName());
        }

        Member(UUID id, String name) {
            this.id = id;
            this.name = name;
        }

        boolean picked() {
            return race != null && cls != null;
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

    /** Brings a paused run back. It continues on a fresh copy of its deepest floor, in a new part of the dungeon. */
    public Run(MinecraftServer server, ServerLevel level, Store.SavedRun saved) {
        this.server = server;
        this.level = level;
        // Runs saved by 0.9.0 and later come back to the same strip, where their floor is still standing.
        this.index = saved.index != null && saved.floor != null ? saved.index : Store.nextRunIndex();
        this.slots = saved.index != null ? saved.slots : 0;
        this.savedFloor = saved.floor;
        this.leader = UUID.fromString(saved.leader);
        this.leaderName = saved.leaderName;
        this.solo = saved.solo;
        this.maxLives = solo ? SOLO_LIVES : PARTY_LIVES;
        this.deepest = Math.max(1, saved.deepest);
        for (Store.SavedMember sm : saved.members) {
            Member m = new Member(UUID.fromString(sm.id), sm.name);
            m.lives = Math.max(1, sm.lives);
            m.ghost = false;
            m.kills = sm.kills;
            m.floor = deepest;
            m.race = sm.race == null ? null : Persona.race(sm.race);
            m.cls = sm.cls == null ? null : Persona.crawlerClass(sm.cls);
            m.raceChanges = sm.raceChanges;
            m.classChanges = sm.classChanges;
            m.kitGiven = sm.kitGiven;
            members.put(m.id, m);
        }
    }

    public Store.SavedRun snapshot() {
        Store.SavedRun s = new Store.SavedRun();
        s.solo = solo;
        s.leader = leader.toString();
        s.leaderName = leaderName;
        s.deepest = Math.max(1, deepest);
        s.index = index;
        s.slots = slots;
        Floor deep = floors.get(s.deepest);
        if (deep != null && !deep.closed) s.floor = deep.save();
        else if (savedFloor != null && savedFloor.number == s.deepest) s.floor = savedFloor;
        for (Member m : members.values()) {
            Store.SavedMember sm = new Store.SavedMember();
            sm.id = m.id.toString();
            sm.name = m.name;
            sm.lives = m.lives;
            sm.ghost = m.ghost;
            sm.kills = m.kills;
            sm.race = m.race == null ? null : m.race.name();
            sm.cls = m.cls == null ? null : m.cls.name();
            sm.raceChanges = m.raceChanges;
            sm.classChanges = m.classChanges;
            sm.kitGiven = m.kitGiven;
            s.members.add(sm);
        }
        return s;
    }

    /** Puts the level bonus, race and class on a living crawler. */
    void dress(ServerPlayer player, Member m) {
        removeLevelBonus(player);
        Stats.apply(player);
        Persona.apply(player, m.race, m.cls);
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
        Store.SavedFloor saved = savedFloor != null && savedFloor.number == number ? savedFloor : null;
        savedFloor = null;
        long t0 = System.nanoTime();
        floor = new Floor(this, number, saved);
        floors.put(number, floor);
        DungeonCrawl.LOG.info("{} floor {} ({} rooms, {}, {} ms, {} to collapse): {}", saved != null ? "Resumed" : "Generated", number,
                floor.roomCount(), floor.theme.title, (System.nanoTime() - t0) / 1_000_000, Floor.clock(floor.ticksLeft / 20), floor.describe());
        floor.startAge = age;
        if (number > deepest) {
            boolean first = deepest == 0;
            deepest = number;
            if (!first) {
                recap(floors.get(number - 1));
                onNewDepth(floor);
            }
        }
        return floor;
    }

    static void removeFloorItems(ServerPlayer player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var data = inv.getItem(i).get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            if (data != null && data.copyTag().contains(FLOOR_ITEM_TAG)) inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
        }
    }

    private int slots;
    /** The floor a resumed run left off on, until it is built again. */
    private Store.SavedFloor savedFloor;

    /** A fresh patch of the run's strip for each floor it builds. */
    int nextSlot() {
        return ++slots;
    }

    private Floor deepestFloor() {
        return floor(Math.max(1, deepest));
    }

    /** The floor collapsed while these crawlers weren't standing on it alive: they go down with it. */
    void loseAbsent(int floorNumber) {
        for (Member m : members.values()) {
            if (m.floor != floorNumber || m.ghost) continue;
            ServerPlayer p = online(m);
            if (p != null && p.isAlive() && p.level() == level) continue;
            m.lives = 0;
            m.ghost = true;
            Announcer.say(onlinePlayers(), m.name + " was not there when floor " + floorNumber + " fell, and fell with it.");
        }
    }

    // ---------------------------------------------------------------- joining and leaving

    public void start(List<ServerPlayer> players) {
        for (ServerPlayer p : players) enroll(p);
        Floor first = floor(1);
        for (ServerPlayer p : players) place(p, first);
        for (ServerPlayer p : players) Companions.respawnFor(p);
        Announcer.say(players, String.format(Announcer.pick(Announcer.RUN_START), FINAL_FLOOR));
        Announcer.say(players, Announcer.pick(Announcer.FLOOR_START));
        for (ServerPlayer p : players) {
            Announcer.info(p, (solo ? "Solo: " : "Party: ") + maxLives + " lives. Right-click: block with the shield, eat bread.");
            Announcer.info(p, "Kill the guardian, stand on the glowing stairs. /crawl help for more.");
        }
    }

    public void join(ServerPlayer player) {
        enroll(player);
        place(player, deepestFloor());
        Companions.respawnFor(player);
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
            Stats.stashExperience(player);
        }
        player.setGameMode(GameType.ADVENTURE);
        dress(player, member);
        player.setHealth(player.getMaxHealth());
        member.mana = Stats.maxMana(data);
        Loot.giveStarterKit(player);
        Persona.giveSpells(player, null);
        Journal.ensure(player);
        player.awardRecipesByKey(Bombs.recipeKeys());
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
        if (floor.number >= Persona.PICK_FLOOR && !m.picked()) {
            Announcer.say(player, floor.number == Persona.PICK_FLOOR
                    ? "Welcome to floor 3, where you stop being whatever you were. Pick a race and a class. The stairs won't take you until you do."
                    : "You still haven't picked a race and class. Do it now; the stairs won't take you until you do.");
            Persona.showMenu(player, m);
        } else if (floor.number == Persona.PICK_FLOOR + 1 && m.picked()) {
            Announcer.info(player, "Your race and class are now locked for the rest of this run.");
        }

        Store.PlayerData data = Store.get(player.getUUID());
        if (!m.ghost) Minimap.give(player, floor);
        if (!m.ghost && floor.number > data.deepestFloor) data.deepestFloor = floor.number;
        if (!m.ghost) {
            if (floor.number >= 3) Achievement.grant(player, Achievement.DEEPER);
            if (floor.number >= 5) Achievement.grant(player, Achievement.MUCH_DEEPER);
            if (floor.number >= 9) Achievement.grant(player, Achievement.ABYSS);
            if (floor.number >= 13) Achievement.grant(player, Achievement.THIRTEEN);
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
            if (m.ghost) {
                player.setGameMode(GameType.SPECTATOR);
            } else {
                if (player.isSpectator()) player.setGameMode(GameType.ADVENTURE);
                dress(player, m);
                Companions.respawnFor(player);
            }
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
            // Everyone logged off. Keep the run so they can carry on when they come back.
            DungeonCrawl.pause(this);
            return;
        }

        // Potions and other consumables stack like bread.
        if (age % 20 == 0) for (ServerPlayer p : online) Stacking.tidy(p);

        for (Floor f : new ArrayList<>(floors.values())) {
            if (f.closed) continue;
            f.tick();
            if (over) return;
            // A floor everyone has moved on from is shut down early.
            if (!f.closed && f.number < deepest && membersOn(f.number) == 0) f.close();
        }
        floors.values().removeIf(f -> f.closed);

        if (age % 10 == 0) {
            for (ServerPlayer p : online) {
                Member m = members.get(p.getUUID());
                if (m == null) continue;
                Store.PlayerData d = Store.get(p.getUUID());
                // A window such as a trade screen or locker is open: get the panel out of its way.
                boolean windowOpen = p.containerMenu != p.inventoryMenu;
                if (d.hud && !windowOpen) Hud.show(p, Hud.lines(p, this, m, floors.get(m.floor)),
                        Component.literal(" DUNGEON CRAWL ").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
                else Hud.hide(p);
                if ((!d.hud || m.ghost) && !windowOpen) hud(p);
            }
        }
        if (age % 5 == 0) {
            for (ServerPlayer p : online) {
                Member m = members.get(p.getUUID());
                if (m == null || p.level() != level) continue;
                if (age % 20 == 0) Locker.autoInstall(p);
                Store.PlayerData d = Store.get(p.getUUID());
                double max = Stats.maxMana(d);
                m.mana = Math.min(max, m.mana + Stats.manaRegen(d) / 4.0);
                Stats.showMana(p, m.mana, max);
                if (age % 20 == 0) {
                    Bombs.normalize(p);
                    Floor f = floors.get(m.floor);
                    Floor.Room room = f == null ? null : f.roomAt(p.blockPosition());
                    if (room != null && room.isHaven() && !m.ghost) {
                        m.havenFloor = f.number;
                        m.havenPos = room.center();
                    }
                }
            }
        }
        if (age % 10 == 5) {
            for (ServerPlayer p : online) {
                Member m = members.get(p.getUUID());
                if (m != null && !m.ghost && p.isAlive() && p.level() == level) {
                    Persona.trail(p, m.race);
                    if (age % 100 == 5) Persona.refreshEffects(p, m.race);
                }
            }
        }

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

    /** The Overseer's "previously on" between floors. */
    private void recap(Floor prev) {
        if (prev == null) return;
        int secs = (age - prev.startAge) / 20;
        int kills = 0;
        String best = null;
        int bestKills = 0;
        for (Map.Entry<String, Integer> e : prev.killsBy.entrySet()) {
            kills += e.getValue();
            if (e.getValue() > bestKills) {
                bestKills = e.getValue();
                best = e.getKey();
            }
        }
        StringBuilder sb = new StringBuilder("Previously, on Dungeon Crawl: floor " + prev.number + " took " + Floor.clock(secs) + ", with "
                + kills + " kill" + (kills == 1 ? "" : "s") + " and " + prev.deaths + " death" + (prev.deaths == 1 ? "" : "s") + ".");
        if (best != null && members.size() > 1) sb.append(" Crowd favourite: ").append(best).append(" with ").append(bestKills).append(" kills.");
        sb.append(prev.deaths == 0 ? " Nobody died. The ratings suffered." : " Ratings were excellent.");
        Announcer.say(onlinePlayers(), sb.toString());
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
        if (from.number >= Persona.PICK_FLOOR && !m.picked()) {
            if (age - m.lastNag > 100) {
                m.lastNag = age;
                Announcer.say(player, "The stairs are not taking anyone without a race and a class. Pick both, then step back on.");
                Persona.showMenu(player, m);
            }
            return;
        }

        if (from.ticksLeft > from.totalTicks / 2) Achievement.grant(player, Achievement.SPEED_DEMON);
        if (from.ticksLeft < 60 * 20) Achievement.grant(player, Achievement.CLOSE_CALL);
        if (members.size() >= 2 && aliveCount() == 1) Achievement.grant(player, Achievement.LAST_STANDING);

        Workshop.onFloorCleared(player);
        Journal.recordFloorCleared(player, from.number, (age - from.startAge) / 20, from.killsBy.getOrDefault(player.getScoreboardName(), 0));
        if (from.number >= FINAL_FLOOR) {
            victory();
            return;
        }
        boolean opening = from.number + 1 > deepest;
        Floor next = floor(from.number + 1);
        removeFloorItems(player);
        place(player, next);
        Announcer.sound(player, SoundEvents.PLAYER_LEVELUP, 0.7f);
        if (opening) {
            Announcer.say(onlinePlayers(), player.getScoreboardName() + " has reached floor " + next.number + ": " + next.theme.title + ". "
                    + Announcer.pick(Announcer.FLOOR_START));
        } else {
            Announcer.info(player, "You catch up with the party on floor " + next.number + ".");
        }
    }

    /** Emeralds for clearing a room, plus class perks. */
    void roomReward(ServerPlayer player, int coins) {
        Member m = members.get(player.getUUID());
        Persona.CrawlerClass cls = m == null ? null : m.cls;
        Loot.give(player, Loot.coins(cls == Persona.CrawlerClass.SCAVENGER ? coins * 2 : coins));
        Fans.gain(player, 2 + coins, m == null ? 0 : m.floor);
        if (cls == Persona.CrawlerClass.HEXER) player.heal(6f);
    }

    // ---------------------------------------------------------------- race and class

    /** Returns null on success, or the reason it was refused. */
    public String pickRace(ServerPlayer player, Persona.Race race) {
        Member m = members.get(player.getUUID());
        if (m == null) return "You are not in a crawl.";
        if (m.floor < Persona.PICK_FLOOR) return "Races are chosen on floor " + Persona.PICK_FLOOR + ". Keep going.";
        if (m.race == race) return "You are already " + article(race.title) + ".";
        boolean change = m.race != null;
        if (change) {
            if (m.floor != Persona.PICK_FLOOR) return "Your race is locked for this run. You can only change it on floor " + Persona.PICK_FLOOR + ".";
            if (m.raceChanges >= Persona.MAX_CHANGES) return "You have used both race changes. You are " + article(m.race.title) + " for this run.";
            m.raceChanges++;
        }
        m.race = race;
        afterPick(player, m, change, race.title, race.description, "race", Persona.MAX_CHANGES - m.raceChanges);
        return null;
    }

    public String pickClass(ServerPlayer player, Persona.CrawlerClass cls) {
        Member m = members.get(player.getUUID());
        if (m == null) return "You are not in a crawl.";
        if (m.floor < Persona.PICK_FLOOR) return "Classes are chosen on floor " + Persona.PICK_FLOOR + ". Keep going.";
        if (m.cls == cls) return "You are already " + article(cls.title) + ".";
        boolean change = m.cls != null;
        if (change) {
            if (m.floor != Persona.PICK_FLOOR) return "Your class is locked for this run. You can only change it on floor " + Persona.PICK_FLOOR + ".";
            if (m.classChanges >= Persona.MAX_CHANGES) return "You have used both class changes. You are " + article(m.cls.title) + " for this run.";
            m.classChanges++;
        }
        m.cls = cls;
        if (!m.kitGiven) {
            m.kitGiven = true;
            Persona.giveKit(player, cls);
            Announcer.info(player, "Your " + cls.title + " starting gear is in your inventory.");
        }
        Persona.giveSpells(player, cls);
        Announcer.info(player, "New spell: " + cls.spell.title + ". Hold it and right-click to cast. " + cls.spell.description);
        afterPick(player, m, change, cls.title, cls.description, "class", Persona.MAX_CHANGES - m.classChanges);
        return null;
    }

    private void afterPick(ServerPlayer player, Member m, boolean change, String title, String description, String kind, int changesLeft) {
        if (!m.ghost && player.isAlive()) dress(player, m);
        Announcer.say(onlinePlayers(), m.name + (change ? " changed their mind and is now " : " is now ") + article(title) + ".");
        Announcer.info(player, description);
        if (m.floor == Persona.PICK_FLOOR) {
            Announcer.info(player, "You can change your " + kind + " " + changesLeft + " more time" + (changesLeft == 1 ? "" : "s") + " while you're on this floor.");
        }
        Announcer.sound(player, SoundEvents.PLAYER_LEVELUP, 1.4f);
        if (change) Achievement.grant(player, Achievement.SECOND_THOUGHTS);
        if (m.picked()) {
            Achievement.grant(player, Achievement.NEW_ME);
            if (!change) Announcer.info(player, "Race and class chosen. The stairs will take you now.");
        } else {
            Announcer.info(player, "Now pick your " + (m.race == null ? "race" : "class") + ". Type /crawl choose to see the menu again.");
        }
    }

    private static String article(String word) {
        return ("AEIOU".indexOf(Character.toUpperCase(word.charAt(0))) >= 0 ? "an " : "a ") + word;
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
                    dress(p, m);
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
            if (p != null && !m.ghost) Fans.sponsorGifts(p, floor.number);
        }
        if (revivedAny) Announcer.say(onlinePlayers(), Announcer.pick(Announcer.REVIVED));
    }

    public void addXp(ServerPlayer player, int amount) {
        Member member = members.get(player.getUUID());
        if (member != null && member.race == Persona.Race.HOLDOUT) amount = (int) Math.round(amount * 1.15);
        Store.PlayerData data = Store.get(player.getUUID());
        data.xp += amount;
        while (data.xp >= data.xpForNextLevel()) {
            data.xp -= data.xpForNextLevel();
            data.level++;
            Journal.recordLevelUp(player, member == null ? 0 : member.floor);
            Announcer.say(onlinePlayers(), String.format(Announcer.pick(Announcer.LEVEL_UP), player.getScoreboardName(), data.level));
            Announcer.sound(player, SoundEvents.PLAYER_LEVELUP, 1.0f);
            player.heal(6f);
            Loot.Tier reward = data.level % 10 == 0 ? Loot.Tier.GOLD : data.level % 5 == 0 ? Loot.Tier.SILVER : Loot.Tier.BRONZE;
            Loot.give(player, Loot.box(reward));
            Announcer.info(player, "Level-up reward: " + reward.label + " Loot Box and 3 stat points (" + data.unspentPoints() + " to spend). "
                    + (member != null && member.floor >= Persona.PICK_FLOOR && member.picked()
                    ? "Spend them in a start or safe room: /crawl stats." : "You can spend stat points from floor 3, after picking a race and class."));
        }
    }

    /** Older versions added health per level; levels now give stat points instead, so the old bonus is removed. */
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
        boolean elite = victim.entityTags().contains("dungeoncrawl_elite");
        if (killer != null) {
            boolean bombKill = source.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_EXPLOSION);
            if (bombKill) Bombs.train(killer, 3);
            floor.killsBy.merge(killer.getScoreboardName(), 1, Integer::sum);
            Fans.gain(killer, (1 + floor.number / 3) * (elite ? 3 : 1) * (bombKill ? 2 : 1), floor.number);
        }
        if (wasBoss) for (ServerPlayer p : here) Fans.gain(p, 25 * floor.number, floor.number);
        int xp = wasBoss ? 40 * floor.number : (4 + 2 * floor.number) * (elite ? 2 : 1);
        for (ServerPlayer p : here) addXp(p, wasBoss || p == killer ? xp : xp / 2);
        if (wasBoss) {
            for (ServerPlayer p : here) {
                Achievement.grant(p, Achievement.BOSS_BASHER);
                Loot.give(p, Loot.box(Loot.Tier.forFloor(floor.number + 2)));
                Announcer.info(p, "The guardian dropped a loot box for you.");
                Member pm = members.get(p.getUUID());
                if (pm != null && pm.cls == Persona.CrawlerClass.SCAVENGER) {
                    Loot.give(p, Loot.coins(10 + 5 * floor.number));
                    Announcer.info(p, "Scavenger: you pocket a second share of the guardian's emeralds.");
                }
            }
        }
    }

    /** A district boss died: everyone on the floor gets a Boss Box and a map to the stairs. */
    void onDistrictBossKill(Floor floor, String name) {
        List<ServerPlayer> here = playersOnFloor(floor.number, true);
        Announcer.say(here, name + " is dead. The district is under new management. That's you. Congratulations, you're management now.");
        for (ServerPlayer p : here) {
            Loot.give(p, Loot.box(Loot.Tier.forFloor(floor.number), "Boss"));
            Loot.give(p, floor.stairsCompass());
            Achievement.grant(p, Achievement.DISTRICT);
            Fans.gain(p, 10 * floor.number, floor.number);
            Announcer.info(p, "You got a Boss Box and a Stairwell Map: a compass that points at this floor's stairs.");
        }
    }

    /** Called when a monster is hurt, to redraw its health bar. */
    void onMobDamaged(LivingEntity entity) {
        for (Floor f : floors.values()) if (!f.closed && f.onMobDamaged(entity)) return;
    }

    public void onPlayerDeath(ServerPlayer player) {
        Member m = members.get(player.getUUID());
        if (m == null || m.ghost) return;
        Floor where = floors.get(m.floor);
        if (where != null) where.deaths++;
        Fans.gain(player, 5, m.floor);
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
                dress(player, m);
                player.setHealth(player.getMaxHealth());
                m.mana = Math.max(m.mana, Stats.maxMana(Store.get(player.getUUID())) / 2);
                Persona.giveSpells(player, m.cls);
            }
            place(player, f);
            if (!m.ghost && Store.get(player.getUUID()).bedroll && m.havenPos != null && m.havenFloor == f.number && !f.closed) {
                BlockPos h = m.havenPos;
                player.teleportTo(h.getX() + 0.5, h.getY(), h.getZ() - 2.5);
                Announcer.info(player, "You wake up on your bedroll in the safe room.");
            }
            if (!m.ghost) Companions.respawnFor(player);
        });
    }

    /** If something (a totem) kept the player alive after their spells were taken out, hand them back. */
    void afterDeathCheck(ServerPlayer player) {
        nextTick.add(() -> {
            Member m = members.get(player.getUUID());
            if (m != null && player.isAlive() && !m.ghost) Persona.giveSpells(player, m.cls);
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
    /** Stops the run without sending anyone home, so it can be resumed from a snapshot later. */
    void shutDown() {
        if (over) return;
        over = true;
        for (Floor f : floors.values()) f.close();
        floors.clear();
    }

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
        Stats.remove(player);
        Persona.remove(player);
        removeFloorItems(player);
        Companions.despawnFor(player.getUUID(), player.level().getServer());
        Stats.restoreExperience(player);
        Hud.hide(player);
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
