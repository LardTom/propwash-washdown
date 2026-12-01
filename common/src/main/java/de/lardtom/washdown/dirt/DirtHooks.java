package de.lardtom.washdown.dirt;

import de.lardtom.washdown.water.Cleaning;
import net.minecraft.world.InteractionHand;

import java.util.function.Consumer;

public final class DirtHooks {
    public static volatile Consumer<InteractionHand> cannonScreen = hand -> {
    };
    public static volatile Cleaning.DripColor clientDrip = (level, pos, face) -> Cleaning.DEFAULT_DRIP_COLOR;

    private DirtHooks() {
    }
}
