package de.lardtom.washdown.client;

import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.drone.WashDrone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

public final class DroneSounds {
    private static final double RANGE = 128.0;
    private static final SoundEvent ROTOR = SoundEvent.createVariableRangeEvent(Washdown.id("drone.rotor"));
    private static final SoundEvent ARM = SoundEvent.createVariableRangeEvent(Identifier.parse("propwash:beep.arm"));
    private static final SoundEvent DISARM = SoundEvent.createVariableRangeEvent(Identifier.parse("propwash:beep.disarm"));
    private static final SoundEvent LOW_BATTERY = SoundEvent.createVariableRangeEvent(Identifier.parse("propwash:beep.low_battery"));
    private static final Map<Integer, RotorSound> ROTORS = new HashMap<>();
    private static boolean lastArmed;
    private static int lowBatteryTicks;
    private static WashDrone lastDrone;

    private DroneSounds() {
    }

    public static void tick(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            ROTORS.clear();
            lastDrone = null;
            return;
        }
        ROTORS.values().removeIf(sound -> sound.isStopped() || sound.started && !minecraft.getSoundManager().isActive(sound));
        for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof WashDrone drone && !ROTORS.containsKey(drone.getId())
                    && drone.distanceToSqr(minecraft.gameRenderer.mainCamera().position()) < RANGE * RANGE && loudness(drone) > 0.01F) {
                RotorSound sound = new RotorSound(drone);
                ROTORS.put(drone.getId(), sound);
                minecraft.getSoundManager().play(sound);
                sound.started = true;
            }
        }
        WashDrone drone = DroneControl.linked();
        if (drone != null) {
            if (drone == lastDrone && drone.armed() != lastArmed) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(drone.armed() ? ARM : DISARM, 1.0F, 0.6F));
            }
            if (drone.armed() && drone.battery() < 0.2F) {
                if (++lowBatteryTicks >= 40) {
                    lowBatteryTicks = 0;
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(LOW_BATTERY, 1.0F, 0.5F));
                }
            } else {
                lowBatteryTicks = 0;
            }
            lastArmed = drone.armed();
        }
        lastDrone = drone;
    }

    static float loudness(WashDrone drone) {
        float sum = 0.0F;
        int count = drone.rotorCount();
        for (int i = 0; i < count; i++) {
            sum += drone.rotorSpeed(i);
        }
        return count == 0 ? 0.0F : sum / count;
    }

    private static final class RotorSound extends AbstractTickableSoundInstance {
        private final WashDrone drone;
        private boolean started;

        RotorSound(WashDrone drone) {
            super(ROTOR, SoundSource.NEUTRAL, RandomSource.create());
            this.drone = drone;
            this.looping = true;
            this.delay = 0;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.0F;
            this.update();
        }

        @Override
        public void tick() {
            if (this.drone.isRemoved()) {
                this.stop();
                return;
            }
            this.update();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        private void update() {
            Minecraft minecraft = Minecraft.getInstance();
            Vec3 center = this.drone.position().add(0.0, this.drone.comHeight(), 0.0);
            this.x = center.x;
            this.y = center.y;
            this.z = center.z;
            float speed = loudness(this.drone);
            double distance = minecraft.gameRenderer.mainCamera().position().distanceTo(center);
            float falloff = (float) Mth.clamp(1.0 - distance / RANGE, 0.0, 1.0);
            falloff *= falloff;
            this.volume = Mth.clamp(speed * 1.5F, 0.0F, 1.0F) * falloff;
            this.pitch = 0.5F + speed * 0.7F;
        }
    }
}
