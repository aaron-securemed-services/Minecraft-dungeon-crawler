package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * Safe-room tables, like the crafting tables crawlers buy for their personal space in the books.
 * Buy one from the Quartermaster and it installs itself. Each table has a level (1 to 5) that goes up
 * by one every time you clear a floor, unlocking more recipes and making what it makes better.
 *
 * <ul>
 *   <li>Sapper's Table (fletching table): packs bombs from parts, more per batch at higher levels,
 *       and makes every bomb you throw hit harder.</li>
 *   <li>Armorer's Table (smithing table): repairs the item in your hand and reinforces it with an
 *       enchantment level.</li>
 *   <li>Kitchen (smoker): cooks monster drops into meals that give buffs.</li>
 * </ul>
 * The Alchemy Table (brewing stand) is in {@link Alchemy}.
 */
public final class Workshop {
    private Workshop() {}

    public static final int MAX_LEVEL = 5;
    private static final String TABLE_TAG = "dungeoncrawl_table";

    public enum Table {
        SAPPER("Sapper's Table", 30, "fletching_table", ChatFormatting.GOLD,
                "Packs bombs from monster parts, and makes every bomb you throw hit harder. Use the fletching table in a start or safe room."),
        ARMORER("Armorer's Table", 35, "smithing_table", ChatFormatting.AQUA,
                "Repairs the item in your hand and reinforces it with stronger enchantments. Use the smithing table in a start or safe room."),
        KITCHEN("Kitchen", 20, "smoker", ChatFormatting.YELLOW,
                "Cooks monster drops into meals that give you buffs. Use the smoker in a start or safe room.");

        public final String title;
        public final int price;
        final String model;
        final ChatFormatting color;
        public final String description;

        Table(String title, int price, String model, ChatFormatting color, String description) {
            this.title = title;
            this.price = price;
            this.model = model;
            this.color = color;
            this.description = description;
        }

        public String id() {
            return name().toLowerCase();
        }

        public Block block() {
            return switch (this) {
                case SAPPER -> Blocks.FLETCHING_TABLE;
                case ARMORER -> Blocks.SMITHING_TABLE;
                case KITCHEN -> Blocks.SMOKER;
            };
        }

        public static Table byId(String id) {
            for (Table t : values()) if (t.id().equalsIgnoreCase(id)) return t;
            return null;
        }

        public static Table byBlock(net.minecraft.world.level.block.state.BlockState state) {
            for (Table t : values()) if (state.is(t.block())) return t;
            return null;
        }
    }

    /** Level of a table you own, or 0. */
    public static int level(Store.PlayerData d, Table t) {
        return Math.min(MAX_LEVEL, d.tables.getOrDefault(t.id(), 0));
    }

    /** Clearing a floor levels up every table you own (the books level them when a floor collapses). */
    public static void onFloorCleared(ServerPlayer player) {
        Store.PlayerData d = Store.get(player.getUUID());
        for (Table t : Table.values()) {
            int lv = level(d, t);
            if (lv <= 0 || lv >= MAX_LEVEL) continue;
            d.tables.put(t.id(), lv + 1);
            Announcer.info(player, "Your " + t.title + " is now level " + (lv + 1) + ".");
        }
    }

    /** How much harder your bombs hit thanks to the Sapper's Table. */
    public static double bombMultiplier(Store.PlayerData d) {
        return 1 + 0.08 * level(d, Table.SAPPER);
    }

    // ---------------------------------------------------------------- the item you buy

