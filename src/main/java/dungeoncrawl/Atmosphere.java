package dungeoncrawl;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;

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

    /** Paints the floor's area (plus a chunk of margin) with its theme's biome. */
    static void apply(Floor f) {
        Optional<Holder.Reference<Biome>> biome = f.level.registryAccess().lookupOrThrow(Registries.BIOME).get(key(f.theme));
        if (biome.isEmpty()) {
            DungeonCrawl.LOG.warn("No atmosphere biome for {}", f.theme);
            return;
        }
        Holder<Biome> holder = biome.get();
        int span = f.grid * Floor.CELL;
        int x0 = (f.origin.getX() >> 4) - 1, z0 = (f.origin.getZ() >> 4) - 1;
        int x1 = ((f.origin.getX() + span) >> 4) + 1, z1 = ((f.origin.getZ() + span) >> 4) + 1;
        List<ChunkAccess> changed = new ArrayList<>();
        for (int cx = x0; cx <= x1; cx++) {
            for (int cz = z0; cz <= z1; cz++) {
                ChunkAccess chunk = f.level.getChunk(cx, cz);
                chunk.fillBiomesFromNoise((x, y, z) -> holder);
                chunk.markUnsaved();
                changed.add(chunk);
            }
        }
        if (!changed.isEmpty()) f.level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
    }
}
