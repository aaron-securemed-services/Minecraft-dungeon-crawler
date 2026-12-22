package dungeoncrawl;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

/**
 * One theme per floor. The first twelve follow the kinds of places the books' floors are set in (with
 * original names); floors 13-18 go beyond what the books have reached so far.
 */
public enum Theme {
    TUNNELS("The Training Tunnels", 0x9aa0a6,
            List.of(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS),
            List.of(Blocks.POLISHED_ANDESITE, Blocks.STONE, Blocks.SMOOTH_STONE),
            Blocks.GLOWSTONE, Blocks.CHISELED_STONE_BRICKS,
            List.of(EntityTypes.ZOMBIE, EntityTypes.ZOMBIE, EntityTypes.SPIDER, EntityTypes.SKELETON),
            EntityTypes.ZOMBIE, "Grubwick the Unwashed"),
    UNDERTUNNELS("The Lower Tunnels", 0x7f8c6a,
            List.of(Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS),
            List.of(Blocks.COBBLESTONE, Blocks.PACKED_MUD, Blocks.MUD_BRICKS),
            Blocks.OCHRE_FROGLIGHT, Blocks.MOSSY_STONE_BRICKS,
            List.of(EntityTypes.ZOMBIE, EntityTypes.SKELETON, EntityTypes.SPIDER, EntityTypes.CAVE_SPIDER, EntityTypes.DROWNED),
            EntityTypes.DROWNED, "Old Brinegut"),
    RED_SUN_CITY("The Red Sun City", 0xd9502f,
            List.of(Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.SPRUCE_PLANKS, Blocks.BRICKS),
            List.of(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.STONE_BRICKS),
            Blocks.SHROOMLIGHT, Blocks.SPRUCE_LOG,
            List.of(EntityTypes.PILLAGER, EntityTypes.VINDICATOR, EntityTypes.ZOMBIE_VILLAGER, EntityTypes.WITCH, EntityTypes.ZOMBIE),
            EntityTypes.ILLUSIONER, "The Ringmaster"),
    RAIL_YARDS("The Rail Yards", 0x8d8f99,
            List.of(Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.IRON_BLOCK),
            List.of(Blocks.SMOOTH_BASALT, Blocks.POLISHED_BASALT, Blocks.POLISHED_DEEPSLATE),
            Blocks.OCHRE_FROGLIGHT, Blocks.IRON_BLOCK,
            List.of(EntityTypes.HUSK, EntityTypes.PILLAGER, EntityTypes.SKELETON, EntityTypes.ZOMBIE, EntityTypes.VINDICATOR),
            EntityTypes.VINDICATOR, "The Stationmaster"),
    FOUR_QUARTERS("The Four Quarters", 0x4fb3bf,
            List.of(Blocks.PRISMARINE_BRICKS, Blocks.SANDSTONE, Blocks.TUFF_BRICKS, Blocks.CALCITE),
            List.of(Blocks.CUT_SANDSTONE, Blocks.DARK_PRISMARINE, Blocks.POLISHED_TUFF),
            Blocks.SEA_LANTERN, Blocks.CUT_SANDSTONE,
            List.of(EntityTypes.DROWNED, EntityTypes.HUSK, EntityTypes.STRAY, EntityTypes.BOGGED, EntityTypes.BLAZE),
            EntityTypes.ELDER_GUARDIAN, "Lusca, the Brood Mother"),
    OVERGROWN_CITY("The Hunting Grounds", 0x5e9c3a,
            List.of(Blocks.MOSSY_STONE_BRICKS, Blocks.MOSS_BLOCK, Blocks.JUNGLE_PLANKS, Blocks.MOSSY_STONE_BRICKS),
            List.of(Blocks.MOSS_BLOCK, Blocks.PACKED_MUD, Blocks.MOSSY_COBBLESTONE),
            Blocks.VERDANT_FROGLIGHT, Blocks.JUNGLE_LOG,
            List.of(EntityTypes.CHICKEN, EntityTypes.CHICKEN, EntityTypes.CHICKEN, EntityTypes.PILLAGER, EntityTypes.SPIDER),
            EntityTypes.RAVAGER, "Big Tina"),
    GLASS_MAZE("The Glass Maze", 0xf48fb1,
            List.of(Blocks.STAINED_GLASS.white(), Blocks.STAINED_GLASS.pink(), Blocks.CALCITE, Blocks.STAINED_GLASS.white()),
            List.of(Blocks.QUARTZ_BLOCK, Blocks.CALCITE, Blocks.SMOOTH_QUARTZ),
            Blocks.PEARLESCENT_FROGLIGHT, Blocks.QUARTZ_PILLAR,
            List.of(EntityTypes.WITCH, EntityTypes.EVOKER, EntityTypes.ZOMBIE, EntityTypes.SKELETON, EntityTypes.SPIDER),
            EntityTypes.WITCH, "The Glass Witch"),
    HAUNTED_REPLICA("The Haunted Replica", 0xb0bec5,
            List.of(Blocks.CONCRETE.lightGray(), Blocks.CONCRETE.gray(), Blocks.SMOOTH_STONE, Blocks.CONCRETE.white()),
            List.of(Blocks.CONCRETE.gray(), Blocks.CONCRETE.lightGray(), Blocks.POLISHED_ANDESITE),
            Blocks.SEA_LANTERN, Blocks.POLISHED_ANDESITE,
            List.of(EntityTypes.STRAY, EntityTypes.ZOMBIE, EntityTypes.SKELETON, EntityTypes.HUSK, EntityTypes.WITCH),
            EntityTypes.EVOKER, "The Collector"),
    WAR_FUNNEL("The War Funnel", 0xb71c1c,
            List.of(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.NETHER_BRICKS, Blocks.GILDED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS),
            List.of(Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.NETHER_BRICKS),
            Blocks.SHROOMLIGHT, Blocks.GILDED_BLACKSTONE,
            List.of(EntityTypes.PIGLIN_BRUTE, EntityTypes.VINDICATOR, EntityTypes.PILLAGER, EntityTypes.WITHER_SKELETON),
            EntityTypes.VINDICATOR, "The Warlord"),
    SPEEDWAY("The Speedway", 0xfdd835,
            List.of(Blocks.CONCRETE.black(), Blocks.CONCRETE.black(), Blocks.CONCRETE.yellow(), Blocks.CONCRETE.gray()),
            List.of(Blocks.CONCRETE.black(), Blocks.CONCRETE.gray(), Blocks.CONCRETE.black()),
            Blocks.OCHRE_FROGLIGHT, Blocks.CONCRETE.yellow(),
            List.of(EntityTypes.PILLAGER, EntityTypes.VINDICATOR, EntityTypes.HUSK, EntityTypes.RAVAGER, EntityTypes.PILLAGER),
            EntityTypes.RAVAGER, "The Derby Champion"),
    PARADE_GROUNDS("The Parade Grounds", 0xff6f00,
            List.of(Blocks.DYED_TERRACOTTA.red(), Blocks.DYED_TERRACOTTA.yellow(), Blocks.DYED_TERRACOTTA.blue(), Blocks.WOOL.white()),
            List.of(Blocks.DYED_TERRACOTTA.white(), Blocks.DYED_TERRACOTTA.orange(), Blocks.DYED_TERRACOTTA.white()),
            Blocks.GLOWSTONE, Blocks.WOOL.white(),
            List.of(EntityTypes.WITCH, EntityTypes.VINDICATOR, EntityTypes.SLIME, EntityTypes.PILLAGER, EntityTypes.ZOMBIE),
            EntityTypes.ZOGLIN, "The Parade Beast"),
    PROVING_HALLS("The Proving Halls", 0xffd54f,
            List.of(Blocks.QUARTZ_BRICKS, Blocks.SMOOTH_QUARTZ, Blocks.GOLD_BLOCK, Blocks.QUARTZ_BRICKS),
            List.of(Blocks.QUARTZ_BLOCK, Blocks.SMOOTH_QUARTZ, Blocks.CHISELED_QUARTZ_BLOCK),
            Blocks.GLOWSTONE, Blocks.QUARTZ_PILLAR,
            List.of(EntityTypes.EVOKER, EntityTypes.VINDICATOR, EntityTypes.BLAZE, EntityTypes.WITHER_SKELETON),
            EntityTypes.BLAZE, "The Bored God"),
    ARCHIVE("The Drowned Archive", 0x3fb7a0,
            List.of(Blocks.PRISMARINE_BRICKS, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE, Blocks.PRISMARINE),
            List.of(Blocks.DARK_PRISMARINE, Blocks.PRISMARINE_BRICKS, Blocks.PRISMARINE),
            Blocks.SEA_LANTERN, Blocks.BOOKSHELF,
            List.of(EntityTypes.DROWNED, EntityTypes.DROWNED, EntityTypes.VINDICATOR, EntityTypes.WITCH, EntityTypes.SKELETON, EntityTypes.EVOKER),
            EntityTypes.EVOKER, "The Head Archivist"),
    FROSTVAULT("The Frost Vault", 0x9fd8ff,
            List.of(Blocks.PACKED_ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.SNOW_BLOCK),
            List.of(Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.CALCITE),
            Blocks.SEA_LANTERN, Blocks.BLUE_ICE,
            List.of(EntityTypes.STRAY, EntityTypes.STRAY, EntityTypes.POLAR_BEAR, EntityTypes.ZOMBIE_VILLAGER, EntityTypes.SKELETON, EntityTypes.WITCH),
            EntityTypes.STRAY, "The Pale Warden"),
    ECHOES("The Echoing Deep", 0x2fa7a7,
            List.of(Blocks.DEEPSLATE_TILES, Blocks.SCULK, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.REINFORCED_DEEPSLATE),
            List.of(Blocks.SCULK, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE),
            Blocks.VERDANT_FROGLIGHT, Blocks.REINFORCED_DEEPSLATE,
            List.of(EntityTypes.WITHER_SKELETON, EntityTypes.BREEZE, EntityTypes.VINDICATOR, EntityTypes.CAVE_SPIDER, EntityTypes.STRAY, EntityTypes.EVOKER),
            EntityTypes.BREEZE, "The Howling Hush"),
    FURNACE("The Furnace", 0xe0562d,
            List.of(Blocks.NETHER_BRICKS, Blocks.NETHER_BRICKS, Blocks.CRACKED_NETHER_BRICKS, Blocks.RED_NETHER_BRICKS),
            List.of(Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.NETHER_BRICKS),
            Blocks.SHROOMLIGHT, Blocks.GILDED_BLACKSTONE,
            List.of(EntityTypes.WITHER_SKELETON, EntityTypes.BLAZE, EntityTypes.PIGLIN_BRUTE, EntityTypes.MAGMA_CUBE, EntityTypes.HUSK),
            EntityTypes.WITHER_SKELETON, "The Cinder Baron"),
    GILDED("The Gilded Court", 0xf2c94c,
            List.of(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.QUARTZ_BRICKS),
            List.of(Blocks.QUARTZ_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.GOLD_BLOCK),
            Blocks.SHROOMLIGHT, Blocks.QUARTZ_PILLAR,
            List.of(EntityTypes.PIGLIN_BRUTE, EntityTypes.PIGLIN_BRUTE, EntityTypes.ZOGLIN, EntityTypes.WITHER_SKELETON, EntityTypes.BLAZE, EntityTypes.VINDICATOR),
            EntityTypes.ZOGLIN, "Duchess Gorehoof"),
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

