package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import java.util.ArrayList;
import java.util.List;

/** Loot boxes, their contents, the starter kit and the safe-room shop. */
public final class Loot {
    private Loot() {}

    private static final String BOX_TAG = "dungeoncrawl_box";

    public enum Tier {
        BRONZE("Bronze", 0xcd7f32, "brown_shulker_box"),
        SILVER("Silver", 0xc8d0d8, "light_gray_shulker_box"),
        GOLD("Gold", 0xffd24a, "yellow_shulker_box"),
        PLATINUM("Platinum", 0x7ef0e6, "cyan_shulker_box"),
        LEGENDARY("Legendary", 0xff9f1c, "orange_shulker_box"),
        CELESTIAL("Celestial", 0xe8e3ff, "white_shulker_box");

        public final String label;
        public final int color;
        final String model;

        Tier(String label, int color, String model) {
            this.label = label;
            this.color = color;
            this.model = model;
        }

        public static Tier byName(String name) {
            for (Tier t : values()) if (t.name().equalsIgnoreCase(name)) return t;
            return null;
        }

        /** The box tier a treasure room on this floor pays out. */
        public static Tier forFloor(int floor) {
            return floor >= 16 ? LEGENDARY : floor >= 13 ? PLATINUM : floor >= 9 ? GOLD : floor >= 4 ? SILVER : BRONZE;
        }
    }

    /** A loot box is a vanilla item with a custom name, model and tag, so unmodded clients can see and use it. */
    public static ItemStack box(Tier tier) {
        return box(tier, "Loot");
    }

