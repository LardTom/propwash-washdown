package de.lardtom.washdown.water.client;

import de.lardtom.washdown.client.DroneControl;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.platform.ClientServices;
import de.lardtom.washdown.sim.water.AirField;
import de.lardtom.washdown.sim.water.Downwash;
import de.lardtom.washdown.sim.water.JetSim;
import de.lardtom.washdown.sim.water.SprayMode;
import de.lardtom.washdown.water.Cleaning;
import de.lardtom.washdown.water.DroneWater;
import de.lardtom.washdown.water.HitFilter;
import de.lardtom.washdown.water.JetHit;
import de.lardtom.washdown.water.WaterRegistry;
import de.lardtom.washdown.water.net.CleanHitsC2S;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class JetClient {
    public static final double RANGE = 96.0;
    public static final double DRIP_CHANCE = 0.25;
    public static final double CELLS = 4.0;
    public static final double NEAR = 32.0;

    private static final Map<Integer, Jet> JETS = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static int sentHits;
    private static int sentPackets;

    private JetClient() {
    }

    public static int sentHits() {
        return sentHits;
    }

    public static int sentPackets() {
        return sentPackets;
    }

    public static int packets(SprayMode mode) {
        return switch (mode) {
            case HIGH -> 10;
            case RINSE -> 8;
            case FOAM -> 6;
            case OFF -> 0;
        };
    }

    public static void tick(Minecraft minecraft) {
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            JETS.clear();
            return;
        }
        Vec3 camera = minecraft.gameRenderer.mainCamera().position();
        Set<Integer> seen = new HashSet<>();
        WashDrone linked = DroneControl.linked();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof WashDrone drone) || drone.isRemoved() || drone.distanceToSqr(camera) > RANGE * RANGE) {
                continue;
            }
            DroneWater water = drone.water();
            Jet jet = JETS.get(drone.getId());
            boolean spraying = water.attached() && water.valve().spraying();
            if (jet == null && !spraying) {
                continue;
            }
            if (jet == null) {
                jet = new Jet(drone.getId());
                JETS.put(drone.getId(), jet);
            }
            seen.add(drone.getId());
            boolean pilot = drone == linked && drone.isLocalInstanceAuthoritative();
            jet.tick(level, drone, pilot, spraying);
        }
        JETS.keySet().removeIf(id -> !seen.contains(id) || JETS.get(id).idle());
    }

    private static final class Jet {
        private final JetSim sim;
        private final Downwash downwash;
        private final Vector3d origin = new Vector3d();
        private final Vector3d dir = new Vector3d();
        private final Vector3d right = new Vector3d();
        private final Vector3d carrier = new Vector3d();
        private final Map<Cell, Agg> hits = new LinkedHashMap<>();
        private final double[] recentBar = new double[DroneWater.RECENT_TICKS];
        private final double[] recentFlow = new double[DroneWater.RECENT_TICKS];
        private int recent;
        private int quiet;

        private Jet(int id) {
            this.sim = new JetSim(id * 31L + 7L);
            this.downwash = new Downwash(16);
        }

        private boolean idle() {
            return this.sim.count() == 0 && this.quiet > 40;
        }

        private void tick(ClientLevel level, WashDrone drone, boolean pilot, boolean spraying) {
            DroneWater water = drone.water();
            if (spraying) {
                this.quiet = 0;
                Quaterniond q = drone.orientation();
                water.nozzleWorld(this.origin);
                water.jetDirection(q, this.dir);
                q.transform(this.right.set(1.0, 0.0, 0.0));
                Vec3 motion = drone.getDeltaMovement();
                this.carrier.set(motion.x / WashDrone.TICK, motion.y / WashDrone.TICK, motion.z / WashDrone.TICK);
                int packets = JetClient.packets(water.mode());
                if (!pilot) {
                    packets = Math.max(3, packets / 2);
                }
                this.sim.emit(this.origin, this.dir, this.right, this.carrier, water.valve().bar(), water.valve().flow(), water.nozzle(), water.foam(),
                        packets, WashDrone.TICK);
            } else {
                this.quiet++;
            }
            if (this.sim.count() == 0) {
                return;
            }
            AirField air;
            if (drone.isLocalInstanceAuthoritative()) {
                this.downwash.update(drone.sim(), drone.sim().wind());
                air = this.downwash;
            } else {
                air = AirField.STILL;
            }
            this.recentBar[this.recent] = water.valve().bar();
            this.recentFlow[this.recent] = water.valve().flow();
            this.recent = (this.recent + 1) % DroneWater.RECENT_TICKS;
            double cap = max(this.recentFlow) / 60.0 * WashDrone.TICK * 0.95;
            double barCap = max(this.recentBar) * 1.05;
            boolean foam = water.foam();
            JetSim.World world = (x0, y0, z0, x1, y1, z1) -> trace(level, x0, y0, z0, x1, y1, z1);
            this.sim.step(WashDrone.TICK, world, air, impact -> this.impact(level, impact, pilot));
            Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
            this.sim.visit((x, y, z, vx, vy, vz, broken, foamed, kg, travel) -> {
                double k = broken ? 0.012 : 0.004;
                spawn(level, camera, WaterRegistry.spray(), x, y, z, vx * k, vy * k, vz * k);
                double speed = Math.sqrt(vx * vx + vy * vy + vz * vz);
                double behind = Math.min(0.25 * WashDrone.TICK * speed, 0.8 * travel);
                if (!broken && speed > 1.0e-6 && behind > 0.02) {
                    double f = behind / speed;
                    spawn(level, camera, WaterRegistry.spray(), x - vx * f, y - vy * f, z - vz * f, vx * k, vy * k, vz * k);
                }
            });
            if (pilot && !this.hits.isEmpty()) {
                this.send(drone, cap, barCap, foam);
            }
            this.hits.clear();
        }

        private void impact(ClientLevel level, JetSim.Impact impact, boolean pilot) {
            if (!(impact.tag() instanceof BlockHitResult hit)) {
                return;
            }
            BlockPos pos = hit.getBlockPos();
            Direction face = hit.getDirection();
            double nx = face.getStepX();
            double ny = face.getStepY();
            double nz = face.getStepZ();
            double strength = Mth.clamp(impact.impactBar() / 60.0, 0.15, 1.0);
            int splashes = 1 + (RANDOM.nextFloat() < strength ? 1 : 0);
            Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
            for (int i = 0; i < splashes; i++) {
                double s = 0.06 + 0.12 * strength;
                spawn(level, camera, WaterRegistry.splash(), impact.x() + nx * 0.03, impact.y() + ny * 0.03, impact.z() + nz * 0.03,
                        nx * s + (RANDOM.nextDouble() - 0.5) * 0.12, ny * s + RANDOM.nextDouble() * 0.06, nz * s + (RANDOM.nextDouble() - 0.5) * 0.12);
            }
            if (Math.abs(ny) < 0.3 && RANDOM.nextDouble() < DRIP_CHANCE) {
                int rgb = Cleaning.dripColor(level, pos, face);
                level.addParticle(ColorParticleOption.create(WaterRegistry.drip(), rgb), impact.x() + nx * 0.02, impact.y(), impact.z() + nz * 0.02, 0.0,
                        -0.01, 0.0);
            }
            if (pilot) {
                Cell cell = Cell.of(pos, face, impact.x(), impact.y(), impact.z());
                this.hits.computeIfAbsent(cell, c -> new Agg()).add(impact);
            }
        }

        private void send(WashDrone drone, double cap, double barCap, boolean foam) {
            List<JetHit> list = new ArrayList<>();
            for (Map.Entry<Cell, Agg> entry : this.hits.entrySet()) {
                JetHit hit = entry.getValue().hit(entry.getKey(), cap, barCap);
                if (hit != null) {
                    list.add(hit);
                }
                if (list.size() >= HitFilter.MAX_PER_PACKET) {
                    break;
                }
            }
            if (!list.isEmpty() && ClientServices.PLATFORM.sendToServer(new CleanHitsC2S(drone.getId(), list))) {
                sentHits += list.size();
                sentPackets++;
            }
        }
    }

    static boolean far(Vec3 camera, double x, double y, double z) {
        return camera.distanceToSqr(x, y, z) > NEAR * NEAR;
    }

    private static void spawn(ClientLevel level, Vec3 camera, ParticleOptions options, double x, double y, double z, double vx, double vy, double vz) {
        if (!far(camera, x, y, z)) {
            level.addParticle(options, x, y, z, vx, vy, vz);
        } else if (Minecraft.getInstance().options.particles().get() != ParticleStatus.MINIMAL) {
            level.addParticle(options, true, false, x, y, z, vx, vy, vz);
        }
    }

    private static double max(double[] values) {
        double m = 0.0;
        for (double v : values) {
            m = Math.max(m, v);
        }
        return m;
    }

    private static JetSim.Contact trace(ClientLevel level, double x0, double y0, double z0, double x1, double y1, double z1) {
        Vec3 from = new Vec3(x0, y0, z0);
        Vec3 to = new Vec3(x1, y1, z1);
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        double length = from.distanceTo(to);
        double fraction = length > 1.0e-9 ? hit.getLocation().distanceTo(from) / length : 0.0;
        Direction face = hit.getDirection();
        return new JetSim.Contact(fraction, face.getStepX(), face.getStepY(), face.getStepZ(), hit);
    }

    private record Cell(long pos, int face, int u, int v) {
        static Cell of(BlockPos pos, Direction face, double x, double y, double z) {
            double lx = x - pos.getX();
            double ly = y - pos.getY();
            double lz = z - pos.getZ();
            double a;
            double b;
            switch (face.getAxis()) {
                case X -> {
                    a = lz;
                    b = ly;
                }
                case Y -> {
                    a = lx;
                    b = lz;
                }
                default -> {
                    a = lx;
                    b = ly;
                }
            }
            int u = Mth.clamp((int) Math.floor(a * CELLS), 0, (int) CELLS - 1);
            int v = Mth.clamp((int) Math.floor(b * CELLS), 0, (int) CELLS - 1);
            return new Cell(pos.asLong(), face.get3DDataValue(), u, v);
        }
    }

    private static final class Agg {
        private double water;
        private double x;
        private double y;
        private double z;
        private double bar;
        private double cos;
        private double radius;
        private boolean foam;

        void add(JetSim.Impact impact) {
            double w = impact.waterKg();
            this.water += w;
            this.x += impact.x() * w;
            this.y += impact.y() * w;
            this.z += impact.z() * w;
            this.bar += impact.impactBar() * w;
            this.cos += impact.angleCos() * w;
            this.radius = Math.max(this.radius, impact.radius());
            this.foam |= impact.foam();
        }

        JetHit hit(Cell cell, double cap, double barCap) {
            if (this.water <= 0.0 || cap <= 0.0) {
                return null;
            }
            double inv = 1.0 / this.water;
            BlockPos pos = BlockPos.of(cell.pos());
            Direction face = Direction.from3DDataValue(cell.face());
            double bar = Math.min(this.bar * inv, Math.max(0.0, barCap));
            return new JetHit(pos, face, new Vec3(this.x * inv, this.y * inv, this.z * inv), Math.min(HitFilter.MAX_RADIUS, this.radius),
                    Math.min(this.water, cap), bar, Mth.clamp(this.cos * inv, 0.0, 1.0), this.foam);
        }
    }
}
