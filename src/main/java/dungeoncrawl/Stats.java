package dungeoncrawl;

import net.minecraft.ChatFormatting;
import java.util.List;
import java.util.ArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Five stats with points earned from levels (3 per level), spent from floor 3 on, in safe rooms only.
 * Mana comes from Intelligence and is shown on the experience bar while you're in the dungeon.
 */
public final class Stats {
    private Stats() {}

    public static final int BASE = 5;
    public static final int MAX_SPENT = 45;

    public enum Stat {
        STR("Strength", "+0.4 melee damage per point."),
        CON("Constitution", "+half a heart of max health per point."),
        DEX("Dexterity", "Faster movement and faster swings with every point."),
        INT("Intelligence", "More mana, faster mana regeneration and stronger spells."),
        CHA("Charisma", "The audience loves you: +5% followers per point.");

        public final String title;
        public final String description;

        Stat(String title, String description) {
            this.title = title;
            this.description = description;
        }
    }

    public static Stat stat(String name) {
        for (Stat s : Stat.values()) if (s.name().equalsIgnoreCase(name) || s.title.equalsIgnoreCase(name)) return s;
        if (name.equalsIgnoreCase("intelligence")) return Stat.INT;
        return null;
    }

    public static int spent(Store.PlayerData d, Stat s) {
        return switch (s) {
            case STR -> d.str;
            case CON -> d.con;
            case DEX -> d.dex;
            case INT -> d.intel;
            case CHA -> d.cha;
        };
    }

    public static int value(Store.PlayerData d, Stat s) {
        return BASE + spent(d, s);
    }

    /** Spends one point. Returns null on success or the reason it was refused. */
    public static String spend(Store.PlayerData d, Stat s, int amount) {
        if (amount < 1) return "Spend at least one point.";
        if (d.unspentPoints() < amount) return "You only have " + d.unspentPoints() + " unspent point" + (d.unspentPoints() == 1 ? "" : "s") + ".";
        if (spent(d, s) + amount > MAX_SPENT) return s.title + " can't go above " + (BASE + MAX_SPENT) + ".";
        switch (s) {
            case STR -> d.str += amount;
            case CON -> d.con += amount;
            case DEX -> d.dex += amount;
            case INT -> d.intel += amount;
            case CHA -> d.cha += amount;
        }
        return null;
    }

    // ---------------------------------------------------------------- attributes

    private static Identifier id(String what) {
        return Identifier.fromNamespaceAndPath(DungeonCrawl.MOD_ID, "stat_" + what);
    }

    private static void set(ServerPlayer player, Holder<Attribute> attr, String what, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = player.getAttribute(attr);
        if (inst == null) return;
        inst.removeModifier(id(what));
        if (amount != 0) inst.addPermanentModifier(new AttributeModifier(id(what), amount, op));
    }

