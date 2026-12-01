package de.lardtom.washdown.dev.client;

import java.util.function.Supplier;

public record Step(String name, int maxTicks, Supplier<Flow> body, Supplier<Flow> cleanup) {
    public static Step of(String name, int maxTicks, Supplier<Flow> body) {
        return new Step(name, maxTicks, body, Flow::new);
    }
}
