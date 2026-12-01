package de.lardtom.washdown;

import de.lardtom.washdown.platform.Services;
import de.lardtom.washdown.remote.RadioSwitches;
import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.water.WaterSwitches;
import de.lardtom.propwash.api.PropwashApi;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Washdown {
    public static final String MOD_ID = "washdown";
    public static final String MOD_NAME = "Propwash: Washdown";
    public static final String REQUIRED_API = "1.8";
    public static final String NETWORK_VERSION = "1";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_NAME);

    private static boolean initialized;

    private Washdown() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        PropwashApi.requireVersion(MOD_ID, REQUIRED_API);
        WashdownRules.register(PropwashApi.worldRules());
        RadioSwitches.register(PropwashApi.switches());
        WaterSwitches.register(PropwashApi.switches());
        WashdownTab.init();
        LOG.info("{} geladen ({}), Propwash-API {}", MOD_NAME, Services.PLATFORM.name(), PropwashApi.API_VERSION);
    }

    public static boolean initialized() {
        return initialized;
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
