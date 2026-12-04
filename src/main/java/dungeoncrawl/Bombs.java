package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Throwable bombs, crafted from parts that monsters drop (or bought from the Quartermaster).
 * Throwing and blowing things up trains the Explosives Handling skill, which makes bombs hit harder
 * and hurt you less.
 */
public final class Bombs {
    private Bombs() {}

    private static final String TAG = "dungeoncrawl_bomb";

    public enum Bomb {
        LOBBER("Lobber Bomb", "fire_charge", 0xFF8A3D, "Throw it (right-click). Bursts on impact and hurts every monster within 3 blocks."),
        SMOKE("Smoke Curtain", "firework_star", 0xB0B7C3, "Throw it. Makes a cloud for 8 seconds: monsters inside can't see you, slow down and lose track of you."),
        FIRE_JUG("Fire Jug", "honey_bottle", 0xFF5722, "Throw it. A small blast, then the ground burns for a few seconds and sets monsters on fire."),
        STICKY("Sticky Lobber", "slime_ball", 0x8BC34A, "Throw it at a monster. It sticks, and 2 seconds later it blows up on them."),
        FUSE_STICK("Fuse Stick", "tnt", 0xE53935, "Throw it and get back. After a 3-second fuse it makes a big blast (5 blocks). It can hurt you too."),
        CHUM("Chum Bomb", "cod", 0xC0504D, "Throw it. A cloud of bait: for 8 seconds every monster within 10 blocks forgets you and goes for the bait. Sharks love it.");

        public final String title;
        final String model;
        final int color;
        public final String description;

        Bomb(String title, String model, int color, String description) {
            this.title = title;
            this.model = model;
            this.color = color;
            this.description = description;
        }
    }

