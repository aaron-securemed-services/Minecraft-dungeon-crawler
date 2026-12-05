package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.ArrayList;
import java.util.List;

/** Plain-language explanations of the gear the dungeon hands out, shown in tooltips and chat. */
public final class ItemInfo {
    private ItemInfo() {}

    /** What the item is for, in one or two short sentences. Empty if there is nothing useful to say. */
    public static List<String> describe(ItemStack stack) {
        List<String> lines = new ArrayList<>();
        if (stack.isEmpty()) return lines;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);

        if (potion != null) {
            boolean splash = stack.is(Items.SPLASH_POTION);
            String use = splash ? "Right-click to throw it; it affects everyone in the splash, you included." : "Hold right-click to drink it.";
            if (potion.is(Potions.HEALING)) lines.add("Heals 2 hearts instantly. " + use);
            else if (potion.is(Potions.STRONG_HEALING)) lines.add("Heals 4 hearts instantly. " + use);
            else if (potion.is(Potions.REGENERATION)) lines.add("Heals you slowly for 45 seconds. " + use);
            else if (potion.is(Potions.SWIFTNESS)) lines.add("You move faster for 3 minutes. " + use);
            else if (potion.is(Potions.STRENGTH)) lines.add("Your melee hits do more damage for 3 minutes. " + use);
            else if (potion.is(Potions.HARMING)) lines.add("Hurts whatever it hits. Throw it at monsters, not at your friends.");
            else lines.add(use);
        } else if (id.endsWith("_sword")) {
            lines.add("Sword: a quick melee weapon. Left-click to attack; wait for the swing to recharge for full damage.");
        } else if (id.endsWith("_axe")) {
            lines.add("Axe: slower than a sword but hits harder.");
        } else if (id.endsWith("_spear")) {
            lines.add("Spear: long reach. Left-click to jab; hold right-click and run into a monster for a charged hit.");
        } else if (id.equals("trident")) {
            lines.add("Trident: a strong melee weapon you can also throw (hold right-click, then let go). Walk over it to pick it back up.");
        } else if (id.equals("bow")) {
            lines.add("Bow: hold right-click to draw, let go to fire. Needs arrows in your inventory.");
        } else if (id.equals("crossbow")) {
            lines.add("Crossbow: hold right-click to load, then right-click to fire. Hits hard, reloads slowly. Needs arrows.");
        } else if (id.equals("mace")) {
            lines.add("Mace: a heavy club. It hits much harder if you fall before you strike.");
        } else if (id.equals("shield")) {
            lines.add("Shield: keep it in your off-hand (press F) and hold right-click to block attacks from the front.");
        } else if (id.endsWith("_helmet") || id.endsWith("_chestplate") || id.endsWith("_leggings") || id.endsWith("_boots")) {
            String tier = id.startsWith("leather") ? "light" : id.startsWith("copper") ? "light" : id.startsWith("turtle") ? "medium, lets you breathe underwater a little longer" : id.startsWith("chainmail") ? "light-medium"
                    : id.startsWith("iron") ? "medium" : id.startsWith("diamond") ? "heavy" : id.startsWith("netherite") ? "the best" : "basic";
            lines.add("Armour (" + tier + " protection): you take less damage while you wear it. Shift-click it in your inventory (E) to put it on.");
        } else if (id.equals("arrow") || id.equals("spectral_arrow")) {
            lines.add("Ammunition for bows and crossbows.");
        } else if (id.equals("enchanted_golden_apple")) {
            lines.add("Eat it for strong healing, extra hearts, damage resistance and fire immunity. Save it for a guardian.");
        } else if (id.equals("golden_apple")) {
            lines.add("Eat it for quick healing plus 2 extra hearts that soak up damage. Great in a tough fight.");
        } else if (id.equals("golden_carrot")) {
            lines.add("Very filling food. Hold right-click to eat.");
        } else if (id.equals("totem_of_undying")) {
            lines.add("Hold it in either hand: if you would die, it saves you and heals you instead. Used up when it does.");
        } else if (id.equals("emerald")) {
            lines.add("Dungeon coins. Spend them at the Quartermaster in a start or safe room.");
        } else if (stack.has(DataComponents.FOOD)) {
            lines.add("Food: hold right-click to eat. A full food bar lets your health regenerate.");
        }

        for (Holder<Enchantment> ench : stack.getEnchantments().keySet()) {
            int level = stack.getEnchantments().getLevel(ench);
            if (ench.is(Enchantments.SHARPNESS)) lines.add("Sharpness " + level + ": extra melee damage.");
            else if (ench.is(Enchantments.POWER)) lines.add("Power " + level + ": extra arrow damage.");
            else if (ench.is(Enchantments.PROTECTION)) lines.add("Protection " + level + ": less damage from almost everything.");
            else if (ench.is(Enchantments.UNBREAKING)) lines.add("Unbreaking " + level + ": wears out more slowly.");
            else if (ench.is(Enchantments.MULTISHOT)) lines.add("Multishot: fires three arrows at once for the price of one.");
            else if (ench.is(Enchantments.QUICK_CHARGE)) lines.add("Quick Charge " + level + ": reloads faster.");
            else if (ench.is(Enchantments.LOYALTY)) lines.add("Loyalty " + level + ": flies back to you after you throw it.");
        }
        return lines;
    }

    /** Splits text into short lines so tooltips stay narrow and readable. */
    public static List<String> wrap(String text) {
        return wrap(text, 34);
    }

    public static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > width) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    /** Adds the description to the item's tooltip. Emeralds and loot boxes are left alone so they still stack. */
    public static ItemStack annotate(ItemStack stack) {
        Stacking.fix(stack);
        if (stack.isEmpty() || stack.is(Items.EMERALD) || Loot.tierOf(stack) != null) return stack;
        List<String> text = describe(stack);
        if (text.isEmpty()) return stack;
        List<Component> lore = new ArrayList<>();
        boolean first = true;
        for (String t : text) {
            ChatFormatting color = first ? ChatFormatting.GRAY : ChatFormatting.DARK_AQUA;
            for (String line : wrap(t)) lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(color)));
            first = false;
        }
        stack.set(DataComponents.LORE, new ItemLore(lore));
        return stack;
    }

    /** First description line, for chat. */
    public static String summary(ItemStack stack) {
        List<String> text = describe(stack);
        return text.isEmpty() ? "" : text.get(0);
    }
}
