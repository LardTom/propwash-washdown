package de.lardtom.washdown.client;

public final class ViewSwitch {
    private ViewSwitch() {
    }

    public static CameraView next(boolean goggles, boolean gogglesBefore, CameraView current, boolean key) {
        if (!goggles) {
            return CameraView.EYES;
        }
        if (!gogglesBefore) {
            return CameraView.FPV;
        }
        if (key) {
            return current == CameraView.FPV ? CameraView.EYES : CameraView.FPV;
        }
        return current;
    }

    public static boolean needsGoggles(boolean goggles, boolean key) {
        return key && !goggles;
    }
}
