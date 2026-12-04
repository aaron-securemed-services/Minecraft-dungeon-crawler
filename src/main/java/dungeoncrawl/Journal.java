package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The Crawler's Journal: a book that shows your progress. Your level and stats, what you had at each
 * level-up, your best result on every floor, your skills, spells and achievements. It rewrites itself
 * every time you open it, so it's always up to date.
 */
public final class Journal {
    private Journal() {}

    private static final String TAG = "dungeoncrawl_journal";
    private static final int LINES_PER_PAGE = 13;

    // ---------------------------------------------------------------- recording progress

    public static void recordLevelUp(ServerPlayer player, int floor) {
        Store.PlayerData d = Store.get(player.getUUID());
        Store.LevelUp e = new Store.LevelUp();
        e.level = d.level;
        e.floor = floor;
        e.date = LocalDate.now().format(DateTimeFormatter.ofPattern("MMM d"));
        e.str = Stats.value(d, Stats.Stat.STR);
        e.con = Stats.value(d, Stats.Stat.CON);
        e.dex = Stats.value(d, Stats.Stat.DEX);
        e.intel = Stats.value(d, Stats.Stat.INT);
        e.cha = Stats.value(d, Stats.Stat.CHA);
        d.levelHistory.add(e);
    }

    public static void recordFloorCleared(ServerPlayer player, int floor, int seconds, int kills) {
        Store.PlayerData d = Store.get(player.getUUID());
        Store.FloorRecord r = d.floorRecords.computeIfAbsent(Integer.toString(floor), k -> new Store.FloorRecord());
        r.timesCleared++;
        if (r.bestSeconds == 0 || seconds < r.bestSeconds) r.bestSeconds = seconds;
        if (kills > r.mostKills) r.mostKills = kills;
    }

    // ---------------------------------------------------------------- the book

    public static boolean isJournal(ItemStack stack) {
        if (!stack.is(Items.WRITTEN_BOOK)) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains(TAG);
    }

