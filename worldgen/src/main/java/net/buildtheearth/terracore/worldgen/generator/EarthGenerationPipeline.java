package net.buildtheearth.terracore.worldgen.generator;

import static net.daporkchop.lib.common.util.PorkUtil.uncheckedCast;

import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import lombok.NonNull;
import net.buildtheearth.terracore.geo.CornerBoundingBox2d;
import net.buildtheearth.terracore.geo.bvh.Bounds2d;
import net.buildtheearth.terracore.geo.projection.OutOfProjectionBoundsException;
import net.buildtheearth.terracore.minecraft.ChunkPos;
import net.buildtheearth.terracore.worldgen.generator.step.EarthGenerationPipelineStep;

/**
 * A world generation pipeline that orchestrates {@link EarthGenerationPipelineStep pipeline steps}
 * to asynchronously load data and write it in sequence to {@link CachedChunkData} objects.
 *
 * @author DaPorkchop_
 */
public class EarthGenerationPipeline {
    private final GeneratorDatasets datasets;
    private final EarthGenerationPipelineStep<?>[] steps;

    /**
     * Constructs a new generation pipeline that uses datasets and steps from a
     * {@link EarthGeneratorSettings} instance.
     *
     * @param settings the settings to build the pipeline from
     */
    public EarthGenerationPipeline(@NonNull EarthGeneratorSettings settings) {
        this.datasets = settings.datasets();
        this.steps = EarthGeneratorPipelines.steps(settings);
    }

    /**
     * Construct a new ChunkDataLoader manually with custom datasets and steps.
     *
     * @param datasets Datasets that the ChunkDataLoader should use to retreat data
     * @param steps Data bakers which get executed for each chunk
     */
    public EarthGenerationPipeline(
            @NonNull GeneratorDatasets datasets, @NonNull EarthGenerationPipelineStep<?>[] steps) {
        this.datasets = datasets;
        this.steps = steps;
    }

    /**
     * Asynchronously generate the data for a chunk.
     *
     * @param pos the position of the chunk in the Minecraft world
     *
     * @return a future that will be completed with the chunk data
     */
    public CompletableFuture<CachedChunkData> generate(@NonNull ChunkPos pos) {
        return this.getFuture(pos, this.datasets);
    }

    private CompletableFuture<CachedChunkData> getFuture(ChunkPos pos, GeneratorDatasets datasets) {
        // i used the future to create the future
        return CompletableFuture.supplyAsync(() -> {
                    int baseX = ChunkPos.cubeToMinBlock(pos.x());
                    int baseZ = ChunkPos.cubeToMinBlock(pos.z());

                    CompletableFuture<?>[] futures = new CompletableFuture[this.steps.length];
                    try {
                        Bounds2d chunkBounds = Bounds2d.of(baseX, baseX + 16, baseZ, baseZ + 16);
                        CornerBoundingBox2d chunkBoundsGeo = chunkBounds
                                .toCornerBB(datasets.projection(), false)
                                .toGeo();

                        for (int i = 0; i < this.steps.length; i++) {
                            try {
                                futures[i] = this.steps[i].load(pos, datasets, chunkBounds, chunkBoundsGeo);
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

                        for (int i = 0; i < this.steps.length; i++) {
                            CompletableFuture<?> stepFuture = futures[i];
                            this.steps[i].bake(
                                    pos, builder, stepFuture != null ? uncheckedCast(stepFuture.join()) : null);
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
}
