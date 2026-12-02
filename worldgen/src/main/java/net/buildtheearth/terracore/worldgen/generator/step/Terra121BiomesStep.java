package net.buildtheearth.terracore.worldgen.generator.step;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import lombok.NonNull;
import net.buildtheearth.terracore.geo.CornerBoundingBox2d;
import net.buildtheearth.terracore.geo.bvh.Bounds2d;
import net.buildtheearth.terracore.geo.projection.OutOfProjectionBoundsException;
import net.buildtheearth.terracore.minecraft.Biome;
import net.buildtheearth.terracore.minecraft.ChunkPos;
import net.buildtheearth.terracore.worldgen.dataset.IScalarDataset;
import net.buildtheearth.terracore.worldgen.generator.*;

/**
 * Implementation of {@link EarthGenerationPipelineStep} that generates the same Biomes as legacy terra121,
 * adapted for modern Minecraft versions.
 *
 * @author DaPorkchop_, Smyler
 */
public class Terra121BiomesStep implements EarthGenerationPipelineStep<Terra121BiomesStep.Data> {

    // Biomes used by this filter
    private static final Biome OCEAN = Biome.parse("ocean"),
            PLAINS = Biome.parse("plains"),
            DESERT = Biome.parse("desert"),
            FOREST = Biome.parse("forest"),
            TAIGA = Biome.parse("taiga"),
            SWAMP = Biome.parse("swamp"),
            SNOWY_PLAINS = Biome.parse("snowy_plains"),
            FROZEN_PEAKS = Biome.parse("frozen_peaks"),
            JUNGLE = Biome.parse("jungle"),
            SNOWY_TAIGA = Biome.parse("snowy_taiga"),
            SAVANNA = Biome.parse("savanna"),
            BADLANDS = Biome.parse("badlands");

    @Override
    public CompletableFuture<Terra121BiomesStep.Data> load(
            ChunkPos pos, GeneratorDatasets datasets, Bounds2d bounds, CornerBoundingBox2d boundsGeo)
            throws OutOfProjectionBoundsException {
        CompletableFuture<double[]> precipitationFuture = datasets.<IScalarDataset>getCustom(
                        EarthGeneratorPipelines.KEY_DATASET_TERRA121_PRECIPITATION)
                .getAsync(boundsGeo, 16, 16);
        CompletableFuture<double[]> soilFuture = datasets.<IScalarDataset>getCustom(
                        EarthGeneratorPipelines.KEY_DATASET_TERRA121_SOIL)
                .getAsync(boundsGeo, 16, 16);
        CompletableFuture<double[]> temperatureFuture = datasets.<IScalarDataset>getCustom(
                        EarthGeneratorPipelines.KEY_DATASET_TERRA121_TEMPERATURE)
                .getAsync(boundsGeo, 16, 16);

        return CompletableFuture.allOf(precipitationFuture, soilFuture, temperatureFuture)
                .thenApply(unused -> new DataImplementation(
                        precipitationFuture.join(), soilFuture.join(), temperatureFuture.join()));
    }

    @Override
    public void bake(ChunkPos pos, CachedChunkData.Builder builder, Terra121BiomesStep.Data data) {
        Biome[] biomes = builder.biomes();
        switch (data) {
            case null -> Arrays.fill(biomes, EarthGeneratorPipelines.BIOME_OPTIONS.defaultBiome);
            case DataImplementation(double[] precipitation, double[] soil, double[] temperature) -> {
                for (int i = 0; i < 16 * 16; i++) {
                    biomes[i] = this.classify(precipitation[i], soil[i], temperature[i]);
                }
            }
        }
    }

    /**
     * This monstrosity of a piece of garbage is copied directly from the original Terra121 biome provider.
     */
    protected Biome classify(double precipitation, double soil, double temperature) {
        switch ((int) soil) {
            case 0: // Ocean
                return OCEAN;
            case 1: // Shifting Sand
                return DESERT;
            case 2: // Rock
                return DESERT; // cant find it (rock mountains)
            case 3: // Ice
                return FROZEN_PEAKS;
            case 5:
            case 6:
            case 7: // Permafrost
                return SNOWY_PLAINS;
            case 10:
                return JUNGLE;
            case 11:
            case 12:
                return PLAINS;
            case 15:
                if (temperature < 5) {
                    return SNOWY_TAIGA;
                } else if (temperature > 15) {
                    return SWAMP;
                }
                return FOREST;
            case 16:
            case 17:
            case 18:
            case 19:
                if (temperature < 15) {
                    if (temperature < 0) {
                        return SNOWY_TAIGA;
                    }
                    return SWAMP;
                }
                if (temperature > 20) {
                    return SWAMP;
                }
                return FOREST;
            case 29:
            case 30:
            case 31:
            case 32:
            case 33:
                return SAVANNA;
            case 34:
                return JUNGLE;
            case 41:
            case 42:
            case 43:
            case 44:
            case 45:
                return PLAINS;
            case 50:
                return SNOWY_TAIGA;
            case 51: // salt flats always desert
                return DESERT;
            case 52:
            case 53:
            case 55:
            case 99: // hot and dry
                if (temperature < 2) {
                    return SNOWY_TAIGA;
                } else if (temperature < 5) {
                    return TAIGA;
                } else if (precipitation < 5) {
                    return DESERT;
                }
                return BADLANDS; // TODO: this soil can also be desert i.e. Saudi Arabia (base on percip?)
            case 54:
            case 56:
                return SAVANNA;
            case 60:
            case 61:
            case 62:
            case 63:
            case 64:
                if (temperature < 10) {
                    return TAIGA;
                }
                return FOREST;
            case 70:
            case 72:
            case 73:
            case 74:
            case 75:
            case 76:
            case 77:
                return PLAINS;
            case 13:
            case 40:
            case 71:
            case 80:
            case 95:
            case 98:
                return SWAMP;
            case 81:
            case 83:
            case 84:
            case 86:
                return FOREST;
            case 82:
            case 85:
                return PLAINS;
            case 90:
            case 91:
            case 92:
            case 93:
            case 94:
                return FOREST;
            case 96:
                return SAVANNA;
            case 97:
                return DESERT;
        }

        return PLAINS;
    }

    /**
     * An opaque datatype that holds the data loaded {@link Terra121BiomesStep}.
     *
     * @author Smyler
     */
    public sealed interface Data permits DataImplementation {}

    // The interface is public, its implementation private.
    // This keeps the public API clean as it avoids exposing private types in generic parameters.
    // The interface is sealed, so it is also safe, we remain in control of the implementation.
    private record DataImplementation(
            double @NonNull [] precipitation, double @NonNull [] soil, double @NonNull [] temperature)
            implements Data {}
}
