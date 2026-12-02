package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Potion brewing from monster parts. Buy an Alchemy Table from the Quartermaster, then use the brewing
 * stand in any start or safe room: it lists the recipes, and clicking one brews it from your inventory.
 */
public final class Alchemy {
    private Alchemy() {}

    private static final String KIT_TAG = "dungeoncrawl_alchemy";
    static final int KIT_PRICE = 25;
    private static final String MANA_TAG = "dungeoncrawl_mana";

    public record Recipe(String id, String title, Map<Item, Integer> parts, Supplier<ItemStack> result, String effect) {}

    private static Map<Item, Integer> parts(Object... pairs) {
        Map<Item, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) m.put((Item) pairs[i], (Integer) pairs[i + 1]);
        return m;
    }

    private static Supplier<ItemStack> potion(Holder<Potion> p, boolean splash) {
        return () -> ItemInfo.annotate(PotionContents.createItemStack(splash ? Items.SPLASH_POTION : Items.POTION, p));
    }

    public static final List<Recipe> RECIPES = List.of(
            new Recipe("healing", "Healing Potion", parts(Items.ROTTEN_FLESH, 3, Items.GLASS_BOTTLE, 1), potion(Potions.HEALING, false), "Heals 2 hearts instantly"),
            new Recipe("splash_healing", "Splash Healing", parts(Items.ROTTEN_FLESH, 3, Items.GUNPOWDER, 1, Items.GLASS_BOTTLE, 1), potion(Potions.HEALING, true), "Thrown: heals everyone in the splash"),
            new Recipe("strong_healing", "Strong Healing", parts(Items.ROTTEN_FLESH, 4, Items.BONE, 2, Items.GLASS_BOTTLE, 1), potion(Potions.STRONG_HEALING, false), "Heals 4 hearts instantly"),
            new Recipe("regeneration", "Regeneration", parts(Items.SPIDER_EYE, 2, Items.BONE, 1, Items.GLASS_BOTTLE, 1), potion(Potions.REGENERATION, false), "Heals slowly for 45 seconds"),
            new Recipe("swiftness", "Swiftness", parts(Items.STRING, 3, Items.GLASS_BOTTLE, 1), potion(Potions.SWIFTNESS, false), "Faster movement for 3 minutes"),
            new Recipe("strength", "Strength", parts(Items.BONE, 4, Items.GLASS_BOTTLE, 1), potion(Potions.STRENGTH, false), "More melee damage for 3 minutes"),
            new Recipe("night_vision", "Night Vision", parts(Items.SPIDER_EYE, 1, Items.COAL, 1, Items.GLASS_BOTTLE, 1), potion(Potions.NIGHT_VISION, false), "See in the dark for 3 minutes"),
            new Recipe("fire_resistance", "Fire Resistance", parts(Items.BLAZE_POWDER, 1, Items.COAL, 1, Items.GLASS_BOTTLE, 1), potion(Potions.FIRE_RESISTANCE, false), "Immune to fire for 3 minutes"),
            new Recipe("mana", "Mana Draught", parts(Items.STRING, 2, Items.SPIDER_EYE, 1, Items.GLASS_BOTTLE, 1), Alchemy::manaDraught, "Refills 15 mana when you drink it"));

    public static Recipe recipe(String id) {
        for (Recipe r : RECIPES) if (r.id.equals(id)) return r;
        return null;
    }

    // ---------------------------------------------------------------- items

    public static ItemStack kit() {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("brewing_stand"));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Alchemy Table").withStyle(s -> s.withItalic(false).withBold(true).withColor(ChatFormatting.LIGHT_PURPLE)));
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap("Sets itself up as soon as you buy it. Then use the brewing stand in any start or safe room to brew potions from monster parts."))
            lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(KIT_TAG, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static ItemStack manaDraught() {
        ItemStack stack = new ItemStack(Items.HONEY_BOTTLE);
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("experience_bottle"));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Mana Draught").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.AQUA)));
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap("Right-click to drink: refills 15 mana straight away."))
            lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(MANA_TAG, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    private static boolean has(ItemStack stack, String key) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains(key);
    }

    public static boolean isKit(ItemStack stack) {
        return stack.is(Items.PAPER) && has(stack, KIT_TAG);
    }

    public static boolean isManaDraught(ItemStack stack) {
        return stack.is(Items.HONEY_BOTTLE) && has(stack, MANA_TAG);
    }

    public static void useKit(ServerPlayer player, ItemStack held) {
        Store.PlayerData d = Store.get(player.getUUID());
        if (d.alchemy) {
            player.sendSystemMessage(Component.literal("You already have an Alchemy Table.").withStyle(ChatFormatting.GRAY));
            return;
        }
        held.shrink(1);
        d.alchemy = true;
        Announcer.say(player, "Alchemy Table set up. Use the brewing stand in any start or safe room to brew. Please label your poisons.");
    }

    public static void drinkMana(ServerPlayer player, ItemStack held, Run.Member m) {
        if (m == null) {
            player.sendSystemMessage(Component.literal("Mana only matters inside the dungeon.").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        double max = Stats.maxMana(Store.get(player.getUUID()));
        m.mana = Math.min(max, m.mana + 15);
        if (!player.isCreative()) held.shrink(1);
        Announcer.sound(player, SoundEvents.HONEY_DRINK.value(), 1.2f);
        player.sendSystemMessage(Component.literal("Mana " + (int) m.mana + "/" + (int) max).withStyle(ChatFormatting.AQUA), true);
    }

    // ---------------------------------------------------------------- brewing

    private static int count(ServerPlayer player, Item item) {
        int n = 0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item) && !s.has(DataComponents.CUSTOM_DATA)) n += s.getCount();
        }
        return n;
    }

    private static void take(ServerPlayer player, Item item, int amount) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && amount > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(item) || s.has(DataComponents.CUSTOM_DATA)) continue;
            int used = Math.min(amount, s.getCount());
            s.shrink(used);
            amount -= used;
        }
    }

    public static boolean canBrew(ServerPlayer player, Recipe r) {
        for (Map.Entry<Item, Integer> e : r.parts.entrySet()) if (count(player, e.getKey()) < e.getValue()) return false;
        return true;
    }

    private static String partsText(Recipe r) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<Item, Integer> e : r.parts.entrySet()) {
            out.add(e.getValue() + " " + new ItemStack(e.getKey()).getHoverName().getString());
        }
        return String.join(", ", out);
    }

    /** Short ingredient names for the one-line menu. */
    private static String shortParts(Recipe r) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<Item, Integer> e : r.parts.entrySet()) {
            String name = new ItemStack(e.getKey()).getHoverName().getString().toLowerCase()
                    .replace("rotten flesh", "flesh").replace("glass bottle", "bottle").replace("spider eye", "eye").replace("blaze powder", "blaze");
            out.add(e.getValue() + " " + name);
        }
        return String.join(", ", out);
    }

    /** The recipe list in chat: green ones you can brew now, grey ones you're missing parts for. */
    public static void showMenu(ServerPlayer player) {
        player.sendSystemMessage(Component.literal("═══ Alchemy Table ═══").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.literal("Click to brew. Hover for what it does.").withStyle(ChatFormatting.GRAY));
        for (Recipe r : RECIPES) {
            boolean ok = canBrew(player, r);
            MutableComponent line = Component.literal(ok ? "[Brew] " : "[    ] ").withStyle(st -> st.withColor(ok ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY).withBold(true)
                    .withClickEvent(new ClickEvent.RunCommand("/crawl brew " + r.id))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal(r.effect + "\nNeeds: " + partsText(r) + (ok ? "\nClick to brew." : "\nYou're missing some parts.")))));
            line.append(Component.literal(r.title).withStyle(st -> st.withBold(false).withColor(ok ? ChatFormatting.WHITE : ChatFormatting.GRAY)));
            line.append(Component.literal(": " + shortParts(r)).withStyle(st -> st.withBold(false).withColor(ChatFormatting.DARK_GRAY)));
            player.sendSystemMessage(line);
        }
    }

    /** Returns null on success, or why it couldn't brew. */
    public static String brew(ServerPlayer player, Recipe r) {
        if (!canBrew(player, r)) return "You need " + partsText(r) + ".";
        for (Map.Entry<Item, Integer> e : r.parts.entrySet()) take(player, e.getKey(), e.getValue());
        ItemStack result = r.result.get();
        Loot.give(player, result);
        Store.PlayerData d = Store.get(player.getUUID());
        d.potionsBrewed++;
        player.sendSystemMessage(Component.literal("You brewed: ").withStyle(ChatFormatting.LIGHT_PURPLE).append(Component.literal(r.title).withStyle(ChatFormatting.WHITE)));
        Announcer.sound(player, SoundEvents.BREWING_STAND_BREW, 1.0f);
        Achievement.grant(player, Achievement.ALCHEMIST);
        return null;
    }
}
