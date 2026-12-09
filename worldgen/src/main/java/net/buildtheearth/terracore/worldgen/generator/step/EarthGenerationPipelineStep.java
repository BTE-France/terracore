package net.buildtheearth.terracore.worldgen.generator.step;

import java.util.concurrent.CompletableFuture;
import net.buildtheearth.terracore.geo.CornerBoundingBox2d;
import net.buildtheearth.terracore.geo.bvh.Bounds2d;
import net.buildtheearth.terracore.geo.projection.OutOfProjectionBoundsException;
import net.buildtheearth.terracore.minecraft.ChunkPos;
import net.buildtheearth.terracore.worldgen.generator.CachedChunkData;
import net.buildtheearth.terracore.worldgen.generator.GenerationContext;

/**
 * A step in the Terracore generation pipeline.
 * The pipeline runs in two phases for each chunk:
 * <ol>
 *     <li>during the <i>{@link #load(ChunkPos, GenerationContext, Bounds2d, CornerBoundingBox2d) data loading}</i> phase, each pipeline step can asynchronously load the data it needs concurrently;</li>
 *     <li>then, during the <i>{@link #bake(ChunkPos, CachedChunkData.Builder, Object) backing}</i> phase, the pipeline invokes each step sequentially, so they write their data to the chunk's {@link CachedChunkData.Builder}.</li>
 * </ol>
 *
 * @param <D> the type of data loaded during the data loading phase and handed over to the backing phase
 *
 * @author DaPorkchop_
 */
public interface EarthGenerationPipelineStep<D> {

    /**
     * Asynchronously loads the data required to bake the data for the given chunk.
     * The object returned by this method will be passed down to {@link #bake(ChunkPos, CachedChunkData.Builder, Object)}
     * during the backing phase.
     *
     * @param pos       the position of the chunk
     * @param context   the generation context, which provides access to things like the world projection
     * @param bounds    the bounding box of the chunk (in Minecraft coordinates)
     * @param boundsGeo the bounding box of the chunk (in geographic coordinates)
     *
     * @return a {@link CompletableFuture} which will be completed with the required data and later passed down to {@link #bake(ChunkPos, CachedChunkData.Builder, Object)}
     *
     * @throws OutOfProjectionBoundsException if it is not possible to load data for the given chunk because the required dataset do not cover its area;
     *                                        causes the pipeline to ignore that step entirely during the backing phase.
     */
    CompletableFuture<D> load(ChunkPos pos, GenerationContext context, Bounds2d bounds, CornerBoundingBox2d boundsGeo)
            throws OutOfProjectionBoundsException;

    /**
     * Bakes the loaded data into the chunk data for the given column.
     *
     * @param pos     the position of the column
     * @param builder the builder for the cached chunk data
     * @param data    the data to bake
     */
    void bake(ChunkPos pos, CachedChunkData.Builder builder, D data);
}
