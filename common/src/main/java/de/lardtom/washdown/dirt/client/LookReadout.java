package de.lardtom.washdown.dirt.client;

import de.lardtom.propwash.ui.client.theme.Palette;
import de.lardtom.washdown.client.CameraView;
import de.lardtom.washdown.client.DroneCamera;
import de.lardtom.washdown.client.DroneControl;
import de.lardtom.washdown.dirt.CleaningSpeed;
import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.FaceReadout;
import de.lardtom.washdown.dirt.LevelSurface;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.rules.WashdownRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class LookReadout {
    public static final double FOOT_RANGE = 8.0;
    public static final double PILOT_RANGE = 12.0;
    private static final int OSD_WHITE = 0xFFFFFFFF;
    private static final int OSD_YELLOW = 0xFFFFBB00;
    private static final int OSD_GREEN = 0xFF4CD964;
    private static final int OSD_RED = 0xFFFF453A;
    private static final Vector3d NOZZLE = new Vector3d();
    private static final Vector3d JET = new Vector3d();
    private static final Vector3f FORWARD = new Vector3f();

    public record Line(Component text, int color) {
    }

    private static List<Line> lines = List.of();
    private static boolean pilot;
    private static FaceReadout.Reading reading = FaceReadout.NONE;
    private static @Nullable BlockHitResult target;

    private LookReadout() {
    }

    public static void tick(Minecraft minecraft, @Nullable ClientLevel level) {
        if (level == null || minecraft.player == null) {
            clear();
            return;
        }
        WashDrone drone = DroneControl.linked();
        pilot = drone != null;
        BlockHitResult hit = drone != null ? pilotTarget(minecraft, level, drone) : clip(level, minecraft.player, minecraft.player.getEyePosition(),
                minecraft.player.getViewVector(1.0F), FOOT_RANGE);
        target = hit;
        if (hit == null) {
            clear();
            return;
        }
        BlockPos pos = hit.getBlockPos();
        Direction dir = hit.getDirection();
        DirtFace face = ClientDirt.face(pos, dir);
        if (face == null) {
            clear();
            return;
        }
        CleaningSpeed speed = WashdownRules.cleaningSpeed(level);
        reading = FaceReadout.read(face, new LevelSurface(level).cells(pos, dir).validCount(), level.getGameTime(), speed);
        lines = reading.empty() ? List.of() : lines(reading, pilot);
    }

    private static void clear() {
        lines = List.of();
        reading = FaceReadout.NONE;
    }

    private static @Nullable BlockHitResult pilotTarget(Minecraft minecraft, ClientLevel level, WashDrone drone) {
        drone.water().nozzleWorld(NOZZLE);
        drone.water().jetDirection(drone.orientation(), JET);
        BlockHitResult lance = clip(level, drone, new Vec3(NOZZLE.x, NOZZLE.y, NOZZLE.z), new Vec3(JET.x, JET.y, JET.z), PILOT_RANGE);
        if (lance != null) {
            return lance;
        }
        if (DroneControl.view() == CameraView.FPV) {
            DroneCamera.Fpv fpv = DroneCamera.fpv(drone, 1.0F);
            FORWARD.set(0.0F, 0.0F, -1.0F).rotate(fpv.rotation());
            return clip(level, drone, fpv.position(), new Vec3(FORWARD.x, FORWARD.y, FORWARD.z), PILOT_RANGE);
        }
        return clip(level, minecraft.player, minecraft.player.getEyePosition(), minecraft.player.getViewVector(1.0F), PILOT_RANGE);
    }

    private static @Nullable BlockHitResult clip(ClientLevel level, Entity source, Vec3 from, Vec3 direction, double range) {
        double length = direction.length();
        if (!(length > 1.0e-6) || !Double.isFinite(from.x) || !Double.isFinite(from.y) || !Double.isFinite(from.z)) {
            return null;
        }
        Vec3 to = from.add(direction.scale(range / length));
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    static List<Line> lines(FaceReadout.Reading reading, boolean osd) {
        int white = osd ? OSD_WHITE : Palette.TEXT;
        int accent = osd ? OSD_YELLOW : Palette.ACCENT;
        int good = osd ? OSD_GREEN : Palette.SUCCESS;
        int warn = osd ? OSD_RED : Palette.WARNING;
        List<Line> out = new ArrayList<>(4);
        switch (reading.foam()) {
            case DWELL -> out.add(new Line(Component.translatable("washdown.look.dwell", reading.progress(), FaceReadout.clock(reading.remainingTicks())),
                    accent));
            case READY -> {
                out.add(new Line(Component.translatable("washdown.look.ready"), good));
                if (reading.drySoon()) {
                    out.add(new Line(Component.translatable("washdown.look.drying", FaceReadout.clock(reading.dryTicks())), warn));
                }
            }
            case LOOSE -> out.add(new Line(Component.translatable("washdown.look.loose", FaceReadout.clock(reading.remainingTicks())), good));
            case NONE -> {
            }
        }
        for (FaceReadout.Share share : reading.dirt()) {
            out.add(new Line(Component.translatable("washdown.look.dirt", Component.translatable("washdown.look.kind." + share.kind().id()), share.percent(),
                    FaceReadout.bar(share.percent()), Component.translatable("washdown.look.method." + FaceReadout.method(share.kind()).id())), white));
        }
        return out;
    }

    public static List<Line> lines() {
        return lines;
    }

    public static FaceReadout.Reading reading() {
        return reading;
    }

    public static @Nullable BlockHitResult target() {
        return target;
    }

    public static boolean pilot() {
        return pilot;
    }
}
