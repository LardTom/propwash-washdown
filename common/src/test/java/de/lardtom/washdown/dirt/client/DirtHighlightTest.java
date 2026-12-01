package de.lardtom.washdown.dirt.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.dirt.FaceCells;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DirtHighlightTest {
    private record Face(BlockPos pos, Direction dir, DirtFace face) {
    }

    private static DirtHighlight.FaceSource source(List<Face> faces) {
        return sink -> {
            for (Face face : faces) {
                sink.accept(face.pos(), face.dir(), FaceCells.FULL[face.dir().ordinal()], face.face());
            }
        };
    }

    private static List<Face> wall(int width, int height, int z, Direction dir, boolean checker) {
        List<Face> out = new ArrayList<>();
        DirtKind[] kinds = DirtKind.values();
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                DirtFace face = new DirtFace();
                for (int i = 0; i < DirtFace.CELLS; i++) {
                    if (!checker || (DirtFace.col(i) + DirtFace.row(i)) % 2 == 0) {
                        face.set(i, kinds[(x + y + i) % kinds.length], 1 + i % DirtFace.MAX_AMOUNT);
                    }
                }
                out.add(new Face(new BlockPos(x - width / 2, 60 + y, z), dir, face));
            }
        }
        return out;
    }

    private static DirtFace full(DirtKind kind, int amount) {
        DirtFace face = new DirtFace();
        for (int i = 0; i < DirtFace.CELLS; i++) {
            face.set(i, kind, amount);
        }
        return face;
    }

    private static final class CountingConsumer implements VertexConsumer {
        int vertices;
        int lastColor;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            this.vertices++;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int color) {
            this.lastColor = color;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    }

    private static long allocated() {
        return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getThreadAllocatedBytes(Thread.currentThread().threadId());
    }

    @Test
    void twoThousandFacesStayCheapInBothPasses() {
        List<Face> faces = new ArrayList<>(wall(50, 20, 0, Direction.SOUTH, true));
        faces.addAll(wall(50, 20, -6, Direction.NORTH, false));
        assertEquals(2000, faces.size());
        DirtHighlight.FaceSource source = source(faces);
        for (int i = 0; i < 10; i++) {
            DirtHighlight.build(source, 0.5, 70.0, 6.0, DirtHighlight.RANGE);
        }
        int runs = 30;
        long[] build = new long[runs];
        DecalMesh mesh = null;
        for (int r = 0; r < runs; r++) {
            long start = System.nanoTime();
            mesh = DirtHighlight.build(source, 0.5, 70.0, 6.0, DirtHighlight.RANGE);
            build[r] = System.nanoTime() - start;
        }
        Arrays.sort(build);
        assertEquals(2000, mesh.faces());
        assertEquals(1000 * 8 + 1000, mesh.quads(DecalMesh.COVER), "Schachbrett 8 Rechtecke je Fläche, voll verschmutzt 1");
        PoseStack.Pose pose = new PoseStack().last();
        CountingConsumer consumer = new CountingConsumer();
        DirtHighlight.prepare(mesh, 0.5, 70.0, 6.0, 1000L);
        for (int r = 0; r < 300; r++) {
            DirtHighlight.emitHidden(pose, consumer);
            DirtHighlight.emitVisible(pose, consumer);
        }
        int frames = 200;
        long[] nanos = new long[frames];
        long before = allocated();
        for (int r = 0; r < frames; r++) {
            consumer.vertices = 0;
            long start = System.nanoTime();
            DirtHighlight.emitHidden(pose, consumer);
            DirtHighlight.emitVisible(pose, consumer);
            nanos[r] = System.nanoTime() - start;
        }
        long bytes = allocated() - before;
        Arrays.sort(nanos);
        double buildMedian = build[runs / 2] / 1.0e6;
        double median = nanos[frames / 2] / 1.0e6;
        double worst = nanos[frames - 1] / 1.0e6;
        System.out.println(String.format(Locale.ROOT,
                "[Hervorheben] 2000 Flächen (1000 Schachbrett, 1000 voll): %d Quads, Netz beim Tastendruck Median %.3f ms; je Bild beide Durchgänge "
                        + "%d Vertices, Median %.3f ms, schlechtester %.3f ms, Allokation %d Byte in %d Bildern (ohne GPU und Puffer-Upload)",
                mesh.quads(DecalMesh.COVER), buildMedian, consumer.vertices, median, worst, bytes, frames));
        assertEquals(mesh.quads(DecalMesh.COVER) * 8, consumer.vertices);
        assertTrue(median < 8.0, "Wiedergabe " + median + " ms");
        assertTrue(buildMedian < 50.0, "Netzbau " + buildMedian + " ms");
        assertTrue(bytes < 16 * 1024, "Allokation: " + bytes + " Byte in " + frames + " Bildern");
    }

    @Test
    void cellsMergeIntoRectanglesWithTheirFaceUv() {
        DirtFace face = new DirtFace();
        for (int i = 0; i < DirtFace.CELLS; i++) {
            if (DirtFace.row(i) < 2) {
                face.set(i, DirtKind.SOOT, 2);
            }
        }
        face.set(DirtFace.index(3, 3), DirtKind.RUST, 1);
        DecalMesh mesh = DirtHighlight.build(source(List.of(new Face(new BlockPos(0, 64, 0), Direction.SOUTH, face))), 0.5, 64.5, 4.0,
                DirtHighlight.RANGE);
        assertEquals(2, mesh.quads(DecalMesh.COVER), "zwei Zeilen als ein Rechteck, dazu die einzelne Zelle");
        float[] v = mesh.vertices(DecalMesh.COVER);
        float minU = 1.0F;
        float maxU = 0.0F;
        for (int c = 0; c < 4; c++) {
            minU = Math.min(minU, v[c * DecalMesh.FLOATS_PER_VERTEX + 3]);
            maxU = Math.max(maxU, v[c * DecalMesh.FLOATS_PER_VERTEX + 3]);
        }
        assertEquals(0.0F, minU);
        assertEquals(1.0F, maxU, "Schraffur läuft über die ganze Blockbreite");
        DecalMesh whole = DirtHighlight.build(source(List.of(new Face(new BlockPos(0, 64, 0), Direction.SOUTH, full(DirtKind.MOSS, 1)))), 0.5,
                64.5, 4.0, DirtHighlight.RANGE);
        assertEquals(1, whole.quads(DecalMesh.COVER), "ganze Fläche verschmutzt: eine Quad");
    }

    @Test
    void smallestRestCountsAndFoamDoesNot() {
        DirtFace rest = new DirtFace();
        rest.set(5, DirtKind.MOSS, 1);
        DirtFace foamOnly = new DirtFace();
        foamOnly.setFoam(DirtFace.MAX_FOAM, 10L);
        DirtFace foamAndRest = new DirtFace();
        foamAndRest.set(0, DirtKind.LIME, 1);
        foamAndRest.setFoam(8, 10L);
        DecalMesh mesh = DirtHighlight.build(source(List.of(new Face(new BlockPos(0, 64, 0), Direction.SOUTH, rest),
                new Face(new BlockPos(1, 64, 0), Direction.SOUTH, foamOnly), new Face(new BlockPos(2, 64, 0), Direction.SOUTH, foamAndRest))),
                1.5, 64.5, 4.0, DirtHighlight.RANGE);
        assertEquals(2, mesh.quads(DecalMesh.COVER), "eine Zelle mit Menge 1 je Fläche, Schaum allein nie");
        assertEquals(2, mesh.faces());
    }

    @Test
    void wholeSphereAroundTheCameraRegardlessOfSight() {
        DirtFace face = full(DirtKind.DIRT, 3);
        List<Face> faces = List.of(
                new Face(new BlockPos(0, 64, -62), Direction.SOUTH, face),
                new Face(new BlockPos(0, 64, -62), Direction.NORTH, face),
                new Face(new BlockPos(0, 64 + 62, 0), Direction.DOWN, face),
                new Face(new BlockPos(0, 64, -70), Direction.SOUTH, face),
                new Face(new BlockPos(46, 64, 46), Direction.WEST, face));
        DecalMesh mesh = DirtHighlight.build(source(faces), 0.5, 64.5, 0.5, DirtHighlight.RANGE);
        assertEquals(3, mesh.faces(), "vorn und abgewandt in 62 m, oben in 62 m; 70 m und 65 m schräg nicht");
    }

    @Test
    void sitsInFrontOfDirtAndFoamAndHiddenIsWeaker() {
        DecalMesh mesh = DirtHighlight.build(source(List.of(new Face(new BlockPos(3, 64, 0), Direction.SOUTH, full(DirtKind.RUST, 14)))), 3.5,
                64.5, 5.25, DirtHighlight.RANGE);
        assertEquals(1, mesh.quads(DecalMesh.COVER));
        float[] v = mesh.vertices(DecalMesh.COVER);
        for (int c = 0; c < 4; c++) {
            float z = mesh.originZ + v[c * DecalMesh.FLOATS_PER_VERTEX + 2];
            assertEquals(1.0F + DirtHighlight.SURFACE_OFFSET, z, 1.0e-4F, "vor der Wand");
        }
        assertTrue(DirtHighlight.SURFACE_OFFSET > DecalMesh.FOAM_OFFSET, "vor Schaum und Schmutz");
        PoseStack.Pose pose = new PoseStack().last();
        DirtHighlight.prepare(mesh, 3.5, 64.5, -4.0, DirtHighlight.PULSE_MS * 3L);
        CountingConsumer visible = new CountingConsumer();
        DirtHighlight.emitVisible(pose, visible);
        CountingConsumer hidden = new CountingConsumer();
        DirtHighlight.emitHidden(pose, hidden);
        assertEquals(4, visible.vertices, "keine Rückseiten-Auslese: der Tiefentest entscheidet");
        assertEquals(4, hidden.vertices);
        assertEquals(0xFF, visible.lastColor >>> 24, "sichtbar deckend");
        assertTrue((hidden.lastColor >>> 24) < 0xA0, "verdeckt schwächer: " + (hidden.lastColor >>> 24));
        assertEquals(visible.lastColor & 0xFFFFFF, hidden.lastColor & 0xFFFFFF, "dieselbe Farbe");
    }

    @Test
    void strongFirstThenFadesOutWithinFiveSeconds() {
        assertEquals(0.0F, DirtHighlight.envelope(0L));
        assertEquals(0.0F, DirtHighlight.envelope(-1L));
        assertEquals(0.0F, DirtHighlight.envelope(DirtHighlight.DURATION_MS));
        for (long t = DirtHighlight.FADE_IN_MS; t <= DirtHighlight.DURATION_MS - DirtHighlight.FADE_OUT_MS; t += 10L) {
            assertEquals(1.0F, DirtHighlight.envelope(t), "kräftig bei " + t + " ms");
        }
        float min = 1.0F;
        float max = 0.0F;
        for (long t = 0L; t < DirtHighlight.DURATION_MS; t += 10L) {
            min = Math.min(min, DirtHighlight.pulse(t));
            max = Math.max(max, DirtHighlight.pulse(t));
        }
        assertTrue(min >= 0.75F && max <= 1.0F, "leichtes Pulsieren " + min + " bis " + max);
        assertTrue(DirtHighlight.envelope(4900L) < 0.1F, "am Ende fast weg");
        assertTrue(DirtHighlight.envelope(4000L) > DirtHighlight.envelope(4600L), "blendet aus");
    }
}
