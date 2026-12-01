package de.lardtom.washdown.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.lardtom.washdown.client.osd.OsdGrid;
import de.lardtom.washdown.client.osd.OsdPart;
import de.lardtom.washdown.client.osd.OsdSlot;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.Map;

public final class ClientConfig {
    public static final String FILE_NAME = "washdown-client.json";
    public static final int VERSION = 2;
    public static final int FIRST_GRID_VERSION = 2;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private HighlightColor highlight = HighlightColor.DEFAULT;
    private final EnumMap<OsdPart, OsdSlot> osd = new EnumMap<>(OsdPart.class);

    public static ClientConfig defaults() {
        return new ClientConfig();
    }

    public HighlightColor highlight() {
        return this.highlight;
    }

    public void setHighlight(@Nullable HighlightColor color) {
        this.highlight = color == null ? HighlightColor.DEFAULT : color;
    }

    public HighlightColor cycleHighlight() {
        this.highlight = this.highlight.next();
        return this.highlight;
    }

    public OsdSlot slot(OsdPart part) {
        return this.osd.getOrDefault(part, OsdSlot.DEFAULT);
    }

    public void setSlot(OsdPart part, @Nullable OsdSlot slot) {
        if (slot == null || slot.isDefault()) {
            this.osd.remove(part);
        } else {
            this.osd.put(part, slot);
        }
    }

    public void move(OsdPart part, int col, int row) {
        OsdSlot slot = this.slot(part);
        int c = OsdGrid.clampCol(col);
        int r = OsdGrid.clampRow(row);
        this.setSlot(part, c == part.defaultCol() && r == part.defaultRow() ? new OsdSlot(slot.enabled(), false, 0, 0) : slot.at(c, r));
    }

    public int col(OsdPart part) {
        OsdSlot slot = this.slot(part);
        return slot.placed() ? slot.col() : part.defaultCol();
    }

    public int row(OsdPart part) {
        OsdSlot slot = this.slot(part);
        return slot.placed() ? slot.row() : part.defaultRow();
    }

    public void toggle(OsdPart part) {
        OsdSlot slot = this.slot(part);
        this.setSlot(part, slot.withEnabled(!slot.enabled()));
    }

    public boolean osdIsDefault() {
        return this.osd.isEmpty();
    }

    public void resetOsd() {
        this.osd.clear();
    }

    public ClientConfig copy() {
        ClientConfig copy = new ClientConfig();
        copy.highlight = this.highlight;
        copy.osd.putAll(this.osd);
        return copy;
    }

    public String toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("version", VERSION);
        root.addProperty("highlight_color", this.highlight.id());
        JsonObject parts = new JsonObject();
        for (Map.Entry<OsdPart, OsdSlot> entry : this.osd.entrySet()) {
            OsdSlot slot = entry.getValue();
            JsonObject part = new JsonObject();
            part.addProperty("enabled", slot.enabled());
            if (slot.placed()) {
                part.addProperty("col", slot.col());
                part.addProperty("row", slot.row());
            }
            parts.add(entry.getKey().id(), part);
        }
        root.add("osd", parts);
        return GSON.toJson(root);
    }

    public static ClientConfig fromJson(String json) {
        ClientConfig config = new ClientConfig();
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(json);
        } catch (RuntimeException e) {
            return config;
        }
        if (!(parsed instanceof JsonObject root)) {
            return config;
        }
        config.highlight = HighlightColor.byId(string(root, "highlight_color"));
        Integer version = integer(root, "version");
        boolean grid = version == null || version >= FIRST_GRID_VERSION;
        if (root.get("osd") instanceof JsonObject parts) {
            for (Map.Entry<String, JsonElement> entry : parts.entrySet()) {
                OsdPart part = OsdPart.byId(entry.getKey());
                if (part == null || !(entry.getValue() instanceof JsonObject object)) {
                    continue;
                }
                boolean enabled = bool(object, "enabled", true);
                Integer col = integer(object, "col");
                Integer row = integer(object, "row");
                config.setSlot(part, new OsdSlot(enabled, false, 0, 0));
                if (grid && col != null && row != null) {
                    config.move(part, col, row);
                }
            }
        }
        return config;
    }

    public static ClientConfig load(Path file) {
        if (!Files.isRegularFile(file)) {
            return defaults();
        }
        try {
            return fromJson(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            return defaults();
        }
    }

    public void save(Path file) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, this.toJson(), StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static @Nullable String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    private static boolean bool(JsonObject object, String key, boolean fallback) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() ? value.getAsBoolean() : fallback;
    }

    private static @Nullable Integer integer(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            return null;
        }
        double number = value.getAsDouble();
        if (!Double.isFinite(number)) {
            return null;
        }
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, Math.round(number)));
    }
}
