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
            Store.PlayerData d = Store.get(id);
            for (Workshop.Table t : Workshop.Table.values()) d.tables.put(t.id(), 2);
            Alchemy.useKit(p(), Alchemy.kit());
            Loot.give(p(), new ItemStack(Items.ROTTEN_FLESH, 7));
            Loot.give(p(), new ItemStack(Items.BONE, 5));
            Loot.give(p(), new ItemStack(Items.STRING, 2));
            Loot.give(p(), new ItemStack(Items.GUNPOWDER, 5));
            Loot.give(p(), new ItemStack(Items.IRON_NUGGET, 8));
            Loot.give(p(), Loot.coins(40));
            Alchemy.showMenu(p());
        });
        shot("01_alchemy_window");
        step(5, () -> DungeonCrawl.LOG.info("DEMO MOUSE 0 0 2"));
        shot("02_alchemy_hover_ready");
        step(5, () -> DungeonCrawl.LOG.info("DEMO MOUSE 3 0 2"));
        shot("03_alchemy_hover_missing");
        step(5, () -> {
            DungeonCrawl.LOG.info("DEMO MOUSE -1 -1 0");
            p().closeContainer();
            Workshop.showMenu(p(), Workshop.Table.SAPPER);
        });
        shot("04_sapper_window");
        step(5, () -> {
            p().closeContainer();
            ItemStack sword = new ItemStack(Items.IRON_SWORD);
            sword.setDamageValue(120);
            p().getInventory().setItem(0, sword);
            Workshop.showMenu(p(), Workshop.Table.ARMORER);
        });
        step(5, () -> DungeonCrawl.LOG.info("DEMO MOUSE 0 0 1"));
        shot("05_armorer_window_hover");
        step(5, () -> {
            DungeonCrawl.LOG.info("DEMO MOUSE -1 -1 0");
            p().closeContainer();
            Workshop.showMenu(p(), Workshop.Table.KITCHEN);
        });
        shot("06_kitchen_window");
        step(5, () -> {
            p().closeContainer();
            // A monster room, frozen, to aim the Magic Missile at.
            Floor f = floor();
            Floor.Room target = null;
            for (Floor.Room[] row : f.rooms) for (Floor.Room r : row) if (r.type == Floor.RoomType.MONSTER && target == null) target = r;
            BlockPos c = target.center();
            look(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() - 6.5), 0f, 4f);
            Persona.learnForDemo(p(), Persona.Spell.MAGIC_MISSILE);
            Persona.learnForDemo(p(), Persona.Spell.ARCANE_SHIELD);
        });
        step(60, () -> {
            int n = 0;
            for (UUID m : floor().mobRooms.keySet()) {
                Mob mob = floor().loaded(m);
                if (mob == null) continue;
                mob.setNoAi(true);
                Vec3 at = p().position();
                mob.teleportTo(at.x + (n == 0 ? 0.3 : (n % 2 == 0 ? 4 : -4)), at.y, at.z + 7 + n);
                n++;
            }
            for (int i = 0; i < 9; i++) if (Persona.spellOf(p().getInventory().getItem(i)) == Persona.Spell.MAGIC_MISSILE) p().getInventory().setSelectedSlot(i);
        });
        for (int i = 0; i < 3; i++) {
            step(45, () -> {
                run().members.get(id).mana = 100;
                Persona.cast(p(), run().members.get(id), Persona.Spell.MAGIC_MISSILE);
            });
        }
        step(2, () -> DungeonCrawl.LOG.info("DEMO SHOT 07_magic_missile"));
        step(60, () -> {});
        step(5, () -> {
            run().members.get(id).mana = 100;
            Persona.cast(p(), run().members.get(id), Persona.Spell.ARCANE_SHIELD);
            for (int i = 0; i < 9; i++) if (Persona.spellOf(p().getInventory().getItem(i)) == Persona.Spell.ARCANE_SHIELD) p().getInventory().setSelectedSlot(i);
        });
        step(5, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
        step(20, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
        step(2, () -> DungeonCrawl.LOG.info("DEMO SHOT 08_arcane_shield"));
        step(60, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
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
