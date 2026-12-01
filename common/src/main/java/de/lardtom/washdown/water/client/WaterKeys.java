package de.lardtom.washdown.water.client;

import com.mojang.blaze3d.platform.InputConstants;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.water.WaterSwitches;
import de.lardtom.propwash.api.client.PropwashClientApi;
import net.minecraft.client.KeyMapping;

import java.util.List;

public final class WaterKeys {
    public static KeyMapping SPRAY;
    public static KeyMapping SPRAY_HIGH;
    public static KeyMapping FOAM;
    public static KeyMapping LANCE_UP;
    public static KeyMapping LANCE_DOWN;

    private static List<KeyMapping> created;

    private WaterKeys() {
    }

    public static synchronized List<KeyMapping> create(KeyMapping.Category category) {
        if (created != null) {
            return created;
        }
        SPRAY = key("spray", InputConstants.KEY_RBRACKET, category);
        SPRAY_HIGH = key("spray_high", InputConstants.KEY_EQUALS, category);
        FOAM = key("foam", InputConstants.KEY_APOSTROPHE, category);
        LANCE_UP = key("lance_up", InputConstants.KEY_MINUS, category);
        LANCE_DOWN = key("lance_down", InputConstants.KEY_LBRACKET, category);
        PropwashClientApi.bindSwitchKey(WaterSwitches.SPRAY, SPRAY);
        PropwashClientApi.bindSwitchKey(WaterSwitches.SPRAY_HIGH, SPRAY_HIGH);
        PropwashClientApi.bindSwitchKey(WaterSwitches.FOAM, FOAM);
        PropwashClientApi.bindAxisKeys(WaterSwitches.LANCE, LANCE_UP, LANCE_DOWN);
        created = List.of(SPRAY, SPRAY_HIGH, FOAM, LANCE_UP, LANCE_DOWN);
        return created;
    }

    private static KeyMapping key(String name, int code, KeyMapping.Category category) {
        return new KeyMapping("key." + Washdown.MOD_ID + ".water." + name, InputConstants.Type.KEYBOARD, code, category);
    }
}
