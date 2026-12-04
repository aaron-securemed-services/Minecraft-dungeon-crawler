package dungeoncrawl;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Party companions. Each crawler can bring up to two, named and dressed however they like:
 * - a Fighter: a player-shaped companion (a mannequin) that walks with you and fights monsters with a
 *   sword. Its skin can be a texture from the mod or a resource pack, or a Minecraft player's skin.
 * - a Cat: a tame cat that follows you and casts a bolt of magic at nearby monsters.
 * Companions can't be hurt, appear only inside the dungeon, and follow you between floors.
 */
public final class Companions {
    private Companions() {}

    public static final int MAX = 2;
    public static final String TAG = "dungeoncrawl_companion";
    public static final List<String> TYPES = List.of("fighter", "cat", "raptor");

    private static final class Live {
        final UUID owner;
        final Store.CompanionDef def;
        UUID entity;
        int attackCooldown;
        int stuck;

        Live(UUID owner, Store.CompanionDef def) {
            this.owner = owner;
            this.def = def;
        }
    }

    private static final List<Live> live = new ArrayList<>();

    // ---------------------------------------------------------------- the party roster

    public static String add(ServerPlayer player, String type, String name) {
        type = type.toLowerCase();
        if (!TYPES.contains(type)) return "Companions are a fighter, a cat or a raptor.";
        if (type.equals("raptor") && Store.get(player.getUUID()).deepestFloor < 2)
            return "Raptors hatch once you've reached floor 2. Get there first, then try again.";
        if (name.isBlank() || name.length() > 24) return "Give your companion a name of 1 to 24 characters.";
        Store.PlayerData d = Store.get(player.getUUID());
        if (d.companions.size() >= MAX) return "You already have " + MAX + " companions. Remove one first.";
        for (Store.CompanionDef c : d.companions) if (c.name.equalsIgnoreCase(name)) return "You already have a companion called " + name + ".";
        Store.CompanionDef c = new Store.CompanionDef();
        c.type = type;
        c.name = name;
        c.skin = "";
        d.companions.add(c);
        respawnFor(player);
        return null;
    }

    public static String remove(ServerPlayer player, String name) {
        Store.PlayerData d = Store.get(player.getUUID());
        boolean removed = d.companions.removeIf(c -> c.name.equalsIgnoreCase(name));
        if (!removed) return "You don't have a companion called " + name + ".";
        respawnFor(player);
        return null;
    }

    /**
     * Skin formats: "" for the default look; "player:<Minecraft name>" for that player's skin;
     * "texture:<name>" for assets/dungeoncrawl/textures/entity/companion/<name>.png (from the mod or a
     * resource pack); "texture:<namespace>:<path>" for any texture; for a cat, a cat variant such as
     * "persian" or "black", or "<namespace>:<variant>" for one added by a data pack.
     */
    public static String setSkin(ServerPlayer player, String name, String skin) {
        Store.PlayerData d = Store.get(player.getUUID());
        for (Store.CompanionDef c : d.companions) {
            if (!c.name.equalsIgnoreCase(name)) continue;
            c.skin = skin.equalsIgnoreCase("default") ? "" : skin;
            respawnFor(player);
            return null;
        }
        return "You don't have a companion called " + name + ".";
    }

    // ---------------------------------------------------------------- spawning

    /** Takes away this player's companions and, if they're crawling, brings them back fresh. */
    public static void respawnFor(ServerPlayer player) {
        despawnFor(player.getUUID(), player.level().getServer());
        Run r = DungeonCrawl.runOf(player.getUUID());
        Run.Member m = r == null ? null : r.members.get(player.getUUID());
        if (m == null || m.ghost || !player.isAlive() || !player.level().dimension().equals(DungeonCrawl.DUNGEON)) return;
        for (Store.CompanionDef def : Store.get(player.getUUID()).companions) {
            Live l = new Live(player.getUUID(), def);
            live.add(l);
            spawn(player, l, m.floor);
        }
    }

    public static void despawnFor(UUID owner, MinecraftServer server) {
        ServerLevel level = server.getLevel(DungeonCrawl.DUNGEON);
        for (Iterator<Live> it = live.iterator(); it.hasNext(); ) {
            Live l = it.next();
            if (!l.owner.equals(owner)) continue;
            Entity e = level == null || l.entity == null ? null : level.getEntity(l.entity);
            if (e != null) e.discard();
            it.remove();
        }
    }

