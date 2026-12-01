package de.lardtom.washdown.dirt.client;

import de.lardtom.washdown.dirt.DirtHooks;
import net.minecraft.client.Minecraft;

public final class DirtClient {
    private static boolean initialized;

    private DirtClient() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        DirtHooks.cannonScreen = hand -> Minecraft.getInstance().gui.setScreen(new DirtCannonScreen(hand));
        DirtHooks.clientDrip = ClientDirt::dripColor;
    }
}
