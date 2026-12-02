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
    FROSTVAULT("The Frost Vault", 0x9fd8ff,
            List.of(Blocks.PACKED_ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SNOW_BLOCK),
            List.of(Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.CALCITE),
            Blocks.SEA_LANTERN, Blocks.BLUE_ICE,
            List.of(EntityTypes.STRAY, EntityTypes.STRAY, EntityTypes.POLAR_BEAR, EntityTypes.ZOMBIE_VILLAGER, EntityTypes.SKELETON, EntityTypes.WITCH),
            EntityTypes.STRAY, "The Pale Warden"),
    ARCHIVE("The Drowned Archive", 0x3fb7a0,
            List.of(Blocks.PRISMARINE_BRICKS, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE, Blocks.PRISMARINE),
            List.of(Blocks.DARK_PRISMARINE, Blocks.PRISMARINE_BRICKS, Blocks.PRISMARINE),
            Blocks.SEA_LANTERN, Blocks.BOOKSHELF,
            List.of(EntityTypes.DROWNED, EntityTypes.DROWNED, EntityTypes.VINDICATOR, EntityTypes.WITCH, EntityTypes.SKELETON, EntityTypes.EVOKER),
            EntityTypes.EVOKER, "The Head Archivist"),
    GILDED("The Gilded Court", 0xf2c94c,
            List.of(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.QUARTZ_BRICKS),
            List.of(Blocks.QUARTZ_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.GOLD_BLOCK),
            Blocks.SHROOMLIGHT, Blocks.QUARTZ_PILLAR,
            List.of(EntityTypes.PIGLIN_BRUTE, EntityTypes.PIGLIN_BRUTE, EntityTypes.ZOGLIN, EntityTypes.WITHER_SKELETON, EntityTypes.BLAZE, EntityTypes.VINDICATOR),
            EntityTypes.ZOGLIN, "Duchess Gorehoof"),
    ECHOES("The Echoing Deep", 0x2fa7a7,
            List.of(Blocks.DEEPSLATE_TILES, Blocks.SCULK, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.REINFORCED_DEEPSLATE),
            List.of(Blocks.SCULK, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE),
            Blocks.VERDANT_FROGLIGHT, Blocks.REINFORCED_DEEPSLATE,
            List.of(EntityTypes.WITHER_SKELETON, EntityTypes.BREEZE, EntityTypes.VINDICATOR, EntityTypes.CAVE_SPIDER, EntityTypes.STRAY, EntityTypes.EVOKER),
            EntityTypes.BREEZE, "The Howling Hush"),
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

    /** Floors 1-2 use the first theme, 3-4 the second, and so on; the Hollow is the last two floors. */
    public static Theme forFloor(int floor) {
        Theme[] all = values();
        return all[Math.min((floor - 1) / 2, all.length - 1)];
    }
}
