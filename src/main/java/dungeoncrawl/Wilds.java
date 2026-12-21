package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * The wild floors, after the books: Floor 5's flooded Sea Quarter (a sunken submarine and Lusca, the
 * brood mother) and Floor 6's Hunting Grounds (raptor packs, Big Tina and her Recital, Kiwi, and Hunters
 * who roam the floor looking for crawlers). Deeper floors borrow both as rare event rooms.
 */
final class Wilds {
    private Wilds() {}

    // ---------------------------------------------------------------- tags and items

    static final String RAPTOR = "dungeoncrawl_raptor";
    static final String BITE = "dungeoncrawl_bite_";
    static final String KIWI = "dungeoncrawl_kiwi";
    static final String TINA = "dungeoncrawl_tina";
    static final String LUSCA = "dungeoncrawl_lusca";
    static final String HUNTER = "dungeoncrawl_hunter";
    static final String PUP = "dungeoncrawl_pup";
    static final String ITEM_TAG = "dungeoncrawl_wild";

    /** Pool styles for flooded rooms. */
    static final int NONE = 0, SHALLOW = 1, DEEP = 2, ISLAND = 3, SUB = 4;
    /** Event rooms on floors 7-18. */
    static final int VAULT = 1, NEST = 2;

    /** Five minutes after the floor opens, the Hunters are let loose. */
    static final int GRACE_TICKS = 5 * 60 * 20;

    static final List<String> HUNTER_NAMES = List.of("Brax of the Outer Rim", "Velma Two-Guns", "The Collector's Nephew",
            "Skrell the Patient", "Dame Orsolya", "Gutterjack", "Mister Fennimore", "Tallow the Taxidermist", "Quillon Vey", "Big Game Barry");

    static boolean isHuntingGrounds(Floor f) {
        return f.theme == Theme.OVERGROWN_CITY;
    }

    static boolean isSeaFloor(Floor f) {
        return f.theme == Theme.FOUR_QUARTERS;
    }

    private static ItemStack named(ItemStack stack, String kind, String title, int color, String... lines) {
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(title).withStyle(s -> s.withItalic(false).withBold(true)).withColor(color));
        List<Component> lore = new ArrayList<>();
        for (String text : lines) {
            for (String line : ItemInfo.wrap(text)) lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        }
        stack.set(DataComponents.LORE, new ItemLore(lore));
        CompoundTag tag = new CompoundTag();
        tag.putString(ITEM_TAG, kind);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    static String kindOf(ItemStack stack) {
        if (stack.isEmpty()) return "";
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr(ITEM_TAG, "");
    }

    /** The trophy a Hunter leaves behind. Three buy a prize box; the Pawnbroker pays coins for one. */
    static ItemStack hand(int count) {
        return named(new ItemStack(Items.RABBIT_FOOT, count), "hand", "Hunter's Hand", 0xE0B48A,
                "A trophy from a Hunter who came here to hunt you. Turnabout.",
                "Prize counter (Quartermaster, floor 6): 3 hands for a Gold Prize Box. The Pawnbroker pays 6 coins each.");
    }

    /** Ends Big Tina's fight without a kill: use it on Kiwi, the raptor pack mother. */
    static ItemStack takeItAllBack() {
        ItemStack stack = named(new ItemStack(Items.DRAGON_BREATH), "takeback", "I Take It All Back", 0xF48FB1,
                "A potion that undoes a transformation. Right-click Kiwi, the raptor pack mother, with it during Big Tina's fight.",
                "Big Tina stops, the stairs open, and everyone gets a better prize than a kill would.");
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        return stack;
    }

