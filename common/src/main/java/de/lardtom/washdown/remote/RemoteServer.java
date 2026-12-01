package de.lardtom.washdown.remote;

import de.lardtom.washdown.drone.DroneServer;
import de.lardtom.washdown.drone.WashDrone;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

public final class RemoteServer {
    private static final int DEBOUNCE_MEMORY = 512;
    private static final Map<UUID, Long> LAST_ACTION = new HashMap<>();

    public static Function<Player, @Nullable UUID> clientFlying = player -> null;

    private RemoteServer() {
    }

    public static InteractionResult onUse(Player player, Level level, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean main = hand == InteractionHand.MAIN_HAND;
        if (!main || !RemoteItems.isRemote(stack) || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        Optional<RemoteBond> bond = RemoteItems.bond(stack);
        if (!(player instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel serverLevel)) {
            if (!level.isClientSide()) {
                return InteractionResult.PASS;
            }
            UUID flying = clientFlying.apply(player);
            RemoteRules.Use use = RemoteRules.use(true, true, bond, flying, player.isSecondaryUseActive(), false);
            return use == RemoteRules.Use.PASS ? InteractionResult.PASS : InteractionResult.SUCCESS;
        }
        WashDrone flying = piloted(serverPlayer);
        UUID flyingId = flying == null ? null : flying.getUUID();
        RemoteRules.Use use = RemoteRules.use(true, true, bond, flyingId, player.isSecondaryUseActive(), false);
        if (use == RemoteRules.Use.START || use == RemoteRules.Use.STOP) {
            use = RemoteRules.use(true, true, bond, flyingId, player.isSecondaryUseActive(), debounced(serverPlayer));
        }
        switch (use) {
            case PASS -> {
                return InteractionResult.PASS;
            }
            case STOP -> {
                if (flying != null) {
                    flying.server().unlink(serverPlayer, "washdown.status.unlinked");
                }
            }
            case STATUS -> status(serverPlayer, serverLevel, bond.orElseThrow());
            case START -> start(serverPlayer, serverLevel, bond.orElseThrow());
            case IGNORE -> {
            }
        }
        return InteractionResult.SUCCESS;
    }

    public static void onDroneClick(ServerPlayer player, WashDrone drone, ItemStack held) {
        int pilot = drone.pilotId();
        boolean self = pilot == player.getId();
        boolean other = pilot != WashDrone.NO_PILOT && !self;
        RemoteRules.Click click = RemoteRules.click(RemoteItems.held(held), access(player), other, self,
                RemoteItems.boundTo(held, drone.getUUID()));
        switch (click) {
            case HINT -> player.sendOverlayMessage(Component.translatable("washdown.remote.hint").withStyle(ChatFormatting.GOLD));
            case OCCUPIED -> player.sendOverlayMessage(Component.translatable("washdown.status.busy").withStyle(ChatFormatting.RED));
            case DENIED -> player.sendOverlayMessage(Component.translatable("washdown.remote.denied").withStyle(ChatFormatting.RED));
            case STOP -> {
                if (!debounced(player)) {
                    drone.server().unlink(player, "washdown.status.unlinked");
                }
            }
            case BIND -> bind(player, drone, held);
        }
    }

    public static RemoteRules.Access access(ServerPlayer player) {
        return RemoteRules.access(null, player.getUUID(), id -> false, false);
    }

    public static RemoteBond bondFor(WashDrone drone) {
        return new RemoteBond(drone.getUUID(), drone.getDisplayName().getString(), drone.droneType().id());
    }

    static void bind(ServerPlayer player, WashDrone drone, ItemStack remote) {
        if (!(drone.level() instanceof ServerLevel level)) {
            return;
        }
        RemoteBond bond = bondFor(drone);
        RemoteItems.bind(remote, bond);
        Component bound = Component.translatable("washdown.remote.bound", bond.label());
        String view = FpvGoggles.worn(player) ? "washdown.remote.bound.fpv" : "washdown.remote.bound.los";
        player.sendOverlayMessage(Component.translatable(view, bound).withStyle(ChatFormatting.AQUA));
        level.playSound(null, drone.getX(), drone.getY(), drone.getZ(), SoundEvents.NOTE_BLOCK_PLING, SoundSource.PLAYERS, 0.5F, 1.8F);
    }

    static void start(ServerPlayer player, ServerLevel level, RemoteBond bond) {
        WashDrone drone = find(level, bond);
        if (drone == null) {
            player.sendOverlayMessage(Component.translatable("washdown.remote.not_found", bond.label()).withStyle(ChatFormatting.RED));
            return;
        }
        if (!access(player).allowed()) {
            player.sendOverlayMessage(Component.translatable("washdown.remote.denied").withStyle(ChatFormatting.RED));
            return;
        }
        if (drone.server().link(player)) {
            String key = FpvGoggles.worn(player) ? "washdown.remote.session.fpv" : "washdown.remote.session.los";
            player.sendOverlayMessage(Component.translatable(key, bond.label()).withStyle(ChatFormatting.AQUA));
        }
    }

    static void status(ServerPlayer player, ServerLevel level, RemoteBond bond) {
        WashDrone drone = find(level, bond);
        if (drone == null) {
            player.sendOverlayMessage(Component.translatable("washdown.remote.status_missing", bond.label()).withStyle(ChatFormatting.GRAY));
            return;
        }
        int blocks = (int) Math.round(player.position().distanceTo(drone.position()));
        player.sendOverlayMessage(Component.translatable("washdown.remote.status", bond.label(), blocks).withStyle(ChatFormatting.GRAY));
    }

    public static @Nullable WashDrone find(ServerLevel level, RemoteBond bond) {
        return level.getEntity(bond.drone()) instanceof WashDrone drone && !drone.isRemoved() ? drone : null;
    }

    public static @Nullable WashDrone piloted(ServerPlayer player) {
        for (WashDrone drone : player.level().getEntitiesOfClass(WashDrone.class, player.getBoundingBox().inflate(DroneServer.LINK_RANGE * 2.0))) {
            if (!drone.isRemoved() && drone.pilotId() == player.getId()) {
                return drone;
            }
        }
        return null;
    }

    static boolean debounced(ServerPlayer player) {
        long now = player.level().getGameTime();
        Long last = LAST_ACTION.get(player.getUUID());
        if (RemoteRules.debounced(last, now)) {
            return true;
        }
        if (LAST_ACTION.size() > DEBOUNCE_MEMORY) {
            LAST_ACTION.clear();
        }
        LAST_ACTION.put(player.getUUID(), now);
        return false;
    }

    public static void touch(ServerPlayer player) {
        LAST_ACTION.put(player.getUUID(), player.level().getGameTime());
    }
}
