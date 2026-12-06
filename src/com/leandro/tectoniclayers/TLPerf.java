package com.leandro.tectoniclayers;

import com.leandro.tectoniclayers.stack.StackConfigStore;
import com.leandro.tectoniclayers.worldgen.ShiftedWorldGenLevel;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.tags.BlockTags;

/**
 * Performance helpers added by the "Optimized" build of Tectonic Layers.
 *
 * Every helper here returns exactly what the original code computed; it only avoids
 * recomputing values that cannot change between calls (band layout, config lookups,
 * RandomState / generator instances, biome noise samples) or skips work whose result
 * is known in advance (all-air sections in heightmap scans).
 */
public final class TLPerf {
    private TLPerf() {
    }

    // ------------------------------------------------------------------------------------
    // Band layout cache (TectonicLayersMod.bands() used to rebuild this list on every call,
    // which happened for every generated block).
    // ------------------------------------------------------------------------------------

    private record BandsSnapshot(
        Object layout, Object config, MinecraftServer server, ServerLevel overworld, int levelCount, List<TectonicLayersMod.BandRef> bands
    ) {
    }

    private static volatile BandsSnapshot bandsSnapshot;

    /** Called from the patched TectonicLayersMod.bands(). */
    public static List<TectonicLayersMod.BandRef> bands(Object layout, Object config, MinecraftServer server) {
        ServerLevel overworld = server == null ? null : server.getLevel(Level.OVERWORLD);
        int levelCount = server == null ? -1 : server.levelKeys().size();
        BandsSnapshot snapshot = bandsSnapshot;
        if (snapshot != null
            && snapshot.layout == layout
            && snapshot.config == config
            && snapshot.server == server
            && snapshot.overworld == overworld
            && snapshot.levelCount == levelCount) {
            return snapshot.bands;
        }

        List<TectonicLayersMod.BandRef> bands = TectonicLayersMod.bands$tlperfUncached();
        bandsSnapshot = new BandsSnapshot(layout, config, server, overworld, levelCount, bands);
        return bands;
    }

    /** Immutable per-chunk classifier equivalent to TectonicLayersMod.stackedBandForBlockY. */
    public static final class BandClassifier {
        private final int[] minY;
        private final int[] maxYExclusive;
        private final TectonicLayersMod.StackedBand[] result;

        private BandClassifier(List<TectonicLayersMod.BandRef> bands) {
            int n = bands.size();
            this.minY = new int[n];
            this.maxYExclusive = new int[n];
            this.result = new TectonicLayersMod.StackedBand[n];
            for (int i = 0; i < n; i++) {
                TectonicLayersMod.BandRef band = bands.get(i);
                this.minY[i] = band.minY();
                this.maxYExclusive[i] = band.maxYExclusive();
                this.result[i] = toStackedBand(band.stemKey());
            }
        }

        public TectonicLayersMod.StackedBand classify(int blockY) {
            for (int i = 0; i < this.minY.length; i++) {
                if (blockY >= this.minY[i] && blockY < this.maxYExclusive[i]) {
                    return this.result[i];
                }
            }

            return TectonicLayersMod.StackedBand.OVERWORLD;
        }
    }

    private static TectonicLayersMod.StackedBand toStackedBand(ResourceKey<LevelStem> stem) {
        if (stem == null || stem == LevelStem.OVERWORLD) {
            return TectonicLayersMod.StackedBand.OVERWORLD;
        } else if (stem == LevelStem.NETHER) {
            return TectonicLayersMod.StackedBand.NETHER;
        } else {
            return stem == LevelStem.END ? TectonicLayersMod.StackedBand.END : TectonicLayersMod.StackedBand.OVERWORLD;
        }
    }

    private record ClassifierHolder(List<TectonicLayersMod.BandRef> source, BandClassifier classifier) {
    }

    private static volatile ClassifierHolder classifierHolder;

    public static BandClassifier bandClassifier() {
        List<TectonicLayersMod.BandRef> bands = TectonicLayersMod.bands();
        ClassifierHolder holder = classifierHolder;
        if (holder != null && holder.source == bands) {
            return holder.classifier;
        }

        BandClassifier built = new BandClassifier(bands);
        classifierHolder = new ClassifierHolder(bands, built);
        return built;
    }

    // ------------------------------------------------------------------------------------
    // Config lookups
    // ------------------------------------------------------------------------------------

