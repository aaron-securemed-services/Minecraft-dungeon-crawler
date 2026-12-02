package dungeoncrawl;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.UUID;

/**
 * Developer-only end-to-end test. When the server is started with the environment variable
 * DUNGEONCRAWL_SELFTEST set, a fake player plays through all ten floors, then solo, side-by-side and
 * party scenarios with a second fake player, logging "SELFTEST ..." lines and shutting the server down with a PASS or FAIL result.
 * It does nothing in normal play.
 */
final class SelfTest {
    private static final ArrayDeque<Runnable> steps = new ArrayDeque<>();
    private static int wait;
    private static int failures;
    private static UUID id;
    private static UUID buddyId;
    private static final java.util.List<UUID> fakes = new ArrayList<>();
    private static MinecraftServer server;

    static int begin(MinecraftServer s) {
        server = s;
        failures = 0;
        fakes.clear();
        try {
            id = spawnFake("Tester");
        } catch (Throwable t) {
            log("FAIL creating fake player: " + t);
            t.printStackTrace();
            return 0;
        }
        step(2, () -> cmd("crawl party"));
        step(5, () -> {
            check(run() != null && !run().solo && run().maxLives == Run.PARTY_LIVES, "party run started");
            check(p().level().dimension().equals(DungeonCrawl.DUNGEON), "player in dungeon dim");
            check(p().gameMode() == GameType.ADVENTURE, "adventure mode");
            check(p().getItemBySlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND).is(net.minecraft.world.item.Items.SHIELD), "starter shield in off-hand");
            check(p().getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(net.minecraft.world.item.Items.LEATHER_CHESTPLATE), "starter armour worn");
            planFloor(1);
        });
        return 1;
    }

    private static UUID spawnFake(String name) throws ReflectiveOperationException {
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        Connection conn = new Connection(PacketFlow.SERVERBOUND);
        Field f = Connection.class.getDeclaredField("channel");
        f.setAccessible(true);
        f.set(conn, new EmbeddedChannel());
        server.getPlayerList().placeNewPlayer(conn, player, CommonListenerCookie.createInitial(profile, false));
        player.setGameMode(GameType.SURVIVAL);
        fakes.add(profile.id());
        return profile.id();
    }

    private static int countItem(net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < p().getInventory().getContainerSize(); i++) if (p().getInventory().getItem(i).is(item)) n += p().getInventory().getItem(i).getCount();
        return n;
    }

    private static void look(double x, double y, double z, float yaw, float pitch) {
        p().teleportTo((net.minecraft.server.level.ServerLevel) p().level(), x, y, z, java.util.Set.of(), yaw, pitch, false);
    }

    private static Run.Member member() {
        return run().members.get(id);
    }

    private static Run run() {
        return DungeonCrawl.runOf(id);
    }

    private static ServerPlayer buddy() {
        return server.getPlayerList().getPlayer(buddyId);
    }

    private static void buddyCmd(String c) {
        server.getCommands().performPrefixedCommand(buddy().createCommandSourceStack(), c);
    }

    private static ServerPlayer p() {
        return server.getPlayerList().getPlayer(id);
    }

    private static void cmd(String c) {
        server.getCommands().performPrefixedCommand(p().createCommandSourceStack(), c);
    }

    private static void log(String s) {
        DungeonCrawl.LOG.info("SELFTEST {}", s);
    }

    private static void check(boolean ok, String what) {
        if (!ok) failures++;
        log((ok ? "ok   " : "FAIL ") + what);
    }

    private static void step(int delay, Runnable r) {
        steps.add(() -> wait = delay);
        steps.add(r);
    }

    private static Floor floor() {
        Run run = run();
        return run.floors.get(run.members.get(id).floor);
    }

    private static void tp(BlockPos c) {
        p().teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
    }

    private static void planFloor(int n) {
        step(3, () -> {
            Floor f = floor();
            check(f != null && f.number == n, "on floor " + n + " layout " + (f == null ? "?" : f.describe()));
            check(f.roomAt(p().blockPosition()) == f.start, "standing in start room");
            check(f.level.getBlockState(f.start.center()).isAir() && !f.level.getBlockState(f.start.center().below()).isAir(), "start room built");
            if (n == 1) newFeatures(f);
            if (n == 4) {
                // Stat points are spent in a start or safe room once race and class are picked.
                Store.PlayerData d = Store.get(id);
                int before = d.str;
                double dmg = p().getAttributeValue(Attributes.ATTACK_DAMAGE);
                cmd("crawl stat strength 2");
                check(d.unspentPoints() == 0 || d.str == before + 2, "spent stat points: str " + d.str + ", unspent " + d.unspentPoints());
                if (d.str == before + 2) check(p().getAttributeValue(Attributes.ATTACK_DAMAGE) > dmg, "strength adds damage");
            }
            if (n == 3) {
                // Race picks: one first pick, two changes, then a refusal.
                cmd("crawl race ogrekin");
                check(member().race == Persona.Race.OGREKIN, "picked a race on floor 3");
                check(Math.abs(p().getAttributeValue(Attributes.SCALE) - 1.45) < 0.01, "ogrekin is big: scale " + p().getAttributeValue(Attributes.SCALE));
                check(server.getScoreboard().getPlayersTeam("Tester") != null, "title team set");
                cmd("crawl race sprite");
                cmd("crawl race stoneborn");
                cmd("crawl race holdout");
                check(member().race == Persona.Race.STONEBORN && member().raceChanges == 2, "two race changes allowed, third refused");
                check(Math.abs(p().getAttributeValue(Attributes.SCALE) - 0.8) < 0.01, "stoneborn is small");
                check(member().cls == null, "class not picked yet");
            }
            if (n == 4) {
                cmd("crawl race sprite");
                check(member().race == Persona.Race.STONEBORN, "race locked after floor 3");
                boolean hasSpell = false;
                for (int i = 0; i < p().getInventory().getContainerSize(); i++) {
                    if (Persona.spellOf(p().getInventory().getItem(i)) == Persona.Spell.IRON_SKIN) hasSpell = true;
                }
                check(hasSpell, "bulwark has the Iron Skin spell item");
                member().mana = 100;
                check(Persona.cast(p(), member(), Persona.Spell.IRON_SKIN), "spell cast");
                check(p().hasEffect(MobEffects.RESISTANCE), "iron skin gives resistance");
                check(!Persona.cast(p(), member(), Persona.Spell.IRON_SKIN), "spell on cooldown");
                check(p().getMaxHealth() >= 20 + 4 + 8, "race and class health bonuses: " + p().getMaxHealth());
            }
            if (n == 2) {
                // Death and respawn.
                p().hurtServer(f.level, p().damageSources().genericKill(), Float.MAX_VALUE);
                step(3, () -> {
                    check(!p().isAlive(), "player died");
                    check(run().members.get(id).lives == run().maxLives - 1, "lost a life");
                    p().connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
                });
                step(5, () -> {
                    int spells = 0;
                    for (int i = 0; i < p().getInventory().getContainerSize(); i++) if (Persona.spellOf(p().getInventory().getItem(i)) != null) spells++;
                    check(spells == 1, "learned spell kept through death, not duplicated: " + spells);
                    int dropped = f.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p().getBoundingBox().inflate(600),
                            e -> Persona.spellOf(e.getItem()) != null).size();
                    check(dropped == 0, "no spell items dropped on death");
                    check(p().isAlive() && p().level().dimension().equals(DungeonCrawl.DUNGEON), "respawned into dungeon");
                    check(floor().roomAt(p().blockPosition()) == floor().start, "respawned at floor start");
                    check(p().gameMode() == GameType.ADVENTURE, "still adventure");
                    rooms(n);
                });
            } else {
                rooms(n);
            }
        });
    }

    private static void rooms(int n) {
        Floor f = floor();
        ArrayList<Floor.Room> order = new ArrayList<>();
        for (Floor.Room[] row : f.rooms) for (Floor.Room r : row) if (r != f.bossRoom) order.add(r);
        order.add(f.bossRoom);
        for (Floor.Room r : order) {
            step(1, () -> tp(r.center().offset(3, 0, 3)));
            int[] polls = {0};
            step(7, () -> {
                // Chunks around a freshly teleported player take a moment; give the room time to wake up.
                if (!r.activated && polls[0]++ < 200) {
                    throw new Retry();
                }
                check(r.activated, "room " + r.type + " activated, mobs=" + r.mobs.size() + " traders=" + f.traders.size());
                if (r.isCombat()) check(!r.mobs.isEmpty(), "combat room has mobs");
                if (n == 1 && !r.mobs.isEmpty()) {
                    Mob first = f.loaded(r.mobs.iterator().next());
                    if (first != null) {
                        first.hurtServer(f.level, f.level.damageSources().playerAttack(p()), 1f);
                        check(first.getCustomName() != null && first.getCustomName().getString().contains("■"), "monster shows a health bar: "
                                + (first.getCustomName() == null ? "none" : first.getCustomName().getString()));
                    }
                }
                for (UUID mobId : new ArrayList<>(r.mobs)) {
                    Mob m = f.loaded(mobId);
                    check(m != null, "mob is loaded");
                    if (m != null) m.hurtServer(f.level, f.level.damageSources().playerAttack(p()), 1.0e6f);
                }
            });
            step(3, () -> {
                if (r.isCombat()) check(r.cleared, "room " + r.type + " cleared");
            });
        }
        step(2, () -> {
            check(f.stairsOpen, "stairs open");
            if (n == 2) {
                boolean hasMap = false;
                for (int i = 0; i < p().getInventory().getContainerSize(); i++) {
                    if (p().getInventory().getItem(i).is(net.minecraft.world.item.Items.COMPASS)) hasMap = true;
                }
                check(hasMap, "district boss gave a stairwell map");
                check(Store.get(id).followers > 0, "followers gained: " + Store.get(id).followers);
            }
            check(f.clearedRooms() == f.combatRooms(), "all rooms cleared " + f.clearedRooms() + "/" + f.combatRooms());
            check(f.monstersKilled == f.totalMonsters, "monster count reaches zero: " + f.monstersKilled + "/" + f.totalMonsters);
            if (n == 3) {
                int opened = 0;
                for (int guard = 0; guard < 200; guard++) {
                    boolean found = false;
                    for (int i = 0; i < p().getInventory().getContainerSize(); i++) {
                        ItemStack s = p().getInventory().getItem(i);
                        Loot.Tier t = Loot.tierOf(s);
                        if (t != null) {
                            Loot.open(p(), s, t);
                            opened++;
                            found = true;
                            break;
                        }
                    }
                    if (!found) break;
                }
                check(opened > 0, "opened " + opened + " loot boxes");
                for (Loot.Tier t : Loot.Tier.values()) {
                    ItemStack s = Loot.box(t);
                    Loot.open(p(), s, t);
                }
                p().getInventory().clearContent();
            }
            tp(f.bossRoom.center());
        });
        if (n == 3) {
            // The stairs refuse a crawler without a class.
            step(8, () -> {
                check(run().members.get(id).floor == 3, "stairs refuse without a class");
                cmd("crawl class hexer");
                check(member().cls == Persona.CrawlerClass.HEXER, "picked hexer");
                cmd("crawl class duelist");
                cmd("crawl class bulwark");
                cmd("crawl class brawler");
                check(member().cls == Persona.CrawlerClass.BULWARK && member().classChanges == 2, "two class changes, third refused");
                check(member().kitGiven, "class kit given once");
                tp(f.bossRoom.center().offset(4, 0, 4));
            });
            step(3, () -> tp(f.bossRoom.center()));
        }
        step(8, () -> {
            if (n >= Run.FINAL_FLOOR) {
                check(run() == null, "run ended in victory");
                check(!p().level().dimension().equals(DungeonCrawl.DUNGEON), "sent home after victory");
                check(p().gameMode() == GameType.SURVIVAL, "gamemode restored");
                check(!Store.get(id).inDungeon, "inDungeon cleared");
                check(Store.get(id).wins == 1, "win recorded; level=" + Store.get(id).level + " ach=" + Store.get(id).achievements.size());
                check(Math.abs(p().getAttributeValue(Attributes.SCALE) - 1.0) < 0.01, "size back to normal at home");
                check(server.getScoreboard().getPlayersTeam("Tester") == null, "title removed at home");
                check(p().getMaxHealth() == 20, "health back to normal at home: " + p().getMaxHealth());
                wipeTest();
            } else {
                check(run() != null && run().members.get(id).floor == n + 1, "descended to floor " + (n + 1));
                planFloor(n + 1);
            }
        });
    }

    /** Bombs, recipes, lockers, tomes, side panel and the Pawnbroker, checked on floor 1. */
    private static void newFeatures(Floor f) {
        for (var key : Bombs.recipeKeys()) check(server.getRecipeManager().byKey(key).isPresent(), "recipe loaded: " + key.identifier());
        net.minecraft.core.BlockPos c = f.start.center();
        check(f.level.getBlockState(c.offset(0, 0, -4)).is(net.minecraft.world.level.block.Blocks.CRAFTING_TABLE), "crafting table in the start room");
        check(f.level.getBlockState(c.offset(0, 0, 4)).is(net.minecraft.world.level.block.Blocks.BARREL), "locker barrel in the start room");

        // Side panel.
        java.util.List<net.minecraft.network.chat.Component> lines = Hud.lines(p(), run(), member(), f);
        boolean mana = false;
        for (var l : lines) if (l.getString().startsWith("Mana")) mana = true;
        check(mana && lines.size() <= 15, "side panel shows mana (" + lines.size() + " lines)");

        // Bombs: a blast hurts a monster and trains the skill.
        int xpBefore = Store.get(id).explosivesXp;
        Mob dummy = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(f.level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        dummy.snapTo(c.getX() - 4.5, c.getY(), c.getZ() - 1.5, 0, 0);
        dummy.addTag(Floor.MOB_TAG);
        dummy.setNoAi(true);
        f.level.addFreshEntity(dummy);
        float hp = dummy.getHealth();
        ItemStack bomb = Bombs.item(Bombs.Bomb.LOBBER, 2);
        p().getInventory().setItem(0, bomb);
        p().getInventory().setSelectedSlot(0);
        p().teleportTo(c.getX() - 4.5, c.getY(), c.getZ() - 4.5);
        p().setXRot(30f);
        p().setYRot(0f);
        Bombs.throwBomb(p(), p().getInventory().getItem(0), Bombs.Bomb.LOBBER, 1);
        check(p().getInventory().getItem(0).getCount() == 1, "throwing uses up a bomb");
        step(30, () -> {
            check(dummy.isRemoved() || dummy.getHealth() < hp, "lobber bomb hurt the monster: " + dummy.getHealth() + "/" + hp);
            check(Store.get(id).explosivesXp > xpBefore, "explosives skill trained");
            dummy.discard();
            p().getInventory().setItem(0, ItemStack.EMPTY);
            p().teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);

            // Locker and bedroll.
            Store.PlayerData d = Store.get(id);
            ItemStack deed = Locker.deed(1);
            check(Locker.use(p(), deed) && d.lockerSize == 9, "locker deed gives 9 slots");
            Locker.containerFor(id).setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
            Store.save();
            Locker.forget(id);
            check(Locker.containerFor(id).getItem(0).is(net.minecraft.world.item.Items.DIAMOND_SWORD), "locker keeps items through a save");
            check(Locker.use(p(), Locker.bedroll()) && d.bedroll, "bedroll unpacked");

            // Spell tomes: learnable only if the mana fits.
            Persona.learn(p(), Persona.tome(Persona.Spell.MENDING), Persona.Spell.MENDING, true);
            check(d.learnedSpells.contains("MENDING"), "learned Mending from a tome");
            Persona.learn(p(), Persona.tome(Persona.Spell.CLOCKWORK_HOUNDS), Persona.Spell.CLOCKWORK_HOUNDS, true);
            check(!d.learnedSpells.contains("CLOCKWORK_HOUNDS"), "Clockwork Hounds refused: not enough max mana");
            member().mana = 15;
            check(Persona.cast(p(), member(), Persona.Spell.MENDING) && member().mana < 15, "casting costs mana");
            check(Loot.pawnOffers().size() > 20, "Pawnbroker buys gear");
            check(f.traders.size() == 2, "Quartermaster and Pawnbroker in the start room");

            // Bought items install themselves; a duplicate is refunded.
            int emeraldsBefore = countItem(net.minecraft.world.item.Items.EMERALD);
            p().getInventory().setItem(22, Locker.deed(2));
            p().getInventory().setItem(23, Locker.bedroll());
            Locker.autoInstall(p());
            check(d.lockerSize == 27 && p().getInventory().getItem(22).isEmpty(), "locker upgrade installed itself and left the inventory");
            check(p().getInventory().getItem(23).isEmpty() && countItem(net.minecraft.world.item.Items.EMERALD) == emeraldsBefore + 20,
                    "duplicate bedroll refunded: " + (countItem(net.minecraft.world.item.Items.EMERALD) - emeraldsBefore));

            // Blink Step never lands inside a wall or over a hole.
            look(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0f, -60f);
            Vec3 blink = Persona.blinkTarget(p(), 12);
            check(blink != null, "blink found a spot");
            if (blink != null) {
                net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.containing(blink);
                check(f.level.getBlockState(at).isAir() && f.level.getBlockState(at.above()).isAir()
                        && !f.level.getBlockState(at.below()).isAir() && Math.abs(blink.y - p().getY()) < 0.01,
                        "blink spot is open floor at the same height: " + at);
            }
            look(c.getX() + 0.5, c.getY(), c.getZ() + 6.5, 0f, 0f);
            Vec3 wall = Persona.blinkTarget(p(), 12);
            check(wall == null || f.roomAt(net.minecraft.core.BlockPos.containing(wall)) != null || !f.level.getBlockState(net.minecraft.core.BlockPos.containing(wall)).isSolid(),
                    "blink toward a wall stops before it");
            p().teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
            // Alchemy: buy the table, brew a potion from monster parts.
            check(f.level.getBlockState(c.offset(-3, 0, -4)).is(net.minecraft.world.level.block.Blocks.BREWING_STAND), "brewing stand in the start room");
            Alchemy.useKit(p(), Alchemy.kit());
            check(d.alchemy, "alchemy table unlocked");
            p().getInventory().setItem(20, new ItemStack(net.minecraft.world.item.Items.ROTTEN_FLESH, 3));
            p().getInventory().setItem(21, new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE, 1));
            Alchemy.Recipe healing = Alchemy.recipe("healing");
            check(Alchemy.canBrew(p(), healing) && Alchemy.brew(p(), healing) == null, "brewed a healing potion");
            check(!Alchemy.canBrew(p(), healing), "brewing used up the parts");
            boolean potion = false;
            for (int i = 0; i < p().getInventory().getContainerSize(); i++) if (p().getInventory().getItem(i).is(net.minecraft.world.item.Items.POTION)) potion = true;
            check(potion, "potion in inventory");
            member().mana = 0;
            Alchemy.drinkMana(p(), Alchemy.manaDraught(), member());
            check(member().mana >= 15, "mana draught refills mana");
            check(f.totalMonsters > 0 && f.totalMonsters - f.monstersKilled > 0, "monster count: " + (f.totalMonsters - f.monstersKilled) + " of " + f.totalMonsters);
            check(DungeonCrawl.version().startsWith("0."), "version: " + DungeonCrawl.version());
        });
    }

    private static void wipeTest() {
        // Solo run: pause it, save it, load it back, resume it, then get wiped out by a collapse.
        step(5, () -> cmd("crawl solo"));
        step(5, () -> {
            check(run() != null && run().solo, "solo run started");
            check(run().members.get(id).lives == Run.SOLO_LIVES, "solo crawler has " + Run.SOLO_LIVES + " lives");
            run().skipFloor(p());
        });
        step(5, () -> {
            check(run().deepest == 2, "skipped to floor 2");
            DungeonCrawl.pause(run());
            check(run() == null && DungeonCrawl.paused().size() == 1, "run paused");
            Store.save();
            DungeonCrawl.paused().clear();
            Store.load(server);
            DungeonCrawl.loadPaused();
            check(DungeonCrawl.paused().size() == 1, "paused run survives save and load");
            DungeonCrawl.onJoin(p());
        });
        step(5, () -> {
            check(run() != null && run().deepest == 2 && DungeonCrawl.paused().isEmpty(), "run resumed on floor 2");
            check(floor() != null && floor().roomAt(p().blockPosition()) == floor().start, "resumed at the floor start");
            check(run().members.get(id).lives == Run.SOLO_LIVES, "lives kept");
            floor().ticksLeft = 30;
        });
        step(60, () -> {
            check(run() == null, "solo run ended after collapse");
            check(!p().isAlive(), "player killed by collapse");
            p().connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
        });
        step(5, () -> {
            check(p().isAlive() && !p().level().dimension().equals(DungeonCrawl.DUNGEON), "respawned outside dungeon");
            check(p().gameMode() == GameType.SURVIVAL, "gamemode restored after wipe");
            check(!Store.get(id).inDungeon, "inDungeon cleared after wipe");
            // Two solo crawlers at the same time, in separate dungeons.
            try {
                buddyId = spawnFake("Buddy");
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
            cmd("crawl solo");
        });
        step(5, () -> buddyCmd("crawl join"));
        step(3, () -> {
            check(DungeonCrawl.runOf(buddyId) == null, "a solo run cannot be joined");
            buddyCmd("crawl solo");
        });
        step(8, () -> {
            Run mine = run(), theirs = DungeonCrawl.runOf(buddyId);
            check(mine != null && theirs != null && mine != theirs && DungeonCrawl.runs().size() == 2, "two solo runs side by side");
            check(mine.index != theirs.index, "separate dungeon strips");
            check(p().level() == buddy().level() && p().blockPosition().distSqr(buddy().blockPosition()) > 500 * 500, "crawlers are far apart");
            Floor f = mine.floors.get(1);
            check(f.roomAt(buddy().blockPosition()) == null, "buddy is not on my floor");
            cmd("crawl leave");
            buddyCmd("crawl leave");
        });
        step(30, () -> {
            check(DungeonCrawl.runs().isEmpty(), "both solo runs ended when their crawlers left");
            check(!p().level().dimension().equals(DungeonCrawl.DUNGEON) && p().gameMode() == GameType.SURVIVAL, "leave returns player");
            check(!buddy().level().dimension().equals(DungeonCrawl.DUNGEON) && buddy().gameMode() == GameType.SURVIVAL, "leave returns buddy");
            // A party picks up everyone who is free.
            cmd("crawl party");
        });
        step(8, () -> {
            Run r = run();
            check(r != null && !r.solo && r.members.size() == 2 && r == DungeonCrawl.runOf(buddyId), "party run has both players");
            check(r.members.get(buddyId).lives == Run.PARTY_LIVES, "party lives");
            buddyCmd("crawl leave");
        });
        step(5, () -> {
            check(run() != null && run().members.size() == 1, "party carries on after one leaves");
            buddyCmd("crawl join Tester");
        });
        step(8, () -> {
            check(run() != null && run().isMember(buddyId), "buddy rejoined the party by leader name");
            buddyCmd("crawl stop");
        });
        step(3, () -> {
            check(run() != null, "a non-leader cannot stop the party");
            cmd("crawl stop");
        });
        step(5, () -> {
            check(DungeonCrawl.runs().isEmpty(), "leader stopped the party");
            check(!buddy().level().dimension().equals(DungeonCrawl.DUNGEON), "buddy sent home by stop");
            log(failures == 0 ? "RESULT PASS" : "RESULT FAIL (" + failures + ")");
            server.halt(false);
        });
    }

    private static final class Retry extends RuntimeException {
        Retry() {
            super(null, null, false, false);
        }
    }

    static void tick(MinecraftServer s) {
        if (steps.isEmpty()) return;
        // A real client confirms every teleport; the fake one has to do it by hand.
        try {
            for (UUID fakeId : fakes) {
                ServerPlayer fake = server.getPlayerList().getPlayer(fakeId);
                if (fake == null) continue;
                Field pos = fake.connection.getClass().getDeclaredField("awaitingPositionFromClient");
                Field tid = fake.connection.getClass().getDeclaredField("awaitingTeleport");
                pos.setAccessible(true);
                tid.setAccessible(true);
                Vec3 v = (Vec3) pos.get(fake.connection);
                if (v != null) {
                    fake.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(tid.getInt(fake.connection), v.x, v.y, v.z, 0f, 0f));
                }
                // A real client also reports its position every tick, which is what moves chunk loading along.
                if (fake.isAlive()) fake.level().getChunkSource().move(fake);
            }
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        if (wait > 0) {
            wait--;
            return;
        }
        Runnable r = steps.poll();
        try {
            r.run();
        } catch (Retry again) {
            steps.addFirst(r);
        } catch (Throwable t) {
            failures++;
            log("FAIL exception " + t);
            t.printStackTrace();
            steps.clear();
            log("RESULT FAIL (exception)");
            s.halt(false);
        }
    }
}
