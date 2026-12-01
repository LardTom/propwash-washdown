package de.lardtom.washdown.dev.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

public final class Clip {
    private static final AtomicInteger PENDING = new AtomicInteger();
    private static final AtomicInteger FAILED = new AtomicInteger();
    private static @Nullable Path dir;
    private static int frame;
    private static int limit;

    private Clip() {
    }

    public static void begin(String name, int maxFrames) {
        if (!Shots.enabled()) {
            return;
        }
        Path target = Shots.dir().resolve("clips").resolve(name);
        try {
            if (Files.isDirectory(target)) {
                try (Stream<Path> files = Files.walk(target)) {
                    for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
                        Files.delete(p);
                    }
                }
            }
            Files.createDirectories(target);
        } catch (IOException e) {
            throw new IllegalStateException("Clip-Ordner " + target, e);
        }
        Minecraft mc = Minecraft.getInstance();
        mc.gui.hud.getChat().clearMessages(false);
        mc.gui.hud.setOverlayMessage(Component.empty(), false);
        mc.gui.hud.clearTitles();
        mc.gui.toastManager().clear();
        dir = target;
        frame = 0;
        limit = maxFrames;
        FAILED.set(0);
    }

    public static void end() {
        dir = null;
    }

    public static boolean recording() {
        return dir != null;
    }

    public static boolean flushed() {
        return PENDING.get() == 0;
    }

    public static int frames() {
        return frame;
    }

    public static int failed() {
        return FAILED.get();
    }

    public static void tick() {
        Path target = dir;
        if (target == null) {
            return;
        }
        if (frame >= limit) {
            dir = null;
            return;
        }
        Path file = target.resolve(String.format("f%04d.png", frame++));
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        PENDING.incrementAndGet();
        Screenshot.takeScreenshot(main, 1, image -> Util.ioPool().execute(() -> {
            try (image) {
                image.writeToFile(file);
            } catch (Exception e) {
                FAILED.incrementAndGet();
            } finally {
                PENDING.decrementAndGet();
            }
        }));
    }
}