    private static final Map<ResourceKey<LevelStem>, ResourceKey<Level>> DIMENSION_KEYS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<LevelStem>, String> STEM_IDS = new ConcurrentHashMap<>();

    /** ResourceKey.create interns its result, so returning a memoized key yields the identical object. */
    public static ResourceKey<Level> dimensionKeyForStem(ResourceKey<LevelStem> stem) {
        if (stem == null) {
            return null;
        }

        ResourceKey<Level> key = DIMENSION_KEYS.get(stem);
        if (key == null) {
            key = TectonicLayersMod.getDimensionKeyForStem$tlperfUncached(stem);
            if (key != null) {
                DIMENSION_KEYS.put(stem, key);
            }
        }

        return key;
    }

    /** Same as StackConfigStore.containsStem, without building the id string each call. */
    public static boolean containsStem(StackConfigStore.StackConfigData data, ResourceKey<LevelStem> stem) {
        return data.stackTopToBottom().contains(STEM_IDS.computeIfAbsent(stem, s -> s.location().toString()));
    }

    private record StemMemo(List<String> stack, ResourceKey<LevelStem> above, ResourceKey<LevelStem> below) {
    }

    private static volatile StemMemo stemMemo;

    private static StemMemo stemMemo(StackConfigStore.StackConfigData data) {
        List<String> stack = data.stackTopToBottom();
        StemMemo memo = stemMemo;
        if (memo != null && memo.stack.equals(stack)) {
            return memo;
        }

        memo = new StemMemo(
            List.copyOf(stack),
            StackConfigStore.stemAboveOverworldOrNull$tlperfUncached(data),
            StackConfigStore.stemBelowOverworldOrNull$tlperfUncached(data)
        );
        stemMemo = memo;
        return memo;
    }

    public static ResourceKey<LevelStem> stemAboveOverworldOrNull(StackConfigStore.StackConfigData data) {
        return stemMemo(data).above;
    }

    public static ResourceKey<LevelStem> stemBelowOverworldOrNull(StackConfigStore.StackConfigData data) {
        return stemMemo(data).below;
    }

    // ------------------------------------------------------------------------------------
    // RandomState / generator reuse for the native Nether/End passes. Vanilla shares one
    // RandomState and one generator across all worker threads, so sharing is safe and
    // produces identical results.
    // ------------------------------------------------------------------------------------

    private record IdentityKey(Object a, Object b, long c) {
        @Override
        public boolean equals(Object o) {
            return o instanceof IdentityKey k && k.a == this.a && k.b == this.b && k.c == this.c;
        }

        @Override
        public int hashCode() {
            return (System.identityHashCode(this.a) * 31 + System.identityHashCode(this.b)) * 31 + Long.hashCode(this.c);
        }
    }

    private static final int MAX_CACHED = 32;
    private static final ConcurrentHashMap<IdentityKey, RandomState> RANDOM_STATES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<IdentityKey, NoiseBasedChunkGenerator> GENERATORS = new ConcurrentHashMap<>();

    public static RandomState randomState(NoiseGeneratorSettings settings, HolderGetter<NormalNoise.NoiseParameters> noises, long seed) {
        IdentityKey key = new IdentityKey(settings, noises, seed);
        RandomState state = RANDOM_STATES.get(key);
        if (state == null) {
            state = RandomState.create(settings, noises, seed);
            if (RANDOM_STATES.size() >= MAX_CACHED) {
                RANDOM_STATES.clear();
            }

            RandomState raced = RANDOM_STATES.putIfAbsent(key, state);
            if (raced != null) {
                state = raced;
            }
        }

        return state;
    }

    public static NoiseBasedChunkGenerator noiseGenerator(BiomeSource biomeSource, Holder<NoiseGeneratorSettings> settings) {
        IdentityKey key = new IdentityKey(biomeSource, settings, 0L);
        NoiseBasedChunkGenerator generator = GENERATORS.get(key);
        if (generator == null) {
            generator = new NoiseBasedChunkGenerator(biomeSource, settings);
            if (GENERATORS.size() >= MAX_CACHED) {
                GENERATORS.clear();
            }

            NoiseBasedChunkGenerator raced = GENERATORS.putIfAbsent(key, generator);
            if (raced != null) {
                generator = raced;
            }
        } else {
            // Re-apply the global side effect the constructor hook had on every construction.
            if (settings.is(NoiseGeneratorSettings.NETHER)) {
                TectonicLayersMod.setNetherBiomeSource(biomeSource);
            } else if (settings.is(NoiseGeneratorSettings.END)) {
                TectonicLayersMod.setEndBiomeSource(biomeSource);
            }
        }

        return generator;
    }

