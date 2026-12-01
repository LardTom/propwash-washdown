package de.lardtom.washdown.dirt.client;

import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.dirt.FaceAxes;
import de.lardtom.washdown.dirt.FaceCells;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.Arrays;

public final class DecalMesh {
    public static final int KINDS = DirtKind.values().length;
    public static final int FOAM = KINDS * DirtKind.STAGES;
    public static final int TEXTURES = FOAM + 1;
    public static final int FLOATS_PER_VERTEX = 5;
    public static final int FLOATS_PER_QUAD = FLOATS_PER_VERTEX * 4;
    public static final float DIRT_OFFSET = 0.005F;
    public static final float FOAM_OFFSET = 0.009F;
    public static final int COVER = 0;
    public static final int TILE_BLOCKS = 8;
    private static final Direction[] DIRECTIONS = Direction.values();

    public final int originX;
    public final int originY;
    public final int originZ;
    final float[][] vertices;
    final int[][] quadFace;
    final int[] quadCount;
    final long[] facePos;
    final byte[] faceDir;
    final byte[] faceFoam;
    final int[] faceLight;
    final int faces;
    final int quads;

    private DecalMesh(Builder builder) {
        this.originX = builder.originX;
        this.originY = builder.originY;
        this.originZ = builder.originZ;
        this.vertices = new float[TEXTURES][];
        this.quadFace = new int[TEXTURES][];
        this.quadCount = new int[TEXTURES];
        int total = 0;
        for (int t = 0; t < TEXTURES; t++) {
            int count = builder.quadCount[t];
            this.quadCount[t] = count;
            this.vertices[t] = count == 0 ? new float[0] : Arrays.copyOf(builder.vertices[t], count * FLOATS_PER_QUAD);
            this.quadFace[t] = count == 0 ? new int[0] : Arrays.copyOf(builder.quadFace[t], count);
            total += count;
        }
        this.faces = builder.faces;
        this.facePos = Arrays.copyOf(builder.facePos, builder.faces);
        this.faceDir = Arrays.copyOf(builder.faceDir, builder.faces);
        this.faceFoam = Arrays.copyOf(builder.faceFoam, builder.faces);
        this.faceLight = new int[builder.faces];
        this.quads = total;
    }

    public static int texture(DirtKind kind, int amount) {
        return kind.code() * DirtKind.STAGES + DirtKind.stage(amount);
    }

    public static DirtKind textureKind(int texture) {
        return DirtKind.byCode(texture / DirtKind.STAGES);
    }

    public static int textureStage(int texture) {
        return texture % DirtKind.STAGES;
    }

    public int quads() {
        return this.quads;
    }

    public int quads(int texture) {
        return this.quadCount[texture];
    }

    public int faces() {
        return this.faces;
    }

    public long lightPos(int face) {
        return this.facePos[face];
    }

    public Direction direction(int face) {
        return DIRECTIONS[this.faceDir[face]];
    }

    public int foam(int face) {
        return this.faceFoam[face];
    }

    public int light(int face) {
        return this.faceLight[face];
    }

    public void setLight(int face, int light) {
        this.faceLight[face] = light;
    }

    public float[] vertices(int texture) {
        return this.vertices[texture];
    }

    public int quadFace(int texture, int quad) {
        return this.quadFace[texture][quad];
    }

    public static Builder builder(int originX, int originY, int originZ) {
        return new Builder(originX, originY, originZ);
    }

    public static final class Builder {
        private final int originX;
        private final int originY;
        private final int originZ;
        private final float[][] vertices = new float[TEXTURES][];
        private final int[][] quadFace = new int[TEXTURES][];
        private final int[] quadCount = new int[TEXTURES];
        private long[] facePos = new long[64];
        private byte[] faceDir = new byte[64];
        private byte[] faceFoam = new byte[64];
        private int faces;
        private final float[] corner = new float[3];

        private Builder(int originX, int originY, int originZ) {
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
        }

