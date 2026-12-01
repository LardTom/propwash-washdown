package de.lardtom.washdown.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DroneStateTest {
    @Test
    void sprayBitsAndLanceSurviveTheWire() {
        int flags = DroneState.ARMED | DroneState.SPRAY | DroneState.SPRAY_HIGH | DroneState.FOAM;
        DroneState state = new DroneState(7, 1.5, 70.25, -3.0, 0.1F, 0.0F, -0.2F, 0.0F, 0.0F, 0.0F, 1.0F, new byte[]{10, 20, 30, 40, 50, 60}, flags, 1,
                0.8F, -27.5F);
        ByteBuf buf = Unpooled.buffer();
        state.write(buf);
        DroneState back = DroneState.read(buf);
        assertTrue(back.has(DroneState.SPRAY) && back.has(DroneState.SPRAY_HIGH) && back.has(DroneState.FOAM) && back.has(DroneState.ARMED));
        assertFalse(back.has(DroneState.SENSORS_OFF));
        assertEquals(-27.5F, back.lance(), 1.0e-6F);
        assertEquals(0.5F, back.withBattery(0.5F).battery());
        assertEquals(-27.5F, back.withBattery(0.5F).lance());
        assertFalse(new DroneState(7, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, new byte[0], 0, 0, 1.0F, Float.NaN).finite());
    }
}