    /** Puts the player's stats on them. Called whenever they enter, respawn or spend points. */
    public static void apply(ServerPlayer player) {
        Store.PlayerData d = Store.get(player.getUUID());
        set(player, Attributes.ATTACK_DAMAGE, "str", 0.4 * d.str, AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.MAX_HEALTH, "con", d.con, AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.MOVEMENT_SPEED, "dex_speed", Math.min(0.3, 0.012 * d.dex), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(player, Attributes.ATTACK_SPEED, "dex_swing", Math.min(0.5, 0.02 * d.dex), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    public static void remove(ServerPlayer player) {
        set(player, Attributes.ATTACK_DAMAGE, "str", 0, AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.MAX_HEALTH, "con", 0, AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.MOVEMENT_SPEED, "dex_speed", 0, AttributeModifier.Operation.ADD_VALUE);
        set(player, Attributes.ATTACK_SPEED, "dex_swing", 0, AttributeModifier.Operation.ADD_VALUE);
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    // ---------------------------------------------------------------- mana

    public static double maxMana(Store.PlayerData d) {
        return 5 + 2 * value(d, Stat.INT);
    }

    /** Mana per second. */
    public static double manaRegen(Store.PlayerData d) {
        return 0.15 + 0.05 * value(d, Stat.INT);
    }

    /** Spells hit harder with Intelligence: +3% per point above the base. */
    public static double spellPower(Store.PlayerData d) {
        return 1.0 + 0.03 * (value(d, Stat.INT) - BASE);
    }

    /** Shows mana on the experience bar: the number is current mana, the bar is how full it is. */
    public static void showMana(ServerPlayer player, double mana, double max) {
        player.experienceLevel = (int) Math.floor(mana);
        player.experienceProgress = (float) Math.max(0, Math.min(1, mana / max));
        player.connection.send(new ClientboundSetExperiencePacket(player.experienceProgress, player.totalExperience, player.experienceLevel));
    }

    /** Sets the player's real experience aside while the bar shows mana. */
    public static void stashExperience(ServerPlayer player) {
        Store.PlayerData d = Store.get(player.getUUID());
        d.returnXpLevel = player.experienceLevel;
        d.returnXpProgress = player.experienceProgress;
        d.returnXpTotal = player.totalExperience;
    }

    public static void restoreExperience(ServerPlayer player) {
        Store.PlayerData d = Store.get(player.getUUID());
        player.experienceLevel = d.returnXpLevel;
        player.experienceProgress = d.returnXpProgress;
        player.totalExperience = d.returnXpTotal;
        player.connection.send(new ClientboundSetExperiencePacket(player.experienceProgress, player.totalExperience, player.experienceLevel));
    }

    // ---------------------------------------------------------------- chat sheet

    /** The character sheet with clickable [+1] buttons. */
    public static void showSheet(ServerPlayer player, boolean canSpend) {
        Store.PlayerData d = Store.get(player.getUUID());
        player.sendSystemMessage(Component.literal("Stats · " + d.unspentPoints() + " unspent point" + (d.unspentPoints() == 1 ? "" : "s"))
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        // Short lines: long chat lines wrap and spill over the health bar. Details are in the hover text.
        MutableComponent row = Component.literal(" ");
        for (Stat s : Stat.values()) {
            MutableComponent cell = Component.literal(s.name() + " " + value(d, s)).withStyle(st -> st.withColor(ChatFormatting.WHITE)
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal(s.title + ": " + s.description))));
            row.append(cell);
            if (canSpend && d.unspentPoints() > 0 && spent(d, s) < MAX_SPENT) {
                row.append(Component.literal("[+]").withStyle(st -> st.withColor(ChatFormatting.GREEN).withBold(true)
                        .withClickEvent(new ClickEvent.RunCommand("/crawl stat " + s.name().toLowerCase()))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Spend a point on " + s.title + ".\n" + s.description)))));
            }
            row.append("  ");
        }
        player.sendSystemMessage(row);
        player.sendSystemMessage(Component.literal(" Mana " + (int) maxMana(d) + " (+" + String.format("%.1f", manaRegen(d)) + "/s) · Explosives "
                + d.explosivesLevel() + " · Followers " + Fans.compact(d.followers)).withStyle(ChatFormatting.GRAY));
        if (!canSpend && d.unspentPoints() > 0) {
            player.sendSystemMessage(Component.literal(" " + spendHint()).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** Where to spend points, for players who can't yet. */
    public static String spendHint() {
        return "Spend points from floor " + Persona.PICK_FLOOR + " (after picking a race and class), standing in a start or safe room.";
    }

    private static net.minecraft.world.item.Item iconFor(Stat s) {
        return switch (s) {
            case STR -> net.minecraft.world.item.Items.IRON_SWORD;
            case CON -> net.minecraft.world.item.Items.GOLDEN_APPLE;
            case DEX -> net.minecraft.world.item.Items.FEATHER;
            case INT -> net.minecraft.world.item.Items.LAPIS_LAZULI;
            case CHA -> net.minecraft.world.item.Items.EMERALD;
        };
    }

    /**
     * The stat window: one icon per stat, click to spend. Left-click adds 1 point, right-click adds 5.
     * Opens from the enchanting table in start and safe rooms, sneak + right-click on the Crawler's Journal,
     * or /crawl stats. Outside a start or safe room (or before floor 3) it shows why points can't be spent yet.
     */
    public static void openWindow(ServerPlayer player) {
        TableMenu.open(player, "Your stats: click to spend points", () -> {
            Store.PlayerData d = Store.get(player.getUUID());
            boolean can = DungeonCrawl.canSpendPoints(player);
            int points = d.unspentPoints();
            List<TableMenu.Button> out = new ArrayList<>();
            for (Stat st : Stat.values()) {
                String locked = spent(d, st) >= MAX_SPENT ? "Maxed out at " + (BASE + MAX_SPENT) + "."
                        : points == 0 ? "No points to spend. You get 3 every level."
                        : !can ? spendHint() : null;
                ItemStack icon = TableMenu.icon(player, new ItemStack(iconFor(st), Math.max(1, Math.min(64, value(d, st)))),
                        st.title + ": " + value(d, st), ChatFormatting.AQUA, st.description, java.util.Map.of(), locked,
                        "add a point (right-click: 5)");
                // Only the stat's own text: no "When in Main Hand: Attack Damage" lines from the sword or armour icons.
                icon.set(net.minecraft.core.component.DataComponents.TOOLTIP_DISPLAY,
                        net.minecraft.world.item.component.TooltipDisplay.DEFAULT.withHidden(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, true));
                out.add(new TableMenu.Button(icon, (p, mouse) -> {
                    Store.PlayerData pd = Store.get(p.getUUID());
                    if (!DungeonCrawl.canSpendPoints(p)) return spendHint();
                    int amount = Math.min(mouse == 1 ? 5 : 1, Math.min(pd.unspentPoints(), MAX_SPENT - spent(pd, st)));
                    if (amount <= 0) return pd.unspentPoints() == 0 ? "No points left to spend." : st.title + " is maxed out.";
                    String problem = spend(pd, st, amount);
                    if (problem != null) return problem;
                    apply(p);
                    Announcer.sound(p, net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1.4f);
                    p.sendSystemMessage(Component.literal(st.title + " is now " + value(pd, st) + ". " + pd.unspentPoints() + " point"
                            + (pd.unspentPoints() == 1 ? "" : "s") + " left.").withStyle(ChatFormatting.GREEN), true);
                    return null;
                }));
            }
            while (out.size() < 8) out.add(TableMenu.Button.info(ItemStack.EMPTY));
            out.add(TableMenu.Button.info(TableMenu.note(net.minecraft.world.item.Items.EXPERIENCE_BOTTLE,
                    points + " point" + (points == 1 ? "" : "s") + " to spend",
                    "Left-click a stat to add 1 point, right-click to add 5.",
                    can ? "You can spend them now." : spendHint(),
                    "You get 3 points every level. Points are kept between runs.",
                    "Mana " + (int) maxMana(d) + " (+" + String.format("%.1f", manaRegen(d)) + "/s), explosives level " + d.explosivesLevel() + ".")));
            return out;
        });
    }
}
