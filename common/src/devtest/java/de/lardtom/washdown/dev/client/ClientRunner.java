package de.lardtom.washdown.dev.client;

import com.mojang.blaze3d.platform.InputConstants;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.dev.Dev;
import de.lardtom.washdown.platform.Services;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public final class ClientRunner {
    public static final String WORLD_NAME = "Washdown Selftest";
    private static final String TAG = "[Washdown-Test]";
    private static final long WATCHDOG_MILLIS = 10L * 60L * 1000L;
    private static final long SMOKE_WATCHDOG_MILLIS = 5L * 60L * 1000L;
    private static final int TITLE_TIMEOUT_TICKS = 20 * 90;
    private static final int WORLD_TIMEOUT_TICKS = 20 * 180;
    private static final int SETTLE_TICKS = 60;
    private static final int LEAVE_TIMEOUT_TICKS = 20 * 60;
    private static final int CLEANUP_TICKS = 20 * 30;

    private enum Phase { WAIT_TITLE, WAIT_WORLD, SETTLE, RUN, WAIT_LEFT, FINISH, DONE }

    private static final List<String> FAILURES = new ArrayList<>();
    private static final List<String> REPORT = new ArrayList<>();
    private static Phase phase = Phase.WAIT_TITLE;
    private static int phaseTicks;
    private static List<Step> steps = List.of();
    private static int stepIndex;
    private static int stepTicks;
    private static @Nullable Flow body;
    private static @Nullable Flow cleanup;
    private static int passed;
    private static boolean smoke;
    private static boolean started;
    private static volatile boolean finished;
    private static long startMillis;

    private ClientRunner() {
    }

    public static void tick(Minecraft mc) {
        Clip.tick();
        if (!started) {
            start();
        }
        phaseTicks++;
        try {
            switch (phase) {
                case WAIT_TITLE -> waitTitle(mc);
                case WAIT_WORLD -> waitWorld(mc);
                case SETTLE -> {
                    if (phaseTicks >= SETTLE_TICKS) {
                        steps = smoke ? WashdownSteps.smoke() : WashdownSteps.only(WashdownSteps.selftest(), System.getProperty(Dev.STEPS, ""));
                        Washdown.LOG.info("{} starte {} Schritte", TAG, steps.size());
                        startStep(0);
                        setPhase(Phase.RUN);
                    }
                }
                case RUN -> {
                    if (runStep()) {
                        leaveWorld(mc);
                    }
                }
                case WAIT_LEFT -> {
                    if (mc.level == null && mc.player == null && mc.getSingleplayerServer() == null && phaseTicks > 5) {
                        setPhase(Phase.FINISH);
                    } else if (phaseTicks > LEAVE_TIMEOUT_TICKS) {
                        FAILURES.add("Welt nicht verlassen (Screen: " + screenName(mc) + ")");
                        setPhase(Phase.FINISH);
                    }
                }
                case FINISH -> finish(mc);
                case DONE -> {
                }
            }
        } catch (Throwable t) {
            Washdown.LOG.error("{} Fehler im Läufer (Phase {})", TAG, phase, t);
            if (phase.ordinal() < Phase.WAIT_LEFT.ordinal()) {
                FAILURES.add("Läufer-Fehler in Phase " + phase + ": " + t);
                leaveWorld(mc);
            } else if (phase != Phase.FINISH && phase != Phase.DONE) {
                FAILURES.add("Läufer-Fehler in Phase " + phase + ": " + t);
                setPhase(Phase.FINISH);
            } else if (phase != Phase.DONE) {
                setPhase(Phase.DONE);
                mc.stop();
            }
        }
    }

    private static void start() {
        started = true;
        smoke = Dev.smoketest();
        startMillis = System.currentTimeMillis();
        Washdown.LOG.info("{} {} aktiv ({})", TAG, smoke ? "Rauchtest" : "Selbsttest", Services.PLATFORM.name());
        long timeout = smoke ? SMOKE_WATCHDOG_MILLIS : WATCHDOG_MILLIS;
        Thread watchdog = new Thread(() -> {
            try {
                Thread.sleep(timeout);
            } catch (InterruptedException e) {
                return;
            }
            if (!finished) {
                String where = phase == Phase.RUN && stepIndex < steps.size() ? " in Schritt " + steps.get(stepIndex).name() : "";
                Washdown.LOG.error("{} FAIL Watchdog: Client hängt in Phase {}{}", TAG, phase, where);
                Dev.result("FAIL Watchdog: Client hängt in Phase " + phase + where);
                Runtime.getRuntime().halt(3);
            }
        }, "Washdown-Test-Watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }

    private static void waitTitle(Minecraft mc) {
        if (mc.gui.screen() instanceof TitleScreen && phaseTicks > 10) {
            String mixins = mixinCheck();
            if (mixins != null) {
                FAILURES.add(mixins);
            } else {
                REPORT.add("PASS Mixins angewendet (Camera, KeyboardInput, GameRenderer, Hud)");
                Washdown.LOG.info("{} Mixins angewendet", TAG);
            }
            createWorld(mc);
            setPhase(Phase.WAIT_WORLD);
        } else if (phaseTicks > TITLE_TIMEOUT_TICKS) {
            FAILURES.add("Titelbildschirm nicht erreicht, Screen: " + screenName(mc));
            setPhase(Phase.FINISH);
        }
    }

    private static void waitWorld(Minecraft mc) {
        Screen screen = mc.gui.screen();
        if (screen instanceof ConfirmScreen confirm && phaseTicks % 20 == 0) {
            Washdown.LOG.info("{} bestätige {}", TAG, confirm.getTitle().getString());
            pressButton(confirm, CommonComponents.GUI_YES.getString());
        }
        if (mc.player != null && mc.level != null && screen == null) {
            Washdown.LOG.info("{} Welt geladen nach {} Ticks", TAG, phaseTicks);
            setPhase(Phase.SETTLE);
        } else if (phaseTicks > WORLD_TIMEOUT_TICKS) {
            FAILURES.add("Welt nicht geladen (Screen: " + screenName(mc) + ")");
            leaveWorld(mc);
        }
    }

    static @Nullable String mixinCheck() {
        List<String> missing = new ArrayList<>();
        if (!hasHandler(Camera.class, "washdown$droneView")) {
            missing.add("CameraMixin");
        }
        if (!hasHandler(KeyboardInput.class, "washdown$holdStill")) {
            missing.add("KeyboardInputMixin");
        }
        if (!hasHandler(GameRenderer.class, "washdown$hideHands")) {
            missing.add("GameRendererMixin");
        }
        if (!hasHandler(Hud.class, "washdown$hideCrosshair")) {
            missing.add("HudMixin");
        }
        return missing.isEmpty() ? null : "Mixins fehlen: " + String.join(", ", missing);
    }

    private static boolean hasHandler(Class<?> type, String name) {
        for (Method method : type.getDeclaredMethods()) {
            if (method.getName().contains(name)) {
                return true;
            }
        }
        return false;
    }

    private static void createWorld(Minecraft mc) {
        deleteOldWorlds(mc);
        CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(new TitleScreen()));
        if (!(mc.gui.screen() instanceof CreateWorldScreen screen)) {
            throw new IllegalStateException("CreateWorldScreen wurde nicht geöffnet, sondern " + screenName(mc));
        }
        WorldCreationUiState ui = screen.getUiState();
        ui.setName(WORLD_NAME);
        Holder<WorldPreset> flat = ui.getSettings().worldgenLoadContext().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT);
        ui.setWorldType(new WorldCreationUiState.WorldTypeEntry(flat));
        ui.setSeed("1");
        ui.setGenerateStructures(false);
        ui.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
        ui.getGameRules().set(GameRules.ADVANCE_TIME, false, null);
        ui.getGameRules().set(GameRules.ADVANCE_WEATHER, false, null);
        ui.getGameRules().set(GameRules.SPAWN_MOBS, false, null);
        Washdown.LOG.info("{} lege Welt '{}' an", TAG, ui.getTargetFolder());
        if (!pressButton(screen, Component.translatable("selectWorld.create").getString())) {
            throw new IllegalStateException("Knopf 'selectWorld.create' nicht gefunden");
        }
    }

    private static void deleteOldWorlds(Minecraft mc) {
        Path saves = mc.getLevelSource().getBaseDir();
        if (!Files.isDirectory(saves)) {
            return;
        }
        try (Stream<Path> worlds = Files.list(saves)) {
            for (Path world : worlds.filter(p -> p.getFileName().toString().startsWith(WORLD_NAME)).toList()) {
                try (Stream<Path> files = Files.walk(world)) {
                    for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
                        Files.deleteIfExists(p);
                    }
                }
            }
        } catch (IOException e) {
            Washdown.LOG.warn("{} alte Welten nicht gelöscht: {}", TAG, e.toString());
        }
    }

    private static boolean pressButton(Screen screen, String text) {
        for (GuiEventListener child : screen.children()) {
            if (child instanceof Button button && text.equals(button.getMessage().getString())) {
                button.onPress(new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
                return true;
            }
        }
        return false;
    }

    private static void startStep(int index) {
        stepIndex = index;
        stepTicks = 0;
        body = null;
        cleanup = null;
        if (index < steps.size()) {
            Step step = steps.get(index);
            Washdown.LOG.info("{} Schritt {}/{}: {}", TAG, index + 1, steps.size(), step.name());
            body = step.body().get();
        }
    }

    private static boolean runStep() {
        if (stepIndex >= steps.size()) {
            return true;
        }
        Step step = steps.get(stepIndex);
        Flow current = body;
        if (current != null) {
            Result result = current.tick();
            stepTicks++;
            if (!result.done() && stepTicks >= step.maxTicks()) {
                result = Result.fail("Zeitüberschreitung nach " + step.maxTicks() + " Ticks");
            }
            if (result.done()) {
                String line = step.name() + " (" + stepTicks + " Ticks)" + (result.message().isEmpty() ? "" : ": " + result.message());
                if (result.failed()) {
                    FAILURES.add(step.name() + ": " + result.message());
                    REPORT.add("FAIL " + line);
                    Washdown.LOG.error("{} FAIL {}", TAG, line);
                } else {
                    passed++;
                    REPORT.add("PASS " + line);
                    Washdown.LOG.info("{} PASS {}", TAG, line);
                }
                body = null;
                cleanup = step.cleanup().get();
                stepTicks = 0;
            }
            return false;
        }
        Flow tidy = cleanup;
        Result result = tidy == null ? Result.pass() : tidy.tick();
        stepTicks++;
        if (result.done() || stepTicks >= CLEANUP_TICKS) {
            if (!result.done() || result.failed()) {
                String why = result.done() ? result.message() : "Zeitüberschreitung";
                FAILURES.add(step.name() + ": Aufräumen fehlgeschlagen: " + why);
                REPORT.add("FAIL " + step.name() + ": Aufräumen: " + why);
            }
            startStep(stepIndex + 1);
        }
        return stepIndex >= steps.size();
    }

    private static void leaveWorld(Minecraft mc) {
        setPhase(Phase.WAIT_LEFT);
        if (mc.level != null) {
            Washdown.LOG.info("{} verlasse die Welt", TAG);
            mc.schedule(() -> mc.disconnectFromWorld(Component.literal("Washdown-Test beendet")));
        }
    }

    private static void finish(Minecraft mc) {
        finished = true;
        long seconds = (System.currentTimeMillis() - startMillis) / 1000L;
        String result;
        if (FAILURES.isEmpty() && passed > 0) {
            result = "PASS " + (smoke ? "Rauchtest" : passed + " Schritte") + " (" + Services.PLATFORM.name() + ", " + seconds + " s)";
            Washdown.LOG.info("{} {}", TAG, result);
        } else {
            if (FAILURES.isEmpty()) {
                FAILURES.add("keine Schritte ausgeführt");
            }
            result = "FAIL " + String.join(" | ", FAILURES);
            Washdown.LOG.error("{} {} ({})", TAG, result, Services.PLATFORM.name());
        }
        List<String> lines = new ArrayList<>();
        lines.add("Washdown-" + (smoke ? "Rauchtest" : "Selbsttest") + " (" + Services.PLATFORM.name() + ")");
        lines.addAll(REPORT);
        lines.add(result);
        Dev.report(lines);
        Dev.result(result);
        setPhase(Phase.DONE);
        Washdown.LOG.info("{} beende das Spiel", TAG);
        mc.stop();
    }

    private static void setPhase(Phase next) {
        phase = next;
        phaseTicks = 0;
    }

    static String screenName(Minecraft mc) {
        Screen screen = mc.gui.screen();
        return screen == null ? "keiner" : screen.getClass().getName();
    }
}