        public Builder add(BlockPos pos, Direction dir, FaceCells cells, DirtFace face) {
            if (!cells.any() || face.empty()) {
                return this;
            }
            int slot = this.faceSlot(pos, dir, cells, face);
            int first = -1;
            boolean uniform = cells.flatAndFull();
            for (int i = 0; i < DirtFace.CELLS && uniform; i++) {
                int amount = face.amount(i);
                int tex = amount == 0 ? -1 : texture(face.kind(i), amount);
                if (i == 0) {
                    first = tex;
                } else if (tex != first) {
                    uniform = false;
                }
            }
            if (uniform && first >= 0) {
                this.quad(first, slot, pos, dir, cells.depth(0), 0.0F, 1.0F, 0.0F, 1.0F, DIRT_OFFSET, true);
            } else if (!uniform) {
                for (int i = 0; i < DirtFace.CELLS; i++) {
                    int amount = face.amount(i);
                    if (amount == 0 || !cells.valid(i)) {
                        continue;
                    }
                    this.quad(texture(face.kind(i), amount), slot, pos, dir, cells.depth(i), cells.u0(i), cells.u1(i), cells.v0(i), cells.v1(i),
                            DIRT_OFFSET, true);
                }
            }
            if (face.foam() > 0) {
                if (cells.flatAndFull()) {
                    this.quad(FOAM, slot, pos, dir, cells.depth(0), 0.0F, 1.0F, 0.0F, 1.0F, FOAM_OFFSET, true);
                } else {
                    for (int i = 0; i < DirtFace.CELLS; i++) {
                        if (cells.valid(i)) {
                            this.quad(FOAM, slot, pos, dir, cells.depth(i), cells.u0(i), cells.u1(i), cells.v0(i), cells.v1(i), FOAM_OFFSET, true);
                        }
                    }
                }
            }
            return this;
        }

        public Builder coverage(BlockPos pos, Direction dir, FaceCells cells, DirtFace face, float offset) {
            if (!cells.any() || face.empty()) {
                return this;
            }
            int mask = 0;
            for (int i = 0; i < DirtFace.CELLS; i++) {
                if (face.amount(i) > 0 && cells.valid(i)) {
                    mask |= 1 << i;
                }
            }
            if (mask == 0) {
                return this;
            }
            int slot = this.faceSlot(pos, dir, cells, face);
            if (!cells.flatAndFull()) {
                for (int i = 0; i < DirtFace.CELLS; i++) {
                    if ((mask & 1 << i) != 0) {
                        this.quad(COVER, slot, pos, dir, cells.depth(i), cells.u0(i), cells.u1(i), cells.v0(i), cells.v1(i), offset, false);
                    }
                }
                return this;
            }
            float depth = cells.depth(0);
            float side = DirtFace.SIDE;
            int left = mask;
            while (left != 0) {
                int start = Integer.numberOfTrailingZeros(left);
                int col = DirtFace.col(start);
                int row = DirtFace.row(start);
                int cols = 1;
                while (col + cols < DirtFace.SIDE && (left & 1 << DirtFace.index(col + cols, row)) != 0) {
                    cols++;
                }
                int rows = 1;
                while (row + rows < DirtFace.SIDE && spanSet(left, col, cols, row + rows)) {
                    rows++;
                }
                for (int r = row; r < row + rows; r++) {
                    for (int c = col; c < col + cols; c++) {
                        left &= ~(1 << DirtFace.index(c, r));
                    }
                }
                this.quad(COVER, slot, pos, dir, depth, col / side, (col + cols) / side, row / side, (row + rows) / side, offset, false);
            }
            return this;
        }

        private static boolean spanSet(int mask, int col, int cols, int row) {
            for (int c = col; c < col + cols; c++) {
                if ((mask & 1 << DirtFace.index(c, row)) == 0) {
                    return false;
                }
            }
            return true;
        }

