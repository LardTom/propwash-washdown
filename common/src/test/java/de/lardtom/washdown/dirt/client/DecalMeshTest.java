package de.lardtom.washdown.dirt.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.dirt.FaceCells;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DecalMeshTest {
    private static final int WALL_WIDTH = 25;
    private static final int WALL_HEIGHT = 20;

    private static DirtFace[] wall(long seed) {
        Random random = new Random(seed);
        DirtKind[] kinds = DirtKind.values();
        DirtFace[] faces = new DirtFace[WALL_WIDTH * WALL_HEIGHT];
        for (int f = 0; f < faces.length; f++) {
            DirtFace face = new DirtFace();
            boolean uniform = random.nextInt(3) == 0;
            DirtKind base = kinds[random.nextInt(kinds.length)];
            for (int i = 0; i < DirtFace.CELLS; i++) {
                if (uniform) {
                    face.set(i, base, 12);
                } else if (random.nextInt(5) > 0) {
                    face.set(i, random.nextInt(4) == 0 ? kinds[random.nextInt(kinds.length)] : base, 1 + random.nextInt(15));
                }
            }
            if (random.nextInt(6) == 0) {
                face.setFoam(1 + random.nextInt(15), 10L);
            }
            faces[f] = face;
        }
        return faces;
    }

    private static DecalMesh build(DirtFace[] faces) {
        DecalMesh.Builder builder = DecalMesh.builder(0, 0, 0);
        FaceCells cells = FaceCells.FULL[Direction.SOUTH.ordinal()];
        for (int x = 0; x < WALL_WIDTH; x++) {
            for (int y = 0; y < WALL_HEIGHT; y++) {
                builder.add(new BlockPos(x, 64 + y, 0), Direction.SOUTH, cells, faces[x * WALL_HEIGHT + y]);
            }
        }
        return builder.build();
    }

    @Test
    void wallOfFiveHundredFacesBuildsQuickly() {
        DirtFace[] faces = wall(11L);
        for (int i = 0; i < 30; i++) {
            build(faces);
        }
        int runs = 60;
        long[] nanos = new long[runs];
        DecalMesh mesh = null;
        for (int r = 0; r < runs; r++) {
            long start = System.nanoTime();
            mesh = build(faces);
            nanos[r] = System.nanoTime() - start;
        }
        Arrays.sort(nanos);
        double median = nanos[runs / 2] / 1.0e6;
        double worst = nanos[runs - 1] / 1.0e6;
        int vertices = mesh.quads() * 4;
        long bytes = (long) vertices * 36L;
        System.out.println(String.format(Locale.ROOT,
                "[Decal-Netz] 500 Flächen: %d Quads (%d Vertices, ca. %d KB je Bild), Bau Median %.3f ms, schlechtester %.3f ms",
                mesh.quads(), vertices, bytes / 1024, median, worst));
        assertEquals(WALL_WIDTH * WALL_HEIGHT, mesh.faces());
        assertTrue(mesh.quads() <= WALL_WIDTH * WALL_HEIGHT * (DirtFace.CELLS * 2));
        assertTrue(median < 25.0, "Bauzeit " + median + " ms");
    }

    private static final class CountingConsumer implements VertexConsumer {
        final float[] sink = new float[64];
        int vertices;
        int i;

        private VertexConsumer put(float value) {
            this.sink[this.i++ & 63] = value;
            return this;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            this.vertices++;
            this.put(x);
            this.put(y);
            return this.put(z);
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this.put(r);
        }

        @Override
        public VertexConsumer setColor(int color) {
            return this.put(color);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            this.put(u);
            return this.put(v);
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this.put(u);
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this.put(u);
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this.put(u);
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            this.put(x);
            this.put(y);
            return this.put(z);
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    }

    @Test
    void replayOfFiveHundredFacesPerFrame() {
        DecalMesh mesh = build(wall(11L));
        PoseStack.Pose pose = new PoseStack().last();
        Vec3 camera = new Vec3(12.0, 70.0, -4.0);
        CountingConsumer consumer = new CountingConsumer();
        for (int r = 0; r < 200; r++) {
            for (int t = 0; t < DecalMesh.TEXTURES; t++) {
                DirtRenderer.emit(pose, consumer, mesh, t, camera);
            }
        }
        int frames = 200;
        long[] nanos = new long[frames];
        for (int r = 0; r < frames; r++) {
            consumer.vertices = 0;
            long start = System.nanoTime();
            for (int t = 0; t < DecalMesh.TEXTURES; t++) {
                DirtRenderer.emit(pose, consumer, mesh, t, camera);
            }
            nanos[r] = System.nanoTime() - start;
        }
        Arrays.sort(nanos);
        double median = nanos[frames / 2] / 1.0e6;
        System.out.println(String.format(Locale.ROOT, "[Decal-Netz] Wiedergabe je Bild: %d Vertices, Median %.3f ms (ohne GPU und Puffer-Upload)",
                consumer.vertices, median));
        assertEquals(mesh.quads() * 4, consumer.vertices);
        assertTrue(median < 10.0, "Wiedergabe " + median + " ms");
    }

    @Test
    void uniformFaceBecomesOneQuadAndWindingFacesOut() {
        DirtFace face = new DirtFace();
        for (int i = 0; i < DirtFace.CELLS; i++) {
            face.set(i, DirtKind.RUST, 14);
        }
        for (Direction dir : Direction.values()) {
            DecalMesh mesh = DecalMesh.builder(0, 0, 0).add(new BlockPos(1, 2, 3), dir, FaceCells.FULL[dir.ordinal()], face).build();
            int texture = DecalMesh.texture(DirtKind.RUST, 14);
            assertEquals(1, mesh.quads(), "eine Fläche, eine Quad");
            assertEquals(1, mesh.quads(texture));
            float[] v = mesh.vertices(texture);
            float ax = v[5] - v[0];
            float ay = v[6] - v[1];
            float az = v[7] - v[2];
            float bx = v[10] - v[0];
            float by = v[11] - v[1];
            float bz = v[12] - v[2];
            float nx = ay * bz - az * by;
            float ny = az * bx - ax * bz;
            float nz = ax * by - ay * bx;
            float dot = nx * dir.getStepX() + ny * dir.getStepY() + nz * dir.getStepZ();
            assertTrue(dot > 0.0F, "Quad zeigt nach außen: " + dir);
            BlockPos out = new BlockPos(1, 2, 3).relative(dir);
            assertEquals(out.asLong(), mesh.lightPos(0), "Licht vor der Fläche");
        }
    }

    @Test
    void stairsGetCellQuadsAtTwoDepths() {
        DirtFace face = new DirtFace();
        for (int i = 0; i < DirtFace.CELLS; i++) {
            face.set(i, DirtKind.DIRT, 6);
        }
        FaceCells stairs = FaceCells.of(List.of(new AABB(0, 0, 0, 1, 0.5, 1), new AABB(0, 0.5, 0.5, 1, 1, 1)), Direction.NORTH);
        DecalMesh mesh = DecalMesh.builder(0, 0, 0).add(new BlockPos(0, 0, 0), Direction.NORTH, stairs, face).build();
        assertEquals(16, mesh.quads());
        float[] v = mesh.vertices(DecalMesh.texture(DirtKind.DIRT, 6));
        float minZ = Float.MAX_VALUE;
        float maxZ = -Float.MAX_VALUE;
        for (int q = 0; q < mesh.quads(); q++) {
            minZ = Math.min(minZ, v[q * DecalMesh.FLOATS_PER_QUAD + 2]);
            maxZ = Math.max(maxZ, v[q * DecalMesh.FLOATS_PER_QUAD + 2]);
        }
        assertEquals(-DecalMesh.DIRT_OFFSET, minZ, 1.0e-5);
        assertEquals(0.5F - DecalMesh.DIRT_OFFSET, maxZ, 1.0e-5);
    }
}
