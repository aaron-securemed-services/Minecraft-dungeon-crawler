package dungeoncrawl;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.ArrayList;
import java.util.List;

/**
 * The Crawler's Map: a vanilla map item that the server draws itself, showing only the rooms the party
 * has walked into (and the corridors leading out of them). Everything else stays blank until someone
 * goes there. Party members holding their map show up as arrows. Works on unmodded clients.
 */
final class Minimap {
    private Minimap() {}

    static final String KIND = "minimap";

    private static byte color(MapColor c, MapColor.Brightness b) {
        return c.getPackedId(b);
    }

    /** Makes a fresh, locked map that covers the whole floor, at the smallest scale it fits. */
    static void create(Floor f) {
        int span = f.grid * Floor.CELL;
        for (byte s = 0; s <= MapItemSavedData.MAX_SCALE; s++) {
            MapItemSavedData d = MapItemSavedData.createFresh(f.origin.getX() + span / 2.0, f.origin.getZ() + span / 2.0, s, true, false, f.level.dimension());
            int half = 64 << s;
            boolean fits = f.origin.getX() >= d.centerX - half && f.origin.getX() + span <= d.centerX + half
                    && f.origin.getZ() >= d.centerZ - half && f.origin.getZ() + span <= d.centerZ + half;
            if (!fits) continue;
            // Locked: the game never paints the real terrain onto it; only this class draws.
            MapItemSavedData locked = d.locked();
            MapId id = f.level.getFreeMapId();
            f.level.setMapData(id, locked);
            f.mapId = id;
            f.mapState = -1;
            return;
        }
    }

    /** Redraws the map if anything it shows has changed: a room found, a room cleared, the stairs opened. */
    static void update(Floor f) {
        if (f.mapId == null) return;
        int state = f.stairsOpen ? 1 : 0;
        for (Floor.Room[] row : f.rooms) for (Floor.Room r : row) state = state * 31 + (r.seen ? 1 : 0) + (r.cleared ? 2 : 0);
        if (state == f.mapState) return;
        f.mapState = state;
        draw(f);
    }

    private static void draw(Floor f) {
        MapItemSavedData d = f.level.getMapData(f.mapId);
        if (d == null) return;
        byte[] px = new byte[128 * 128];
        int step = 1 << d.scale;
        byte hall = color(MapColor.STONE, MapColor.Brightness.LOW);
        byte wall = color(MapColor.DEEPSLATE, MapColor.Brightness.NORMAL);

        // Corridors out of every room someone has been in, so you can see where the unexplored exits are.
        for (int x = 0; x < f.grid; x++) {
            for (int z = 0; z < f.grid; z++) {
                BlockPos m = f.rooms[x][z].min;
                if (x + 1 < f.grid && f.east[x][z] && (f.rooms[x][z].seen || f.rooms[x + 1][z].seen)) {
                    fill(px, d, step, m.getX() + Floor.ROOM - 1, m.getZ() + Floor.MID - 1, m.getX() + Floor.CELL, m.getZ() + Floor.MID + 1, hall);
                }
                if (z + 1 < f.grid && f.south[x][z] && (f.rooms[x][z].seen || f.rooms[x][z + 1].seen)) {
                    fill(px, d, step, m.getX() + Floor.MID - 1, m.getZ() + Floor.ROOM - 1, m.getX() + Floor.MID + 1, m.getZ() + Floor.CELL, hall);
                }
            }
        }
        for (Floor.Room[] row : f.rooms) {
            for (Floor.Room r : row) {
                if (!r.seen) continue;
                BlockPos m = r.min;
                fill(px, d, step, m.getX(), m.getZ(), m.getX() + Floor.ROOM - 1, m.getZ() + Floor.ROOM - 1, wall);
                fill(px, d, step, m.getX() + 1, m.getZ() + 1, m.getX() + Floor.ROOM - 2, m.getZ() + Floor.ROOM - 2, roomColor(f, r));
                if (r == f.bossRoom) {
                    BlockPos c = r.center();
                    byte pad = color(f.stairsOpen ? MapColor.GOLD : MapColor.COLOR_BLACK, MapColor.Brightness.HIGH);
                    fill(px, d, step, c.getX() - 1, c.getZ() - 1, c.getX() + 1, c.getZ() + 1, pad);
                }
            }
        }
        for (int z = 0; z < 128; z++) {
            for (int x = 0; x < 128; x++) {
                if (d.colors[x + z * 128] != px[x + z * 128]) d.setColor(x, z, px[x + z * 128]);
            }
        }
    }

    /** Light blue: safe. Red: monsters still in it. Green: cleared. Purple: the guardian's room. Blue: flooded. */
    static byte roomColor(Floor f, Floor.Room r) {
        if (r.isHaven()) return color(MapColor.COLOR_LIGHT_BLUE, MapColor.Brightness.HIGH);
        if (r == f.bossRoom) return color(MapColor.COLOR_PURPLE, r.cleared || f.stairsOpen ? MapColor.Brightness.LOW : MapColor.Brightness.HIGH);
        if (r.cleared) return color(MapColor.COLOR_GREEN, MapColor.Brightness.NORMAL);
        if (r.pool > 0 && !f.drained) return color(MapColor.WATER, MapColor.Brightness.NORMAL);
        return color(MapColor.COLOR_RED, MapColor.Brightness.NORMAL);
    }

    private static void fill(byte[] px, MapItemSavedData d, int step, int x1, int z1, int x2, int z2, byte c) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                int mx = Math.floorDiv(x - d.centerX, step) + 64, mz = Math.floorDiv(z - d.centerZ, step) + 64;
                if (mx >= 0 && mz >= 0 && mx < 128 && mz < 128) px[mx + mz * 128] = c;
            }
        }
    }

    /** The map item for this floor. Like the stairwell map, it is taken back when you leave the floor. */
    static ItemStack item(Floor f) {
        ItemStack stack = new ItemStack(Items.FILLED_MAP);
        if (f.mapId != null) stack.set(DataComponents.MAP_ID, f.mapId);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Crawler's Map (Floor " + f.number + ")")
                .withStyle(s -> s.withItalic(false).withColor(ChatFormatting.AQUA)));
        List<Component> lore = new ArrayList<>();
        for (String line : ItemInfo.wrap("Shows only the rooms your party has been in. Hold it in your off-hand (press F) to keep it on screen while you fight."))
            lore.add(Component.literal(line).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)));
        lore.add(Component.literal("Light blue: safe · Red: monsters · Green: cleared · Purple: guardian")
                .withStyle(s -> s.withItalic(false).withColor(ChatFormatting.DARK_GRAY)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        CompoundTag tag = new CompoundTag();
        tag.putString(Run.FLOOR_ITEM_TAG, KIND);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    static boolean has(ServerPlayer p, Floor f) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Items.FILLED_MAP) && f.mapId != null && f.mapId.equals(s.get(DataComponents.MAP_ID))) return true;
        }
        return false;
    }

    /** Hands out this floor's map unless the player already carries it. Returns true if one was given. */
    static boolean give(ServerPlayer p, Floor f) {
        if (f.mapId == null || has(p, f)) return false;
        Loot.give(p, item(f));
        return true;
    }
}