    /** One theme per floor, in order. */
    public static Theme forFloor(int floor) {
        Theme[] all = values();
        return all[Math.max(0, Math.min(floor - 1, all.length - 1))];
    }

    /** The first two floors' safe rooms are done up like a roadside diner, as in the books' early floors. */
    /** Floors built as caverns: domed rooms that run together, stalactites and rock heaps. */
    public boolean caves() {
        return this == TUNNELS;
    }

    /** Floors under an open (dark red) sky: walled city blocks with houses, streets instead of tunnels. */
    public boolean openSky() {
        return this == RED_SUN_CITY || this == OVERGROWN_CITY || this == HAUNTED_REPLICA || this == WAR_FUNNEL
                || this == SPEEDWAY || this == PARADE_GROUNDS;
    }

    /** Floor 10: every block a race track with stands. */
    public boolean speedway() {
        return this == SPEEDWAY;
    }

    /** Floor 11: parade routes with stands and floats. */
    public boolean parade() {
        return this == PARADE_GROUNDS;
    }

    /** Floors 13 to 18: each has its own room dressing (see Floor.deepDressing). */
    public boolean deep() {
        return ordinal() >= ARCHIVE.ordinal();
    }

    /** Floor 12: towering trial halls with a dais in each. */
    public boolean temple() {
        return this == PROVING_HALLS;
    }

    /** Floor 7: glass rooms over the void, each a small see-through maze. */
    public boolean glassMaze() {
        return this == GLASS_MAZE;
    }

    /** Floor 8: an ordinary town, copied and abandoned, cobwebs in the houses. */
    public boolean haunted() {
        return this == HAUNTED_REPLICA;
    }

    /** Floor 9: army camps of tents round the fortress the two sides are fighting over. */
    public boolean warCamp() {
        return this == WAR_FUNNEL;
    }

    /** Floor 6: the open-sky city in ruins, with trees growing through it. */
    public boolean overgrown() {
        return this == OVERGROWN_CITY;
    }

    /** Floor 5: split into quarters, each with its own look (one is the flooded Sea Quarter). */
    public boolean quarters() {
        return this == FOUR_QUARTERS;
    }

    /** Floors built as rail yards: tracks through every shed and corridor, train cars as cover. */
    public boolean railYard() {
        return this == RAIL_YARDS;
    }

    public boolean dinerSafeRooms() {
        return this == TUNNELS || this == UNDERTUNNELS;
    }
}
