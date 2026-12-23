package dungeoncrawl;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.MerchantOffer;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes the player cheat sheet (every spell, potion, recipe, shop item, monster and so on) straight
 * from the mod's own data, so it can never go out of date. Run a server with DUNGEONCRAWL_CHEATSHEET=1:
 * it writes cheatsheet/CHEATSHEET.md and cheatsheet/cheatsheet.json in the run folder and stops.
 * tools/cheatsheet_xlsx.py turns the JSON into a spreadsheet.
 */
public final class CheatSheet {
    private CheatSheet() {}

    record Section(String title, String intro, List<String> headers, List<List<String>> rows) {}

    private static final List<Section> sections = new ArrayList<>();

    private static void section(String title, String intro, String... headers) {
        sections.add(new Section(title, intro, List.of(headers), new ArrayList<>()));
    }

    private static void row(Object... cells) {
        List<String> r = new ArrayList<>();
        for (Object c : cells) r.add(String.valueOf(c));
        sections.get(sections.size() - 1).rows.add(r);
    }

    private static String name(Item item) {
        return new ItemStack(item).getHoverName().getString();
    }

    private static String parts(Map<Item, Integer> parts) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<Item, Integer> e : parts.entrySet()) out.add(e.getValue() + " " + name(e.getKey()));
        return String.join(", ", out);
    }

    /** "Diamond Sword (Sharpness III)" */
    private static String describe(ItemStack stack) {
        String n = stack.getHoverName().getString();
        ItemEnchantments ench = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        List<String> e = new ArrayList<>();
        for (var entry : ench.entrySet()) e.add(net.minecraft.world.item.enchantment.Enchantment.getFullname(entry.getKey(), entry.getIntValue()).getString());
        String s = e.isEmpty() ? n : n + " (" + String.join(", ", e) + ")";
        return stack.getCount() > 1 ? stack.getCount() + "x " + s : s;
    }

    private static String category(ItemStack s) {
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        if (Alchemy.isManaDraught(s)) return "Potion / survival";
        if (s.has(DataComponents.CUSTOM_DATA)) {
            String tag = s.get(DataComponents.CUSTOM_DATA).copyTag().toString();
            if (tag.contains("dungeoncrawl_bomb")) return "Bomb";
            if (tag.contains("dungeoncrawl_weapon")) return "Magic weapon";
            if (tag.contains("dungeoncrawl_tome")) return "Spell tome";
            if (tag.contains("dungeoncrawl_box") || tag.contains("tier")) return "Loot box";
            return "Personal space";
        }
        if (id.matches(".*(helmet|chestplate|leggings|boots)") || id.equals("shield")) return "Armour";
        if (id.matches(".*(sword|axe|spear|bow|crossbow|trident|mace)")) return "Weapon";
        if (id.contains("arrow")) return "Ammo";
        if (id.contains("potion") || id.equals("honey_bottle") || id.equals("totem_of_undying")) return "Potion / survival";
        if (s.has(DataComponents.FOOD) || id.contains("apple")) return "Food";
        return "Supplies";
    }

    public static void write(MinecraftServer server) throws Exception {
        sections.clear();
        var level = server.overworld();

        section("Spells", "Class spells come with your class on floor 3. Tome spells are learned from Spell Tomes (loot boxes; Magic Missile, Arcane Shield and Bulwark Dome are also sold by the Quartermaster). "
                        + "Spells level up every 10 casts (max 10): stronger each level, and a quarter cheaper from level 5.",
                "Spell", "Mana", "Recharge (s)", "How to get it", "What it does");
        for (Persona.Spell s : Persona.Spell.values()) {
            String how = s.fromTome ? "Spell Tome" : "";
            for (Persona.CrawlerClass c : Persona.CrawlerClass.values()) if (c.spell == s) how = c.title + " class";
            row(s.title, s.manaCost, s.cooldownSeconds, how, s.description);
        }

        section("Races", "Picked on floor 3. You can change your mind twice on floor 3; after that it's locked for the run.", "Race", "What it does");
        for (Persona.Race r : Persona.Race.values()) row(r.title, r.description);

        section("Classes", "Picked on floor 3, together with your race.", "Class", "Spell", "What it does");
        for (Persona.CrawlerClass c : Persona.CrawlerClass.values()) row(c.title, c.spell.title, c.description);

        section("Stats", "You get 3 points per crawler level. Spend them in a start or safe room: click the enchanting table (or sneak + right-click your journal, or /crawl stats), then click a stat.", "Stat", "What a point does");
        for (Stats.Stat s : Stats.Stat.values()) row(s.title, s.description);

        section("Potions (Alchemy Table)", "Buy an Alchemy Table (" + Alchemy.KIT_PRICE + " emeralds), then click the brewing stand in any start or safe room. The table supplies the bottles.",
                "Potion", "Parts", "What it does");
        for (Alchemy.Recipe r : Alchemy.RECIPES) row(r.title(), parts(r.parts()), r.effect());

        section("Sapper's Table and Kitchen", "Tables level up each floor you clear (max " + Workshop.MAX_LEVEL + "). Click the fletching table (Sapper's) or smoker (Kitchen) in a safe room.",
                "Table", "Makes", "Parts", "Table level", "What it does");
        for (Workshop.Recipe r : Workshop.RECIPES) row(r.table().title, r.title(), parts(r.parts()), r.minLevel(), r.effect());

        section("Safe-room tables", "Bought from the Quartermaster. They install themselves.", "Table", "Price", "Block in safe rooms", "What it does");
        row("Alchemy Table", Alchemy.KIT_PRICE, "brewing stand", "Brews potions from monster parts.");
        for (Workshop.Table t : Workshop.Table.values()) row(t.title, t.price, t.block().getName().getString(), t.description);

        section("Armorer's Table", "Click the smithing table. Left-click an item to reinforce it, right-click to repair it.", "Action", "Cost", "Details");
        for (int lv = 1; lv <= Workshop.MAX_LEVEL; lv++) row("Repair (table level " + lv + ")", Workshop.repairCost(lv) == 0 ? "free" : Workshop.repairCost(lv) + " emeralds", "Fixes all damage.");
        for (int n = 1; n <= Workshop.MAX_LEVEL; n++) row("Reinforce to level " + n, Workshop.reinforceEmeralds(n) + " emeralds + " + Workshop.reinforceNuggets(n) + " iron nuggets",
                "Protection (armour), Sharpness (blades), Power (bows), Quick Charge (crossbows), Impaling (tridents), Density (maces), Unbreaking (shields). Needs a table of at least that level.");

        section("Bombs", "Throw with right-click. Crafted in a crafting table (or the Sapper's Table), bought, or found. Stronger with Explosives Handling.",
                "Bomb", "Crafting recipe (any shape)", "What it does");
        String[] files = Bombs.RECIPES.toArray(new String[0]);
        Bombs.Bomb[] bombs = Bombs.Bomb.values();
        for (int i = 0; i < bombs.length; i++) {
            String recipe = "";
            try (InputStream in = CheatSheet.class.getResourceAsStream("/data/dungeoncrawl/recipe/" + files[i] + ".json")) {
                JsonObject j = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                Map<String, Integer> count = new LinkedHashMap<>();
                for (var e : j.getAsJsonArray("ingredients")) count.merge(name(BuiltInRegistries.ITEM.getValue(Identifier.parse(e.getAsString()))), 1, Integer::sum);
                List<String> p = new ArrayList<>();
                count.forEach((k, v) -> p.add(v + " " + k));
                recipe = String.join(", ", p) + " → " + j.getAsJsonObject("result").get("count").getAsInt();
            } catch (Exception e) {
                recipe = "?";
            }
            row(bombs[i].title, recipe, bombs[i].description);
        }

        section("Magic weapons", "Right-click to use; each shot costs mana and the weapon recharges on its own. Found in Silver loot boxes and better, and sold by the Quartermaster. Stronger on deeper floors and with more spell power.",
                "Weapon", "Mana a shot", "Recharge (s)", "What it does");
        for (Arsenal.Weapon w : Arsenal.Weapon.values()) row(w.title, w.manaCost, String.format(java.util.Locale.ROOT, "%.1f", w.cooldownTicks / 20.0), w.description);

        section("Quartermaster", "Sells in every start and safe room. Stock grows as you go deeper. Prices are in emeralds.", "Item", "Type", "Price", "From floor");
        Map<String, String[]> seen = new LinkedHashMap<>();
        for (int floor = 1; floor <= Run.FINAL_FLOOR; floor++) {
            for (MerchantOffer o : Loot.shopOffers(floor, level)) {
                ItemStack result = o.getResult();
                String key = describe(result);
                int price = o.getCostA().getCount() + o.getCostB().getCount();
                if (!seen.containsKey(key)) seen.put(key, new String[]{key, category(result), String.valueOf(price), String.valueOf(floor)});
            }
        }
        List<String[]> shop = new ArrayList<>(seen.values());
        List<String> order = List.of("Weapon", "Magic weapon", "Armour", "Ammo", "Potion / survival", "Food", "Bomb", "Spell tome", "Personal space", "Loot box", "Supplies");
        shop.sort((a, b) -> {
            int c = Integer.compare(order.indexOf(a[1]), order.indexOf(b[1]));
            if (c != 0) return c;
            c = Integer.compare(Integer.parseInt(a[3]), Integer.parseInt(b[3]));
            return c != 0 ? c : Integer.compare(Integer.parseInt(a[2]), Integer.parseInt(b[2]));
        });
        for (String[] r : shop) row((Object[]) r);

        section("Pawnbroker", "Buys your spare gear for emeralds.", "You give", "You get (emeralds)");
        for (MerchantOffer o : Loot.pawnOffers()) row(describe(o.getCostA()), o.getResult().getCount());

        section("Floors", "Every floor has its own theme and guardian. Kill the guardian, then stand on the glowing stairwell. Floors grow as you go down; times are at the normal /crawl timer setting.", "Floor", "Theme", "Rooms", "Time to collapse", "Guardian", "Normal monsters");
        for (int n = 1; n <= Run.FINAL_FLOOR; n++) {
            Theme t = Theme.forFloor(n);
            List<String> mobs = new ArrayList<>();
            for (var m : t.mobs) {
                String mn = m == net.minecraft.world.entity.EntityTypes.CHICKEN ? "Raptor (giant chicken)" : m.getDescription().getString();
                if (!mobs.contains(mn)) mobs.add(mn);
            }
            if (n == 5) mobs.add("Sea Quarter: Drowned Deckhand, Concierge Shark, Spite Puffer, Sentinel Gun");
            if (n == 6) mobs.add("roaming Hunters after 5 minutes");
            int g = Floor.gridFor(n);
            int secs = (int) Math.round(Floor.secondsFor(n) * 100.0 / Store.timerPercent());
            row(n, t.title, g * g + " (" + g + "×" + g + ")", secs >= 3600 ? secs / 3600 + " h " + secs / 60 % 60 + " min" : secs / 60 + " min",
                    t.bossName + " (" + t.boss.getDescription().getString() + ")", String.join(", ", mobs));
        }

        section("Custom monsters", "These replace some normal spawns. Add your own: see MONSTERS.md.", "Monster", "Based on", "Floors", "Abilities", "Notes");
        for (Monsters.Def d : Monsters.all()) {
            String base = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(d.base)).getDescription().getString();
            row(d.name, base, d.minFloor + "–" + d.maxFloor, d.abilities.isEmpty() ? "" : String.join(", ", d.abilities), d.description);
        }

        section("Loot boxes", "Right-click to open. Better tiers come from deeper floors, bosses, achievements and sponsors.", "Tier");
        for (Loot.Tier t : Loot.Tier.values()) row(t.label);

        section("Achievements", "Each pays out a loot box.", "Achievement", "How", "Reward");
        for (Achievement a : Achievement.values()) row(a.title, a.text, a.reward.label + " box");

        Path dir = server.getServerDirectory().resolve("cheatsheet");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("CHEATSHEET.md"), markdown(), StandardCharsets.UTF_8);
        JsonArray arr = new JsonArray();
        for (Section s : sections) {
            JsonObject o = new JsonObject();
            o.addProperty("title", s.title);
            o.addProperty("intro", s.intro);
            JsonArray h = new JsonArray();
            s.headers.forEach(h::add);
            o.add("headers", h);
            JsonArray rows = new JsonArray();
            for (List<String> r : s.rows) {
                JsonArray ra = new JsonArray();
                r.forEach(ra::add);
                rows.add(ra);
            }
            o.add("rows", rows);
            arr.add(o);
        }
        Files.writeString(dir.resolve("cheatsheet.json"), new GsonBuilder().setPrettyPrinting().create().toJson(arr), StandardCharsets.UTF_8);
        DungeonCrawl.LOG.info("CHEATSHEET written to {}", dir.toAbsolutePath());
    }

    private static String cell(String s) {
        return s.replace("|", "\\|").replace("\n", " ");
    }

    private static String markdown() {
        StringBuilder b = new StringBuilder();
        b.append("# Dungeon Crawl Cheat Sheet\n\n");
        b.append("Everything in the mod on one page: version ").append(DungeonCrawl.version()).append(". ")
                .append("This file is generated from the mod's own data, so it always matches the game. ")
                .append("There's also a spreadsheet version: [cheatsheet.xlsx](docs/cheatsheet.xlsx).\n\n");
        for (Section s : sections) b.append("- [").append(s.title).append("](#").append(s.title.toLowerCase().replaceAll("[^a-z0-9 -]", "").replace(' ', '-')).append(")\n");
        b.append('\n');
        for (Section s : sections) {
            b.append("## ").append(s.title).append("\n\n").append(s.intro).append("\n\n");
            b.append('|');
            for (String h : s.headers) b.append(' ').append(cell(h)).append(" |");
            b.append("\n|");
            for (int i = 0; i < s.headers.size(); i++) b.append(" --- |");
            b.append('\n');
            for (List<String> r : s.rows) {
                b.append('|');
                for (String c : r) b.append(' ').append(cell(c)).append(" |");
                b.append('\n');
            }
            b.append('\n');
        }
        return b.toString();
    }
}
