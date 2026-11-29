package net.buildtheearth.terracore.worldgen.generator.step;

import static java.lang.Math.max;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import net.buildtheearth.terracore.geo.CornerBoundingBox2d;
import net.buildtheearth.terracore.geo.bvh.Bounds2d;
import net.buildtheearth.terracore.minecraft.ChunkPos;
import net.buildtheearth.terracore.worldgen.generator.CachedChunkData;
import net.buildtheearth.terracore.worldgen.generator.EarthGeneratorPipelines;
import net.buildtheearth.terracore.worldgen.generator.GeneratorDatasets;

/**
 * This {@link EarthGenerationPipelineStep} generates the "Null Island":
 * a 2*2 chunks Island that generates at the origin of the Minecraft world,
 * and can serve as a generic spawn point in the middle of the Ocean.
 * <br>
 * The surface of the Island is set to y=1, and it has two different biomes:
 * one for the inner chunks and one for the outer chunks.
 *
 * @author DaPorkchop_
 */
public class NullIslandStep implements EarthGenerationPipelineStep<Void> {
    @Override
    public CompletableFuture<Void> load(
            ChunkPos pos, GeneratorDatasets datasets, Bounds2d bounds, CornerBoundingBox2d boundsGeo) {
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

    private static boolean isNullIsland(int chunkX, int chunkZ) {
        return max(chunkX ^ (chunkX >> 31), chunkZ ^ (chunkZ >> 31)) < 3;
    }
}
