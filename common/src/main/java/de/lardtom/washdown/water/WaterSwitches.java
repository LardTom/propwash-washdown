package de.lardtom.washdown.water;

import de.lardtom.washdown.Washdown;
import de.lardtom.propwash.api.input.AxisSpec;
import de.lardtom.propwash.api.input.SwitchRegistry;
import de.lardtom.propwash.api.input.SwitchSpec;
import net.minecraft.resources.Identifier;

import java.util.List;

public final class WaterSwitches {
    public static final Identifier SPRAY = Washdown.id("spray");
    public static final Identifier SPRAY_HIGH = Washdown.id("spray_high");
    public static final Identifier FOAM = Washdown.id("foam");
    public static final Identifier LANCE = Washdown.id("lance_tilt");
    public static final List<Identifier> SWITCHES = List.of(SPRAY, SPRAY_HIGH, FOAM);
    public static final double LANCE_KEY_RATE = 90.0;

    private static boolean registered;

    private WaterSwitches() {
    }

    public static synchronized void register(SwitchRegistry switches) {
        if (registered) {
            return;
        }
        registered = true;
        for (Identifier id : SWITCHES) {
            String key = "washdown.water.switch." + id.getPath();
            switches.register(SwitchSpec.builder(id).toggle(true).latchesOnGamepad(true).serverSync(true).nameKey(key)
                    .descriptionKey(key + ".description").build());
        }
        switches.registerAxis(AxisSpec.builder(LANCE).center(0.0).keyRateDps(LANCE_KEY_RATE).serverSync(true)
                .nameKey("washdown.water.axis.lance_tilt").build());
    }

    public static boolean registered() {
        return registered;
    }
}