    public static ItemStack item(Bomb bomb, int count) {
        ItemStack stack = new ItemStack(Items.SNOWBALL, count);
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace(bomb.model));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(bomb.title).withStyle(s -> s.withItalic(false).withBold(true)).withColor(bomb.color));
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap(bomb.description)) lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        lore.add(Component.literal("Stronger with Explosives Handling.").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.DARK_GRAY)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG, bomb.name());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static Bomb typeOf(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(Items.SNOWBALL)) return null;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        String name = data.copyTag().getStringOr(TAG, "");
        for (Bomb b : Bomb.values()) if (b.name().equals(name)) return b;
        return null;
    }

    /** Crafted bombs come out of the recipe with slightly different text; swap them for the real thing so they stack. */
    public static void normalize(ServerPlayer player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            Bomb b = typeOf(s);
            if (b == null) continue;
            ItemStack canon = item(b, s.getCount());
            if (!ItemStack.isSameItemSameComponents(s, canon)) inv.setItem(i, canon);
        }
    }

    // ---------------------------------------------------------------- parts, recipes and shop

    public static final List<String> RECIPES = List.of("lobber_bomb", "smoke_curtain", "fire_jug", "sticky_lobber", "fuse_stick", "chum_bomb");

    public static List<ResourceKey<Recipe<?>>> recipeKeys() {
        List<ResourceKey<Recipe<?>>> keys = new ArrayList<>();
        for (String r : RECIPES) keys.add(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(DungeonCrawl.MOD_ID, r)));
        return keys;
    }

    /** A bomb part some monsters drop. */
    public static ItemStack randomPart(net.minecraft.util.RandomSource rng) {
        int r = rng.nextInt(100);
        if (r < 30) return new ItemStack(Items.GUNPOWDER, 1 + rng.nextInt(2));
        if (r < 52) return new ItemStack(Items.IRON_NUGGET, 2 + rng.nextInt(3));
        if (r < 68) return new ItemStack(Items.STRING, 1 + rng.nextInt(2));
        if (r < 84) return new ItemStack(Items.COAL, 1 + rng.nextInt(2));
        if (r < 92) return new ItemStack(Items.PAPER, 2);
        if (r < 97) return new ItemStack(Items.GLASS_BOTTLE, 1);
        return new ItemStack(Items.SLIME_BALL, 1);
    }

    private static MerchantOffer offer(int price, ItemStack result) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, price), result, 9999, 0, 0f);
    }

    public static List<MerchantOffer> shopOffers(int floor) {
        MerchantOffers offers = new MerchantOffers();
        offers.add(offer(3, new ItemStack(Items.GUNPOWDER, 4)));
        offers.add(offer(2, new ItemStack(Items.IRON_NUGGET, 6)));
        offers.add(offer(2, new ItemStack(Items.STRING, 4)));
        offers.add(offer(2, new ItemStack(Items.COAL, 4)));
        offers.add(offer(1, new ItemStack(Items.PAPER, 4)));
        offers.add(offer(1, new ItemStack(Items.GLASS_BOTTLE, 2)));
        offers.add(offer(4, new ItemStack(Items.SLIME_BALL, 2)));
        offers.add(offer(6, item(Bomb.LOBBER, 2)));
        offers.add(offer(5, item(Bomb.SMOKE, 2)));
        if (floor >= 3) offers.add(offer(6, item(Bomb.FIRE_JUG, 1)));
        if (floor >= 5) offers.add(offer(8, item(Bomb.STICKY, 1)));
        if (floor >= 7) offers.add(offer(12, item(Bomb.FUSE_STICK, 1)));
        if (floor >= 4) offers.add(offer(5, item(Bomb.CHUM, 2)));
        return offers;
    }

    // ---------------------------------------------------------------- throwing and blowing up

    private static final class Live {
        final Bomb bomb;
        final UUID thrower;
        final int floor;
        final int skill;
        Entity projectile;
        Vec3 pos;
        int timer;
        UUID stuckTo;
        int stage; // 0 flying, 1 waiting (fuse or stuck), 2 lingering cloud
        int lingering;
        double power = 1;

        Live(Bomb bomb, UUID thrower, int floor, int skill, Entity projectile) {
            this.bomb = bomb;
            this.thrower = thrower;
            this.floor = floor;
            this.skill = skill;
            this.projectile = projectile;
            this.pos = projectile.position();
        }
    }

    private static final List<Live> live = new ArrayList<>();

    public static void throwBomb(ServerPlayer player, ItemStack held, Bomb bomb, int floor) {
        ServerLevel level = (ServerLevel) player.level();
        Store.PlayerData d = Store.get(player.getUUID());
        ItemStack shown = item(bomb, 1);
        Snowball ball = new Snowball(level, player, shown);
        ball.shootFromRotation(player, player.getXRot(), player.getYRot(), 0f, bomb == Bomb.FUSE_STICK ? 1.0f : 1.3f, 1f);
        level.addFreshEntity(ball);
        if (!player.isCreative()) held.shrink(1);
        Live l = new Live(bomb, player.getUUID(), floor, d.explosivesLevel(), ball);
        l.power = Workshop.bombMultiplier(d);
        live.add(l);
        level.playSound(null, player.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.6f, 0.6f);
        train(player, 1);
    }

    /** Explosives Handling experience. */
    public static void train(ServerPlayer player, int xp) {
        Store.PlayerData d = Store.get(player.getUUID());
        int before = d.explosivesLevel();
        d.explosivesXp += xp;
        int after = d.explosivesLevel();
        if (after > before) {
            Announcer.say(player, "Explosives Handling is now level " + after + ". Your bombs hit harder and you flinch less. Your eyebrows are not coming back.");
            Announcer.sound(player, SoundEvents.PLAYER_LEVELUP, 1.8f);
            if (after >= 5) Achievement.grant(player, Achievement.DEMOLITIONS);
        }
    }

    public static void tick(MinecraftServer server) {
        if (live.isEmpty()) return;
        ServerLevel level = server.getLevel(DungeonCrawl.DUNGEON);
        if (level == null) {
            live.clear();
            return;
        }
        for (Iterator<Live> it = live.iterator(); it.hasNext(); ) {
            Live b = it.next();
            ServerPlayer thrower = server.getPlayerList().getPlayer(b.thrower);
            switch (b.stage) {
                case 0 -> {
                    if (b.projectile != null && !b.projectile.isRemoved()) {
                        b.pos = b.projectile.position();
                        if (b.bomb == Bomb.FUSE_STICK) level.sendParticles(ParticleTypes.SMOKE, b.pos.x, b.pos.y, b.pos.z, 1, 0, 0, 0, 0);
                        if (b.projectile.tickCount > 200) b.projectile.discard();
                        continue;
                    }
                    // Landed.
                    switch (b.bomb) {
                        case LOBBER -> {
                            blast(level, thrower, b, 3.0, 6);
                            it.remove();
                        }
                        case SMOKE, CHUM -> {
                            b.stage = 2;
                            b.lingering = 160;
                            level.playSound(null, net.minecraft.core.BlockPos.containing(b.pos), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1f, 0.6f);
                        }
                        case FIRE_JUG -> {
                            blast(level, thrower, b, 2.5, 3);
                            b.stage = 2;
                            b.lingering = 100 + 10 * b.skill;
                            level.playSound(null, net.minecraft.core.BlockPos.containing(b.pos), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1f, 0.8f);
                        }
                        case STICKY -> {
                            List<Mob> near = monsters(level, b.pos, 1.8);
                            if (!near.isEmpty()) b.stuckTo = near.get(0).getUUID();
                            b.stage = 1;
                            b.timer = 40;
                            level.playSound(null, net.minecraft.core.BlockPos.containing(b.pos), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1f, 1f);
                        }
                        case FUSE_STICK -> {
                            ItemEntity lit = new ItemEntity(level, b.pos.x, b.pos.y, b.pos.z, item(Bomb.FUSE_STICK, 1));
                            lit.setNeverPickUp();
                            lit.setDeltaMovement(Vec3.ZERO);
                            level.addFreshEntity(lit);
                            b.projectile = lit;
                            b.stage = 1;
                            b.timer = 60;
                            level.playSound(null, net.minecraft.core.BlockPos.containing(b.pos), SoundEvents.TNT_PRIMED, SoundSource.PLAYERS, 1f, 1f);
                        }
                    }
                }
                case 1 -> {
                    if (b.stuckTo != null) {
                        Entity target = level.getEntity(b.stuckTo);
                        if (target != null && target.isAlive()) b.pos = target.position().add(0, target.getBbHeight() / 2, 0);
                    } else if (b.projectile != null && !b.projectile.isRemoved()) {
                        b.pos = b.projectile.position();
                    }
                    level.sendParticles(ParticleTypes.SMOKE, b.pos.x, b.pos.y + 0.3, b.pos.z, 2, 0.05, 0.05, 0.05, 0.01);
                    if (--b.timer > 0) continue;
                    if (b.projectile != null) b.projectile.discard();
                    if (b.bomb == Bomb.FUSE_STICK) blast(level, thrower, b, 5.0, 14);
                    else blast(level, thrower, b, 2.5, 10);
                    it.remove();
                }
                case 2 -> {
                    if (--b.lingering <= 0) {
                        it.remove();
                        continue;
                    }
                    if (b.bomb == Bomb.CHUM) {
                        // Every tick, or monsters would pick their target again between checks.
                        for (Mob m : monsters(level, b.pos, 10.0)) {
                            m.setTarget(null);
                            if (b.lingering % 10 == 0) m.getNavigation().moveTo(b.pos.x, b.pos.y, b.pos.z, 1.2);
                        }
                    }
                    if (b.lingering % 5 != 0) continue;
                    double r = b.bomb == Bomb.SMOKE ? 4.0 : b.bomb == Bomb.CHUM ? 10.0 : 3.5;
                    if (b.bomb == Bomb.CHUM) {
                        level.sendParticles(ParticleTypes.FALLING_LAVA, b.pos.x, b.pos.y + 0.6, b.pos.z, 6, 0.6, 0.3, 0.6, 0);
                        level.sendParticles(ParticleTypes.BUBBLE, b.pos.x, b.pos.y + 0.4, b.pos.z, 8, 0.8, 0.3, 0.8, 0.02);
                    } else if (b.bomb == Bomb.SMOKE) {
                        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, b.pos.x, b.pos.y + 0.5, b.pos.z, 12, r * 0.6, 0.8, r * 0.6, 0.005);
                        for (Mob m : monsters(level, b.pos, r)) {
                            m.setTarget(null);
                            m.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
                            m.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1));
                        }
                    } else {
                        level.sendParticles(ParticleTypes.FLAME, b.pos.x, b.pos.y + 0.2, b.pos.z, 10, r * 0.5, 0.1, r * 0.5, 0.01);
                        for (Mob m : monsters(level, b.pos, r)) m.setRemainingFireTicks(Math.max(m.getRemainingFireTicks(), 80));
                    }
                }
            }
        }
    }

    private static List<Mob> monsters(ServerLevel level, Vec3 at, double r) {
        return level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(r),
                m -> m.isAlive() && m.entityTags().contains(Floor.MOB_TAG) && !(m instanceof WanderingTrader) && m.position().distanceTo(at) <= r + 0.5);
    }

    /** Damage to every monster in range, less further out. The thrower gets hurt too if they stand too close. */
    private static void blast(ServerLevel level, ServerPlayer thrower, Live b, double radius, double baseDamage) {
        double r = radius * (1 + 0.03 * (b.skill - 1));
        double damage = baseDamage * (1 + 0.25 * (b.floor - 1)) * (1 + 0.1 * (b.skill - 1)) * b.power;
        for (Mob m : monsters(level, b.pos, r)) {
            double dist = m.position().distanceTo(b.pos);
            float amount = (float) (damage * (1 - 0.5 * Math.min(1, dist / r)));
            if (thrower != null) m.hurtServer(level, level.damageSources().explosion(thrower, thrower), amount);
            else m.hurtServer(level, level.damageSources().generic(), amount);
            Vec3 away = m.position().subtract(b.pos).normalize();
            m.push(away.x * 0.8, 0.35, away.z * 0.8);
        }
        if (thrower != null && thrower.isAlive() && thrower.level() == level && !thrower.isCreative()) {
            double dist = thrower.position().distanceTo(b.pos);
            if (dist <= r) {
                double selfShare = Math.max(0.05, 0.4 * (1 - 0.06 * (b.skill - 1)));
                float amount = (float) (baseDamage * (1 - 0.5 * dist / r) * selfShare);
                thrower.hurtServer(level, level.damageSources().explosion(thrower, thrower), amount);
            }
        }
        level.sendParticles(radius >= 4 ? ParticleTypes.EXPLOSION_EMITTER : ParticleTypes.EXPLOSION, b.pos.x, b.pos.y, b.pos.z, radius >= 4 ? 1 : 3, 0.5, 0.5, 0.5, 0);
        level.playSound(null, net.minecraft.core.BlockPos.containing(b.pos), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, radius >= 4 ? 1.6f : 0.9f, 1.1f);
    }

    public static void clear() {
        live.clear();
    }
}
