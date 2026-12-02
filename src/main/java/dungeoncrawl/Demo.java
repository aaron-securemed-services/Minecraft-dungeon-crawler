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
        step(100, () -> {
            BlockPos c = floor().start.center();
            look(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() - 2.5), 0f, 10f);
            p().getInventory().setSelectedSlot(firstSlot(Items.STONE_SWORD));
        });
        shot("01_side_panel_start_room");
        step(5, () -> cmd("crawl version"));
        shot("02_version_in_chat");
        step(5, () -> {
            Entity qm = trader("Quartermaster");
            if (qm != null) qm.interact(p(), InteractionHand.MAIN_HAND, qm.position());
        });
        shot("03_quartermaster_trades");
        step(5, () -> {
            p().closeContainer();
            Entity pb = trader("Pawnbroker");
            if (pb != null) pb.interact(p(), InteractionHand.MAIN_HAND, pb.position());
        });
        shot("04_pawnbroker_trades");
        step(5, () -> {
            p().closeContainer();
            Locker.use(p(), Locker.deed(1));
            Locker.containerFor(id).setItem(0, new ItemStack(Items.IRON_SWORD));
            Locker.openFor(p());
        });
        shot("05_locker");
        step(5, () -> {
            p().closeContainer();
            Alchemy.useKit(p(), Alchemy.kit());
            Loot.give(p(), new ItemStack(Items.ROTTEN_FLESH, 6));
            Loot.give(p(), new ItemStack(Items.GLASS_BOTTLE, 3));
            Loot.give(p(), new ItemStack(Items.BONE, 4));
            Alchemy.showMenu(p());
        });
        shot("06_alchemy_menu");
        step(5, () -> {
            p().getInventory().setItem(8, Bombs.item(Bombs.Bomb.LOBBER, 4));
            p().getInventory().setSelectedSlot(8);
        });
        shot("07_holding_a_bomb");
        step(5, () -> {
            // Walk into a monster room and hurt one monster so the health bars show.
            Floor f = floor();
            Floor.Room target = null;
            for (Floor.Room[] row : f.rooms) for (Floor.Room r : row) if (r.type == Floor.RoomType.MONSTER && target == null) target = r;
            BlockPos c = target.center();
            look(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() - 5.5), 0f, 8f);
        });
        step(60, () -> {
            // One monster right under the crosshair (its name and bar show), the rest off to the sides.
            int n = 0;
            for (UUID m : floor().mobRooms.keySet()) {
                Mob mob = floor().loaded(m);
                if (mob == null) continue;
                mob.setNoAi(true);
                Vec3 at = p().position();
                double dx = n == 0 ? 0 : (n % 2 == 0 ? 3.5 : -3.5);
                mob.teleportTo(at.x + dx, at.y, at.z + 3.5 + n * 0.5);
                mob.setYRot(180f);
                mob.setYHeadRot(180f);
                mob.hurtServer(floor().level, floor().level.damageSources().playerAttack(p()), 3f);
                n++;
            }
            p().getInventory().setSelectedSlot(firstSlot(Items.STONE_SWORD));
        });
        shot("08_monster_health_bars");
        step(5, () -> run().skipFloor(p()));
        step(100, () -> run().skipFloor(p()));
        step(100, () -> {
            BlockPos c = floor().start.center();
            look(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() - 2.5), 0f, 10f);
            Persona.showMenu(p(), run().members.get(id));
        });
        shot("09_race_and_class_menu");
        step(5, () -> {
            cmd("crawl race ogrekin");
            cmd("crawl class bulwark");
        });
        step(40, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
        step(40, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
        shot("10_ogrekin_bulwark_third_person");
        step(40, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
        step(5, () -> {
            Store.get(id).level = Math.max(Store.get(id).level, 4);
            cmd("crawl stats");
        });
        shot("11_stats_sheet");
        step(5, () -> {
            for (int i = 0; i < p().getInventory().getContainerSize(); i++) {
                if (Persona.spellOf(p().getInventory().getItem(i)) != null) p().getInventory().setSelectedSlot(Math.min(i, 8));
            }
            ItemStack spell = Persona.spellItem(Persona.Spell.IRON_SKIN);
            p().getInventory().setItem(7, spell);
            p().getInventory().setSelectedSlot(7);
        });
        shot("12_holding_a_spell");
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