    /** Three minutes of breathing underwater. */
    static ItemStack waterScroll(int count) {
        ItemStack stack = named(new ItemStack(Items.PAPER, count), "scroll", "Scroll of Water Breathing", 0x4FC3F7,
                "Read it (hold right-click): breathe underwater for 3 minutes. For the Sea Quarter on floor 5.");
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("flow_banner_pattern"));
        stack.set(DataComponents.CONSUMABLE, Consumables.defaultDrink().consumeSeconds(1.0f)
                .hasConsumeParticles(false)
                .onConsume(new ApplyStatusEffectsConsumeEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 20 * 180, 0))).build());
        return stack;
    }

    /** Leggings that hold more air and swim faster. */
    static ItemStack belt() {
        ItemStack stack = named(new ItemStack(Items.LEATHER_LEGGINGS), "belt", "Belt of Buoyancy", 0x26C6DA,
                "Worn on the legs. Hold your breath much longer and swim much faster. As much armour as iron leggings.");
        stack.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0x26C6DA));
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
                .add(Attributes.ARMOR, new AttributeModifier(Identifier.fromNamespaceAndPath(DungeonCrawl.MOD_ID, "belt_armor"), 5,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.LEGS)
                .add(Attributes.OXYGEN_BONUS, new AttributeModifier(Identifier.fromNamespaceAndPath(DungeonCrawl.MOD_ID, "belt_air"), 3,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.LEGS)
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY, new AttributeModifier(Identifier.fromNamespaceAndPath(DungeonCrawl.MOD_ID, "belt_swim"), 0.66,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.LEGS)
                .build());
        return stack;
    }

    private static MerchantOffer sell(int price, ItemStack result) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, price), result, 9999, 0, 0f);
    }

    /** Extra Quartermaster stock for the wild floors. */
    static List<MerchantOffer> shopOffers(int floor) {
        List<MerchantOffer> offers = new ArrayList<>();
        if (floor >= 4) {
            offers.add(sell(6, waterScroll(2)));
            offers.add(sell(24, belt()));
        }
        if (floor == 6) offers.add(sell(30, takeItAllBack()));
        if (floor >= 6) {
            offers.add(new MerchantOffer(new ItemCost(Items.RABBIT_FOOT, 3), Loot.box(Loot.Tier.GOLD, "Prize"), 9999, 0, 0f));
        }
        return offers;
    }

    static MerchantOffer pawnHand() {
        return new MerchantOffer(new ItemCost(Items.RABBIT_FOOT), Loot.coins(6), 9999, 0, 0f);
    }

    // ---------------------------------------------------------------- planning which rooms are wild

    /**
     * Decides which rooms flood and which are event rooms. Runs at the end of the layout with its own
     * random numbers, so the floor's maze and rooms come out the same as before this existed.
     */
    static void plan(Floor f) {
        RandomSource r = RandomSource.create(f.seed ^ 0x5EA5EA5EAL);
        if (isSeaFloor(f)) {
            int half = f.grid / 2;
            boolean bx = f.bossRoom.cx < half, bz = f.bossRoom.cz < half;
            Floor.Room sub = null;
            for (Floor.Room[] row : f.rooms) {
                for (Floor.Room room : row) {
                    if ((room.cx < half) != bx || (room.cz < half) != bz || room.isHaven()) continue;
                    room.sea = true;
                    if (room == f.bossRoom) {
                        room.pool = ISLAND;
                    } else {
                        room.pool = r.nextInt(3) == 0 ? SHALLOW : r.nextInt(2) == 0 ? DEEP : ISLAND;
                        if (sub == null || (room.district && !sub.district)) sub = room;
                    }
                }
            }
            if (sub != null) {
                // The quarter's district is the sunken submarine, with its captain aboard.
                sub.pool = SUB;
                sub.district = true;
            }
        } else if (f.number >= 7 && r.nextInt(100) < 60) {
            List<Floor.Room> options = new ArrayList<>();
            for (Floor.Room[] row : f.rooms) for (Floor.Room room : row) if (room.type == Floor.RoomType.MONSTER && !room.district) options.add(room);
            if (!options.isEmpty()) {
                Floor.Room room = options.get(r.nextInt(options.size()));
                if (r.nextBoolean()) {
                    room.event = VAULT;
                    room.pool = DEEP;
                    room.type = Floor.RoomType.TREASURE;
                } else {
                    room.event = NEST;
                }
            }
        }
    }

    // ---------------------------------------------------------------- pools

    private static final int[][][] DEPTHS = new int[5][][];

    /**
     * How deep each block of a room's floor is under water, for a pool style. Every step down is one block
     * from its neighbours, so you can always climb out, and the water can never spill.
     */
    static int[][] depths(int style) {
        if (style <= 0) return null;
        if (DEPTHS[style] != null) return DEPTHS[style];
        int n = Floor.ROOM;
        int c = Floor.MID;
        boolean[][] dry = new boolean[n][n];
        for (int x = 0; x < n; x++) {
            for (int z = 0; z < n; z++) {
                boolean outside = x < 2 || z < 2 || x > n - 3 || z > n - 3;
                boolean island = style == ISLAND && (Math.abs(x - c) <= 2 && Math.abs(z - c) <= 2 || Math.abs(x - c) <= 1 || Math.abs(z - c) <= 1);
                boolean hull = style == SUB && (x >= c - 3 && x <= c + 3 && Math.abs(z - c) <= 1 || Math.abs(x - c) == 4 && z == c);
                dry[x][z] = outside || island || hull;
            }
        }
        int[][] depth = new int[n][n];
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        for (int x = 0; x < n; x++) {
            for (int z = 0; z < n; z++) {
                depth[x][z] = dry[x][z] ? 0 : -1;
                if (dry[x][z]) queue.add(new int[]{x, z});
            }
        }
        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = p[0] + d[0], z = p[1] + d[1];
                if (x < 0 || z < 0 || x >= n || z >= n || depth[x][z] >= 0) continue;
                depth[x][z] = depth[p[0]][p[1]] + 1;
                queue.add(new int[]{x, z});
            }
        }
        int cap = style == SHALLOW ? 1 : 3;
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) depth[x][z] = Math.min(cap, depth[x][z]);
        DEPTHS[style] = depth;
        return depth;
    }

    /** Digs and fills the pools, builds the submarine, and lays out the raptor nests. */
    static void build(Floor f) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int y0 = Floor.BASE_Y;
        for (Floor.Room[] row : f.rooms) {
            for (Floor.Room room : row) {
                int ox = room.min.getX(), oz = room.min.getZ();
                if (room.event == NEST) {
                    for (int[] c : new int[][]{{2, 2}, {Floor.ROOM - 3, 2}, {2, Floor.ROOM - 3}, {Floor.ROOM - 3, Floor.ROOM - 3}, {3, 2}, {2, 3}}) {
                        f.level.setBlock(pos.set(ox + c[0], y0 + 1, oz + c[1]), Blocks.HAY_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
                int[][] depth = depths(room.pool);
                if (depth == null) continue;
                BlockState water = f.drained ? Blocks.AIR.defaultBlockState() : Blocks.WATER.defaultBlockState();
                for (int x = 0; x < Floor.ROOM; x++) {
                    for (int z = 0; z < Floor.ROOM; z++) {
                        int d = depth[x][z];
                        if (d <= 0) continue;
                        f.level.setBlock(pos.set(ox + x, y0 - d, oz + z), ((x + z) % 5 == 0 ? Blocks.DARK_PRISMARINE : Blocks.PRISMARINE).defaultBlockState(), Block.UPDATE_CLIENTS);
                        for (int y = y0 - d + 1; y <= y0; y++) f.level.setBlock(pos.set(ox + x, y, oz + z), water, Block.UPDATE_CLIENTS);
                    }
                }
                if (room.pool == SUB) buildSub(f, room);
            }
        }
    }

    /** The Akula: a hull lying in the pool with its deck at floor level, a conning tower and the pump lever. */
    private static void buildSub(Floor f, Floor.Room room) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int c = Floor.MID, ox = room.min.getX(), oz = room.min.getZ(), y0 = Floor.BASE_Y;
        for (int x = c - 4; x <= c + 4; x++) {
            for (int z = c - 1; z <= c + 1; z++) {
                boolean in = Math.abs(x - c) <= 3 || z == c;
                if (!in) continue;
                for (int y = y0 - 3; y <= y0; y++) {
                    BlockState hull = y == y0 ? Blocks.POLISHED_DEEPSLATE.defaultBlockState() : Blocks.DEEPSLATE_TILES.defaultBlockState();
                    f.level.setBlock(pos.set(ox + x, y, oz + z), hull, Block.UPDATE_CLIENTS);
                }
            }
        }
        f.level.setBlock(pos.set(ox + c - 1, y0 + 1, oz + c), Blocks.IRON_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        f.level.setBlock(pos.set(ox + c, y0 + 1, oz + c), Blocks.IRON_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        f.level.setBlock(pos.set(ox + c + 1, y0 + 1, oz + c), Blocks.IRON_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        f.level.setBlock(pos.set(ox + c, y0 + 2, oz + c), Blocks.IRON_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        f.level.setBlock(pos.set(ox + c, y0 + 3, oz + c), Blocks.SEA_LANTERN.defaultBlockState(), Block.UPDATE_CLIENTS);
        f.level.setBlock(pumpLever(f, room), Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, Direction.NORTH), Block.UPDATE_CLIENTS);
    }

    static BlockPos pumpLever(Floor f, Floor.Room room) {
        return room.min.offset(Floor.MID, 1, Floor.MID - 1);
    }

    /** The pump lever: drains every pool in the Sea Quarter, or floods them again. */
    static boolean onLever(ServerPlayer player, BlockPos at) {
        Run run = DungeonCrawl.runOf(player.getUUID());
        if (run == null) return false;
        for (Floor f : run.floors.values()) {
            if (f.closed || !isSeaFloor(f)) continue;
            for (Floor.Room[] row : f.rooms) {
                for (Floor.Room room : row) {
                    if (room.pool != SUB || !pumpLever(f, room).equals(at)) continue;
                    f.drained = !f.drained;
                    for (Floor.Room[] row2 : f.rooms) for (Floor.Room r2 : row2) if (r2.sea) setWater(f, r2, !f.drained);
                    List<ServerPlayer> here = run.playersOnFloor(f.number, false);
                    Announcer.say(here, f.drained
                            ? "Someone pulled the Akula's bilge pump. The Sea Quarter is draining. Anything with gills is having a very bad day."
                            : "The bilge pump runs backwards. The Sea Quarter floods again. Hold your breath.");
                    for (ServerPlayer p : here) Announcer.sound(p, SoundEvents.BUCKET_EMPTY, 0.6f);
                    Achievement.grant(player, Achievement.BILGE_RAT);
                    return true;
                }
            }
        }
        return false;
    }

    private static void setWater(Floor f, Floor.Room room, boolean full) {
        int[][] depth = depths(room.pool);
        if (depth == null) return;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState state = (full ? Blocks.WATER : Blocks.AIR).defaultBlockState();
        for (int x = 0; x < Floor.ROOM; x++) {
            for (int z = 0; z < Floor.ROOM; z++) {
                int d = depth[x][z];
                for (int y = Floor.BASE_Y - d + 1; y <= Floor.BASE_Y && d > 0; y++) {
                    pos.set(room.min.getX() + x, y, room.min.getZ() + z);
                    BlockState now = f.level.getBlockState(pos);
                    if (full ? now.isAir() : now.is(Blocks.WATER)) f.level.setBlock(pos, state, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** A random spot under water in this room, deep enough for {@code need} blocks, or null. */
    static BlockPos waterSpot(Floor f, Floor.Room room, RandomSource rng, int need) {
        int[][] depth = depths(room.pool);
        if (depth == null || f.drained) return null;
        for (int attempt = 0; attempt < 40; attempt++) {
            int x = 2 + rng.nextInt(Floor.ROOM - 4), z = 2 + rng.nextInt(Floor.ROOM - 4);
            if (depth[x][z] >= need) return room.min.offset(x, -depth[x][z] + 1, z);
        }
        return null;
    }

    // ---------------------------------------------------------------- who lives in the wild rooms

    private static final List<EntityType<? extends Mob>> SEA_DEEP = List.of(EntityTypes.DROWNED, EntityTypes.DROWNED, EntityTypes.GUARDIAN, EntityTypes.PUFFERFISH);
    private static final List<EntityType<? extends Mob>> SEA_SHALLOW = List.of(EntityTypes.DROWNED, EntityTypes.DROWNED, EntityTypes.PUFFERFISH);

    /** The monster to spawn in a wild room, or null for the floor's usual crowd. */
    static EntityType<? extends Mob> pick(Floor f, Floor.Room room, RandomSource rng) {
        if (room.pool > NONE && !f.drained) {
            List<EntityType<? extends Mob>> list = room.pool == SHALLOW ? SEA_SHALLOW : SEA_DEEP;
            return list.get(rng.nextInt(list.size()));
        }
        if (room.pool > NONE) return EntityTypes.DROWNED;
        if (room.event == NEST) return EntityTypes.CHICKEN;
        return null;
    }

    /** Wild rooms only hold their own monsters, not ones from the JSON list. */
    static boolean ownRoster(Floor.Room room) {
        return room.pool > NONE || room.event > 0;
    }

    /** Fits a freshly made monster to its room: raptor bodies and brains, fish in the water. */
    static void prepare(Floor f, Floor.Room room, Mob mob, RandomSource rng) {
        if (mob instanceof Chicken) makeRaptor(mob, f.number, 2.6);
        if (mob.getType() == EntityTypes.PUFFERFISH) {
            AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
            if (health != null) health.setBaseValue(10);
            AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
            if (scale != null) scale.setBaseValue(1.8);
        }
        if (mob.getType() == EntityTypes.GUARDIAN || mob.getType() == EntityTypes.PUFFERFISH) {
            BlockPos spot = waterSpot(f, room, rng, mob.getType() == EntityTypes.GUARDIAN ? 2 : 1);
            if (spot != null) mob.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, mob.getYRot(), 0f);
        }
        if (mob.getType() == EntityTypes.DROWNED && room.pool > NONE && rng.nextInt(10) < 4) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
        }
    }

    /** What to call a monster in a wild room, or null for its usual name. */
    static Component label(Floor.Room room, Mob mob) {
        if (mob.entityTags().contains(RAPTOR)) return Component.literal("Raptor").withColor(0xE57373);
        if (mob.getType() == EntityTypes.GUARDIAN) return Component.literal(room.pool == SUB ? "Sentinel Gun" : "Concierge Shark").withColor(0x4FB3BF);
        if (mob.getType() == EntityTypes.PUFFERFISH) return Component.literal("Spite Puffer").withColor(0xFFD54F);
        if (mob.getType() == EntityTypes.DROWNED && room.pool > NONE) return Component.literal("Drowned Deckhand").withColor(0x4FB3BF);
        return null;
    }

    static void onEnter(Floor f, Floor.Room room) {
        List<ServerPlayer> here = f.run.playersOnFloor(f.number, false);
        if (room.event == VAULT) {
            Announcer.say(here, "Event room: a flooded vault. There is treasure at the bottom and something with teeth on top of it.");
        } else if (room.event == NEST) {
            Announcer.say(here, "Event room: a raptor nest. Do not touch the eggs. There are no eggs. Run anyway.");
        } else if (room.pool == SUB) {
            Announcer.say(here, "You've found the Akula, a submarine nobody remembers parking here. Its captain is aboard, and so is a bilge pump lever. Pull it and the whole Sea Quarter drains.");
        } else if (room.sea && !f.seaAnnounced) {
            f.seaAnnounced = true;
            Announcer.say(here, "Welcome to the Sea Quarter. The rooms are flooded and the locals have gills. A Scroll of Water Breathing would be wise. So would swimming.");
        }
    }

    /** After a district boss appears: the submarine's is its captain. */
    static void onDistrict(Floor f, Floor.Room room, Mob boss) {
        if (room.pool != SUB) return;
        String name = "Captain of the Akula";
        f.districtNames.put(boss.getUUID(), name);
        f.baseNames.put(boss.getUUID(), Component.literal("District Boss ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(name).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)));
        boss.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
        f.updateHealthName(boss);
    }

    /** After the floor's guardian appears: Big Tina gets Kiwi, Lusca goes in the water. */
    static void onBoss(Floor f, Floor.Room room, Mob boss, ServerPlayer trigger, RandomSource rng) {
        if (isHuntingGrounds(f)) {
            boss.addTag(TINA);
            Mob kiwi = f.spawnExtraInRoom(room, EntityTypes.CHICKEN, trigger);
            if (kiwi != null) {
                kiwi.addTag(KIWI);
                AttributeInstance scale = kiwi.getAttribute(Attributes.SCALE);
                if (scale != null) scale.setBaseValue(3.6);
                AttributeInstance health = kiwi.getAttribute(Attributes.MAX_HEALTH);
                if (health != null) health.setBaseValue(health.getBaseValue() * 2.5);
                kiwi.setHealth(kiwi.getMaxHealth());
                kiwi.setGlowingTag(true);
                kiwi.setCustomNameVisible(true);
                f.baseNames.put(kiwi.getUUID(), Component.literal("Kiwi, the Pack Mother").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
                f.updateHealthName(kiwi);
                f.kiwiId = kiwi.getUUID();
                f.totalMonsters++;
            }
            Announcer.say(f.run.playersOnFloor(f.number, false), "Big Tina takes the stage, with Kiwi, her pack mother, at her side. When she sings The Recital you'll want to join in. Get behind something. Rumour says a certain potion would end the show early.");
        } else if (isSeaFloor(f)) {
            boss.addTag(LUSCA);
            BlockPos spot = waterSpot(f, room, rng, 3);
            if (spot != null) boss.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
        }
    }

    // ---------------------------------------------------------------- raptors

    @SuppressWarnings("unchecked")
    private static GoalSelector selector(Mob mob, String name) {
        try {
            Field field = Mob.class.getDeclaredField(name);
            field.setAccessible(true);
            return (GoalSelector) field.get(mob);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("No " + name + " on Mob", e);
        }
    }

    /** Drops everything a mob would normally do, so it can be given new behaviour. */
    static void clearGoals(Mob mob) {
        selector(mob, "goalSelector").removeAllGoals(g -> true);
        selector(mob, "targetSelector").removeAllGoals(g -> true);
    }

    /** Turns a chicken into a raptor: big, fast, mean, and it bites. */
    static void makeRaptor(Mob mob, int floor, double size) {
        mob.addTag(RAPTOR);
        float bite = (float) (3.0 * (1.0 + 0.10 * (floor - 1)));
        mob.addTag(BITE + bite);
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(14);
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(0.32);
        AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
        if (scale != null) scale.setBaseValue(size);
        AttributeInstance follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (follow != null) follow.setBaseValue(32);
        raptorBrain(mob, bite);
    }

    /** Raptor behaviour is lost when a chunk unloads; this puts it back when the raptor loads again. */
    static void onLoad(Entity e) {
        if (!(e instanceof Mob mob) || !e.entityTags().contains(RAPTOR)) return;
        float bite = 4;
        for (String t : e.entityTags()) {
            if (t.startsWith(BITE)) {
                try {
                    bite = Float.parseFloat(t.substring(BITE.length()));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        raptorBrain(mob, bite);
    }

    private static void raptorBrain(Mob mob, float bite) {
        clearGoals(mob);
        GoalSelector goals = selector(mob, "goalSelector");
        goals.addGoal(0, new FloatGoal(mob));
        goals.addGoal(1, new Hunt(mob, bite));
        if (mob instanceof net.minecraft.world.entity.PathfinderMob pm) goals.addGoal(5, new RandomStrollGoal(pm, 1.0));
        goals.addGoal(6, new LookAtPlayerGoal(mob, Player.class, 8f));
        selector(mob, "targetSelector").addGoal(1, new NearestAttackableTargetGoal<>(mob, Player.class, true));
    }

    /** Runs at its target, bites when close, and pounces from a few blocks away. */
    static final class Hunt extends Goal {
        private final Mob mob;
        private final float bite;
        private int cooldown;
        private int repath;
        private int pounce;

        Hunt(Mob mob, float bite) {
            this.mob = mob;
            this.bite = bite;
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        private LivingEntity target() {
            LivingEntity t = mob.getTarget();
            if (t == null || !t.isAlive()) return null;
            if (t instanceof Player p && (p.isCreative() || p.isSpectator())) return null;
            return t;
        }

        @Override
        public boolean canUse() {
            return target() != null;
        }

        @Override
        public boolean canContinueToUse() {
            return target() != null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity t = target();
            if (t == null) return;
            mob.getLookControl().setLookAt(t, 30f, 30f);
            if (--repath <= 0) {
                repath = 8;
                mob.getNavigation().moveTo(t, 1.5);
            }
            if (cooldown > 0) cooldown--;
            if (pounce > 0) pounce--;
            double dist = mob.distanceTo(t);
            double reach = mob.getBbWidth() * 0.6 + t.getBbWidth() * 0.5 + 0.9;
            if (dist <= reach && cooldown <= 0 && mob.hasLineOfSight(t) && mob.level() instanceof ServerLevel level) {
                t.hurtServer(level, mob.damageSources().mobAttack(mob), bite);
                level.playSound(null, mob.blockPosition(), SoundEvents.PARROT_IMITATE_RAVAGER, SoundSource.HOSTILE, 0.8f, 1.6f);
                cooldown = 20;
            } else if (dist > 3 && dist < 7 && pounce <= 0 && mob.onGround() && mob.hasLineOfSight(t)) {
                Vec3 dir = t.position().subtract(mob.position());
                dir = new Vec3(dir.x, 0, dir.z).normalize();
                mob.setDeltaMovement(dir.x * 0.9, 0.42, dir.z * 0.9);
                pounce = 50 + mob.getRandom().nextInt(40);
            }
        }
    }

    // ---------------------------------------------------------------- the floor's running events

    static void tick(Floor f) {
        if (isHuntingGrounds(f)) {
            if (f.age % 200 == 0) recital(f);
            hunters(f);
        }
        if (isSeaFloor(f) && f.age % 300 == 0) brood(f);
    }

    /** Big Tina sings: everyone who can see her slows, reels, and is pulled toward the stage. */
    private static void recital(Floor f) {
        Mob tina = f.loaded(f.bossId);
        if (tina == null || !tina.entityTags().contains(TINA)) return;
        List<ServerPlayer> heard = new ArrayList<>();
        for (ServerPlayer p : f.run.playersOnFloor(f.number, true)) {
            if (p.isCreative() || p.isSpectator() || p.distanceTo(tina) > 20 || !tina.hasLineOfSight(p)) continue;
            heard.add(p);
            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
            p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 100, 0));
            Vec3 dir = tina.position().subtract(p.position());
            dir = new Vec3(dir.x, 0, dir.z).normalize();
            p.setDeltaMovement(dir.x * 1.1, 0.35, dir.z * 1.1);
            p.connection.send(new ClientboundSetEntityMotionPacket(p));
            Announcer.info(p, "Big Tina sings The Recital. You want to join the performance! Break line of sight.");
        }
        if (heard.isEmpty()) return;
        f.level.playSound(null, tina.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2f, 1.4f);
        f.level.sendParticles(ParticleTypes.NOTE, tina.getX(), tina.getY() + tina.getBbHeight() + 0.5, tina.getZ(), 12, 1.5, 0.5, 1.5, 1);
    }

    /** Lusca keeps having pups while she lives: small sharks that don't count toward clearing the room. */
    private static void brood(Floor f) {
        Mob lusca = f.loaded(f.bossId);
        if (lusca == null || !lusca.entityTags().contains(LUSCA) || f.drained) return;
        int pups = 0;
        for (UUID id : f.extras.keySet()) {
            Mob m = f.loaded(id);
            if (m != null && m.entityTags().contains(PUP)) pups++;
        }
        if (pups >= 4) return;
        BlockPos spot = waterSpot(f, f.bossRoom, f.rng, 2);
        if (spot == null) return;
        Mob pup = EntityTypes.GUARDIAN.create(f.level, EntitySpawnReason.EVENT);
        if (pup == null) return;
        pup.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0f, 0f);
        pup.setPersistenceRequired();
        f.tag(pup);
        pup.addTag(PUP);
        AttributeInstance scale = pup.getAttribute(Attributes.SCALE);
        if (scale != null) scale.setBaseValue(0.6);
        AttributeInstance health = pup.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(12);
        pup.setHealth(pup.getMaxHealth());
        f.baseNames.put(pup.getUUID(), Component.literal("Octo-Shark Pup").withColor(0x4FB3BF));
        f.updateHealthName(pup);
        f.level.addFreshEntity(pup);
        f.extras.put(pup.getUUID(), f.bossRoom);
        f.level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, spot.getX() + 0.5, spot.getY() + 0.5, spot.getZ() + 0.5, 20, 0.4, 0.4, 0.4, 0.1);
    }

    // ---------------------------------------------------------------- Hunters

    private static boolean prey(ServerPlayer p, Floor f) {
        if (!p.isAlive() || p.isCreative() || p.isSpectator()) return false;
        Floor.Room in = f.roomAt(p.blockPosition());
        return in == null || !in.isHaven();
    }

    /**
     * After the grace period, Hunters keep arriving and track the nearest crawler through the maze,
     * room by room. They won't follow you into a safe room. They'll wait.
     */
    private static void hunters(Floor f) {
        if (f.age < GRACE_TICKS) {
            if (f.age == GRACE_TICKS - 60 * 20) {
                Announcer.say(f.run.playersOnFloor(f.number, false), "One minute until the grace period ends. Then the Hunters come in. They paid a lot for their licences.");
            }
            return;
        }
        List<ServerPlayer> crawlers = new ArrayList<>();
        for (ServerPlayer p : f.run.playersOnFloor(f.number, true)) if (prey(p, f)) crawlers.add(p);
        if (f.age == GRACE_TICKS) {
            List<ServerPlayer> here = f.run.playersOnFloor(f.number, false);
            Announcer.say(here, "The grace period is over. Hunters are loose on this floor, and they're hunting you. Kill one and take its hand: the Quartermaster runs a prize counter.");
            for (ServerPlayer p : here) Announcer.sound(p, SoundEvents.RAID_HORN.value(), 0.8f);
        }

        int alive = 0;
        if (f.age % 20 == 0) {
            for (var e : f.extras.entrySet()) {
                Mob h = f.loaded(e.getKey());
                if (h == null || !h.entityTags().contains(HUNTER)) continue;
                alive++;
                steer(f, h, e.getValue(), crawlers);
            }
        }

        int party = Math.max(1, f.run.aliveCount());
        int cap = Math.min(8, 2 + 2 * party);
        if (f.age % (45 * 20) == 0 && !crawlers.isEmpty()) {
            int count = 0;
            for (UUID id : f.extras.keySet()) {
                Entity e = f.level.getEntity(id);
                if (e == null || e.entityTags().contains(HUNTER)) count++;
            }
            if (count < cap) spawnHunter(f, crawlers);
        }
    }

    private static void steer(Floor f, Mob h, Floor.Room home, List<ServerPlayer> crawlers) {
        Floor.Room in = f.roomAt(h.blockPosition());
        if (in != null && in.isHaven()) {
            BlockPos c = home.center();
            h.teleportTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
            h.setTarget(null);
            return;
        }
        ServerPlayer prey = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : crawlers) {
            double d = p.distanceToSqr(h);
            if (d < best) {
                best = d;
                prey = p;
            }
        }
        if (prey == null) {
            if (h.getTarget() instanceof ServerPlayer p && !prey(p, f)) h.setTarget(null);
            return;
        }
        if (best < 16 * 16 && h.hasLineOfSight(prey)) {
            h.setTarget(prey);
            return;
        }
        // Out of sight: follow the corridors toward the crawler, one room at a time.
        h.setTarget(null);
        int[] from = f.cellOf(h.blockPosition()), to = f.cellOf(prey.blockPosition());
        if (from == null || to == null) return;
        BlockPos goal;
        if (from[0] == to[0] && from[1] == to[1]) {
            goal = prey.blockPosition();
        } else {
            int[] next = f.stepToward(from[0], from[1], to[0], to[1]);
            goal = f.rooms[next[0]][next[1]].center();
        }
        h.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 1.15);
    }

    private static void spawnHunter(Floor f, List<ServerPlayer> crawlers) {
        // Somewhere two to five rooms from the nearest crawler: close enough to be loaded, far enough to be a surprise.
        List<Floor.Room> options = new ArrayList<>();
        for (Floor.Room[] row : f.rooms) {
            for (Floor.Room room : row) {
                if (room.isHaven()) continue;
                int near = Integer.MAX_VALUE;
                for (ServerPlayer p : crawlers) {
                    int[] c = f.cellOf(p.blockPosition());
                    if (c != null) near = Math.min(near, Math.abs(c[0] - room.cx) + Math.abs(c[1] - room.cz));
                }
                if (near >= 2 && near <= 5 && f.level.isPositionEntityTicking(room.center())) options.add(room);
            }
        }
        if (options.isEmpty()) return;
        Floor.Room room = options.get(f.rng.nextInt(options.size()));
        EntityType<? extends Mob> type = f.rng.nextInt(3) == 0 ? EntityTypes.VINDICATOR : EntityTypes.PILLAGER;
        Mob h = type.create(f.level, EntitySpawnReason.EVENT);
        if (h == null) return;
        BlockPos c = room.center();
        h.snapTo(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, f.rng.nextFloat() * 360f, 0f);
        h.finalizeSpawn(f.level, f.level.getCurrentDifficultyAt(c), EntitySpawnReason.EVENT, null);
        h.setPersistenceRequired();
        h.setCanPickUpLoot(false);
        f.tag(h);
        h.addTag(HUNTER);
        AttributeInstance health = h.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(40 + 8 * f.number);
        AttributeInstance damage = h.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage != null) damage.setBaseValue(damage.getBaseValue() * (1.0 + 0.1 * (f.number - 1)) * 1.2);
        AttributeInstance follow = h.getAttribute(Attributes.FOLLOW_RANGE);
        if (follow != null) follow.setBaseValue(40);
        h.setHealth(h.getMaxHealth());
        String name = HUNTER_NAMES.get(f.rng.nextInt(HUNTER_NAMES.size()));
        f.baseNames.put(h.getUUID(), Component.literal("Hunter ").withStyle(ChatFormatting.DARK_RED)
                .append(Component.literal(name).withStyle(ChatFormatting.RED, ChatFormatting.BOLD)));
        h.setCustomNameVisible(true);
        f.updateHealthName(h);
        f.level.addFreshEntity(h);
        f.extras.put(h.getUUID(), room);
        f.huntersSpawned++;
        if (f.huntersSpawned == 1 || f.rng.nextInt(3) == 0) {
            Announcer.say(f.run.playersOnFloor(f.number, false), "Hunter " + name + " has picked up your trail.");
        }
    }

    /** Something from {@link Floor#extras} died: a Hunter drops its hand. */
    static void onExtraDeath(Floor f, LivingEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        if (entity.entityTags().contains(HUNTER)) {
            entity.spawnAtLocation(f.level, hand(1));
            entity.spawnAtLocation(f.level, Loot.coins(4 + f.number));
            if (source.getEntity() instanceof ServerPlayer killer) {
                Achievement.grant(killer, Achievement.TURNABOUT);
                Store.get(killer.getUUID()).huntersKilled++;
            }
            Announcer.say(f.run.playersOnFloor(f.number, false), "A Hunter is down. Their sponsors have asked for a refund.");
        }
    }

    /** Kiwi died the hard way: Big Tina is furious. */
    static void onKiwiDeath(Floor f) {
        Mob tina = f.loaded(f.bossId);
        if (tina != null) {
            tina.addEffect(new MobEffectInstance(MobEffects.STRENGTH, MobEffectInstance.INFINITE_DURATION, 0));
            tina.addEffect(new MobEffectInstance(MobEffects.SPEED, MobEffectInstance.INFINITE_DURATION, 0));
        }
        Announcer.say(f.run.playersOnFloor(f.number, false), "Kiwi is dead. Big Tina saw that. The performance has become a lot less family-friendly.");
    }

    /** Right-clicking Kiwi with the potion: the fight ends and nobody dies. */
    static boolean useOnKiwi(ServerPlayer player, Entity target, ItemStack held) {
        if (!"takeback".equals(kindOf(held)) || !target.entityTags().contains(KIWI)) return false;
        Run run = DungeonCrawl.runOf(player.getUUID());
        if (run == null) return false;
        for (Floor f : run.floors.values()) {
            if (f.closed || !target.getUUID().equals(f.kiwiId)) continue;
            if (!player.isCreative()) held.shrink(1);
            f.endPeacefully(player);
            return true;
        }
        return false;
    }

    /** Kiwi and Tina as they were: a bear and her cub, who will be no more trouble. */
    static void reunion(Floor f, Vec3 at) {
        for (int i = 0; i < 2; i++) {
            net.minecraft.world.entity.animal.panda.Panda panda = EntityTypes.PANDA.create(f.level, EntitySpawnReason.EVENT);
            if (panda == null) return;
            panda.snapTo(at.x + i * 1.5, at.y, at.z, 0f, 0f);
            panda.setNoAi(true);
            panda.setPermanentlyInvulnerable(true);
            panda.setPersistenceRequired();
            if (i == 1) panda.setBaby(true);
            panda.setCustomName(Component.literal(i == 0 ? "Kiwi" : "Tina").withStyle(ChatFormatting.LIGHT_PURPLE));
            f.tag(panda);
            f.level.addFreshEntity(panda);
            f.traders.add(panda.getUUID());
        }
        f.level.sendParticles(ParticleTypes.HEART, at.x, at.y + 1.5, at.z, 20, 1.5, 0.8, 1.5, 0.1);
    }
}
