package net.buildtheearth.terracore.worldgen.generator.step;

import static net.daporkchop.lib.common.math.PMath.ceilI;
import static net.daporkchop.lib.common.math.PMath.clamp;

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
 * This {@link EarthGenerationPipelineStep generation step} writes tree coverage information to the chunk data
 * as a custom attribute (a 16*16 double array), under the {@link EarthGeneratorPipelines#KEY_DATA_TREE_COVER} key.
 *
 * @author DaPorkchop_
 */
public class TreeCoverStep implements EarthGenerationPipelineStep<double[]> {
    /**
     * The surface area covered by an average tree, in meters squared.
     */
    public static final double TREE_AREA = 2.0d * 2.0d; // the surface area covered by an average tree

    public static final byte[] FALLBACK_TREE_DENSITY = new byte[16 * 16];

    static {
        Arrays.fill(FALLBACK_TREE_DENSITY, treeChance(50.0d));
    }

    static byte treeChance(double value) {
        if (Double.isNaN(value)) {
            return 0;
        }

        // value is in range [0-1]
        value *= (1.0 / TREE_AREA);

        // scale to byte range
        value *= 255.0d;

        // increase by 50%
        value *= 1.50d;

        return (byte) clamp(ceilI(value), 0, 255);
    }

    @Override
    public CompletableFuture<double[]> load(
            ChunkPos pos, GeneratorDatasets datasets, Bounds2d bounds, CornerBoundingBox2d boundsGeo)
            throws OutOfProjectionBoundsException {
        var dataset = datasets.<IScalarDataset>getCustom(EarthGeneratorPipelines.KEY_DATASET_TREE_COVER);
        return dataset.getAsync(boundsGeo, 16, 16);
    }

    @Override
    public void bake(ChunkPos pos, CachedChunkData.Builder builder, double[] treeCover) {
        byte[] arr = new byte[16 * 16];
        if (treeCover != null) {
            for (int i = 0; i < 16 * 16; i++) {
                arr[i] = treeChance(treeCover[i]);
            }
        }
        builder.putCustom(EarthGeneratorPipelines.KEY_DATA_TREE_COVER, arr);
    }
}
