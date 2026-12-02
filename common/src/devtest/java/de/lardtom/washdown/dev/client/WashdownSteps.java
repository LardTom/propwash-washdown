package de.lardtom.washdown.dev.client;

import com.mojang.blaze3d.platform.InputConstants;
import de.lardtom.washdown.client.CameraView;
import de.lardtom.washdown.client.DroneCamera;
import de.lardtom.washdown.client.DroneControl;
import de.lardtom.washdown.client.WashdownKeys;
import de.lardtom.washdown.client.config.ClientConfig;
import de.lardtom.washdown.client.config.ClientSettings;
import de.lardtom.washdown.client.config.HighlightColor;
import de.lardtom.washdown.client.hud.DroneHud;
import de.lardtom.washdown.client.hud.HudLayout;
import de.lardtom.washdown.client.osd.WashdownConfigTab;
import de.lardtom.washdown.client.osd.OsdGrid;
import de.lardtom.washdown.client.osd.OsdPart;
import de.lardtom.washdown.client.osd.OsdSlot;
import de.lardtom.washdown.dirt.client.DecalMesh;
import de.lardtom.washdown.dirt.client.DirtHighlight;
import de.lardtom.washdown.dev.DevRemote;
import de.lardtom.propwash.ui.client.ConfiguratorScreen;
import de.lardtom.propwash.ui.client.UiClient;
import de.lardtom.propwash.ui.client.config.ConfigTab;
import de.lardtom.propwash.ui.client.config.ConfigTabs;
import de.lardtom.propwash.ui.client.widget.ValueSlider;
import de.lardtom.propwash.server.client.WorldRulesTab;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.dirt.CannonSettings;
import de.lardtom.washdown.dirt.CleaningSpeed;
import de.lardtom.washdown.dirt.FaceReadout;
import de.lardtom.washdown.dirt.client.LookReadout;
import de.lardtom.washdown.rules.WashdownRules;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import de.lardtom.washdown.dirt.DirtCannonItem;
import de.lardtom.washdown.dirt.DirtClump;
import de.lardtom.washdown.dirt.DirtCommands;
import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtHooks;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.dirt.DirtMap;
import de.lardtom.washdown.dirt.DirtRegistry;
import de.lardtom.washdown.dirt.DirtStore;
import de.lardtom.washdown.dirt.client.ClientDirt;
import de.lardtom.washdown.dirt.client.DirtCannonScreen;
import de.lardtom.washdown.dirt.client.DirtRenderer;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.job.JobRegistry;
import de.lardtom.washdown.job.net.JobDataS2C;
import de.lardtom.washdown.job.client.JobAreaRenderer;
import de.lardtom.washdown.job.JobArea;
import de.lardtom.washdown.job.JobServer;
import de.lardtom.washdown.job.JobStore;
import de.lardtom.washdown.job.client.JobClient;
import de.lardtom.washdown.job.client.JobHud;
import de.lardtom.washdown.job.client.JobScreen;
import de.lardtom.washdown.job.net.JobHudS2C;
import de.lardtom.propwash.ui.client.widget.FlatButton;
import de.lardtom.propwash.ui.client.widget.TextField;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import de.lardtom.washdown.sim.water.SprayStage;
import de.lardtom.washdown.water.DroneWater;
import de.lardtom.washdown.water.PumpBlock;
import de.lardtom.washdown.water.PumpBlockEntity;
import de.lardtom.washdown.water.WaterRegistry;
import de.lardtom.washdown.water.WaterServer;
import de.lardtom.washdown.water.client.DroneMenuScreen;
import de.lardtom.washdown.water.client.JetClient;
import de.lardtom.washdown.water.client.PumpScreen;
import de.lardtom.washdown.water.client.WaterKeys;
import de.lardtom.washdown.water.net.DroneMenuC2S;
import de.lardtom.washdown.registry.WashdownItems;
import de.lardtom.washdown.remote.RemoteItems;
import de.lardtom.washdown.remote.RemoteServer;
import de.lardtom.washdown.sim.Controls;
import de.lardtom.washdown.sim.FlightMode;
import net.minecraft.client.Camera;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import de.lardtom.washdown.platform.ClientServices;
import de.lardtom.washdown.sim.water.LanceAngle;
import de.lardtom.washdown.water.client.JetRenderType;
import de.lardtom.washdown.water.client.JetStream;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import java.io.InputStream;
import de.lardtom.propwash.input.addon.client.AddonSwitchClient;
import de.lardtom.washdown.water.WaterSwitches;
import de.lardtom.washdown.water.client.WaterClient;

public final class WashdownSteps {
    private static final int DRONE_DZ = 8;
    private static final int WALL_AHEAD = 4;
    private static final int WALL_HALF = 2;
    private static final String JOB = "Selbsttest Wand";
    private static final DirtKind[] ROWS = {DirtKind.DIRT, DirtKind.SOOT, DirtKind.MOSS, DirtKind.ALGAE, DirtKind.LIME, DirtKind.RUST};

    private static BlockPos base = BlockPos.ZERO;
    private static double groundTop;
    private static int droneId = -1;
    private static BlockPos pump = BlockPos.ZERO;
    private static BlockPos wallFrom = BlockPos.ZERO;
    private static BlockPos wallTo = BlockPos.ZERO;
    private static Direction wallFace = Direction.NORTH;
    private static int dirtBefore;
    private static int loopTicks;
    private static int hitsBefore;
    private static long quadsBefore;
    private static BlockPos lookPos = BlockPos.ZERO;
    private static Direction lookDir = Direction.NORTH;
    private static int halfFoam = -1;
    private static long lookAge;
    private static BlockPos hiddenFrom = BlockPos.ZERO;
    private static BlockPos hiddenTo = BlockPos.ZERO;
    private static int frontRests;
    private static long triggersBefore;
    private static int editorCol;
    private static int editorRow;
    private static BlockPos floorCenter = BlockPos.ZERO;
    private static int floorFaces;
    private static long framesMark;
    private static long nanosMark;
    private static double fpsPlain;
    private static double fpsHighlight;
    private static int savedFramerate = 120;
    private static InactivityFpsLimit savedInactivity = InactivityFpsLimit.AFK;
    private static boolean savedVsync;

    private WashdownSteps() {
    }

    public static List<Step> smoke() {
        return List.of(Step.of("WD-4 setzen und 20 Ticks laufen lassen", 400, () -> new Flow()
                .server("Welt vorbereiten", WashdownSteps::prepareWorld)
                .server("WD-4 setzen", server -> droneId = place(server))
                .await("WD-4 beim Client", 100, () -> clientDrone() != null)
                .sleep(30)
                .serverCheck("WD-4 am Server", server -> {
                    WashDrone drone = serverDrone(server);
                    return drone == null ? "WD-4 fehlt am Server" : drone.tickCount < 20 ? "WD-4 tickt nicht" : null;
                })));
    }

    public static List<Step> selftest() {
        List<Step> steps = new ArrayList<>();
        steps.add(Step.of("0 Vorbereitung", 400, WashdownSteps::prepare));
        steps.add(new Step("1 Setzen, Funke binden und starten", 400, WashdownSteps::link, Flow::new));
        steps.add(new Step("2 Steigen und Schweben (NORMAL)", 20 * 60, WashdownSteps::climb, WashdownSteps::release));
        steps.add(new Step("3 Brille: FPV und Sicht", 600, WashdownSteps::cameras, WashdownSteps::cameraCleanup));
        steps.add(new Step("4 Wand mit allen Schmutzarten", 600, WashdownSteps::wall, Flow::new));
        steps.add(new Step("5 Sinken vor die Wand", 20 * 40, WashdownSteps::approach, WashdownSteps::hold));
        steps.add(new Step("6 Auftrag: Fenster, Anlegen, Start", 20 * 30, WashdownSteps::jobStart, WashdownSteps::closeScreen));
        steps.add(new Step("7 Sprühen: NORMAL, HOCH, Schaum", 20 * 60, WashdownSteps::spray, WashdownSteps::sprayCleanup));
        steps.add(new Step("8 Auftrag: OSD COVER, Stopp, Bericht", 20 * 20, WashdownSteps::jobEnd, WashdownSteps::jobCleanup));
        steps.add(new Step("8b Anzeige beim Draufschauen: Moos, Schaum, Tempo 0", 20 * 60, WashdownSteps::lookPilot, WashdownSteps::speedReset));
        steps.add(new Step("8c Lanze im FPV bei allen Winkeln, Strahl von außen aus 10 und 40 m", 20 * 120, WashdownSteps::lanceView,
                WashdownSteps::lanceViewCleanup));
        steps.add(new Step("9 Lanze bewegen", 20 * 30, WashdownSteps::lance, WashdownSteps::lanceCleanup));
        steps.add(new Step("9b OSD: Wasserzeile verschoben, Hervorheben im FPV", 20 * 30, WashdownSteps::osdMoved, WashdownSteps::osdCleanup));
        steps.add(new Step("10 Landen und Entschärfen", 20 * 90, WashdownSteps::land, WashdownSteps::release));
        steps.add(new Step("11 Fenster: Pumpe, Dreckkanone, Drohnenmenü", 20 * 40, WashdownSteps::screens, WashdownSteps::closeScreen));
        steps.add(Step.of("12 Beenden und Aufheben", 400, WashdownSteps::pickUp));
        steps.add(new Step("13 Zu Fuß: Anzeige unter dem Fadenkreuz", 20 * 30, WashdownSteps::lookFoot, WashdownSteps::speedReset));
        steps.add(new Step("14 Welt-Regeln: Regler Reinigungstempo", 20 * 40, WashdownSteps::speedSlider, WashdownSteps::sliderCleanup));
        steps.add(new Step("15 Dreck hervorheben: vier Farben, vorn deckend, dahinter schraffiert", 20 * 60, WashdownSteps::highlight,
                WashdownSteps::highlightCleanup));
        steps.add(new Step("16 K-Menü-Tab Washdown: Pfeiltasten, echte Maus, an/aus, Farbe, Speichern, Verwerfen, Standardwerte", 20 * 90,
                WashdownSteps::editor, WashdownSteps::editorCleanup));
        steps.add(Step.of("17 Texturen: Wand 16 Blöcke, alle Arten voll und abgestuft", 20 * 30, WashdownSteps::textureWall));
        steps.add(new Step("18 Auftragsbereich: Rahmen in der Welt, Warnung bei 1 Block Höhe", 20 * 30, WashdownSteps::jobFrame, WashdownSteps::jobFrameCleanup));
        return steps;
    }

    public static List<Step> showcase() {
        return List.of(
                new Step("L0 Bühne: Wand 15 x 7 voll Schmutz", 400, WashdownSteps::stage, Flow::new),
                new Step("L1 Clip: Sprühen von außen", 20 * 40, WashdownSteps::clipSpray, WashdownSteps::clipCleanup),
                new Step("L2 Clip: FPV mit OSD", 20 * 40, WashdownSteps::clipFpv, WashdownSteps::clipCleanup),
                new Step("L3 Clip: Schaum, Einwirken, Spülen", 20 * 60, WashdownSteps::clipFoam, WashdownSteps::clipCleanup),
                new Step("L4 Clip: Hervorheben", 20 * 40, WashdownSteps::clipHighlight, WashdownSteps::clipCleanup),
                Step.of("L9 Sprache und Sichtfeld zurück", 200, WashdownSteps::clipRestore));
    }

    public static List<Step> only(List<Step> steps, String filter) {
        if (filter == null || filter.isBlank()) {
            return steps;
        }
        List<String> wanted = List.of(filter.split(","));
        List<Step> out = new ArrayList<>();
        List<Step> all = new ArrayList<>(steps);
        all.addAll(showcase());
        for (Step step : all) {
            String head = step.name().split(" ", 2)[0];
            if (wanted.stream().anyMatch(w -> w.trim().equals(head))) {
                out.add(step);
            }
        }
        return out;
    }

    private static Flow prepare() {
        return new Flow()
                .server("Welt vorbereiten", WashdownSteps::prepareWorld)
                .run("Client-Konfiguration auf Standard", () -> ClientSettings.set(ClientConfig.defaults()))
                .sleep(10)
                .then("Fenster für Bildschirmfotos", Shots::window);
    }

    private static Flow link() {
        return new Flow()
                .server("WD-4 setzen", server -> droneId = place(server))
                .await("WD-4 beim Client", 100, () -> clientDrone() != null)
                .server("Funke binden und starten", server -> {
                    WashDrone drone = serverDrone(server);
                    if (drone == null) {
                        throw new IllegalStateException("WD-4 fehlt");
                    }
                    ServerPlayer player = player(server);
                    player.setItemInHand(InteractionHand.MAIN_HAND, DevRemote.remote());
                    drone.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
                    if (!RemoteItems.boundTo(player.getMainHandItem(), drone.getUUID())) {
                        throw new IllegalStateException("Funke nicht gebunden");
                    }
                    InteractionResult result = RemoteServer.onUse(player, player.level(), InteractionHand.MAIN_HAND);
                    if (!result.consumesAction() || drone.pilotId() != player.getId()) {
                        throw new IllegalStateException("Start abgelehnt: " + result);
                    }
                    ServerLevel level = player.level();
                    if (!(level.getBlockEntity(pump) instanceof PumpBlockEntity be)) {
                        throw new IllegalStateException("Pumpe fehlt");
                    }
                    if (!WaterServer.connect(player, level, pump, be, drone.getId()) || !drone.water().connected()) {
                        throw new IllegalStateException("Schlauch nicht angeschlossen");
                    }
                })
                .await("Client steuert", 100, () -> DroneControl.linked() != null && DroneControl.linked().isLocalInstanceAuthoritative())
                .serverCheck("Server gibt ab", server -> {
                    WashDrone drone = serverDrone(server);
                    return drone != null && drone.pilotId() == player(server).getId() && !drone.isLocalInstanceAuthoritative() ? null
                            : "Server hält die Drohne noch selbst";
                });
    }

