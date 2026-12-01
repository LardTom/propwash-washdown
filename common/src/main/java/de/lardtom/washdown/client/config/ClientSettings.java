package de.lardtom.washdown.client.config;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.platform.Services;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;

public final class ClientSettings {
    private static @Nullable ClientConfig config;

    private ClientSettings() {
    }

    public static Path path() {
        return Services.PLATFORM.configDir().resolve(ClientConfig.FILE_NAME);
    }

    public static synchronized ClientConfig get() {
        ClientConfig current = config;
        if (current == null) {
            current = ClientConfig.load(path());
            config = current;
        }
        return current;
    }

    public static synchronized void set(ClientConfig value) {
        config = value.copy();
        save();
    }

    public static synchronized void save() {
        try {
            get().save(path());
        } catch (IOException e) {
            Washdown.LOG.warn("Client-Konfiguration {} nicht gespeichert: {}", path(), e.toString());
        }
    }

    public static synchronized HighlightColor cycleHighlight() {
        HighlightColor color = get().cycleHighlight();
        save();
        return color;
    }

    public static synchronized void reload() {
        config = null;
    }
}
