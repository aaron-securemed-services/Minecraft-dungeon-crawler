package dungeoncrawl;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

/** The look, the inhabitants and the boss of a pair of floors. */
public enum Theme {
    CELLARS("The Cellars", 0x9aa0a6,
            List.of(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.COBBLESTONE),
            List.of(Blocks.POLISHED_ANDESITE, Blocks.STONE, Blocks.COBBLESTONE),
            Blocks.GLOWSTONE, Blocks.CHISELED_STONE_BRICKS,
            List.of(EntityTypes.ZOMBIE, EntityTypes.ZOMBIE, EntityTypes.SPIDER, EntityTypes.SKELETON),
            EntityTypes.ZOMBIE, "Grubwick the Unwashed"),
    MOSSWORKS("The Mossworks", 0x6fbf5f,
            List.of(Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS),
            List.of(Blocks.MOSS_BLOCK, Blocks.MOSSY_COBBLESTONE, Blocks.STONE),
            Blocks.VERDANT_FROGLIGHT, Blocks.MOSSY_STONE_BRICKS,
            List.of(EntityTypes.ZOMBIE, EntityTypes.SKELETON, EntityTypes.CAVE_SPIDER, EntityTypes.BOGGED, EntityTypes.WITCH, EntityTypes.SPIDER),
            EntityTypes.SPIDER, "Mother Skitter"),
    FOUNDRY("The Foundry", 0x6b7a99,
            List.of(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES),
            List.of(Blocks.POLISHED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE_TILES),
            Blocks.OCHRE_FROGLIGHT, Blocks.POLISHED_DEEPSLATE,
            List.of(EntityTypes.PILLAGER, EntityTypes.VINDICATOR, EntityTypes.HUSK, EntityTypes.STRAY, EntityTypes.SKELETON),
            EntityTypes.VINDICATOR, "Foreman Krull"),
    FURNACE("The Furnace", 0xe0562d,
            List.of(Blocks.NETHER_BRICKS, Blocks.NETHER_BRICKS, Blocks.CRACKED_NETHER_BRICKS, Blocks.RED_NETHER_BRICKS),
            List.of(Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.NETHER_BRICKS),
            Blocks.SHROOMLIGHT, Blocks.GILDED_BLACKSTONE,
            List.of(EntityTypes.WITHER_SKELETON, EntityTypes.BLAZE, EntityTypes.PIGLIN_BRUTE, EntityTypes.MAGMA_CUBE, EntityTypes.HUSK),
            EntityTypes.WITHER_SKELETON, "The Cinder Baron"),
    HOLLOW("The Hollow", 0xc58cff,
            List.of(Blocks.END_STONE_BRICKS, Blocks.END_STONE_BRICKS, Blocks.PURPUR_BLOCK, Blocks.END_STONE),
            List.of(Blocks.PURPUR_BLOCK, Blocks.END_STONE_BRICKS, Blocks.OBSIDIAN),
            Blocks.PEARLESCENT_FROGLIGHT, Blocks.PURPUR_PILLAR,
            List.of(EntityTypes.WITHER_SKELETON, EntityTypes.VINDICATOR, EntityTypes.STRAY, EntityTypes.BREEZE, EntityTypes.PIGLIN_BRUTE, EntityTypes.WITCH),
            EntityTypes.RAVAGER, "The Hollow King");

    public final String title;
    public final int color;
    public final List<Block> walls;
    public final List<Block> floors;
    public final Block light;
    public final Block pillar;
    public final List<EntityType<? extends Mob>> mobs;
    public final EntityType<? extends Mob> boss;
    public final String bossName;

    Theme(String title, int color, List<Block> walls, List<Block> floors, Block light, Block pillar,
          List<EntityType<? extends Mob>> mobs, EntityType<? extends Mob> boss, String bossName) {
        this.title = title;
        this.color = color;
        this.walls = walls;
        this.floors = floors;
        this.light = light;
        this.pillar = pillar;
        this.mobs = mobs;
        this.boss = boss;
        this.bossName = bossName;
    }

    /** Floors 1-2 use the first theme, 3-4 the second, and so on. */
    public static Theme forFloor(int floor) {
        Theme[] all = values();
        return all[Math.min((floor - 1) / 2, all.length - 1)];
    }
}