        private int faceSlot(BlockPos pos, Direction dir, FaceCells cells, DirtFace face) {
            if (this.faces == this.facePos.length) {
                int size = this.faces * 2;
                this.facePos = Arrays.copyOf(this.facePos, size);
                this.faceDir = Arrays.copyOf(this.faceDir, size);
                this.faceFoam = Arrays.copyOf(this.faceFoam, size);
            }
            boolean outside = false;
            for (int i = 0; i < DirtFace.CELLS; i++) {
                if (cells.atBoundary(i, dir)) {
                    outside = true;
                    break;
                }
            }
            BlockPos light = outside ? pos.relative(dir) : pos;
            this.facePos[this.faces] = light.asLong();
            this.faceDir[this.faces] = (byte) dir.ordinal();
            this.faceFoam[this.faces] = (byte) face.foam();
            return this.faces++;
        }

        private void quad(int texture, int slot, BlockPos pos, Direction dir, float depth, float u0, float u1, float v0, float v1, float offset, boolean world) {
            int count = this.quadCount[texture];
            float[] data = this.vertices[texture];
            if (data == null) {
                data = new float[FLOATS_PER_QUAD * 16];
                this.vertices[texture] = data;
                this.quadFace[texture] = new int[16];
            } else if ((count + 1) * FLOATS_PER_QUAD > data.length) {
                data = Arrays.copyOf(data, data.length * 2);
                this.vertices[texture] = data;
                this.quadFace[texture] = Arrays.copyOf(this.quadFace[texture], this.quadFace[texture].length * 2);
            }
            this.quadFace[texture][count] = slot;
            Direction.Axis axis = dir.getAxis();
            Direction.Axis uAxis = FaceAxes.uAxis(dir);
            Direction.Axis vAxis = FaceAxes.vAxis(dir);
            float along = FaceAxes.blockAlong(pos, dir) - axis.choose(this.originX, this.originY, this.originZ) + depth
                    + (FaceAxes.positive(dir) ? offset : -offset);
            float baseU = FaceAxes.blockU(pos, dir) - uAxis.choose(this.originX, this.originY, this.originZ);
            float baseV = FaceAxes.blockV(pos, dir) - vAxis.choose(this.originX, this.originY, this.originZ);
            boolean flipV = FaceAxes.vertical(dir);
            boolean reverse = reversed(dir);
            int tile = world ? TILE_BLOCKS : 1;
            float tileU = Math.floorMod(FaceAxes.blockU(pos, dir), tile);
            float tileV = Math.floorMod(FaceAxes.blockV(pos, dir), tile);
            int base = count * FLOATS_PER_QUAD;
            float[] us = reverse ? new float[]{u0, u0, u1, u1} : new float[]{u0, u1, u1, u0};
            float[] vs = reverse ? new float[]{v0, v1, v1, v0} : new float[]{v0, v0, v1, v1};
            for (int k = 0; k < 4; k++) {
                this.corner[axis.ordinal()] = along;
                this.corner[uAxis.ordinal()] = baseU + us[k];
                this.corner[vAxis.ordinal()] = baseV + vs[k];
                int o = base + k * FLOATS_PER_VERTEX;
                data[o] = this.corner[0];
                data[o + 1] = this.corner[1];
                data[o + 2] = this.corner[2];
                float tu = (tileU + us[k]) / tile;
                float tv = (tileV + vs[k]) / tile;
                data[o + 3] = tu;
                data[o + 4] = flipV ? 1.0F - tv : tv;
            }
            this.quadCount[texture] = count + 1;
        }

        public DecalMesh build() {
            return new DecalMesh(this);
        }
    }

    static boolean reversed(Direction dir) {
        int[] u = unit(FaceAxes.uAxis(dir));
        int[] v = unit(FaceAxes.vAxis(dir));
        int cx = u[1] * v[2] - u[2] * v[1];
        int cy = u[2] * v[0] - u[0] * v[2];
        int cz = u[0] * v[1] - u[1] * v[0];
        return cx * dir.getStepX() + cy * dir.getStepY() + cz * dir.getStepZ() < 0;
    }

    private static int[] unit(Direction.Axis axis) {
        int[] out = new int[3];
        out[axis.ordinal()] = 1;
        return out;
    }
}