    private static Flow climb() {
        return new Flow()
                .then("scharf schalten", ticks -> {
                    WashDrone drone = DroneControl.linked();
                    if (drone == null) {
                        return Result.fail("nicht verbunden");
                    }
                    drone.sim().setMode(FlightMode.POSITION);
                    if (!drone.sim().arm(true)) {
                        return Result.fail("arm abgelehnt");
                    }
                    DroneControl.setOverride(new Controls(0.0, 0.0, 0.0, 1.0));
                    loopTicks = 0;
                    return Result.pass();
                })
                .then("Steigen 3 s", ticks -> {
                    countLoop();
                    return ticks < 60 ? Result.pending() : Result.pass();
                })
                .check("kein HOSE LOOP beim Start", () -> loopTicks == 0 ? null : "HOSE LOOP UNDER PROPS beim Start, " + loopTicks + " Ticks")
                .run("Halten", () -> DroneControl.setOverride(Controls.HOLD))
                .await("Schwebeflug", 400, () -> {
                    WashDrone drone = DroneControl.linked();
                    return drone != null && Math.abs(drone.sim().velocity().y) < 0.15 && drone.sim().velocity().length() < 0.3;
                })
                .sleep(40)
                .then("Höhe und Gas", ticks -> {
                    WashDrone drone = DroneControl.linked();
                    if (drone == null) {
                        return Result.fail("nicht verbunden");
                    }
                    double agl = drone.getY() - groundTop;
                    double share = drone.sim().thrust() / drone.sim().spec().totalMaxThrust();
                    if (agl < 8.0) {
                        return Result.fail(String.format(Locale.ROOT, "nur %.1f m gestiegen", agl));
                    }
                    return Result.pass(String.format(Locale.ROOT, "Schwebe in %.1f m, Gas %.2f, Schub/Höchstschub %.2f, Leistung %.1f kW", agl,
                            drone.sim().throttleOutput(), share, drone.sim().power() / 1000.0));
                })
                .serverCheck("Server sieht Pilotenstand", server -> {
                    WashDrone drone = serverDrone(server);
                    WashDrone local = DroneControl.linked();
                    if (drone == null || local == null) {
                        return "Drohne fehlt";
                    }
                    double d = drone.position().distanceTo(local.position());
                    return d < 0.6 && drone.armed() ? null : String.format(Locale.ROOT, "Server %.2f m daneben, scharf %s", d, drone.armed());
                })
                .then("Foto Augen", ticks -> Shots.shot(ticks, "washdown_augen"));
    }

