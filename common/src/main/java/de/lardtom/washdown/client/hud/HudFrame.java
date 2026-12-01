package de.lardtom.washdown.client.hud;

import de.lardtom.washdown.dirt.client.LookReadout;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.List;

public record HudFrame(List<Text> chips, @Nullable Flight flight, @Nullable Text dist, @Nullable Text water, @Nullable Text job, int countdown,
                       List<Text> warnings, List<LookReadout.Line> look, boolean pilot) {
    public record Text(Component text, int color) {
    }

    public record Flight(String speed, String height, Component heightLabel, String climb, int climbColor, float battery, String percent,
                         Component rest) {
    }

    public static HudFrame foot(List<LookReadout.Line> look) {
        return new HudFrame(List.of(), null, null, null, null, 0, List.of(), look, false);
    }
}
