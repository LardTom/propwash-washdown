package de.lardtom.washdown.client.render;

import de.lardtom.washdown.water.client.JetStream;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.joml.Quaternionf;

public class DroneRenderState extends EntityRenderState {
    public static final int MAX_ROTORS = 16;
    public static final int MAX_HOSE = 32;

    public final Quaternionf orientation = new Quaternionf();
    public final ItemStackRenderState body = new ItemStackRenderState();
    public final ItemStackRenderState lance = new ItemStackRenderState();
    public final ItemStackRenderState[] rotors = new ItemStackRenderState[MAX_ROTORS];
    public final JetStream.Shape jet = new JetStream.Shape();
    public final float[] rotorX = new float[MAX_ROTORS];
    public final float[] rotorY = new float[MAX_ROTORS];
    public final float[] rotorZ = new float[MAX_ROTORS];
    public final float[] rotorAngle = new float[MAX_ROTORS];
    public final float[] hoseX = new float[MAX_HOSE];
    public final float[] hoseY = new float[MAX_HOSE];
    public final float[] hoseZ = new float[MAX_HOSE];
    public final int[] hoseLight = new int[MAX_HOSE];
    public int hoseNodes;
    public int rotorCount;
    public float comHeight;
    public boolean ownFpv;
    public float lancePivotY;
    public float lancePivotZ;
    public float lanceAngle;

    public DroneRenderState() {
        for (int i = 0; i < MAX_ROTORS; i++) {
            this.rotors[i] = new ItemStackRenderState();
        }
    }
}
