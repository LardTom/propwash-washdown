package de.lardtom.washdown.dirt.client;

import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.dirt.DirtMap;
import de.lardtom.washdown.dirt.LevelSurface;
import de.lardtom.washdown.dirt.net.DirtChunkS2C;
import de.lardtom.washdown.dirt.net.DirtDeltaS2C;
import de.lardtom.washdown.dirt.net.DirtForgetS2C;
import de.lardtom.washdown.water.Cleaning;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class ClientDirt {
    public static final int BUILDS_PER_TICK = 8;
    public static final int LIGHT_TICKS = 10;

    private static final DirtMap MAP = new DirtMap();
    private static final Long2ObjectOpenHashMap<DecalMesh> MESHES = new Long2ObjectOpenHashMap<>();
    private static final LongOpenHashSet DIRTY = new LongOpenHashSet();
    private static @Nullable ClientLevel level;
    private static int ticks;
    private static long buildNanos;
    private static int builds;

    private ClientDirt() {
    }

    private static void sync(@Nullable ClientLevel current) {
        if (current != level) {
            MAP.clear();
            MESHES.clear();
            DIRTY.clear();
            DirtHighlight.clear();
            level = current;
        }
    }

    public static void onChunk(DirtChunkS2C payload) {
        sync(Minecraft.getInstance().level);
        if (payload.replace()) {
            MAP.removeChunk(payload.chunk());
        }
        MAP.decode(payload.faces(), false);
        MAP.drainChanges();
        DIRTY.add(payload.chunk());
    }

    public static void onDelta(DirtDeltaS2C payload) {
        sync(Minecraft.getInstance().level);
        MAP.decode(payload.faces(), false);
        for (long chunk : MAP.drainChanges().keySet()) {
            MAP.prune(chunk);
            DIRTY.add(chunk);
        }
    }

    public static void onForget(DirtForgetS2C payload) {
        sync(Minecraft.getInstance().level);
        for (long chunk : payload.chunks()) {
            MAP.removeChunk(chunk);
            MESHES.remove(chunk);
            DIRTY.remove(chunk);
        }
        MAP.drainChanges();
    }

    public static void tick(Minecraft minecraft) {
        sync(minecraft.level);
        ClientLevel current = level;
        LookReadout.tick(minecraft, current);
        DirtHighlight.tick(minecraft);
        if (current == null) {
            return;
        }
        ticks++;
        if (!DIRTY.isEmpty()) {
            int budget = BUILDS_PER_TICK;
            LongArrayList done = new LongArrayList();
            for (long chunk : DIRTY) {
                if (budget <= 0) {
                    break;
                }
                if (!current.hasChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk))) {
                    continue;
                }
                rebuild(current, chunk);
                done.add(chunk);
                budget--;
            }
            DIRTY.removeAll(done);
        }
        if (ticks % LIGHT_TICKS == 0) {
            for (DecalMesh mesh : MESHES.values()) {
                light(current, mesh);
            }
        }
    }

    private static void rebuild(ClientLevel current, long chunk) {
        long start = System.nanoTime();
        if (MAP.chunk(chunk) == null) {
            MESHES.remove(chunk);
            return;
        }
        LevelSurface surface = new LevelSurface(current);
        DecalMesh.Builder builder = DecalMesh.builder(ChunkPos.getX(chunk) * 16, 0, ChunkPos.getZ(chunk) * 16);
        MAP.forEachFace(chunk, (local, face) -> {
            BlockPos pos = DirtMap.posOf(chunk, local);
            Direction dir = DirtMap.dirOf(local);
            builder.add(pos, dir, surface.cells(pos, dir), face);
        });
        DecalMesh mesh = builder.build();
        light(current, mesh);
        if (mesh.quads() == 0) {
            MESHES.remove(chunk);
        } else {
            MESHES.put(chunk, mesh);
        }
        buildNanos += System.nanoTime() - start;
        builds++;
    }

    private static void light(Level current, DecalMesh mesh) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < mesh.faces(); i++) {
            cursor.set(mesh.lightPos(i));
            mesh.setLight(i, LightCoordsUtil.pack(current.getBrightness(LightLayer.BLOCK, cursor), current.getBrightness(LightLayer.SKY, cursor)));
        }
    }

    public static void markBlock(BlockPos pos) {
        if (!MAP.isEmpty()) {
            DIRTY.add(DirtMap.chunkKey(pos));
        }
    }

    public static void forEachFace(DirtHighlight.FaceSink sink) {
        ClientLevel current = level;
        if (current == null || MAP.isEmpty()) {
            return;
        }
        LevelSurface surface = new LevelSurface(current);
        for (long chunk : MAP.chunkKeys().toLongArray()) {
            if (!current.hasChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk))) {
                continue;
            }
            MAP.forEachFace(chunk, (local, face) -> {
                BlockPos pos = DirtMap.posOf(chunk, local);
                Direction dir = DirtMap.dirOf(local);
                sink.accept(pos, dir, surface.cells(pos, dir), face);
            });
        }
    }

    public static List<DecalMesh> meshes() {
        return new ArrayList<>(MESHES.values());
    }

    public static boolean isEmpty() {
        return MESHES.isEmpty();
    }

    public static int dripColor(Level ignored, BlockPos pos, Direction face) {
        DirtFace dirt = MAP.get(pos, face);
        DirtKind kind = dirt == null ? null : dirt.dominant();
        return kind == null ? Cleaning.DEFAULT_DRIP_COLOR : kind.color();
    }

    public static @Nullable DirtFace face(BlockPos pos, Direction dir) {
        return MAP.get(pos, dir);
    }

    public static int faceCount() {
        return MAP.faceCount();
    }

    public static String stats() {
        int quads = 0;
        for (DecalMesh mesh : MESHES.values()) {
            quads += mesh.quads();
        }
        return String.format(java.util.Locale.ROOT, "%d Flächen, %d Netze, %d Quads, %d Bauten, Bau gesamt %.2f ms", MAP.faceCount(), MESHES.size(), quads,
                builds, buildNanos / 1.0e6);
    }
}
