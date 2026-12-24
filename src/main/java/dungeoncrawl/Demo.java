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
        if ("rooms".equals(System.getenv("DUNGEONCRAWL_DEMO"))) {
            roomsTour();
            return;
        }
        if ("look".equals(System.getenv("DUNGEONCRAWL_DEMO"))) {
            lookTour();
            return;
        }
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

    /** Places the player (in spectator) at a spot in a room and points them at another spot. */
    private static void aim(Vec3 eye, Vec3 at) {
        Vec3 d = at.subtract(eye.add(0, 1.62, 0));
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        look(eye, yaw, pitch);
    }

    /** Screenshots of the bigger rooms: inside a fight room, from a walkway, a corridor, a safe room, and from above. */
    private static void roomsTour() {
        step(120, () -> {});
        String only = System.getenv("DUNGEONCRAWL_DEMO_FLOORS");
        int[] floors = only == null ? new int[]{1, 3} : java.util.Arrays.stream(only.split(",")).mapToInt(Integer::parseInt).toArray();
        int at = 1;
        for (int k = 0; k < floors.length; k++) {
            final String tag = String.format("floor%02d", floors[k]);
            for (; at < floors[k]; at++) {
                step(5, () -> {
                    // The race and class must be picked before leaving their floor.
                    if (floor().number == Persona.PICK_FLOOR) {
                        cmd("crawl race ogrekin");
                        cmd("crawl class duelist");
                    }
                    run().skipFloor(p());
                });
                step(200, () -> {});
            }
            if (k > 0 || floors[k] > 1) step(160, () -> {});
            Floor.Room[] room = new Floor.Room[1];
            // A fight room seen from just inside its west door, at standing height.
            step(5, () -> {
                room[0] = nearest(r -> r.type == Floor.RoomType.MONSTER && !r.ledge && r.pool == 0);
                BlockPos m = room[0].min;
                look(new Vec3(m.getX() + 2.5, m.getY() + 1, m.getZ() + Floor.MID + 0.5), -90f, -8f);
            });
            step(60, () -> {
                freeze();
                p().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                BlockPos m = room[0].min;
                aim(new Vec3(m.getX() + 2.5, m.getY() + 1, m.getZ() + 3.5),
                        new Vec3(m.getX() + Floor.ROOM - 4, m.getY() + 5, m.getZ() + Floor.ROOM - 6));
                DungeonCrawl.LOG.info("DEMO KEY F1");
            });
            step(80, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", tag + "_fight_room"));
            // Floor 5: one view of each quarter's style.
            for (int style = 1; style <= 3; style++) {
                final int st = style;
                Floor.Room[] q = new Floor.Room[1];
                step(20, () -> {
                    if (!floor().theme.quarters()) return;
                    q[0] = nearest(r -> floor().quarterStyle(r) == st && r.type == Floor.RoomType.MONSTER);
                    if (q[0] == null) return;
                    p().setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
                    BlockPos m = q[0].min;
                    look(new Vec3(m.getX() + 2.5, m.getY() + 1, m.getZ() + Floor.MID + 0.5), -90f, 0f);
                });
                step(60, () -> {
                    if (q[0] == null) return;
                    freeze();
                    p().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                    BlockPos m = q[0].min;
                    aim(new Vec3(m.getX() + 2.5, m.getY() + 4, m.getZ() + 2.5), new Vec3(m.getX() + Floor.ROOM - 4, m.getY() + 2, m.getZ() + Floor.ROOM - 4));
                });
                step(80, () -> {
                    if (q[0] != null) DungeonCrawl.LOG.info("DEMO SHOT {}", tag + "_quarter" + st);
                });
            }
            // Cave floors: two rooms knocked together into one cavern, seen from the far wall, low and high.
            Floor.Room[] cave = new Floor.Room[1];
            step(20, () -> {
                Floor f = floor();
                cave[0] = nearest(r -> r.cx + 1 < f.grid && f.openEast[r.cx][r.cz]);
                if (cave[0] == null) return;
                BlockPos m = cave[0].min;
                p().setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
                look(new Vec3(m.getX() + 2.5, m.getY() + 1, m.getZ() + Floor.MID + 0.5), -90f, 0f);
            });
            step(60, () -> {
                if (cave[0] == null) return;
                freeze();
                Floor.Room next = floor().rooms[cave[0].cx + 1][cave[0].cz];
                if (!next.activated) next.seen = true;
                p().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                BlockPos m = cave[0].min;
                // Clear the monsters out of the way for this one: it is about the space.
                for (UUID id : floor().mobRooms.keySet()) {
                    Mob mob = floor().loaded(id);
                    if (mob != null && mob.distanceToSqr(Vec3.atCenterOf(cave[0].center())) < 40 * 40) mob.discard();
                }
                aim(new Vec3(m.getX() + 1.5, m.getY() + 4, m.getZ() + Floor.MID + 0.5),
                        new Vec3(m.getX() + Floor.CELL + Floor.ROOM - 2, m.getY() + 7, m.getZ() + Floor.MID + 0.5));
            });
            step(80, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", tag + "_cavern"));
            step(20, () -> {
                if (cave[0] == null) return;
                BlockPos m = cave[0].min;
                aim(new Vec3(m.getX() + 1.5, m.getY() + 13, m.getZ() + Floor.MID + 0.5),
                        new Vec3(m.getX() + Floor.CELL + Floor.MID, m.getY() + 1, m.getZ() + Floor.MID + 0.5));
            });
            step(80, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", tag + "_cavern_high"));
            // A room with the walkway, seen from the walkway in one corner.
            step(20, () -> {
                p().setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
                room[0] = nearest(r -> r.ledge);
                if (room[0] == null) return;
                BlockPos m = room[0].min;
                look(new Vec3(m.getX() + 2.5, m.getY() + 1, m.getZ() + Floor.MID + 0.5), -90f, 0f);
            });
            step(60, () -> {
                if (room[0] == null) return;
                freeze();
                p().setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                BlockPos m = room[0].min;
                aim(new Vec3(m.getX() + Floor.ROOM - 3.5, m.getY() + Floor.LEDGE_Y + 1, m.getZ() + 2.5),
                        new Vec3(m.getX() + 4, m.getY() + 1, m.getZ() + Floor.ROOM - 4));
            });
            step(80, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", tag + "_walkway_room"));
            // Down a corridor from a doorway of the start room.
            step(20, () -> {
                Floor f = floor();
                Floor.Room s = f.start;
                BlockPos m = s.min;
                int cx = s.cx, cz = s.cz;
                if (cx + 1 < f.grid && f.east[cx][cz]) aim(new Vec3(m.getX() + Floor.ROOM - 4.5, m.getY() + 1, m.getZ() + Floor.MID + 0.5), new Vec3(m.getX() + Floor.CELL + 8, m.getY() + 3, m.getZ() + Floor.MID + 0.5));
                else if (cz + 1 < f.grid && f.south[cx][cz]) aim(new Vec3(m.getX() + Floor.MID + 0.5, m.getY() + 1, m.getZ() + Floor.ROOM - 4.5), new Vec3(m.getX() + Floor.MID + 0.5, m.getY() + 3, m.getZ() + Floor.CELL + 8));
                else if (cx > 0 && f.east[cx - 1][cz]) aim(new Vec3(m.getX() + 3.5, m.getY() + 1, m.getZ() + Floor.MID + 0.5), new Vec3(m.getX() - 20, m.getY() + 3, m.getZ() + Floor.MID + 0.5));
                else aim(new Vec3(m.getX() + Floor.MID + 0.5, m.getY() + 1, m.getZ() + 3.5), new Vec3(m.getX() + Floor.MID + 0.5, m.getY() + 3, m.getZ() - 20));
            });
            step(80, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", tag + "_corridor"));
            // The start room, the crawlers' safe corner.
            step(20, () -> {
                BlockPos m = floor().start.min;
                aim(new Vec3(m.getX() + 3.5, m.getY() + 4, m.getZ() + 3.5), new Vec3(m.getX() + Floor.MID, m.getY() + 1, m.getZ() + Floor.MID));
            });
            step(80, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", tag + "_safe_room"));
            // From high above with night vision, so the room roofs and corridors show.
            step(20, () -> {
                Floor f = floor();
                double half = f.grid * Floor.CELL / 2.0;
                p().addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 999999, 0, false, false));
                look(new Vec3(f.origin.getX() + half, 64 + 60 + f.grid * 22, f.origin.getZ() + half), 0f, 90f);
            });
            step(400, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", tag + "_from_above"));
            step(60, () -> {
                DungeonCrawl.LOG.info("DEMO KEY F1");
                p().removeEffect(MobEffects.NIGHT_VISION);
                p().setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
                BlockPos c = floor().start.center();
                look(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 0.5), 0f, 0f);
            });
        }
        step(20, () -> DungeonCrawl.LOG.info("DEMO DONE"));
    }

    /** The custom look: loot boxes and bombs lined up, then each magic weapon in hand, from behind the eyes and from outside. */
    private static void lookTour() {
        step(100, () -> {
            p().getInventory().clearContent();
            for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) if (slot != net.minecraft.world.entity.EquipmentSlot.MAINHAND) p().setItemSlot(slot, ItemStack.EMPTY);
            int i = 0;
            for (Loot.Tier t : Loot.Tier.values()) show(Loot.box(t), i++, 0);
            i = 0;
            for (Bombs.Bomb b : Bombs.Bomb.values()) show(Bombs.item(b, 1), i++, 1);
            BlockPos m = floor().start.min;
            look(new Vec3(m.getX() + 9.5, m.getY() + 1, m.getZ() + 6.3), 180f, 6f);
        });
        shot("look_lineup");
        step(5, () -> {
            for (Arsenal.Weapon w : Arsenal.Weapon.values()) p().getInventory().setItem(w.ordinal(), Arsenal.item(w));
            for (int b = 0; b < 3; b++) p().getInventory().setItem(3 + b, Bombs.item(Bombs.Bomb.values()[b], 1));
            for (int t = 0; t < 3; t++) p().getInventory().setItem(6 + t, Loot.box(Loot.Tier.values()[t * 2 + 1]));
            p().setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        });
        for (Arsenal.Weapon w : Arsenal.Weapon.values()) {
            String name = "look_" + w.name().toLowerCase();
            step(5, () -> {
                BlockPos c = floor().start.center();
                look(new Vec3(c.getX() + 6.5, c.getY(), c.getZ() + 0.5), -60f, 4f);
                p().getInventory().setSelectedSlot(w.ordinal());
                p().connection.send(new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(w.ordinal()));
            });
            shot(name + "_hand");
            step(1, () -> p().getCooldowns().addCooldown(p().getMainHandItem(), 160));
            step(30, () -> DungeonCrawl.LOG.info("DEMO SHOT {}", name + "_recharging"));
            step(100, () -> {});
            step(5, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
            step(2, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
            shot(name + "_front");
            step(5, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
        }
        step(20, () -> DungeonCrawl.LOG.info("DEMO DONE"));
    }

    private static void show(ItemStack stack, int column, int row) {
        BlockPos m = floor().start.min;
        var frame = new net.minecraft.world.entity.decoration.GlowItemFrame(p().level(), m.offset(7 + column, 3 - row, 1), net.minecraft.core.Direction.SOUTH);
        frame.setItem(stack, false);
        frame.setInvisible(true);
        p().level().addFreshEntity(frame);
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
