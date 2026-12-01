package de.lardtom.washdown.drone;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import de.lardtom.washdown.Washdown;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class DroneSerials extends SavedData {
    public static final Codec<DroneSerials> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("next", 1).forGetter(DroneSerials::peek)
    ).apply(instance, DroneSerials::new));
    public static final SavedDataType<DroneSerials> TYPE = new SavedDataType<>(Washdown.id("serials"), DroneSerials::new, CODEC, null);

    private int next = 1;

    public DroneSerials() {
    }

    private DroneSerials(int next) {
        this.next = Math.max(1, next);
    }

    public static int allocate(MinecraftServer server) {
        DroneSerials data = server.overworld().getDataStorage().computeIfAbsent(TYPE);
        int serial = data.next++;
        data.setDirty();
        return serial;
    }

    public static String label(String model, int serial) {
        return serial > 0 ? model + " #" + serial : model;
    }

    private int peek() {
        return this.next;
    }
}
