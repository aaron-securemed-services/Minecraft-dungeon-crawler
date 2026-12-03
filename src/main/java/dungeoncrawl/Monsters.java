package dungeoncrawl;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.phys.AABB;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Custom monsters defined in JSON. The built-in ones ship in the mod (dungeoncrawl/monsters.json);
 * players can add their own by dropping .json files into config/dungeoncrawl/monsters/ — no rebuild
 * needed. See MONSTERS.md for the format and step-by-step instructions.
 */
public final class Monsters {
    private Monsters() {}

    public static final String ABILITY_TAG = "dc_ability:";

    public static final class Def {
        public String id;
        public String name;
        public String base = "minecraft:zombie";
        public int minFloor = 1;
        public int maxFloor = 18;
        public List<String> themes = new ArrayList<>();
        public int weight = 10;
        public double scale = 1.0;
        public double health = 1.0;
        public double damage = 1.0;
        public double speed = 1.0;
        public Map<String, String> equipment = new LinkedHashMap<>();
        public String armorColor;
        public List<String> effects = new ArrayList<>();
        public List<String> abilities = new ArrayList<>();
        public List<Drop> drops = new ArrayList<>();
        public String color = "#ffffff";
        public String description = "";
        transient EntityType<?> type;
    }

    public static final class Drop {
        public String item;
        public int count = 1;
        public double chance = 1.0;
    }

    private static final List<Def> defs = new ArrayList<>();
    private static final Gson GSON = new Gson();

    public static List<Def> all() {
        return defs;
    }

