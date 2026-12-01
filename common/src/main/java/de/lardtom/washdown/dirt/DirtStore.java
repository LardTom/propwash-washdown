package de.lardtom.washdown.dirt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import de.lardtom.washdown.Washdown;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.LongStream;

public final class DirtStore extends SavedData {
    public static final int FORMAT = 1;
    private static final Codec<DirtStore> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("format", FORMAT).forGetter(store -> FORMAT),
            Codec.LONG_STREAM.optionalFieldOf("faces", LongStream.empty()).forGetter(store -> LongStream.of(store.map.encodeAll()))
    ).apply(i, (format, faces) -> new DirtStore(faces.toArray())));
    public static final SavedDataType<DirtStore> TYPE = new SavedDataType<>(Washdown.id("dirt"), DirtStore::new, CODEC, null);
    private static final Map<ServerLevel, DirtStore> CACHE = new WeakHashMap<>();

    private final DirtMap map = new DirtMap();

    public DirtStore() {
    }

    private DirtStore(long[] faces) {
        this.map.decode(faces, false);
        this.map.drainChanges();
    }

    public DirtMap map() {
        return this.map;
    }

    public static synchronized DirtStore get(ServerLevel level) {
        DirtStore store = CACHE.get(level);
        if (store == null) {
            store = level.getDataStorage().computeIfAbsent(TYPE);
            CACHE.put(level, store);
        }
        return store;
    }

    public static synchronized @Nullable DirtStore peek(ServerLevel level) {
        return CACHE.get(level);
    }
}
