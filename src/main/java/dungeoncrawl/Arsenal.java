package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Magic weapons: items that do something of their own on right-click, paid for with mana.
 * The first is the Hexbore, a magic shotgun that fires a spread of hex pellets.
 */
public final class Arsenal {
    private Arsenal() {}

    private static final String TAG = "dungeoncrawl_weapon";

    public enum Weapon {
        HEXBORE("Hexbore", "crossbow", 0xB388FF, 3, 24,
                "Right-click to fire a blast of 7 hex pellets in a cone (up to 12 blocks). Hits hardest up close and knocks monsters back. Costs 3 mana a shot.");

        public final String title;
        final String model;
        final int color;
        public final int manaCost;
        public final int cooldownTicks;
        public final String description;

        Weapon(String title, String model, int color, int manaCost, int cooldownTicks, String description) {
            this.title = title;
            this.model = model;
            this.color = color;
            this.manaCost = manaCost;
            this.cooldownTicks = cooldownTicks;
            this.description = description;
        }
    }

    public static ItemStack item(Weapon weapon) {
        ItemStack stack = new ItemStack(Items.WARPED_FUNGUS_ON_A_STICK);
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace(weapon.model));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(weapon.title).withStyle(s -> s.withItalic(false).withBold(true)).withColor(weapon.color));
        stack.remove(DataComponents.MAX_DAMAGE);
        stack.remove(DataComponents.DAMAGE);
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap(weapon.description)) lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        lore.add(Component.literal("Stronger on deeper floors and with more spell power.").withStyle(s -> s.withItalic(false).withColor(ChatFormatting.DARK_GRAY)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG, weapon.name());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static Weapon typeOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        String name = data.copyTag().getStringOr(TAG, "");
        for (Weapon w : Weapon.values()) if (w.name().equals(name)) return w;
        return null;
    }

    /** Damage of one pellet at a distance, before spell power: falls off from full at 3 blocks to a third at 12. */
    static float pelletDamage(int floor, double distance) {
        double base = 1.5 + floor * 0.5;
        double falloff = distance <= 3 ? 1.0 : Math.max(0.33, 1.0 - (distance - 3) / 13.5);
        return (float) (base * falloff);
    }

    /** Fires the weapon if there's mana and it's ready. Returns the number of pellets that hit a monster, or -1 if it didn't fire. */
    public static int fire(ServerPlayer player, Run.Member member, ItemStack held, Weapon weapon) {
        ServerLevel level = (ServerLevel) player.level();
        if (player.getCooldowns().isOnCooldown(held)) return -1;
        if (member.mana < weapon.manaCost) {
            player.sendSystemMessage(Component.literal("Not enough mana for the " + weapon.title + ": a shot costs " + weapon.manaCost + ", you have " + (int) member.mana + ".")
                    .withStyle(ChatFormatting.AQUA), true);
            return -1;
        }
        double power = Stats.spellPower(Store.get(player.getUUID()));
        List<Mob> near = level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(13),
                m -> m.isAlive() && m.entityTags().contains(Floor.MOB_TAG) && !(m instanceof WanderingTrader));
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 up = Math.abs(look.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = look.cross(up).normalize();
        Vec3 upish = right.cross(look).normalize();
        int hits = 0;
        java.util.Map<Mob, Float> damage = new java.util.LinkedHashMap<>();
        // One pellet straight ahead, six round it in a ring about 9 degrees out.
        for (int i = 0; i < 7; i++) {
            Vec3 dir = look;
            if (i > 0) {
                double a = Math.PI * 2 * i / 6 + player.getRandom().nextDouble() * 0.4;
                double spread = 0.16;
                dir = look.add(right.scale(Math.cos(a) * spread)).add(upish.scale(Math.sin(a) * spread)).normalize();
            }
            Vec3 at = eye;
            Vec3 step = dir.scale(0.5);
            for (int s = 0; s < 24; s++) {
                at = at.add(step);
                if (!level.getBlockState(BlockPos.containing(at)).getCollisionShape(level, BlockPos.containing(at)).isEmpty()) break;
                if (s % 2 == 1) level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                Mob hit = null;
                for (Mob m : near) if (m.isAlive() && m.getBoundingBox().inflate(0.3).contains(at)) { hit = m; break; }
                if (hit != null) {
                    // Pellets add up and land as one hit, so a monster's hurt-flash doesn't swallow them.
                    damage.merge(hit, (float) (pelletDamage(member.floor, s * 0.5 + 0.5) * power), Float::sum);
                    level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 4, 0.1, 0.1, 0.1, 0.1);
                    hits++;
                    break;
                }
            }
        }
        for (var e : damage.entrySet()) {
            e.getKey().hurtServer(level, player.damageSources().indirectMagic(player, player), e.getValue());
            e.getKey().push(look.x * 0.6, 0.2, look.z * 0.6);
        }
        level.sendParticles(ParticleTypes.SMOKE, eye.x + look.x, eye.y + look.y - 0.2, eye.z + look.z, 6, 0.1, 0.1, 0.1, 0.02);
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.5f, 1.8f);
        level.playSound(null, player.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 0.6f, 0.7f);
        player.push(-look.x * 0.25, 0, -look.z * 0.25);
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
        member.mana -= weapon.manaCost;
        player.getCooldowns().addCooldown(held, weapon.cooldownTicks);
        return hits;
    }
}
