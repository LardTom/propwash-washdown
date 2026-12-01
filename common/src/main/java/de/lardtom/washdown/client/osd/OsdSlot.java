package de.lardtom.washdown.client.osd;

public record OsdSlot(boolean enabled, boolean placed, int col, int row) {
    public static final OsdSlot DEFAULT = new OsdSlot(true, false, 0, 0);

    public OsdSlot {
        col = OsdGrid.clampCol(col);
        row = OsdGrid.clampRow(row);
        if (!placed) {
            col = 0;
            row = 0;
        }
    }

    public OsdSlot withEnabled(boolean value) {
        return new OsdSlot(value, this.placed, this.col, this.row);
    }

    public OsdSlot at(int newCol, int newRow) {
        return new OsdSlot(this.enabled, true, newCol, newRow);
    }

    public boolean isDefault() {
        return this.equals(DEFAULT);
    }
}
