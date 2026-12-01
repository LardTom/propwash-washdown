package de.lardtom.washdown.job;

import de.lardtom.washdown.dirt.CleaningSpeed;

import java.util.List;
import java.util.Locale;

public final class JobCsv {
    public static final String HEADER = "date,player,job,end,score,time_s,coverage_pct,water_l,dist_mean_m,dist_std_m,drift_max_m,wall_contacts,crashes,"
            + "stage_changes_near_wall,a_mode_s,hose_loops,drone,cleaning_speed";
    private static final String FORMULA = "=+-@\t\r";

    private JobCsv() {
    }

    public static String text(String value) {
        String s = value == null ? "" : value;
        if (!s.isEmpty() && FORMULA.indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        if (s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0 || s.indexOf(';') >= 0
                || s.indexOf('\'') == 0) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    public static String number(double value, int digits) {
        if (!Double.isFinite(value)) {
            return "";
        }
        return String.format(Locale.ROOT, "%." + Math.max(0, digits) + "f", value);
    }

    public static boolean needsHeader(String existing) {
        String last = null;
        for (String row : existing.split("\r?\n")) {
            if (row.startsWith("date,")) {
                last = row;
            }
        }
        return !HEADER.equals(last);
    }

    public static String line(String date, String player, String job, String end, int score, JobStats.Summary s, String drone, int speed) {
        return String.join(",", List.of(text(date), text(player), text(job), text(end), Integer.toString(score), number(s.seconds(), 1),
                number(s.coverage() * 100.0, 1), number(s.water(), 1), number(s.distMean(), 2), number(s.distStd(), 2), number(s.driftMax(), 2),
                Integer.toString(s.contacts()), Integer.toString(s.crashes()), Integer.toString(s.stageChanges()), number(s.attitudeSeconds(), 1),
                Integer.toString(s.loops()), text(drone), Integer.toString(CleaningSpeed.clamp(speed))));
    }
}
