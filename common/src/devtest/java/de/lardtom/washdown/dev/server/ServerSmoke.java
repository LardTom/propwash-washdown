package de.lardtom.washdown.dev.server;

import com.mojang.authlib.GameProfile;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.WashdownTab;
import de.lardtom.washdown.dev.Dev;
import de.lardtom.washdown.dev.DevRemote;
import de.lardtom.washdown.dirt.CleaningSpeed;
import de.lardtom.washdown.dirt.DirtRegistry;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.job.JobRegistry;
import de.lardtom.washdown.platform.Services;
import de.lardtom.washdown.registry.WashdownEntities;
import de.lardtom.washdown.registry.WashdownItems;
import de.lardtom.washdown.remote.FpvGoggles;
import de.lardtom.washdown.remote.RemoteItems;
import de.lardtom.washdown.remote.RadioSwitches;
import de.lardtom.washdown.remote.RemoteServer;
import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.sim.Environment;
import de.lardtom.washdown.sim.FlightMode;
import de.lardtom.washdown.water.WaterRegistry;
import de.lardtom.washdown.water.WaterSwitches;
import de.lardtom.propwash.api.PropwashApi;
import de.lardtom.propwash.api.input.AddonSwitch;
import de.lardtom.propwash.api.registry.ExtensionTab;
import de.lardtom.propwash.api.worldrule.WorldRule;
import de.lardtom.propwash.api.worldrule.WorldRules;
import de.lardtom.propwash.apiimpl.Api17Registries;
import de.lardtom.propwash.server.AddonWorldRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleMap;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ServerSmoke {
    private static final String TAG = "[Washdown-Servertest]";
    private static final int LOAD_TIMEOUT_TICKS = 600;
    private static final int HOVER_CHECK = 100;
    private static final int RELOAD_CHECK = 220;
    private static final int SHAFT_CHECK = 90;
    private static final int SHAFT_HEIGHT = 20;
    private static final int LANDING_TIMEOUT = 1500;
    private static final long WATCHDOG_MILLIS = 5L * 60L * 1000L;
    private static final List<String> FAILURES = new ArrayList<>();
    private static final List<String> REPORT = new ArrayList<>();
    private static final AtomicBoolean FINISHED = new AtomicBoolean();
    private static int ticks;
    private static int placedAt = -1;
    private static BlockPos spawn = BlockPos.ZERO;
    private static int hoverId = -1;
    private static int landingId = -1;
    private static double hoverStartY;
    private static float hoverBattery;
    private static boolean reloaded;
    private static boolean landingDone;
    private static int shaftId = -1;
    private static final int[] COLUMNS = {0, 24, 48, 72, 96};
    private static final WaterSmoke WATER = new WaterSmoke(ServerSmoke::line, ServerSmoke::fail);
    private static final JobSmoke JOB = new JobSmoke(ServerSmoke::line, ServerSmoke::fail);
    private static boolean jobStarted;

    private ServerSmoke() {
    }

    public static void tick(MinecraftServer server) {
        if (FINISHED.get()) {
            return;
        }
        ticks++;
        try {
            ServerLevel level = server.overworld();
            if (ticks == 1) {
                start(server, level);
            } else if (placedAt < 0) {
                if (loaded(level)) {
                    place(level);
                    placedAt = ticks;
                } else if (ticks > LOAD_TIMEOUT_TICKS) {
                    fail("Chunks nicht geladen nach " + LOAD_TIMEOUT_TICKS + " Ticks");
                    finish(server);
                }
            } else {
                int t = ticks - placedAt;
                DirtSmoke.tick(level, t, ServerSmoke::line, ServerSmoke::fail);
                if (t == SHAFT_CHECK) {
                    checkShaft(level);
                }
                if (t == HOVER_CHECK) {
                    checkHover(level);
                    reload(level);
                } else if (t == RELOAD_CHECK) {
                    checkReloaded(level);
                }
                if (!landingDone && t > 40) {
                    landingDone = checkLanding(level, t);
                }
                WATER.tick(level, ticks);
                if (!jobStarted && WATER.done() && DirtSmoke.done()) {
                    jobStarted = true;
                    JOB.start(level, spawn);
                }
                JOB.tick(level);
                if (t >= RELOAD_CHECK && landingDone && WATER.done() && DirtSmoke.done() && JOB.done()) {
                    finish(server);
                } else if (t > LANDING_TIMEOUT) {
                    fail("Notlandung nicht abgeschlossen nach " + LANDING_TIMEOUT + " Ticks: " + landingState(level));
                    finish(server);
                }
            }
        } catch (RuntimeException e) {
            Washdown.LOG.error("{} Ausnahme", TAG, e);
            fail("Ausnahme " + e);
            finish(server);
        }
    }

    private static void start(MinecraftServer server, ServerLevel level) {
        line("Server gestartet (" + Services.PLATFORM.name() + ")");
        if (!server.isDedicatedServer()) {
            fail("kein dedizierter Server");
        }
        if (!Washdown.initialized()) {
            fail("Add-on nicht initialisiert");
        }
        if (!WashdownEntities.registered() || !WashdownItems.registered() || !WaterRegistry.registered()) {
            fail("Entities, Items oder Wasser-Inhalte nicht angemeldet");
        }
        contentCheck(server);
        spawn = level.getRespawnData().pos();
        for (int dx : COLUMNS) {
            BlockPos column = spawn.offset(dx, 0, 0);
            level.setChunkForced(column.getX() >> 4, column.getZ() >> 4, true);
        }
        DirtSmoke.start(level, spawn);
        Thread watchdog = new Thread(() -> {
            try {
                Thread.sleep(WATCHDOG_MILLIS);
            } catch (InterruptedException e) {
                return;
            }
            if (!FINISHED.get()) {
                Washdown.LOG.error("{} FAIL Watchdog nach {} Ticks", TAG, ticks);
                Dev.result("FAIL Watchdog: Server hängt nach " + ticks + " Ticks");
                Runtime.getRuntime().halt(3);
            }
        }, "Washdown-Servertest-Watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }

    private static void speedRule(MinecraftServer server) {
        Identifier id = Washdown.id(WashdownRules.CLEANING_SPEED);
        WorldRule<?> rule = PropwashApi.worldRules().find(id).orElse(null);
        if (rule == null) {
            fail("Regel " + id + " fehlt");
            return;
        }
        ServerLevel level = server.overworld();
        List<Integer> seen = new ArrayList<>();
        seen.add(WashdownRules.cleaningSpeedLevel(level));
        String gamerule = "gamerule " + id + " ";
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), gamerule + "-3");
        seen.add(WashdownRules.cleaningSpeedLevel(level));
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), gamerule + "-6");
        seen.add(WashdownRules.cleaningSpeedLevel(level));
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), gamerule + "-5");
        seen.add(WashdownRules.cleaningSpeedLevel(level));
        int dwellAtMin = WashdownRules.cleaningSpeed(level).dwellTicks();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), gamerule + CleaningSpeed.REFERENCE);
        seen.add(WashdownRules.cleaningSpeedLevel(level));
        Map<String, Object> presets = Api17Registries.WORLD_RULES.presetValues(id);
        Map<String, Object> wanted = Map.of(WorldRules.PRESET_REALISTIC, CleaningSpeed.REALISTIC, WorldRules.PRESET_TRAINING, CleaningSpeed.REFERENCE,
                WorldRules.PRESET_ARCADE, CleaningSpeed.ARCADE);
        String state = String.format(Locale.ROOT, "Regel %s: Typ %s, Bereich %d…%d, Standard %s, /gamerule 4→-3→(-6 abgelehnt)→-5→4: %s, Einwirkzeit bei -5 %d Ticks, "
                + "Voreinstellungen %s", id, rule.type(), rule.min(), rule.max(), rule.defaultValue(), seen, dwellAtMin, presets);
        if (rule.type() != WorldRule.Type.INTEGER || rule.min() != CleaningSpeed.MIN || rule.max() != CleaningSpeed.MAX
                || !Integer.valueOf(CleaningSpeed.REFERENCE).equals(rule.defaultValue()) || !List.of(4, -3, -3, -5, 4).equals(seen)
                || dwellAtMin != 960 * 20 * 32 || !wanted.equals(presets)) {
            fail(state);
        } else {
            line(state);
        }
    }

    private static void oldDwellRule(MinecraftServer server) {
        CompoundTag saved = new CompoundTag();
        saved.putInt(Washdown.id("dwell_seconds").toString(), 300);
        saved.putInt(Washdown.id(WashdownRules.WIND_SPEED).toString(), 7);
        saved.putInt(Washdown.id(WashdownRules.HOSE_LENGTH).toString(), 45);
        saved.putInt("minecraft:respawn_radius", 3);
        List<String> errors = new ArrayList<>();
        GameRuleMap map = GameRuleMap.CODEC.parse(server.registryAccess().createSerializationContext(NbtOps.INSTANCE), saved).resultOrPartial(errors::add)
                .orElse(null);
        Object wind = map == null ? null : map.get(gameRule(WashdownRules.WIND_SPEED));
        Object hose = map == null ? null : map.get(gameRule(WashdownRules.HOSE_LENGTH));
        String state = String.format(Locale.ROOT, "Alte Welt mit washdown:dwell_seconds: %s Regeln gelesen, Wind %s, Schlauch %s, Meldung %s",
                map == null ? "keine" : Integer.toString(map.size()), wind, hose, errors);
        if (map == null || map.size() != 3 || !Integer.valueOf(7).equals(wind) || !Integer.valueOf(45).equals(hose)) {
            fail(state);
        } else {
            line(state);
        }
    }

    private static GameRule<?> gameRule(String name) {
        return AddonWorldRules.gameRule(Washdown.id(name)).orElseThrow();
    }

    private static void contentCheck(MinecraftServer server) {
        int recipes = server.getResourceManager().listResources("recipe", id -> id.getNamespace().equals(Washdown.MOD_ID)).size();
        int loot = server.getResourceManager().listResources("loot_table", id -> id.getNamespace().equals(Washdown.MOD_ID)).size();
        Set<Identifier> items = ids(BuiltInRegistries.ITEM.keySet());
        Set<Identifier> blocks = ids(BuiltInRegistries.BLOCK.keySet());
        Set<Identifier> entities = ids(BuiltInRegistries.ENTITY_TYPE.keySet());
        Set<Identifier> particles = ids(BuiltInRegistries.PARTICLE_TYPE.keySet());
        Set<Identifier> sounds = ids(BuiltInRegistries.SOUND_EVENT.keySet());
        Set<Identifier> tab = WashdownTab.tab().map(ExtensionTab::collect).orElse(List.of()).stream()
                .map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem())).collect(Collectors.toSet());
        boolean ok = recipes == 0 && loot == 0 && items.containsAll(Set.of(WashdownItems.WD4_ID, WaterRegistry.PUMP_ID, DirtRegistry.CANNON_ID, JobRegistry.MARKER_ID))
                && blocks.contains(WaterRegistry.PUMP_ID) && entities.containsAll(Set.of(WashdownEntities.WD4_ID, DirtRegistry.CLUMP_ID))
                && BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(WaterRegistry.PUMP_ID)
                && particles.containsAll(Set.of(WaterRegistry.SPRAY_ID, WaterRegistry.SPLASH_ID, WaterRegistry.DRIP_ID))
                && sounds.containsAll(Set.of(WaterRegistry.PUMP_SOUND_ID, WaterRegistry.JET_SOUND_ID, DirtRegistry.SHOT_ID, DirtRegistry.SPLAT_ID)) && tab.containsAll(Set.of(WashdownItems.WD4_ID, WaterRegistry.PUMP_ID, DirtRegistry.CANNON_ID, JobRegistry.MARKER_ID));
        String state = String.format(Locale.ROOT, "Inhalt: Items %s, Blöcke %s, Entity-Typen %s, Partikel %s, Klänge %s, Kreativ-Tab %s, %d Rezepte, %d Beutetabellen",
                items, blocks, entities, particles, sounds, tab, recipes, loot);
        if (!ok) {
            fail(state);
        } else {
            line(state);
        }
        int rules = 0;
        for (String name : WashdownRules.NAMES) {
            if (PropwashApi.worldRules().find(Washdown.id(name)).isPresent()) {
                rules++;
            }
        }
        Optional<AddonSwitch> sensors = PropwashApi.switches().find(RadioSwitches.SENSORS_OFF);
        long water = WaterSwitches.SWITCHES.stream().filter(id -> PropwashApi.switches().find(id).map(sw -> sw.spec().serverSync()).orElse(false)).count();
        boolean lance = PropwashApi.switches().findAxis(WaterSwitches.LANCE).isPresent();
        String api = String.format(Locale.ROOT, "Welt-Regeln %d/%d, Schalter %s (serverSync %s)", rules, WashdownRules.NAMES.size(),
                sensors.map(sw -> sw.id().toString()).orElse("fehlt"), sensors.map(sw -> sw.spec().serverSync()).orElse(false));
        api += String.format(Locale.ROOT, ", Wasser-Schalter %d/%d, Achse Lanzenneigung %s", water, WaterSwitches.SWITCHES.size(), lance);
        if (rules != WashdownRules.NAMES.size() || sensors.isEmpty() || !sensors.get().spec().serverSync() || water != WaterSwitches.SWITCHES.size() || !lance) {
            fail(api);
        } else {
            line(api);
        }
        speedRule(server);
        oldDwellRule(server);
        boolean component = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(RemoteItems.PROPWASH_BOUND) != null;
        if (!component) {
            fail("Propwash-Komponente " + RemoteItems.PROPWASH_BOUND + " fehlt");
        }
    }

    private static boolean loaded(ServerLevel level) {
        for (int dx : COLUMNS) {
            if (!level.isPositionEntityTicking(spawn.offset(dx, 0, 0))) {
                return false;
            }
        }
        return true;
    }

    private static int ground(ServerLevel level, BlockPos column) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ());
    }

    private static WashDrone drone(ServerLevel level, double x, double y, double z, boolean armed) {
        WashDrone drone = WashdownEntities.wd4().create(level, EntitySpawnReason.COMMAND);
        if (drone == null) {
            throw new IllegalStateException("WD-4 nicht erzeugt");
        }
        drone.snapTo(x, y, z, 0.0F, 0.0F);
        drone.initFromItem(0.0F, 1.0F);
        drone.setArmedState(armed);
        drone.setModeState(FlightMode.POSITION);
        if (!level.addFreshEntity(drone)) {
            throw new IllegalStateException("WD-4 nicht in die Welt gesetzt");
        }
        return drone;
    }

    private static void place(ServerLevel level) {
        BlockPos hoverColumn = spawn.offset(COLUMNS[0], 0, 0);
        WashDrone hover = drone(level, hoverColumn.getX() + 0.5, ground(level, hoverColumn) + 16.0, hoverColumn.getZ() + 0.5, true);
        hoverId = hover.getId();
        hoverStartY = hover.getY();
        line(String.format(Locale.ROOT, "Schwebe-Drohne bei %.1f/%.1f/%.1f ohne Winde und Haken", hover.getX(), hover.getY(), hover.getZ()));
        BlockPos landingColumn = spawn.offset(COLUMNS[1], 0, 0);
        WashDrone landing = drone(level, landingColumn.getX() + 0.5, ground(level, landingColumn) + 13.0, landingColumn.getZ() + 0.5, true);
        landing.server().skipHover();
        landingId = landing.getId();
        line(String.format(Locale.ROOT, "Lande-Drohne bei %.1f/%.1f/%.1f, Notlandung nach Failsafe", landing.getX(), landing.getY(), landing.getZ()));
        remoteBinding(level, spawn.offset(COLUMNS[2], 0, 0));
        shaft(level, spawn.offset(COLUMNS[3], 0, 0));
        WATER.place(level, spawn.offset(COLUMNS[4], 0, 0), ticks);
    }

    private static Set<Identifier> ids(Set<Identifier> all) {
        return all.stream().filter(id -> id.getNamespace().equals(Washdown.MOD_ID)).collect(Collectors.toCollection(TreeSet::new));
    }

    private static void shaft(ServerLevel level, BlockPos column) {
        int top = ground(level, column);
        for (int dy = 0; dy < SHAFT_HEIGHT; dy++) {
            for (int d = -2; d <= 2; d++) {
                level.setBlock(column.offset(d, 0, -2).atY(top + dy), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(column.offset(d, 0, 2).atY(top + dy), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(column.offset(-2, 0, d).atY(top + dy), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(column.offset(2, 0, d).atY(top + dy), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        WashDrone drone = drone(level, column.getX() + 0.5, top + 4.0, column.getZ() + 0.5, true);
        shaftId = drone.getId();
        line(String.format(Locale.ROOT, "Schacht-Drohne in %d m hohem Schacht (3 m breit) bei %.1f/%.1f/%.1f", SHAFT_HEIGHT, drone.getX(), drone.getY(),
                drone.getZ()));
    }

    private static void checkShaft(ServerLevel level) {
        WashDrone drone = drone(level, shaftId);
        if (drone == null) {
            fail("Schacht-Drohne verschwunden");
            return;
        }
        Environment env = drone.sensors().last();
        String state = String.format(Locale.ROOT, "Schacht nach %d Ticks: Himmel %.2f, GPS %d Sat., verloren %s, Modus %s, Sensoren %.2f m, Wand %.2f m, scharf %s",
                SHAFT_CHECK, env.skyView(), drone.sim().gps().satellites(), drone.gpsLost(), drone.mode(), env.clearance().min(), env.wallDistance(),
                drone.armed());
        if (env.skyView() > 0.3 || !drone.gpsLost() || drone.mode() != FlightMode.ATTITUDE || !(env.clearance().min() < 3.0)
                || !(env.wallDistance() < 1.5) || !drone.armed()) {
            fail(state);
        } else {
            line(state);
        }
        drone.discard();
    }

    private static void remoteBinding(ServerLevel level, BlockPos column) {
        int top = ground(level, column);
        WashDrone first = drone(level, column.getX() + 0.5, top, column.getZ() + 0.5, false);
        WashDrone second = drone(level, column.getX() + 6.5, top, column.getZ() + 0.5, false);
        ServerPlayer pilot = Services.PLATFORM.fakePlayer(level, new GameProfile(UUID.fromString("00000000-0000-0000-0000-00000000001a"), "SmokePilot"));
        ServerPlayer other = Services.PLATFORM.fakePlayer(level, new GameProfile(UUID.fromString("00000000-0000-0000-0000-00000000001b"), "SmokeOther"));
        pilot.snapTo(first.getX(), top, first.getZ() - 2.5, 0.0F, 0.0F);
        other.snapTo(first.getX() + 1.0, top, first.getZ() - 2.5, 0.0F, 0.0F);
        try {
            pilot.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            first.interact(pilot, InteractionHand.MAIN_HAND, Vec3.ZERO);
            if (first.pilotId() != WashDrone.NO_PILOT) {
                fail("Rechtsklick mit leerer Hand verbindet die Drohne");
                return;
            }
            pilot.setItemInHand(InteractionHand.MAIN_HAND, DevRemote.remote());
            first.interact(pilot, InteractionHand.MAIN_HAND, Vec3.ZERO);
            ItemStack held = pilot.getMainHandItem();
            if (!RemoteItems.boundTo(held, first.getUUID()) || first.pilotId() != WashDrone.NO_PILOT) {
                fail("Binden falsch: gebunden " + RemoteItems.boundTo(held, first.getUUID()) + ", verbunden " + (first.pilotId() != WashDrone.NO_PILOT));
                return;
            }
            String label = RemoteItems.bond(held).map(b -> b.label()).orElse("?");
            if (!label.startsWith("WD-4 #") || !label.equals(first.label()) || first.serial() == second.serial()) {
                fail("Kennung falsch: Funke '" + label + "', Drohnen " + first.label() + " und " + second.label());
                return;
            }
            other.setItemInHand(InteractionHand.MAIN_HAND, DevRemote.remote());
            if (RemoteServer.onUse(other, level, InteractionHand.MAIN_HAND) != InteractionResult.PASS) {
                fail("Ungebundene Funke bleibt nicht bei Propwash");
                return;
            }
            if (RemoteServer.onUse(pilot, level, InteractionHand.OFF_HAND) != InteractionResult.PASS) {
                fail("Funke in der Nebenhand startet");
                return;
            }
            InteractionResult start = pilot.gameMode.useItem(pilot, level, pilot.getMainHandItem(), InteractionHand.MAIN_HAND);
            if (!start.consumesAction() || first.pilotId() != pilot.getId()) {
                fail("Rechtsklick in die Luft startet nicht über das Benutzen-Ereignis: " + start);
                return;
            }
            pilot.gameMode.useItem(pilot, level, pilot.getMainHandItem(), InteractionHand.MAIN_HAND);
            if (first.pilotId() != pilot.getId()) {
                fail("Doppelklick wird nicht entprellt");
                return;
            }
            other.setItemInHand(InteractionHand.MAIN_HAND, DevRemote.remote());
            first.interact(other, InteractionHand.MAIN_HAND, Vec3.ZERO);
            if (RemoteItems.bond(other.getMainHandItem()).isPresent()) {
                fail("Zweiter Spieler kann eine geflogene Drohne an seine Funke binden");
                return;
            }
            first.server().unlink(pilot, "washdown.status.unlinked");
            second.interact(pilot, InteractionHand.MAIN_HAND, Vec3.ZERO);
            held = pilot.getMainHandItem();
            if (!RemoteItems.boundTo(held, second.getUUID()) || RemoteItems.boundTo(held, first.getUUID())) {
                fail("Neu binden ersetzt das alte Ziel nicht");
                return;
            }
            boolean before = FpvGoggles.worn(pilot);
            pilot.setItemSlot(EquipmentSlot.HEAD, DevRemote.goggles());
            boolean after = FpvGoggles.worn(pilot);
            if (before || !after) {
                fail("Brillenerkennung: ohne " + before + ", mit " + after);
                return;
            }
            line("Funke serverseitig: leere Hand nur Hinweis, Binden an '" + label + "', Start per Rechtsklick in die Luft über das Benutzen-Ereignis des Loaders, Doppelklick entprellt, "
                    + "Nebenhand und ungebundene Funke bleiben bei Propwash, besetzte Drohne nicht bindbar, neu binden ersetzt das Ziel, Brille erkannt");
        } finally {
            first.server().unlink(null, "washdown.status.unlinked");
            first.discard();
            second.discard();
        }
    }

    private static @Nullable WashDrone drone(ServerLevel level, int id) {
        return level.getEntity(id) instanceof WashDrone drone && !drone.isRemoved() ? drone : null;
    }

    private static void checkHover(ServerLevel level) {
        WashDrone drone = drone(level, hoverId);
        if (drone == null) {
            fail("Schwebe-Drohne verschwunden");
            return;
        }
        double dy = drone.getY() - hoverStartY;
        Environment env = drone.sensors().last();
        String state = String.format(Locale.ROOT, "Schweben nach %d Ticks: %s, Höhe %+.2f m, scharf %s, Modus %s, Himmel %.2f, GPS %d Sat., Wind %.1f m/s, Passagiere %d",
                HOVER_CHECK, drone.label(), dy, drone.armed(), drone.mode(), env.skyView(), drone.sim().gps().satellites(), env.windSpeed(),
                drone.getPassengers().size());
        if (Math.abs(dy) > 1.5 || !drone.armed() || !drone.getPassengers().isEmpty() || drone.mode() != FlightMode.POSITION || drone.gpsLost()
                || env.skyView() < 0.9 || Math.abs(env.windSpeed() - WashdownRules.WIND_DEFAULT) > 0.01 || drone.serial() <= 0) {
            fail(state);
        } else {
            line(state);
        }
    }

    private static void reload(ServerLevel level) {
        WashDrone drone = drone(level, hoverId);
        if (drone == null) {
            return;
        }
        hoverBattery = drone.battery();
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        if (!drone.saveAsPassenger(output)) {
            fail("Drohne nicht gespeichert");
            return;
        }
        CompoundTag tag = output.buildResult();
        drone.discard();
        Entity copy = EntityType.loadEntityRecursive(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag), level,
                EntitySpawnReason.LOAD, entity -> entity);
        if (!(copy instanceof WashDrone loaded)) {
            fail("Drohne nicht geladen");
            return;
        }
        if (!level.tryAddFreshEntityWithPassengers(loaded)) {
            fail("Geladene Drohne nicht in die Welt gesetzt");
            return;
        }
        hoverId = loaded.getId();
        reloaded = true;
        String state = String.format(Locale.ROOT, "Gespeichert und neu geladen: %s, scharf %s, Modus %s, Akku %.1f %% (vorher %.1f %%)", loaded.label(),
                loaded.armed(), loaded.mode(), loaded.battery() * 100.0F, hoverBattery * 100.0F);
        if (!loaded.armed() || loaded.mode() != FlightMode.POSITION || Math.abs(loaded.battery() - hoverBattery) > 1.0e-3F
                || loaded.serial() != drone.serial()) {
            fail(state);
        } else {
            line(state);
        }
    }

    private static void checkReloaded(ServerLevel level) {
        if (!reloaded) {
            return;
        }
        WashDrone drone = drone(level, hoverId);
        if (drone == null) {
            fail("Neu geladene Drohne verschwunden");
            return;
        }
        double dy = drone.getY() - hoverStartY;
        String state = String.format(Locale.ROOT, "Nach Neuladen %d Ticks später: Höhe %+.2f m, scharf %s", RELOAD_CHECK - HOVER_CHECK, dy, drone.armed());
        if (Math.abs(dy) > 1.5 || !drone.armed()) {
            fail(state);
        } else {
            line(state);
        }
    }

    private static String landingState(ServerLevel level) {
        WashDrone drone = drone(level, landingId);
        if (drone == null) {
            return "Drohne fehlt";
        }
        return String.format(Locale.ROOT, "Höhe über Grund %.2f, scharf %s, Failsafe %d Ticks", drone.groundDistance(), drone.armed(),
                drone.server().failsafeTicks());
    }

    private static boolean checkLanding(ServerLevel level, int t) {
        WashDrone drone = drone(level, landingId);
        if (drone == null) {
            fail("Lande-Drohne verschwunden");
            return true;
        }
        if (drone.armed() || !drone.onGround()) {
            return false;
        }
        BlockPos column = spawn.offset(COLUMNS[1], 0, 0);
        double offset = Math.hypot(drone.getX() - (column.getX() + 0.5), drone.getZ() - (column.getZ() + 0.5));
        double sensors = drone.sensors().last().clearance().min();
        String state = String.format(Locale.ROOT, "Notlandung nach %d Ticks: entschärft am Boden, Drohne %.1f m seitlich versetzt, Sensoren am Boden %s", t,
                offset, Double.isFinite(sensors) ? String.format(Locale.ROOT, "%.2f m", sensors) : "frei");
        if (offset > 2.0 || Double.isFinite(sensors)) {
            fail(state);
        } else {
            line(state);
        }
        return true;
    }

    private static void finish(MinecraftServer server) {
        if (FINISHED.getAndSet(true)) {
            return;
        }
        for (int dx : COLUMNS) {
            BlockPos column = spawn.offset(dx, 0, 0);
            server.overworld().setChunkForced(column.getX() >> 4, column.getZ() >> 4, false);
        }
        DirtSmoke.finish(server);
        JOB.finish(server.overworld());
        String result = FAILURES.isEmpty()
                ? "PASS dedizierter Server (" + Services.PLATFORM.name() + ", Inhalt, Regeln, Funke, Kennung, Schweben, GPS-Schacht, Neuladen, Notlandung, Pumpe, Schlauch, Sprühen, Wasserlimit, Treffer-Prüfung, Schmutz, Aufträge, "
                + ticks + " Ticks)"
                : "FAIL " + String.join(" | ", FAILURES);
        REPORT.add(result);
        Dev.report(REPORT);
        Dev.result(result);
        Washdown.LOG.info("{} {}", TAG, result);
        server.halt(false);
    }

    private static void line(String text) {
        REPORT.add(text);
        Washdown.LOG.info("{} {}", TAG, text);
    }

    private static void fail(String text) {
        FAILURES.add(text);
        REPORT.add("FAIL " + text);
        Washdown.LOG.warn("{} FAIL {}", TAG, text);
    }
}
