package dungeoncrawl;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Your personal space in the safe rooms: a locker that keeps gear between floors, deaths and runs, opened
 * from the barrel in any start or safe room. Bought from the Quartermaster as a deed you right-click.
 * The bedroll makes you respawn in the last safe room you visited.
 */
public final class Locker {
    private Locker() {}

    private static final String DEED_TAG = "dungeoncrawl_locker";
    private static final String BEDROLL_TAG = "dungeoncrawl_bedroll";
    static final int[] SIZES = {0, 9, 27, 54};

    private static final Map<UUID, SimpleContainer> open = new HashMap<>();
    private static MinecraftServer server;

    public static void init(MinecraftServer s) {
        server = s;
        open.clear();
        Store.beforeSave = Locker::flushAll;
    }

    public static ItemStack deed(int level) {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace(level == 1 ? "barrel" : "ender_chest"));
        String name = level == 1 ? "Locker Deed (9 slots)" : "Locker Upgrade (" + SIZES[level] + " slots)";
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(s -> s.withItalic(false).withBold(true).withColor(ChatFormatting.GOLD)));
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap((level == 1 ? "Gives you a personal locker" : "Makes your locker bigger")
                + ". Installs itself as soon as you buy it. Open it at the barrel in any start or safe room. "
                + "What you put in stays there between floors, deaths and runs."))
            lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        CompoundTag tag = new CompoundTag();
        tag.putInt(DEED_TAG, level);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static ItemStack bedroll() {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("red_bed"));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Bedroll").withStyle(s -> s.withItalic(false).withBold(true).withColor(ChatFormatting.GOLD)));
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap("Unpacks itself as soon as you buy it. From then on you respawn in the last start or safe room you walked through, instead of at the start of the floor."))
            lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(BEDROLL_TAG, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    /**
     * Anything bought for your personal space installs itself as soon as it's in your inventory, so it
     * never takes up a slot. If you already have it, the emeralds are refunded.
     */
    public static void autoInstall(ServerPlayer player) {
        var inv = player.getInventory();
        Store.PlayerData d = Store.get(player.getUUID());
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (data == null || !stack.is(Items.PAPER)) continue;
            CompoundTag tag = data.copyTag();
            int refund = 0;
            if (tag.contains(DEED_TAG)) {
                int level = Math.max(1, Math.min(3, tag.getIntOr(DEED_TAG, 1)));
                if (SIZES[level] > d.lockerSize) {
                    flush(player.getUUID());
                    open.remove(player.getUUID());
                    d.lockerSize = SIZES[level];
                    Announcer.say(player, "Locker installed: " + d.lockerSize + " slots. Open it at the barrel in any start or safe room.");
                    Announcer.sound(player, SoundEvents.CHEST_OPEN, 1f);
                } else {
                    refund = DEED_PRICES[level];
                }
            } else if (tag.contains(BEDROLL_TAG)) {
                if (!d.bedroll) {
                    d.bedroll = true;
                    Announcer.say(player, "Bedroll unpacked in your personal space. You'll wake up in the last safe room you walked through.");
                } else {
                    refund = BEDROLL_PRICE;
                }
            } else if (Workshop.tableOf(stack) != null) {
                refund = Workshop.install(player, Workshop.tableOf(stack));
            } else if (Alchemy.isKit(stack)) {
                if (!d.alchemy) {
                    d.alchemy = true;
                    Announcer.say(player, "Alchemy Table set up in your personal space. Use the brewing stand in any start or safe room.");
                } else {
                    refund = Alchemy.KIT_PRICE;
                }
            } else {
                continue;
            }
            int count = stack.getCount();
            inv.setItem(i, ItemStack.EMPTY);
            if (refund > 0) {
                Loot.give(player, Loot.coins(refund * count));
                Announcer.info(player, "You already have that, so the Quartermaster gave you your " + refund * count + " emeralds back.");
            }
        }
    }

    static final int[] DEED_PRICES = {0, 15, 40, 90};
    static final int BEDROLL_PRICE = 20;

    /** Handles right-clicking a deed or bedroll. Returns true if the item was one of ours. */
    public static boolean use(ServerPlayer player, ItemStack held) {
        CustomData data = held.get(DataComponents.CUSTOM_DATA);
        if (data == null || !held.is(Items.PAPER)) return false;
        CompoundTag tag = data.copyTag();
        Store.PlayerData d = Store.get(player.getUUID());
        if (tag.contains(BEDROLL_TAG)) {
            if (d.bedroll) {
                player.sendSystemMessage(Component.literal("You already have a bedroll.").withStyle(ChatFormatting.GRAY));
                return true;
            }
            held.shrink(1);
            d.bedroll = true;
            Announcer.say(player, "Bedroll unpacked. You'll now wake up in the last safe room you walked through. Comfort is relative.");
            return true;
        }
        if (!tag.contains(DEED_TAG)) return false;
        int level = tag.getIntOr(DEED_TAG, 1);
        int current = 0;
        for (int i = 0; i < SIZES.length; i++) if (SIZES[i] == d.lockerSize) current = i;
        if (level <= current) {
            player.sendSystemMessage(Component.literal("Your locker is already that big.").withStyle(ChatFormatting.GRAY));
            return true;
        }
        if (level > current + 1) {
            player.sendSystemMessage(Component.literal("Buy the smaller locker first.").withStyle(ChatFormatting.RED));
            return true;
        }
        held.shrink(1);
        flush(player.getUUID());
        open.remove(player.getUUID());
        d.lockerSize = SIZES[level];
        Announcer.say(player, "Your locker now holds " + d.lockerSize + " stacks. Open it at the barrel in any start or safe room.");
        Announcer.sound(player, SoundEvents.CHEST_OPEN, 1f);
        return true;
    }

    private static RegistryOps<JsonElement> ops() {
        return RegistryOps.create(JsonOps.INSTANCE, server.registryAccess());
    }

    private static SimpleContainer container(UUID id) {
        return open.computeIfAbsent(id, k -> {
            Store.PlayerData d = Store.get(k);
            SimpleContainer c = new SimpleContainer(Math.max(9, d.lockerSize));
            for (int i = 0; i < d.locker.size() && i < c.getContainerSize(); i++) {
                String saved = d.locker.get(i);
                if (saved == null || saved.isEmpty()) continue;
                try {
                    ItemStack.CODEC.parse(ops(), JsonParser.parseString(saved)).result().ifPresent(st -> c.setItem(k == null ? 0 : indexOf(c, st), st));
                } catch (Exception e) {
                    DungeonCrawl.LOG.warn("Could not read a locker item for {}", k, e);
                }
            }
            return c;
        });
    }

    private static int indexOf(SimpleContainer c, ItemStack ignored) {
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).isEmpty()) return i;
        return 0;
    }

    private static void flush(UUID id) {
        SimpleContainer c = open.get(id);
        if (c == null || server == null) return;
        List<String> out = new ArrayList<>();
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack st = c.getItem(i);
            if (st.isEmpty()) continue;
            ItemStack.CODEC.encodeStart(ops(), st).result().ifPresent(j -> out.add(j.toString()));
        }
        Store.get(id).locker = out;
    }

    static void flushAll() {
        for (UUID id : open.keySet()) flush(id);
    }

    /** Opens the player's locker, if they own one. */
    public static void openFor(ServerPlayer player) {
        Store.PlayerData d = Store.get(player.getUUID());
        if (d.lockerSize <= 0) {
            Announcer.info(player, "You don't have a locker yet. The Quartermaster sells a Locker Deed for 15 emeralds.");
            return;
        }
        SimpleContainer c = container(player.getUUID());
        int rows = d.lockerSize / 9;
        MenuType<?> type = rows >= 6 ? MenuType.GENERIC_9x6 : rows >= 3 ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x1;
        int shownRows = rows >= 6 ? 6 : rows >= 3 ? 3 : 1;
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new ChestMenu(type, id, inv, c, shownRows),
                Component.literal(player.getScoreboardName() + "'s Locker")));
    }

    /** Counts what's stored, for tests. */
    public static int storedCount(UUID id) {
        SimpleContainer c = open.get(id);
        if (c == null) return Store.get(id).locker.size();
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (!c.getItem(i).isEmpty()) n++;
        return n;
    }

    public static SimpleContainer containerFor(UUID id) {
        return container(id);
    }

    public static void forget(UUID id) {
        open.remove(id);
    }
}
