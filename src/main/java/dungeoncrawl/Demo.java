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
            // The diner safe room: checkered floor and the four table blocks.
            BlockPos c = floor().start.center();
            look(new Vec3(c.getX() + 0.5, c.getY() + 1.5, c.getZ() + 6.5), 180f, 28f);
            p().getInventory().setSelectedSlot(firstSlot(Items.STONE_SWORD));
            Store.PlayerData d = Store.get(id);
            for (Workshop.Table t : Workshop.Table.values()) d.tables.put(t.id(), 3);
            Alchemy.useKit(p(), Alchemy.kit());
            Loot.give(p(), new ItemStack(Items.GUNPOWDER, 8));
            Loot.give(p(), new ItemStack(Items.IRON_NUGGET, 12));
            Loot.give(p(), new ItemStack(Items.ROTTEN_FLESH, 8));
            Loot.give(p(), new ItemStack(Items.BONE, 6));
            Loot.give(p(), new ItemStack(Items.SPIDER_EYE, 3));
            Loot.give(p(), new ItemStack(Items.STRING, 3));
            Loot.give(p(), new ItemStack(Items.COAL, 3));
            Loot.give(p(), Loot.coins(64));
        });
        shot("01_diner_safe_room_tables");
        step(5, () -> Workshop.showMenu(p(), Workshop.Table.SAPPER));
        shot("02_sappers_table");
        step(5, () -> {
            ItemStack sword = new ItemStack(Items.IRON_SWORD);
            sword.setDamageValue(120);
            p().getInventory().setItem(p().getInventory().getSelectedSlot(), sword);
            Workshop.showMenu(p(), Workshop.Table.ARMORER);
        });
        shot("03_armorers_table");
        step(5, () -> Workshop.showMenu(p(), Workshop.Table.KITCHEN));
        shot("04_kitchen");
        step(5, () -> {
            Entity qm = trader("Quartermaster");
            if (qm != null) qm.interact(p(), InteractionHand.MAIN_HAND, qm.position());
        });
        shot("05_quartermaster_trades");
        step(5, () -> {
            p().closeContainer();
            BlockPos c = floor().start.center();
            look(new Vec3(c.getX() + 0.5, c.getY(), c.getZ() - 2.5), 0f, 0f);
            Companions.add(p(), "fighter", "Sir Bonk");
            Companions.add(p(), "cat", "Mittens");
            Companions.setSkin(p(), "Sir Bonk", "texture:knight");
            Companions.setSkin(p(), "Mittens", "persian");
        });
        step(60, () -> {
            Entity a = Companions.entityOf(id, "Sir Bonk", server);
            Entity b = Companions.entityOf(id, "Mittens", server);
            Vec3 at = p().position();
            if (a != null) a.teleportTo(at.x + 1.4, at.y, at.z + 1.2);
            if (b != null) b.teleportTo(at.x - 1.2, at.y, at.z + 1.4);
            if (a != null) a.setYRot(180f);
            if (b != null) b.setYRot(180f);
        });
        step(5, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
        step(20, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
        shot("06_companions");
        step(5, () -> DungeonCrawl.LOG.info("DEMO KEY F5"));
        step(5, () -> {
            Journal.ensure(p());
            for (int i = 0; i < p().getInventory().getContainerSize(); i++) {
                ItemStack s = p().getInventory().getItem(i);
                if (!Journal.isJournal(s)) continue;
                Journal.refresh(p(), s);
                p().getInventory().setItem(i, ItemStack.EMPTY);
                p().getInventory().setItem(p().getInventory().getSelectedSlot(), s);
                break;
            }
        });
        step(20, () -> p().openItemGui(p().getMainHandItem(), InteractionHand.MAIN_HAND));
        shot("07_journal");
        step(5, () -> {
            p().closeContainer();
            cmd("crawl monsters");
        });
        shot("08_monster_list");
        // A look at the themed floors.
        String[] names = {"", "", "09_floor2_lower_tunnels", "10_floor3_red_sun_city", "11_floor4_rail_yards", "12_floor5_four_quarters",
                "13_floor6_overgrown_city", "14_floor7_glass_maze", "15_floor8_haunted_replica", "16_floor9_war_funnel", "17_floor10_speedway",
                "18_floor11_parade_grounds", "19_floor12_proving_halls"};
        for (int n = 2; n <= 12; n++) {
            final int floorNo = n;
            step(5, () -> {
                if (floorNo == 4) {
                    cmd("crawl race ogrekin");
                    cmd("crawl class bulwark");
                }
                run().skipFloor(p());
            });
            step(120, () -> {
                Floor f = floor();
                Floor.Room target = null;
                for (Floor.Room[] row : f.rooms) for (Floor.Room r : row) if (r.type == Floor.RoomType.MONSTER && target == null) target = r;
                if (target == null) target = f.start;
                BlockPos c = target.center();
                look(new Vec3(c.getX() + 0.5, c.getY() + 1, c.getZ() - 6.5), 0f, 12f);
            });
            step(40, () -> {
                for (UUID m : floor().mobRooms.keySet()) {
                    Mob mob = floor().loaded(m);
                    if (mob != null) mob.setNoAi(true);
                }
            });
            shot(names[floorNo]);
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
