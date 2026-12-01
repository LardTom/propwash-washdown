package de.lardtom.washdown.dev.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonInfo;

import java.lang.reflect.Field;

final class RealInput {
    private static final MouseButtonInfo LEFT = new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0);
    private static boolean forced;

    private RealInput() {
    }

    static void focus(boolean on) {
        if (!on && !forced) {
            return;
        }
        try {
            Field field = Window.class.getDeclaredField("focused");
            field.setAccessible(true);
            field.setBoolean(Minecraft.getInstance().getWindow(), on);
            forced = on;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Window.focused nicht setzbar", e);
        }
    }

    static boolean focused() {
        return Minecraft.getInstance().isWindowActive();
    }

    static void move(double guiX, double guiY) {
        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft.getWindow();
        double sx = guiX * window.getScreenWidth() / window.getGuiScaledWidth();
        double sy = guiY * window.getScreenHeight() / window.getGuiScaledHeight();
        minecraft.mouseHandler.onMove(window.handle(), sx, sy, 0.0, 0.0);
    }

    static void press() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.mouseHandler.onButton(minecraft.getWindow().handle(), LEFT, 1);
    }

    static void release() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.mouseHandler.onButton(minecraft.getWindow().handle(), LEFT, 0);
    }
}
