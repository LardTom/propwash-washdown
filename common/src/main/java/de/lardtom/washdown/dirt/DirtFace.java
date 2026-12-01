package de.lardtom.washdown.dirt;

import org.jspecify.annotations.Nullable;

public final class DirtFace {
    public static final int CELLS = 16;
    public static final int SIDE = 4;
    public static final int MAX_AMOUNT = 15;
    public static final int MAX_FOAM = 15;

    private long lo;
    private long hi;
    private int foam;
    private long foamTick;
    private boolean loosened;
    private float @Nullable [] removeCarry;
    private float @Nullable [] depositCarry;
    private float foamCarry;

    public DirtFace() {
    }

    public DirtFace(long lo, long hi, int foam, long foamTick) {
        this(lo, hi, foam, foamTick, false);
    }

    public DirtFace(long lo, long hi, int foam, long foamTick, boolean loosened) {
        this.lo = lo;
        this.hi = hi;
        this.foam = clampFoam(foam);
        this.loosened = this.foam == 0 && loosened;
        this.foamTick = this.foam > 0 || this.loosened ? foamTick : 0L;
    }

    public static int index(int col, int row) {
        return row * SIDE + col;
    }

    public static int col(int index) {
        return index % SIDE;
    }

    public static int row(int index) {
        return index / SIDE;
    }

    public static int pack(DirtKind kind, int amount) {
        int a = Math.clamp(amount, 0, MAX_AMOUNT);
        return a == 0 ? 0 : kind.code() << 4 | a;
    }

    public long lo() {
        return this.lo;
    }

    public long hi() {
        return this.hi;
    }

    public int cell(int index) {
        long word = index < 8 ? this.lo : this.hi;
        return (int) (word >>> ((index & 7) * 8)) & 0xFF;
    }

    public int amount(int index) {
        return this.cell(index) & 0x0F;
    }

    public DirtKind kind(int index) {
        return DirtKind.byCode(this.cell(index) >>> 4);
    }

    public void set(int index, DirtKind kind, int amount) {
        this.setCell(index, pack(kind, amount));
        if (amount <= 0 && this.removeCarry != null) {
            this.removeCarry[index] = 0.0F;
        }
    }

    public void setCell(int index, int value) {
        int shift = (index & 7) * 8;
        long mask = 0xFFL << shift;
        long bits = ((long) (value & 0xFF)) << shift;
        if ((value & 0x0F) == 0) {
            bits = 0L;
        }
        if (index < 8) {
            this.lo = this.lo & ~mask | bits;
        } else {
            this.hi = this.hi & ~mask | bits;
        }
    }

    public void clearCells() {
        this.lo = 0L;
        this.hi = 0L;
        this.removeCarry = null;
        this.depositCarry = null;
    }

    public int foam() {
        return this.foam;
    }

    public long foamTick() {
        return this.foamTick;
    }

    public void setFoam(int level, long tick) {
        this.foam = clampFoam(level);
        this.loosened = false;
        this.foamTick = this.foam > 0 ? tick : 0L;
        if (this.foam == 0) {
            this.foamCarry = 0.0F;
        }
    }

    public boolean loosened() {
        return this.loosened;
    }

    public void loosen(long now) {
        this.foam = 0;
        this.foamCarry = 0.0F;
        this.loosened = true;
        this.foamTick = now;
    }

    public void clearLoosened() {
        if (this.loosened) {
            this.loosened = false;
            this.foamTick = 0L;
        }
    }

    public boolean dwellDone(long now, int dwellTicks) {
        return this.foam > 0 && now - this.foamTick >= dwellTicks;
    }

    public boolean activated(long now, int dwellTicks, int looseTicks) {
        return this.dwellDone(now, dwellTicks) || this.loosened && now - this.foamTick <= looseTicks;
    }

    public boolean treated() {
        return this.foam > 0 || this.loosened;
    }

    public boolean dirty() {
        return this.lo != 0L || this.hi != 0L;
    }

    public boolean empty() {
        return this.lo == 0L && this.hi == 0L && this.foam == 0 && !this.loosened;
    }

    public int total() {
        int sum = 0;
        for (int i = 0; i < CELLS; i++) {
            sum += this.amount(i);
        }
        return sum;
    }

    public int dirtyCells() {
        int count = 0;
        for (int i = 0; i < CELLS; i++) {
            if (this.amount(i) > 0) {
                count++;
            }
        }
        return count;
    }

    public @Nullable DirtKind dominant() {
        int[] sums = new int[DirtKind.values().length];
        int best = -1;
        int bestSum = 0;
        for (int i = 0; i < CELLS; i++) {
            int amount = this.amount(i);
            if (amount == 0) {
                continue;
            }
            int code = this.cell(i) >>> 4;
            if (code >= sums.length) {
                continue;
            }
            sums[code] += amount;
            if (sums[code] > bestSum) {
                bestSum = sums[code];
                best = code;
            }
        }
        return best < 0 ? null : DirtKind.byCode(best);
    }

    float[] removeCarry() {
        if (this.removeCarry == null) {
            this.removeCarry = new float[CELLS];
        }
        return this.removeCarry;
    }

    float[] depositCarry() {
        if (this.depositCarry == null) {
            this.depositCarry = new float[CELLS];
        }
        return this.depositCarry;
    }

    float foamCarry() {
        return this.foamCarry;
    }

    void foamCarry(float value) {
        this.foamCarry = value;
    }

    public void copyFrom(DirtFace other) {
        this.lo = other.lo;
        this.hi = other.hi;
        this.foam = other.foam;
        this.foamTick = other.foamTick;
        this.loosened = other.loosened;
    }

    private static int clampFoam(int level) {
        return Math.clamp(level, 0, MAX_FOAM);
    }
}
