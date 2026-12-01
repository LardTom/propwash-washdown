package de.lardtom.washdown.job;

import java.util.Locale;

public final class JobNames {
    public static final int MAX_LENGTH = 32;
    private static final String EXTRA = "äöüÄÖÜß_-";

    private JobNames() {
    }

    public static String sanitize(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        boolean gap = false;
        for (int i = 0; i < raw.length() && out.length() < MAX_LENGTH; i++) {
            char c = raw.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                gap = out.length() > 0;
                continue;
            }
            if (!allowed(c)) {
                continue;
            }
            if (gap) {
                if (out.length() + 2 > MAX_LENGTH) {
                    break;
                }
                out.append(' ');
                gap = false;
            }
            out.append(c);
        }
        return out.toString();
    }

    public static boolean allowed(char c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || EXTRA.indexOf(c) >= 0;
    }

    public static boolean valid(String name) {
        return name != null && !name.isEmpty() && name.equals(sanitize(name));
    }

    public static String key(String name) {
        return sanitize(name).toLowerCase(Locale.ROOT);
    }
}
