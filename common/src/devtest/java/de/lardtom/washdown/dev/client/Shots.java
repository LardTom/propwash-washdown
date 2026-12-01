package de.lardtom.washdown.dev.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.dev.Dev;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

public final class Shots {
    public static final int WIDTH = 1920;
    public static final int HEIGHT = 1080;
    private static final String DIR = System.getProperty(Dev.SCREENSHOTS, "");
    private static final int SETTLE_TICKS = 8;
    private static final int WINDOW_TICKS = 80;
    private static final int TIMEOUT_TICKS = 400;
    private static @Nullable CompletableFuture<String> pending;

    private Shots() {
    }

    public static boolean enabled() {
        return Dev.selftest() && !DIR.isBlank();
    }

    public static Path dir() {
        return Path.of(DIR).toAbsolutePath().normalize();
    }

    public static Result shot(int ticks, String name) {
        if (!enabled()) {
            return Result.pass();
        }
        Minecraft mc = Minecraft.getInstance();
        if (ticks == 0) {
            pending = null;
            mc.gui.hud.getChat().clearMessages(false);
            mc.gui.hud.setOverlayMessage(Component.empty(), false);
            mc.gui.hud.clearTitles();
            mc.gui.toastManager().clear();
        }
        if (ticks < SETTLE_TICKS) {
            return Result.pending();
        }
        CompletableFuture<String> future = pending;
        if (future == null) {
            pending = capture(dir().resolve(name + ".png"));
            return Result.pending();
        }
        if (!future.isDone()) {
            return ticks > TIMEOUT_TICKS ? Result.fail("Bildschirmfoto " + name + " hängt") : Result.pending();
        }
        pending = null;
        if (future.isCompletedExceptionally()) {
            return Result.fail("Bildschirmfoto " + name + ": " + future.exceptionNow());
        }
        return Result.pass("Bildschirmfoto " + dir().resolve(name + ".png") + " (" + future.join() + ")");
    }

    private static CompletableFuture<String> capture(Path file) {
        CompletableFuture<String> done = new CompletableFuture<>();
        try {
            Files.createDirectories(file.getParent());
        } catch (IOException e) {
            done.completeExceptionally(e);
            return done;
        }
        RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        String size = target.width + "x" + target.height;
        Screenshot.takeScreenshot(target, 1, image -> Util.ioPool().execute(() -> {
            try (image) {
                image.writeToFile(file);
                done.complete(size);
            } catch (Exception e) {
                done.completeExceptionally(e);
            }
        }));
        return done;
    }

    public static Result window(int ticks) {
        if (!enabled()) {
            return Result.pass();
        }
        Window window = Minecraft.getInstance().getWindow();
        if (ticks == 0) {
            float density = Math.max(1.0F, window.getPixelDensity());
            window.setWindowed(Math.round(WIDTH / density), Math.round(HEIGHT / density));
            return Result.pending();
        }
        if (window.getWidth() == WIDTH && window.getHeight() == HEIGHT) {
            return Result.pass("Fenster " + WIDTH + "x" + HEIGHT + ", Fotos nach " + dir());
        }
        if (ticks < WINDOW_TICKS) {
            return Result.pending();
        }
        Washdown.LOG.warn("[Washdown-Test] Fenster bleibt {}x{}", window.getWidth(), window.getHeight());
        return Result.pass("Fenster bleibt " + window.getWidth() + "x" + window.getHeight());
    }
}
