package de.lardtom.washdown.dev;

import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.remote.FpvGoggles;
import de.lardtom.washdown.remote.RemoteItems;
import de.lardtom.washdown.remote.RemoteServer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class DevRemote {
    public static final Identifier GOGGLES = Identifier.fromNamespaceAndPath(FpvGoggles.NAMESPACE, "goggles_analog");

    private DevRemote() {
    }

    public static ItemStack remote() {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(RemoteItems.REMOTE));
        if (!RemoteItems.isRemote(stack)) {
            throw new IllegalStateException("Propwash-Funke " + RemoteItems.REMOTE + " fehlt");
        }
        return stack;
    }

    public static ItemStack goggles() {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(GOGGLES));
        if (!FpvGoggles.goggles(stack)) {
            throw new IllegalStateException("Propwash-Brille " + GOGGLES + " fehlt");
        }
        return stack;
    }

    public static ItemStack bound(WashDrone drone) {
        ItemStack stack = remote();
        RemoteItems.bind(stack, RemoteServer.bondFor(drone));
        return stack;
    }

    public static boolean fly(ServerPlayer player, WashDrone drone) {
        player.getInventory().setItem(player.getInventory().getSelectedSlot(), bound(drone));
        return drone.server().link(player);
    }
}
