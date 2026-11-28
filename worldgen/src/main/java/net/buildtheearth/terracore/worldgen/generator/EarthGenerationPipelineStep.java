package net.buildtheearth.terracore.worldgen.generator;

import static net.daporkchop.lib.common.util.PorkUtil.*;

import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.buildtheearth.terracore.geo.CornerBoundingBox2d;
import net.buildtheearth.terracore.geo.bvh.Bounds2d;
import net.buildtheearth.terracore.geo.projection.OutOfProjectionBoundsException;
import net.buildtheearth.terracore.minecraft.ChunkPos;

/**
 * A step in the Terracore generation pipeline.
 * The pipeline runs in two phases for each chunk:
 * <ol>
 *     <li>during the <i>{@link #load(ChunkPos, GeneratorDatasets, Bounds2d, CornerBoundingBox2d) data loading}</i> phase, each pipeline step can asynchronously load the data it needs concurrently;</li>
 *     <li>then, during the <i>{@link #bake(ChunkPos, CachedChunkData.Builder, Object) backing}</i> phase, the pipeline invokes each step sequentially, so they write their data to the chunk's {@link CachedChunkData.Builder}.</li>
 * </ol>
 *
 * @param <D> the type of data loaded during the data loading phase and handed over to the backing phase
 *
 * @author DaPorkchop_
 */
public interface EarthGenerationPipelineStep<D> {

    static CompletableFuture<CachedChunkData> getFuture(
            ChunkPos pos, GeneratorDatasets datasets, EarthGenerationPipelineStep<?>[] steps) {
        // i used the future to create the future
        return CompletableFuture.supplyAsync(() -> {
                    int baseX = ChunkPos.cubeToMinBlock(pos.x());
                    int baseZ = ChunkPos.cubeToMinBlock(pos.z());

                    CompletableFuture<?>[] futures = new CompletableFuture[steps.length];
                    try {
                        Bounds2d chunkBounds = Bounds2d.of(baseX, baseX + 16, baseZ, baseZ + 16);
                        CornerBoundingBox2d chunkBoundsGeo = chunkBounds
                                .toCornerBB(datasets.projection(), false)
                                .toGeo();

                        for (int i = 0; i < steps.length; i++) {
                            try {
                                futures[i] = steps[i].load(pos, datasets, chunkBounds, chunkBoundsGeo);
                            } catch (OutOfProjectionBoundsException ignored) {
                            }
                        }
                    } catch (OutOfProjectionBoundsException ignored) {
                    }

                    boolean areAnyFuturesNull = Arrays.stream(futures).anyMatch(Objects::isNull);
                    CompletableFuture<?>[] nonNullFutures = areAnyFuturesNull
                            ? Arrays.stream(futures).filter(Objects::nonNull).toArray(CompletableFuture[]::new)
                            : futures;
                    var dataLoadingFuture = nonNullFutures.length != 0
                            ? CompletableFuture.allOf(nonNullFutures)
                            : CompletableFuture.completedFuture(null);

                    var future = dataLoadingFuture.thenApply(unused -> {
                        CachedChunkData.Builder builder = CachedChunkData.builder();

                        for (int i = 0; i < steps.length; i++) {
                            CompletableFuture<?> stepFuture = futures[i];
                            steps[i].bake(pos, builder, stepFuture != null ? uncheckedCast(stepFuture.join()) : null);
                        }

                        return builder.build();
                    });
                    future.whenComplete((data, t) -> {
                        if (t != null) {
                            GeneratorLogging.LOGGER.error("async exception while loading data", t);
                        }
                    });
                    return future;
                })
                .thenCompose(Function.identity());
    }

    /**
     * Asynchronously loads the data required to bake the data for the given chunk.
     * The object returned by this method will be passed down to {@link #bake(ChunkPos, CachedChunkData.Builder, Object)}
     * during the backing phase.
     *
     * @param pos       the position of the chunk
     * @param datasets  the datasets to use
     * @param bounds    the bounding box of the chunk (in Minecraft coordinates)
     * @param boundsGeo the bounding box of the chunk (in geographic coordinates)
     *
     * @return a {@link CompletableFuture} which will be completed with the required data and later passed down to {@link #bake(ChunkPos, CachedChunkData.Builder, Object)}
     *
     * @throws OutOfProjectionBoundsException if it is not possible to load data for the given chunk because the required dataset do not cover its area;
     *                                        causes the pipeline to ignore that step entirely during the backing phase.
     */
    CompletableFuture<D> load(ChunkPos pos, GeneratorDatasets datasets, Bounds2d bounds, CornerBoundingBox2d boundsGeo)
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
