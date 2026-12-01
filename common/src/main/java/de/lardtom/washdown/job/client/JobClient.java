package de.lardtom.washdown.job.client;

import de.lardtom.washdown.job.net.JobActionC2S;
import de.lardtom.washdown.job.net.JobDataS2C;
import de.lardtom.washdown.job.net.JobHudS2C;
import de.lardtom.washdown.platform.ClientServices;
import net.minecraft.client.Minecraft;

public final class JobClient {
    public static final int ENDED_TICKS = 200;
    public static final int STALE_TICKS = 100;

    private static JobHudS2C hud = JobHudS2C.CLEAR;
    private static int age;

    private JobClient() {
    }

    public static void onHud(JobHudS2C payload) {
        hud = payload;
        age = 0;
    }

    public static void onData(JobDataS2C payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.screen() instanceof JobScreen screen) {
            screen.update(payload);
        } else if (payload.mode() != JobDataS2C.REFRESH) {
            minecraft.gui.setScreen(new JobScreen(payload));
        }
    }

    public static void tick(Minecraft minecraft) {
        age++;
        if (minecraft.level == null || hud.phase() == JobHudS2C.ENDED && age > ENDED_TICKS
                || (hud.phase() == JobHudS2C.RUNNING || hud.phase() == JobHudS2C.COUNTDOWN) && age > STALE_TICKS) {
            hud = JobHudS2C.CLEAR;
        }
    }

    public static JobHudS2C hud() {
        return hud;
    }

    public static int age() {
        return age;
    }

    public static void send(int action, String name) {
        ClientServices.PLATFORM.sendToServer(new JobActionC2S(action, name == null ? "" : name));
    }
}
