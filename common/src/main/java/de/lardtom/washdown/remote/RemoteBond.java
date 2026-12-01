package de.lardtom.washdown.remote;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;

import java.util.Optional;
import java.util.UUID;

public record RemoteBond(UUID drone, String label, String type) {
    public static final String TAG = "washdown_remote";
    public static final int LABEL_LIMIT = 32;
    public static final Codec<RemoteBond> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("drone").forGetter(RemoteBond::drone),
            Codec.STRING.optionalFieldOf("label", "").forGetter(RemoteBond::label),
            Codec.STRING.optionalFieldOf("type", "wd4").forGetter(RemoteBond::type)
    ).apply(instance, RemoteBond::new));

    public RemoteBond {
        label = label == null ? "" : label.length() > LABEL_LIMIT ? label.substring(0, LABEL_LIMIT) : label;
        type = type == null || type.isEmpty() ? "wd4" : type;
    }

    public static Optional<RemoteBond> read(CompoundTag customData) {
        return customData.read(TAG, CODEC);
    }

    public CompoundTag writeTo(CompoundTag customData) {
        CompoundTag out = customData.copy();
        out.store(TAG, CODEC, this);
        return out;
    }

    public static CompoundTag clear(CompoundTag customData) {
        CompoundTag out = customData.copy();
        out.remove(TAG);
        return out;
    }

    public boolean targets(UUID id) {
        return this.drone.equals(id);
    }
}
