package de.lardtom.washdown.remote;

import de.lardtom.washdown.Washdown;
import de.lardtom.propwash.api.input.SwitchRegistry;
import de.lardtom.propwash.api.input.SwitchSpec;
import net.minecraft.resources.Identifier;

public final class RadioSwitches {
    public static final Identifier SENSORS_OFF = Washdown.id("sensors_off");

    private static boolean registered;

    private RadioSwitches() {
    }

    public static synchronized void register(SwitchRegistry switches) {
        if (registered) {
            return;
        }
        registered = true;
        switches.register(SwitchSpec.builder(SENSORS_OFF).toggle(true).latchesOnGamepad(true).serverSync(true)
                .nameKey("washdown.switch.sensors_off").descriptionKey("washdown.switch.sensors_off.description").build());
    }

    public static boolean registered() {
        return registered;
    }
}
