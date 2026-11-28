package net.buildtheearth.terracore.worldgen.generator.data;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonGetter;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.json.JsonReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.google.common.collect.ImmutableSet;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import lombok.Getter;
import lombok.NonNull;
import lombok.SneakyThrows;
import net.buildtheearth.terracore.geo.CornerBoundingBox2d;
import net.buildtheearth.terracore.geo.bvh.BVH;
import net.buildtheearth.terracore.geo.bvh.Bounds2d;
import net.buildtheearth.terracore.http.Disk;
import net.buildtheearth.terracore.minecraft.Biome;
import net.buildtheearth.terracore.minecraft.ChunkPos;
import net.buildtheearth.terracore.worldgen.generator.CachedChunkData;
import net.buildtheearth.terracore.worldgen.generator.EarthGenerationPipelineStep;
import net.buildtheearth.terracore.worldgen.generator.GeneratorDatasets;
import net.buildtheearth.terracore.worldgen.util.BiomeDeserializeMixin;
import net.daporkchop.lib.common.function.io.IOFunction;
import net.daporkchop.lib.common.function.throwing.EFunction;
import org.jetbrains.annotations.Nullable;

/**
 * An implementation of {@link EarthGenerationPipelineStep} that lets end users force specific biomes within specific areas.
 * <br>
 * It reads configuration files:
 * <ul>
 *     <li>{@code biome_overrides.json5} in the configuration directory</li>
 *     <li>any {@code .json} and {@code .json5} in a {@code biome_overrides} directory in the configuration directory</li>
 * </ul>
 * The configuration files are expected to contain a JSON array of override objects.
 * Each override object must have the following keys:
 * <ul>
 *     <li>
 *         {@code bounds}: area to apply the override at, which must itself be an object with the following keys:
 *         <ul>
 *             <li>{@code minX}: the minimum <b>longitude</b> of the area;</li>
 *             <li>{@code maxX}: the maximum <b>longitude</b> of the area;</li>
 *             <li>{@code minZ}: the minimum <b>latitude</b> of the area;</li>
 *             <li>{@code maxZ}: the maximum <b>latitude</b> of the area.</li>
 *         </ul>
 *         The override will be applied to the entire surface of any chunk that intersects the area.
 *     </li>
 *     <li>{@code biome}: the biome to apply in the area.</li>
 *     <li>{@code replace}: an optional array of biomes. When specified, only the given biomes will be replaced and the others will be left untouched.</li>
 *     <li>
 *         {@code priority}: an optional number to help resolve conflicts.
 *         When multiple overrides match a chunk, the one with the lowest priority is applied and the others are ignored.
 * A priority of 0 is used if unspecified.
 *     </li>
 * </ul>
 *
 * <br>
 * Example configuration file:
 * <pre>{@code
 * [
 *     {
 *         "biome": "minecraft:hell",
 *         "bounds": {
 *             "minX": 5,
 *             "maxX": 50,
 *             "minZ": 5,
 *             "maxZ": 50
 *         },
 *         "priority": 100.0
 *     },
 *     {
 *         "biome": "minecraft:void",
 *         "replace": [ //this part is optional
 *             "minecraft:ocean",
 *             "minecraft:deep_ocean"
 *         ],
 *         "bounds": {
 *             "minX": -50,
 *             "maxX": -5,
 *             "minZ": -50,
 *             "maxZ": -5
 *         },
 *         "priority": 3.0
 *     }
 * ]}</pre>
 *
 * @see Disk#setConfigRoot(File)
 * @author DaPorkchop_, DavixDevelop, Smyler
 */
public class UserOverrideBiomeFilter implements EarthGenerationPipelineStep<UserOverrideBiomeFilter.BiomeBoundingBox> {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder()
            .configure(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY, true)
            .configure(JsonReadFeature.ALLOW_JAVA_COMMENTS, true)
            .configure(JsonReadFeature.ALLOW_LEADING_ZEROS_FOR_NUMBERS, true)
            .configure(JsonReadFeature.ALLOW_LEADING_DECIMAL_POINT_FOR_NUMBERS, true)
            .configure(JsonReadFeature.ALLOW_NON_NUMERIC_NUMBERS, true)
            .configure(JsonReadFeature.ALLOW_TRAILING_COMMA, true)
            .addMixIn(Biome.class, BiomeDeserializeMixin.class)
            .build();

