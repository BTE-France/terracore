package net.buildtheearth.terracore.worldgen.generator.data;

import static java.lang.Math.max;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import net.buildtheearth.terracore.geo.CornerBoundingBox2d;
import net.buildtheearth.terracore.geo.bvh.Bounds2d;
import net.buildtheearth.terracore.geo.projection.OutOfProjectionBoundsException;
import net.buildtheearth.terracore.minecraft.ChunkPos;
import net.buildtheearth.terracore.worldgen.generator.CachedChunkData;
import net.buildtheearth.terracore.worldgen.generator.EarthGenerationPipelineStep;
import net.buildtheearth.terracore.worldgen.generator.EarthGeneratorPipelines;
import net.buildtheearth.terracore.worldgen.generator.GeneratorDatasets;

/**
 * Sets the surface height at null island to 1.
 *
 * @author DaPorkchop_
 */
public class NullIslandBaker implements EarthGenerationPipelineStep<Void> {
    @Override
    public CompletableFuture<Void> load(
            ChunkPos pos, GeneratorDatasets datasets, Bounds2d bounds, CornerBoundingBox2d boundsGeo)
            throws OutOfProjectionBoundsException {
        return null;
    }

    @Override
    public void bake(ChunkPos pos, CachedChunkData.Builder builder, Void data) {
        if (isNullIsland(pos.x(), pos.z())) {
            Arrays.fill(builder.surfaceHeight(), -1);

            byte[] trees = builder.getCustom(EarthGeneratorPipelines.KEY_DATA_TREE_COVER, null);
            if (trees != null) {
                Arrays.fill(trees, (byte) 0);
            }

            if (((pos.x() ^ (pos.x() >> 31)) | (pos.z() ^ (pos.z() >> 31))) == 0) {
                Arrays.fill(builder.biomes(), EarthGeneratorPipelines.BIOME_OPTIONS.nullIslandInnerBiome);
            } else {
                Arrays.fill(builder.biomes(), EarthGeneratorPipelines.BIOME_OPTIONS.nullIslandOuterBiome);
            }

            Arrays.fill(builder.waterDepth(), (byte) CachedChunkData.WATERDEPTH_DEFAULT);
        }
    }

    public static boolean isNullIsland(int chunkX, int chunkZ) {
        return max(chunkX ^ (chunkX >> 31), chunkZ ^ (chunkZ >> 31)) < 3;
    }
}
