package de.lardtom.washdown.dev.client;

public record Result(boolean done, boolean failed, String message) {
    private static final Result PENDING = new Result(false, false, "");
    private static final Result PASS = new Result(true, false, "");

    public static Result pending() {
        return PENDING;
    }

    public static Result pass() {
        return PASS;
    }

    public static Result pass(String message) {
        return new Result(true, false, message);
    }

    public static Result fail(String message) {
        return new Result(true, true, message);
    }
}
