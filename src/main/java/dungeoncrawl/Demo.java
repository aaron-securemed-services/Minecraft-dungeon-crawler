package dungeoncrawl;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Set;
import java.util.UUID;

/**
 * Developer-only screenshot tour. When the game is started with DUNGEONCRAWL_DEMO set, the first player
 * to join is walked through the main screens, and "DEMO SHOT <name>" is logged whenever a scene is ready
 * so an outside script can take a screenshot. Does nothing in normal play.
 */
final class Demo {
    private static final ArrayDeque<Runnable> steps = new ArrayDeque<>();
    private static int wait;
    private static UUID id;
    private static MinecraftServer server;
    private static boolean started;

    static boolean enabled() {
        return System.getenv("DUNGEONCRAWL_DEMO") != null;
    }

    private static ServerPlayer p() {
        return server.getPlayerList().getPlayer(id);
    }

    private static void step(int delay, Runnable r) {
        steps.add(() -> wait = delay);
        steps.add(r);
    }

    private static void shot(String name) {
        step(80, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", name));
        step(100, () -> {});
    }

    private static void cmd(String c) {
        server.getCommands().performPrefixedCommand(p().createCommandSourceStack(), c);
    }

    private static Run run() {
        return DungeonCrawl.runOf(id);
    }

    private static Floor floor() {
        return run().floors.get(run().members.get(id).floor);
    }

    private static void look(Vec3 at, float yaw, float pitch) {
        p().teleportTo((ServerLevel) p().level(), at.x, at.y, at.z, Set.of(), yaw, pitch, false);
    }

    private static Entity trader(String name) {
        for (UUID t : floor().traders) {
            Entity e = floor().level.getEntity(t);
            if (e != null && e.getCustomName() != null && e.getCustomName().getString().startsWith(name)) return e;
        }
        return null;
    }

    static void onJoin(ServerPlayer player) {
        if (!enabled() || started) return;
        started = true;
        server = player.level().getServer();
        id = player.getUUID();
        step(200, () -> {
            cmd("difficulty normal");
            p().addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 999999, 4, false, false));
            p().addEffect(new MobEffectInstance(MobEffects.REGENERATION, 999999, 4, false, false));
            p().addEffect(new MobEffectInstance(MobEffects.SATURATION, 999999, 0, false, false));
            cmd("crawl solo");
        });
        if ("wild".equals(System.getenv("DUNGEONCRAWL_DEMO"))) {
            wildTour();
            return;
        }
        // Floor tour: every theme from inside a monster room, and a few floors from above to show their size.
        for (int n = 1; n <= Run.FINAL_FLOOR; n++) {
            final int number = n;
            if (n > 1) step(5, () -> run().skipFloor(p()));
            step(120, () -> {
                if (number == Persona.PICK_FLOOR) {
                    cmd("crawl race ogrekin");
                    cmd("crawl class duelist");
                }
                Floor f = floor();
                // The monster room closest to the start, entered from its west side, looking east.
                Floor.Room target = null;
                for (Floor.Room[] row : f.rooms) {
                    for (Floor.Room r : row) {
                        if (r.type != Floor.RoomType.MONSTER) continue;
                        if (target == null || r.center().distSqr(f.start.center()) < target.center().distSqr(f.start.center())) target = r;
                    }
                }
                BlockPos c = target.center();
                look(new Vec3(c.getX() - 5.5, c.getY(), c.getZ() + 0.5), -90f, 8f);
            });
            // Monsters wake up, take a few steps, then hold still for the picture.
            step(50, () -> {
                for (UUID m : floor().mobRooms.keySet()) {
                    Mob mob = floor().loaded(m);
                    if (mob != null) mob.setNoAi(true);
                }
            });
            step(80, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", String.format("floor%02d_%s", number, floor().theme.name().toLowerCase())));
            step(100, () -> {});
            if (n == 1 || n == 6 || n == 12 || n == 18) {
                // From high above, with night vision, so the whole maze of room roofs and corridors shows.
                step(5, () -> {
                    Floor f = floor();
                    double half = f.grid * Floor.CELL / 2.0;
                    p().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                    p().addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 999999, 0, false, false));
                    look(new Vec3(f.origin.getX() + half, 64 + 60 + f.grid * 14, f.origin.getZ() + half), 0f, 90f);
                    DungeonCrawl.LOG.info("DEMO KEY F1");
                });
                step(300, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", String.format("floor%02d_from_above", number)));
                step(100, () -> {
                    DungeonCrawl.LOG.info("DEMO KEY F1");
                    p().removeEffect(MobEffects.NIGHT_VISION);
                    p().setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
                    BlockPos c = floor().start.center();
                    look(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 0.5), 0f, 0f);
                });
            }
        }
        step(20, () -> DungeonCrawl.LOG.info("DEMO DONE"));
    }

    /** Freezes every monster on the floor where it stands. */
    private static void freeze() {
        for (UUID m : floor().mobRooms.keySet()) {
            Mob mob = floor().loaded(m);
            if (mob != null) mob.setNoAi(true);
        }
    }

    private static Floor.Room nearest(java.util.function.Predicate<Floor.Room> which) {
        Floor f = floor();
        Floor.Room best = null;
        for (Floor.Room[] row : f.rooms) {
            for (Floor.Room r : row) {
                if (!which.test(r)) continue;
                if (best == null || r.center().distSqr(f.start.center()) < best.center().distSqr(f.start.center())) best = r;
            }
        }
        return best;
    }

    /** Walks into a room (so it wakes up), then floats up to a corner for a view over it. */
    private static void roomShot(java.util.function.Predicate<Floor.Room> which, String name, boolean hideHud) {
        Floor.Room[] room = new Floor.Room[1];
        step(5, () -> {
            room[0] = nearest(which);
            BlockPos c = room[0].center();
            look(new Vec3(c.getX() - 6.5, c.getY(), c.getZ() + 0.5), -90f, 0f);
        });
        step(60, () -> {
            freeze();
            p().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            BlockPos c = room[0].center();
            look(new Vec3(c.getX() - 6.5, c.getY() + 3.5, c.getZ() - 6.5), -45f, 28f);
            if (hideHud) DungeonCrawl.LOG.info("DEMO KEY F1");
        });
        step(80, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", name));
        step(60, () -> {
            if (hideHud) DungeonCrawl.LOG.info("DEMO KEY F1");
            p().setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
            BlockPos c = floor().start.center();
            look(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 0.5), 0f, 0f);
        });
    }

    /** Screenshots of 0.10.0: the stat window, floor 5's Sea Quarter and floor 6's Hunting Grounds. */
    private static void wildTour() {
        step(5, () -> run().skipFloor(p()));
        step(80, () -> run().skipFloor(p()));
        step(120, () -> {
            cmd("crawl race ogrekin");
            cmd("crawl class duelist");
            run().addXp(p(), 4000);
            BlockPos c = floor().start.center();
            look(new Vec3(c.getX() - 3.5, c.getY(), c.getZ() - 2.5), 135f, 30f);
        });
        step(60, () -> Stats.openWindow(p()));
        step(20, () -> DungeonCrawl.LOG.info("DEMO MOUSE 0 0 1"));
        step(60, () -> DungeonCrawl.LOG.info("DEMO SHOT stat_window"));
        step(60, () -> {
            DungeonCrawl.LOG.info("DEMO MOUSE -1 0 1");
            p().closeContainer();
        });
        step(5, () -> run().skipFloor(p()));
        step(80, () -> run().skipFloor(p()));
        step(120, () -> {});
        roomShot(r -> r.sea && r.pool == Wilds.DEEP || r.sea && r.pool == Wilds.ISLAND && r != floor().bossRoom, "sea_quarter", true);
        roomShot(r -> r.pool == Wilds.SUB, "submarine", true);
        roomShot(r -> r == floor().bossRoom, "lusca", true);
        step(5, () -> run().skipFloor(p()));
        step(120, () -> {});
        roomShot(r -> r.type == Floor.RoomType.MONSTER, "raptors", true);
        step(5, () -> {
            BlockPos c = floor().bossRoom.center();
            look(new Vec3(c.getX() - 6.5, c.getY(), c.getZ() + 0.5), -90f, 0f);
        });
        step(60, () -> {
            freeze();
            // No Recital during the picture: the dizziness would warp it.
            Mob tina = floor().loaded(floor().bossId);
            if (tina != null) tina.removeTag(Wilds.TINA);
            p().removeEffect(MobEffects.NAUSEA);
            p().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            // From the room corner farthest from her, looking down at her (she walks toward whoever came in).
            BlockPos c = floor().bossRoom.center();
            Vec3 at = tina != null ? tina.position() : Vec3.atBottomCenterOf(c);
            double cx = at.x < c.getX() + 0.5 ? c.getX() + 7.0 : c.getX() - 6.0;
            double cz = at.z < c.getZ() + 0.5 ? c.getZ() + 7.0 : c.getZ() - 6.0;
            Vec3 eye = new Vec3(cx, c.getY() + 4.5, cz);
            Vec3 d = at.add(0, 1.2, 0).subtract(eye.add(0, 1.62, 0));
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
            look(eye, yaw, pitch);
            DungeonCrawl.LOG.info("DEMO KEY F1");
        });
        step(80, () -> DungeonCrawl.LOG.info("DEMO SHOT big_tina"));
        step(40, () -> DungeonCrawl.LOG.info("DEMO KEY F1"));
        // The Crawler's Map in hand: only the rooms visited so far are drawn.
        step(5, () -> {
            p().setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
            BlockPos c = floor().start.center();
            look(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 0.5), 0f, 60f);
            p().getInventory().setSelectedSlot(0);
            p().getInventory().setItem(0, Minimap.item(floor()));
            // An empty off-hand makes the game draw the held map big, in the middle of the screen.
            p().setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            Minimap.update(floor());
        });
        step(80, () -> DungeonCrawl.LOG.info("DEMO SHOT minimap"));
        step(20, () -> DungeonCrawl.LOG.info("DEMO DONE"));
    }

    private static int firstSlot(net.minecraft.world.item.Item item) {
        for (int i = 0; i < 9; i++) if (p().getInventory().getItem(i).is(item)) return i;
        return 0;
    }

    static void tick() {
        if (steps.isEmpty()) return;
        if (wait > 0) {
            wait--;
            return;
        }
        Runnable r = steps.poll();
        try {
            r.run();
        } catch (Throwable t) {
            DungeonCrawl.LOG.error("DEMO step failed", t);
        }
    }
}
