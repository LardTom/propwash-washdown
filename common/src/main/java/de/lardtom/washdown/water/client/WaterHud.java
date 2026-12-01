package de.lardtom.washdown.water.client;

import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.sim.water.SprayStage;
import de.lardtom.washdown.water.DroneWater;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class WaterHud {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int YELLOW = 0xFFFFBB00;
    private static final int RED = 0xFFFF453A;
    private static final int CYAN = 0xFF64D2FF;
    private static final int GREY = 0xFFB0B4BA;

    private WaterHud() {
    }

    public record Line(String text, int color) {
    }

    public static String osd(WashDrone drone) {
        DroneWater water = drone.water();
        float left = drone.waterLeft();
        String h2o = !water.connected() ? "H2O --" : left < 0.0F ? "H2O INF" : String.format(Locale.ROOT, "H2O %.0fL", Math.floor(left));
        String line = String.format(Locale.ROOT, "%s  BAR %.0f  L/MIN %.0f  %s", water.stage().osd(), water.valve().bar(), water.valve().flow(), h2o);
        return water.foam() ? line + "  FOAM" : line;
    }

    public static Line line(WashDrone drone) {
        DroneWater water = drone.water();
        int color = water.valve().spraying() ? CYAN : water.stage() == SprayStage.OFF ? GREY : YELLOW;
        return new Line(osd(drone), color);
    }

    public static List<Line> warnings(WashDrone drone) {
        List<Line> out = new ArrayList<>();
        DroneWater water = drone.water();
        boolean wants = water.stage() != SprayStage.OFF;
        if (wants && !water.connected()) {
            out.add(new Line("NO HOSE", RED));
        } else if (water.connected() && drone.waterLeft() == 0.0F) {
            out.add(new Line("H2O EMPTY", RED));
        } else if (wants && water.heightLimited() && water.valve().spraying()) {
            out.add(new Line("PUMP LIMIT", YELLOW));
        }
        if (water.taut()) {
            out.add(new Line("HOSE TAUT", RED));
        }
        if (water.loop()) {
            out.add(new Line("HOSE LOOP UNDER PROPS", RED));
        }
        if (wants && water.foam() && water.stage() == SprayStage.HIGH) {
            out.add(new Line("FOAM = LOW PRESSURE", WHITE));
        }
        return out;
    }
}
