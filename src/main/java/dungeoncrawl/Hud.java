package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The crawler interface: a panel on the right of the screen, drawn with a scoreboard sidebar that only
 * this player sees. Shows the floor, timer, lives, mana, level and followers, plus a description of what
 * you're holding. Toggle it with /crawl hud.
 */
public final class Hud {
    private Hud() {}

    private static final String OBJECTIVE = "dc_hud";
    /** Characters per line. The panel is as wide as its longest line, so this keeps it narrow. */
    static final int WIDTH = 24;
    private static final Scoreboard DUMMY_BOARD = new Scoreboard();
    private static final Map<UUID, Integer> shownLines = new HashMap<>();

    private static Objective objective(Component title) {
        return new Objective(DUMMY_BOARD, OBJECTIVE, ObjectiveCriteria.DUMMY, title, ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE);
    }

    public static void hide(ServerPlayer player) {
        if (shownLines.remove(player.getUUID()) == null) return;
        player.connection.send(new ClientboundSetObjectivePacket(objective(Component.empty()), ClientboundSetObjectivePacket.METHOD_REMOVE));
    }

    /** Draws the panel. Called a couple of times a second. */
    public static void show(ServerPlayer player, List<Component> lines, Component title) {
        boolean fresh = !shownLines.containsKey(player.getUUID());
        Objective obj = objective(title);
        if (fresh) {
            player.connection.send(new ClientboundSetObjectivePacket(obj, ClientboundSetObjectivePacket.METHOD_ADD));
            player.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, obj));
        } else {
            player.connection.send(new ClientboundSetObjectivePacket(obj, ClientboundSetObjectivePacket.METHOD_CHANGE));
        }
        int count = Math.min(15, lines.size());
        for (int i = 0; i < count; i++) {
            player.connection.send(new ClientboundSetScorePacket("l" + i, OBJECTIVE, count - i, Optional.of(lines.get(i)), Optional.of(BlankFormat.INSTANCE)));
        }
        int before = shownLines.getOrDefault(player.getUUID(), 0);
        for (int i = count; i < before; i++) player.connection.send(new ClientboundResetScorePacket("l" + i, OBJECTIVE));
        shownLines.put(player.getUUID(), count);
    }

    public static void forget(UUID id) {
        shownLines.remove(id);
    }

    private static Component kv(String key, String value, ChatFormatting color) {
        return Component.literal(key + " ").withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(color));
    }

    /** What the panel says for a crawler. */
    public static List<Component> lines(ServerPlayer player, Run run, Run.Member m, Floor f) {
        Store.PlayerData d = Store.get(player.getUUID());
        List<Component> out = new ArrayList<>();
        if (f != null) {
            out.add(Component.literal(f.theme.title).withColor(f.theme.color));
            int secs = Math.max(0, f.ticksLeft / 20);
            out.add(kv("Collapse", Floor.clock(secs), secs <= 60 ? ChatFormatting.RED : ChatFormatting.WHITE));
            out.add(kv("Rooms", f.clearedRooms() + "/" + f.combatRooms(), ChatFormatting.WHITE));
            int left = Math.max(0, f.totalMonsters - f.monstersKilled);
            out.add(kv("Monsters", left + " left of " + f.totalMonsters, left == 0 ? ChatFormatting.GREEN : ChatFormatting.WHITE));
            out.add(kv("Stairs", f.stairsOpen ? "OPEN" : "locked", f.stairsOpen ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
        }
        out.add(m.ghost ? kv("Lives", "ghost", ChatFormatting.DARK_GRAY)
                : kv("Lives", "♥".repeat(Math.max(0, m.lives)), m.lives > 1 ? ChatFormatting.RED : ChatFormatting.DARK_RED));
        out.add(kv("Mana", (int) m.mana + "/" + (int) Stats.maxMana(d), ChatFormatting.AQUA));
        out.add(kv("Level", d.level + " (" + d.xp + "/" + d.xpForNextLevel() + ")", ChatFormatting.GREEN));
        out.add(kv("Followers", Fans.compact(d.followers), ChatFormatting.LIGHT_PURPLE));
        if (d.unspentPoints() > 0) {
            out.add(m.floor >= Persona.PICK_FLOOR && m.picked()
                    ? kv("Points", d.unspentPoints() + " · enchanting table", ChatFormatting.GOLD)
                    : kv("Points", d.unspentPoints() + " · from floor " + Persona.PICK_FLOOR, ChatFormatting.GOLD));
        }

        ItemStack held = player.getMainHandItem();
        if (!held.isEmpty()) {
            out.add(Component.literal(" "));
            String name = held.getHoverName().getString();
            if (name.length() > WIDTH) name = name.substring(0, WIDTH - 1) + "…";
            out.add(Component.literal("» " + name).withStyle(ChatFormatting.WHITE));
            List<String> text = describeHeld(held);
            int room = 15 - out.size();
            List<String> wrapped = new ArrayList<>();
            for (String t : text) wrapped.addAll(ItemInfo.wrap(t, WIDTH));
            if (wrapped.size() > room) {
                wrapped = new ArrayList<>(wrapped.subList(0, Math.max(0, room)));
                if (!wrapped.isEmpty()) wrapped.set(wrapped.size() - 1, wrapped.get(wrapped.size() - 1) + "…");
            }
            for (String line : wrapped) out.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
        }
        return out;
    }

    private static List<String> describeHeld(ItemStack held) {
        Persona.Spell spell = Persona.spellOf(held);
        if (spell != null) return List.of(spell.description, spell.manaCost + " mana, " + spell.cooldownSeconds + "s recharge.");
        Bombs.Bomb bomb = Bombs.typeOf(held);
        if (bomb != null) return List.of(bomb.description);
        Persona.Spell tome = Persona.tomeOf(held);
        if (tome != null) return List.of("Spell tome. Right-click to learn " + tome.title + ".", tome.description);
        Loot.Tier tier = Loot.tierOf(held);
        if (tier != null) return List.of("Right-click to open.");
        return ItemInfo.describe(held);
    }
}
