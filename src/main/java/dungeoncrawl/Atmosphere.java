package dungeoncrawl;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Each floor theme has its own biome (data/dungeoncrawl/worldgen/biome/&lt;theme&gt;.json): fog colour and
 * distance, water colour, torchlight tint, drifting particles, background sounds and music. When a floor
 * is built, every chunk under it is switched to its theme's biome and sent to the players again.
 * It is all plain Minecraft, so it works without any client mods.
 */
final class Atmosphere {
    private Atmosphere() {}

    static ResourceKey<Biome> key(Theme theme) {
        return ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(DungeonCrawl.MOD_ID, theme.name().toLowerCase(Locale.ROOT)));
    }

    /** Paints the loaded part of the floor's area (plus a chunk of margin) with its theme's biome. */
    static void apply(Floor f) {
        Holder<Biome> holder = biome(f);
        if (holder == null) return;
        List<ChunkAccess> changed = new ArrayList<>();
        int[] b = chunkBounds(f);
        for (int cx = b[0]; cx <= b[2]; cx++) {
            for (int cz = b[1]; cz <= b[3]; cz++) {
                // Only chunks already loaded: the rest are painted by onChunkLoad as the floor is built or
                // visited. Forcing a huge floor's thousands of chunks to load here froze the game for seconds.
                ChunkAccess chunk = f.level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                paint(chunk, holder);
                changed.add(chunk);
            }
        }
        if (!changed.isEmpty()) f.level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
    }

    /**
     * Chunks far from the players are unloaded and later read back from disk without the floor's biome,
     * so each floor chunk is painted again as it loads, before it is sent to anyone.
     */
    static void onChunkLoad(ServerLevel level, LevelChunk chunk) {
        if (!level.dimension().equals(DungeonCrawl.DUNGEON)) return;
        int cx = chunk.getPos().x(), cz = chunk.getPos().z();
        for (Run run : DungeonCrawl.runs()) {
            for (Floor f : run.floors.values()) {
                if (f.closed) continue;
                int[] b = chunkBounds(f);
                if (cx < b[0] || cx > b[2] || cz < b[1] || cz > b[3]) continue;
                Holder<Biome> holder = biome(f);
                if (holder != null) paint(chunk, holder);
                return;
            }
        }
    }

    private static void paint(ChunkAccess chunk, Holder<Biome> holder) {
        chunk.fillBiomesFromNoise((x, y, z) -> holder);
        chunk.markUnsaved();
    }

    /** min chunk x, min chunk z, max chunk x, max chunk z of the floor, with a chunk of margin. */
    private static int[] chunkBounds(Floor f) {
        int span = f.grid * Floor.CELL;
        return new int[]{(f.origin.getX() >> 4) - 1, (f.origin.getZ() >> 4) - 1,
                ((f.origin.getX() + span) >> 4) + 1, ((f.origin.getZ() + span) >> 4) + 1};
    }

    private static Holder<Biome> biome(Floor f) {
        Optional<Holder.Reference<Biome>> biome = f.level.registryAccess().lookupOrThrow(Registries.BIOME).get(key(f.theme));
        if (biome.isEmpty()) {
            DungeonCrawl.LOG.warn("No atmosphere biome for {}", f.theme);
            return null;
        }
        return biome.get();
    }
}