    protected final BVH<BiomeBoundingBox> bvh;

    /**
     * Constructs a new {@link UserOverrideBiomeFilter}, configured from the configuration files in the config directory.
     *
     * @see Disk#setConfigRoot(File)
     */
    @SneakyThrows(IOException.class)
    public UserOverrideBiomeFilter() {
        List<URL> configSources = new ArrayList<>();
        configSources.add(UserOverrideBiomeFilter.class.getResource("biome_overrides.json5"));

        try (Stream<Path> stream = Files.list(Files.createDirectories(Disk.configFile("biome_overrides")))) {
            stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().matches(".*\\.json5?$"))
                    .map(Path::toUri)
                    .map((EFunction<URI, URL>) URI::toURL)
                    .forEach(configSources::add);
        }

        this.bvh = BVH.of(configSources.stream()
                .map((IOFunction<URL, BiomeBoundingBox[]>) url -> JSON_MAPPER.readValue(url, BiomeBoundingBox[].class))
                .flatMap(Arrays::stream)
                .toArray(BiomeBoundingBox[]::new));
    }

    @Override
    public CompletableFuture<BiomeBoundingBox> load(
            ChunkPos pos, GeneratorDatasets datasets, Bounds2d bounds, CornerBoundingBox2d boundsGeo) {
        return CompletableFuture.supplyAsync(() -> this.bvh.getAllIntersecting(boundsGeo).stream()
                .max(Comparator.naturalOrder())
                .orElse(null));
    }

    @Override
    public void bake(ChunkPos pos, CachedChunkData.Builder builder, @Nullable BiomeBoundingBox bbox) {
        // No override overlapping this chunk
        if (bbox == null) {
            return;
        }

        var biomes = builder.biomes();

        // Full override mode: all biomes are replaced
        if (bbox.replace == null) {
            Arrays.fill(biomes, bbox.biome);
            return;
        }

        // Selective override mode: replace a specific biome
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                var index = x * 16 + z;
                if (!bbox.replace.contains(biomes[index])) {
                    continue;
                }
                biomes[index] = bbox.biome;
            }
        }
    }

    /**
     * An implementation of {@link Bounds2d} that also carries information on how to replace biomes
     * within the bounding box.
     */
    @JsonDeserialize
    @JsonSerialize
    public static class BiomeBoundingBox implements Bounds2d, Comparable<BiomeBoundingBox> {
        private final Set<Biome> replace;
        private final Biome biome;
        private final Bounds2d bounds;

        @Getter(onMethod_ = {@JsonGetter})
        protected final double priority;

        @JsonCreator
        private BiomeBoundingBox(
                @JsonProperty(value = "replace", required = false) Biome[] replace,
                @JsonProperty(value = "biome", required = true) @NonNull Biome biome,
                @JsonProperty(value = "bounds", required = true) @NonNull Bounds2d bounds,
                @JsonProperty(value = "priority", defaultValue = "0.0") double priority) {
            this.replace = replace != null ? ImmutableSet.copyOf(replace) : null;
            this.biome = biome;
            this.priority = priority;
            this.bounds = bounds;
        }

        @Override
        public int compareTo(BiomeBoundingBox o) {
            return -Double.compare(this.priority, o.priority);
        }

        @JsonGetter("bounds")
        private Bounds2d bounds() {
            return this.bounds;
        }

        @Override
        public double minX() {
            return this.bounds.minX();
        }

        @Override
        public double maxX() {
            return this.bounds.maxX();
        }

        @Override
        public double minZ() {
            return this.bounds.minZ();
        }

        @Override
        public double maxZ() {
            return this.bounds.maxZ();
        }
    }
}