    public static ItemStack create(ServerPlayer player) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(TAG, true);
        book.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        refresh(player, book);
        return book;
    }

    /** Gives the player a journal if they don't have one. */
    public static void ensure(ServerPlayer player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (isJournal(inv.getItem(i))) return;
        Loot.give(player, create(player));
    }

    private static Component line(String label, String value, ChatFormatting color) {
        return Component.literal(label).withStyle(ChatFormatting.BLACK).append(Component.literal(value).withStyle(color));
    }

    private static Component page(List<Component> lines) {
        MutableComponent page = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) page.append("\n");
            page.append(lines.get(i));
        }
        return page;
    }

    private static void addPaged(List<Component> pages, Component heading, List<Component> lines) {
        List<Component> current = new ArrayList<>();
        current.add(heading);
        for (Component l : lines) {
            if (current.size() >= LINES_PER_PAGE) {
                pages.add(page(current));
                current = new ArrayList<>();
                current.add(heading);
            }
            current.add(l);
        }
        pages.add(page(current));
    }

    private static Component heading(String text) {
        return Component.literal(text + "\n").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD);
    }

    /** Rewrites the book's pages from the player's saved progress. */
    public static void refresh(ServerPlayer player, ItemStack book) {
        Store.PlayerData d = Store.get(player.getUUID());
        Run run = DungeonCrawl.runOf(player.getUUID());
        Run.Member m = run == null ? null : run.members.get(player.getUUID());
        List<Component> pages = new ArrayList<>();

        // Page 1: who you are
        List<Component> p1 = new ArrayList<>();
        p1.add(heading("Crawler's Journal"));
        p1.add(Component.literal(player.getScoreboardName()).withStyle(ChatFormatting.DARK_BLUE, ChatFormatting.BOLD));
        p1.add(line("Level ", d.level + " (" + d.xp + "/" + d.xpForNextLevel() + ")", ChatFormatting.DARK_GREEN));
        if (m != null && (m.race != null || m.cls != null)) {
            p1.add(line("", (m.race == null ? "?" : m.race.title) + " " + (m.cls == null ? "?" : m.cls.title), ChatFormatting.DARK_AQUA));
        }
        p1.add(line("Followers ", Fans.compact(d.followers), ChatFormatting.DARK_PURPLE));
        p1.add(line("Deepest floor ", Integer.toString(d.deepestFloor), ChatFormatting.DARK_RED));
        p1.add(line("Dungeons won ", Integer.toString(d.wins), ChatFormatting.GOLD));
        p1.add(line("Kills ", Integer.toString(d.kills), ChatFormatting.DARK_GRAY));
        p1.add(line("Deaths ", Integer.toString(d.deaths), ChatFormatting.DARK_GRAY));
        p1.add(line("Rooms cleared ", Integer.toString(d.roomsCleared), ChatFormatting.DARK_GRAY));
        p1.add(line("Boxes opened ", Integer.toString(d.boxesOpened), ChatFormatting.DARK_GRAY));
        pages.add(page(p1));

        // Page 2: stats and skills
        List<Component> p2 = new ArrayList<>();
        p2.add(heading("Stats"));
        for (Stats.Stat s : Stats.Stat.values()) p2.add(line(s.title + " ", Integer.toString(Stats.value(d, s)), ChatFormatting.DARK_BLUE));
        p2.add(line("Points to spend ", Integer.toString(d.unspentPoints()), ChatFormatting.GOLD));
        if (d.unspentPoints() > 0) {
            p2.add(Component.literal("(floor " + Persona.PICK_FLOOR + "+, in a safe room: sneak + right-click this journal, or use the enchanting table)").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
        p2.add(line("Max mana ", Integer.toString((int) Stats.maxMana(d)), ChatFormatting.DARK_AQUA));
        p2.add(line("Explosives ", "level " + d.explosivesLevel(), ChatFormatting.DARK_RED));
        p2.add(line("Potions brewed ", Integer.toString(d.potionsBrewed), ChatFormatting.DARK_PURPLE));
        for (Workshop.Table t : Workshop.Table.values()) {
            int lv = Workshop.level(d, t);
            if (lv > 0) p2.add(line(t.title + " ", "lv " + lv, ChatFormatting.DARK_GREEN));
        }
        pages.add(page(p2));

        // Level-by-level progress
        List<Component> levels = new ArrayList<>();
        if (d.levelHistory.isEmpty()) levels.add(Component.literal("No level-ups recorded yet.").withStyle(ChatFormatting.DARK_GRAY));
        for (Store.LevelUp e : d.levelHistory) {
            levels.add(line("Lv " + e.level + " ", "floor " + e.floor + ", " + e.date, ChatFormatting.DARK_GREEN));
            levels.add(Component.literal(" S" + e.str + " C" + e.con + " D" + e.dex + " I" + e.intel + " Ch" + e.cha).withStyle(ChatFormatting.DARK_GRAY));
        }
        addPaged(pages, heading("Level by level"), levels);

        // Floor records
        List<Component> floors = new ArrayList<>();
        Map<Integer, Store.FloorRecord> sorted = new TreeMap<>();
        for (Map.Entry<String, Store.FloorRecord> e : d.floorRecords.entrySet()) {
            try {
                sorted.put(Integer.parseInt(e.getKey()), e.getValue());
            } catch (NumberFormatException ignored) {
            }
        }
        if (sorted.isEmpty()) floors.add(Component.literal("Clear a floor to set a record.").withStyle(ChatFormatting.DARK_GRAY));
        for (Map.Entry<Integer, Store.FloorRecord> e : sorted.entrySet()) {
            Store.FloorRecord r = e.getValue();
            floors.add(line("Floor " + e.getKey() + " ", Floor.clock(r.bestSeconds) + ", " + r.mostKills + " kills", ChatFormatting.DARK_BLUE));
            floors.add(Component.literal(" cleared " + r.timesCleared + "x").withStyle(ChatFormatting.DARK_GRAY));
        }
        addPaged(pages, heading("Floor records"), floors);

        // Spells
        List<Component> spells = new ArrayList<>();
        for (Persona.Spell s : Persona.Spell.values()) {
            boolean known = (m != null && m.cls != null && m.cls.spell == s) || d.learnedSpells.contains(s.name());
            if (!known && d.spellCasts.getOrDefault(s.name(), 0) == 0) continue;
            spells.add(line(s.title + " ", "lv " + Persona.spellLevel(d, s), ChatFormatting.DARK_AQUA));
            spells.add(Component.literal(" cast " + d.spellCasts.getOrDefault(s.name(), 0) + "x").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (spells.isEmpty()) spells.add(Component.literal("No spells yet. Pick a class on floor 3 or read a spell tome.").withStyle(ChatFormatting.DARK_GRAY));
        addPaged(pages, heading("Spells"), spells);

        // Achievements
        List<Component> ach = new ArrayList<>();
        for (Achievement a : Achievement.values()) {
            boolean has = d.achievements.contains(a.name());
            ach.add(Component.literal((has ? "★ " : "☆ ") + (has ? a.title : "???")).withStyle(has ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        }
        addPaged(pages, heading("Achievements " + d.achievements.size() + "/" + Achievement.values().length), ach);

        List<Filterable<Component>> filtered = new ArrayList<>();
        for (Component c : pages) filtered.add(Filterable.passThrough(c));
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Crawler's Journal"),
                player.getScoreboardName(), 0, filtered, true));
        book.set(DataComponents.CUSTOM_NAME, Component.literal("Crawler's Journal").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.LIGHT_PURPLE)));
    }
}
