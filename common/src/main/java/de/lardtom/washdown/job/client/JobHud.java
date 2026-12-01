package de.lardtom.washdown.job.client;

import de.lardtom.washdown.job.net.JobHudS2C;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

public final class JobHud {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int YELLOW = 0xFFFFBB00;
    private static final int GREEN = 0xFF4CD964;

    private JobHud() {
    }

    public static String osd(JobHudS2C hud, int age) {
        return switch (hud.phase()) {
            case JobHudS2C.COUNTDOWN -> "JOB START " + seconds(hud.countdown() - age);
            case JobHudS2C.RUNNING -> {
                int ticks = hud.ticks() + Math.min(age, 20);
                String time = clock(ticks) + (hud.limit() > 0 ? "/" + clock(hud.limit()) : "");
                yield String.format(Locale.ROOT, "COVER %d%%/%d  T %s", hud.cover() / 10, hud.target(), time);
            }
            case JobHudS2C.ENDED -> String.format(Locale.ROOT, "JOB DONE  COVER %d%%  T %s  SCORE %d", hud.cover() / 10, clock(hud.ticks()), hud.score());
            default -> "";
        };
    }

    public record Line(String text, int color) {
    }

    public static @Nullable Line line() {
        JobHudS2C hud = JobClient.hud();
        if (hud.phase() == JobHudS2C.NONE) {
            return null;
        }
        int color = hud.phase() == JobHudS2C.RUNNING ? hud.cover() / 10 >= hud.target() ? GREEN : WHITE : hud.phase() == JobHudS2C.ENDED ? GREEN : YELLOW;
        return new Line(osd(hud, JobClient.age()), color);
    }

    public static int countdownDigit() {
        JobHudS2C hud = JobClient.hud();
        return hud.phase() == JobHudS2C.COUNTDOWN ? seconds(hud.countdown() - JobClient.age()) : 0;
    }

    static int seconds(int ticks) {
        return Math.max(1, (Math.max(0, ticks) + 19) / 20);
    }

    static String clock(int ticks) {
        int seconds = Math.max(0, ticks) / 20;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
