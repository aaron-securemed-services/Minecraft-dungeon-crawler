package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Races and classes, chosen on floor 3. A race changes how big you are, your title, your particle
 * trail and outfit colour, plus a few stats. A class changes stats, gives a starting kit and one spell.
 */
public final class Persona {
    private Persona() {}

    public static final int PICK_FLOOR = 3;
    public static final int MAX_CHANGES = 2;
    private static final String SPELL_TAG = "dungeoncrawl_spell";
    private static final String TEAM_PREFIX = "dc_";

    /** One stat change: which attribute, how much, and how it is applied. */
    record Stat(Holder<Attribute> attribute, double amount, AttributeModifier.Operation op) {
        static Stat add(Holder<Attribute> a, double v) {
            return new Stat(a, v, AttributeModifier.Operation.ADD_VALUE);
        }

        static Stat percent(Holder<Attribute> a, double v) {
            return new Stat(a, v, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        }
    }

    public enum Race {
        HOLDOUT("Holdout", 0xEDEDED, 1.0, null, List.of(),
                List.of(),
                "You stay exactly as you are. Plain and dependable, and you earn 15% more XP."),
        STONEBORN("Stoneborn", 0xB0896F, 0.8, ParticleTypes.WHITE_ASH, List.of(),
                List.of(Stat.add(Attributes.MAX_HEALTH, 4), Stat.add(Attributes.ARMOR, 3),
                        Stat.add(Attributes.KNOCKBACK_RESISTANCE, 0.5), Stat.percent(Attributes.MOVEMENT_SPEED, -0.08)),
                "Short and solid as a wall. +2 hearts, +3 armour, hard to knock back, a little slower."),
        SPRITE("Sprite", 0xFF8AD8, 0.55, ParticleTypes.CHERRY_LEAVES, List.of(),
                List.of(Stat.add(Attributes.MAX_HEALTH, -4), Stat.percent(Attributes.MOVEMENT_SPEED, 0.18),
                        Stat.percent(Attributes.JUMP_STRENGTH, 0.25), Stat.add(Attributes.SAFE_FALL_DISTANCE, 20)),
                "Tiny and quick. Much faster, jumps higher, never takes fall damage, but 2 fewer hearts."),
        OGREKIN("Ogrekin", 0x8BC34A, 1.45, ParticleTypes.COMPOSTER, List.of(),
                List.of(Stat.add(Attributes.MAX_HEALTH, 10), Stat.add(Attributes.ATTACK_DAMAGE, 2),
                        Stat.add(Attributes.ENTITY_INTERACTION_RANGE, 1), Stat.add(Attributes.STEP_HEIGHT, 0.5),
                        Stat.percent(Attributes.MOVEMENT_SPEED, -0.10)),
                "Huge, and hits like a falling tree. +5 hearts, +2 damage, longer reach, steps over blocks, slower."),
        EMBERKIN("Emberkin", 0xFF7043, 1.0, ParticleTypes.FLAME, List.of(MobEffects.FIRE_RESISTANCE),
                List.of(Stat.add(Attributes.ATTACK_DAMAGE, 1)),
                "Born in a furnace. Immune to fire and lava, +1 damage, and leaves a trail of sparks."),
        SHADELING("Shadeling", 0x9575CD, 0.9, ParticleTypes.SMOKE, List.of(MobEffects.NIGHT_VISION),
                List.of(Stat.add(Attributes.MAX_HEALTH, -2), Stat.percent(Attributes.MOVEMENT_SPEED, 0.10)),
                "A creature of the dark. Sees in the dark and moves faster, but 1 fewer heart.");

        public final String title;
        public final int color;
        final double scale;
        final ParticleOptions particle;
        final List<Holder<MobEffect>> effects;
        final List<Stat> stats;
        public final String description;

        Race(String title, int color, double scale, ParticleOptions particle, List<Holder<MobEffect>> effects, List<Stat> stats, String description) {
            this.title = title;
            this.color = color;
            this.scale = scale;
            this.particle = particle;
            this.effects = effects;
            this.stats = stats;
            this.description = description;
        }
    }

    /**
     * Spells cost mana and have a short recharge. Class spells come with your class; the rest are learned
     * from spell tomes found in loot boxes, and stay learned between runs. Spells level up with use.
     */
    public enum Spell {
        GROUND_SLAM("Ground Slam", "heavy_core", 6, 8, false, "Slam the floor: hurts and throws back every monster within 4 blocks."),
        VOLLEY("Arrow Volley", "spectral_arrow", 5, 6, false, "Fires a fan of 5 arrows where you look. Needs no arrows."),
        IRON_SKIN("Iron Skin", "turtle_scute", 20, 10, false, "For 8 seconds you take much less damage and get 4 extra hearts. Nearby monsters turn on you."),
        DASH("Blink Dash", "feather", 4, 4, false, "Dash forward several blocks. You can't be hurt for a moment."),
        HEX_BOLT("Hex Bolt", "amethyst_shard", 1, 3, false, "A bolt of magic hits the first monster you look at (up to 16 blocks) and slows it."),
        SMOKE_BOMB("Smoke Bomb", "ender_eye", 15, 8, false, "You turn invisible and fast for 6 seconds, and nearby monsters lose track of you."),
        MENDING("Mending", "golden_apple", 8, 8, true, "Heals you and every crawler within 8 blocks."),
        BLINK_STEP("Blink Step", "ender_pearl", 6, 6, true, "Teleports you up to 12 blocks in the direction you're looking."),
        LANTERN("Lantern", "glowstone_dust", 20, 4, true, "Lights up every monster within 32 blocks so you can see them through walls, and lets you see in the dark."),
        DREAD("Dread", "wither_rose", 12, 7, true, "Monsters within 7 blocks panic: they're pushed away, slowed and weakened."),
        FROST_STORM("Frost Storm", "snowball", 10, 12, true, "An ice storm hits where you look (up to 20 blocks): damages and slows every monster within 4 blocks."),
        CLOCKWORK_HOUNDS("Clockwork Hounds", "bone", 45, 18, true, "Summons two hounds that fight for you for 45 seconds."),
        MAGIC_MISSILE("Magic Missile", "end_rod", 2, 4, true, "Fires a beam of pure magic at the monster nearest your crosshair (up to 24 blocks). It never misses."),
        ARCANE_SHIELD("Arcane Shield", "heart_of_the_sea", 30, 12, true, "A bubble of force surrounds you for 5 seconds (a little longer every spell level): you take no damage at all."),
        BULWARK_DOME("Bulwark Dome", "shield", 40, 15, true, "Raises a dome of force 5 blocks wide around where you stand for 8 seconds (longer every spell level): monsters are pushed out, their arrows and fireballs stop at the wall, and crawlers inside take less damage."),
        MAGMA_WALK("Magma Walk", "magma_cream", 30, 10, true, "For 10 seconds you can't burn, and every monster you pass close to (2 blocks) is set on fire and scorched.");