    /** A box of a kind (Loot, Fan, Boss, Sponsor...) and a tier. The kind is only in the name; the tier decides the contents. */
    public static ItemStack box(Tier tier, String kind) {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace(tier.model));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(tier.label + " " + kind + " Box")
                .withStyle(s -> s.withItalic(false).withBold(true)).withColor(tier.color));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Right-click to open.").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)))));
        stack.set(DataComponents.MAX_STACK_SIZE, 16);
        CompoundTag tag = new CompoundTag();
        tag.putString(BOX_TAG, tier.name());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static Tier tierOf(ItemStack stack) {
        if (stack.isEmpty()) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        return Tier.byName(data.copyTag().getStringOr(BOX_TAG, ""));
    }

    public static ItemStack coins(int count) {
        return new ItemStack(Items.EMERALD, Math.max(1, Math.min(64, count)));
    }

    /** Puts the stack in the player's inventory, dropping whatever does not fit at their feet. */
    public static void give(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return;
        player.getInventory().add(stack);
        if (!stack.isEmpty()) player.spawnAtLocation(player.level(), stack);
    }

    public static void open(ServerPlayer player, ItemStack held, Tier tier) {
        ItemStack opened = held.copyWithCount(1);
        held.shrink(1);
        held = opened;
        RandomSource rng = player.getRandom();
        List<ItemStack> prizes = roll(player, tier, rng);
        Component boxName = held.getHoverName().copy();
        player.sendSystemMessage(Component.literal("You open the ").withStyle(ChatFormatting.GRAY)
                .append(boxName)
                .append(Component.literal(":").withStyle(ChatFormatting.GRAY)));
        for (ItemStack prize : prizes) {
            ItemInfo.annotate(prize);
            String what = ItemInfo.summary(prize);
            player.sendSystemMessage(Component.literal("  + " + prize.getCount() + "x ").withStyle(ChatFormatting.GRAY)
                    .append(prize.getHoverName().copy().withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(what.isEmpty() ? "" : " — " + what).withStyle(ChatFormatting.GRAY)));
            give(player, prize);
        }
        player.sendSystemMessage(Component.literal("  (Hover over an item in your inventory to read what it does again.)")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        Look.sound(player, tier.ordinal() >= Tier.GOLD.ordinal() ? Look.BOX_RARE : Look.BOX, 0.8f, 1f,
                new Look.Plain(SoundEvents.CHEST_OPEN, 0.8f, 1.2f), new Look.Plain(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 0.8f));

        Store.PlayerData data = Store.get(player.getUUID());
        data.boxesOpened++;
        if (data.boxesOpened >= 10) Achievement.grant(player, Achievement.UNBOXING);
    }

    static ItemStack ench(ServerPlayer player, Item item, ResourceKey<Enchantment> key, int level) {
        return ench(player.level(), item, key, level);
    }

    static ItemStack ench(net.minecraft.world.level.Level world, Item item, ResourceKey<Enchantment> key, int level) {
        ItemStack stack = new ItemStack(item);
        Holder<Enchantment> holder = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
        stack.enchant(holder, level);
        return stack;
    }

    static ItemStack potion(Holder<net.minecraft.world.item.alchemy.Potion> potion, boolean splash) {
        return Stacking.fix(PotionContents.createItemStack(splash ? Items.SPLASH_POTION : Items.POTION, potion));
    }

    private static ItemStack pick(RandomSource rng, List<ItemStack> options) {
        return options.get(rng.nextInt(options.size())).copy();
    }

    private static List<ItemStack> roll(ServerPlayer p, Tier tier, RandomSource rng) {
        List<ItemStack> out = new ArrayList<>();
        switch (tier) {
            case BRONZE -> {
                out.add(pick(rng, List.of(
                        new ItemStack(Items.IRON_SWORD), new ItemStack(Items.STONE_AXE), new ItemStack(Items.BOW),
                        new ItemStack(Items.SHIELD), new ItemStack(Items.LEATHER_HELMET), new ItemStack(Items.LEATHER_CHESTPLATE),
                        new ItemStack(Items.LEATHER_LEGGINGS), new ItemStack(Items.LEATHER_BOOTS),
                        new ItemStack(Items.CHAINMAIL_CHESTPLATE), new ItemStack(Items.CHAINMAIL_HELMET))));
                out.add(pick(rng, List.of(
                        new ItemStack(Items.BREAD, 6), new ItemStack(Items.COOKED_CHICKEN, 4), new ItemStack(Items.ARROW, 16),
                        potion(Potions.HEALING, false), new ItemStack(Items.APPLE, 5))));
                out.add(coins(3 + rng.nextInt(4)));
            }
            case SILVER -> {
                out.add(pick(rng, List.of(
                        ench(p, Items.IRON_SWORD, Enchantments.SHARPNESS, 2), ench(p, Items.IRON_AXE, Enchantments.SHARPNESS, 1),
                        ench(p, Items.BOW, Enchantments.POWER, 1), new ItemStack(Items.CROSSBOW),
                        new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_CHESTPLATE),
                        new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_BOOTS),
                        ench(p, Items.CHAINMAIL_CHESTPLATE, Enchantments.PROTECTION, 2), new ItemStack(Items.SHIELD))));
                out.add(pick(rng, List.of(
                        new ItemStack(Items.COOKED_BEEF, 8), new ItemStack(Items.ARROW, 32), new ItemStack(Items.GOLDEN_APPLE, 1),
                        potion(Potions.STRONG_HEALING, false), potion(Potions.REGENERATION, false), potion(Potions.SWIFTNESS, false))));
                out.add(potion(Potions.HEALING, true));
                out.add(coins(8 + rng.nextInt(8)));
            }
            case GOLD -> {
                out.add(pick(rng, List.of(
                        ench(p, Items.DIAMOND_SWORD, Enchantments.SHARPNESS, 2), ench(p, Items.DIAMOND_AXE, Enchantments.SHARPNESS, 2),
                        ench(p, Items.BOW, Enchantments.POWER, 3), ench(p, Items.DIAMOND_CHESTPLATE, Enchantments.PROTECTION, 1),
                        ench(p, Items.DIAMOND_HELMET, Enchantments.PROTECTION, 2), ench(p, Items.DIAMOND_LEGGINGS, Enchantments.PROTECTION, 1),
                        ench(p, Items.DIAMOND_BOOTS, Enchantments.PROTECTION, 2), ench(p, Items.IRON_CHESTPLATE, Enchantments.PROTECTION, 3))));
                out.add(pick(rng, List.of(
                        new ItemStack(Items.GOLDEN_APPLE, 3), new ItemStack(Items.GOLDEN_CARROT, 12),
                        potion(Potions.STRENGTH, false), potion(Potions.STRONG_HEALING, true))));
                if (rng.nextInt(4) == 0) out.add(new ItemStack(Items.TOTEM_OF_UNDYING));
                else out.add(potion(Potions.STRONG_HEALING, false));
                out.add(coins(20 + rng.nextInt(12)));
            }
            case PLATINUM -> {
                out.add(pick(rng, List.of(
                        ench(p, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 4), ench(p, Items.NETHERITE_AXE, Enchantments.SHARPNESS, 4),
                        ench(p, Items.NETHERITE_CHESTPLATE, Enchantments.PROTECTION, 3), ench(p, Items.NETHERITE_HELMET, Enchantments.PROTECTION, 3),
                        ench(p, Items.NETHERITE_LEGGINGS, Enchantments.PROTECTION, 3), ench(p, Items.NETHERITE_BOOTS, Enchantments.PROTECTION, 3),
                        ench(p, Items.BOW, Enchantments.POWER, 5), new ItemStack(Items.MACE))));
                out.add(new ItemStack(Items.TOTEM_OF_UNDYING));
                out.add(pick(rng, List.of(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1), new ItemStack(Items.GOLDEN_APPLE, 6))));
                out.add(coins(40 + rng.nextInt(24)));
            }
            case LEGENDARY -> {
                out.add(pick(rng, List.of(
                        ench(p, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5), ench(p, Items.NETHERITE_SPEAR, Enchantments.SHARPNESS, 5),
                        ench(p, Items.NETHERITE_CHESTPLATE, Enchantments.PROTECTION, 4), ench(p, Items.NETHERITE_LEGGINGS, Enchantments.PROTECTION, 4),
                        ench(p, Items.MACE, Enchantments.DENSITY, 4), ench(p, Items.CROSSBOW, Enchantments.MULTISHOT, 1))));
                out.add(new ItemStack(Items.TOTEM_OF_UNDYING, 1));
                out.add(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2));
                out.add(Bombs.item(Bombs.Bomb.FUSE_STICK, 3));
                out.add(coins(64));
                out.add(coins(16 + rng.nextInt(32)));
            }
            case CELESTIAL -> {
                out.addAll(roll(p, Tier.LEGENDARY, rng));
                out.add(ench(p, Items.NETHERITE_HELMET, Enchantments.PROTECTION, 4));
                out.add(ench(p, Items.NETHERITE_BOOTS, Enchantments.PROTECTION, 4));
                out.add(new ItemStack(Items.TOTEM_OF_UNDYING, 1));
                out.add(coins(64));
            }
        }
        // Extras: bomb parts and bombs in the small boxes, spell tomes in the bigger ones.
        int t = tier.ordinal();
        // Magic weapons: now and then from gold boxes, often from the bigger ones.
        if (t >= 1 && rng.nextInt(100) < new int[]{0, 8, 15, 30, 50, 60}[t]) {
            Arsenal.Weapon[] ws = Arsenal.Weapon.values();
            out.add(Arsenal.item(ws[rng.nextInt(ws.length)]));
        }
        if (t <= 2 && rng.nextInt(3) == 0) out.add(Bombs.randomPart(rng));
        if (rng.nextInt(100) < 15 + 10 * t) {
            Bombs.Bomb[] bombs = Bombs.Bomb.values();
            out.add(Bombs.item(bombs[rng.nextInt(Math.min(bombs.length, 2 + t))], t >= 2 ? 3 : 2));
        }
        int tomeChance = new int[]{0, 15, 35, 60, 100, 100}[t];
        if (rng.nextInt(100) < tomeChance) out.add(randomTome(p, rng));
        if (tier == Tier.CELESTIAL) out.add(randomTome(p, rng));
        return out;
    }

    /** A tome for a spell the player doesn't know yet, if there is one. */
    static ItemStack randomTome(ServerPlayer p, RandomSource rng) {
        Store.PlayerData d = Store.get(p.getUUID());
        List<Persona.Spell> options = new ArrayList<>();
        for (Persona.Spell s : Persona.Spell.values()) if (s.fromTome && !d.learnedSpells.contains(s.name())) options.add(s);
        if (options.isEmpty()) for (Persona.Spell s : Persona.Spell.values()) if (s.fromTome) options.add(s);
        return Persona.tome(options.get(rng.nextInt(options.size())));
    }

    /** Basic gear for every crawler: enough to survive the first rooms, not enough to get cocky. */
    public static void giveStarterKit(ServerPlayer player) {
        give(player, ItemInfo.annotate(new ItemStack(Items.STONE_SWORD)));
        wear(player, EquipmentSlot.OFFHAND, ItemInfo.annotate(new ItemStack(Items.SHIELD)));
        wear(player, EquipmentSlot.HEAD, ItemInfo.annotate(new ItemStack(Items.LEATHER_HELMET)));
        wear(player, EquipmentSlot.CHEST, ItemInfo.annotate(new ItemStack(Items.LEATHER_CHESTPLATE)));
        wear(player, EquipmentSlot.LEGS, ItemInfo.annotate(new ItemStack(Items.LEATHER_LEGGINGS)));
        wear(player, EquipmentSlot.FEET, ItemInfo.annotate(new ItemStack(Items.LEATHER_BOOTS)));
        give(player, ItemInfo.annotate(new ItemStack(Items.BREAD, 8)));
        give(player, coins(4));
    }

    /** Puts the item straight into an empty equipment slot, or into the inventory if the slot is taken. */
    private static void wear(ServerPlayer player, EquipmentSlot slot, ItemStack stack) {
        if (player.getItemBySlot(slot).isEmpty()) player.setItemSlot(slot, stack);
        else give(player, stack);
    }

    /** A trade for emeralds. Prices over 64 use both cost slots (one slot holds at most a stack). */
    private static MerchantOffer offer(int price, ItemStack result) {
        if (price > 64) {
            return new MerchantOffer(new ItemCost(Items.EMERALD, 64), java.util.Optional.of(new ItemCost(Items.EMERALD, price - 64)),
                    ItemInfo.annotate(result), 9999, 0, 0f);
        }
        return new MerchantOffer(new ItemCost(Items.EMERALD, price), ItemInfo.annotate(result), 9999, 0, 0f);
    }

    /** What the Pawnbroker pays for gear: about a third of the Quartermaster's price. */
    public static MerchantOffers pawnOffers() {
        MerchantOffers offers = new MerchantOffers();
        Object[][] table = {
                {Items.STONE_SWORD, 1}, {Items.COPPER_SWORD, 1}, {Items.IRON_SWORD, 3}, {Items.DIAMOND_SWORD, 8}, {Items.NETHERITE_SWORD, 25},
                {Items.STONE_AXE, 1}, {Items.IRON_AXE, 3}, {Items.DIAMOND_AXE, 7}, {Items.NETHERITE_AXE, 22},
                {Items.COPPER_SPEAR, 1}, {Items.IRON_SPEAR, 3}, {Items.DIAMOND_SPEAR, 8}, {Items.NETHERITE_SPEAR, 25},
                {Items.BOW, 3}, {Items.CROSSBOW, 4}, {Items.TRIDENT, 10}, {Items.MACE, 16}, {Items.SHIELD, 2},
                {Items.LEATHER_HELMET, 1}, {Items.LEATHER_CHESTPLATE, 1}, {Items.LEATHER_LEGGINGS, 1}, {Items.LEATHER_BOOTS, 1},
                {Items.CHAINMAIL_HELMET, 2}, {Items.CHAINMAIL_CHESTPLATE, 3},
                {Items.IRON_HELMET, 2}, {Items.IRON_CHESTPLATE, 4}, {Items.IRON_LEGGINGS, 3}, {Items.IRON_BOOTS, 2},
                {Items.DIAMOND_HELMET, 7}, {Items.DIAMOND_CHESTPLATE, 11}, {Items.DIAMOND_LEGGINGS, 9}, {Items.DIAMOND_BOOTS, 7},
                {Items.NETHERITE_HELMET, 20}, {Items.NETHERITE_CHESTPLATE, 30}, {Items.NETHERITE_LEGGINGS, 26}, {Items.NETHERITE_BOOTS, 20},
                {Items.GOLDEN_APPLE, 4}, {Items.ENCHANTED_GOLDEN_APPLE, 25}, {Items.TOTEM_OF_UNDYING, 20},
        };
        for (Object[] row : table) {
            Item item = (Item) row[0];
            offers.add(new MerchantOffer(new ItemCost(item), coins((Integer) row[1]), 9999, 0, 0f));
        }
        offers.add(Wilds.pawnHand());
        return offers;
    }

    private static void armourSet(MerchantOffers offers, Item head, Item chest, Item legs, Item feet, int ph, int pc, int pl, int pf) {
        offers.add(offer(ph, new ItemStack(head)));
        offers.add(offer(pc, new ItemStack(chest)));
        offers.add(offer(pl, new ItemStack(legs)));
        offers.add(offer(pf, new ItemStack(feet)));
    }

    private static MerchantOffer offer2(int price, ItemStack result) {
        return offer(price, result);
    }

    /**
     * Stock for the Quartermaster in start and safe rooms. Emeralds are the dungeon's coins. Better gear
     * appears on deeper floors, so the shop grows with the party.
     */
    public static MerchantOffers shopOffers(int floor, net.minecraft.world.level.Level world) {
        MerchantOffers offers = new MerchantOffers();
        // Supplies
        offers.add(offer(2, new ItemStack(Items.BREAD, 4)));
        offers.add(offer(3, new ItemStack(Items.COOKED_CHICKEN, 4)));
        offers.add(offer(4, new ItemStack(Items.COOKED_BEEF, 4)));
        if (floor >= 3) offers.add(offer(6, new ItemStack(Items.GOLDEN_CARROT, 6)));
        offers.add(offer(4, new ItemStack(Items.ARROW, 16)));
        if (floor >= 3) offers.add(offer(6, new ItemStack(Items.SPECTRAL_ARROW, 16)));
        offers.add(offer(6, potion(Potions.HEALING, false)));
        if (floor >= 3) offers.add(offer(10, potion(Potions.HEALING, true)));
        if (floor >= 4) offers.add(offer(10, potion(Potions.REGENERATION, false)));
        if (floor >= 5) offers.add(offer(12, potion(Potions.STRENGTH, false)));
        if (floor >= 5) offers.add(offer(10, potion(Potions.SWIFTNESS, false)));
        offers.add(offer(12, new ItemStack(Items.GOLDEN_APPLE)));
        if (floor >= 4) offers.add(offer(64, new ItemStack(Items.TOTEM_OF_UNDYING)));

        // Armour: a full set of every tier, getting better the deeper you go
        armourSet(offers, Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS, 2, 3, 3, 2);
        armourSet(offers, Items.COPPER_HELMET, Items.COPPER_CHESTPLATE, Items.COPPER_LEGGINGS, Items.COPPER_BOOTS, 4, 7, 6, 4);
        offers.add(offer(8, new ItemStack(Items.SHIELD)));
        if (floor >= 2) {
            armourSet(offers, Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS, 5, 9, 8, 5);
        }
        if (floor >= 3) {
            armourSet(offers, Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS, 7, 12, 10, 6);
            offers.add(offer(10, new ItemStack(Items.TURTLE_HELMET)));
        }
        if (floor >= 4) offers.add(offer(14, ench(world, Items.SHIELD, Enchantments.UNBREAKING, 3)));
        if (floor >= 5) {
            armourSet(offers, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS, 20, 32, 28, 20);
        }
        if (floor >= 7) {
            offers.add(offer(32, ench(world, Items.DIAMOND_HELMET, Enchantments.PROTECTION, 2)));
            offers.add(offer(48, ench(world, Items.DIAMOND_CHESTPLATE, Enchantments.PROTECTION, 2)));
            offers.add(offer(42, ench(world, Items.DIAMOND_LEGGINGS, Enchantments.PROTECTION, 2)));
            offers.add(offer(32, ench(world, Items.DIAMOND_BOOTS, Enchantments.PROTECTION, 2)));
        }
        if (floor >= 9) {
            offers.add(offer(50, new ItemStack(Items.NETHERITE_HELMET)));
            offers.add(offer(50, new ItemStack(Items.NETHERITE_BOOTS)));
        }
        if (floor >= 12) {
            offers.add(offer2(100, new ItemStack(Items.NETHERITE_CHESTPLATE)));
            offers.add(offer2(90, new ItemStack(Items.NETHERITE_LEGGINGS)));
        }
        if (floor >= 15) {
            offers.add(offer2(120, ench(world, Items.NETHERITE_CHESTPLATE, Enchantments.PROTECTION, 3)));
        }

        // Weapons, cheapest first
        offers.add(offer(2, new ItemStack(Items.STONE_SWORD)));
        offers.add(offer(2, new ItemStack(Items.STONE_AXE)));
        offers.add(offer(4, new ItemStack(Items.COPPER_SWORD)));
        offers.add(offer(5, new ItemStack(Items.COPPER_SPEAR)));
        offers.add(offer(8, new ItemStack(Items.IRON_SWORD)));
        offers.add(offer(10, new ItemStack(Items.BOW)));
        offers.add(offer(12, new ItemStack(Items.CROSSBOW)));
        if (floor >= 3) {
            offers.add(offer(10, new ItemStack(Items.IRON_AXE)));
            offers.add(offer(10, new ItemStack(Items.IRON_SPEAR)));
            offers.add(offer(14, ench(world, Items.BOW, Enchantments.POWER, 1)));
        }
        if (floor >= 4) offers.add(offer(30, new ItemStack(Items.TRIDENT)));
        if (floor >= 5) {
            offers.add(offer(24, new ItemStack(Items.DIAMOND_SWORD)));
            offers.add(offer(22, new ItemStack(Items.DIAMOND_AXE)));
            offers.add(offer(24, new ItemStack(Items.DIAMOND_SPEAR)));
            offers.add(offer(18, ench(world, Items.BOW, Enchantments.POWER, 2)));
            offers.add(offer(20, ench(world, Items.CROSSBOW, Enchantments.MULTISHOT, 1)));
            offers.add(offer(18, ench(world, Items.CROSSBOW, Enchantments.QUICK_CHARGE, 2)));
        }
        if (floor >= 9) {
            offers.add(offer(40, ench(world, Items.DIAMOND_SWORD, Enchantments.SHARPNESS, 3)));
            offers.add(offer(48, new ItemStack(Items.MACE)));
            offers.add(offer2(80, new ItemStack(Items.NETHERITE_SWORD)));
            offers.add(offer2(80, new ItemStack(Items.NETHERITE_SPEAR)));
            offers.add(offer(44, ench(world, Items.TRIDENT, Enchantments.LOYALTY, 3)));
        }
        offers.addAll(Bombs.shopOffers(floor));
        for (MerchantOffer o : Wilds.shopOffers(floor)) offers.add(o);
        // For your personal space in safe rooms
        offers.add(offer(15, Locker.deed(1)));
        offers.add(offer(40, Locker.deed(2)));
        offers.add(offer(90, Locker.deed(3)));
        offers.add(offer(20, Locker.bedroll()));
        offers.add(offer(25, Alchemy.kit()));
        for (Workshop.Table t : Workshop.Table.values()) offers.add(offer(t.price, Workshop.item(t)));
        // Spell tomes for the two general-purpose spells; the rest only come from loot boxes.
        offers.add(offer(20, Persona.tome(Persona.Spell.MAGIC_MISSILE)));
        offers.add(offer(35, Persona.tome(Persona.Spell.ARCANE_SHIELD)));
        offers.add(offer(45, Persona.tome(Persona.Spell.BULWARK_DOME)));
        if (floor >= 2) offers.add(offer(40, Arsenal.item(Arsenal.Weapon.QUIVER)));
        if (floor >= 3) offers.add(offer(60, Arsenal.item(Arsenal.Weapon.HEXBORE)));
        if (floor >= 4) offers.add(offer(55, Arsenal.item(Arsenal.Weapon.RIPSAW)));
        if (floor >= 2) offers.add(offer(8, Alchemy.manaDraught()));
        // Loot boxes
        offers.add(offer(15, box(Tier.BRONZE)));
        offers.add(offer(40, box(Tier.SILVER)));
        if (floor >= 5) offers.add(offer2(100, box(Tier.GOLD)));
        if (floor >= 12) offers.add(offer2(128, box(Tier.PLATINUM)));
        return offers;
    }
}