    /** Reads the built-in monsters and every file in config/dungeoncrawl/monsters/. */
    public static void load() {
        defs.clear();
        try (InputStream in = Monsters.class.getResourceAsStream("/dungeoncrawl/monsters.json")) {
            if (in != null) read(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)), "built-in");
        } catch (Exception e) {
            DungeonCrawl.LOG.error("Could not read the built-in monsters", e);
        }
        Path dir = FabricLoader.getInstance().getConfigDir().resolve("dungeoncrawl").resolve("monsters");
        try {
            Files.createDirectories(dir);
            Path readme = dir.resolve("README.txt");
            if (!Files.exists(readme)) {
                Files.writeString(readme, "Put your own monster .json files in this folder. They load when the world starts.\n"
                        + "See MONSTERS.md in the Dungeon Crawl repository for the format and examples.\n", StandardCharsets.UTF_8);
            }
            try (Stream<Path> files = Files.list(dir)) {
                for (Path f : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                    try {
                        read(JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)), f.getFileName().toString());
                    } catch (Exception e) {
                        DungeonCrawl.LOG.error("Could not read monster file {}: {}", f, e.getMessage());
                    }
                }
            }
        } catch (Exception e) {
            DungeonCrawl.LOG.warn("Could not read {}", dir, e);
        }
        DungeonCrawl.LOG.info("Loaded {} custom monsters", defs.size());
    }

    private static void read(JsonElement json, String source) {
        List<JsonElement> list = new ArrayList<>();
        if (json.isJsonArray()) json.getAsJsonArray().forEach(list::add);
        else list.add(json);
        for (JsonElement e : list) {
            Def def = GSON.fromJson(e, Def.class);
            if (def.id == null || def.name == null) {
                DungeonCrawl.LOG.warn("A monster in {} has no id or name; skipped", source);
                continue;
            }
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(def.base));
            if (type == null) {
                DungeonCrawl.LOG.warn("Monster {} in {}: unknown base '{}'; skipped", def.id, source, def.base);
                continue;
            }
            def.type = type;
            defs.removeIf(d -> d.id.equals(def.id));
            defs.add(def);
        }
    }

    /** A weighted pick among the monsters allowed on this floor and theme, or null if none are. */
    public static Def pick(int floor, String theme, RandomSource rng) {
        List<Def> ok = new ArrayList<>();
        int total = 0;
        for (Def d : defs) {
            if (floor < d.minFloor || floor > d.maxFloor) continue;
            if (!d.themes.isEmpty() && d.themes.stream().noneMatch(t -> t.equalsIgnoreCase(theme))) continue;
            ok.add(d);
            total += Math.max(1, d.weight);
        }
        if (ok.isEmpty()) return null;
        int r = rng.nextInt(total);
        for (Def d : ok) {
            r -= Math.max(1, d.weight);
            if (r < 0) return d;
        }
        return ok.get(0);
    }

    public static Mob create(Def def, ServerLevel level) {
        Entity e = def.type.create(level, EntitySpawnReason.EVENT);
        if (e instanceof Mob mob) return mob;
        if (e != null) e.discard();
        return null;
    }

    private static Holder<MobEffect> effect(String id) {
        return BuiltInRegistries.MOB_EFFECT.get(Identifier.parse(id)).map(h -> (Holder<MobEffect>) h).orElse(null);
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
    }

    /** Applies a definition to a freshly made mob, after the floor's own scaling. */
    public static void apply(Mob mob, Def def) {
        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(hp.getBaseValue() * def.health);
        AttributeInstance dmg = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmg != null) dmg.setBaseValue(dmg.getBaseValue() * def.damage);
        AttributeInstance spd = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spd != null) spd.setBaseValue(spd.getBaseValue() * def.speed);
        AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
        if (scale != null && def.scale != 1.0) scale.setBaseValue(def.scale);
        for (Map.Entry<String, String> e : def.equipment.entrySet()) {
            EquipmentSlot slot = switch (e.getKey().toLowerCase()) {
                case "mainhand" -> EquipmentSlot.MAINHAND;
                case "offhand" -> EquipmentSlot.OFFHAND;
                case "head" -> EquipmentSlot.HEAD;
                case "chest" -> EquipmentSlot.CHEST;
                case "legs" -> EquipmentSlot.LEGS;
                case "feet" -> EquipmentSlot.FEET;
                default -> null;
            };
            Item it = item(e.getValue());
            if (slot == null || it == null) continue;
            ItemStack stack = new ItemStack(it);
            if (def.armorColor != null) {
                try {
                    stack.set(DataComponents.DYED_COLOR, new DyedItemColor(Integer.parseInt(def.armorColor.replace("#", ""), 16)));
                } catch (NumberFormatException ignored) {
                }
            }
            mob.setItemSlot(slot, stack);
            mob.setDropChance(slot, 0f);
        }
        for (String id : def.effects) {
            Holder<MobEffect> eff = effect(id);
            if (eff != null) mob.addEffect(new MobEffectInstance(eff, MobEffectInstance.INFINITE_DURATION, 0, false, false));
        }
        for (String a : def.abilities) mob.addTag(ABILITY_TAG + a.toLowerCase());
        mob.addTag("dc_monster:" + def.id);
        mob.setHealth(mob.getMaxHealth());
    }

    public static int color(Def def) {
        try {
            return Integer.parseInt(def.color.replace("#", ""), 16);
        } catch (NumberFormatException e) {
            return 0xffffff;
        }
    }

    public static Def defOf(Entity e) {
        for (String t : e.entityTags()) {
            if (!t.startsWith("dc_monster:")) continue;
            String id = t.substring("dc_monster:".length());
            for (Def d : defs) if (d.id.equals(id)) return d;
        }
        return null;
    }

    // ---------------------------------------------------------------- abilities

    /** A monster with an on-hit ability just hurt a player. */
    public static void onHit(LivingEntity attacker, LivingEntity victim) {
        if (!(victim instanceof ServerPlayer)) return;
        var tags = attacker.entityTags();
        if (tags.contains(ABILITY_TAG + "poison")) victim.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0));
        if (tags.contains(ABILITY_TAG + "burn")) victim.setRemainingFireTicks(Math.max(victim.getRemainingFireTicks(), 60));
        if (tags.contains(ABILITY_TAG + "slow")) victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
        if (tags.contains(ABILITY_TAG + "weaken")) victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));
    }

    /** A monster died: death abilities and extra drops. */
    public static void onDeath(LivingEntity mob, ServerLevel level, int floor, RandomSource rng) {
        Def def = defOf(mob);
        if (def != null) {
            for (Drop d : def.drops) {
                Item it = d.item == null ? null : item(d.item);
                if (it != null && rng.nextDouble() < d.chance) mob.spawnAtLocation(level, new ItemStack(it, Math.max(1, d.count)));
            }
        }
        if (mob.entityTags().contains(ABILITY_TAG + "explode_on_death")) {
            for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(mob.position(), mob.position()).inflate(3))) {
                if (p.isSpectator() || p.isCreative()) continue;
                p.hurtServer(level, level.damageSources().explosion(mob, mob), 3 + floor);
            }
            level.sendParticles(ParticleTypes.EXPLOSION, mob.getX(), mob.getY() + 0.5, mob.getZ(), 3, 0.5, 0.5, 0.5, 0);
            level.playSound(null, mob.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.8f, 1.2f);
        }
    }

    /** Summoners call in helpers every so often while they're fighting someone. Helpers don't count toward the room. */
    public static void tickSummoner(Mob mob, ServerLevel level, int age) {
        if (!mob.entityTags().contains(ABILITY_TAG + "summoner") || mob.getTarget() == null || age % 200 != 0) return;
        for (int i = 0; i < 2; i++) {
            Mob minion = net.minecraft.world.entity.EntityTypes.CAVE_SPIDER.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (minion == null) continue;
            minion.snapTo(mob.getX() + (i == 0 ? 1 : -1), mob.getY(), mob.getZ(), 0, 0);
            minion.addTag(Floor.MOB_TAG);
            for (String t : mob.entityTags()) if (t.startsWith(Floor.GEN_PREFIX)) minion.addTag(t);
            minion.addTag("dc_minion");
            minion.setCustomName(Component.literal("Minion").withStyle(ChatFormatting.GRAY));
            level.addFreshEntity(minion);
            minion.setTarget(mob.getTarget());
        }
        level.sendParticles(ParticleTypes.SCULK_SOUL, mob.getX(), mob.getY() + 1, mob.getZ(), 10, 0.5, 0.5, 0.5, 0.02);
    }
}