    // ------------------------------------------------------------------------------------
    // Biome noise memoization. A BiomeManager built from a raw BiomeSource samples the
    // multi-noise climate for 8 quart cells on every getBiome() call. The source is a pure
    // function of (x, y, z) during a chunk's generation, so caching per quart is exact.
    // ------------------------------------------------------------------------------------

    public static BiomeManager biomeManager(BiomeManager.NoiseBiomeSource source, long biomeZoomSeed) {
        return new BiomeManager(new MemoNoiseBiomeSource(source), biomeZoomSeed);
    }

    private static final class MemoNoiseBiomeSource implements BiomeManager.NoiseBiomeSource {
        private static final int MAX_ENTRIES = 1 << 16;
        private final BiomeManager.NoiseBiomeSource delegate;
        private final Thread owner = Thread.currentThread();
        private final Long2ObjectOpenHashMap<Holder<Biome>> cache = new Long2ObjectOpenHashMap<>();

        private MemoNoiseBiomeSource(BiomeManager.NoiseBiomeSource delegate) {
            this.delegate = delegate;
        }

        @Override
        public Holder<Biome> getNoiseBiome(int x, int y, int z) {
            if (Thread.currentThread() != this.owner) {
                return this.delegate.getNoiseBiome(x, y, z);
            }

            long key = ((long)x & 0x3FFFFFL) << 42 | ((long)z & 0x3FFFFFL) << 20 | (long)y & 0xFFFFFL;
            Holder<Biome> biome = this.cache.get(key);
            if (biome == null) {
                biome = this.delegate.getNoiseBiome(x, y, z);
                if (this.cache.size() >= MAX_ENTRIES) {
                    this.cache.clear();
                }

                this.cache.put(key, biome);
            }

            return biome;
        }
    }

    // ------------------------------------------------------------------------------------
    // ShiftedWorldGenLevel.getHeight: same top-down scan, but whole all-air sections are
    // skipped (air never matches any heightmap predicate) and the chunk is resolved once.
    // ------------------------------------------------------------------------------------

    public static int shiftedHeight(ShiftedWorldGenLevel level, Heightmap.Types type, int x, int z) {
        if (level.delegate().getClass() != WorldGenRegion.class) {
            return level.getHeight$tlperfOrig(type, x, z);
        }

        int nativeMinY = level.getMinBuildHeight();
        int nativeMaxY = nativeMinY + level.getHeight() - 1;
        ChunkAccess chunk = ((WorldGenRegion)level.delegate()).getChunk(x >> 4, z >> 4);
        int chunkMinY = chunk.getMinBuildHeight();
        int chunkMaxYExclusive = chunk.getMaxBuildHeight();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int nativeY = nativeMaxY; nativeY >= nativeMinY; nativeY--) {
            int stackedY = level.toStackedY(nativeY);
            if (stackedY < chunkMinY || stackedY >= chunkMaxYExclusive) {
                continue; // VOID_AIR / AIR: never matches
            }

            if (chunk.getSection(chunk.getSectionIndex(stackedY)).hasOnlyAir()) {
                int sectionBottom = stackedY & ~15;
                nativeY -= stackedY - sectionBottom;
                continue;
            }

            cursor.set(x, stackedY, z);
            BlockState state = chunk.getBlockState(cursor);
            FluidState fluid = state.getFluidState();
            boolean matches = switch (type) {
                case WORLD_SURFACE, WORLD_SURFACE_WG -> !state.isAir();
                case OCEAN_FLOOR, OCEAN_FLOOR_WG -> state.blocksMotion();
                case MOTION_BLOCKING -> state.blocksMotion() || !fluid.isEmpty();
                case MOTION_BLOCKING_NO_LEAVES -> (state.blocksMotion() || !fluid.isEmpty()) && !state.is(BlockTags.LEAVES);
            };
            if (matches) {
                return nativeY + 1;
            }
        }

        return nativeMinY;
    }
}
