package dungeoncrawl;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.world.phys.Vec3;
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
 * DUNGEONCRAWL_SELFTEST set, a fake player plays through all ten floors, then a party wipe and a
 * /crawl leave, logging "SELFTEST ..." lines and shutting the server down with a PASS or FAIL result.
 * It does nothing in normal play.
 */
final class SelfTest {
    private static final ArrayDeque<Runnable> steps = new ArrayDeque<>();
    private static int wait;
    private static int failures;
    private static UUID id;
    private static MinecraftServer server;

    static int begin(MinecraftServer s) {
        server = s;
        failures = 0;
        try {
            GameProfile profile = new GameProfile(UUID.randomUUID(), "Tester");
            id = profile.id();
            ServerPlayer player = new ServerPlayer(s, s.overworld(), profile, ClientInformation.createDefault());
            Connection conn = new Connection(PacketFlow.SERVERBOUND);
            Field f = Connection.class.getDeclaredField("channel");
            f.setAccessible(true);
            f.set(conn, new EmbeddedChannel());
            s.getPlayerList().placeNewPlayer(conn, player, CommonListenerCookie.createInitial(profile, false));
            player.setGameMode(GameType.SURVIVAL);
        } catch (Throwable t) {
            log("FAIL creating fake player: " + t);
            t.printStackTrace();
            return 0;
        }
        step(2, () -> cmd("crawl start"));
        step(5, () -> {
            check(DungeonCrawl.run() != null, "run started");
            check(p().level().dimension().equals(DungeonCrawl.DUNGEON), "player in dungeon dim");
            check(p().gameMode() == GameType.ADVENTURE, "adventure mode");
            planFloor(1);
        });
        return 1;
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
        Run run = DungeonCrawl.run();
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
            if (n == 2) {
                // Death and respawn.
                p().hurtServer(f.level, p().damageSources().genericKill(), Float.MAX_VALUE);
                step(3, () -> {
                    check(!p().isAlive(), "player died");
                    check(DungeonCrawl.run().members.get(id).lives == Run.MAX_LIVES - 1, "lost a life");
                    p().connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
                });
                step(5, () -> {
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
            check(f.clearedRooms() == f.combatRooms(), "all rooms cleared " + f.clearedRooms() + "/" + f.combatRooms());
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
        step(8, () -> {
            if (n >= Run.FINAL_FLOOR) {
                check(DungeonCrawl.run() == null, "run ended in victory");
                check(!p().level().dimension().equals(DungeonCrawl.DUNGEON), "sent home after victory");
                check(p().gameMode() == GameType.SURVIVAL, "gamemode restored");
                check(!Store.get(id).inDungeon, "inDungeon cleared");
                check(Store.get(id).wins == 1, "win recorded; level=" + Store.get(id).level + " ach=" + Store.get(id).achievements.size());
                wipeTest();
            } else {
                check(DungeonCrawl.run() != null && DungeonCrawl.run().members.get(id).floor == n + 1, "descended to floor " + (n + 1));
                planFloor(n + 1);
            }
        });
    }

    private static void wipeTest() {
        step(5, () -> cmd("crawl start"));
        step(5, () -> {
            check(DungeonCrawl.run() != null, "second run started");
            floor().ticksLeft = 30;
        });
        step(60, () -> {
            check(DungeonCrawl.run() == null, "run ended after collapse");
            check(!p().isAlive(), "player killed by collapse");
            p().connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
        });
        step(5, () -> {
            check(p().isAlive() && !p().level().dimension().equals(DungeonCrawl.DUNGEON), "respawned outside dungeon");
            check(p().gameMode() == GameType.SURVIVAL, "gamemode restored after wipe");
            check(!Store.get(id).inDungeon, "inDungeon cleared after wipe");
            cmd("crawl start");
        });
        step(5, () -> cmd("crawl leave"));
        step(3, () -> {
            check(!p().level().dimension().equals(DungeonCrawl.DUNGEON) && p().gameMode() == GameType.SURVIVAL, "leave returns player");
        });
        step(25, () -> {
            check(DungeonCrawl.run() == null, "run ends when nobody is left");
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
            ServerPlayer fake = p();
            if (fake != null) {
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