    private static Flow cameras() {
        return new Flow()
                .then("ohne Brille auf Sicht", ticks -> DroneControl.view() == CameraView.EYES ? Result.pass() : Result.fail("Ansicht " + DroneControl.view()))
                .server("Brille aufsetzen", server -> player(server).setItemSlot(EquipmentSlot.HEAD, DevRemote.goggles()))
                .await("FPV mit Brille", 100, () -> DroneControl.view() == CameraView.FPV)
                .sleep(5)
                .then("FPV-Kamera vorn am Rumpf", ticks -> {
                    WashDrone drone = DroneControl.linked();
                    Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
                    if (drone == null) {
                        return Result.fail("nicht verbunden");
                    }
                    double d = camera.position().distanceTo(DroneCamera.fpv(drone, 1.0F).position());
                    return camera.isDetached() && d < 0.5 ? Result.pass(String.format(Locale.ROOT, "Abstand zur Kamera %.2f m", d))
                            : Result.fail(String.format(Locale.ROOT, "Kamera %.2f m von der FPV-Kamera, abgesetzt %s", d, camera.isDetached()));
                })
                .then("Foto FPV", ticks -> Shots.shot(ticks, "washdown_fpv"))
                .server("Brille ab", server -> player(server).setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY))
                .await("zurück auf Sicht", 100, () -> DroneControl.view() == CameraView.EYES)
                .sleep(5)
                .then("eigene Augen", ticks -> {
                    LocalPlayer player = Minecraft.getInstance().player;
                    Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
                    if (player == null) {
                        return Result.fail("kein Spieler");
                    }
                    double d = camera.position().distanceTo(player.getEyePosition());
                    return d < 0.3 ? Result.pass() : Result.fail(String.format(Locale.ROOT, "Kamera %.2f m vom Auge", d));
                });
    }

    private static Flow cameraCleanup() {
        return new Flow().server("Brille ab", server -> player(server).setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY))
                .run("Augen", () -> DroneControl.setView(CameraView.EYES));
    }

    private static Flow land() {
        return new Flow()
                .run("sinken", () -> {
                    loopTicks = 0;
                    DroneControl.setOverride(new Controls(0.0, 0.0, 0.0, 0.0));
                })
                .await("gelandet und entschärft", 20 * 60, () -> {
                    countLoop();
                    WashDrone drone = DroneControl.linked();
                    return drone != null && !drone.sim().armed() && drone.onGround();
                })
                .then("HOSE LOOP bei der Landung", ticks -> Result.pass(loopTicks + " Ticks"))
                .serverCheck("Server sieht Landung", server -> {
                    WashDrone drone = serverDrone(server);
                    return drone != null && !drone.armed() && Math.abs(drone.getY() - groundTop) < 0.3 ? null
                            : "Server: scharf " + (drone != null && drone.armed()) + ", Höhe " + (drone == null ? "?" : drone.getY() - groundTop);
                });
    }

    private static void countLoop() {
        WashDrone drone = DroneControl.linked();
        if (drone != null && drone.getY() - groundTop < DroneWater.LOOP_GROUND && drone.water().loop()) {
            loopTicks++;
        }
    }

    private static Flow release() {
        return new Flow().run("Steuerung freigeben", () -> DroneControl.setOverride(null)).run("Augen", () -> DroneControl.setView(CameraView.EYES));
    }

    private static Flow wall() {
        return new Flow()
                .serverCheck("Wand bauen und verschmutzen", server -> {
                    WashDrone drone = serverDrone(server);
                    if (drone == null) {
                        return "Drohne fehlt";
                    }
                    ServerLevel level = player(server).level();
                    Vec3 nose = drone.bodyPoint(0.0, 0.0, -1.0, drone.orientation()).subtract(drone.bodyPoint(0.0, 0.0, 0.0, drone.orientation()));
                    Direction ahead = Direction.getApproximateNearest(nose.x, 0.0, nose.z);
                    if (ahead.getAxis() == Direction.Axis.Y) {
                        return "Blickrichtung senkrecht";
                    }
                    BlockPos start = base.offset(0, 0, DRONE_DZ);
                    BlockPos center = start.relative(ahead, WALL_AHEAD).above();
                    Direction side = ahead.getClockWise();
                    wallFrom = center.relative(side, -WALL_HALF);
                    wallTo = center.relative(side, WALL_HALF).above(ROWS.length - 1);
                    wallFace = ahead.getOpposite();
                    for (BlockPos p : BlockPos.betweenClosed(wallFrom, wallTo)) {
                        level.setBlock(p, Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    }
                    int faces = 0;
                    for (int row = 0; row < ROWS.length; row++) {
                        faces += DirtCommands.fill(level, wallFrom.above(row), new BlockPos(wallTo.getX(), wallFrom.getY() + row, wallTo.getZ()), ROWS[row],
                                DirtFace.MAX_AMOUNT);
                    }
                    dirtBefore = wallAmount(DirtStore.get(level).map());
                    return faces >= ROWS.length * (2 * WALL_HALF + 1) && dirtBefore > 0 ? null : "zu wenig Schmutz: " + faces + " Flächen, Menge " + dirtBefore;
                })
                .await("Schmutz beim Client", 200, () -> clientWallFaces() >= ROWS.length * (2 * WALL_HALF + 1))
                .run("Decals zählen", () -> quadsBefore = DirtRenderer.emittedQuads())
                .sleep(10)
                .then("Decals gezeichnet", ticks -> {
                    long quads = DirtRenderer.emittedQuads() - quadsBefore;
                    Set<DirtKind> kinds = new HashSet<>();
                    for (BlockPos p : BlockPos.betweenClosed(wallFrom, wallTo)) {
                        DirtFace face = ClientDirt.face(p, wallFace);
                        if (face != null && face.dominant() != null) {
                            kinds.add(face.dominant());
                        }
                    }
                    if (kinds.size() != ROWS.length) {
                        return Result.fail("Arten beim Client: " + kinds);
                    }
                    return quads > 0 ? Result.pass(String.format(Locale.ROOT, "%d Flächen beim Client, %d Quads in 10 Ticks, Menge %d", clientWallFaces(), quads,
                            dirtBefore)) : Result.fail("keine Decal-Quads gezeichnet");
                });
    }

    private static Flow approach() {
        return new Flow()
                .run("sinken", () -> DroneControl.setOverride(new Controls(0.0, 0.0, 0.0, 0.2)))
                .await("auf 3 m", 20 * 25, () -> {
                    WashDrone drone = DroneControl.linked();
                    return drone != null && drone.getY() - groundTop < 3.2;
                })
                .run("halten", () -> DroneControl.setOverride(Controls.HOLD))
                .await("ruhig", 20 * 10, () -> {
                    WashDrone drone = DroneControl.linked();
                    return drone != null && drone.sim().velocity().length() < 0.25;
                })
                .then("Abstand zur Wand", ticks -> {
                    WashDrone drone = DroneControl.linked();
                    if (drone == null) {
                        return Result.fail("nicht verbunden");
                    }
                    Vector3d n = drone.water().nozzleWorld(new Vector3d());
                    double wall = wallFace.getAxis().choose(wallFrom.getX(), wallFrom.getY(), wallFrom.getZ()) + (wallFace.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0 : 0.0);
                    double d = Math.abs(wallFace.getAxis().choose(n.x, n.y, n.z) - wall);
                    return d > 1.0 && d < 5.0 ? Result.pass(String.format(Locale.ROOT, "Düse %.2f m vor der Wand, %.1f m über Grund", d, drone.getY() - groundTop))
                            : Result.fail(String.format(Locale.ROOT, "Düse %.2f m vor der Wand", d));
                })
                .server("Seitenansicht", server -> {
                    ServerPlayer player = player(server);
                    BlockPos start = base.offset(0, 0, DRONE_DZ);
                    Direction ahead = wallFace.getOpposite();
                    Vec3 eye = Vec3.atBottomCenterOf(start.relative(ahead.getCounterClockWise(), 6).relative(ahead, 1)).add(0.0, 1.0, 0.0);
                    Vec3 look = Vec3.atBottomCenterOf(start.relative(ahead, 2)).add(0.0, groundTop - start.getY() + 2.5, 0.0);
                    Vec3 d = look.subtract(eye.add(0.0, player.getEyeHeight(), 0.0));
                    float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
                    float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
                    player.teleportTo(player.level(), eye.x, groundTop, eye.z, Set.<Relative>of(), yaw, pitch, true);
                });
    }

    private static Flow jobStart() {
        return new Flow()
                .server("Auftragsstab in die zweite Hand und Ecken setzen", server -> {
                    ServerPlayer player = player(server);
                    player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(JobRegistry.marker()));
                    JobServer.markCorner(player, player.getOffhandItem(), wallFrom);
                    JobServer.markCorner(player, player.getOffhandItem(), wallTo);
                })
                .await("Fenster: neuer Auftrag", 80, () -> Minecraft.getInstance().gui.screen() instanceof JobScreen screen && screen.creating())
                .then("Vorschau", ticks -> {
                    JobScreen screen = (JobScreen) Minecraft.getInstance().gui.screen();
                    return screen.data().preview().faces() > 0 && screen.data().manage() ? Result.pass("Vorschau " + screen.data().preview())
                            : Result.fail("Vorschau " + screen.data().preview() + ", Rechte " + screen.data().manage());
                })
                .then("Rahmen um die Wand, keine Warnung", ticks -> {
                    JobScreen screen = (JobScreen) Minecraft.getInstance().gui.screen();
                    JobArea area = JobAreaRenderer.shown();
                    JobArea want = JobArea.of(wallFrom, wallTo);
                    return want.equals(area) && !JobScreen.flatWarning(screen.data().preview()) ? Result.pass("Rahmen " + area)
                            : Result.fail("Rahmen " + area + " statt " + want + ", Warnung " + JobScreen.flatWarning(screen.data().preview()));
                })
                .run("Name eintippen", () -> {
                    TextField field = widget(TextField.class, null);
                    if (field != null) {
                        field.setValue(JOB);
                    }
                })
                .then("Foto neuer Auftrag", ticks -> Shots.shot(ticks, "washdown_fenster_auftrag_neu"))
                .then("Anlegen drücken", ticks -> press("washdown.job.screen.create"))
                .await("Übersicht mit dem Auftrag", 80, () -> Minecraft.getInstance().gui.screen() instanceof JobScreen screen && !screen.creating()
                        && JOB.equals(screen.selected()))
                .serverCheck("Auftrag am Server", server -> JobStore.get(server).find(JOB) != null ? null : "Auftrag fehlt")
                .then("Foto Übersicht bereit", ticks -> Shots.shot(ticks, "washdown_fenster_auftrag_bereit"))
                .then("nach dem Anlegen kein Rahmen mehr", ticks -> JobAreaRenderer.shown() == null ? Result.pass() : Result.fail("Rahmen " + JobAreaRenderer.shown()))
                .then("Start drücken", ticks -> press("washdown.job.screen.start"))
                .await("Countdown im OSD", 80, () -> JobClient.hud().phase() == JobHudS2C.COUNTDOWN)
                .then("Foto Übersicht", ticks -> Shots.shot(ticks, "washdown_fenster_auftrag"))
                .run("Fenster zu", WashdownSteps::close)
                .then("Countdown ASCII", ticks -> ascii(JobHud.osd(JobClient.hud(), JobClient.age())))
                .await("Lauf im OSD", 100, () -> JobClient.hud().phase() == JobHudS2C.RUNNING)
                .serverCheck("Lauf am Server", server -> "RUNNING".equals(JobServer.phase(JOB)) ? null : "Phase " + JobServer.phase(JOB));
    }

    private static Flow jobEnd() {
        return new Flow()
                .await("COVER im OSD", 60, () -> JobClient.hud().phase() == JobHudS2C.RUNNING && JobClient.hud().cover() > 0)
                .then("OSD-Zeile", ticks -> {
                    String osd = JobHud.osd(JobClient.hud(), JobClient.age());
                    Result ascii = ascii(osd);
                    return ascii.failed() ? ascii : osd.startsWith("COVER ") ? Result.pass("OSD „" + osd + "“") : Result.fail("OSD „" + osd + "“");
                })
                .serverCheck("Stopp", server -> {
                    JobServer.Outcome outcome = JobServer.stop(server, player(server), JOB);
                    return outcome.ok() ? null : outcome.message().getString();
                })
                .await("Ergebnis im OSD", 60, () -> JobClient.hud().phase() == JobHudS2C.ENDED)
                .then("Ergebnis ASCII", ticks -> ascii(JobHud.osd(JobClient.hud(), JobClient.age())))
                .serverCheck("Bericht", server -> {
                    JobServer.Report report = JobServer.lastReport();
                    Path file = JobServer.reportFile(server, player(server).getUUID());
                    if (report == null || report.end() != JobServer.End.STOPPED || file == null || !Files.isRegularFile(file)) {
                        return "kein Bericht: " + report + ", " + file;
                    }
                    try {
                        List<String> lines = Files.readAllLines(file);
                        return lines.size() >= 2 && lines.getLast().contains("," + JOB + ",stopped,") ? null : "CSV " + lines;
                    } catch (IOException e) {
                        return e.toString();
                    }
                })
                .then("Ergebnis", ticks -> {
                    JobServer.Report report = JobServer.lastReport();
                    return Result.pass(report == null ? "" : String.format(Locale.ROOT, "Abdeckung %.1f %%, Wasser %.1f l, Abstand %.2f ± %.2f m (%d Proben), Drift %.2f m, Punkte %d",
                            report.summary().coverage() * 100.0, report.summary().water(), report.summary().distMean(), report.summary().distStd(),
                            report.summary().distSamples(), report.summary().driftMax(), report.score()));
                });
    }

    private static Flow jobCleanup() {
        return new Flow()
                .run("Fenster zu", WashdownSteps::close)
                .server("Auftrag stoppen", server -> {
                    if (JobServer.running(JOB)) {
                        JobServer.stop(server, null, JOB);
                    }
                });
    }

    private static Result ascii(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) > 126 || text.charAt(i) < 32) {
                return Result.fail("OSD nicht ASCII: " + text);
            }
        }
        return text.isEmpty() ? Result.fail("OSD leer") : Result.pass();
    }

    private static <T extends GuiEventListener> @Nullable T widget(Class<T> type, @Nullable String key) {
        Screen screen = Minecraft.getInstance().gui.screen();
        if (screen == null) {
            return null;
        }
        String text = key == null ? null : Component.translatable(key).getString();
        for (GuiEventListener child : screen.children()) {
            if (type.isInstance(child) && (text == null || child instanceof FlatButton button && text.equals(button.getMessage().getString()))) {
                return type.cast(child);
            }
        }
        return null;
    }

    private static Result press(String key) {
        FlatButton button = widget(FlatButton.class, key);
        if (button == null) {
            return Result.fail("Knopf " + key + " fehlt");
        }
        if (!button.active) {
            return Result.fail("Knopf " + key + " gesperrt");
        }
        button.press();
        return Result.pass();
    }

    private static Flow spray() {
        return new Flow()
                .run("Zähler", () -> hitsBefore = JetClient.sentHits())
                .run("Sprühen an", () -> click(WaterKeys.SPRAY))
                .await("NORMAL sprüht", 60, () -> sprays(SprayStage.NORMAL, false))
                .sleep(30)
                .then("Treffer NORMAL", ticks -> JetClient.sentHits() > hitsBefore ? Result.pass("NORMAL: " + (JetClient.sentHits() - hitsBefore) + " Treffer")
                        : Result.fail("keine Treffer gesendet"))
                .then("Foto Strahl", ticks -> Shots.shot(ticks, "washdown_strahl"))
                .run("HOCH", () -> click(WaterKeys.SPRAY_HIGH))
                .await("HOCH sprüht", 60, () -> sprays(SprayStage.HIGH, false))
                .sleep(30)
                .run("Schaum an", () -> click(WaterKeys.FOAM))
                .await("Schaum mit HOCH", 60, () -> sprays(SprayStage.HIGH, true))
                .sleep(20)
                .run("HOCH aus", () -> click(WaterKeys.SPRAY_HIGH))
                .await("Schaum mit NORMAL", 60, () -> sprays(SprayStage.NORMAL, true))
                .sleep(30)
                .then("Foto Schaum", ticks -> Shots.shot(ticks, "washdown_schaum"))
                .run("Schaum aus", () -> click(WaterKeys.FOAM))
                .await("Spülen", 60, () -> sprays(SprayStage.NORMAL, false))
                .await("Schaum halb abgespült", 100, () -> {
                    halfFoam = targetFoam();
                    return halfFoam >= 4 && halfFoam <= 10;
                })
                .run("Sprühen aus für das Foto", () -> click(WaterKeys.SPRAY))
                .await("Ventil zu für das Foto", 60, () -> {
                    WashDrone drone = DroneControl.linked();
                    return drone != null && drone.water().stage() == SprayStage.OFF && !drone.water().valve().spraying();
                })
                .then("Foto Schaum halb abgespült", ticks -> Shots.shot(ticks, "washdown_schaum_halb"))
                .then("Schaum blendet aus", ticks -> {
                    int now = targetFoam();
                    return now > 0 && now < DirtFace.MAX_FOAM ? Result.pass("Schaum der Zielfläche " + halfFoam + " beim Abschalten, " + now + "/"
                            + DirtFace.MAX_FOAM + " beim Foto") : Result.fail("Schaum der Zielfläche " + now);
                })
                .run("Weiter spülen", () -> click(WaterKeys.SPRAY))
                .await("Spülen wieder", 60, () -> sprays(SprayStage.NORMAL, false))
                .sleep(40)
                .run("Sprühen aus", () -> click(WaterKeys.SPRAY))
                .await("Ventil zu", 60, () -> {
                    WashDrone drone = DroneControl.linked();
                    return drone != null && drone.water().stage() == SprayStage.OFF && !drone.water().valve().spraying();
                })
                .serverCheck("Wand am Server gereinigt", server -> {
                    int now = wallAmount(DirtStore.get(player(server).level()).map());
                    return now < dirtBefore ? null : "Schmutz unverändert: " + now + " von " + dirtBefore;
                })
                .then("Ergebnis", ticks -> Result.pass("Treffer gesamt " + (JetClient.sentHits() - hitsBefore)));
    }

    private static Flow hold() {
        return new Flow().run("halten", () -> DroneControl.setOverride(Controls.HOLD));
    }

    private static Flow sprayCleanup() {
        return new Flow().run("Tasten los", WashdownSteps::switchesOff);
    }

    private static Flow lance() {
        return new Flow()
                .run("Lanze hoch", () -> WaterKeys.LANCE_UP.setDown(true))
                .await("Lanze über +10°", 80, () -> {
                    WashDrone drone = DroneControl.linked();
                    return drone != null && drone.water().lance() > 10.0F;
                })
                .run("loslassen", () -> WaterKeys.LANCE_UP.setDown(false))
                .run("Lanze runter", () -> WaterKeys.LANCE_DOWN.setDown(true))
                .await("Lanze unter −20°", 120, () -> {
                    WashDrone drone = DroneControl.linked();
                    return drone != null && drone.water().lance() < -20.0F;
                })
                .sleep(10)
                .serverCheck("Server sieht die Lanze", server -> {
                    WashDrone drone = serverDrone(server);
                    WashDrone local = DroneControl.linked();
                    if (drone == null || local == null) {
                        return "Drohne fehlt";
                    }
                    float d = Math.abs(drone.water().lance() - local.water().lance());
                    return d < 8.0F ? null : String.format(Locale.ROOT, "Server %.1f°, Client %.1f°", drone.water().lance(), local.water().lance());
                })
                .run("loslassen", () -> WaterKeys.LANCE_DOWN.setDown(false))
                .then("Ergebnis", ticks -> {
                    WashDrone drone = DroneControl.linked();
                    return Result.pass(String.format(Locale.ROOT, "Lanze %.1f°", drone == null ? Float.NaN : drone.water().lance()));
                });
    }

    private static Flow lanceCleanup() {
        return new Flow().run("Tasten los", WashdownSteps::switchesOff);
    }

    private static Flow screens() {
        return new Flow()
                .server("zur Drohne und Pumpe", server -> {
                    ServerPlayer player = player(server);
                    WashDrone drone = serverDrone(server);
                    if (drone == null) {
                        throw new IllegalStateException("Drohne fehlt");
                    }
                    Vec3 at = drone.position().add(Vec3.atCenterOf(pump).subtract(drone.position()).scale(0.5));
                    player.teleportTo(player.level(), at.x, groundTop, at.z, Set.<Relative>of(), player.getYRot(), 10.0F, true);
                    player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(DirtRegistry.cannon()));
                })
                .sleep(5)
                .run("Pumpenfenster", () -> PumpBlock.clientUse.accept(pump))
                .then("Pumpenfenster offen", ticks -> holds(ticks, PumpScreen.class))
                .then("Foto Pumpe", ticks -> Shots.shot(ticks, "washdown_fenster_pumpe"))
                .run("schließen", WashdownSteps::close)
                .await("Kanone in der zweiten Hand", 40, () -> {
                    LocalPlayer player = Minecraft.getInstance().player;
                    return player != null && player.getOffhandItem().is(DirtRegistry.cannon());
                })
                .run("Fenster der Dreckkanone", () -> DirtHooks.cannonScreen.accept(InteractionHand.OFF_HAND))
                .then("Kanonenfenster offen", ticks -> holds(ticks, DirtCannonScreen.class))
                .then("Foto Kanone", ticks -> Shots.shot(ticks, "washdown_fenster_kanone"))
                .run("schließen", WashdownSteps::close)
                .server("Dreckklumpen schießen", server -> {
                    ServerPlayer player = player(server);
                    DirtCannonItem.fire(player.level(), player, CannonSettings.read(player.getOffhandItem()));
                })
                .await("Klumpen beim Client", 40, () -> {
                    LocalPlayer player = Minecraft.getInstance().player;
                    return player != null && !player.level().getEntitiesOfClass(DirtClump.class, player.getBoundingBox().inflate(32.0)).isEmpty();
                })
                .sleep(10)
                .run("Drohnenmenü", () -> {
                    WashDrone drone = clientDrone();
                    if (drone != null) {
                        WashDrone.menuOpener.accept(drone);
                    }
                })
                .then("Drohnenmenü offen", ticks -> holds(ticks, DroneMenuScreen.class))
                .then("Foto Drohnenmenü", ticks -> Shots.shot(ticks, "washdown_fenster_menue"))
                .then("Knopf Einstellungen im Drohnenmenü", ticks -> press("washdown.water.menu.osd"))
                .then("K-Menü auf Tab Washdown", WashdownSteps::tabOpen)
                .run("K-Menü schließen", () -> {
                    ConfiguratorScreen screen = configurator();
                    if (screen != null) {
                        screen.discardAndClose();
                    }
                })
                .then("zurück im Drohnenmenü", ticks -> holds(ticks, DroneMenuScreen.class))
                .run("schließen", WashdownSteps::close);
    }

    private static Flow closeScreen() {
        return new Flow().run("schließen", WashdownSteps::close);
    }

    private static Result holds(int ticks, Class<? extends Screen> type) {
        Screen screen = Minecraft.getInstance().gui.screen();
        if (!type.isInstance(screen)) {
            return Result.fail("offen ist " + (screen == null ? "nichts" : screen.getClass().getSimpleName()));
        }
        return ticks < 15 ? Result.pending() : Result.pass();
    }

    private static void close() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != null) {
            mc.gui.screen().onClose();
        }
    }

    private static boolean sprays(SprayStage stage, boolean foam) {
        WashDrone drone = DroneControl.linked();
        return drone != null && drone.water().stage() == stage && drone.water().foam() == foam && drone.water().valve().spraying();
    }

    private static void click(KeyMapping key) {
        KeyMapping.click(InputConstants.getKey(key.saveString()));
    }

    private static void switchesOff() {
        WaterKeys.LANCE_UP.setDown(false);
        WaterKeys.LANCE_DOWN.setDown(false);
        WashDrone drone = DroneControl.linked();
        if (drone == null) {
            return;
        }
        if (drone.water().foam()) {
            click(WaterKeys.FOAM);
        }
        if (drone.water().stage() == SprayStage.HIGH) {
            click(WaterKeys.SPRAY_HIGH);
        }
        if (drone.water().stage() != SprayStage.OFF) {
            click(WaterKeys.SPRAY);
        }
    }

    private static int wallAmount(DirtMap map) {
        int sum = 0;
        for (BlockPos p : BlockPos.betweenClosed(wallFrom, wallTo)) {
            DirtFace face = map.get(p, wallFace);
            if (face != null) {
                for (int i = 0; i < DirtFace.CELLS; i++) {
                    sum += face.amount(i);
                }
            }
        }
        return sum;
    }

    private static int clientWallFaces() {
        int count = 0;
        for (BlockPos p : BlockPos.betweenClosed(wallFrom, wallTo)) {
            DirtFace face = ClientDirt.face(p, wallFace);
            if (face != null && face.dirty()) {
                count++;
            }
        }
        return count;
    }

    private static Flow pickUp() {
        return new Flow()
                .run("Beenden wie Rechtsklick", DroneControl::requestStop)
                .await("getrennt", 100, () -> DroneControl.linked() == null)
                .serverCheck("Einpacken über das Drohnenmenü", server -> {
                    ServerPlayer player = player(server);
                    WashDrone drone = serverDrone(server);
                    if (drone == null) {
                        return "Drohne fehlt";
                    }
                    if (player.distanceTo(drone) > 4.0) {
                        player.teleportTo(player.level(), drone.getX() + 2.0, groundTop, drone.getZ(), Set.<Relative>of(), player.getYRot(), 0.0F, true);
                    }
                    player.getInventory().clearContent();
                    WaterServer.onDroneMenu(player, new DroneMenuC2S(drone.getId(), DroneMenuC2S.PICK_UP, 0));
                    if (!drone.isRemoved()) {
                        return "Aufheben abgelehnt: am Boden " + drone.onGround() + ", scharf " + drone.armed();
                    }
                    ItemStack found = ItemStack.EMPTY;
                    for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
                        if (stack.is(WashdownItems.wd4())) {
                            found = stack;
                        }
                    }
                    if (found.isEmpty()) {
                        return "Item fehlt";
                    }
                    float battery = WashdownItems.readBattery(found);
                    return battery < 1.0F && battery > 0.5F ? null : "Akku im Item " + battery;
                });
    }

    private static void prepareWorld(MinecraftServer server) {
        command(server, "time set 6000");
        command(server, "weather clear");
        ServerPlayer player = player(server);
        ServerLevel level = player.level();
        BlockPos spawn = player.blockPosition();
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, spawn.getX(), spawn.getZ());
        base = new BlockPos(spawn.getX(), top - 1, spawn.getZ());
        groundTop = top;
        pump = base.offset(3, 1, DRONE_DZ - 2);
        level.setBlock(pump, WaterRegistry.pump().defaultBlockState().setValue(PumpBlock.FACING, Direction.WEST), 3);
        player.getInventory().clearContent();
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        for (WashDrone old : level.getEntitiesOfClass(WashDrone.class, new AABB(base).inflate(64.0))) {
            old.discard();
        }
        player.teleportTo(level, base.getX() + 0.5, groundTop, base.getZ() + 0.5 - 6.0, Set.<Relative>of(), 0.0F, -20.0F, true);
    }

    private static int place(MinecraftServer server) {
        ServerPlayer player = player(server);
        ServerLevel level = player.level();
        BlockPos ground = base.offset(0, 0, DRONE_DZ);
        ItemStack stack = new ItemStack(WashdownItems.wd4());
        ItemStack previous = player.getItemInHand(InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        InteractionResult result;
        try {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(ground).add(0.0, 0.5, 0.0), Direction.UP, ground, false);
            result = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, previous);
        }
        for (WashDrone drone : level.getEntitiesOfClass(WashDrone.class, new AABB(ground).inflate(4.0))) {
            return drone.getId();
        }
        throw new IllegalStateException("WD-4 nicht gesetzt: " + result);
    }

    private static void command(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static ServerPlayer player(MinecraftServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) {
            throw new IllegalStateException("kein Spieler am Server");
        }
        return players.getFirst();
    }

    private static @Nullable WashDrone serverDrone(MinecraftServer server) {
        return server.overworld().getEntity(droneId) instanceof WashDrone drone && !drone.isRemoved() ? drone : null;
    }

    private static @Nullable WashDrone clientDrone() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getEntity(droneId) instanceof WashDrone drone && !drone.isRemoved() ? drone : null;
    }

    private static int targetFoam() {
        BlockHitResult target = LookReadout.target();
        if (target == null) {
            return -1;
        }
        DirtFace face = ClientDirt.face(target.getBlockPos(), target.getDirection());
        return face == null ? 0 : face.foam();
    }

    private static boolean onWall(@Nullable BlockHitResult target) {
        return target != null && target.getDirection() == wallFace && AABB.encapsulatingFullBlocks(wallFrom, wallTo).contains(Vec3.atCenterOf(target.getBlockPos()));
    }

    private static void prepareFace(MinecraftServer server, int mossCells, int dirtCells, int foam, long foamAge, boolean loosen) {
        ServerLevel level = player(server).level();
        DirtStore store = DirtStore.get(level);
        DirtFace face = store.map().getOrCreate(lookPos, lookDir);
        face.clearCells();
        for (int i = 0; i < DirtFace.CELLS; i++) {
            if (i < mossCells) {
                face.set(i, DirtKind.MOSS, 10);
            } else if (i < mossCells + dirtCells) {
                face.set(i, DirtKind.DIRT, DirtFace.MAX_AMOUNT);
            }
        }
        long now = level.getGameTime();
        lookAge = Math.clamp(foamAge, 0L, Math.max(0L, now - 1L));
        if (loosen) {
            face.loosen(now - lookAge);
        } else {
            face.setFoam(foam, now - lookAge);
        }
        store.map().changed(lookPos, lookDir);
        store.setDirty();
    }

    private static Result lookText(String... parts) {
        List<LookReadout.Line> lines = LookReadout.lines();
        StringBuilder all = new StringBuilder();
        for (LookReadout.Line line : lines) {
            all.append(all.isEmpty() ? "" : " | ").append(line.text().getString());
        }
        String text = all.toString();
        for (String part : parts) {
            if (!text.contains(part)) {
                return Result.fail("Anzeige „" + text + "“ ohne „" + part + "“");
            }
        }
        return Result.pass("„" + text + "“");
    }

    private static Flow lookPilot() {
        return new Flow()
                .run("halten", () -> DroneControl.setOverride(Controls.HOLD))
                .await("Lanze zielt auf die Wand", 100, () -> LookReadout.pilot() && onWall(LookReadout.target()))
                .run("Zielfläche merken", () -> {
                    BlockHitResult target = LookReadout.target();
                    if (target != null) {
                        lookPos = target.getBlockPos().immutable();
                        lookDir = target.getDirection();
                    }
                })
                .server("Moos und Schmutz auf die Zielfläche", server -> prepareFace(server, 12, 4, 0, 0L, false))
                .await("Moos in der Anzeige", 100, () -> {
                    FaceReadout.Reading reading = LookReadout.reading();
                    return reading.foam() == FaceReadout.Foam.NONE && reading.dirt().size() == 2 && reading.dirt().getFirst().kind() == DirtKind.MOSS;
                })
                .then("Text Moos", ticks -> lookText("MOOS 50 % [#####-----] DRUCK", "SCHMUTZ 25 % [###-------] WASSER"))
                .then("Foto Anzeige Moos", ticks -> Shots.shot(ticks, "washdown_anzeige_moos"))
                .server("Tempo 0 (realistisch)", server -> command(server, "gamerule " + Washdown.id(WashdownRules.CLEANING_SPEED) + " 0"))
                .await("Tempo 0 beim Client", 100, () -> WashdownRules.cleaningSpeedLevel(Minecraft.getInstance().level) == CleaningSpeed.REALISTIC)
                .server("Schaum wirkt seit 2 min", server -> prepareFace(server, 12, 4, DirtFace.MAX_FOAM, 2L * 60L * 20L, false))
                .await("Einwirken in der Anzeige", 100, () -> LookReadout.reading().foam() == FaceReadout.Foam.DWELL)
                .then("Einwirkzeit realistisch", ticks -> LookReadout.reading().remainingTicks() > 12L * 60L * 20L
                        ? lookText("SCHAUM EINWIRKEN ", " %", "MOOS 50 %") : Result.fail("Restzeit " + FaceReadout.clock(LookReadout.reading().remainingTicks())))
                .then("Foto Anzeige Schaum", ticks -> Shots.shot(ticks, "washdown_anzeige_schaum"))
                .server("Gelöst seit 1 min", server -> prepareFace(server, 12, 4, 0, 60L * 20L, true))
                .await("Gelöst in der Anzeige", 100, () -> LookReadout.reading().foam() == FaceReadout.Foam.LOOSE)
                .then("Text Gelöst", ticks -> lookText("GELÖST 1"))
                .server("Tempo +5", server -> command(server, "gamerule " + Washdown.id(WashdownRules.CLEANING_SPEED) + " " + CleaningSpeed.MAX))
                .await("Tempo +5 beim Client", 100, () -> WashdownRules.cleaningSpeedLevel(Minecraft.getInstance().level) == CleaningSpeed.MAX)
                .server("Schaum eingewirkt, trocknet möglichst bald", server -> {
                    CleaningSpeed speed = CleaningSpeed.of(CleaningSpeed.MAX);
                    prepareFace(server, 12, 4, DirtFace.MAX_FOAM, (long) speed.dwellTicks() + speed.dryTicks() - speed.dryTicks() / 8L, false);
                })
                .await("Bereit in der Anzeige", 100, () -> LookReadout.reading().foam() == FaceReadout.Foam.READY)
                .then("Text Bereit", ticks -> {
                    CleaningSpeed speed = CleaningSpeed.of(CleaningSpeed.MAX);
                    boolean drying = lookAge >= (long) speed.dwellTicks() + speed.dryTicks() - speed.dryTicks() / FaceReadout.DRY_WARNING_SHARE;
                    return drying ? lookText("SCHAUM BEREIT - SPÜLEN", "TROCKNET IN ") : lookText("SCHAUM BEREIT - SPÜLEN");
                })
                .then("Foto Anzeige bereit", ticks -> Shots.shot(ticks, "washdown_anzeige_bereit"))
                .server("Fläche sauber, Tempo +4", server -> {
                    prepareFace(server, 0, 0, 0, 0L, false);
                    command(server, "gamerule " + Washdown.id(WashdownRules.CLEANING_SPEED) + " " + CleaningSpeed.REFERENCE);
                })
                .await("Sauber: keine Anzeige", 100, () -> LookReadout.lines().isEmpty()
                        && WashdownRules.cleaningSpeedLevel(Minecraft.getInstance().level) == CleaningSpeed.REFERENCE);
    }

    private static Flow speedReset() {
        return new Flow().server("Tempo +4", server -> command(server, "gamerule " + Washdown.id(WashdownRules.CLEANING_SPEED) + " " + CleaningSpeed.REFERENCE));
    }

    private static Flow lookFoot() {
        return new Flow()
                .server("Vor die Wand stellen", server -> {
                    ServerPlayer player = player(server);
                    Direction toWall = wallFace.getOpposite();
                    BlockPos column = new BlockPos((wallFrom.getX() + wallTo.getX()) / 2, wallFrom.getY(), (wallFrom.getZ() + wallTo.getZ()) / 2);
                    BlockPos stand = column.relative(wallFace, 4);
                    lookPos = column.above();
                    lookDir = wallFace;
                    player.teleportTo(player.level(), stand.getX() + 0.5, groundTop, stand.getZ() + 0.5, Set.<Relative>of(), toWall.toYRot(), 0.0F, true);
                    prepareFace(server, 12, 4, DirtFace.MAX_FOAM, CleaningSpeed.reference().dwellTicks() / 3L, false);
                })
                .await("Anzeige zu Fuß", 100, () -> !LookReadout.pilot() && LookReadout.reading().foam() == FaceReadout.Foam.DWELL
                        && LookReadout.target() != null && LookReadout.target().getBlockPos().equals(lookPos))
                .then("Text zu Fuß", ticks -> lookText("SCHAUM EINWIRKEN", "MOOS 50 %"))
                .then("Foto Anzeige zu Fuß", ticks -> Shots.shot(ticks, "washdown_anzeige_zu_fuss"))
                .server("Weiter als 8 Blöcke", server -> {
                    ServerPlayer player = player(server);
                    BlockPos stand = lookPos.below().relative(wallFace, 10);
                    player.teleportTo(player.level(), stand.getX() + 0.5, groundTop, stand.getZ() + 0.5, Set.<Relative>of(), wallFace.getOpposite().toYRot(),
                            0.0F, true);
                })
                .await("Aus 10 m keine Anzeige", 100, () -> LookReadout.target() == null && LookReadout.lines().isEmpty())
                .server("Schaumstufen 15, 8 und 3 nebeneinander", server -> {
                    ServerPlayer player = player(server);
                    BlockPos stand = lookPos.below().relative(wallFace, 3);
                    player.teleportTo(player.level(), stand.getX() + 0.5, groundTop, stand.getZ() + 0.5, Set.<Relative>of(), wallFace.getOpposite().toYRot(),
                            0.0F, true);
                    Direction side = wallFace.getClockWise();
                    BlockPos center = lookPos;
                    int[] levels = {DirtFace.MAX_FOAM, 8, 3};
                    for (int i = 0; i < levels.length; i++) {
                        lookPos = center.relative(side, i - 1);
                        prepareFace(server, 0, 0, levels[i], 0L, false);
                    }
                    lookPos = center;
                })
                .await("Schaumstufen beim Client", 100, () -> {
                    Direction side = wallFace.getClockWise();
                    DirtFace full = ClientDirt.face(lookPos.relative(side, -1), wallFace);
                    DirtFace half = ClientDirt.face(lookPos, wallFace);
                    DirtFace low = ClientDirt.face(lookPos.relative(side, 1), wallFace);
                    return full != null && half != null && low != null && full.foam() == DirtFace.MAX_FOAM && half.foam() == 8 && low.foam() == 3;
                })
                .sleep(10)
                .then("Foto Schaumstufen", ticks -> Shots.shot(ticks, "washdown_schaum_stufen"))
                .server("Flächen sauber", server -> {
                    Direction side = wallFace.getClockWise();
                    BlockPos center = lookPos;
                    for (int i = -1; i <= 1; i++) {
                        lookPos = center.relative(side, i);
                        prepareFace(server, 0, 0, 0, 0L, false);
                    }
                    lookPos = center;
                });
    }

    private static @Nullable WorldRulesTab rulesTab() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof ConfiguratorScreen screen)) {
            ConfigTabs.open(null, WorldRulesTab.ID);
            return null;
        }
        ConfigTab active = screen.activeTab();
        if (active == null || !WorldRulesTab.ID.equals(active.id())) {
            screen.selectTab(WorldRulesTab.ID);
            return null;
        }
        return active instanceof WorldRulesTab tab && !tab.rows().isEmpty() ? tab : null;
    }

    private static Flow speedSlider() {
        return new Flow()
                .await("Tab Welt-Regeln offen", 200, () -> {
                    WorldRulesTab tab = rulesTab();
                    return tab != null && !tab.readOnly();
                })
                .then("Regler Reinigungstempo", ticks -> {
                    WorldRulesTab tab = rulesTab();
                    WorldRulesTab.Row row = tab == null ? null : tab.row(Washdown.id(WashdownRules.CLEANING_SPEED)).orElse(null);
                    if (row == null || !(row.widget() instanceof ValueSlider slider)) {
                        return Result.fail("Regler fehlt: " + row);
                    }
                    tab.reveal(row);
                    String shown = slider.shownValue();
                    slider.setFocused(true);
                    slider.charTyped(new CharacterEvent('-'));
                    slider.charTyped(new CharacterEvent('3'));
                    slider.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0));
                    String draft = tab.draft().get(row.id());
                    return "-3".equals(draft) ? Result.pass("Regler „" + row.label().getString() + "“ stand auf " + shown + ", getippt −3, Entwurf " + draft)
                            : Result.fail("Entwurf nach Tippen „-3“: " + draft + ", Regler zeigt " + slider.shownValue());
                })
                .sleep(4)
                .then("Foto Welt-Regeln", ticks -> Shots.shot(ticks, "washdown_welt_regeln"))
                .run("Speichern", () -> {
                    if (Minecraft.getInstance().gui.screen() instanceof ConfiguratorScreen screen) {
                        screen.saveAndClose();
                    }
                })
                .await("Client hat −3", 100, () -> WashdownRules.cleaningSpeedLevel(Minecraft.getInstance().level) == -3)
                .serverCheck("Server hat −3", server -> WashdownRules.cleaningSpeedLevel(server.overworld()) == -3 ? null
                        : "Server hat " + WashdownRules.cleaningSpeedLevel(server.overworld()))
                .then("Einwirkzeit bei −3", ticks -> {
                    CleaningSpeed speed = WashdownRules.cleaningSpeed(Minecraft.getInstance().level);
                    return speed.dwellTicks() == 128 * 60 * 20 ? Result.pass("Faktor " + speed.factor() + ", Einwirkzeit " + FaceReadout.clock(speed.dwellTicks()))
                            : Result.fail("Einwirkzeit " + speed.dwellTicks());
                })
                .server("Tempo +4", server -> command(server, "gamerule " + Washdown.id(WashdownRules.CLEANING_SPEED) + " " + CleaningSpeed.REFERENCE))
                .await("Client hat +4", 100, () -> WashdownRules.cleaningSpeedLevel(Minecraft.getInstance().level) == CleaningSpeed.REFERENCE);
    }

    private static Flow sliderCleanup() {
        return new Flow()
                .run("Fenster zu", () -> {
                    if (Minecraft.getInstance().gui.screen() instanceof ConfiguratorScreen screen) {
                        screen.discardAndClose();
                    }
                })
                .server("Tempo +4", server -> command(server, "gamerule " + Washdown.id(WashdownRules.CLEANING_SPEED) + " " + CleaningSpeed.REFERENCE));
    }

    private static Result guiCell(OsdPart part, int col, int row) {
        HudLayout.Box box = DroneHud.box(part);
        Minecraft mc = Minecraft.getInstance();
        OsdGrid grid = new OsdGrid(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        int x = grid.boxX(col, HudLayout.anchorOffset(part, box.w), box.w);
        int y = grid.boxY(row, box.h);
        if (!box.shown) {
            return Result.fail(part.id() + " nicht gezeichnet");
        }
        return box.x == x && box.y == y ? Result.pass(String.format(Locale.ROOT, "%s bei %d/%d px (Feld %d/%d, Bild %dx%d)", part.id(), box.x, box.y, col, row,
                grid.width(), grid.height())) : Result.fail(String.format(Locale.ROOT, "%s bei %d/%d statt %d/%d", part.id(), box.x, box.y, x, y));
    }

    private static Flow osdMoved() {
        return new Flow()
                .server("Brille aufsetzen", server -> player(server).setItemSlot(EquipmentSlot.HEAD, DevRemote.goggles()))
                .await("FPV mit Brille", 100, () -> DroneControl.view() == CameraView.FPV)
                .then("Wasserzeile am alten Platz", ticks -> {
                    HudLayout.Box box = DroneHud.box(OsdPart.WATER);
                    Minecraft mc = Minecraft.getInstance();
                    OsdGrid grid = new OsdGrid(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
                    int y = grid.boxY(OsdPart.WATER.defaultRow(), box.h);
                    int x = grid.boxX(OsdPart.WATER.defaultCol(), HudLayout.anchorOffset(OsdPart.WATER, box.w), box.w);
                    return box.shown && box.y == y && box.x == x ? Result.pass("Feld " + OsdPart.WATER.defaultCol() + "/" + OsdPart.WATER.defaultRow() + ", y " + box.y)
                            : Result.fail(box.x + "/" + box.y + " statt " + x + "/" + y);
                })
                .run("Wasserzeile nach oben links (Feld 1/2)", () -> {
                    ClientConfig config = ClientConfig.defaults();
                    config.move(OsdPart.WATER, 1, 2);
                    ClientSettings.set(config);
                })
                .sleep(4)
                .then("Wasserzeile liegt im Feld 1/2", ticks -> guiCell(OsdPart.WATER, 1, 2))
                .then("übrige Elemente am alten Platz", ticks -> {
                    HudLayout.Box flight = DroneHud.box(OsdPart.FLIGHT);
                    Minecraft mc = Minecraft.getInstance();
                    OsdGrid grid = new OsdGrid(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
                    int y = grid.boxY(OsdPart.FLIGHT.defaultRow(), flight.h);
                    return flight.shown && flight.y == y ? Result.pass() : Result.fail("Flugwerte y " + flight.y + " statt " + y);
                })
                .run("Hervorheben im FPV", () -> DirtHighlight.trigger(Minecraft.getInstance()))
                .then("hervorgehoben", ticks -> {
                    DecalMesh mesh = DirtHighlight.mesh();
                    return DirtHighlight.visible() && mesh != null ? Result.pass(mesh.faces() + " Flächen, " + mesh.quads(DecalMesh.COVER) + " Quads")
                            : Result.fail("nichts hervorgehoben");
                })
                .then("Foto OSD verschoben, Hervorheben im FPV", ticks -> Shots.shot(ticks, "washdown_osd_verschoben_fpv"))
                .run("K-Menü im Flug öffnen", () -> flightOpen = WashdownConfigTab.open(null))
                .then("K-Menü im Flug auf Tab Washdown", ticks -> flightOpen ? tabOpen(ticks) : Result.fail("openConfigTab lieferte false"))
                .run("K-Menü schließen", () -> {
                    ConfiguratorScreen screen = configurator();
                    if (screen != null) {
                        screen.discardAndClose();
                    }
                })
                .await("Bild wieder frei", 40, () -> Minecraft.getInstance().gui.screen() == null);
    }

    private static boolean flightOpen;
    private static BlockPos stageFrom = BlockPos.ZERO;
    private static BlockPos stageTo = BlockPos.ZERO;
    private static int clipFramerate = 120;
    private static InactivityFpsLimit clipInactivity = InactivityFpsLimit.AFK;
    private static boolean clipVsync;
    private static boolean clipFast;

    private static void hideGui(boolean hidden) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.hud.isHidden() != hidden) {
            mc.gui.hud.toggle();
        }
    }

    private static void fast(boolean on) {
        Minecraft mc = Minecraft.getInstance();
        if (on && !clipFast) {
            clipFramerate = mc.options.framerateLimit().get();
            clipInactivity = mc.options.inactivityFpsLimit().get();
            clipVsync = mc.options.enableVsync().get();
            mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
            mc.options.framerateLimit().set(260);
            mc.options.enableVsync().set(false);
            clipFast = true;
        } else if (!on && clipFast) {
            mc.options.framerateLimit().set(clipFramerate);
            mc.options.inactivityFpsLimit().set(clipInactivity);
            mc.options.enableVsync().set(clipVsync);
            clipFast = false;
        }
    }

    private static void fillStage(MinecraftServer server, DirtKind kind) {
        ServerLevel level = player(server).level();
        DirtStore store = DirtStore.get(level);
        for (BlockPos p : BlockPos.betweenClosed(stageFrom, stageTo)) {
            DirtFace face = store.map().getOrCreate(p, wallFace);
            face.clearCells();
            face.setFoam(0, 0L);
            store.map().changed(p.immutable(), wallFace);
        }
        DirtCommands.fill(level, stageFrom, stageTo, kind, DirtFace.MAX_AMOUNT);
        store.setDirty();
    }

    private static void viewFrom(MinecraftServer server, double back, double left, double targetSide, double targetUp) {
        WashDrone drone = serverDrone(server);
        ServerPlayer player = player(server);
        if (drone == null) {
            return;
        }
        Direction ahead = wallFace.getOpposite();
        Direction side = ahead.getClockWise();
        Vec3 at = drone.position();
        Vec3 feet = at.add(Vec3.atLowerCornerOf(ahead.getUnitVec3i()).scale(-back)).add(Vec3.atLowerCornerOf(side.getUnitVec3i()).scale(-left));
        feet = new Vec3(feet.x, groundTop, feet.z);
        double wall = wallFace.getAxis().choose(wallFrom.getX(), wallFrom.getY(), wallFrom.getZ()) + (wallFace.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.0 : 0.0);
        Vec3 target = at.add(Vec3.atLowerCornerOf(side.getUnitVec3i()).scale(targetSide)).add(0.0, targetUp, 0.0);
        target = switch (wallFace.getAxis()) {
            case X -> new Vec3(wall, target.y, target.z);
            case Z -> new Vec3(target.x, target.y, wall);
            default -> target;
        };
        Vec3 d = target.subtract(feet.add(0.0, player.getEyeHeight(), 0.0));
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        player.teleportTo(player.level(), feet.x, feet.y, feet.z, Set.<Relative>of(), yaw, pitch, true);
    }

    private static Flow stage() {
        return new Flow()
                .server("Wand 15 x 7 vor der Drohne, voll Schmutz", server -> {
                    ServerLevel level = player(server).level();
                    Direction side = wallFace.getOpposite().getClockWise();
                    BlockPos center = wallFrom.relative(side, WALL_HALF);
                    stageFrom = center.relative(side, -7);
                    stageTo = center.relative(side, 7).above(6);
                    for (BlockPos p : BlockPos.betweenClosed(stageFrom, stageTo)) {
                        level.setBlock(p, Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    }
                    fillStage(server, DirtKind.DIRT);
                })
                .await("Bühne beim Client", 200, () -> ClientDirt.face(stageTo, wallFace) != null && ClientDirt.face(stageFrom, wallFace) != null)
                .run("Englisch, Sichtfeld 55", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    clipLanguage = mc.getLanguageManager().getSelected();
                    clipFov = mc.options.fov().get();
                    language(Language.ENGLISH);
                    mc.options.fov().set(55);
                })
                .then("Englisch aktiv", ticks -> Component.translatable("washdown.osd.part.look").getString().equals("Look-at readout") ? Result.pass()
                        : Result.fail(Component.translatable("washdown.osd.part.look").getString()));
    }

    private static String clipLanguage = "de_de";
    private static int clipFov = 70;

    private static final class Language {
        static final String ENGLISH = "en_us";
    }

    private static void language(String code) {
        Minecraft mc = Minecraft.getInstance();
        mc.options.languageCode = code;
        mc.getLanguageManager().setSelected(code);
        mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
    }

    private static Flow clipRestore() {
        return new Flow().run("Sprache und Sichtfeld zurück", () -> {
            language(clipLanguage);
            Minecraft.getInstance().options.fov().set(clipFov);
            hideGui(false);
            fast(false);
        });
    }

    private static Flow record(Flow flow, String name, int frames) {
        return flow
                .run("Clip " + name, () -> Clip.begin(name, frames))
                .await("Clip " + name + " aufgenommen", frames + 200, () -> !Clip.recording());
    }

    private static Flow finish(Flow flow, String name, int frames) {
        return flow
                .await("Clip " + name + " geschrieben", 600, Clip::flushed)
                .then("Clip " + name + " vollständig", ticks -> Clip.frames() >= frames && Clip.failed() == 0
                        ? Result.pass(Clip.frames() + " Bilder nach " + Shots.dir().resolve("clips").resolve(name))
                        : Result.fail(Clip.frames() + " Bilder, " + Clip.failed() + " fehlgeschlagen"));
    }

    private static Flow clipSpray() {
        Flow flow = new Flow()
                .server("Brille ab, Wand neu verschmutzt, Blick von hinten links", server -> {
                    player(server).setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                    fillStage(server, DirtKind.DIRT);
                    viewFrom(server, 7.5, -2.5, 2.5, -0.4);
                })
                .await("Sicht", 100, () -> DroneControl.view() != CameraView.FPV)
                .run("Bild frei", () -> {
                    hideGui(true);
                    fast(true);
                })
                .sleep(20)
                .run("Sprühen an", () -> click(WaterKeys.SPRAY))
                .await("NORMAL sprüht", 60, () -> sprays(SprayStage.NORMAL, false))
                .run("seitlich gleiten", () -> DroneControl.setOverride(new Controls(0.22, 0.0, 0.0, 0.5)));
        flow = record(flow, "spray", 170);
        flow = flow.run("halten, Sprühen aus", () -> {
            DroneControl.setOverride(Controls.HOLD);
            click(WaterKeys.SPRAY);
        });
        return finish(flow, "spray", 170);
    }

    private static Flow clipFpv() {
        Flow flow = new Flow()
                .server("Brille auf, Wand neu verschmutzt", server -> {
                    player(server).setItemSlot(EquipmentSlot.HEAD, DevRemote.goggles());
                    fillStage(server, DirtKind.DIRT);
                })
                .await("FPV", 100, () -> DroneControl.view() == CameraView.FPV)
                .run("OSD an", () -> {
                    hideGui(false);
                    fast(true);
                })
                .sleep(20)
                .run("Sprühen an", () -> click(WaterKeys.SPRAY))
                .await("NORMAL sprüht", 60, () -> sprays(SprayStage.NORMAL, false))
                .run("zurück gleiten", () -> DroneControl.setOverride(new Controls(-0.22, 0.0, 0.0, 0.5)));
        flow = record(flow, "fpv", 170);
        flow = flow.run("halten, Sprühen aus", () -> {
            DroneControl.setOverride(Controls.HOLD);
            click(WaterKeys.SPRAY);
        });
        return finish(flow, "fpv", 170);
    }

    private static Flow clipFoam() {
        Flow flow = new Flow()
                .server("Brille ab, Algen auf die Wand, Blick von hinten rechts", server -> {
                    player(server).setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                    fillStage(server, DirtKind.ALGAE);
                    viewFrom(server, 4.8, 1.8, 0.0, -0.4);
                })
                .await("Sicht", 100, () -> DroneControl.view() != CameraView.FPV)
                .run("Bild frei", () -> {
                    hideGui(true);
                    fast(true);
                })
                .sleep(20)
                .run("Clip foam", () -> Clip.begin("foam", 330))
                .sleep(10)
                .run("Schaum an", () -> {
                    click(WaterKeys.SPRAY);
                    click(WaterKeys.FOAM);
                })
                .sleep(70)
                .run("Sprühen aus", () -> {
                    click(WaterKeys.FOAM);
                    click(WaterKeys.SPRAY);
                })
                .sleep(25)
                .server("Einwirkzeit vorbei", server -> {
                    ServerLevel level = player(server).level();
                    DirtStore store = DirtStore.get(level);
                    long now = level.getGameTime();
                    long age = WashdownRules.cleaningSpeed(level).dwellTicks() + 40L;
                    for (BlockPos p : BlockPos.betweenClosed(stageFrom, stageTo)) {
                        DirtFace face = store.map().get(p, wallFace);
                        if (face != null && face.foam() > 0) {
                            face.setFoam(face.foam(), now - age);
                            store.map().changed(p.immutable(), wallFace);
                        }
                    }
                    store.setDirty();
                })
                .sleep(10)
                .run("Spülen", () -> click(WaterKeys.SPRAY))
                .await("Clip foam aufgenommen", 600, () -> !Clip.recording())
                .run("Sprühen aus", () -> click(WaterKeys.SPRAY));
        return finish(flow, "foam", 330);
    }

    private static Flow clipHighlight() {
        Flow flow = new Flow()
                .server("Wand halb sauber, dahinter eine verdeckte Rußwand", server -> {
                    ServerLevel level = player(server).level();
                    fillStage(server, DirtKind.DIRT);
                    DirtStore store = DirtStore.get(level);
                    Direction.Axis along = wallFace.getOpposite().getClockWise().getAxis();
                    for (BlockPos p : BlockPos.betweenClosed(stageFrom, stageTo)) {
                        DirtFace face = store.map().getOrCreate(p, wallFace);
                        int bu = along.choose(p.getX(), p.getY(), p.getZ());
                        for (int i = 0; i < DirtFace.CELLS; i++) {
                            double u = bu * 4 + DirtFace.col(i);
                            double v = p.getY() * 4 + DirtFace.row(i);
                            double n = Math.sin(u * 0.31 + 1.7) + Math.sin(v * 0.43 + u * 0.12) + 0.6 * Math.sin(u * 0.83 - v * 0.57);
                            if (n < 0.55) {
                                face.set(i, face.kind(i), 0);
                            } else if (Math.sin(u * 0.21 - v * 0.33) > 0.4) {
                                face.set(i, DirtKind.MOSS, DirtFace.MAX_AMOUNT);
                            }
                        }
                        store.map().changed(p.immutable(), wallFace);
                    }
                    Direction toWall = wallFace.getOpposite();
                    BlockPos from = stageFrom.relative(toWall, 4).relative(toWall.getClockWise(), 3);
                    BlockPos to = stageTo.relative(toWall, 4).relative(toWall.getCounterClockWise(), 3).below(2);
                    for (BlockPos p : BlockPos.betweenClosed(from, to)) {
                        level.setBlock(p, Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    }
                    DirtCommands.fill(level, from, to, DirtKind.SOOT, DirtFace.MAX_AMOUNT);
                    store.setDirty();
                    viewFrom(server, 6.5, 1.0, 1.0, 0.4);
                })
                .run("Bild frei", () -> {
                    hideGui(true);
                    fast(true);
                })
                .sleep(30)
                .run("Clip highlight", () -> Clip.begin("highlight", 150))
                .sleep(12)
                .run("Taste I", () -> DirtHighlight.trigger(Minecraft.getInstance()))
                .await("Clip highlight aufgenommen", 600, () -> !Clip.recording());
        return finish(flow, "highlight", 150);
    }

    private static Flow clipCleanup() {
        return new Flow()
                .run("Clip aus", Clip::end)
                .run("halten", () -> DroneControl.setOverride(Controls.HOLD))
                .run("Bild normal", () -> {
                    hideGui(false);
                    fast(false);
                });
    }

    private static long frameFrames;

    private static Flow jobFrame() {
        return new Flow()
                .server("Stab in die zweite Hand, Ecken unten links und unten rechts", server -> {
                    ServerPlayer player = player(server);
                    player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(JobRegistry.marker()));
                    JobServer.markCorner(player, player.getOffhandItem(), textureFrom);
                    JobServer.markCorner(player, player.getOffhandItem(), textureFrom.offset(15, 0, 0));
                })
                .await("Fenster: neuer Auftrag", 80, () -> Minecraft.getInstance().gui.screen() instanceof JobScreen screen && screen.creating())
                .then("Warnung: nur 1 Block hoch", ticks -> {
                    JobScreen screen = (JobScreen) Minecraft.getInstance().gui.screen();
                    JobDataS2C.Preview p = screen.data().preview();
                    return JobScreen.flatWarning(p) ? Result.pass(p.sizeX() + " x " + p.sizeY() + " x " + p.sizeZ()) : Result.fail("keine Warnung bei " + p);
                })
                .then("Foto Warnung", ticks -> Shots.shot(ticks, "washdown_auftrag_flach"))
                .run("Fenster zu", WashdownSteps::close)
                .then("flacher Rahmen", ticks -> {
                    JobArea want = JobArea.of(textureFrom, textureFrom.offset(15, 0, 0));
                    return want.equals(JobAreaRenderer.shown()) ? Result.pass() : Result.fail("Rahmen " + JobAreaRenderer.shown());
                })
                .server("Ecken neu: unten links, oben rechts", server -> {
                    ServerPlayer player = player(server);
                    JobServer.markCorner(player, player.getOffhandItem(), textureFrom);
                })
                .then("nach der ersten Ecke zeigt der Rahmen live", ticks -> {
                    JobArea area = JobAreaRenderer.shown();
                    return area != null && area.contains(textureFrom) ? Result.pass(String.valueOf(area)) : Result.fail("Rahmen " + area);
                })
                .server("zweite Ecke oben rechts", server -> {
                    ServerPlayer player = player(server);
                    JobServer.markCorner(player, player.getOffhandItem(), textureFrom.offset(15, 5, 0));
                })
                .await("Fenster: neuer Auftrag", 80, () -> Minecraft.getInstance().gui.screen() instanceof JobScreen screen && screen.creating())
                .then("keine Warnung bei 16 x 6 x 1", ticks -> {
                    JobScreen screen = (JobScreen) Minecraft.getInstance().gui.screen();
                    return !JobScreen.flatWarning(screen.data().preview()) ? Result.pass() : Result.fail("Warnung bei " + screen.data().preview());
                })
                .run("Fenster zu", WashdownSteps::close)
                .run("Bilder zählen", () -> frameFrames = JobAreaRenderer.frames())
                .sleep(10)
                .then("Rahmen um die ganze Wand gezeichnet", ticks -> {
                    JobArea want = JobArea.of(textureFrom, textureFrom.offset(15, 5, 0));
                    long drawn = JobAreaRenderer.frames() - frameFrames;
                    return want.equals(JobAreaRenderer.shown()) && drawn > 0 ? Result.pass(drawn + " Bilder") : Result.fail("Rahmen " + JobAreaRenderer.shown() + ", " + drawn + " Bilder");
                })
                .then("Foto Rahmen", ticks -> Shots.shot(ticks, "washdown_auftrag_rahmen"));
    }

    private static Flow jobFrameCleanup() {
        return new Flow()
                .run("Fenster zu", WashdownSteps::close)
                .server("Stab weg", server -> player(server).setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY));
    }

    private static final int[] GRADIENT = {12, 9, 6, 3, 1};
    private static BlockPos textureFrom = BlockPos.ZERO;

    private static Flow textureWall() {
        DirtKind[] kinds = DirtKind.values();
        int width = 16;
        return new Flow()
                .server("Wand bauen", server -> {
                    ServerLevel level = player(server).level();
                    textureFrom = base.offset(-width / 2, 1, 40);
                    for (int row = 0; row < kinds.length; row++) {
                        for (int col = 0; col < width; col++) {
                            BlockPos p = textureFrom.offset(col, kinds.length - 1 - row, 0);
                            level.setBlock(p, Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                            int gradient = col - (width - GRADIENT.length);
                            int amount = gradient < 0 ? DirtFace.MAX_AMOUNT : GRADIENT[gradient];
                            DirtCommands.fill(level, p, p, kinds[row], amount);
                        }
                    }
                    ServerPlayer player = player(server);
                    BlockPos stand = textureFrom.offset(width / 2, -1, -13);
                    player.teleportTo(level, stand.getX(), groundTop, stand.getZ() + 0.5, Set.<Relative>of(), Direction.SOUTH.toYRot(), -9.0F, true);
                })
                .await("Wand beim Client", 200, () -> {
                    for (int row = 0; row < kinds.length; row++) {
                        for (int col = 0; col < width; col++) {
                            if (ClientDirt.face(textureFrom.offset(col, row, 0), Direction.NORTH) == null) {
                                return false;
                            }
                        }
                    }
                    return true;
                })
                .sleep(20)
                .then("Foto Texturwand", ticks -> Shots.shot(ticks, "washdown_texturen_wand"));
    }

    private static Flow osdCleanup() {
        return new Flow()
                .run("Konfiguration Standard", () -> {
                    ClientSettings.set(ClientConfig.defaults());
                    DirtHighlight.clear();
                })
                .server("Brille ab", server -> player(server).setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY))
                .await("zurück auf Sicht", 100, () -> DroneControl.view() == CameraView.EYES);
    }

    private static final int[] VIEW_PRESETS = {1, 0, 2, 3};
    private static final double[][] TIP_PX = new double[LanceAngle.PRESETS.length][];
    private static final List<double[]> JET_PX = new ArrayList<>();
    private static int viewFov = 70;
    private static long jetFrames;
    private static long jetAfterTerrain;

    private static String lanceName(double angle) {
        return angle > 0.0 ? "plus" + (int) angle : angle < 0.0 ? "minus" + (int) -angle : "null";
    }

    private static void preset(int index) {
        WashDrone drone = DroneControl.linked();
        if (drone != null) {
            ClientServices.PLATFORM.sendToServer(new DroneMenuC2S(drone.getId(), DroneMenuC2S.ANGLE, index));
        }
    }

    private static boolean lanceAt(double angle) {
        WashDrone drone = DroneControl.linked();
        return drone != null && Math.abs(drone.water().lance() - angle) < 0.5;
    }

    private static boolean sprayingAny() {
        WashDrone drone = DroneControl.linked();
        return drone != null && drone.water().valve().spraying();
    }

    private static Vec3 nozzle() {
        WashDrone drone = DroneControl.linked();
        if (drone == null) {
            return Vec3.ZERO;
        }
        Vector3d n = drone.water().nozzleWorld(new Vector3d());
        return new Vec3(n.x, n.y, n.z);
    }

    private static double @Nullable [] screen(Vec3 world) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.mainCamera();
        Vec3 rel = world.subtract(camera.position());
        Vector4f v = camera.getViewRotationProjectionMatrix(new Matrix4f()).transform(new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1.0F));
        if (v.w <= 1.0e-4F) {
            return null;
        }
        int w = mc.gameRenderer.mainRenderTarget().width;
        int h = mc.gameRenderer.mainRenderTarget().height;
        return new double[]{(v.x / v.w + 1.0) * 0.5 * w, (1.0 - v.y / v.w) * 0.5 * h};
    }

    private static NativeImage image(String name) throws IOException {
        try (InputStream in = Files.newInputStream(Shots.dir().resolve(name + ".png"))) {
            return NativeImage.read(in);
        }
    }

    private static double windowDiff(NativeImage a, NativeImage b, double cx, double cy, int r) {
        int w = Math.min(a.getWidth(), b.getWidth());
        int h = Math.min(a.getHeight(), b.getHeight());
        long sum = 0L;
        int n = 0;
        for (int y = (int) Math.round(cy) - r; y <= (int) Math.round(cy) + r; y++) {
            for (int x = (int) Math.round(cx) - r; x <= (int) Math.round(cx) + r; x++) {
                if (x < 0 || y < 0 || x >= w || y >= h) {
                    continue;
                }
                int pa = a.getPixel(x, y);
                int pb = b.getPixel(x, y);
                sum += Math.abs(ARGB.red(pa) - ARGB.red(pb)) + Math.abs(ARGB.green(pa) - ARGB.green(pb)) + Math.abs(ARGB.blue(pa) - ARGB.blue(pb));
                n += 3;
            }
        }
        return n == 0 ? 0.0 : (double) sum / n;
    }

    private static double cornerDiff(NativeImage a, NativeImage b, int r) {
        int w = a.getWidth();
        int h = a.getHeight();
        double sum = 0.0;
        for (double[] c : new double[][]{{0.08, 0.08}, {0.92, 0.08}, {0.08, 0.92}, {0.92, 0.92}}) {
            sum += windowDiff(a, b, c[0] * w, c[1] * h, r);
        }
        return sum / 4.0;
    }

    private static Flow lanceView() {
        Flow flow = new Flow()
                .run("Sprühen aus, Lanze 0°", () -> {
                    switchesOff();
                    preset(0);
                })
                .then("Lanzenachse in der Mitte (sonst überstimmt sie die Voreinstellung)", ticks -> {
                    double axis = AddonSwitchClient.localAxis(WaterSwitches.LANCE, 0.0);
                    return Math.abs(axis) <= WaterClient.AXIS_DEADBAND ? Result.pass() : Result.fail("Achse " + axis);
                })
                .server("Brille aufsetzen", server -> player(server).setItemSlot(EquipmentSlot.HEAD, DevRemote.goggles()))
                .await("FPV mit Brille", 100, () -> DroneControl.view() == CameraView.FPV)
                .run("Bild frei, Sichtfeld 70", () -> {
                    hideGui(true);
                    viewFov = Minecraft.getInstance().options.fov().get();
                    Minecraft.getInstance().options.fov().set(70);
                });
        for (int index : VIEW_PRESETS) {
            double angle = LanceAngle.PRESETS[index];
            String name = lanceName(angle);
            flow = flow
                    .run("Lanze " + name, () -> preset(index))
                    .await("Lanze steht auf " + name, 160, () -> lanceAt(angle))
                    .sleep(10)
                    .run("Spitze projizieren " + name, () -> TIP_PX[index] = screen(nozzle()))
                    .then("Foto FPV Lanze " + name, ticks -> Shots.shot(ticks, "washdown_fpv_lanze_" + name));
        }
        flow = flow
                .then("Lanzenspitze im Bild und sichtbar bewegt", ticks -> lanceInView())
                .run("Lanze 0°", () -> preset(0))
                .await("Lanze steht auf 0°", 160, () -> lanceAt(0.0))
                .run("Sprühen an", () -> {
                    jetFrames = JetStream.frames();
                    jetAfterTerrain = JetRenderType.afterTerrain();
                    click(WaterKeys.SPRAY);
                })
                .await("NORMAL sprüht", 60, () -> sprays(SprayStage.NORMAL, false))
                .sleep(20)
                .then("Strahl im FPV gezeichnet", ticks -> JetStream.frames() > jetFrames ? Result.pass((JetStream.frames() - jetFrames) + " Bilder")
                        : Result.fail("kein Strahl gezeichnet"))
                .then("Strahl schreibt keine Tiefe und kommt nach dem durchscheinenden Terrain", ticks -> jetDrawnLate())
                .then("Foto FPV Strahl", ticks -> Shots.shot(ticks, "washdown_fpv_strahl"))
                .run("Sprühen aus", () -> click(WaterKeys.SPRAY))
                .await("Sprühen aus", 60, () -> !sprayingAny())
                .server("Brille ab", server -> player(server).setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY))
                .await("zurück auf Sicht", 100, () -> DroneControl.view() == CameraView.EYES);
        flow = jetFrom(flow, 10.0);
        return jetFrom(flow, 40.0);
    }

    private static Result jetDrawnLate() {
        RenderType type = JetRenderType.type();
        DepthStencilState depth = type.pipeline().getDepthStencilState();
        if (depth == null || depth.writeDepth()) {
            return Result.fail("Strahl schreibt Tiefe, Dreck und Partikel dahinter fallen weg");
        }
        long late = JetRenderType.afterTerrain() - jetAfterTerrain;
        if (late <= 0) {
            return Result.fail("Strahl nicht in der Phase nach dem durchscheinenden Terrain");
        }
        if (JetRenderType.drawsAfterTerrain(RenderTypes.entityTranslucent(Washdown.id("textures/entity/jet.png")))) {
            return Result.fail("Umleitung greift auch für Vanilla-Typen");
        }
        return Result.pass(late + " Strahlen nach dem Terrain");
    }

    private static Result lanceInView() {
        Minecraft mc = Minecraft.getInstance();
        int w = mc.gameRenderer.mainRenderTarget().width;
        int h = mc.gameRenderer.mainRenderTarget().height;
        StringBuilder info = new StringBuilder();
        for (int index : VIEW_PRESETS) {
            double[] tip = TIP_PX[index];
            String name = lanceName(LanceAngle.PRESETS[index]);
            if (tip == null || tip[0] < 0.03 * w || tip[0] > 0.97 * w || tip[1] < 0.03 * h || tip[1] > 0.97 * h) {
                return Result.fail("Lanzenspitze " + name + " außerhalb des Bildes: " + (tip == null ? "hinter der Kamera"
                        : String.format(Locale.ROOT, "%.0f/%.0f von %dx%d", tip[0], tip[1], w, h)));
            }
            info.append(String.format(Locale.ROOT, "%s %.0f/%.0f ", name, tip[0], tip[1]));
        }
        for (int i = 1; i < VIEW_PRESETS.length; i++) {
            if (TIP_PX[VIEW_PRESETS[i]][1] <= TIP_PX[VIEW_PRESETS[i - 1]][1] + 20.0) {
                return Result.fail("Spitze wandert nicht nach unten: " + info);
            }
        }
        if (!Shots.enabled()) {
            return Result.pass(info + "(ohne Fotos kein Pixelvergleich)");
        }
        try {
            NativeImage[] images = new NativeImage[LanceAngle.PRESETS.length];
            try {
                for (int index : VIEW_PRESETS) {
                    images[index] = image("washdown_fpv_lanze_" + lanceName(LanceAngle.PRESETS[index]));
                }
                for (int index : VIEW_PRESETS) {
                    int other = index == 3 ? 1 : 3;
                    double[] tip = TIP_PX[index];
                    double d = windowDiff(images[index], images[other], tip[0], tip[1], 10);
                    double control = cornerDiff(images[index], images[other], 10);
                    info.append(String.format(Locale.ROOT, "| %s Diff %.1f Rand %.1f ", lanceName(LanceAngle.PRESETS[index]), d, control));
                    if (d < 20.0 || d < 3.0 * control + 4.0) {
                        return Result.fail("Lanze an der Spitze nicht zu sehen: " + info);
                    }
                }
            } finally {
                for (NativeImage image : images) {
                    if (image != null) {
                        image.close();
                    }
                }
            }
        } catch (IOException e) {
            return Result.fail("Fotos lesen: " + e.getMessage());
        }
        return Result.pass(info.toString());
    }

    private static Flow jetFrom(Flow flow, double distance) {
        String tag = (int) distance + "m";
        return flow
                .server("Blick von der Seite aus " + tag, server -> sideView(server, distance))
                .sleep(40)
                .then("Foto Strahl " + tag + " aus", ticks -> Shots.shot(ticks, "washdown_strahl_" + tag + "_aus"))
                .run("Sprühen an", () -> {
                    jetFrames = JetStream.frames();
                    click(WaterKeys.SPRAY);
                })
                .await("NORMAL sprüht", 60, () -> sprays(SprayStage.NORMAL, false))
                .sleep(20)
                .run("Strahl projizieren " + tag, WashdownSteps::projectJet)
                .then("Foto Strahl " + tag + " an", ticks -> Shots.shot(ticks, "washdown_strahl_" + tag + "_an"))
                .run("Sprühen aus", () -> click(WaterKeys.SPRAY))
                .await("Sprühen aus", 60, () -> !sprayingAny())
                .then("Strahl aus " + tag + " sichtbar", ticks -> jetVisible(tag));
    }

    private static void sideView(MinecraftServer server, double distance) {
        WashDrone drone = serverDrone(server);
        ServerPlayer player = player(server);
        if (drone == null) {
            return;
        }
        Direction ahead = wallFace.getOpposite();
        Vector3d n = drone.water().nozzleWorld(new Vector3d());
        Vec3 nozzle = new Vec3(n.x, n.y, n.z);
        Vec3 aim = nozzle.add(Vec3.atLowerCornerOf(ahead.getUnitVec3i()).scale(0.6));
        Vec3 feet = null;
        for (Direction side : new Direction[]{ahead.getClockWise(), ahead.getCounterClockWise()}) {
            Vec3 at = nozzle.add(Vec3.atLowerCornerOf(side.getUnitVec3i()).scale(distance)).add(Vec3.atLowerCornerOf(ahead.getUnitVec3i()).scale(-2.0));
            at = new Vec3(at.x, groundTop, at.z);
            BlockPos pos = BlockPos.containing(at);
            if (player.level().getBlockState(pos).isAir() && player.level().getBlockState(pos.above()).isAir()) {
                feet = at;
                break;
            }
        }
        if (feet == null) {
            throw new IllegalStateException("kein freier Platz " + distance + " m neben der Drohne");
        }
        Vec3 d = aim.subtract(feet.add(0.0, player.getEyeHeight(), 0.0));
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        player.teleportTo(player.level(), feet.x, feet.y, feet.z, Set.<Relative>of(), yaw, pitch, true);
    }

    private static void projectJet() {
        JET_PX.clear();
        WashDrone drone = DroneControl.linked();
        Minecraft mc = Minecraft.getInstance();
        if (drone == null || mc.level == null) {
            return;
        }
        Vec3 from = nozzle();
        Vector3d dir = drone.water().jetDirection(drone.orientation(), new Vector3d());
        Vec3 to = from.add(dir.x * JetStream.MAX_REACH, dir.y * JetStream.MAX_REACH, dir.z * JetStream.MAX_REACH);
        BlockHitResult hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        double length = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().distanceTo(from) : JetStream.MAX_REACH;
        for (int i = 1; i <= 6; i++) {
            double s = length * (0.1 * i);
            double[] px = screen(from.add(dir.x * s, dir.y * s, dir.z * s));
            if (px != null) {
                JET_PX.add(px);
            }
        }
    }

    private static Result jetVisible(String tag) {
        if (JetStream.frames() <= jetFrames) {
            return Result.fail("kein Strahl gezeichnet");
        }
        if (JET_PX.isEmpty()) {
            return Result.fail("Strahl nicht vor der Kamera");
        }
        if (!Shots.enabled()) {
            return Result.pass("Strahl gezeichnet (ohne Fotos kein Pixelvergleich)");
        }
        try (NativeImage off = image("washdown_strahl_" + tag + "_aus"); NativeImage on = image("washdown_strahl_" + tag + "_an")) {
            double sum = 0.0;
            for (double[] px : JET_PX) {
                sum += windowDiff(on, off, px[0], px[1], 3);
            }
            double d = sum / JET_PX.size();
            double control = cornerDiff(on, off, 3);
            String info = String.format(Locale.ROOT, "Diff entlang des Strahls %.1f, Rand %.1f, %d Punkte", d, control, JET_PX.size());
            return d >= 10.0 && d >= 3.0 * control + 3.0 ? Result.pass(info) : Result.fail("Strahl kaum zu sehen: " + info);
        } catch (IOException e) {
            return Result.fail("Fotos lesen: " + e.getMessage());
        }
    }

    private static Flow lanceViewCleanup() {
        return new Flow()
                .run("Sprühen aus, Bild und Sichtfeld zurück", () -> {
                    switchesOff();
                    hideGui(false);
                    Minecraft.getInstance().options.fov().set(viewFov);
                    preset(0);
                })
                .server("Brille ab, zurück zur Drohne", server -> {
                    ServerPlayer player = player(server);
                    player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                })
                .await("zurück auf Sicht", 100, () -> DroneControl.view() == CameraView.EYES);
    }

    private static Flow highlight() {
        Flow flow = new Flow()
                .server("Vorn kleine Reste, dahinter eine verdeckte schmutzige Wand", server -> {
                    ServerPlayer player = player(server);
                    ServerLevel level = player.level();
                    Direction toWall = wallFace.getOpposite();
                    DirtStore store = DirtStore.get(level);
                    int index = 0;
                    frontRests = 0;
                    for (BlockPos p : BlockPos.betweenClosed(wallFrom, wallTo)) {
                        DirtFace face = store.map().getOrCreate(p, wallFace);
                        face.clearCells();
                        face.setFoam(0, 0L);
                        if (index % 3 == 0) {
                            face.set((index * 5) % DirtFace.CELLS, DirtKind.MOSS, 1);
                            frontRests++;
                        }
                        store.map().changed(p.immutable(), wallFace);
                        index++;
                    }
                    hiddenFrom = wallFrom.relative(toWall, 3);
                    hiddenTo = wallTo.relative(toWall, 3);
                    for (BlockPos p : BlockPos.betweenClosed(hiddenFrom, hiddenTo)) {
                        level.setBlock(p, Blocks.SMOOTH_STONE.defaultBlockState(), 3);
                    }
                    DirtCommands.fill(level, hiddenFrom, hiddenTo, DirtKind.SOOT, DirtFace.MAX_AMOUNT);
                    store.setDirty();
                    BlockPos column = new BlockPos((wallFrom.getX() + wallTo.getX()) / 2, wallFrom.getY(), (wallFrom.getZ() + wallTo.getZ()) / 2);
                    BlockPos stand = column.relative(wallFace, 6);
                    player.teleportTo(level, stand.getX() + 0.5, groundTop, stand.getZ() + 0.5, Set.<Relative>of(), toWall.toYRot(), -12.0F, true);
                })
                .await("Reste und verdeckte Wand beim Client", 200, () -> {
                    DirtFace hidden = ClientDirt.face(hiddenFrom, wallFace);
                    int rests = 0;
                    for (BlockPos p : BlockPos.betweenClosed(wallFrom, wallTo)) {
                        DirtFace face = ClientDirt.face(p, wallFace);
                        if (face != null && !face.empty()) {
                            rests++;
                        }
                    }
                    return hidden != null && !hidden.empty() && rests == frontRests;
                })
                .sleep(10)
                .run("Weiß", () -> {
                    ClientSettings.get().setHighlight(HighlightColor.WHITE);
                    ClientSettings.save();
                    triggersBefore = DirtHighlight.triggers();
                })
                .run("Taste drücken", () -> click(WashdownKeys.HIGHLIGHT))
                .await("hervorgehoben über die Taste", 40, () -> DirtHighlight.triggers() > triggersBefore && DirtHighlight.visible())
                .then("vorn und verdeckt im Netz", ticks -> {
                    DecalMesh mesh = DirtHighlight.mesh();
                    int hiddenFaces = 2 * WALL_HALF + 1;
                    if (mesh == null || mesh.faces() < frontRests + hiddenFaces * ROWS.length) {
                        return Result.fail("Flächen im Netz: " + (mesh == null ? 0 : mesh.faces()));
                    }
                    return DirtHighlight.rgb() == HighlightColor.WHITE.rgb() ? Result.pass(String.format(Locale.ROOT,
                            "%d Flächen, %d Quads, %d Reste vorn mit Menge 1", mesh.faces(), mesh.quads(DecalMesh.COVER), frontRests))
                            : Result.fail("Farbe " + Integer.toHexString(DirtHighlight.rgb()));
                })
                .then("Foto Weiß", ticks -> Shots.shot(ticks, "washdown_hervorheben_weiss"))
                .await("Ausblenden beginnt", 120, () -> DirtHighlight.age() >= 3900L)
                .then("Foto Ausblenden", ticks -> Shots.shot(ticks, "washdown_hervorheben_ausblenden"))
                .then("beim Foto noch sichtbar und schon ausgeblendet", ticks -> {
                    long age = DirtHighlight.age();
                    return age > 3500L && age < DirtHighlight.DURATION_MS + 1500L ? Result.pass("Foto etwa " + age + " ms nach dem Auslösen")
                            : Result.fail("Alter " + age + " ms");
                });
        for (HighlightColor color : new HighlightColor[]{HighlightColor.RED, HighlightColor.GREEN, HighlightColor.BLUE}) {
            flow.then("Farbe weiter (wie Umschalt + Taste): " + color.id(), ticks -> {
                        HighlightColor next = DirtHighlight.cycleColor(Minecraft.getInstance());
                        return next == color && ClientSettings.get().highlight() == color && DirtHighlight.rgb() == color.rgb() ? Result.pass()
                                : Result.fail("Farbe " + next + ", Einstellung " + ClientSettings.get().highlight());
                    })
                    .run("hervorheben", () -> DirtHighlight.trigger(Minecraft.getInstance()))
                    .then("sichtbar", ticks -> DirtHighlight.visible() ? Result.pass() : Result.fail("nicht sichtbar"))
                    .then("Foto " + color.id(), ticks -> Shots.shot(ticks, "washdown_hervorheben_" + color.id()));
        }
        return flow
                .then("Farbe gespeichert", ticks -> {
                    try {
                        String text = Files.readString(ClientSettings.path());
                        return text.contains("\"blue\"") ? Result.pass(ClientSettings.path().toString()) : Result.fail("Datei: " + text);
                    } catch (IOException e) {
                        return Result.fail(e.toString());
                    }
                })
                .then("vierter Wechsel zurück auf Weiß", ticks -> DirtHighlight.cycleColor(Minecraft.getInstance()) == HighlightColor.WHITE ? Result.pass()
                        : Result.fail(ClientSettings.get().highlight().id()))
                .server("Boden: etwa 2000 Flächen mit Schachbrett-Resten", server -> {
                    ServerPlayer player = player(server);
                    ServerLevel level = player.level();
                    DirtStore store = DirtStore.get(level);
                    floorCenter = BlockPos.containing(player.getX(), groundTop - 1.0, player.getZ());
                    floorFaces = 0;
                    for (int x = -22; x <= 22; x++) {
                        for (int z = -22; z <= 22; z++) {
                            BlockPos pos = floorCenter.offset(x, 0, z);
                            if (!level.getBlockState(pos).isSolidRender() || !level.getBlockState(pos.above()).isAir()) {
                                continue;
                            }
                            DirtFace face = store.map().getOrCreate(pos, Direction.UP);
                            face.clearCells();
                            for (int i = 0; i < DirtFace.CELLS; i++) {
                                if ((DirtFace.col(i) + DirtFace.row(i)) % 2 == 0) {
                                    face.set(i, DirtKind.DIRT, 3);
                                }
                            }
                            store.map().changed(pos, Direction.UP);
                            floorFaces++;
                        }
                    }
                    store.setDirty();
                })
                .await("Bodenflächen beim Client", 200, () -> ClientDirt.faceCount() >= floorFaces + frontRests)
                .run("Bildrate frei (keine AFK-Grenze, kein VSync)", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    savedFramerate = mc.options.framerateLimit().get();
                    savedInactivity = mc.options.inactivityFpsLimit().get();
                    savedVsync = mc.options.enableVsync().get();
                    mc.options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
                    mc.options.framerateLimit().set(260);
                    mc.options.enableVsync().set(false);
                })
                .sleep(40)
                .run("Bilder ohne Hervorheben zählen", () -> {
                    DirtHighlight.clear();
                    framesMark = DirtRenderer.frames();
                    nanosMark = System.nanoTime();
                })
                .sleep(40)
                .run("hervorheben", () -> {
                    fpsPlain = (DirtRenderer.frames() - framesMark) / ((System.nanoTime() - nanosMark) / 1.0e9);
                    DirtHighlight.trigger(Minecraft.getInstance());
                })
                .sleep(4)
                .run("Bilder mit Hervorheben zählen", () -> {
                    framesMark = DirtRenderer.frames();
                    nanosMark = System.nanoTime();
                })
                .sleep(40)
                .then("Bildrate mit etwa 2000 Flächen", ticks -> {
                    fpsHighlight = (DirtRenderer.frames() - framesMark) / ((System.nanoTime() - nanosMark) / 1.0e9);
                    DecalMesh mesh = DirtHighlight.mesh();
                    double added = 1000.0 / fpsHighlight - 1000.0 / fpsPlain;
                    String text = String.format(Locale.ROOT,
                            "%d Bodenflächen, Netz %d Flächen/%d Quads, ohne Hervorheben %.1f Bilder/s, mit %.1f Bilder/s, %+.2f ms je Bild",
                            floorFaces, mesh == null ? 0 : mesh.faces(), mesh == null ? 0 : mesh.quads(DecalMesh.COVER), fpsPlain, fpsHighlight, added);
                    return mesh != null && mesh.faces() >= 2000 && added <= 5.0 ? Result.pass(text) : Result.fail(text);
                })
                .run("Bildrate zurück", WashdownSteps::restoreFramerate)
                .then("Foto 2000 Flächen", ticks -> Shots.shot(ticks, "washdown_hervorheben_2000"))
                .server("Boden sauber", server -> {
                    DirtStore store = DirtStore.get(player(server).level());
                    for (int x = -22; x <= 22; x++) {
                        for (int z = -22; z <= 22; z++) {
                            BlockPos pos = floorCenter.offset(x, 0, z);
                            DirtFace face = store.map().get(pos, Direction.UP);
                            if (face != null) {
                                face.clearCells();
                                store.map().changed(pos, Direction.UP);
                            }
                        }
                    }
                    store.setDirty();
                })
                .run("verbesserte Transparenz an", () -> Minecraft.getInstance().options.improvedTransparency().set(true))
                .sleep(20)
                .run("hervorheben mit verbesserter Transparenz", () -> DirtHighlight.trigger(Minecraft.getInstance()))
                .sleep(4)
                .then("Foto verbesserte Transparenz", ticks -> Shots.shot(ticks, "washdown_hervorheben_oit"))
                .run("verbesserte Transparenz aus", () -> Minecraft.getInstance().options.improvedTransparency().set(false))
                .sleep(20);
    }

    private static void restoreFramerate() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.framerateLimit().set(savedFramerate);
        mc.options.inactivityFpsLimit().set(savedInactivity);
        mc.options.enableVsync().set(savedVsync);
    }

    private static Flow highlightCleanup() {
        return new Flow()
                .run("Bildrate zurück", WashdownSteps::restoreFramerate)
                .run("Standard", () -> {
                    if (Minecraft.getInstance().options.improvedTransparency().get()) {
                        Minecraft.getInstance().options.improvedTransparency().set(false);
                    }
                    ClientSettings.set(ClientConfig.defaults());
                    DirtHighlight.clear();
                });
    }

    private static @Nullable WashdownConfigTab settingsTab() {
        return Minecraft.getInstance().gui.screen() instanceof ConfiguratorScreen screen && screen.activeTab() instanceof WashdownConfigTab tab ? tab : null;
    }

    private static @Nullable ConfiguratorScreen configurator() {
        return Minecraft.getInstance().gui.screen() instanceof ConfiguratorScreen screen ? screen : null;
    }

    private static Result tabOpen(int ticks) {
        Screen screen = Minecraft.getInstance().gui.screen();
        if (!(screen instanceof ConfiguratorScreen configurator)) {
            return Result.fail("offen ist " + (screen == null ? "nichts" : screen.getClass().getSimpleName()));
        }
        if (!(configurator.activeTab() instanceof WashdownConfigTab)) {
            ConfigTab active = configurator.activeTab();
            return Result.fail("aktiver Tab " + (active == null ? "-" : active.id()));
        }
        return ticks < 15 ? Result.pending() : Result.pass();
    }

    private static void screenKey(int key) {
        ConfiguratorScreen screen = configurator();
        if (screen != null) {
            screen.setFocused(null);
            screen.keyPressed(new KeyEvent(key, 0, 0));
        }
    }

    private static double dragX;
    private static double dragY;
    private static double dragDx;
    private static double dragDy;
    private static int dragCol;
    private static int dragRow;

    private static Flow realDrag(Flow flow, OsdPart part, int cols, int rows) {
        return realDrag(flow, part, cols, rows, true);
    }

    private static Flow realDrag(Flow flow, OsdPart part, int cols, int rows, boolean arrow) {
        flow = flow
                .run("Fenster gilt als aktiv", () -> RealInput.focus(true))
                .then("aktiv", ticks -> RealInput.focused() ? Result.pass() : Result.fail("Fenster nicht aktiv"))
                .then(part.id() + " anfahren", ticks -> {
                    WashdownConfigTab tab = settingsTab();
                    ConfiguratorScreen screen = configurator();
                    if (tab == null || screen == null) {
                        return Result.fail("Tab zu");
                    }
                    OsdGrid grid = new OsdGrid(tab.screenWidth(), tab.screenHeight());
                    HudLayout.Box box = tab.box(part);
                    if (!box.shown) {
                        return Result.fail(part.id() + " nicht in der Vorschau");
                    }
                    dragX = tab.screenX(box.x + box.w / 2.0);
                    dragY = tab.screenY(box.y + box.h / 2.0) - screen.contentShift();
                    dragDx = grid.cellWidth() * cols * (tab.screenX(1.0) - tab.screenX(0.0));
                    dragDy = grid.cellHeight() * rows * (tab.screenY(1.0) - tab.screenY(0.0));
                    dragCol = OsdGrid.clampCol(tab.shownCol(part) + cols);
                    dragRow = OsdGrid.clampRow(tab.shownRow(part) + rows);
                    RealInput.move(dragX, dragY);
                    RealInput.move(dragX, dragY);
                    return Result.pass(String.format(Locale.ROOT, "GUI %dx%d, bei %.1f/%.1f, Box %dx%d (Vorschau %.1fx%.1f)", tab.screenWidth(),
                            tab.screenHeight(), dragX, dragY, box.w, box.h, box.w * (tab.screenX(1.0) - tab.screenX(0.0)),
                            box.h * (tab.screenY(1.0) - tab.screenY(0.0))));
                })
                .sleep(2)
                .run("Taste drücken", RealInput::press)
                .sleep(2);
        for (int step = 1; step <= 6; step++) {
            int k = step;
            flow = flow.run("ziehen " + k, () -> RealInput.move(dragX + dragDx * k / 6.0, dragY + dragDy * k / 6.0)).sleep(2);
        }
        flow = flow
                .run("Taste lösen", RealInput::release)
                .sleep(2)
                .run("Fokus zurück", () -> RealInput.focus(false))
                .then(part.id() + " verschoben", ticks -> {
                    WashdownConfigTab tab = settingsTab();
                    if (tab == null) {
                        return Result.fail("Tab zu");
                    }
                    ClientConfig working = tab.working();
                    int col = working.col(part);
                    int row = working.row(part);
                    boolean home = dragCol == part.defaultCol() && dragRow == part.defaultRow();
                    boolean ok = col == dragCol && row == dragRow && working.slot(part).placed() != home && tab.shownCol(part) == col && tab.shownRow(part) == row;
                    return ok ? Result.pass("Feld " + col + "/" + row + (home ? " (Standard)" : ""))
                            : Result.fail("Feld " + working.slot(part) + ", angezeigt " + tab.shownCol(part) + "/" + tab.shownRow(part) + " statt " + dragCol + "/"
                            + dragRow + ", gewählt " + tab.selected());
                });
        if (!arrow) {
            return flow;
        }
        return flow
                .then("Pfeil rechts nach dem Klick bewegt " + part.id() + ", nicht das Menü", ticks -> {
                    WashdownConfigTab tab = settingsTab();
                    ConfiguratorScreen screen = configurator();
                    if (tab == null || screen == null) {
                        return Result.fail("Tab zu");
                    }
                    int before = tab.working().slot(part).col();
                    screen.keyPressed(new KeyEvent(InputConstants.KEY_RIGHT, 0, 0));
                    int after = tab.working().slot(part).col();
                    WashdownConfigTab still = settingsTab();
                    return still == tab && after == Math.min(OsdGrid.COLS - 1, before + 1) ? Result.pass("Spalte " + before + " → " + after)
                            : Result.fail("Spalte " + before + " → " + after + ", Tab " + (still == null ? "weg" : "da") + ", Fokus " + screen.getFocused());
                });
    }

    private static Flow editor() {
        Flow flow = new Flow()
                .run("Konfiguration Standard", () -> ClientSettings.set(ClientConfig.defaults()))
                .run("K drücken", () -> click(UiClient.configuratorKey()))
                .then("Konfigurator offen", ticks -> holds(ticks, ConfiguratorScreen.class))
                .then("Tab Washdown in der Seitenleiste", ticks -> {
                    ConfiguratorScreen screen = configurator();
                    return screen != null && screen.tabs().stream().anyMatch(tab -> WashdownConfigTab.ID.equals(tab.id())) ? Result.pass()
                            : Result.fail("Tab fehlt");
                })
                .run("Tab Washdown wählen", () -> {
                    ConfiguratorScreen screen = configurator();
                    if (screen != null) {
                        screen.selectTab(WashdownConfigTab.ID);
                    }
                })
                .then("Tab offen", WashdownSteps::tabOpen)
                .then("alle sieben Elemente in der Vorschau", ticks -> {
                    WashdownConfigTab tab = settingsTab();
                    return tab != null && tab.shownParts().size() == OsdPart.values().length ? Result.pass()
                            : Result.fail("gezeigt: " + (tab == null ? "-" : tab.shownParts()));
                })
                .then("Auftragszeile mit Pfeiltasten: 3 Felder hoch, 4 nach links", ticks -> {
                    WashdownConfigTab tab = settingsTab();
                    if (tab == null) {
                        return Result.fail("Tab zu");
                    }
                    editorCol = OsdPart.JOB.defaultCol() - 4;
                    editorRow = OsdPart.JOB.defaultRow() - 3;
                    tab.select(OsdPart.JOB);
                    for (int i = 0; i < 3; i++) {
                        screenKey(InputConstants.KEY_UP);
                    }
                    for (int i = 0; i < 4; i++) {
                        screenKey(InputConstants.KEY_LEFT);
                    }
                    OsdSlot slot = tab.working().slot(OsdPart.JOB);
                    return slot.placed() && slot.col() == editorCol && slot.row() == editorRow ? Result.pass("Feld " + slot.col() + "/" + slot.row())
                            : Result.fail("Feld " + slot.col() + "/" + slot.row() + " statt " + editorCol + "/" + editorRow);
                })
                .then("ungespeichert gemeldet", ticks -> {
                    ConfiguratorScreen screen = configurator();
                    return screen != null && screen.hasUnsavedChanges() ? Result.pass() : Result.fail("keine offenen Änderungen");
                });
        flow = realDrag(flow, OsdPart.WARNINGS, 8, 2);
        flow = realDrag(flow, OsdPart.WARNINGS, -9, -2, false);
        flow = flow.then("Warnungen wieder pixelgleich am Standardplatz", ticks -> {
            WashdownConfigTab tab = settingsTab();
            if (tab == null) {
                return Result.fail("Tab zu");
            }
            HudLayout.Box box = tab.box(OsdPart.WARNINGS);
            OsdGrid grid = new OsdGrid(tab.screenWidth(), tab.screenHeight());
            int x = grid.boxX(OsdPart.WARNINGS.defaultCol(), HudLayout.anchorOffset(OsdPart.WARNINGS, box.w), box.w);
            int y = grid.boxY(OsdPart.WARNINGS.defaultRow(), box.h);
            return !tab.working().slot(OsdPart.WARNINGS).placed() && box.x == x && box.y == y ? Result.pass(box.x + "/" + box.y)
                    : Result.fail(box.x + "/" + box.y + " statt " + x + "/" + y + ", " + tab.working().slot(OsdPart.WARNINGS));
        });
        flow = realDrag(flow, OsdPart.WARNINGS, 8, 2, false);
        flow = flow
                .then("Statuszeile aus (Leertaste)", ticks -> {
                    WashdownConfigTab tab = settingsTab();
                    if (tab == null) {
                        return Result.fail("Tab zu");
                    }
                    tab.select(OsdPart.STATUS);
                    screenKey(InputConstants.KEY_SPACE);
                    return !tab.working().slot(OsdPart.STATUS).enabled() ? Result.pass() : Result.fail("noch an");
                })
                .then("Farbe Grün", ticks -> press(HighlightColor.GREEN.translationKey()))
                .run("Auftragszeile wählen", () -> {
                    WashdownConfigTab tab = settingsTab();
                    if (tab != null) {
                        tab.select(OsdPart.JOB);
                    }
                })
                .sleep(4)
                .then("Foto Tab Washdown", ticks -> Shots.shot(ticks, "washdown_tab_k"))
                .run("Speichern und schließen", () -> {
                    ConfiguratorScreen screen = configurator();
                    if (screen != null) {
                        screen.saveAndClose();
                    }
                })
                .then("gespeichert und neu geladen", ticks -> {
                    ClientSettings.reload();
                    ClientConfig config = ClientSettings.get();
                    OsdSlot job = config.slot(OsdPart.JOB);
                    boolean ok = job.placed() && job.col() == editorCol && job.row() == editorRow && !config.slot(OsdPart.STATUS).enabled()
                            && config.slot(OsdPart.WARNINGS).placed() && config.highlight() == HighlightColor.GREEN && !config.slot(OsdPart.WATER).placed();
                    return ok ? Result.pass() : Result.fail(config.toJson());
                })
                .run("wieder öffnen (wie aus dem Drohnenmenü)", () -> WashdownConfigTab.open(null))
                .then("Tab offen", WashdownSteps::tabOpen)
                .then("Wasserzeile 2 nach rechts", ticks -> {
                    WashdownConfigTab tab = settingsTab();
                    if (tab == null) {
                        return Result.fail("Tab zu");
                    }
                    tab.select(OsdPart.WATER);
                    screenKey(InputConstants.KEY_RIGHT);
                    screenKey(InputConstants.KEY_RIGHT);
                    return tab.working().slot(OsdPart.WATER).placed() ? Result.pass() : Result.fail("nicht verschoben");
                })
                .run("Verwerfen", () -> {
                    ConfiguratorScreen screen = configurator();
                    if (screen != null) {
                        screen.discardAndClose();
                    }
                })
                .then("Verwerfen lässt die Datei", ticks -> {
                    ClientSettings.reload();
                    ClientConfig config = ClientSettings.get();
                    return !config.slot(OsdPart.WATER).placed() && config.slot(OsdPart.JOB).placed() ? Result.pass() : Result.fail(config.toJson());
                })
                .run("wieder öffnen", () -> WashdownConfigTab.open(null))
                .then("Tab offen", WashdownSteps::tabOpen)
                .run("Standardwerte", () -> {
                    WashdownConfigTab tab = settingsTab();
                    if (tab != null) {
                        tab.resetDefaults();
                    }
                })
                .run("Speichern und schließen", () -> {
                    ConfiguratorScreen screen = configurator();
                    if (screen != null) {
                        screen.saveAndClose();
                    }
                })
                .then("alles Standard", ticks -> {
                    ClientSettings.reload();
                    ClientConfig config = ClientSettings.get();
                    return config.osdIsDefault() && config.highlight() == HighlightColor.DEFAULT ? Result.pass() : Result.fail(config.toJson());
                })
                .run("GUI-Skala 1 (große Fläche wie 756×423)", () -> {
                    Minecraft mc = Minecraft.getInstance();
                    savedGuiScale = mc.options.guiScale().get();
                    mc.options.guiScale().set(1);
                    mc.resizeGui();
                })
                .sleep(4)
                .run("öffnen", () -> WashdownConfigTab.open(null))
                .then("Tab offen", WashdownSteps::tabOpen);
        flow = realDrag(flow, OsdPart.DIST, -6, -3);
        return flow
                .then("Foto Tab Washdown bei GUI-Skala 1", ticks -> Shots.shot(ticks, "washdown_tab_k_skala1"))
                .run("Speichern und schließen", () -> {
                    ConfiguratorScreen screen = configurator();
                    if (screen != null) {
                        screen.saveAndClose();
                    }
                })
                .then("Abstandszeile gespeichert", ticks -> {
                    ClientSettings.reload();
                    return ClientSettings.get().slot(OsdPart.DIST).placed() ? Result.pass() : Result.fail(ClientSettings.get().toJson());
                });
    }

    private static int savedGuiScale = -1;

    private static Flow editorCleanup() {
        return new Flow()
                .run("Fokus zurück", () -> RealInput.focus(false))
                .run("schließen", () -> {
                    ConfiguratorScreen screen = configurator();
                    if (screen != null) {
                        screen.discardAndClose();
                    } else {
                        close();
                    }
                })
                .run("GUI-Skala zurück", () -> {
                    if (savedGuiScale >= 0) {
                        Minecraft mc = Minecraft.getInstance();
                        mc.options.guiScale().set(savedGuiScale);
                        mc.resizeGui();
                        savedGuiScale = -1;
                    }
                })
                .run("Konfiguration Standard", () -> ClientSettings.set(ClientConfig.defaults()));
    }
}
