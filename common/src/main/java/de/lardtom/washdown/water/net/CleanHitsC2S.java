package de.lardtom.washdown.water.net;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.water.HitFilter;
import de.lardtom.washdown.water.JetHit;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public record CleanHitsC2S(int entityId, List<JetHit> hits) implements CustomPacketPayload {
    public static final Type<CleanHitsC2S> TYPE = new Type<>(Washdown.id("water_clean_hits"));
    public static final StreamCodec<ByteBuf, CleanHitsC2S> CODEC = StreamCodec.of(CleanHitsC2S::write, CleanHitsC2S::read);

    public CleanHitsC2S {
        hits = List.copyOf(hits);
        if (hits.size() > HitFilter.MAX_PER_PACKET) {
            throw new IllegalArgumentException("Höchstens " + HitFilter.MAX_PER_PACKET + " Treffer je Paket, bekommen " + hits.size());
        }
    }

    private static void write(ByteBuf buf, CleanHitsC2S payload) {
        ByteBufCodecs.VAR_INT.encode(buf, payload.entityId());
        ByteBufCodecs.VAR_INT.encode(buf, payload.hits().size());
        for (JetHit hit : payload.hits()) {
            buf.writeLong(hit.pos().asLong());
            buf.writeByte(hit.face().get3DDataValue());
            buf.writeFloat((float) (hit.point().x - hit.pos().getX()));
            buf.writeFloat((float) (hit.point().y - hit.pos().getY()));
            buf.writeFloat((float) (hit.point().z - hit.pos().getZ()));
            buf.writeFloat((float) hit.radius());
            buf.writeFloat((float) hit.waterKg());
            buf.writeFloat((float) hit.impactBar());
            buf.writeFloat((float) hit.angleCos());
            buf.writeBoolean(hit.foam());
        }
    }

    private static CleanHitsC2S read(ByteBuf buf) {
        int id = ByteBufCodecs.VAR_INT.decode(buf);
        int count = ByteBufCodecs.VAR_INT.decode(buf);
        if (count < 0 || count > HitFilter.MAX_PER_PACKET) {
            throw new DecoderException("Zu viele Treffer: " + count);
        }
        List<JetHit> hits = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            BlockPos pos = BlockPos.of(buf.readLong());
            int face = buf.readUnsignedByte();
            if (face >= Direction.values().length) {
                throw new DecoderException("Ungültige Fläche: " + face);
            }
            double px = pos.getX() + buf.readFloat();
            double py = pos.getY() + buf.readFloat();
            double pz = pos.getZ() + buf.readFloat();
            double radius = buf.readFloat();
            double water = buf.readFloat();
            double bar = buf.readFloat();
            double cos = buf.readFloat();
            boolean foam = buf.readBoolean();
            hits.add(new JetHit(pos, Direction.from3DDataValue(face), new Vec3(px, py, pz), radius, water, bar, cos, foam));
        }
        return new CleanHitsC2S(id, hits);
    }

    @Override
    public Type<CleanHitsC2S> type() {
        return TYPE;
    }
}
