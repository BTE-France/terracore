package net.buildtheearth.terracore.worldgen.generator.step;

import static net.daporkchop.lib.common.math.PMath.floorI;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import net.buildtheearth.terracore.geo.CornerBoundingBox2d;
import net.buildtheearth.terracore.geo.bvh.Bounds2d;
import net.buildtheearth.terracore.geo.projection.OutOfProjectionBoundsException;
import net.buildtheearth.terracore.minecraft.ChunkPos;
import net.buildtheearth.terracore.worldgen.dataset.IScalarDataset;
import net.buildtheearth.terracore.worldgen.generator.CachedChunkData;
import net.buildtheearth.terracore.worldgen.generator.EarthGeneratorPipelines;
import net.buildtheearth.terracore.worldgen.generator.GeneratorDatasets;

/**
 * This is one of the most important {@link EarthGenerationPipelineStep steps} in a full world generation pipeline:
 * it aggregates terrain elevation information from a {@link IScalarDataset scalar dataset} and applies it to the world.
 *
 * @author DaPorkchop_
 */
public class TerrainElevationStep implements EarthGenerationPipelineStep<double[]> {
    @Override
    public CompletableFuture<double[]> load(
            ChunkPos pos, GeneratorDatasets datasets, Bounds2d bounds, CornerBoundingBox2d boundsGeo)
            throws OutOfProjectionBoundsException {
        return datasets.<IScalarDataset>getCustom(EarthGeneratorPipelines.KEY_DATASET_HEIGHTS)
                .getAsync(boundsGeo, 16, 16);
    }

    @Override
    public void bake(ChunkPos pos, CachedChunkData.Builder builder, double[] heights) {
        if (heights == null) { // consider heights array to be filled with NaNs
            Arrays.fill(builder.waterDepth(), (byte)
                    (CachedChunkData.WATERDEPTH_TYPE_OCEAN | ~CachedChunkData.WATERDEPTH_TYPE_MASK));
            return; // we assume the builder's heights are already all set to the blank height value
        }

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                double height = heights[x * 16 + z];
                if (!Double.isNaN(height)) {
                    builder.surfaceHeight(x, z, floorI(height));
                } else {
                    builder.updateOceanDepth(x, z, 0);
                }
            }
        }
    }
}
