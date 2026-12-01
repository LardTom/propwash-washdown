package de.lardtom.washdown.dirt;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

import java.util.function.BiConsumer;

public final class DirtMap {
    public static final int LONGS_PER_FACE = 4;
    private static final int Y_OFFSET = 2048;
    private static final Direction[] DIRECTIONS = Direction.values();

    private final Long2ObjectOpenHashMap<Int2ObjectOpenHashMap<DirtFace>> chunks = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<IntOpenHashSet> changes = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<IntOpenHashSet> foamed = new Long2ObjectOpenHashMap<>();
    private int version;

    public static long chunkKey(BlockPos pos) {
        return ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);
    }

    public static int localKey(BlockPos pos, Direction dir) {
        return (pos.getX() & 15) | (pos.getZ() & 15) << 4 | dir.ordinal() << 8 | (pos.getY() + Y_OFFSET & 0xFFF) << 11;
    }

    public static BlockPos posOf(long chunk, int local) {
        int x = ChunkPos.getX(chunk) * 16 + (local & 15);
        int z = ChunkPos.getZ(chunk) * 16 + (local >>> 4 & 15);
        int y = (local >>> 11 & 0xFFF) - Y_OFFSET;
        return new BlockPos(x, y, z);
    }

    public static Direction dirOf(int local) {
        return DIRECTIONS[(local >>> 8 & 7) % DIRECTIONS.length];
    }

    public int version() {
        return this.version;
    }

    public boolean isEmpty() {
        return this.chunks.isEmpty();
    }

    public boolean hasChunk(long chunk) {
        return this.chunks.containsKey(chunk);
    }

    public LongSet chunkKeys() {
        return this.chunks.keySet();
    }

    public @Nullable DirtFace get(BlockPos pos, Direction dir) {
        Int2ObjectOpenHashMap<DirtFace> faces = this.chunks.get(chunkKey(pos));
        return faces == null ? null : faces.get(localKey(pos, dir));
    }

    public DirtFace getOrCreate(BlockPos pos, Direction dir) {
        Int2ObjectOpenHashMap<DirtFace> faces = this.chunks.computeIfAbsent(chunkKey(pos), key -> new Int2ObjectOpenHashMap<>());
        return faces.computeIfAbsent(localKey(pos, dir), key -> new DirtFace());
    }

    public void changed(BlockPos pos, Direction dir) {
        long chunk = chunkKey(pos);
        int local = localKey(pos, dir);
        this.changes.computeIfAbsent(chunk, key -> new IntOpenHashSet()).add(local);
        Int2ObjectOpenHashMap<DirtFace> faces = this.chunks.get(chunk);
        DirtFace face = faces == null ? null : faces.get(local);
        if (face != null && face.treated()) {
            this.foamed.computeIfAbsent(chunk, k -> new IntOpenHashSet()).add(local);
        } else {
            this.unfoam(chunk, local);
        }
        this.version++;
    }

    public boolean remove(BlockPos pos, Direction dir) {
        long chunk = chunkKey(pos);
        Int2ObjectOpenHashMap<DirtFace> faces = this.chunks.get(chunk);
        if (faces == null) {
            return false;
        }
        int local = localKey(pos, dir);
        DirtFace face = faces.remove(local);
        if (face == null) {
            return false;
        }
        if (faces.isEmpty()) {
            this.chunks.remove(chunk);
        }
        this.unfoam(chunk, local);
        this.changes.computeIfAbsent(chunk, key -> new IntOpenHashSet()).add(local);
        this.version++;
        return !face.empty();
    }

    public int removeChunk(long chunk) {
        Int2ObjectOpenHashMap<DirtFace> faces = this.chunks.remove(chunk);
        if (faces == null) {
            return 0;
        }
        int count = 0;
        this.foamed.remove(chunk);
        IntOpenHashSet changed = this.changes.computeIfAbsent(chunk, key -> new IntOpenHashSet());
        for (Int2ObjectMap.Entry<DirtFace> entry : faces.int2ObjectEntrySet()) {
            changed.add(entry.getIntKey());
            if (!entry.getValue().empty()) {
                count++;
            }
        }
        this.version++;
        return count;
    }

    public void clear() {
        this.chunks.clear();
        this.changes.clear();
        this.foamed.clear();
        this.version++;
    }

    public void forEachFace(long chunk, BiConsumer<Integer, DirtFace> action) {
        Int2ObjectOpenHashMap<DirtFace> faces = this.chunks.get(chunk);
        if (faces == null) {
            return;
        }
        for (Int2ObjectMap.Entry<DirtFace> entry : faces.int2ObjectEntrySet()) {
            action.accept(entry.getIntKey(), entry.getValue());
        }
    }

    public @Nullable Int2ObjectOpenHashMap<DirtFace> chunk(long chunk) {
        return this.chunks.get(chunk);
    }

    public int faceCount() {
        int count = 0;
        for (Int2ObjectOpenHashMap<DirtFace> faces : this.chunks.values()) {
            for (DirtFace face : faces.values()) {
                if (!face.empty()) {
                    count++;
                }
            }
        }
        return count;
    }

    public void forEachFoamed(BiConsumer<BlockPos, Direction> action) {
        LongArrayList chunkList = new LongArrayList(this.foamed.keySet());
        for (long chunk : chunkList) {
            IntOpenHashSet locals = this.foamed.get(chunk);
            if (locals == null) {
                continue;
            }
            for (int local : locals.toIntArray()) {
                action.accept(posOf(chunk, local), dirOf(local));
            }
        }
    }

    private void unfoam(long chunk, int local) {
        IntOpenHashSet locals = this.foamed.get(chunk);
        if (locals != null && locals.remove(local) && locals.isEmpty()) {
            this.foamed.remove(chunk);
        }
    }

    public Long2ObjectMap<IntOpenHashSet> drainChanges() {
        Long2ObjectOpenHashMap<IntOpenHashSet> out = new Long2ObjectOpenHashMap<>(this.changes);
        this.changes.clear();
        return out;
    }

    public void prune(long chunk) {
        Int2ObjectOpenHashMap<DirtFace> faces = this.chunks.get(chunk);
        if (faces == null) {
            return;
        }
        faces.int2ObjectEntrySet().removeIf(entry -> entry.getValue().empty());
        if (faces.isEmpty()) {
            this.chunks.remove(chunk);
        }
    }

    public long[] encodeChunk(long chunk) {
        LongArrayList out = new LongArrayList();
        this.forEachFace(chunk, (local, face) -> {
            if (!face.empty()) {
                write(out, posOf(chunk, local), dirOf(local), face);
            }
        });
        return out.toLongArray();
    }

    public long[] encodeAll() {
        LongArrayList out = new LongArrayList();
        for (long chunk : this.chunks.keySet()) {
            this.forEachFace(chunk, (local, face) -> {
                if (!face.empty()) {
                    write(out, posOf(chunk, local), dirOf(local), face);
                }
            });
        }
        return out.toLongArray();
    }

    public static void write(LongArrayList out, BlockPos pos, Direction dir, @Nullable DirtFace face) {
        out.add(pos.asLong());
        if (face == null) {
            out.add(dir.ordinal());
            out.add(0L);
            out.add(0L);
            return;
        }
        out.add(dir.ordinal() | (long) face.foam() << 3 | (face.loosened() ? 1L << 7 : 0L) | face.foamTick() << 8);
        out.add(face.lo());
        out.add(face.hi());
    }

    public int decode(long[] data, boolean keepEmpty) {
        int count = 0;
        for (int i = 0; i + LONGS_PER_FACE <= data.length; i += LONGS_PER_FACE) {
            BlockPos pos = BlockPos.of(data[i]);
            long meta = data[i + 1];
            Direction dir = DIRECTIONS[(int) (meta & 7) % DIRECTIONS.length];
            int foam = (int) (meta >>> 3 & 0x0F);
            boolean loosened = (meta >>> 7 & 1L) != 0L;
            long tick = meta >>> 8;
            DirtFace incoming = new DirtFace(data[i + 2], data[i + 3], foam, tick, loosened);
            if (incoming.empty() && !keepEmpty) {
                this.remove(pos, dir);
                continue;
            }
            this.getOrCreate(pos, dir).copyFrom(incoming);
            this.changed(pos, dir);
            count++;
        }
        return count;
    }
}