        public final String title;
        final String model;
        public final int cooldownSeconds;
        public final int manaCost;
        public final boolean fromTome;
        public final String description;

        Spell(String title, String model, int cooldownSeconds, int manaCost, boolean fromTome, String description) {
            this.title = title;
            this.model = model;
            this.cooldownSeconds = cooldownSeconds;
            this.manaCost = manaCost;
            this.fromTome = fromTome;
            this.description = description;
        }
    }

    /** Spell level comes from how often you've cast it: a level every 10 casts, up to 10. */
    public static int spellLevel(Store.PlayerData d, Spell s) {
        return Math.min(10, 1 + d.spellCasts.getOrDefault(s.name(), 0) / 10);
    }

    /** From spell level 5 a spell costs a quarter less mana. */
    public static int manaCost(Store.PlayerData d, Spell s) {
        return spellLevel(d, s) >= 5 ? (int) Math.ceil(s.manaCost * 0.75) : s.manaCost;
    }

    public enum CrawlerClass {
        BRAWLER("Brawler", 0xE53935, Spell.GROUND_SLAM,
                List.of(Stat.add(Attributes.ATTACK_DAMAGE, 3), Stat.add(Attributes.ARMOR, 2)),
                "+3 damage with anything, fists included, and +2 armour."),
        SHARPSHOOTER("Sharpshooter", 0x66BB6A, Spell.VOLLEY,
                List.of(Stat.percent(Attributes.MOVEMENT_SPEED, 0.05)),
                "Starts with a Power II bow and 64 arrows, and is a little faster on their feet."),
        BULWARK("Bulwark", 0x42A5F5, Spell.IRON_SKIN,
                List.of(Stat.add(Attributes.MAX_HEALTH, 8), Stat.add(Attributes.ARMOR, 4), Stat.add(Attributes.ARMOR_TOUGHNESS, 2),
                        Stat.add(Attributes.KNOCKBACK_RESISTANCE, 0.4), Stat.percent(Attributes.MOVEMENT_SPEED, -0.05)),
                "+4 hearts, +4 armour, hard to knock back. Starts with an iron chestplate."),
        DUELIST("Duelist", 0xFDD835, Spell.DASH,
                List.of(Stat.percent(Attributes.ATTACK_SPEED, 0.40), Stat.percent(Attributes.MOVEMENT_SPEED, 0.12)),
                "Swings 40% faster and moves 12% faster. Starts with a Sharpness I iron sword."),
        HEXER("Hexer", 0xAB47BC, Spell.HEX_BOLT,
                List.of(),
                "Clearing a room heals you 3 hearts. Starts with harming and healing splash potions."),
        SCAVENGER("Scavenger", 0x8D6E63, Spell.SMOKE_BOMB,
                List.of(),
                "Gets double emeralds from cleared rooms and guardians. Starts with 16 emeralds.");

        public final String title;
        public final int color;
        public final Spell spell;
        final List<Stat> stats;
        public final String description;

        CrawlerClass(String title, int color, Spell spell, List<Stat> stats, String description) {
            this.title = title;
            this.color = color;
            this.spell = spell;
            this.stats = stats;
            this.description = description;
        }
    }

    public static Race race(String name) {
        for (Race r : Race.values()) if (r.name().equalsIgnoreCase(name) || r.title.equalsIgnoreCase(name)) return r;
        return null;
    }

    public static CrawlerClass crawlerClass(String name) {
        for (CrawlerClass c : CrawlerClass.values()) if (c.name().equalsIgnoreCase(name) || c.title.equalsIgnoreCase(name)) return c;
        return null;
    }

    // ---------------------------------------------------------------- the choosing menu

