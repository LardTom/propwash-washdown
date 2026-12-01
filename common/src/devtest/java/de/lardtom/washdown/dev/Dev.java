package de.lardtom.washdown.dev;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.platform.Services;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

public final class Dev {
    public static final String SELFTEST = "washdown.selftest";
    public static final String SMOKETEST = "washdown.smoketest";
    public static final String SERVERSMOKE = "washdown.serversmoke";
    public static final String SCREENSHOTS = "washdown.screenshots";
    public static final String STEPS = "washdown.selftest.steps";
    public static final String RESULT_FILE = "washdown-selftest-result.txt";
    public static final String REPORT_FILE = "washdown-selftest-steps.txt";

    private Dev() {
    }

    public static boolean selftest() {
        return Boolean.getBoolean(SELFTEST);
    }

    public static boolean smoketest() {
        return !selftest() && Boolean.getBoolean(SMOKETEST);
    }

    public static boolean clientTest() {
        return selftest() || smoketest();
    }

    public static boolean serverSmoke() {
        return Boolean.getBoolean(SERVERSMOKE);
    }

    public static void result(String line) {
        write(RESULT_FILE, List.of(line));
    }

    public static void report(List<String> lines) {
        write(REPORT_FILE, lines);
    }

    private static void write(String name, List<String> lines) {
        try {
            Files.writeString(Services.PLATFORM.gameDir().resolve(name), String.join(System.lineSeparator(), lines) + System.lineSeparator(),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            Washdown.LOG.error("[Washdown-Test] {} nicht geschrieben", name, e);
        }
    }
}
