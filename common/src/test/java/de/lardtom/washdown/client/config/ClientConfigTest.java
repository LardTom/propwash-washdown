package de.lardtom.washdown.client.config;

import de.lardtom.washdown.client.osd.OsdGrid;
import de.lardtom.washdown.client.osd.OsdPart;
import de.lardtom.washdown.client.osd.OsdSlot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientConfigTest {
    @TempDir
    Path dir;

    private static void assertDefaults(ClientConfig config) {
        assertEquals(HighlightColor.WHITE, config.highlight());
        assertTrue(config.osdIsDefault());
        for (OsdPart part : OsdPart.values()) {
            assertEquals(OsdSlot.DEFAULT, config.slot(part), part.id());
        }
    }

    @Test
    void defaultsAreWhiteAndLegacyPlaces() {
        assertDefaults(ClientConfig.defaults());
        assertDefaults(ClientConfig.load(this.dir.resolve("fehlt.json")));
    }

    @Test
    void saveAndLoadRoundTrip() throws IOException {
        ClientConfig config = ClientConfig.defaults();
        config.setHighlight(HighlightColor.GREEN);
        config.move(OsdPart.WATER, 3, 2);
        config.toggle(OsdPart.WARNINGS);
        config.move(OsdPart.LOOK, 29, 15);
        config.toggle(OsdPart.LOOK);
        config.toggle(OsdPart.FLIGHT);
        config.toggle(OsdPart.FLIGHT);
        Path file = this.dir.resolve(ClientConfig.FILE_NAME);
        config.save(file);
        assertFalse(Files.exists(file.resolveSibling(file.getFileName() + ".tmp")), "Zwischendatei bleibt liegen");
        ClientConfig loaded = ClientConfig.load(file);
        assertEquals(HighlightColor.GREEN, loaded.highlight());
        assertEquals(new OsdSlot(true, true, 3, 2), loaded.slot(OsdPart.WATER));
        assertEquals(new OsdSlot(false, false, 0, 0), loaded.slot(OsdPart.WARNINGS));
        assertEquals(new OsdSlot(false, true, 29, 15), loaded.slot(OsdPart.LOOK));
        assertEquals(OsdSlot.DEFAULT, loaded.slot(OsdPart.FLIGHT), "zweimal umgeschaltet ist wieder Standard");
        assertEquals(config.toJson(), loaded.toJson());
        loaded.resetOsd();
        assertTrue(loaded.osdIsDefault());
        assertEquals(HighlightColor.GREEN, loaded.highlight(), "Zurücksetzen lässt die Farbe");
    }

    @Test
    void brokenFileFallsBackToDefaults() throws IOException {
        Path file = this.dir.resolve(ClientConfig.FILE_NAME);
        for (String text : List.of("{ kaputt", "", "[]", "null", "42", "\"weiß\"", "{\"osd\": 7}", "\u0000\u0001")) {
            Files.writeString(file, text, StandardCharsets.UTF_8);
            assertDefaults(ClientConfig.load(file));
        }
        Files.write(file, new byte[]{(byte) 0xFF, (byte) 0xFE, (byte) 0xC3});
        assertDefaults(ClientConfig.load(file));
    }

    @Test
    void wrongFieldsKeepTheirDefaults() {
        ClientConfig config = ClientConfig.fromJson("""
                {"highlight_color": 5,
                 "osd": {"water": {"col": "x", "row": 2},
                         "job": {"enabled": "nein", "col": 4, "row": 5},
                         "dist": {"col": 1e12, "row": -7},
                         "status": [1, 2],
                         "unbekannt": {"col": 1, "row": 1}}}
                """);
        assertEquals(HighlightColor.WHITE, config.highlight());
        assertEquals(OsdSlot.DEFAULT, config.slot(OsdPart.WATER), "Spalte kein Zahlwert: nicht platziert");
        assertEquals(new OsdSlot(true, true, 4, 5), config.slot(OsdPart.JOB), "an/aus kein Wahrheitswert: an");
        assertEquals(new OsdSlot(true, true, OsdGrid.COLS - 1, 0), config.slot(OsdPart.DIST), "geklemmt");
        assertEquals(OsdSlot.DEFAULT, config.slot(OsdPart.STATUS));
        assertEquals(HighlightColor.BLUE, ClientConfig.fromJson("{\"highlight_color\": \"blue\"}").highlight());
        assertEquals(HighlightColor.WHITE, ClientConfig.fromJson("{\"highlight_color\": \"lila\"}").highlight());
    }

    @Test
    void colourCyclesThroughFourAndBack() {
        ClientConfig config = ClientConfig.defaults();
        assertEquals(HighlightColor.RED, config.cycleHighlight());
        assertEquals(HighlightColor.GREEN, config.cycleHighlight());
        assertEquals(HighlightColor.BLUE, config.cycleHighlight());
        assertEquals(HighlightColor.WHITE, config.cycleHighlight());
        assertEquals(4, HighlightColor.values().length);
        for (HighlightColor color : HighlightColor.values()) {
            assertEquals(color, HighlightColor.byId(color.id()));
            assertTrue((color.rgb() & 0xFF000000) == 0, "nur RGB");
        }
        assertEquals(HighlightColor.WHITE, HighlightColor.byId(null));
        ClientConfig copy = config.copy();
        copy.cycleHighlight();
        assertEquals(HighlightColor.WHITE, config.highlight(), "Kopie ist unabhängig");
    }

    @Test
    void movingBackToTheDefaultCellIsTheDefaultAgain() {
        ClientConfig config = ClientConfig.defaults();
        config.move(OsdPart.WATER, 3, 2);
        assertTrue(config.slot(OsdPart.WATER).placed());
        config.move(OsdPart.WATER, OsdPart.WATER.defaultCol(), OsdPart.WATER.defaultRow());
        assertEquals(OsdSlot.DEFAULT, config.slot(OsdPart.WATER), "zurück auf dem Standardfeld");
        assertTrue(config.osdIsDefault());
        config.toggle(OsdPart.JOB);
        config.move(OsdPart.JOB, 1, 1);
        config.move(OsdPart.JOB, OsdPart.JOB.defaultCol(), OsdPart.JOB.defaultRow());
        assertEquals(new OsdSlot(false, false, 0, 0), config.slot(OsdPart.JOB), "aus bleibt aus");
        assertEquals(OsdPart.JOB.defaultCol(), config.col(OsdPart.JOB));
        assertEquals(OsdPart.JOB.defaultRow(), config.row(OsdPart.JOB));
    }

    @Test
    void positionsFromVersionOneAreDropped() {
        ClientConfig old = ClientConfig.fromJson("""
                {"version": 1, "highlight_color": "red", "osd": {"water": {"enabled": true, "col": 3, "row": 4},
                 "job": {"enabled": false, "col": 5, "row": 6}}}
                """);
        assertEquals(HighlightColor.RED, old.highlight());
        assertEquals(OsdSlot.DEFAULT, old.slot(OsdPart.WATER), "Ecke statt Mitte: alte Lage verfällt");
        assertEquals(new OsdSlot(false, false, 0, 0), old.slot(OsdPart.JOB), "an/aus bleibt");
        ClientConfig current = ClientConfig.fromJson("{\"version\": 2, \"osd\": {\"water\": {\"col\": 3, \"row\": 4}}}");
        assertEquals(new OsdSlot(true, true, 3, 4), current.slot(OsdPart.WATER));
        ClientConfig onDefault = ClientConfig.fromJson("{\"version\": 2, \"osd\": {\"water\": {\"col\": 15, \"row\": 11}}}");
        assertEquals(OsdSlot.DEFAULT, onDefault.slot(OsdPart.WATER), "Feld des Standardplatzes zählt als Standard");
    }

    @Test
    void slotsAreClampedToTheGrid() {
        ClientConfig config = ClientConfig.defaults();
        config.move(OsdPart.FLIGHT, 99, -5);
        assertEquals(new OsdSlot(true, true, OsdGrid.COLS - 1, 0), config.slot(OsdPart.FLIGHT));
        config.move(OsdPart.FLIGHT, -1, 40);
        assertEquals(new OsdSlot(true, true, 0, OsdGrid.ROWS - 1), config.slot(OsdPart.FLIGHT));
        assertEquals(new OsdSlot(true, false, 0, 0), new OsdSlot(true, false, 12, 7), "ohne Platz zählt die Lage nicht");
    }
}