    public static ItemStack item(Table t) {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace(t.model));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(t.title).withStyle(s -> s.withItalic(false).withBold(true).withColor(t.color)));
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap("Sets itself up as soon as you buy it. " + t.description + " Levels up each floor you clear."))
            lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        CompoundTag tag = new CompoundTag();
        tag.putString(TABLE_TAG, t.id());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    /** The table this bought item installs, or null. */
    public static Table tableOf(ItemStack stack) {
        if (!stack.is(Items.PAPER)) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        String id = data.copyTag().getStringOr(TABLE_TAG, "");
        return id.isEmpty() ? null : Table.byId(id);
    }

    /** Installs a bought table. Returns the emeralds to refund (if you already own it), else 0. */
    public static int install(ServerPlayer player, Table t) {
        Store.PlayerData d = Store.get(player.getUUID());
        if (level(d, t) > 0) return t.price;
        d.tables.put(t.id(), 1);
        Announcer.say(player, t.title + " set up in your personal space. " + t.description);
        Announcer.sound(player, SoundEvents.ANVIL_PLACE, 1.2f);
        return 0;
    }

    // ---------------------------------------------------------------- recipes

    public record Recipe(String id, Table table, int minLevel, String title, Map<Item, Integer> parts, IntFunction<ItemStack> result, String effect) {}

    private static Map<Item, Integer> parts(Object... pairs) {
        Map<Item, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) m.put((Item) pairs[i], (Integer) pairs[i + 1]);
        return m;
    }

    /** Bombs per batch: 2 at level 1, one more every two levels. */
    private static int batch(int level) {
        return 2 + (level - 1) / 2;
    }

    private static int seconds(int base, int level) {
        return (int) (base * (1 + 0.25 * (level - 1)));
    }

    private static ItemStack meal(Item look, String name, int nutrition, String text, MobEffectInstance... effects) {
        ItemStack stack = new ItemStack(Items.BREAD);
        stack.set(DataComponents.ITEM_MODEL, net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(look));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.YELLOW)));
        stack.set(DataComponents.FOOD, new FoodProperties(nutrition, nutrition * 0.8f, true));
        var consumable = Consumables.defaultFood();
        if (effects.length > 0) consumable.onConsume(new ApplyStatusEffectsConsumeEffect(List.of(effects)));
        stack.set(DataComponents.CONSUMABLE, consumable.build());
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap(text)) lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        CompoundTag tag = new CompoundTag();
        tag.putString("dungeoncrawl_meal", name);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static MobEffectInstance fx(Holder<net.minecraft.world.effect.MobEffect> e, int seconds, int amp) {
        return new MobEffectInstance(e, seconds * 20, amp);
    }

    public static final List<Recipe> RECIPES = List.of(
            // Sapper's Table
            new Recipe("lobber", Table.SAPPER, 1, "Lobber Bombs", parts(Items.GUNPOWDER, 2, Items.IRON_NUGGET, 2),
                    lv -> Bombs.item(Bombs.Bomb.LOBBER, batch(lv)), "A batch of Lobber Bombs"),
            new Recipe("smoke", Table.SAPPER, 1, "Smoke Curtains", parts(Items.COAL, 1, Items.PAPER, 1, Items.STRING, 1),
                    lv -> Bombs.item(Bombs.Bomb.SMOKE, batch(lv)), "A batch of Smoke Curtains"),
            new Recipe("fire_jug", Table.SAPPER, 2, "Fire Jugs", parts(Items.GLASS_BOTTLE, 1, Items.COAL, 1, Items.GUNPOWDER, 1),
                    lv -> Bombs.item(Bombs.Bomb.FIRE_JUG, batch(lv)), "A batch of Fire Jugs"),
            new Recipe("sticky", Table.SAPPER, 3, "Sticky Lobbers", parts(Items.SLIME_BALL, 1, Items.GUNPOWDER, 2),
                    lv -> Bombs.item(Bombs.Bomb.STICKY, batch(lv)), "A batch of Sticky Lobbers"),
            new Recipe("fuse_stick", Table.SAPPER, 4, "Fuse Sticks", parts(Items.GUNPOWDER, 3, Items.STRING, 1, Items.PAPER, 1),
                    lv -> Bombs.item(Bombs.Bomb.FUSE_STICK, batch(lv) - 1), "A batch of Fuse Sticks"),
            // Kitchen
            new Recipe("jerky", Table.KITCHEN, 1, "Goblin Jerky", parts(Items.ROTTEN_FLESH, 3),
                    lv -> meal(Items.COOKED_BEEF, "Goblin Jerky", 6, "Filling, and it won't make you sick. Probably.",
                            fx(MobEffects.SATURATION, 1, 0)), "Good food from rotten flesh, no sickness"),
            new Recipe("broth", Table.KITCHEN, 1, "Bone Broth", parts(Items.BONE, 3),
                    lv -> meal(Items.BEETROOT_SOUP, "Bone Broth", 4, "Slowly heals you and adds a heart of shield.",
                            fx(MobEffects.REGENERATION, seconds(20, lv), 0), fx(MobEffects.ABSORPTION, seconds(60, lv), 0)), "Regeneration and an extra heart"),
            new Recipe("breakfast", Table.KITCHEN, 2, "Crawler's Breakfast", parts(Items.ROTTEN_FLESH, 2, Items.SPIDER_EYE, 1, Items.BREAD, 1),
                    lv -> meal(Items.RABBIT_STEW, "Crawler's Breakfast", 8, "The most important meal of the floor. Stronger and faster for a while.",
                            fx(MobEffects.STRENGTH, seconds(60, lv), 0), fx(MobEffects.SPEED, seconds(60, lv), 0)), "Strength and Speed"),
            new Recipe("skewer", Table.KITCHEN, 3, "Spicy Spider Skewer", parts(Items.SPIDER_EYE, 2, Items.STRING, 1, Items.COAL, 1),
                    lv -> meal(Items.COOKIE, "Spicy Spider Skewer", 5, "Hot enough that fire stops bothering you. Swing faster, see in the dark.",
                            fx(MobEffects.FIRE_RESISTANCE, seconds(90, lv), 0), fx(MobEffects.HASTE, seconds(90, lv), 0),
                            fx(MobEffects.NIGHT_VISION, seconds(90, lv), 0)), "Fire Resistance, Haste and Night Vision"),
            new Recipe("feast", Table.KITCHEN, 4, "Safe Room Feast", parts(Items.ROTTEN_FLESH, 4, Items.BONE, 2, Items.SPIDER_EYE, 1),
                    lv -> meal(Items.PUMPKIN_PIE, "Safe Room Feast", 10, "A proper meal. You take less damage for a good while.",
                            fx(MobEffects.RESISTANCE, seconds(120, lv), 0), fx(MobEffects.REGENERATION, seconds(30, lv), 0),
                            fx(MobEffects.ABSORPTION, seconds(120, lv), 1)), "Resistance, Regeneration and two extra hearts"));

    public static Recipe recipe(String id) {
        for (Recipe r : RECIPES) if (r.id.equals(id)) return r;
        return null;
    }

    static int count(ServerPlayer player, Item item) {
        int n = 0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item) && !s.has(DataComponents.CUSTOM_DATA)) n += s.getCount();
        }
        return n;
    }

    static void take(ServerPlayer player, Item item, int amount) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && amount > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(item) || s.has(DataComponents.CUSTOM_DATA)) continue;
            int used = Math.min(amount, s.getCount());
            s.shrink(used);
            amount -= used;
        }
    }

    private static boolean has(ServerPlayer player, Map<Item, Integer> parts) {
        for (Map.Entry<Item, Integer> e : parts.entrySet()) if (count(player, e.getKey()) < e.getValue()) return false;
        return true;
    }

    private static String partsText(Map<Item, Integer> parts) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<Item, Integer> e : parts.entrySet()) out.add(e.getValue() + " " + new ItemStack(e.getKey()).getHoverName().getString().toLowerCase());
        return String.join(", ", out);
    }

    /** Returns null on success, or why it couldn't be made. */
    public static String make(ServerPlayer player, Recipe r) {
        Store.PlayerData d = Store.get(player.getUUID());
        int lv = level(d, r.table);
        if (lv <= 0) return "You need a " + r.table.title + ". The Quartermaster sells one for " + r.table.price + " emeralds.";
        if (lv < r.minLevel) return r.title + " needs a level " + r.minLevel + " " + r.table.title + ". Yours is level " + lv + ". Clear more floors.";
        if (!has(player, r.parts)) return "You need " + partsText(r.parts) + ".";
        for (Map.Entry<Item, Integer> e : r.parts.entrySet()) take(player, e.getKey(), e.getValue());
        ItemStack result = r.result.apply(lv);
        Loot.give(player, result);
        d.tableUses++;
        player.sendSystemMessage(Component.literal("You made: ").withStyle(r.table.color)
                .append(Component.literal(result.getCount() + "x " + r.title).withStyle(ChatFormatting.WHITE)));
        Announcer.sound(player, r.table == Table.KITCHEN ? SoundEvents.SMOKER_SMOKE : SoundEvents.VILLAGER_WORK_FLETCHER, 1.0f);
        if (r.table == Table.SAPPER) Bombs.train(player, 2);
        return null;
    }

    // ---------------------------------------------------------------- Armorer's Table

    /** The enchantment the Armorer's Table adds to this kind of item, or null. */
    static ResourceKey<Enchantment> reinforcement(ItemStack stack) {
        if (stack.is(ItemTags.ARMOR_ENCHANTABLE)) return Enchantments.PROTECTION;
        if (stack.is(ItemTags.SHARP_WEAPON_ENCHANTABLE)) return Enchantments.SHARPNESS;
        if (stack.is(ItemTags.BOW_ENCHANTABLE)) return Enchantments.POWER;
        if (stack.is(ItemTags.CROSSBOW_ENCHANTABLE)) return Enchantments.QUICK_CHARGE;
        if (stack.is(ItemTags.TRIDENT_ENCHANTABLE)) return Enchantments.IMPALING;
        if (stack.is(ItemTags.MACE_ENCHANTABLE)) return Enchantments.DENSITY;
        if (stack.is(ItemTags.DURABILITY_ENCHANTABLE)) return Enchantments.UNBREAKING;
        return null;
    }

    private static String enchantName(ResourceKey<Enchantment> key) {
        String p = key.identifier().getPath().replace('_', ' ');
        return Character.toUpperCase(p.charAt(0)) + p.substring(1);
    }

    public static int repairCost(int level) {
        return Math.max(0, 4 - level);
    }

    public static int reinforceEmeralds(int newLevel) {
        return 6 * newLevel;
    }

    public static int reinforceNuggets(int newLevel) {
        return 3 * newLevel;
    }

    /** Returns null on success, or why not. */
    public static String repair(ServerPlayer player) {
        return repair(player, player.getMainHandItem());
    }

    public static String repair(ServerPlayer player, ItemStack held) {
        Store.PlayerData d = Store.get(player.getUUID());
        int lv = level(d, Table.ARMORER);
        if (lv <= 0) return "You need an Armorer's Table. The Quartermaster sells one for " + Table.ARMORER.price + " emeralds.";
        if (held.isEmpty() || !held.isDamageableItem()) return "That can't be repaired.";
        if (held.getDamageValue() == 0) return "That's already in perfect shape.";
        int cost = repairCost(lv);
        if (count(player, Items.EMERALD) < cost) return "Repairs cost " + cost + " emeralds at a level " + lv + " table.";
        take(player, Items.EMERALD, cost);
        held.setDamageValue(0);
        d.tableUses++;
        Announcer.sound(player, SoundEvents.ANVIL_USE, 1.2f);
        player.sendSystemMessage(Component.literal("Repaired: ").withStyle(ChatFormatting.AQUA).append(held.getHoverName().copy().withStyle(ChatFormatting.WHITE))
                .append(Component.literal(cost == 0 ? " (free)" : " for " + cost + " emeralds").withStyle(ChatFormatting.GRAY)));
        return null;
    }

    /** Returns null on success, or why not. */
    public static String reinforce(ServerPlayer player) {
        return reinforce(player, player.getMainHandItem());
    }

    public static String reinforce(ServerPlayer player, ItemStack held) {
        Store.PlayerData d = Store.get(player.getUUID());
        int lv = level(d, Table.ARMORER);
        if (lv <= 0) return "You need an Armorer's Table. The Quartermaster sells one for " + Table.ARMORER.price + " emeralds.";
        ResourceKey<Enchantment> key = held.isEmpty() ? null : reinforcement(held);
        if (key == null) return "Only armour, weapons and shields can be reinforced.";
        Holder<Enchantment> holder = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
        int now = EnchantmentHelper.getItemEnchantmentLevel(holder, held);
        int next = now + 1;
        if (next > lv) return "A level " + lv + " table can reinforce up to " + enchantName(key) + " " + lv + ". This already has " + now + ". Clear more floors.";
        int emeralds = reinforceEmeralds(next), nuggets = reinforceNuggets(next);
        if (count(player, Items.EMERALD) < emeralds || count(player, Items.IRON_NUGGET) < nuggets)
            return enchantName(key) + " " + next + " costs " + emeralds + " emeralds and " + nuggets + " iron nuggets.";
        take(player, Items.EMERALD, emeralds);
        take(player, Items.IRON_NUGGET, nuggets);
        held.enchant(holder, next);
        d.tableUses++;
        Announcer.sound(player, SoundEvents.SMITHING_TABLE_USE, 1.0f);
        player.sendSystemMessage(Component.literal("Reinforced: ").withStyle(ChatFormatting.AQUA).append(held.getHoverName().copy().withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" now has " + enchantName(key) + " " + next).withStyle(ChatFormatting.GRAY)));
        return null;
    }

    // ---------------------------------------------------------------- windows

    private static String recipeText(Recipe r) {
        return r.effect;
    }

    /** Opens the table's window: one icon per recipe (or, for the Armorer, one per piece of your gear). */
    public static void showMenu(ServerPlayer player, Table t) {
        Store.PlayerData d = Store.get(player.getUUID());
        if (level(d, t) <= 0) {
            Announcer.info(player, "This " + t.block().getName().getString().toLowerCase() + " needs a " + t.title + ". The Quartermaster sells one for " + t.price + " emeralds.");
            return;
        }
        if (t == Table.ARMORER) {
            TableMenu.open(player, "Armorer's Table (level " + level(d, t) + "): pick your gear", () -> armorerButtons(player));
            return;
        }
        String verb = t == Table.KITCHEN ? "cook" : "make";
        TableMenu.open(player, t.title + " (level " + level(d, t) + "): click to " + verb, () -> {
            int lv = level(Store.get(player.getUUID()), t);
            List<TableMenu.Button> buttons = new ArrayList<>();
            for (Recipe r : RECIPES) {
                if (r.table != t) continue;
                String locked = lv < r.minLevel ? "Unlocks at table level " + r.minLevel + " (yours is " + lv + "). Tables level up each floor you clear." : null;
                ItemStack icon = TableMenu.icon(player, r.result.apply(Math.max(lv, r.minLevel)), r.title, t.color, recipeText(r), r.parts, locked, verb);
                buttons.add(new TableMenu.Button(icon, p -> make(p, r)));
            }
            while (buttons.size() < 8) buttons.add(TableMenu.Button.info(ItemStack.EMPTY));
            String info = t == Table.SAPPER
                    ? "Level " + lv + "/" + MAX_LEVEL + ". Batches get bigger as the table levels up, and every bomb you throw hits " + Math.round((bombMultiplier(Store.get(player.getUUID())) - 1) * 100) + "% harder."
                    : "Level " + lv + "/" + MAX_LEVEL + ". Meals can be eaten even when you're full; buffs last longer as the table levels up.";
            buttons.add(TableMenu.Button.info(TableMenu.note(Items.BOOK, t.title, info, "Glowing icons are ready: click to " + verb + ".")));
            return buttons;
        });
    }

    private static List<TableMenu.Button> armorerButtons(ServerPlayer player) {
        int lv = level(Store.get(player.getUUID()), Table.ARMORER);
        List<TableMenu.Button> buttons = new ArrayList<>();
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && buttons.size() < 44; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty() || stack.has(DataComponents.CUSTOM_DATA)) continue;
            ResourceKey<Enchantment> key = reinforcement(stack);
            if (key == null && !stack.isDamageableItem()) continue;
            ItemStack icon = stack.copy();
            List<Component> lore = new ArrayList<>();
            if (stack.isDamageableItem()) {
                int max = stack.getMaxDamage(), left = max - stack.getDamageValue();
                boolean damaged = stack.getDamageValue() > 0;
                int cost = repairCost(lv);
                lore.add(TableMenu.plain("Durability " + left + "/" + max, damaged ? ChatFormatting.YELLOW : ChatFormatting.GREEN));
                lore.add(TableMenu.plain(damaged ? "Right-click: repair (" + (cost == 0 ? "free" : cost + " emeralds") + ")" : "Right-click: repair (not needed)",
                        damaged ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
            }
            if (key != null) {
                Holder<Enchantment> holder = player.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
                int next = EnchantmentHelper.getItemEnchantmentLevel(holder, stack) + 1;
                if (next > lv) {
                    lore.add(TableMenu.plain("Left-click: reinforce (" + enchantName(key) + " is maxed for a level " + lv + " table)", ChatFormatting.DARK_GRAY));
                } else {
                    boolean afford = count(player, Items.EMERALD) >= reinforceEmeralds(next) && count(player, Items.IRON_NUGGET) >= reinforceNuggets(next);
                    lore.add(TableMenu.plain("Left-click: reinforce to " + enchantName(key) + " " + next, afford ? ChatFormatting.GREEN : ChatFormatting.RED));
                    lore.add(TableMenu.plain("   costs " + reinforceEmeralds(next) + " emeralds (you have " + count(player, Items.EMERALD) + "), "
                            + reinforceNuggets(next) + " iron nuggets (you have " + count(player, Items.IRON_NUGGET) + ")", afford ? ChatFormatting.GRAY : ChatFormatting.RED));
                }
            }
            icon.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(lore));
            final int slot = i;
            buttons.add(new TableMenu.Button(icon, (p, mouse) -> {
                ItemStack target = p.getInventory().getItem(slot);
                return mouse == 1 ? repair(p, target) : reinforce(p, target);
            }));
        }
        if (buttons.isEmpty()) buttons.add(TableMenu.Button.info(TableMenu.note(Items.BARRIER, "Nothing to work on",
                "Carry or wear armour, weapons or a shield and they'll show up here.")));
        while (buttons.size() % 9 != 8) buttons.add(TableMenu.Button.info(ItemStack.EMPTY));
        buttons.add(TableMenu.Button.info(TableMenu.note(Items.BOOK, "Armorer's Table (level " + lv + "/" + MAX_LEVEL + ")",
                "Your armour and weapons are listed here.",
                "Left-click one to reinforce it: Protection on armour, Sharpness on blades, Power on bows. Up to the table's level.",
                "Right-click one to repair it.")));
        return buttons;
    }
}
