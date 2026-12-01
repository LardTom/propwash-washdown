package de.lardtom.washdown.client;

import de.lardtom.washdown.remote.FpvGoggles;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewSwitchTest {
    @Test
    void withoutGogglesAlwaysLineOfSight() {
        for (CameraView current : CameraView.values()) {
            for (boolean before : new boolean[]{false, true}) {
                assertEquals(CameraView.EYES, ViewSwitch.next(false, before, current, false));
                assertEquals(CameraView.EYES, ViewSwitch.next(false, before, current, true));
            }
        }
    }

    @Test
    void keyWithoutGogglesAsksForGoggles() {
        assertTrue(ViewSwitch.needsGoggles(false, true));
        assertFalse(ViewSwitch.needsGoggles(false, false));
        assertFalse(ViewSwitch.needsGoggles(true, true));
    }

    @Test
    void puttingGogglesOnStartsInFpv() {
        assertEquals(CameraView.FPV, ViewSwitch.next(true, false, CameraView.EYES, false));
        assertEquals(CameraView.FPV, ViewSwitch.next(true, false, CameraView.EYES, true));
    }

    @Test
    void keyTogglesFpvAndSightWithGoggles() {
        assertEquals(CameraView.EYES, ViewSwitch.next(true, true, CameraView.FPV, true));
        assertEquals(CameraView.FPV, ViewSwitch.next(true, true, CameraView.EYES, true));
        CameraView view = CameraView.FPV;
        for (int i = 0; i < 6; i++) {
            view = ViewSwitch.next(true, true, view, true);
        }
        assertEquals(CameraView.FPV, view);
    }

    @Test
    void withoutKeyViewStays() {
        assertEquals(CameraView.FPV, ViewSwitch.next(true, true, CameraView.FPV, false));
        assertEquals(CameraView.EYES, ViewSwitch.next(true, true, CameraView.EYES, false));
    }

    @Test
    void takingGogglesOffReturnsToSightAndBackToFpv() {
        CameraView view = ViewSwitch.next(true, true, CameraView.FPV, false);
        view = ViewSwitch.next(false, true, view, false);
        assertEquals(CameraView.EYES, view);
        assertEquals(CameraView.FPV, ViewSwitch.next(true, false, view, false));
    }

    @Test
    void onlyPropwashGogglesCount() {
        assertTrue(FpvGoggles.goggles(Identifier.fromNamespaceAndPath("propwash", "goggles_analog")));
        assertTrue(FpvGoggles.goggles(Identifier.fromNamespaceAndPath("propwash", "goggles_digital")));
        assertTrue(FpvGoggles.goggles(Identifier.fromNamespaceAndPath("propwash", "goggles_creative")));
        assertFalse(FpvGoggles.goggles(Identifier.fromNamespaceAndPath("minecraft", "leather_helmet")));
        assertFalse(FpvGoggles.goggles(Identifier.fromNamespaceAndPath("propwash", "remote")));
        assertFalse(FpvGoggles.goggles(Identifier.fromNamespaceAndPath("washdown", "goggles_analog")));
    }
}
