package de.lardtom.washdown.dirt.net;

import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.dirt.DirtMap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DirtPacketsTest {
    private static DirtMap server() {
        DirtMap map = new DirtMap();
        for (int x = 0; x < 3; x++) {
            BlockPos pos = new BlockPos(x, 70, 5);
            DirtFace face = map.getOrCreate(pos, Direction.NORTH);
            for (int i = 0; i < DirtFace.CELLS; i += 1 + x) {
                face.set(i, DirtKind.byCode(i % 6), 1 + i % 15);
            }
            map.changed(pos, Direction.NORTH);
        }
        DirtFace foamed = map.getOrCreate(new BlockPos(1, 71, 5), Direction.UP);
        foamed.setFoam(11, 4242L);
        map.changed(new BlockPos(1, 71, 5), Direction.UP);
        return map;
    }

    private static <T> T roundTrip(T payload, net.minecraft.network.codec.StreamCodec<ByteBuf, T> codec) {
        ByteBuf buf = Unpooled.buffer();
        codec.encode(buf, payload);
        T copy = codec.decode(buf);
        assertEquals(0, buf.readableBytes(), "Paket vollständig gelesen");
        return copy;
    }

    private static long[] sorted(long[] data) {
        long[] copy = data.clone();
        Arrays.sort(copy);
        return copy;
    }

    @Test
    void chunkThenDeltaReachTheClientMap() {
        DirtMap server = server();
        long chunk = DirtMap.chunkKey(new BlockPos(0, 70, 5));
        DirtChunkS2C full = roundTrip(new DirtChunkS2C(chunk, true, server.encodeChunk(chunk)), DirtChunkS2C.CODEC);
        assertEquals(chunk, full.chunk());
        DirtMap client = new DirtMap();
        client.decode(full.faces(), false);
        assertArrayEquals(sorted(server.encodeAll()), sorted(client.encodeAll()));
        DirtFace foam = client.get(new BlockPos(1, 71, 5), Direction.UP);
        assertNotNull(foam);
        assertEquals(11, foam.foam());

        server.drainChanges();
        DirtFace changed = server.get(new BlockPos(2, 70, 5), Direction.NORTH);
        assertNotNull(changed);
        changed.set(0, DirtKind.LIME, 3);
        server.changed(new BlockPos(2, 70, 5), Direction.NORTH);
        server.remove(new BlockPos(0, 70, 5), Direction.NORTH);
        LongArrayList data = new LongArrayList();
        for (var entry : server.drainChanges().long2ObjectEntrySet()) {
            for (int local : entry.getValue()) {
                var faces = server.chunk(entry.getLongKey());
                DirtMap.write(data, DirtMap.posOf(entry.getLongKey(), local), DirtMap.dirOf(local), faces == null ? null : faces.get(local));
            }
        }
        DirtDeltaS2C delta = roundTrip(new DirtDeltaS2C(data.toLongArray()), DirtDeltaS2C.CODEC);
        client.decode(delta.faces(), false);
        assertNull(client.get(new BlockPos(0, 70, 5), Direction.NORTH), "entfernte Fläche ist beim Client weg");
        assertEquals(DirtKind.LIME, client.get(new BlockPos(2, 70, 5), Direction.NORTH).kind(0));
        assertArrayEquals(sorted(server.encodeAll()), sorted(client.encodeAll()));

        DirtForgetS2C forget = roundTrip(new DirtForgetS2C(new long[]{chunk}), DirtForgetS2C.CODEC);
        client.removeChunk(forget.chunks()[0]);
        assertEquals(0, client.faceCount());
    }

    @Test
    void settingsAndBrokenPacketsAreSafe() {
        CannonSettingsC2S settings = roundTrip(new CannonSettingsC2S(true, 4, 2, 15), CannonSettingsC2S.CODEC);
        assertEquals(new CannonSettingsC2S(true, 4, 2, 15), settings);
        ByteBuf huge = Unpooled.buffer();
        huge.writeInt(Integer.MAX_VALUE);
        assertThrows(DecoderException.class, () -> DirtDeltaS2C.CODEC.decode(huge));
        ByteBuf odd = Unpooled.buffer();
        odd.writeInt(3);
        odd.writeLong(1L);
        odd.writeLong(2L);
        odd.writeLong(3L);
        assertThrows(DecoderException.class, () -> DirtDeltaS2C.CODEC.decode(odd));
    }
}
