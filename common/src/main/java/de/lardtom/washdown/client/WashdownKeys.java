package de.lardtom.washdown.client;

import com.mojang.blaze3d.platform.InputConstants;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.remote.RadioSwitches;
import de.lardtom.washdown.water.client.WaterKeys;
import de.lardtom.propwash.api.client.PropwashClientApi;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class WashdownKeys {
    public static final Identifier CATEGORY = Washdown.id("washdown");

    public static KeyMapping CAMERA;
    public static KeyMapping SENSORS_OFF;
    public static KeyMapping HIGHLIGHT;

    private static List<KeyMapping> created;

    private WashdownKeys() {
    }

    public static synchronized List<KeyMapping> create(KeyMapping.Category category) {
        if (created != null) {
            return created;
        }
        CAMERA = key("camera", InputConstants.KEY_V, category);
        SENSORS_OFF = key("sensors_off", InputConstants.KEY_BACKSLASH, category);
        HIGHLIGHT = key("highlight", InputConstants.KEY_I, category);
        PropwashClientApi.bindSwitchKey(RadioSwitches.SENSORS_OFF, SENSORS_OFF);
        List<KeyMapping> all = new ArrayList<>(List.of(CAMERA, SENSORS_OFF, HIGHLIGHT));
        all.addAll(WaterKeys.create(category));
        created = List.copyOf(all);
        return created;
    }

    public static synchronized List<KeyMapping> all() {
        return created == null ? List.of() : created;
    }

    static int clicks(KeyMapping key) {
        int n = 0;
        while (key != null && key.consumeClick()) {
            n++;
        }
        return n;
    }

    private static KeyMapping key(String name, int scancode, KeyMapping.Category category) {
        return new KeyMapping("key." + Washdown.MOD_ID + "." + name, InputConstants.Type.KEYBOARD, scancode, category);
    }
}
