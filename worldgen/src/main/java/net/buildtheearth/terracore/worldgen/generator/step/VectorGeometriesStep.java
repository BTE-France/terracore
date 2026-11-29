package net.buildtheearth.terracore.worldgen.generator.step;

import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import net.buildtheearth.terracore.geo.CornerBoundingBox2d;
import net.buildtheearth.terracore.geo.bvh.BVH;
import net.buildtheearth.terracore.geo.bvh.Bounds2d;
import net.buildtheearth.terracore.geo.projection.OutOfProjectionBoundsException;
import net.buildtheearth.terracore.minecraft.ChunkPos;
import net.buildtheearth.terracore.worldgen.dataset.IElementDataset;
import net.buildtheearth.terracore.worldgen.dataset.vector.geometry.VectorGeometry;
import net.buildtheearth.terracore.worldgen.generator.CachedChunkData;
import net.buildtheearth.terracore.worldgen.generator.EarthGeneratorPipelines;
import net.buildtheearth.terracore.worldgen.generator.GeneratorDatasets;

/**
 * This {@link EarthGenerationPipelineStep step} draws vector geometries as surface blocks in the Minecraft world.
 * It is typically used to generate roads, paths, building outlines or other features from OpenStreetMap data.
 *
 * @author DaPorkchop_
 */
public class VectorGeometriesStep implements EarthGenerationPipelineStep<BVH<VectorGeometry>[]> {
    @Override
    public CompletableFuture<BVH<VectorGeometry>[]> load(
            ChunkPos pos, GeneratorDatasets datasets, Bounds2d bounds, CornerBoundingBox2d boundsGeo)
            throws OutOfProjectionBoundsException {
        return datasets.<IElementDataset<BVH<VectorGeometry>>>getCustom(EarthGeneratorPipelines.KEY_DATASET_OSM_PARSED)
                .getAsync(bounds.expand(16.0d)
                        .toCornerBB(datasets.projection(), false)
                        .toGeo());
    }

    @Override
    public void bake(ChunkPos pos, CachedChunkData.Builder builder, BVH<VectorGeometry>[] regions) {
        if (regions == null) { // there's no data in this chunk... we're going to assume it's completely out of bounds
            Arrays.fill(builder.waterDepth(), (byte)
                    (CachedChunkData.WATERDEPTH_TYPE_OCEAN | ~CachedChunkData.WATERDEPTH_TYPE_MASK));
            return;
        }

        int baseX = pos.getMinBlockX();
        int baseZ = pos.getMinBlockZ();
        Bounds2d chunkBounds = Bounds2d.of(baseX, baseX + 16, baseZ, baseZ + 16);

        Set<VectorGeometry> elements = new TreeSet<>();
        for (BVH<VectorGeometry> region : regions) {
            region.forEachIntersecting(chunkBounds, elements::add);
        }
        elements.forEach(element -> element.apply(builder, pos.x(), pos.z(), chunkBounds));
    }
}
