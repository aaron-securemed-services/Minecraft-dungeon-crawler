package dungeoncrawl;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Potions and other things you drink or eat stack up to 16, like bread does, instead of taking a whole
 * slot each. Spells are left alone: one per slot, on purpose.
 */
final class Stacking {
    private Stacking() {}

    static final int MAX = 16;

    /** True for things that are used up: potions (drunk, thrown or lingering) and anything else you consume. */
    static boolean consumable(ItemStack stack) {
        if (stack.isEmpty() || Persona.spellOf(stack) != null) return false;
        return stack.has(DataComponents.POTION_CONTENTS) || stack.has(DataComponents.CONSUMABLE);
    }

    /** Lets a consumable stack to 16 if it couldn't before. Returns the same stack. */
    static ItemStack fix(ItemStack stack) {
        if (consumable(stack) && stack.getMaxStackSize() < MAX) stack.set(DataComponents.MAX_STACK_SIZE, MAX);
        return stack;
    }

    /** Makes every consumable in the inventory stackable and merges matching ones into as few slots as possible. */
    static void tidy(ServerPlayer player) {
        Inventory inv = player.getInventory();
        boolean changed = false;
        int size = inv.getNonEquipmentItems().size();
        for (int i = 0; i < size; i++) {
            ItemStack s = inv.getItem(i);
            if (!consumable(s) || s.getMaxStackSize() >= MAX) continue;
            s.set(DataComponents.MAX_STACK_SIZE, MAX);
            changed = true;
        }
        if (!changed) return;
        // Merge later slots into earlier matching ones, so a row of single potions becomes one stack.
        for (int i = 0; i < size; i++) {
            ItemStack into = inv.getItem(i);
            if (!consumable(into)) continue;
            for (int j = i + 1; j < size && into.getCount() < into.getMaxStackSize(); j++) {
                ItemStack from = inv.getItem(j);
                if (from.isEmpty() || !ItemStack.isSameItemSameComponents(into, from)) continue;
                int move = Math.min(from.getCount(), into.getMaxStackSize() - into.getCount());
                into.grow(move);
                from.shrink(move);
                if (from.isEmpty()) inv.setItem(j, ItemStack.EMPTY);
            }
        }
        inv.setChanged();
    }
}
