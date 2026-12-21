package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * An "Organize" button in your own inventory screen. It works with unmodded clients: while the 2x2
 * crafting grid is empty, its output slot shows a hopper named Organize. Clicking it merges duplicate
 * stacks (topping up what's already on your hotbar first) and sorts the 27 backpack slots by kind:
 * weapons, tools, armor, spells, bombs, potions, food, loot boxes, emeralds, blocks, then everything else.
 * The hotbar keeps its layout so nothing you fight with moves. {@code /crawl organize} does the same.
 *
 * The hopper is never a real item you can take: every click on it is caught (see the mixin), and any copy
 * that somehow reaches an inventory is deleted on the next sweep.
 */
public final class Organize {
    private Organize() {}

    static final String TAG = "dc_organize_button";
    private static final int HOTBAR = Inventory.getSelectionSize(); // 9
    private static final int MAIN_END = 36;

    // ---------------------------------------------------------------- the button

    static ItemStack button() {
        ItemStack icon = new ItemStack(Items.HOPPER);
        icon.set(DataComponents.CUSTOM_NAME, Component.literal("Organize").withStyle(s -> s.withItalic(false).withBold(true).withColor(ChatFormatting.GOLD)));
        List<Component> lore = new ArrayList<>();
        for (String l : ItemInfo.wrap("Click to merge duplicates and sort your backpack by kind. Your hotbar stays where it is."))
            lore.add(TableMenu.plain(l, ChatFormatting.GRAY));
        lore.add(Component.empty());
        lore.add(TableMenu.plain("Hidden while you're crafting.", ChatFormatting.DARK_GRAY));
        icon.set(DataComponents.LORE, new ItemLore(lore));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(TAG, true);
        icon.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return icon;
    }

    public static boolean isButton(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(Items.HOPPER)) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains(TAG);
    }

    /** Called by the mixin before any click in a player's own inventory. True means "handled, do nothing else". */
    public static boolean onClick(InventoryMenu menu, int slot, ServerPlayer player) {
        if (slot != InventoryMenu.RESULT_SLOT || !isButton(menu.getResultSlot().getItem())) return false;
        // Whatever kind of click it was (pickup, shift, number key, drop), it's a button press.
        if (!menu.getCarried().isEmpty() && isButton(menu.getCarried())) menu.setCarried(ItemStack.EMPTY);
        organize(player);
        menu.sendAllDataToRemote();
        return true;
    }

    /** Keeps the button in place while the grid is empty, and sweeps away any copy that escaped. */
    static void tick(MinecraftServer server) {
        boolean sweep = server.getTickCount() % 20 == 0;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            InventoryMenu menu = p.inventoryMenu;
            Slot result = menu.getResultSlot();
            boolean wanted = !p.isCreative() && !p.isSpectator() && gridEmpty(menu);
            ItemStack now = result.getItem();
            if (wanted && now.isEmpty()) result.set(button());
            else if (!wanted && isButton(now)) result.set(ItemStack.EMPTY);
            if (sweep) sweep(p);
        }
    }

    private static boolean gridEmpty(InventoryMenu menu) {
        for (Slot s : menu.getInputGridSlots()) if (s.hasItem()) return false;
        return true;
    }

    private static void sweep(ServerPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (isButton(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
        if (isButton(p.containerMenu.getCarried())) p.containerMenu.setCarried(ItemStack.EMPTY);
        if (p.containerMenu != p.inventoryMenu && isButton(p.inventoryMenu.getCarried())) p.inventoryMenu.setCarried(ItemStack.EMPTY);
    }

    // ---------------------------------------------------------------- sorting

    /** Merges duplicates and sorts the backpack. Returns how many slots were freed. */
    public static int organize(ServerPlayer player) {
        Inventory inv = player.getInventory();
        int before = used(inv);
        for (int i = 0; i < MAIN_END; i++) Stacking.fix(inv.getItem(i));

        // 1. Top up hotbar stacks from the backpack, so the stack you use keeps its place and gets fuller.
        for (int h = 0; h < HOTBAR; h++) {
            ItemStack into = inv.getItem(h);
            if (into.isEmpty()) continue;
            for (int j = HOTBAR; j < MAIN_END && into.getCount() < into.getMaxStackSize(); j++) moveInto(inv, into, j);
        }

        // 2. Pull the backpack out, merge it, sort it and put it back from the top-left.
        List<ItemStack> items = new ArrayList<>();
        for (int j = HOTBAR; j < MAIN_END; j++) {
            ItemStack s = inv.getItem(j);
            if (!s.isEmpty()) items.add(s.copy());
            inv.setItem(j, ItemStack.EMPTY);
        }
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack s : items) {
            for (ItemStack m : merged) {
                if (s.isEmpty()) break;
                if (m.getCount() >= m.getMaxStackSize() || !ItemStack.isSameItemSameComponents(m, s)) continue;
                int move = Math.min(s.getCount(), m.getMaxStackSize() - m.getCount());
                m.grow(move);
                s.shrink(move);
            }
            if (!s.isEmpty()) merged.add(s);
        }
        merged.sort(ORDER);
        int j = HOTBAR;
        for (ItemStack s : merged) {
            if (j < MAIN_END) inv.setItem(j++, s);
            else Loot.give(player, s); // can't happen (merging never needs more slots), but never lose an item
        }
        inv.setChanged();
        player.inventoryMenu.broadcastChanges();
        int freed = before - used(inv);
        player.sendSystemMessage(Component.literal(freed > 0
                ? "Organized! Merged duplicates and freed " + freed + (freed == 1 ? " slot." : " slots.")
                : "Organized!").withStyle(ChatFormatting.GOLD), true);
        Announcer.sound(player, SoundEvents.BUNDLE_INSERT, 1.0f);
        return freed;
    }

    private static void moveInto(Inventory inv, ItemStack into, int from) {
        ItemStack s = inv.getItem(from);
        if (s.isEmpty() || !ItemStack.isSameItemSameComponents(into, s)) return;
        int move = Math.min(s.getCount(), into.getMaxStackSize() - into.getCount());
        into.grow(move);
        s.shrink(move);
        if (s.isEmpty()) inv.setItem(from, ItemStack.EMPTY);
    }

    private static int used(Inventory inv) {
        int n = 0;
        for (int i = 0; i < MAIN_END; i++) if (!inv.getItem(i).isEmpty()) n++;
        return n;
    }

    /** Which group an item sorts into; lower comes first. */
    static int kind(ItemStack s) {
        if (Persona.spellOf(s) != null || Persona.tomeOf(s) != null) return 3;
        if (Bombs.typeOf(s) != null) return 4;
        if (Loot.tierOf(s) != null) return 7;
        if (s.has(DataComponents.WEAPON) || s.is(Items.BOW) || s.is(Items.CROSSBOW) || s.is(Items.TRIDENT) || s.is(Items.MACE)) return 0;
        if (s.has(DataComponents.TOOL)) return 1;
        Equippable eq = s.get(DataComponents.EQUIPPABLE);
        if (eq != null && eq.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR || s.is(Items.SHIELD)) return 2;
        if (s.has(DataComponents.POTION_CONTENTS)) return 5;
        if (s.has(DataComponents.FOOD) || s.has(DataComponents.CONSUMABLE)) return 6;
        if (s.is(Items.EMERALD)) return 8;
        if (s.getItem() instanceof BlockItem) return 9;
        if (s.is(Items.ARROW) || s.is(Items.SPECTRAL_ARROW) || s.is(Items.TIPPED_ARROW)) return 0;
        return 10;
    }

    static final Comparator<ItemStack> ORDER = Comparator
            .comparingInt(Organize::kind)
            .thenComparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString())
            .thenComparing(s -> s.getHoverName().getString())
            .thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed());
}
