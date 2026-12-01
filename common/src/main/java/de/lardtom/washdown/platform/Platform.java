package de.lardtom.washdown.platform;

import com.mojang.authlib.GameProfile;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.nio.file.Path;
import java.util.Optional;

public interface Platform {
    String name();

    boolean isModLoaded(String modId);

    Optional<String> modVersion(String modId);

    boolean isDevelopment();

    Path gameDir();

    Path configDir();

    void sendToTrackingExcept(Entity entity, ServerPlayer except, CustomPacketPayload payload);

    void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);

    ServerPlayer fakePlayer(ServerLevel level, GameProfile profile);
}
