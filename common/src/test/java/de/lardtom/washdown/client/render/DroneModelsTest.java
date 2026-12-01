package de.lardtom.washdown.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.lardtom.washdown.drone.DroneType;
import de.lardtom.washdown.sim.CopterSpec;
import de.lardtom.washdown.sim.FramePoint;
import de.lardtom.washdown.sim.ObstacleSide;
import de.lardtom.washdown.sim.RotorSpec;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DroneModelsTest {
    private static final String ROOT = "/assets/washdown/";
    private static final double PIXEL = 1.0 / 16.0;
    private static final List<String> KINDS = List.of("dirt", "soot", "moss", "algae", "lime", "rust");

    private static JsonObject json(String path) throws IOException {
        try (InputStream in = DroneModelsTest.class.getResourceAsStream(ROOT + path)) {
            assertNotNull(in, path + " fehlt");
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static boolean exists(String path) {
        return DroneModelsTest.class.getResource(ROOT + path) != null;
    }

    private static String local(String id) {
        assertTrue(id.startsWith("washdown:"), id);
        return id.substring("washdown:".length());
    }

    private static List<JsonObject> named(JsonObject model, String name) {
        List<JsonObject> out = new ArrayList<>();
        for (JsonElement element : model.getAsJsonArray("elements")) {
            JsonObject el = element.getAsJsonObject();
            if (el.has("name") && el.get("name").getAsString().equals(name)) {
                out.add(el);
            }
        }
        return out;
    }

    private static double[] center(JsonObject el) {
        JsonArray from = el.getAsJsonArray("from");
        JsonArray to = el.getAsJsonArray("to");
        return new double[]{((from.get(0).getAsDouble() + to.get(0).getAsDouble()) * 0.5 - 8.0) * PIXEL,
                (from.get(1).getAsDouble() + to.get(1).getAsDouble()) * 0.5 * PIXEL,
                ((from.get(2).getAsDouble() + to.get(2).getAsDouble()) * 0.5 - 8.0) * PIXEL};
    }

    private static void near(FramePoint point, double comHeight, double[] actual, double tolerance, String label) {
        assertEquals(point.x(), actual[0], tolerance, label + " x");
        assertEquals(comHeight + point.y(), actual[1], tolerance, label + " y");
        assertEquals(point.z(), actual[2], tolerance, label + " z");
    }

    @Test
    void modelMatchesSpec() throws IOException {
        CopterSpec spec = CopterSpec.wd4();
        JsonObject body = json("models/item/" + spec.id() + "_body.json");
        JsonObject lance = json("models/item/" + spec.id() + "_lance.json");
        JsonObject prop = json("models/item/" + spec.id() + "_prop_cw.json");
        double[] axle = center(named(body, "tilt_axle").getFirst());
        near(spec.lancePivot(), spec.comHeight(), axle, 0.01, "Lanzen-Drehpunkt");
        JsonObject tip = named(lance, "nozzle_tip").getFirst();
        double tipZ = (tip.getAsJsonArray("from").get(2).getAsDouble() - 8.0) * PIXEL;
        double tipY = center(tip)[1];
        assertEquals(spec.nozzle().z() - spec.lancePivot().z(), tipZ, 0.02, "Düse vor dem Drehpunkt");
        assertEquals(spec.nozzle().y() - spec.lancePivot().y(), tipY, 0.02, "Düse auf Höhe der Achse");
        double couplingBottom = Double.POSITIVE_INFINITY;
        for (JsonObject coupling : named(body, "hose_coupling")) {
            couplingBottom = Math.min(couplingBottom, coupling.getAsJsonArray("from").get(1).getAsDouble() * PIXEL);
            double[] c = center(coupling);
            assertEquals(spec.hosePort().x(), c[0], 0.01, "Schlauchanschluss x");
            assertEquals(spec.hosePort().z(), c[2], 0.01, "Schlauchanschluss z");
        }
        assertEquals(spec.comHeight() + spec.hosePort().y(), couplingBottom, 0.01, "Schlauchanschluss unten an der Kupplung");
        for (ObstacleSide side : ObstacleSide.values()) {
            near(spec.sensor(side), spec.comHeight(), center(named(body, "sensor_" + side.name().toLowerCase(Locale.ROOT)).getFirst()), 0.03,
                    "Sensor " + side);
        }
        DroneType.FpvMount fpv = DroneType.WD4.fpv();
        double[] lens = center(named(body, "fpv_lens").getFirst());
        assertEquals(fpv.y(), lens[1], 0.02, "FPV-Linse Höhe");
        assertEquals(fpv.z(), lens[2], 0.02, "FPV-Linse vorn");
        double hubBottom = Double.POSITIVE_INFINITY;
        for (JsonObject hub : named(prop, "hub")) {
            hubBottom = Math.min(hubBottom, hub.getAsJsonArray("from").get(1).getAsDouble() * PIXEL);
        }
        List<JsonObject> motors = named(body, "motor");
        for (RotorSpec rotor : spec.rotors()) {
            double top = Double.NaN;
            for (JsonObject motor : motors) {
                double[] c = center(motor);
                if (Math.hypot(c[0] - rotor.x(), c[2] - rotor.z()) < 0.03) {
                    top = Double.isNaN(top) ? motor.getAsJsonArray("to").get(1).getAsDouble() * PIXEL
                            : Math.max(top, motor.getAsJsonArray("to").get(1).getAsDouble() * PIXEL);
                }
            }
            assertTrue(Double.isFinite(top), "kein Motor unter Rotor " + rotor);
            assertEquals(top, rotor.y() + hubBottom, 0.015, "Prop-Ebene passt nicht zum Motor bei " + rotor);
        }
    }

    @Test
    void renderModelsResolve() throws IOException {
        for (String name : DroneModels.ALL) {
            JsonObject item = json("items/render/" + name + ".json");
            String model = local(item.getAsJsonObject("model").get("model").getAsString());
            JsonObject data = json("models/" + model + ".json");
            assertTrue(data.getAsJsonArray("elements").size() > 0, model);
            for (var entry : data.getAsJsonObject("textures").entrySet()) {
                JsonElement value = entry.getValue();
                String sprite = value.isJsonObject() ? value.getAsJsonObject().get("sprite").getAsString() : value.getAsString();
                assertTrue(exists("textures/" + local(sprite) + ".png"), sprite);
            }
        }
    }

    @Test
    void propChoiceFollowsSpin() {
        assertEquals(DroneModels.PROP_CCW, DroneModels.prop(1, false));
        assertEquals(DroneModels.PROP_CW, DroneModels.prop(-1, false));
        assertEquals(DroneModels.PROP_BLUR, DroneModels.prop(1, true));
        assertEquals(DroneModels.PROP_BLUR, DroneModels.prop(-1, true));
    }

    @Test
    void designAssetsExist() {
        List<String> missing = new ArrayList<>();
        List<String> paths = new ArrayList<>(List.of("items/wd4.json", "items/pump.json", "items/dirt_cannon.json",
                "items/job_marker.json", "blockstates/pump.json", "models/block/pump.json", "textures/dirt/foam.png",
                "textures/entity/hose.png", "particles/spray.json", "particles/splash.json", "particles/drip.json"));
        for (String kind : KINDS) {
            for (int stage = 0; stage < 4; stage++) {
                paths.add("textures/dirt/" + kind + "_" + stage + ".png");
            }
        }
        for (String path : paths) {
            if (!exists(path)) {
                missing.add(path);
            }
        }
        assertTrue(missing.isEmpty(), "fehlt: " + missing);
    }
}
