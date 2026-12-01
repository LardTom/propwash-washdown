package de.lardtom.washdown.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyTextTest {
    private static final String LANG = "/assets/washdown/lang/";
    private static final List<String> LANGUAGES = List.of("en_us", "de_de");
    private static final Pattern SINGLE = Pattern.compile("(?<![\\p{L}\\p{N}_%./\\-’'])([A-Z])(?![\\p{L}\\p{N}_'’./\\-])");
    private static final Pattern PAIR = Pattern.compile("(?<![\\p{L}\\p{N}])[A-Z]/[A-Z](?![\\p{L}\\p{N}])");
    private static final Pattern NAMED = Pattern.compile("Bild ?[↑↓]|Page ?(Up|Down)|\\bPg ?(Up|Dn)\\b|\\bEntf\\b|\\bDel\\b"
            + "|\\b(hold|press|tap)( the)? Delete\\b|Pfeiltaste|Pfeil (links|rechts|hoch|runter)|[Aa]rrow keys?"
            + "|(left|right|up|down)(/(left|right|up|down))? arrow|Leertaste|[Ss]pace ?bar|\\bStrg\\b|\\bCtrl\\b|\\bShift\\b"
            + "|\\bEsc\\b|Enter-Taste|Enter key|Tab-Taste|Tab key|\\bF\\d{1,2}\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNIT = Pattern.compile("(%(\\d\\$)?s|\\d) $");
    private static final Pattern ARTICLE = Pattern.compile("^ (?!and\\b|or\\b)[a-z]{2,}");
    private static final Map<String, String> EXCEPTIONS = Map.of();

    private static JsonObject lang(String code) throws IOException {
        try (InputStream in = KeyTextTest.class.getResourceAsStream(LANG + code + ".json")) {
            assertNotNull(in, "Sprachdatei " + code + " fehlt");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    static List<String> fixedKeys(String key, String value, boolean english) {
        List<String> found = new ArrayList<>();
        Matcher single = SINGLE.matcher(value);
        while (single.find()) {
            if (UNIT.matcher(value.substring(0, single.start())).find()) {
                continue;
            }
            String before = value.substring(0, single.start()).stripTrailing();
            boolean sentenceStart = before.isEmpty() || before.endsWith(".") || before.endsWith(":");
            if (english && single.group(1).equals("A") && sentenceStart && ARTICLE.matcher(value.substring(single.end())).find()) {
                continue;
            }
            found.add(key + ": „" + single.group(1) + "“ in „" + value + "“");
        }
        Matcher pair = PAIR.matcher(value);
        while (pair.find()) {
            if (!UNIT.matcher(value.substring(0, pair.start())).find()) {
                found.add(key + ": „" + pair.group() + "“ in „" + value + "“");
            }
        }
        Matcher named = NAMED.matcher(value);
        while (named.find()) {
            found.add(key + ": „" + named.group() + "“ in „" + value + "“");
        }
        return found;
    }

    @Test
    void noLangValueNamesAFixedKey() throws IOException {
        List<String> found = new ArrayList<>();
        for (String code : LANGUAGES) {
            JsonObject lang = lang(code);
            for (Map.Entry<String, JsonElement> entry : lang.entrySet()) {
                if (EXCEPTIONS.containsKey(entry.getKey())) {
                    continue;
                }
                for (String hit : fixedKeys(entry.getKey(), entry.getValue().getAsString(), code.equals("en_us"))) {
                    found.add(code + " " + hit);
                }
            }
        }
        assertTrue(found.isEmpty(), "Feste Tasten in Texten (Aktion nennen oder %s mit echter Belegung):\n" + String.join("\n", found));
    }

    @Test
    void exceptionsStillExistAndStillNeedTheirReason() throws IOException {
        for (String code : LANGUAGES) {
            JsonObject lang = lang(code);
            for (Map.Entry<String, String> exception : EXCEPTIONS.entrySet()) {
                assertTrue(lang.has(exception.getKey()), code + ": Ausnahme " + exception.getKey() + " gibt es nicht mehr");
                assertFalse(fixedKeys(exception.getKey(), lang.get(exception.getKey()).getAsString(), code.equals("en_us")).isEmpty(),
                        code + ": Ausnahme " + exception.getKey() + " ist überflüssig (" + exception.getValue() + ")");
            }
        }
    }

    @Test
    void guardCatchesTheOldTexts() {
        List<String> old = List.of(
                "Z schaltet scharf, Z 0,5 s halten entschärft.",
                "Nochmal Rechtsklick, Y oder Funke wegstecken beendet.",
                "In NORMAL mode hold W to climb, let go to hold altitude, S descends. A and D yaw, the arrow keys pitch and roll.",
                "Mit Bild ↓ die Winde auf die Last senken.",
                "Lower the winch onto the load with Page Down.",
                "Im Notfall Entf 3 s halten.",
                "In an emergency hold Delete for 3 s.",
                "With FPV goggles: FPV and load camera (V), without: line of sight",
                "Nochmal V: zurück zu FPV",
                "Fliegen mit W/S/A/D");
        for (String text : old) {
            assertFalse(fixedKeys("alt", text, true).isEmpty(), "nicht erkannt: " + text);
        }
        List<String> fine = List.of("HOME %s M", "WIND %s M/S", "%s / %s L", "Bucket: 10 L of water", "EMERGENCY DROP IN %s S",
                "A fleet flies one drone type only.", "WD-4 #1", "z. B. Nord und Süd", "Die Taste „Haken“ macht den Haken bereit.");
        for (String text : fine) {
            assertEquals(List.of(), fixedKeys("ok", text, true), text);
        }
    }

    @Test
    void runtimeKeyTextsTakeTheRealBinding() throws IOException {
        for (String code : LANGUAGES) {
            JsonObject lang = lang(code);
            assertTrue(lang.get("washdown.item.drone.cameras").getAsString().contains("%s"), code + ": Kamera-Taste fehlt als %s");
            assertTrue(lang.get("washdown.item.drone.stop").getAsString().contains("%s"), code + ": Beenden-Taste fehlt als %s");
        }
    }
}
