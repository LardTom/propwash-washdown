package de.lardtom.washdown.net;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;

public record DroneState(int entityId, double x, double y, double z, float vx, float vy, float vz, float qx, float qy, float qz, float qw,
                         byte[] rotors, int flags, int mode, float battery, float lance) {
    public static final int MAX_ROTORS = 16;
    public static final int ARMED = 1;
    public static final int GPS_LOST = 2;
    public static final int SENSORS_OFF = 4;
    public static final int SPRAY = 8;
    public static final int SPRAY_HIGH = 16;
    public static final int FOAM = 32;

    public DroneState {
        if (rotors == null) {
            rotors = new byte[0];
        }
        if (rotors.length > MAX_ROTORS) {
            throw new IllegalArgumentException("Höchstens " + MAX_ROTORS + " Rotoren, bekommen " + rotors.length);
        }
    }

    public boolean has(int flag) {
        return (this.flags & flag) != 0;
    }

    public boolean finite() {
        float[] values = {this.vx, this.vy, this.vz, this.qx, this.qy, this.qz, this.qw, this.battery, this.lance};
        for (float v : values) {
            if (!Float.isFinite(v)) {
                return false;
            }
        }
        return Double.isFinite(this.x) && Double.isFinite(this.y) && Double.isFinite(this.z);
    }

    public DroneState withBattery(float value) {
        return new DroneState(this.entityId, this.x, this.y, this.z, this.vx, this.vy, this.vz, this.qx, this.qy, this.qz, this.qw, this.rotors,
                this.flags, this.mode, value, this.lance);
    }

    public void write(ByteBuf buf) {
        ByteBufCodecs.VAR_INT.encode(buf, this.entityId);
        buf.writeDouble(this.x);
        buf.writeDouble(this.y);
        buf.writeDouble(this.z);
        buf.writeFloat(this.vx);
        buf.writeFloat(this.vy);
        buf.writeFloat(this.vz);
        buf.writeFloat(this.qx);
        buf.writeFloat(this.qy);
        buf.writeFloat(this.qz);
        buf.writeFloat(this.qw);
        buf.writeByte(this.rotors.length);
        buf.writeBytes(this.rotors);
        buf.writeByte(this.flags);
        buf.writeByte(this.mode);
        buf.writeFloat(this.battery);
        buf.writeFloat(this.lance);
    }

    public static DroneState read(ByteBuf buf) {
        int id = ByteBufCodecs.VAR_INT.decode(buf);
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        float vx = buf.readFloat();
        float vy = buf.readFloat();
        float vz = buf.readFloat();
        float qx = buf.readFloat();
        float qy = buf.readFloat();
        float qz = buf.readFloat();
        float qw = buf.readFloat();
        int count = buf.readUnsignedByte();
        if (count > MAX_ROTORS) {
            throw new IllegalArgumentException("Zu viele Rotoren: " + count);
        }
        byte[] rotors = new byte[count];
        buf.readBytes(rotors);
        int flags = buf.readUnsignedByte();
        int mode = buf.readUnsignedByte();
        float battery = buf.readFloat();
        float lance = buf.readFloat();
        return new DroneState(id, x, y, z, vx, vy, vz, qx, qy, qz, qw, rotors, flags, mode, battery, lance);
    }
}
