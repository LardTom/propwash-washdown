package de.lardtom.washdown.rules;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.dirt.CleaningSpeed;
import de.lardtom.propwash.api.worldrule.WorldRule;
import de.lardtom.propwash.api.worldrule.WorldRules;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class WashdownRules {
    public static final String WATER_LIMIT = "water_limit";
    public static final String HOSE_LENGTH = "hose_length";
    public static final String SOFT_START = "soft_start";
    public static final String RUNOFF = "runoff";
    public static final String CLEANING_SPEED = "cleaning_speed";
    public static final String RADAR_FALSE_ALARMS = "radar_false_alarms";
    public static final String GPS_SHADOW = "gps_shadow";
    public static final String WIND_SPEED = "wind_speed";
    public static final String WALL_EFFECT = "wall_effect";
    public static final String BRAKE_DISTANCE = "brake_distance";
    public static final String TARGET_COVERAGE = "target_coverage";
    public static final String JOB_TIME_LIMIT = "job_time_limit";
    public static final List<String> NAMES = List.of(WATER_LIMIT, HOSE_LENGTH, SOFT_START, RUNOFF, CLEANING_SPEED, RADAR_FALSE_ALARMS, GPS_SHADOW,
            WIND_SPEED, WALL_EFFECT, BRAKE_DISTANCE, TARGET_COVERAGE, JOB_TIME_LIMIT);
    public static final int WATER_LIMIT_MAX = 100000;
    public static final int HOSE_LENGTH_DEFAULT = 30;
    public static final int HOSE_LENGTH_MIN = 10;
    public static final int HOSE_LENGTH_MAX = 60;
    public static final int WIND_DEFAULT = 3;
    public static final int WIND_MAX = 20;
    public static final int BRAKE_DEFAULT = 3;
    public static final int BRAKE_MIN = 1;
    public static final int BRAKE_MAX = 10;
    public static final int TARGET_COVERAGE_DEFAULT = 95;
    public static final int TARGET_COVERAGE_MIN = 50;
    public static final int TARGET_COVERAGE_MAX = 100;
    public static final int JOB_TIME_LIMIT_MAX = 120;

    private static @Nullable WorldRule<Integer> waterLimit;
    private static @Nullable WorldRule<Integer> hoseLength;
    private static @Nullable WorldRule<Boolean> softStart;
    private static @Nullable WorldRule<Boolean> runoff;
    private static @Nullable WorldRule<Integer> cleaningSpeed;
    private static @Nullable WorldRule<Boolean> sensorFalseAlarms;
    private static @Nullable WorldRule<Boolean> gpsShadow;
    private static @Nullable WorldRule<Integer> windSpeed;
    private static @Nullable WorldRule<Boolean> wallEffect;
    private static @Nullable WorldRule<Integer> brakeDistance;
    private static @Nullable WorldRule<Integer> targetCoverage;
    private static @Nullable WorldRule<Integer> jobTimeLimit;

    private WashdownRules() {
    }

    public static synchronized void register(WorldRules rules) {
        if (waterLimit != null) {
            return;
        }
        waterLimit = rules.registerInt(Washdown.id(WATER_LIMIT), 0, 0, WATER_LIMIT_MAX);
        hoseLength = rules.registerInt(Washdown.id(HOSE_LENGTH), HOSE_LENGTH_DEFAULT, HOSE_LENGTH_MIN, HOSE_LENGTH_MAX);
        softStart = rules.registerBoolean(Washdown.id(SOFT_START), true);
        runoff = rules.registerBoolean(Washdown.id(RUNOFF), true);
        cleaningSpeed = rules.registerInt(Washdown.id(CLEANING_SPEED), CleaningSpeed.REFERENCE, CleaningSpeed.MIN, CleaningSpeed.MAX);
        sensorFalseAlarms = rules.registerBoolean(Washdown.id(RADAR_FALSE_ALARMS), true);
        gpsShadow = rules.registerBoolean(Washdown.id(GPS_SHADOW), true);
        windSpeed = rules.registerInt(Washdown.id(WIND_SPEED), WIND_DEFAULT, 0, WIND_MAX);
        wallEffect = rules.registerBoolean(Washdown.id(WALL_EFFECT), true);
        brakeDistance = rules.registerInt(Washdown.id(BRAKE_DISTANCE), BRAKE_DEFAULT, BRAKE_MIN, BRAKE_MAX);
        targetCoverage = rules.registerInt(Washdown.id(TARGET_COVERAGE), TARGET_COVERAGE_DEFAULT, TARGET_COVERAGE_MIN, TARGET_COVERAGE_MAX);
        jobTimeLimit = rules.registerInt(Washdown.id(JOB_TIME_LIMIT), 0, 0, JOB_TIME_LIMIT_MAX);
        List<WorldRule<?>> all = List.of(waterLimit, hoseLength, softStart, runoff, cleaningSpeed, sensorFalseAlarms, gpsShadow, windSpeed, wallEffect,
                brakeDistance, targetCoverage, jobTimeLimit);
        for (WorldRule<?> rule : all) {
            rules.raceNeutral(rule);
        }
        rules.presetValue(cleaningSpeed, WorldRules.PRESET_REALISTIC, CleaningSpeed.REALISTIC);
        rules.presetValue(cleaningSpeed, WorldRules.PRESET_TRAINING, CleaningSpeed.REFERENCE);
        rules.presetValue(cleaningSpeed, WorldRules.PRESET_ARCADE, CleaningSpeed.ARCADE);
        rules.presetValue(sensorFalseAlarms, WorldRules.PRESET_ARCADE, false);
        rules.presetValue(gpsShadow, WorldRules.PRESET_ARCADE, false);
        rules.presetValue(wallEffect, WorldRules.PRESET_ARCADE, false);
        rules.presetValue(windSpeed, WorldRules.PRESET_ARCADE, 0);
    }

    public static boolean registered() {
        return waterLimit != null;
    }

    public static int waterLimit(@Nullable Level level) {
        return intValue(waterLimit, level, 0);
    }

    public static int hoseLength(@Nullable Level level) {
        return intValue(hoseLength, level, HOSE_LENGTH_DEFAULT);
    }

    public static boolean softStart(@Nullable Level level) {
        return boolValue(softStart, level, true);
    }

    public static boolean runoff(@Nullable Level level) {
        return boolValue(runoff, level, true);
    }

    public static int cleaningSpeedLevel(@Nullable Level level) {
        return CleaningSpeed.clamp(intValue(cleaningSpeed, level, CleaningSpeed.REFERENCE));
    }

    public static CleaningSpeed cleaningSpeed(@Nullable Level level) {
        return CleaningSpeed.of(cleaningSpeedLevel(level));
    }

    public static boolean sensorFalseAlarms(@Nullable Level level) {
        return boolValue(sensorFalseAlarms, level, true);
    }

    public static boolean gpsShadow(@Nullable Level level) {
        return boolValue(gpsShadow, level, true);
    }

    public static int windSpeed(@Nullable Level level) {
        return intValue(windSpeed, level, WIND_DEFAULT);
    }

    public static boolean wallEffect(@Nullable Level level) {
        return boolValue(wallEffect, level, true);
    }

    public static int brakeDistance(@Nullable Level level) {
        return intValue(brakeDistance, level, BRAKE_DEFAULT);
    }

    public static int targetCoverage(@Nullable Level level) {
        return Math.clamp(intValue(targetCoverage, level, TARGET_COVERAGE_DEFAULT), TARGET_COVERAGE_MIN, TARGET_COVERAGE_MAX);
    }

    public static int jobTimeLimit(@Nullable Level level) {
        return Math.clamp(intValue(jobTimeLimit, level, 0), 0, JOB_TIME_LIMIT_MAX);
    }

    private static int intValue(@Nullable WorldRule<Integer> rule, @Nullable Level level, int fallback) {
        if (rule == null) {
            return fallback;
        }
        Integer value = rule.get(level);
        return value == null ? fallback : value;
    }

    private static boolean boolValue(@Nullable WorldRule<Boolean> rule, @Nullable Level level, boolean fallback) {
        if (rule == null) {
            return fallback;
        }
        Boolean value = rule.get(level);
        return value == null ? fallback : value;
    }
}
