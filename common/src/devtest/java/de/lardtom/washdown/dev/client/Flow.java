package de.lardtom.washdown.dev.client;

import de.lardtom.washdown.Washdown;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class Flow {
    private static final int SERVER_TIMEOUT_TICKS = 200;

    @FunctionalInterface
    public interface Stage {
        Result tick(int ticks);
    }

    @FunctionalInterface
    public interface ServerCheck {
        @Nullable String check(MinecraftServer server);
    }

    private record Named(String label, Stage stage) {
    }

    private final List<Named> stages = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    private int index;
    private int ticks;
    private @Nullable CompletableFuture<@Nullable String> future;

    public Flow then(String label, Stage stage) {
        this.stages.add(new Named(label, stage));
        return this;
    }

    public Flow run(String label, Runnable action) {
        return this.then(label, ticks -> {
            action.run();
            return Result.pass();
        });
    }

    public Flow check(String label, Supplier<@Nullable String> check) {
        return this.then(label, ticks -> {
            String why = check.get();
            return why == null ? Result.pass() : Result.fail(why);
        });
    }

    public Flow await(String label, int maxTicks, BooleanSupplier condition) {
        return this.then(label, ticks -> {
            if (condition.getAsBoolean()) {
                return Result.pass();
            }
            return ticks >= maxTicks ? Result.fail("nicht erreicht nach " + maxTicks + " Ticks") : Result.pending();
        });
    }

    public Flow sleep(int count) {
        return this.then("warten", ticks -> ticks >= count ? Result.pass() : Result.pending());
    }

    public Flow server(String label, Consumer<MinecraftServer> action) {
        return this.serverCheck(label, server -> {
            action.accept(server);
            return null;
        });
    }

    public Flow serverCheck(String label, ServerCheck check) {
        return this.then(label, ticks -> {
            if (ticks == 0) {
                MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
                if (server == null) {
                    return Result.fail("kein integrierter Server");
                }
                this.future = server.submit(() -> check.check(server));
                return Result.pending();
            }
            CompletableFuture<@Nullable String> pending = this.future;
            if (pending == null || !pending.isDone()) {
                return ticks >= SERVER_TIMEOUT_TICKS ? Result.fail("Server antwortet nicht") : Result.pending();
            }
            this.future = null;
            try {
                String why = pending.join();
                return why == null ? Result.pass() : Result.fail(why);
            } catch (CompletionException e) {
                Throwable cause = e.getCause() == null ? e : e.getCause();
                Washdown.LOG.error("[Washdown-Test] Server-Aktion '{}' fehlgeschlagen", label, cause);
                return Result.fail(cause.getMessage() == null ? cause.toString() : cause.getMessage());
            }
        });
    }

    public Result tick() {
        if (this.index >= this.stages.size()) {
            return Result.pass(String.join("; ", this.notes));
        }
        Named named = this.stages.get(this.index);
        Result result;
        try {
            result = named.stage().tick(this.ticks);
        } catch (Throwable t) {
            Washdown.LOG.error("[Washdown-Test] Abschnitt '{}' warf", named.label(), t);
            result = Result.fail("Ausnahme " + t);
        }
        this.ticks++;
        if (!result.done()) {
            return result;
        }
        if (result.failed()) {
            return Result.fail(named.label() + ": " + result.message());
        }
        if (!result.message().isEmpty()) {
            this.notes.add(result.message());
            Washdown.LOG.info("[Washdown-Test] {}: {}", named.label(), result.message());
        }
        this.index++;
        this.ticks = 0;
        return this.index >= this.stages.size() ? Result.pass(String.join("; ", this.notes)) : Result.pending();
    }
}
