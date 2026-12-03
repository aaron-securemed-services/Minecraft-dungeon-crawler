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
