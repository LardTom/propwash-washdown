package de.lardtom.washdown.water.client;

import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.water.WaterRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.Map;

public final class WaterSounds {
    public static final double JET_RANGE = 48.0;
    public static final double PUMP_RANGE = 32.0;

    private static final Map<Integer, Loop> JETS = new HashMap<>();
    private static final Map<Integer, Loop> PUMPS = new HashMap<>();

    private WaterSounds() {
    }

    public static void tick(Minecraft minecraft) {
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            JETS.clear();
            PUMPS.clear();
            return;
        }
        JETS.values().removeIf(Loop::done);
        PUMPS.values().removeIf(Loop::done);
        Vec3 camera = minecraft.gameRenderer.mainCamera().position();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof WashDrone drone) || drone.isRemoved()) {
                continue;
            }
            if (!JETS.containsKey(drone.getId()) && jetVolume(drone) > 0.01F && drone.distanceToSqr(camera) < JET_RANGE * JET_RANGE) {
                Loop loop = new Loop(WaterRegistry.jetSound(), drone, true, JET_RANGE);
                JETS.put(drone.getId(), loop);
                minecraft.getSoundManager().play(loop);
            }
            if (!PUMPS.containsKey(drone.getId()) && drone.water().attached() && pumpVolume(drone) > 0.01F) {
                Loop loop = new Loop(WaterRegistry.pumpSound(), drone, false, PUMP_RANGE);
                PUMPS.put(drone.getId(), loop);
                minecraft.getSoundManager().play(loop);
            }
        }
    }

    static float jetVolume(WashDrone drone) {
        return drone.water().attached() ? (float) Mth.clamp(drone.water().valve().bar() / 150.0, 0.0, 1.0) : 0.0F;
    }

    static float pumpVolume(WashDrone drone) {
        if (!drone.water().attached()) {
            return 0.0F;
        }
        return (float) (0.25 + 0.6 * Mth.clamp(drone.water().valve().flow() / 30.0, 0.0, 1.0));
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final WashDrone drone;
        private final boolean jet;
        private final double range;
        private final Vector3d point = new Vector3d();
        private int silent;

        Loop(SoundEvent event, WashDrone drone, boolean jet, double range) {
            super(event, SoundSource.NEUTRAL, RandomSource.create());
            this.drone = drone;
            this.jet = jet;
            this.range = range;
            this.looping = true;
            this.delay = 0;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.0F;
            this.update();
        }

        boolean done() {
            return this.isStopped();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            if (this.drone.isRemoved()) {
                this.stop();
                return;
            }
            this.update();
            if (this.volume < 0.005F) {
                if (++this.silent > 40) {
                    this.stop();
                }
            } else {
                this.silent = 0;
            }
        }

        private void update() {
            Minecraft minecraft = Minecraft.getInstance();
            float base;
            if (this.jet) {
                this.drone.water().nozzleWorld(this.point);
                base = jetVolume(this.drone);
                this.pitch = 0.75F + 0.45F * base;
            } else {
                if (!this.drone.water().attached()) {
                    this.volume = 0.0F;
                    return;
                }
                this.point.set(this.drone.water().hose().anchor());
                base = pumpVolume(this.drone);
                this.pitch = 0.85F + 0.3F * (float) Mth.clamp(this.drone.water().valve().flow() / 30.0, 0.0, 1.0);
            }
            this.x = this.point.x;
            this.y = this.point.y;
            this.z = this.point.z;
            double distance = minecraft.gameRenderer.mainCamera().position().distanceTo(new Vec3(this.x, this.y, this.z));
            float falloff = (float) Mth.clamp(1.0 - distance / this.range, 0.0, 1.0);
            this.volume = base * falloff * falloff;
        }
    }
}
