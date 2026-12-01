package de.lardtom.washdown.rules;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuleTextTest {
    private static final List<String> DESIGN = List.of("water_limit", "hose_length", "soft_start", "runoff", "cleaning_speed", "radar_false_alarms",
            "gps_shadow", "wind_speed", "wall_effect", "brake_distance", "target_coverage", "job_time_limit");

    private static JsonObject lang(String code) throws IOException {
        try (InputStream in = RuleTextTest.class.getResourceAsStream("/assets/washdown/lang/" + code + ".json")) {
            assertNotNull(in, "Sprachdatei " + code + " fehlt");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void allDesignRulesAreNamedAndExplainedInBothLanguages() throws IOException {
        assertEquals(DESIGN, WashdownRules.NAMES);
        JsonObject de = lang("de_de");
        JsonObject en = lang("en_us");
        for (String name : WashdownRules.NAMES) {
            for (String key : List.of("gamerule.washdown." + name, "gamerule.washdown." + name + ".description")) {
                assertTrue(de.has(key), "de_de: " + key + " fehlt");
                assertTrue(en.has(key), "en_us: " + key + " fehlt");
            }
        }
        for (String key : List.of("washdown.switch.sensors_off", "washdown.switch.sensors_off.description", "key.washdown.sensors_off")) {
            assertTrue(de.has(key) && en.has(key), key + " fehlt");
        }
    }

    @Test
    void bothLanguagesHaveTheSameKeys() throws IOException {
        assertEquals(lang("de_de").keySet(), lang("en_us").keySet());
    }
}
