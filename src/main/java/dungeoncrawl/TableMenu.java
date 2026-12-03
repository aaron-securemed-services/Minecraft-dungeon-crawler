package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A chest-style window for the safe-room tables: every recipe is an icon. Hover to see what it does and
 * what it needs (with how many you have); click to make it. Ready recipes glow. Nothing in the window
 * can be taken out, so it's impossible to lose items by clicking around.
 */
public final class TableMenu {
    private TableMenu() {}

    /** One clickable icon. {@code onClick} returns null on success or a message saying why not. */
    public record Button(ItemStack icon, BiFunction<ServerPlayer, Integer, String> onClick) {
        /** A button that does the same thing on any click. */
        public Button(ItemStack icon, Function<ServerPlayer, String> onClick) {
            this(icon, (p, mouse) -> onClick.apply(p));
        }

        static Button info(ItemStack icon) {
            return new Button(icon, (p, mouse) -> null);
        }
    }

    /** Where each kind of part comes from, shown under missing parts. */
    private static final Map<Item, String> SOURCES = Map.ofEntries(
            Map.entry(Items.ROTTEN_FLESH, "zombies, husks, drowned"),
            Map.entry(Items.BONE, "skeletons, strays"),
            Map.entry(Items.SPIDER_EYE, "spiders, witches"),
            Map.entry(Items.STRING, "spiders"),
            Map.entry(Items.GUNPOWDER, "bomb parts, Goblin Sappers, Quartermaster"),
            Map.entry(Items.COAL, "bomb parts from monsters"),
            Map.entry(Items.IRON_NUGGET, "bomb parts from monsters"),
            Map.entry(Items.PAPER, "bomb parts from monsters"),
            Map.entry(Items.SLIME_BALL, "slimes, Dungeon Slimes"),
            Map.entry(Items.BLAZE_POWDER, "blazes"),
            Map.entry(Items.GLASS_BOTTLE, "bomb parts, Quartermaster"),
            Map.entry(Items.BREAD, "starter kit, Quartermaster"),
            Map.entry(Items.EMERALD, "everything you kill"));

    static MutableComponent plain(String s, ChatFormatting color) {
        return Component.literal(s).withStyle(st -> st.withItalic(false).withColor(color));
    }

    /** Builds an icon: a title, a description, the parts with ✔/✘ and how many you have, and a call to action. */
    public static ItemStack icon(ServerPlayer player, ItemStack base, String title, ChatFormatting color, String what,
                                 Map<Item, Integer> parts, String lockedReason, String action) {
        ItemStack icon = base.copy();
        icon.setCount(Math.max(1, Math.min(64, base.getCount())));
        boolean ready = lockedReason == null;
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap(what)) lore.add(plain(line, ChatFormatting.GRAY));
        if (!parts.isEmpty()) {
            lore.add(Component.empty());
            lore.add(plain("Needs:", ChatFormatting.WHITE));
            for (Map.Entry<Item, Integer> e : parts.entrySet()) {
                int have = Workshop.count(player, e.getKey());
                boolean ok = have >= e.getValue();
                if (!ok) ready = false;
                String name = new ItemStack(e.getKey()).getHoverName().getString();
                lore.add(plain((ok ? " ✔ " : " ✘ ") + e.getValue() + " " + name + "  (you have " + have + ")", ok ? ChatFormatting.GREEN : ChatFormatting.RED));
                String from = SOURCES.get(e.getKey());
                if (!ok && from != null) lore.add(plain("     from: " + from, ChatFormatting.DARK_GRAY));
            }
        }
        lore.add(Component.empty());
        if (lockedReason != null) lore.add(plain(lockedReason, ChatFormatting.GOLD));
        else lore.add(plain(ready ? "▶ Click to " + action + "!" : "Missing parts", ready ? ChatFormatting.GREEN : ChatFormatting.RED));
        ChatFormatting titleColor = lockedReason != null ? ChatFormatting.DARK_GRAY : ready ? color : ChatFormatting.GRAY;
        icon.set(DataComponents.CUSTOM_NAME, Component.literal(title).withStyle(st -> st.withItalic(false).withBold(true).withColor(titleColor)));
        icon.set(DataComponents.LORE, new ItemLore(lore));
        icon.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, ready);
        return icon;
    }

    /** A plain informational icon. */
    public static ItemStack note(Item item, String title, String... lines) {
        ItemStack icon = new ItemStack(item);
        icon.set(DataComponents.CUSTOM_NAME, Component.literal(title).withStyle(st -> st.withItalic(false).withBold(true).withColor(ChatFormatting.YELLOW)));
        List<Component> lore = new ArrayList<>();
        for (String l : lines) for (String w : ItemInfo.wrap(l)) lore.add(plain(w, ChatFormatting.GRAY));
        icon.set(DataComponents.LORE, new ItemLore(lore));
        return icon;
    }

    public static void open(ServerPlayer player, String title, Supplier<List<Button>> buttons) {
        int size = buttons.get().size();
        int rows = Math.max(1, Math.min(6, (size + 8) / 9));
        MenuType<?> type = switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
        Hud.hide(player);
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new Menu(type, id, inv, rows, buttons), Component.literal(title)));
    }

    static final class Menu extends ChestMenu {
        private final SimpleContainer shown;
        private final Supplier<List<Button>> source;
        private List<Button> buttons;

        Menu(MenuType<?> type, int id, Inventory inv, int rows, Supplier<List<Button>> source) {
            this(type, id, inv, rows, new SimpleContainer(rows * 9), source);
        }

        private Menu(MenuType<?> type, int id, Inventory inv, int rows, SimpleContainer shown, Supplier<List<Button>> source) {
            super(type, id, inv, shown, rows);
            this.shown = shown;
            this.source = source;
            refresh();
        }

        void refresh() {
            buttons = source.get();
            for (int i = 0; i < shown.getContainerSize(); i++) shown.setItem(i, i < buttons.size() ? buttons.get(i).icon() : ItemStack.EMPTY);
        }

        @Override
        public void clicked(int slot, int button, ContainerInput input, Player player) {
            // Nothing moves in this window: clicks are buttons.
            setCarried(ItemStack.EMPTY);
            if (player instanceof ServerPlayer sp && slot >= 0 && slot < buttons.size() && input == ContainerInput.PICKUP) {
                String why = buttons.get(slot).onClick().apply(sp, button);
                if (why != null && !why.isEmpty()) {
                    sp.sendSystemMessage(Component.literal(why).withStyle(ChatFormatting.RED), true);
                    Announcer.sound(sp, SoundEvents.VILLAGER_NO, 1.0f);
                }
                refresh();
            }
            sendAllDataToRemote();
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return player.isAlive();
        }
    }
}