    private static MutableComponent option(String label, int color, String description, String command) {
        return Component.literal("[" + label + "]").withColor(color).withStyle(s -> s.withBold(true)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(description + "\nClick to choose."))));
    }

    /** Clickable chat menu. Hovering an option explains it; clicking runs the command. */
    public static void showMenu(ServerPlayer player, Run.Member m) {
        player.sendSystemMessage(Component.literal("═══ Choose who you are ═══").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.literal("Hover to read, click to pick. " + MAX_CHANGES + " changes each, on floor " + PICK_FLOOR + " only.")
                .withStyle(ChatFormatting.GRAY));
        MutableComponent races = Component.literal("Race: ").withStyle(ChatFormatting.WHITE);
        for (Race r : Race.values()) races.append(option(r.title, r.color, r.description, "/crawl race " + r.name().toLowerCase())).append(" ");
        player.sendSystemMessage(races);
        MutableComponent classes = Component.literal("Class: ").withStyle(ChatFormatting.WHITE);
        for (CrawlerClass c : CrawlerClass.values()) {
            classes.append(option(c.title, c.color, c.description + "\nSpell: " + c.spell.title + " — " + c.spell.description,
                    "/crawl class " + c.name().toLowerCase())).append(" ");
        }
        player.sendSystemMessage(classes);
        player.sendSystemMessage(Component.literal("Now: " + (m.race == null ? "no race" : m.race.title) + " " + (m.cls == null ? "/ no class" : m.cls.title)
                + " · changes left " + (MAX_CHANGES - m.raceChanges) + "/" + (MAX_CHANGES - m.classChanges))
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    // ---------------------------------------------------------------- stats and looks

    private static Identifier id(String kind, Holder<Attribute> attribute) {
        String attr = attribute.unwrapKey().map(k -> k.identifier().getPath()).orElse("x").replace('.', '_');
        return Identifier.fromNamespaceAndPath(DungeonCrawl.MOD_ID, kind + "_" + attr);
    }

    private static final List<Holder<Attribute>> TOUCHED = List.of(Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.ARMOR,
            Attributes.ARMOR_TOUGHNESS, Attributes.KNOCKBACK_RESISTANCE, Attributes.MOVEMENT_SPEED, Attributes.ATTACK_SPEED,
            Attributes.ENTITY_INTERACTION_RANGE, Attributes.STEP_HEIGHT, Attributes.SAFE_FALL_DISTANCE, Attributes.JUMP_STRENGTH,
            Attributes.SCALE);

    private static void clearModifiers(ServerPlayer player) {
        for (Holder<Attribute> a : TOUCHED) {
            AttributeInstance inst = player.getAttribute(a);
            if (inst == null) continue;
            inst.removeModifier(id("race", a));
            inst.removeModifier(id("class", a));
        }
    }

    private static void addStat(ServerPlayer player, String kind, Stat stat) {
        AttributeInstance inst = player.getAttribute(stat.attribute());
        if (inst == null) return;
        inst.removeModifier(id(kind, stat.attribute()));
        inst.addPermanentModifier(new AttributeModifier(id(kind, stat.attribute()), stat.amount(), stat.op()));
    }

    private static final List<Holder<MobEffect>> RACE_EFFECTS = List.of(MobEffects.FIRE_RESISTANCE, MobEffects.NIGHT_VISION);

    /** Puts the player's race and class on them: stats, size, title, outfit colour and permanent effects. */
    public static void apply(ServerPlayer player, Race race, CrawlerClass cls) {
        clearModifiers(player);
        if (race != null) {
            for (Stat s : race.stats) addStat(player, "race", s);
            if (race.scale != 1.0) addStat(player, "race", Stat.add(Attributes.SCALE, race.scale - 1.0));
        }
        if (cls != null) for (Stat s : cls.stats) addStat(player, "class", s);
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
        refreshEffects(player, race);
        setTeam(player, race, cls);
        if (race != null) dyeOutfit(player, race.color);
    }

    /** Race effects last forever, but milk, totems and death clear them, so they are topped up regularly. */
    public static void refreshEffects(ServerPlayer player, Race race) {
        for (Holder<MobEffect> e : RACE_EFFECTS) {
            boolean wanted = race != null && race.effects.contains(e);
            MobEffectInstance have = player.getEffect(e);
            if (wanted && (have == null || !have.isInfiniteDuration())) {
                player.addEffect(new MobEffectInstance(e, MobEffectInstance.INFINITE_DURATION, 0, true, false, true));
            } else if (!wanted && have != null && have.isInfiniteDuration()) {
                player.removeEffect(e);
            }
        }
    }

    private static void dyeOutfit(ServerPlayer player, int color) {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack worn = player.getItemBySlot(slot);
            if (worn.is(Items.LEATHER_HELMET) || worn.is(Items.LEATHER_CHESTPLATE) || worn.is(Items.LEATHER_LEGGINGS) || worn.is(Items.LEATHER_BOOTS)) {
                worn.set(DataComponents.DYED_COLOR, new DyedItemColor(color));
            }
        }
    }

    /** A scoreboard team per race and class puts a coloured title over your head and in the player list. */
    private static void setTeam(ServerPlayer player, Race race, CrawlerClass cls) {
        ServerScoreboard board = player.level().getServer().getScoreboard();
        String who = player.getScoreboardName();
        leaveTeam(player);
        if (race == null && cls == null) return;
        String name = TEAM_PREFIX + (race == null ? "x" : race.ordinal()) + "_" + (cls == null ? "x" : cls.ordinal());
        PlayerTeam team = board.getPlayerTeam(name);
        if (team == null) {
            team = board.addPlayerTeam(name);
            MutableComponent prefix = Component.literal("[");
            if (race != null) prefix.append(Component.literal(race.title).withColor(race.color));
            if (race != null && cls != null) prefix.append(" ");
            if (cls != null) prefix.append(Component.literal(cls.title).withColor(cls.color));
            prefix.append("] ");
            team.setPlayerPrefix(prefix.withStyle(ChatFormatting.GRAY));
            team.setDisplayName(Component.literal("Crawlers"));
        }
        board.addPlayerToTeam(who, team);
    }

    private static void leaveTeam(ServerPlayer player) {
        ServerScoreboard board = player.level().getServer().getScoreboard();
        PlayerTeam current = board.getPlayersTeam(player.getScoreboardName());
        if (current != null && current.getName().startsWith(TEAM_PREFIX)) board.removePlayerFromTeam(player.getScoreboardName(), current);
    }

    /** Takes off everything a race and class did. Safe to call on anyone. */
    public static void remove(ServerPlayer player) {
        clearModifiers(player);
        refreshEffects(player, null);
        leaveTeam(player);
        removeSpellItems(player);
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    public static void trail(ServerPlayer player, Race race) {
        if (race == null || race.particle == null || player.isSpectator() || player.isInvisible()) return;
        ((ServerLevel) player.level()).sendParticles(race.particle, player.getX(), player.getY() + 0.15, player.getZ(), 1, 0.2, 0.05, 0.2, 0.01);
    }

    // ---------------------------------------------------------------- class kit and spell item

    public static void giveKit(ServerPlayer player, CrawlerClass cls) {
        List<ItemStack> kit = new ArrayList<>();
        switch (cls) {
            case BRAWLER -> kit.add(new ItemStack(Items.COOKED_BEEF, 6));
            case SHARPSHOOTER -> {
                kit.add(Loot.ench(player, Items.BOW, Enchantments.POWER, 2));
                kit.add(new ItemStack(Items.ARROW, 64));
            }
            case BULWARK -> kit.add(new ItemStack(Items.IRON_CHESTPLATE));
            case DUELIST -> kit.add(Loot.ench(player, Items.IRON_SWORD, Enchantments.SHARPNESS, 1));
            case HEXER -> {
                for (int i = 0; i < 3; i++) kit.add(Loot.potion(Potions.HARMING, true));
                for (int i = 0; i < 3; i++) kit.add(Loot.potion(Potions.HEALING, true));
            }
            case SCAVENGER -> kit.add(Loot.coins(16));
        }
        for (ItemStack s : kit) Loot.give(player, ItemInfo.annotate(s));
    }

    public static ItemStack spellItem(Spell spell) {
        ItemStack stack = new ItemStack(Items.STICK);
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace(spell.model));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Spell: " + spell.title)
                .withStyle(s -> s.withItalic(false).withBold(true).withColor(ChatFormatting.LIGHT_PURPLE)));
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap(spell.description)) lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        for (String line : ItemInfo.wrap("Hold it and right-click to cast. Costs " + spell.manaCost + " mana, recharges in " + spell.cooldownSeconds + " seconds."))
            lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.DARK_GRAY)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        CompoundTag tag = new CompoundTag();
        tag.putString(SPELL_TAG, spell.name());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static Spell spellOf(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(Items.STICK)) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        String name = data.copyTag().getStringOr(SPELL_TAG, "");
        for (Spell s : Spell.values()) if (s.name().equals(name)) return s;
        return null;
    }

    public static void removeSpellItems(ServerPlayer player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (spellOf(inv.getItem(i)) != null) inv.setItem(i, ItemStack.EMPTY);
        }
    }



    // ---------------------------------------------------------------- casting

    private static final Map<String, Long> readyAt = new HashMap<>();

    private static List<Mob> monstersNear(ServerPlayer player, double radius) {
        AABB box = player.getBoundingBox().inflate(radius);
        return player.level().getEntitiesOfClass(Mob.class, box,
                m -> m.isAlive() && m.entityTags().contains(Floor.MOB_TAG) && !(m instanceof WanderingTrader));
    }

    private static final String TOME_TAG = "dungeoncrawl_tome";

    /** Screenshot tour only: teach a spell and hand over its item. */
    static void learnForDemo(ServerPlayer player, Spell spell) {
        Store.get(player.getUUID()).learnedSpells.add(spell.name());
        Loot.give(player, spellItem(spell));
    }

    public static ItemStack tome(Spell spell) {
        ItemStack stack = new ItemStack(Items.BOOK);
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("enchanted_book"));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Spell Tome: " + spell.title)
                .withStyle(st -> st.withItalic(false).withBold(true).withColor(ChatFormatting.AQUA)));
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap(spell.description)) lore.add(Component.literal(line).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GRAY)));
        for (String line : ItemInfo.wrap("Costs " + spell.manaCost + " mana. Right-click to learn it for good; you need at least " + spell.manaCost + " max mana (raise Intelligence)."))
            lore.add(Component.literal(line).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.DARK_GRAY)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        CompoundTag tag = new CompoundTag();
        tag.putString(TOME_TAG, spell.name());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static Spell tomeOf(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(Items.BOOK)) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        String name = data.copyTag().getStringOr(TOME_TAG, "");
        for (Spell s : Spell.values()) if (s.name().equals(name)) return s;
        return null;
    }

    /** Reads a tome. Like in the books, a spell can't be learned if it costs more than your maximum mana. */
    public static void learn(ServerPlayer player, ItemStack held, Spell spell, boolean inRun) {
        Store.PlayerData d = Store.get(player.getUUID());
        if (d.learnedSpells.contains(spell.name())) {
            player.sendSystemMessage(Component.literal("You already know " + spell.title + ".").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (Stats.maxMana(d) < spell.manaCost) {
            player.sendSystemMessage(Component.literal("The tome's words slide right off your brain. " + spell.title + " needs " + spell.manaCost
                    + " max mana and you have " + (int) Stats.maxMana(d) + ". Put points into Intelligence and try again.").withStyle(ChatFormatting.RED));
            return;
        }
        held.shrink(1);
        d.learnedSpells.add(spell.name());
        Announcer.say(player, "You learned " + spell.title + ". Please don't set yourself on fire with it.");
        player.sendSystemMessage(Component.literal(spell.description).withStyle(ChatFormatting.GRAY));
        if (inRun) Loot.give(player, spellItem(spell));
        else player.sendSystemMessage(Component.literal("Its spell item appears in your inventory whenever you enter the dungeon.").withStyle(ChatFormatting.GRAY));
        Announcer.sound(player, SoundEvents.ENCHANTMENT_TABLE_USE, 1.0f);
    }

    /** Hands out spell items for your class spell and every learned spell. */
    public static void giveSpells(ServerPlayer player, CrawlerClass cls) {
        removeSpellItems(player);
        if (cls != null) Loot.give(player, spellItem(cls.spell));
        Store.PlayerData d = Store.get(player.getUUID());
        for (Spell s : Spell.values()) if (s.fromTome && d.learnedSpells.contains(s.name())) Loot.give(player, spellItem(s));
    }

    private static Vec3 lookTarget(ServerPlayer player, double range) {
        ServerLevel level = (ServerLevel) player.level();
        Vec3 at = player.getEyePosition();
        Vec3 step = player.getLookAngle().scale(0.5);
        for (int i = 0; i < range * 2; i++) {
            Vec3 next = at.add(step);
            if (!level.getBlockState(net.minecraft.core.BlockPos.containing(next)).isAir()) break;
            at = next;
        }
        return at;
    }

    /**
     * Where Blink Step lands: straight ahead along the floor you're standing on (looking up or down
     * doesn't matter), as far as you can go up to the range, stopping before walls. Every spot checked
     * needs solid ground below and room for your whole body, so you can never end up inside a wall, in
     * the void or under a ceiling. Returns null if there's no room at all.
     */
    static Vec3 blinkTarget(ServerPlayer player, double range) {
        ServerLevel level = (ServerLevel) player.level();
        double yaw = Math.toRadians(player.getYRot());
        double dx = -Math.sin(yaw), dz = Math.cos(yaw);
        double y = Math.floor(player.getY() + 0.01);
        int height = (int) Math.ceil(player.getBbHeight());
        Vec3 best = null;
        for (double d = 1; d <= range; d += 0.5) {
            double x = player.getX() + dx * d, z = player.getZ() + dz * d;
            net.minecraft.core.BlockPos feet = net.minecraft.core.BlockPos.containing(x, y, z);
            boolean clear = true;
            for (int h = 0; h < Math.max(2, height); h++) {
                if (!level.getBlockState(feet.above(h)).getCollisionShape(level, feet.above(h)).isEmpty()) clear = false;
            }
            if (!clear) break;
            if (level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty()) continue;
            best = new Vec3(feet.getX() + 0.5, y, feet.getZ() + 0.5);
        }
        return best;
    }

    /** Clockwork Hounds currently out, with the tick they vanish. */
    private static final Map<UUID, Long> hounds = new HashMap<>();
    public static final String SUMMON_TAG = "dungeoncrawl_summon";

    // ---------------------------------------------------------------- Arcane Shield

    private static final Map<java.util.UUID, Long> shieldUntil = new HashMap<>();

    /** Seconds of Arcane Shield at a spell level: 5 at level 1, half a second more each level. */
    public static double shieldSeconds(int spellLevel) {
        return 5 + 0.5 * (spellLevel - 1);
    }

    public static boolean shielded(ServerPlayer player) {
        Long until = shieldUntil.get(player.getUUID());
        return until != null && player.level().getServer().getTickCount() < until;
    }

    /** Called when a shielded player would be hurt: the hit is blocked with a flash. */
    public static void shieldBlocked(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, player.getX(), player.getY() + 1, player.getZ(), 8, 0.4, 0.6, 0.4, 0.1);
        level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 0.6f, 1.6f);
    }

    private static void tickShields(net.minecraft.server.MinecraftServer server) {
        if (shieldUntil.isEmpty()) return;
        long now = server.getTickCount();
        shieldUntil.entrySet().removeIf(e -> {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null || now >= e.getValue()) {
                if (p != null) {
                    p.sendSystemMessage(Component.literal("Your Arcane Shield fades.").withStyle(ChatFormatting.AQUA), true);
                    ((ServerLevel) p.level()).playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.8f, 1.2f);
                }
                return true;
            }
            if (now % 3 == 0) {
                ServerLevel level = (ServerLevel) p.level();
                double a = (now % 40) / 40.0 * Math.PI * 2;
                for (int i = 0; i < 4; i++) {
                    double ang = a + i * Math.PI / 2;
                    level.sendParticles(ParticleTypes.END_ROD, p.getX() + Math.cos(ang) * 0.9, p.getY() + 0.2 + (now % 20) / 10.0, p.getZ() + Math.sin(ang) * 0.9, 1, 0, 0, 0, 0);
                }
            }
            return false;
        });
    }

    // ---------------------------------------------------------------- Magic Missile

    /** The monster closest to where you're aiming, within range and in plain sight. */
    public static Mob missileTarget(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Mob best = null;
        double bestScore = Double.MAX_VALUE;
        for (Mob m : monstersNear(player, range)) {
            Vec3 to = m.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist > range || dist < 0.1) continue;
            double angle = Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(look))));
            if (angle > Math.toRadians(20)) continue;
            if (!player.hasLineOfSight(m)) continue;
            double score = angle * 10 + dist * 0.05;
            if (score < bestScore) {
                bestScore = score;
                best = m;
            }
        }
        return best;
    }

    /** A Bulwark Dome standing in the world. */
    record Dome(ServerLevel level, Vec3 centre, long until) {}

    static final double DOME_RADIUS = 5;
    private static final List<Dome> domes = new java.util.ArrayList<>();

    static double domeSeconds(int spellLevel) {
        return 8 + 0.5 * (spellLevel - 1);
    }

    /** True if a dome is up around this point. */
    public static boolean insideDome(ServerLevel level, Vec3 at) {
        for (Dome d : domes) if (d.level == level && d.centre.distanceTo(at) < DOME_RADIUS) return true;
        return false;
    }

    private static void tickDomes(net.minecraft.server.MinecraftServer server) {
        if (domes.isEmpty()) return;
        long now = server.getTickCount();
        domes.removeIf(d -> now >= d.until);
        for (Dome d : domes) {
            ServerLevel level = d.level;
            AABB box = new AABB(d.centre, d.centre).inflate(DOME_RADIUS + 1);
            // Monsters inside are shoved back out through the wall.
            for (Mob m : level.getEntitiesOfClass(Mob.class, box, x -> x.isAlive() && x.entityTags().contains(Floor.MOB_TAG) && !(x instanceof WanderingTrader))) {
                Vec3 off = m.position().subtract(d.centre);
                Vec3 flat = new Vec3(off.x, 0, off.z);
                if (flat.length() >= DOME_RADIUS) continue;
                Vec3 away = flat.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : flat.normalize();
                m.push(away.x * 0.5, 0.1, away.z * 0.5);
                if (m.getTarget() != null && m.getTarget().position().distanceTo(d.centre) < DOME_RADIUS) m.getNavigation().stop();
            }
            // Monsters' arrows, fireballs and the like stop at the wall.
            for (net.minecraft.world.entity.projectile.Projectile pr : level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class, box,
                    x -> x.isAlive() && !(x.getOwner() instanceof ServerPlayer) && x.position().distanceTo(d.centre) < DOME_RADIUS + 0.5)) {
                level.sendParticles(ParticleTypes.ENCHANTED_HIT, pr.getX(), pr.getY(), pr.getZ(), 6, 0.1, 0.1, 0.1, 0.1);
                pr.discard();
            }
            // Crawlers inside are toughened.
            for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, box, x -> x.isAlive() && !x.isSpectator() && x.position().distanceTo(d.centre) < DOME_RADIUS)) {
                p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 25, 1, true, false, true));
            }
            if (now % 10 == 0) {
                // The shell: a ring of sparkles at a few heights.
                for (int i = 0; i < 24; i++) {
                    double a = Math.PI * 2 * i / 24;
                    for (double h : new double[]{0.2, 2.0, 3.6}) {
                        double r = Math.sqrt(Math.max(0, DOME_RADIUS * DOME_RADIUS - h * h));
                        level.sendParticles(ParticleTypes.END_ROD, d.centre.x + Math.cos(a) * r, d.centre.y + h, d.centre.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
                    }
                }
                level.sendParticles(ParticleTypes.END_ROD, d.centre.x, d.centre.y + DOME_RADIUS, d.centre.z, 3, 0.4, 0, 0.4, 0);
            }
        }
    }

    private static final Map<java.util.UUID, Long> magmaUntil = new HashMap<>();
    private static int magmaPulse;

    public static boolean magmaWalking(ServerPlayer player) {
        Long until = magmaUntil.get(player.getUUID());
        return until != null && player.level().getServer().getTickCount() < until;
    }

    private static void tickMagma(net.minecraft.server.MinecraftServer server) {
        if (magmaUntil.isEmpty()) return;
        long now = server.getTickCount();
        magmaUntil.entrySet().removeIf(e -> now >= e.getValue());
        if (++magmaPulse % 5 != 0) return;
        for (java.util.UUID id : magmaUntil.keySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive()) continue;
            ServerLevel level = (ServerLevel) p.level();
            Store.PlayerData d = Store.get(id);
            Run r = DungeonCrawl.runOf(id);
            Run.Member mem = r == null ? null : r.members.get(id);
            float dmg = (float) ((1 + (mem == null ? 1 : mem.floor) * 0.3) * (1 + 0.08 * (spellLevel(d, Spell.MAGMA_WALK) - 1)) * Stats.spellPower(d));
            for (Mob m : monstersNear(p, 2)) {
                m.igniteForSeconds(4);
                m.hurtServer(level, p.damageSources().indirectMagic(p, p), dmg);
            }
            level.sendParticles(ParticleTypes.FLAME, p.getX(), p.getY() + 0.1, p.getZ(), 6, 0.5, 0.05, 0.5, 0.01);
            level.sendParticles(ParticleTypes.LAVA, p.getX(), p.getY() + 0.1, p.getZ(), 1, 0.3, 0, 0.3, 0);
        }
    }

    public static void clearDomes() {
        magmaUntil.clear();
        domes.clear();
    }

    public static void tick(net.minecraft.server.MinecraftServer server) {
        tickShields(server);
        tickDomes(server);
        tickMagma(server);
        if (hounds.isEmpty()) return;
        long now = server.getTickCount();
        ServerLevel level = server.getLevel(DungeonCrawl.DUNGEON);
        hounds.entrySet().removeIf(e -> {
            net.minecraft.world.entity.Entity hound = level == null ? null : level.getEntity(e.getKey());
            if (hound == null || !hound.isAlive()) return true;
            if (now >= e.getValue()) {
                ((ServerLevel) hound.level()).sendParticles(ParticleTypes.POOF, hound.getX(), hound.getY() + 0.5, hound.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
                hound.discard();
                return true;
            }
            if (hound instanceof Mob m && (m.getTarget() == null || !m.getTarget().isAlive())) {
                List<Mob> near = hound.level().getEntitiesOfClass(Mob.class, hound.getBoundingBox().inflate(12),
                        x -> x.isAlive() && x.entityTags().contains(Floor.MOB_TAG) && !(x instanceof WanderingTrader));
                if (!near.isEmpty()) m.setTarget(near.get(0));
            }
            return false;
        });
    }

    /** Casts the spell if there's enough mana and it has recharged. Returns true if it went off. */
    public static boolean cast(ServerPlayer player, Run.Member member, Spell spell) {
        ServerLevel level = (ServerLevel) player.level();
        Store.PlayerData d = Store.get(player.getUUID());
        int floor = member.floor;
        long now = level.getServer().getTickCount();
        long ready = readyAt.getOrDefault(player.getUUID() + spell.name(), 0L);
        if (now < ready) {
            player.sendSystemMessage(Component.literal(spell.title + " recharges in " + ((ready - now + 19) / 20) + "s")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        int cost = manaCost(d, spell);
        if (member.mana < cost) {
            player.sendSystemMessage(Component.literal("Not enough mana for " + spell.title + ": it costs " + cost + ", you have " + (int) member.mana + ".")
                    .withStyle(ChatFormatting.AQUA), true);
            return false;
        }
        double mult = (1 + 0.08 * (spellLevel(d, spell) - 1)) * Stats.spellPower(d);
        float power = (float) ((5 + floor) * mult);
        switch (spell) {
            case GROUND_SLAM -> {
                for (Mob m : monstersNear(player, 4)) {
                    m.hurtServer(level, player.damageSources().playerAttack(player), power);
                    Vec3 away = m.position().subtract(player.position()).normalize();
                    m.push(away.x * 1.2, 0.45, away.z * 1.2);
                }
                level.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.2, player.getZ(), 6, 1.8, 0.1, 1.8, 0);
                level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6f, 1.4f);
            }
            case VOLLEY -> {
                for (int i = -2; i <= 2; i++) {
                    Arrow arrow = new Arrow(level, player, new ItemStack(Items.ARROW), null);
                    arrow.shootFromRotation(player, player.getXRot(), player.getYRot() + i * 8f, 0f, 2.6f, 1f);
                    arrow.setBaseDamage((2.0 + floor * 0.3) * mult);
                    arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
                    level.addFreshEntity(arrow);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1f, 0.9f);
            }
            case IRON_SKIN -> {
                player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 160, 1));
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 160, 1));
                for (Mob m : monstersNear(player, 10)) m.setTarget(player);
                level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5f, 1.2f);
            }
            case DASH -> {
                Vec3 look = player.getLookAngle();
                player.setDeltaMovement(look.x * 1.8, 0.25, look.z * 1.8);
                player.connection.send(new ClientboundSetEntityMotionPacket(player));
                player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20, 4, false, false, false));
                level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.5, player.getZ(), 10, 0.3, 0.3, 0.3, 0.02);
                level.playSound(null, player.blockPosition(), SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.8f, 1.2f);
            }
            case HEX_BOLT -> {
                Vec3 at = player.getEyePosition();
                Vec3 step = player.getLookAngle().scale(0.5);
                Mob hit = null;
                List<Mob> near = monstersNear(player, 17);
                for (int i = 0; i < 32 && hit == null; i++) {
                    at = at.add(step);
                    if (!level.getBlockState(net.minecraft.core.BlockPos.containing(at)).isAir()) break;
                    level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                    for (Mob m : near) {
                        if (m.getBoundingBox().inflate(0.4).contains(at)) {
                            hit = m;
                            break;
                        }
                    }
                }
                if (hit != null) {
                    hit.hurtServer(level, player.damageSources().indirectMagic(player, player), power);
                    hit.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
                    level.sendParticles(ParticleTypes.ENCHANTED_HIT, hit.getX(), hit.getY() + 1, hit.getZ(), 12, 0.3, 0.5, 0.3, 0.1);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.8f, 1.5f);
            }
            case SMOKE_BOMB -> {
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 120, 0));
                player.addEffect(new MobEffectInstance(MobEffects.SPEED, 120, 1));
                for (Mob m : monstersNear(player, 12)) if (m.getTarget() == player) m.setTarget(null);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1, player.getZ(), 30, 0.8, 0.8, 0.8, 0.02);
                level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.8f, 1.0f);
            }
            case MENDING -> {
                float heal = (float) (6 * mult);
                for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, player.getBoundingBox().inflate(8), p -> p.isAlive() && !p.isSpectator())) {
                    p.heal(heal);
                    level.sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 1.8, p.getZ(), 4, 0.4, 0.3, 0.4, 0);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 1.2f);
            }
            case BLINK_STEP -> {
                Vec3 to = blinkTarget(player, 12);
                if (to == null) {
                    player.sendSystemMessage(Component.literal("No room to blink that way.").withStyle(ChatFormatting.GRAY), true);
                    return false;
                }
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(), 20, 0.3, 0.6, 0.3, 0.05);
                player.teleportTo(to.x, to.y, to.z);
                level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.2f);
            }
            case LANTERN -> {
                for (Mob m : monstersNear(player, 32)) m.addEffect(new MobEffectInstance(MobEffects.GLOWING, (int) (400 * mult), 0));
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1200, 0, false, false, true));
                level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.6f, 1.6f);
            }
            case DREAD -> {
                for (Mob m : monstersNear(player, 7)) {
                    Vec3 away = m.position().subtract(player.position()).normalize();
                    m.push(away.x * 1.5, 0.3, away.z * 1.5);
                    m.setTarget(null);
                    m.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, (int) (100 * mult), 1));
                    m.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, (int) (100 * mult), 0));
                }
                level.sendParticles(ParticleTypes.SCULK_SOUL, player.getX(), player.getY() + 1, player.getZ(), 20, 2.5, 0.5, 2.5, 0.02);
                level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 0.5f, 1.6f);
            }
            case FROST_STORM -> {
                Vec3 at = lookTarget(player, 20);
                AABB box = new AABB(at, at).inflate(4);
                for (Mob m : level.getEntitiesOfClass(Mob.class, box, x -> x.isAlive() && x.entityTags().contains(Floor.MOB_TAG) && !(x instanceof WanderingTrader))) {
                    m.hurtServer(level, player.damageSources().indirectMagic(player, player), power);
                    m.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 2));
                }
                level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 1.5, at.z, 80, 3, 1.5, 3, 0.05);
                level.playSound(null, net.minecraft.core.BlockPos.containing(at), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1f, 0.6f);
            }
            case CLOCKWORK_HOUNDS -> {
                for (int i = 0; i < 2; i++) {
                    net.minecraft.world.entity.animal.wolf.Wolf wolf = net.minecraft.world.entity.EntityTypes.WOLF.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                    if (wolf == null) continue;
                    wolf.snapTo(player.getX() + (i == 0 ? 1 : -1), player.getY(), player.getZ(), player.getYRot(), 0);
                    wolf.tame(player);
                    AttributeInstance hp = wolf.getAttribute(Attributes.MAX_HEALTH);
                    if (hp != null) hp.setBaseValue(20 + 6 * floor);
                    AttributeInstance dmg = wolf.getAttribute(Attributes.ATTACK_DAMAGE);
                    if (dmg != null) dmg.setBaseValue((3 + floor) * mult);
                    wolf.setHealth(wolf.getMaxHealth());
                    wolf.setCustomName(Component.literal("Clockwork Hound").withStyle(ChatFormatting.GOLD));
                    wolf.addTag(SUMMON_TAG);
                    level.addFreshEntity(wolf);
                    hounds.put(wolf.getUUID(), now + 900);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.WOLF_SHAKE, SoundSource.PLAYERS, 1f, 1.4f);
            }
            case MAGIC_MISSILE -> {
                Mob target = missileTarget(player, 24);
                Vec3 from = player.getEyePosition().add(player.getLookAngle().scale(0.6)).add(0, -0.2, 0);
                Vec3 to;
                if (target != null) {
                    to = target.getBoundingBox().getCenter();
                } else {
                    to = player.getEyePosition();
                    Vec3 step = player.getLookAngle().scale(0.5);
                    for (int i = 0; i < 48; i++) {
                        Vec3 n = to.add(step);
                        if (!level.getBlockState(net.minecraft.core.BlockPos.containing(n)).isAir()) break;
                        to = n;
                    }
                }
                Vec3 line = to.subtract(from);
                int points = Math.max(2, (int) (line.length() * 4));
                for (int i = 0; i <= points; i++) {
                    Vec3 p = from.add(line.scale(i / (double) points));
                    level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                    if (i % 2 == 0) level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0);
                }
                if (target != null) {
                    target.hurtServer(level, player.damageSources().indirectMagic(player, player), power * 1.2f);
                    level.sendParticles(ParticleTypes.END_ROD, to.x, to.y, to.z, 20, 0.2, 0.3, 0.2, 0.12);
                    level.sendParticles(ParticleTypes.ENCHANTED_HIT, to.x, to.y, to.z, 15, 0.3, 0.4, 0.3, 0.15);
                } else {
                    player.sendSystemMessage(Component.literal("No monster in sight. The missile fizzles into the wall.").withStyle(ChatFormatting.GRAY), true);
                }
                level.playSound(null, player.blockPosition(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 0.9f, 1.8f);
            }
            case MAGMA_WALK -> {
                magmaUntil.put(player.getUUID(), now + 200);
                player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 200, 0));
                player.sendSystemMessage(Component.literal("Magma Walk: 10 seconds. Get close to them.").withStyle(ChatFormatting.GOLD), true);
                level.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.8f, 0.8f);
            }
            case BULWARK_DOME -> {
                double secs = domeSeconds(spellLevel(d, spell));
                domes.add(new Dome(level, player.position(), now + Math.round(secs * 20)));
                player.sendSystemMessage(Component.literal("Bulwark Dome: up for " + (secs % 1 == 0 ? (int) secs + "" : secs + "") + " seconds. Stay inside it.")
                        .withStyle(ChatFormatting.AQUA), true);
                level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 1f, 0.6f);
                level.playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8f, 1.2f);
            }
            case ARCANE_SHIELD -> {
                double secs = shieldSeconds(spellLevel(d, spell));
                shieldUntil.put(player.getUUID(), now + Math.round(secs * 20));
                player.sendSystemMessage(Component.literal("Arcane Shield: no damage for " + (secs % 1 == 0 ? (int) secs + "" : secs + "") + " seconds.")
                        .withStyle(ChatFormatting.AQUA), true);
                level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1, player.getZ(), 40, 0.7, 0.9, 0.7, 0.05);
                level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.6f);
            }
        }
        member.mana -= cost;
        readyAt.put(player.getUUID() + spell.name(), now + spell.cooldownSeconds * 20L);
        ItemStack held = player.getMainHandItem();
        if (spellOf(held) == spell) player.getCooldowns().addCooldown(held, spell.cooldownSeconds * 20);
        int before = spellLevel(d, spell);
        d.spellCasts.merge(spell.name(), 1, Integer::sum);
        int after = spellLevel(d, spell);
        if (after > before) {
            Announcer.say(player, spell.title + " is now level " + after + "." + (after == 5 ? " It costs a quarter less mana from now on." : " A little stronger. Try not to let it go to your head."));
        }
        Achievement.grant(player, Achievement.FIRST_SPELL);
        return true;
    }
}
