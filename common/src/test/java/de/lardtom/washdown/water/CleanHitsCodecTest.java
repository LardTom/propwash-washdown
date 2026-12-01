package de.lardtom.washdown.water;

import de.lardtom.washdown.water.net.CleanHitsC2S;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CleanHitsCodecTest {
    private static JetHit hit(int i) {
        BlockPos pos = new BlockPos(3, 70, -5 + i);
        return new JetHit(pos, Direction.SOUTH, new Vec3(3.25, 70.5, pos.getZ() + 1.0), 0.2, 0.003, 61.5, 0.9, i % 2 == 0);
    }

    @Test
    void roundTripKeepsValues() {
        List<JetHit> hits = new ArrayList<>();
        for (int i = 0; i < HitFilter.MAX_PER_PACKET; i++) {
            hits.add(hit(i));
        }
        ByteBuf buf = Unpooled.buffer();
        CleanHitsC2S.CODEC.encode(buf, new CleanHitsC2S(42, hits));
        CleanHitsC2S back = CleanHitsC2S.CODEC.decode(buf);
        assertEquals(42, back.entityId());
        assertEquals(hits.size(), back.hits().size());
        JetHit a = hits.get(3);
        JetHit b = back.hits().get(3);
        assertEquals(a.pos(), b.pos());
        assertEquals(a.face(), b.face());
        assertTrue(a.point().distanceTo(b.point()) < 1.0e-4);
        assertEquals(a.impactBar(), b.impactBar(), 1.0e-4);
        assertEquals(a.foam(), b.foam());
    }

    @Test
    void decoderRejectsTooManyHitsAndBadFaces() {
        assertThrows(IllegalArgumentException.class, () -> {
            List<JetHit> many = new ArrayList<>();
            for (int i = 0; i <= HitFilter.MAX_PER_PACKET; i++) {
                many.add(hit(i));
            }
            new CleanHitsC2S(1, many);
        });
        ByteBuf tooMany = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(tooMany, 1);
        ByteBufCodecs.VAR_INT.encode(tooMany, HitFilter.MAX_PER_PACKET + 1);
        assertThrows(DecoderException.class, () -> CleanHitsC2S.CODEC.decode(tooMany));
        ByteBuf negative = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(negative, 1);
        ByteBufCodecs.VAR_INT.encode(negative, -3);
        assertThrows(DecoderException.class, () -> CleanHitsC2S.CODEC.decode(negative));
        ByteBuf face = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(face, 1);
        ByteBufCodecs.VAR_INT.encode(face, 1);
        face.writeLong(BlockPos.ZERO.asLong());
        face.writeByte(9);
        assertThrows(DecoderException.class, () -> CleanHitsC2S.CODEC.decode(face));
    }
}