    public static void clear() {
        live.clear();
    }

    private static void spawn(ServerPlayer owner, Live l, int floor) {
        ServerLevel level = (ServerLevel) owner.level();
        Vec3 at = owner.position();
        Entity e = l.def.type.equals("cat") ? makeCat(owner, l.def, level)
                : l.def.type.equals("raptor") ? makeRaptor(level, floor) : makeFighter(owner, l.def, level, floor);
        if (e == null) return;
        e.snapTo(at.x + 1, at.y, at.z + 1, owner.getYRot(), 0);
        e.addTag(TAG);
        e.addTag(TAG + ":" + owner.getUUID());
        e.setPermanentlyInvulnerable(true);
        e.setCustomName(Component.literal(l.def.name).withStyle(ChatFormatting.AQUA));
        e.setCustomNameVisible(true);
        l.entity = e.getUUID();
        level.addFreshEntity(e);
    }

    private static Entity makeCat(ServerPlayer owner, Store.CompanionDef def, ServerLevel level) {
        Cat cat = EntityTypes.CAT.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (cat == null) return null;
        cat.tame(owner);
        cat.setPersistenceRequired();
        if (!def.skin.isEmpty()) {
            Identifier id = def.skin.contains(":") ? Identifier.parse(def.skin) : Identifier.withDefaultNamespace(def.skin);
            level.registryAccess().lookupOrThrow(Registries.CAT_VARIANT).get(ResourceKey.create(Registries.CAT_VARIANT, id))
                    .ifPresent(v -> cat.setComponent(DataComponents.CAT_VARIANT, v));
        }
        return cat;
    }

    /** A raptor chick that grows with every floor: knee-high on floor 2, pony-sized from floor 7. */
    static double raptorSize(int floor) {
        return Math.min(1.8, 0.6 + 0.2 * Math.max(0, floor - 1));
    }

    private static Entity makeRaptor(ServerLevel level, int floor) {
        net.minecraft.world.entity.animal.chicken.Chicken c = EntityTypes.CHICKEN.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (c == null) return null;
        c.setPersistenceRequired();
        Wilds.clearGoals(c);
        var scale = c.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
        if (scale != null) scale.setBaseValue(raptorSize(floor));
        var speed = c.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(0.32);
        return c;
    }

    private static Entity makeFighter(ServerPlayer owner, Store.CompanionDef def, ServerLevel level, int floor) {
        Mannequin m = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (m == null) return null;
        m.setComponent(DataComponents.PROFILE, profileFor(def.skin));
        hideDescription(m);
        ItemStack sword = new ItemStack(floor >= 12 ? Items.NETHERITE_SWORD : floor >= 6 ? Items.DIAMOND_SWORD : Items.IRON_SWORD);
        m.setItemSlot(EquipmentSlot.MAINHAND, sword);
        return m;
    }

    static ResolvableProfile profileFor(String skin) {
        JsonObject json = new JsonObject();
        if (skin.startsWith("player:")) {
            json.addProperty("name", skin.substring("player:".length()));
        } else {
            String tex = skin.startsWith("texture:") ? skin.substring("texture:".length()) : "fighter";
            if (!tex.contains(":")) tex = DungeonCrawl.MOD_ID + ":entity/companion/" + tex;
            json.addProperty("texture", tex);
        }
        return ResolvableProfile.CODEC.parse(JsonOps.INSTANCE, json).result().orElse(ResolvableProfile.createUnresolved("Steve"));
    }

    /** Mannequins show a small "NPC" line under their name; companions don't need it. */
    @SuppressWarnings("unchecked")
    private static void hideDescription(Mannequin m) {
        try {
            Field f = Mannequin.class.getDeclaredField("DATA_DESCRIPTION");
            f.setAccessible(true);
            m.getEntityData().set((EntityDataAccessor<Optional<Component>>) f.get(null), Optional.empty());
        } catch (ReflectiveOperationException | ClassCastException e) {
            DungeonCrawl.LOG.debug("Could not hide the mannequin description", e);
        }
    }

