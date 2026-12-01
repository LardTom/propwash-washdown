package de.lardtom.washdown.client;

import com.mojang.blaze3d.platform.InputConstants;
import de.lardtom.washdown.Washdown;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class CoreKeys {
    public static final Key ARM = new Key("key.propwash.drone_arm", InputConstants.KEY_Z, null);
    public static final Key MODE = new Key("key.propwash.drone_flight_mode", InputConstants.KEY_R, null);
    public static final Key EXIT = new Key("key.propwash.drone_exit", InputConstants.KEY_Y, null);
    public static final Key PITCH_FORWARD = new Key("key.propwash.kb_pitch_forward", InputConstants.KEY_UP, null);
    public static final Key PITCH_BACK = new Key("key.propwash.kb_pitch_back", InputConstants.KEY_DOWN, null);
    public static final Key ROLL_LEFT = new Key("key.propwash.kb_roll_left", InputConstants.KEY_LEFT, null);
    public static final Key ROLL_RIGHT = new Key("key.propwash.kb_roll_right", InputConstants.KEY_RIGHT, null);
    public static final Key THROTTLE_UP = new Key("key.propwash.kb_throttle_up", InputConstants.UNKNOWN.getValue(), Fallback.UP);
    public static final Key THROTTLE_DOWN = new Key("key.propwash.kb_throttle_down", InputConstants.UNKNOWN.getValue(), Fallback.DOWN);
    public static final Key YAW_LEFT = new Key("key.propwash.kb_yaw_left", InputConstants.UNKNOWN.getValue(), Fallback.LEFT);
    public static final Key YAW_RIGHT = new Key("key.propwash.kb_yaw_right", InputConstants.UNKNOWN.getValue(), Fallback.RIGHT);
    public static final List<Key> ALL = List.of(ARM, MODE, EXIT, PITCH_FORWARD, PITCH_BACK, ROLL_LEFT, ROLL_RIGHT, THROTTLE_UP, THROTTLE_DOWN,
            YAW_LEFT, YAW_RIGHT);

    private static boolean resolved;

    private CoreKeys() {
    }

    public enum Fallback {
        UP,
        DOWN,
        LEFT,
        RIGHT
    }

    public static void resolve(Minecraft minecraft) {
        if (resolved) {
            return;
        }
        resolved = true;
        for (Key key : ALL) {
            for (KeyMapping mapping : minecraft.options.keyMappings) {
                if (mapping.getName().equals(key.name)) {
                    key.mapping = mapping;
                    break;
                }
            }
            if (key.mapping == null) {
                Washdown.LOG.warn("Propwash-Taste {} nicht gefunden, nutze Vorgabe", key.name);
            }
        }
    }

    public static void drainAll() {
        for (Key key : ALL) {
            key.drain();
        }
    }

    public static final class Key {
        private final String name;
        private final int fallbackCode;
        private final @Nullable Fallback fallback;
        private @Nullable KeyMapping mapping;
        private boolean wasDown;

        Key(String name, int fallbackCode, @Nullable Fallback fallback) {
            this.name = name;
            this.fallbackCode = fallbackCode;
            this.fallback = fallback;
        }

        public String name() {
            return this.name;
        }

        public @Nullable KeyMapping mapping() {
            return this.mapping;
        }

        public boolean down() {
            KeyMapping own = this.effective();
            if (own != null) {
                return own.isDown();
            }
            return this.fallbackCode != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(this.fallbackCode);
        }

        public int presses() {
            int clicks = 0;
            KeyMapping own = this.effective();
            if (own != null) {
                while (own.consumeClick()) {
                    clicks++;
                }
            }
            boolean down = this.down();
            if (clicks == 0 && down && !this.wasDown) {
                clicks = 1;
            }
            this.wasDown = down;
            return clicks;
        }

        public void drain() {
            KeyMapping own = this.effective();
            if (own != null) {
                boolean more = true;
                while (more) {
                    more = own.consumeClick();
                }
            }
            this.wasDown = this.down();
        }

        private @Nullable KeyMapping effective() {
            KeyMapping own = this.mapping;
            if (own != null && !own.isUnbound()) {
                return own;
            }
            if (this.fallback == null) {
                return own;
            }
            Minecraft minecraft = Minecraft.getInstance();
            return switch (this.fallback) {
                case UP -> minecraft.options.keyUp;
                case DOWN -> minecraft.options.keyDown;
                case LEFT -> minecraft.options.keyLeft;
                case RIGHT -> minecraft.options.keyRight;
            };
        }
    }
}
