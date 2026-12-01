package de.lardtom.washdown.client.osd;

public record OsdGrid(int width, int height) {
    public static final int COLS = 30;
    public static final int ROWS = 16;

    public OsdGrid {
        width = Math.max(1, width);
        height = Math.max(1, height);
    }

    public float cellWidth() {
        return this.width / (float) COLS;
    }

    public float cellHeight() {
        return this.height / (float) ROWS;
    }

    public int cellLeft(int col) {
        return Math.round(clampCol(col) * this.cellWidth());
    }

    public int cellTop(int row) {
        return Math.round(clampRow(row) * this.cellHeight());
    }

    public int nearestCol(double x) {
        return Double.isFinite(x) ? clampCol((int) Math.round(x / this.cellWidth())) : 0;
    }

    public int nearestRow(double y) {
        return Double.isFinite(y) ? clampRow((int) Math.round(y / this.cellHeight())) : 0;
    }

    public int clampX(int x, int boxWidth) {
        return boxWidth >= this.width ? 0 : Math.clamp(x, 0, this.width - boxWidth);
    }

    public int clampY(int y, int boxHeight) {
        return boxHeight >= this.height ? 0 : Math.clamp(y, 0, this.height - boxHeight);
    }

    public int boxX(int col, int anchorOffset, int boxWidth) {
        return this.clampX(this.cellLeft(col) - anchorOffset, boxWidth);
    }

    public int boxY(int row, int boxHeight) {
        float center = (clampRow(row) + 0.5F) * this.cellHeight();
        return this.clampY(Math.round(center - Math.min(boxHeight, this.cellHeight()) * 0.5F), boxHeight);
    }

    public int colForBox(double boxX, int anchorOffset) {
        return this.nearestCol(boxX + anchorOffset);
    }

    public int rowForBox(double boxY, int boxHeight) {
        if (!Double.isFinite(boxY)) {
            return 0;
        }
        double center = boxY + Math.min(boxHeight, this.cellHeight()) * 0.5;
        return clampRow((int) Math.round(center / this.cellHeight() - 0.5));
    }

    public static int clampCol(int col) {
        return Math.clamp(col, 0, COLS - 1);
    }

    public static int clampRow(int row) {
        return Math.clamp(row, 0, ROWS - 1);
    }
}
