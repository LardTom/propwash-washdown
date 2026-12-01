package de.lardtom.washdown.dirt.net;

import de.lardtom.washdown.dirt.DirtMap;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;

public final class DirtPackets {
    public static final int MAX_FACES = 8192;
    public static final int MAX_CHUNKS = 4096;

    private DirtPackets() {
    }

    public static void writeFaces(ByteBuf buf, long[] faces) {
        writeLongs(buf, faces);
    }

    public static long[] readFaces(ByteBuf buf) {
        long[] faces = readLongs(buf, MAX_FACES * DirtMap.LONGS_PER_FACE);
        if (faces.length % DirtMap.LONGS_PER_FACE != 0) {
            throw new DecoderException("Schmutzdaten unvollständig: " + faces.length);
        }
        return faces;
    }

    public static void writeLongs(ByteBuf buf, long[] values) {
        buf.writeInt(values.length);
        for (long value : values) {
            buf.writeLong(value);
        }
    }

    public static long[] readLongs(ByteBuf buf, int max) {
        int length = buf.readInt();
        if (length < 0 || length > max || length > buf.readableBytes() / Long.BYTES) {
            throw new DecoderException("Schmutzdaten zu groß: " + length);
        }
        long[] out = new long[length];
        for (int i = 0; i < length; i++) {
            out[i] = buf.readLong();
        }
        return out;
    }
}
