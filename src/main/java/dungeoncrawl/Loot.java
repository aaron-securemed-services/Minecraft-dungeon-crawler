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
        PLATINUM("Platinum", 0x7ef0e6, "cyan_shulker_box");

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
            return floor >= 14 ? PLATINUM : floor >= 9 ? GOLD : floor >= 4 ? SILVER : BRONZE;
        }
    }

    /** A loot box is a vanilla item with a custom name, model and tag, so unmodded clients can see and use it. */
    public static ItemStack box(Tier tier) {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace(tier.model));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(tier.label + " Loot Box")
                .withStyle(s -> s.withItalic(false).withBold(true)).withColor(tier.color));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Right-click to open.").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)))));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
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
        held.shrink(1);
        RandomSource rng = player.getRandom();
        List<ItemStack> prizes = roll(player, tier, rng);
        player.sendSystemMessage(Component.literal("You open the ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(tier.label + " Loot Box").withColor(tier.color))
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
        Announcer.sound(player, SoundEvents.CHEST_OPEN, 1.2f);
        Announcer.sound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f);

        Store.PlayerData data = Store.get(player.getUUID());
        data.boxesOpened++;
        if (data.boxesOpened >= 10) Achievement.grant(player, Achievement.UNBOXING);
    }

    static ItemStack ench(ServerPlayer player, Item item, ResourceKey<Enchantment> key, int level) {
        ItemStack stack = new ItemStack(item);
        Holder<Enchantment> holder = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
        stack.enchant(holder, level);
        return stack;
    }

    static ItemStack potion(Holder<net.minecraft.world.item.alchemy.Potion> potion, boolean splash) {
        return PotionContents.createItemStack(splash ? Items.SPLASH_POTION : Items.POTION, potion);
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
        }
        return out;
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

    private static MerchantOffer offer(int price, ItemStack result) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, price), ItemInfo.annotate(result), 9999, 0, 0f);
    }

    /** Stock for the trader in safe rooms. Emeralds are the dungeon's coins. */
    public static MerchantOffers shopOffers(int floor) {
        MerchantOffers offers = new MerchantOffers();
        offers.add(offer(2, new ItemStack(Items.BREAD, 4)));
        offers.add(offer(4, new ItemStack(Items.COOKED_BEEF, 4)));
        offers.add(offer(4, new ItemStack(Items.ARROW, 16)));
        offers.add(offer(6, potion(Potions.HEALING, false)));
        offers.add(offer(8, new ItemStack(Items.SHIELD)));
        offers.add(offer(10, new ItemStack(Items.BOW)));
        offers.add(offer(12, new ItemStack(Items.GOLDEN_APPLE)));
        offers.add(offer(15, box(Tier.BRONZE)));
        offers.add(offer(40, box(Tier.SILVER)));
        if (floor >= 4) offers.add(offer(64, new ItemStack(Items.TOTEM_OF_UNDYING)));
        if (floor >= 5) offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 64),
                java.util.Optional.of(new ItemCost(Items.EMERALD, 36)), box(Tier.GOLD), 9999, 0, 0f));
        if (floor >= 12) offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 64),
                java.util.Optional.of(new ItemCost(Items.EMERALD, 64)), box(Tier.PLATINUM), 9999, 0, 0f));
        return offers;
    }
}