    // ---------------------------------------------------------------- behaviour

    private static List<Mob> monstersNear(ServerLevel level, Vec3 at, double r) {
        return level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(r),
                x -> x.isAlive() && x.entityTags().contains(Floor.MOB_TAG) && !(x instanceof WanderingTrader));
    }

    private static boolean open(ServerLevel level, BlockPos feet) {
        return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                && !level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty();
    }

    public static void tick(MinecraftServer server) {
        if (live.isEmpty()) return;
        ServerLevel level = server.getLevel(DungeonCrawl.DUNGEON);
        if (level == null) return;
        for (Iterator<Live> it = live.iterator(); it.hasNext(); ) {
            Live l = it.next();
            ServerPlayer owner = server.getPlayerList().getPlayer(l.owner);
            Run r = DungeonCrawl.runOf(l.owner);
            Run.Member m = r == null ? null : r.members.get(l.owner);
            Entity e = l.entity == null ? null : level.getEntity(l.entity);
            if (owner == null || m == null || m.ghost || !owner.isAlive() || owner.level() != level) {
                if (e != null) e.discard();
                it.remove();
                continue;
            }
            if (e == null || e.isRemoved()) {
                spawn(owner, l, m.floor);
                continue;
            }
            // Too far behind (new floor, stuck in a corridor): catch up.
            if (e.position().distanceTo(owner.position()) > 20 || l.stuck > 60) {
                e.teleportTo(owner.getX() + 1, owner.getY(), owner.getZ() + 1);
                l.stuck = 0;
                continue;
            }
            if (l.attackCooldown > 0) l.attackCooldown--;
            // Name tags right in front of the camera fill the screen, so hide them up close.
            double near = e.position().distanceTo(owner.position());
            e.setCustomNameVisible(near > 2.0);
            // Never stand inside the owner: step aside.
            if (near < 1.2) {
                Vec3 away = e.position().subtract(owner.position());
                away = away.horizontalDistanceSqr() < 1e-4 ? new Vec3(1, 0, 0) : new Vec3(away.x, 0, away.z).normalize();
                Vec3 to = e.position().add(away.scale(0.3));
                if (open(level, BlockPos.containing(to.x, Math.floor(e.getY() + 0.01), to.z))) e.teleportTo(to.x, Math.floor(e.getY() + 0.01), to.z);
            }
            if (e instanceof Mannequin fighter) tickFighter(level, owner, m, fighter, l);
            else if (e instanceof Cat cat) tickCat(level, owner, m, cat, l);
            else if (e instanceof net.minecraft.world.entity.animal.chicken.Chicken raptor) tickRaptor(level, owner, m, raptor, l);
        }
    }

    private static void face(LivingEntity e, Vec3 target) {
        Vec3 d = target.subtract(e.position());
        float yaw = (float) (Math.toDegrees(Math.atan2(-d.x, d.z)));
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
    }

    /** Walks toward the nearest monster (or back to its owner) and swings at anything in reach. */
    private static void tickFighter(ServerLevel level, ServerPlayer owner, Run.Member m, Mannequin f, Live l) {
        Mob target = null;
        double best = 10;
        for (Mob mob : monstersNear(level, f.position(), 10)) {
            double dist = mob.position().distanceTo(f.position());
            if (dist < best && mob.position().distanceTo(owner.position()) < 16) {
                best = dist;
                target = mob;
            }
        }
        Vec3 goal = target != null ? target.position() : owner.position();
        double stopAt = target != null ? 1.6 : 2.5;
        double dist = goal.distanceTo(f.position());
        face(f, goal);
        if (target != null && dist <= 2.4) {
            if (l.attackCooldown == 0) {
                f.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
                float damage = 4 + 1.5f * m.floor;
                target.hurtServer(level, level.damageSources().playerAttack(owner), damage);
                Vec3 push = target.position().subtract(f.position()).normalize();
                target.push(push.x * 0.4, 0.1, push.z * 0.4);
                l.attackCooldown = 14;
            }
            return;
        }
        if (dist <= stopAt) return;
        Vec3 dir = goal.subtract(f.position());
        dir = new Vec3(dir.x, 0, dir.z).normalize();
        double speed = 0.3;
        Vec3 next = f.position().add(dir.scale(speed));
        BlockPos feet = BlockPos.containing(next.x, Math.floor(f.getY() + 0.01), next.z);
        if (open(level, feet)) {
            f.teleportTo(next.x, Math.floor(f.getY() + 0.01), next.z);
            l.stuck = 0;
        } else if (open(level, feet.above())) {
            f.teleportTo(next.x, feet.getY() + 1, next.z);
        } else {
            l.stuck++;
        }
    }

    /** Runs with its owner, and bites any monster that gets close. Grows a size each floor. */
    private static void tickRaptor(ServerLevel level, ServerPlayer owner, Run.Member m, net.minecraft.world.entity.animal.chicken.Chicken raptor, Live l) {
        var scale = raptor.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
        if (scale != null && scale.getBaseValue() != raptorSize(m.floor)) scale.setBaseValue(raptorSize(m.floor));
        Mob target = null;
        double best = 10;
        for (Mob mob : monstersNear(level, raptor.position(), 10)) {
            double dist = mob.position().distanceTo(raptor.position());
            if (dist < best && mob.position().distanceTo(owner.position()) < 16) {
                best = dist;
                target = mob;
            }
        }
        if (target == null) {
            if (raptor.tickCount % 10 == 0 && raptor.position().distanceTo(owner.position()) > 3) raptor.getNavigation().moveTo(owner, 1.4);
            return;
        }
        face(raptor, target.position());
        double reach = raptor.getBbWidth() * 0.6 + target.getBbWidth() * 0.5 + 0.9;
        if (best <= reach) {
            if (l.attackCooldown == 0) {
                target.hurtServer(level, level.damageSources().playerAttack(owner), 3 + 1.2f * m.floor);
                level.playSound(null, raptor.blockPosition(), SoundEvents.PARROT_IMITATE_RAVAGER, SoundSource.NEUTRAL, 0.6f, 1.8f);
                l.attackCooldown = 16;
            }
        } else if (raptor.tickCount % 8 == 0) {
            raptor.getNavigation().moveTo(target, 1.6);
        }
    }

    /** Follows like any tame cat, and every few seconds zaps the nearest monster with a bolt of magic. */
    private static void tickCat(ServerLevel level, ServerPlayer owner, Run.Member m, Cat cat, Live l) {
        if (cat.isOrderedToSit()) cat.setOrderedToSit(false);
        if (l.attackCooldown > 0) return;
        Mob target = null;
        double best = 10;
        for (Mob mob : monstersNear(level, cat.position(), 10)) {
            double dist = mob.position().distanceTo(cat.position());
            if (dist < best) {
                best = dist;
                target = mob;
            }
        }
        if (target == null) return;
        Vec3 from = cat.position().add(0, 0.5, 0);
        Vec3 to = target.position().add(0, target.getBbHeight() / 2, 0);
        Vec3 step = to.subtract(from).normalize().scale(0.5);
        Vec3 at = from;
        for (int i = 0; i < 24 && at.distanceTo(to) > 0.5; i++) {
            at = at.add(step);
            level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
        target.hurtServer(level, level.damageSources().indirectMagic(cat, owner), 3 + m.floor);
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, to.x, to.y, to.z, 8, 0.3, 0.3, 0.3, 0.1);
        level.playSound(null, cat.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.NEUTRAL, 0.5f, 1.8f);
        l.attackCooldown = 60;
    }

    /** Companions left in the world from an earlier session have no owner to follow: tidy them away. */
    public static void onEntityLoad(Entity e) {
        if (!e.entityTags().contains(TAG)) return;
        for (Live l : live) if (e.getUUID().equals(l.entity)) return;
        e.discard();
    }

    public static int count(UUID owner) {
        int n = 0;
        for (Live l : live) if (l.owner.equals(owner) && l.entity != null) n++;
        return n;
    }

    public static Entity entityOf(UUID owner, String name, MinecraftServer server) {
        ServerLevel level = server.getLevel(DungeonCrawl.DUNGEON);
        for (Live l : live) {
            if (l.owner.equals(owner) && l.def.name.equalsIgnoreCase(name) && level != null && l.entity != null) return level.getEntity(l.entity);
        }
        return null;
    }
}
