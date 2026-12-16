package dev.sixik.unigui.backend.minecraft_impl;

import dev.sixik.unigui.api.scene.StructureNode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Generates an in-memory vanilla chunk for Minecraft 26.3 using an arbitrary seed without
 * mutating the active {@link ServerLevel}.
 */
public final class MinecraftChunkPreviewGenerator {
    private static final int MAX_ZONE_CHUNKS_AXIS = 32;

    private MinecraftChunkPreviewGenerator() {
    }

    /**
     * Checks whether a local integrated server level is currently loaded for chunk preview generation.
     *
     * @return {@code true} if the player is currently inside an accessible singleplayer world
     */
    public static boolean isWorldAvailable() {
        return resolveServerLevel() != null;
    }

    /**
     * @return active world seed, or {@code 0L} if no local world is open
     */
    public static long currentWorldSeed() {
        ServerLevel level = resolveServerLevel();
        return level != null ? level.getSeed() : 0L;
    }

    /**
     * @return player's current chunk X coordinate, or {@code 0} when unavailable
     */
    public static int playerChunkX() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.player != null ? mc.player.chunkPosition().x() : 0;
    }

    /**
     * @return player's current chunk Z coordinate, or {@code 0} when unavailable
     */
    public static int playerChunkZ() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.player != null ? mc.player.chunkPosition().z() : 0;
    }

    /**
     * Runs vanilla 26.3 terrain + feature generation asynchronously for a {@code chunksX x chunksZ}
     * chunk region centered at {@code (chunkX, chunkZ)} using the supplied seed.
     *
     * @param seed    seed to generate terrain with
     * @param chunkX  center chunk X
     * @param chunkZ  center chunk Z
     * @param chunksX region width in chunks (clamped to {@code [1, 32]})
     * @param chunksZ region depth in chunks (clamped to {@code [1, 32]})
     * @return future completing with extracted non-air block states for the requested region
     */
    public static CompletableFuture<ChunkPreviewData> generate(
            long seed, int chunkX, int chunkZ, int chunksX, int chunksZ) {
        ServerLevel serverLevel = resolveServerLevel();
        if (serverLevel == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Need open in world"));
        }

        int clampedX = clampAxis(chunksX);
        int clampedZ = clampAxis(chunksZ);
        return CompletableFuture.supplyAsync(() -> generateSync(serverLevel, seed, chunkX, chunkZ, clampedX, clampedZ),
                Util.backgroundExecutor());
    }

    private static int clampAxis(int axis) {
        return Math.max(1, Math.min(MAX_ZONE_CHUNKS_AXIS, axis));
    }

    private static @Nullable ServerLevel resolveServerLevel() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return null;
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null) return null;
        ServerLevel dimLevel = server.getLevel(mc.level.dimension());
        return dimLevel != null ? dimLevel : server.overworld();
    }

    private static ChunkPreviewData generateSync(
            ServerLevel serverLevel, long seed, int chunkX, int chunkZ, int chunksX, int chunksZ) {
        long startNanos = System.nanoTime();
        ChunkGenerator generator = serverLevel.getChunkSource().getGenerator();
        PalettedContainerFactory palettedFactory = PalettedContainerFactory.create(serverLevel.registryAccess());

        RandomState randomState = (generator instanceof NoiseBasedChunkGenerator noiseGen)
                ? RandomState.create(
                serverLevel.registryAccess().lookupOrThrow(Registries.NOISE),
                seed,
                noiseGen.generatorSettings().value())
                : serverLevel.getChunkSource().randomState();

        ChunkStep terrainStep = ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.TERRAIN);
        ChunkStep featuresStep = ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES);
        int terrainDepRadius = Math.max(1, terrainStep.directDependencies().getRadius());
        int featureDepRadius = Math.max(1, featuresStep.directDependencies().getRadius());

        int minOffsetX = -(chunksX / 2);
        int maxOffsetX = minOffsetX + chunksX - 1;
        int minOffsetZ = -(chunksZ / 2);
        int maxOffsetZ = minOffsetZ + chunksZ - 1;

        int terrainMinX = chunkX + minOffsetX - 1;
        int terrainMaxX = chunkX + maxOffsetX + 1;
        int terrainMinZ = chunkZ + minOffsetZ - 1;
        int terrainMaxZ = chunkZ + maxOffsetZ + 1;

        int biomeMinX = terrainMinX - 1;
        int biomeMaxX = terrainMaxX + 1;
        int biomeMinZ = terrainMinZ - 1;
        int biomeMaxZ = terrainMaxZ + 1;

        Map<ChunkPos, ProtoChunk> chunks = new HashMap<>();
        for (int cz = biomeMinZ; cz <= biomeMaxZ; cz++) {
            for (int cx = biomeMinX; cx <= biomeMaxX; cx++) {
                ChunkPos pos = new ChunkPos(cx, cz);
                ProtoChunk proto = new ProtoChunk(pos, UpgradeData.EMPTY, serverLevel, palettedFactory, null);
                chunks.put(pos, proto);
            }
        }

        // Empty structure manager so preview stays deterministic and independent of existing world saves.
        StructureManager emptyStructures = new StructureManager(serverLevel, new WorldOptions(seed, false, false), null);
        net.minecraft.world.level.levelgen.blending.Blender noBlend =
                net.minecraft.world.level.levelgen.blending.Blender.empty();

        for (int cz = biomeMinZ; cz <= biomeMaxZ; cz++) {
            for (int cx = biomeMinX; cx <= biomeMaxX; cx++) {
                ProtoChunk proto = chunks.get(new ChunkPos(cx, cz));
                generator.createBiomes(randomState, noBlend, emptyStructures, proto).join();
                proto.setPersistedStatus(ChunkStatus.BIOMES);
            }
        }

        EnumSet<Heightmap.Types> terrainHeightmaps = EnumSet.of(
                Heightmap.Types.MOTION_BLOCKING,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Heightmap.Types.OCEAN_FLOOR,
                Heightmap.Types.WORLD_SURFACE);

        for (int cz = terrainMinZ; cz <= terrainMaxZ; cz++) {
            for (int cx = terrainMinX; cx <= terrainMaxX; cx++) {
                ProtoChunk target = chunks.get(new ChunkPos(cx, cz));
                StaticCache2D<GenerationChunkHolder> terrainCache = buildRegionCache(
                        cx, cz, terrainDepRadius, chunks, serverLevel, palettedFactory);
                WorldGenRegion region = new SeededWorldGenRegion(serverLevel, terrainCache, terrainStep, target, seed);
                Set<net.minecraft.core.Holder<Biome>> possibleBiomes = new HashSet<>();
                for (int bz = cz - 1; bz <= cz + 1; bz++) {
                    for (int bx = cx - 1; bx <= cx + 1; bx++) {
                        ProtoChunk neighbor = chunks.get(new ChunkPos(bx, bz));
                        if (neighbor != null) neighbor.collectBiomesInPalette(possibleBiomes);
                    }
                }
                generator.buildTerrain(target, noBlend, randomState,
                        emptyStructures.forWorldGenRegion(region),
                        region.getBiomeManager(), region, possibleBiomes).join();
                Heightmap.primeHeightmaps(target, terrainHeightmaps);
                target.setPersistedStatus(ChunkStatus.TERRAIN);
            }
        }

        for (int fz = chunkZ + minOffsetZ; fz <= chunkZ + maxOffsetZ; fz++) {
            for (int fx = chunkX + minOffsetX; fx <= chunkX + maxOffsetX; fx++) {
                ProtoChunk target = chunks.get(new ChunkPos(fx, fz));
                StaticCache2D<GenerationChunkHolder> featureCache = buildRegionCache(
                        fx, fz, featureDepRadius, chunks, serverLevel, palettedFactory);
                WorldGenRegion featureRegion = new SeededWorldGenRegion(
                        serverLevel, featureCache, featuresStep, target, seed);
                try {
                    generator.applyBiomeDecoration(featureRegion, target,
                            emptyStructures.forWorldGenRegion(featureRegion));
                    target.setPersistedStatus(ChunkStatus.FEATURES);
                } catch (Throwable ignored) {
                    // Keep generated terrain intact even if an optional biome feature probes loaded world state.
                }
            }
        }

        ProtoChunk centerChunk = chunks.get(new ChunkPos(chunkX, chunkZ));
        int sizeX = chunksX * 16;
        int sizeZ = chunksZ * 16;
        int minY = serverLevel.getMinY();
        int height = serverLevel.getHeight();
        List<StructureNode.SectionUpdate> sections = new ArrayList<>();
        int nonAir = 0;

        for (int dz = minOffsetZ; dz <= maxOffsetZ; dz++) {
            for (int dx = minOffsetX; dx <= maxOffsetX; dx++) {
                ProtoChunk subChunk = chunks.get(new ChunkPos(chunkX + dx, chunkZ + dz));
                LevelChunkSection[] source = subChunk.getSections();
                for (int sy = 0; sy < source.length; sy++) {
                    LevelChunkSection section = source[sy];
                    if (section.hasOnlyAir()) continue;
                    Object[] states = new Object[StructureNode.Section.VOLUME];
                    int count = copySection(section, states);
                    if (count != 0) {
                        sections.add(new StructureNode.SectionUpdate(dx, (minY >> 4) + sy, dz, states));
                        nonAir += count;
                    }
                }
            }
        }

        int surfaceY = centerChunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, 8, 8);
        if (surfaceY <= minY) surfaceY = Math.max(minY + 64, 64);

        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
        return new ChunkPreviewData(chunkX, chunkZ, sizeX, sizeZ, seed, minY, height, surfaceY, nonAir, elapsedMs, sections);
    }

    /**
     * Copies occupied cells from the chunk palette into the preview's section order.
     *
     * @param source Minecraft section in the generated chunk
     * @param states empty destination array of 4096 states in structure cell order
     * @return the number of non-air cells copied
     */
    private static int copySection(LevelChunkSection source, Object[] states) {
        int count = 0;
        for (int index = 0; index < states.length; index++) {
            BlockState state = source.getBlockState(StructureNode.Section.localX(index),
                    StructureNode.Section.localY(index), StructureNode.Section.localZ(index));
            if (!state.isAir()) {
                states[index] = state;
                count++;
            }
        }
        return count;
    }

    private static StaticCache2D<GenerationChunkHolder> buildRegionCache(
            int centerX,
            int centerZ,
            int radius,
            Map<ChunkPos, ProtoChunk> chunks,
            ServerLevel serverLevel,
            PalettedContainerFactory palettedFactory) {
        return StaticCache2D.create(centerX, centerZ, radius, (x, z) -> {
            ChunkPos pos = new ChunkPos(x, z);
            ProtoChunk cached = chunks.computeIfAbsent(pos,
                    key -> new ProtoChunk(key, UpgradeData.EMPTY, serverLevel, palettedFactory, null));
            return new PreviewChunkHolder(pos, cached);
        });
    }

    private static final class PreviewChunkHolder extends GenerationChunkHolder {
        private final ChunkAccess chunk;

        private PreviewChunkHolder(ChunkPos pos, ChunkAccess chunk) {
            super(pos);
            this.chunk = chunk;
        }

        @Override
        public @Nullable ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) {
            return chunk;
        }

        @Override
        protected void addSaveDependency(CompletableFuture<?> future) {
        }

        @Override
        public int getTicketLevel() {
            return 0;
        }

        @Override
        public int getQueueLevel() {
            return 0;
        }
    }

    private static final class SeededWorldGenRegion extends WorldGenRegion {
        private final long customSeed;
        private final BiomeManager customBiomeManager;

        private SeededWorldGenRegion(ServerLevel level, StaticCache2D<GenerationChunkHolder> cache,
                                     ChunkStep step, ChunkAccess center, long customSeed) {
            super(level, cache, step, center);
            this.customSeed = customSeed;
            this.customBiomeManager = new BiomeManager(this, BiomeManager.obfuscateSeed(customSeed));
        }

        @Override
        public long getSeed() {
            return customSeed;
        }

        @Override
        public BiomeManager getBiomeManager() {
            return customBiomeManager;
        }
    }
}
