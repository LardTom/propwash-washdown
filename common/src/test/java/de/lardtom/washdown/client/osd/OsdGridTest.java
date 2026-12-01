package de.lardtom.washdown.client.osd;

import de.lardtom.washdown.client.config.ClientConfig;
import de.lardtom.washdown.client.hud.HudLayout;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OsdGridTest {
    private static final int[][] SCREENS = {{427, 240}, {480, 270}, {640, 360}, {960, 540}, {1920, 1080}, {320, 240}};

    @Test
    void cellsMatchPropwashGrid() {
        OsdGrid grid = new OsdGrid(480, 270);
        assertEquals(16.0F, grid.cellWidth());
        assertEquals(16.875F, grid.cellHeight());
        assertEquals(0, grid.cellLeft(0));
        assertEquals(240, grid.cellLeft(15), "Spalte 15 ist die Bildmitte");
        assertEquals(464, grid.cellLeft(29));
        assertEquals(135, grid.cellTop(8), "Zeile 8 beginnt in der Bildmitte");
        assertEquals(253, grid.cellTop(15));
        assertEquals(464, grid.cellLeft(40), "Spalte außerhalb wird geklemmt");
        assertEquals(0, grid.cellTop(-3));
    }

    @Test
    void cellsAndPixelsConvertBothWays() {
        for (int[] size : SCREENS) {
            OsdGrid grid = new OsdGrid(size[0], size[1]);
            for (int col = 0; col < OsdGrid.COLS; col++) {
                assertEquals(col, grid.nearestCol(grid.cellLeft(col)), size[0] + " Spalte " + col);
                assertEquals(col, grid.nearestCol(grid.cellLeft(col) + grid.cellWidth() * 0.4), size[0] + " Spalte " + col + " knapp rechts");
            }
            for (int row = 0; row < OsdGrid.ROWS; row++) {
                assertEquals(row, grid.nearestRow(grid.cellTop(row)), size[1] + " Zeile " + row);
                assertEquals(row, grid.nearestRow(grid.cellTop(row) - grid.cellHeight() * 0.4), size[1] + " Zeile " + row + " knapp darüber");
            }
            assertEquals(0, grid.nearestCol(-500.0));
            assertEquals(OsdGrid.COLS - 1, grid.nearestCol(size[0] * 3.0));
            assertEquals(OsdGrid.ROWS - 1, grid.nearestRow(size[1] + 100.0));
            assertEquals(0, grid.nearestCol(Double.NaN));
        }
    }

    @Test
    void boxesSitWithTheirAnchorOnTheGridAndStayOnScreen() {
        OsdGrid grid = new OsdGrid(480, 270);
        assertEquals(240 - 50, grid.boxX(15, 50, 100), "Spalte 15: Mitte der Box auf der Bildmitte");
        assertEquals(380, grid.boxX(29, 50, 100), "rechter Rand: Box endet am Bildrand");
        assertEquals(0, grid.boxX(0, 50, 100), "linker Rand");
        assertEquals(0, grid.boxX(15, 300, 600), "breiter als das Bild: links bündig");
        assertEquals(Math.round(2.5F * 16.875F - 4.5F), grid.boxY(2, 9), "kleine Box mittig in der Zeile");
        assertEquals(Math.round(13.5F * 16.875F - 16.875F * 0.5F), grid.boxY(13, 30), "hohe Box beginnt eine halbe Zeile über der Zeilenmitte");
        assertEquals(240, grid.boxY(15, 30), "unterer Rand");
        for (int[] size : SCREENS) {
            OsdGrid g = new OsdGrid(size[0], size[1]);
            for (int col = 0; col < OsdGrid.COLS; col++) {
                for (int row = 0; row < OsdGrid.ROWS; row++) {
                    for (int[] box : new int[][]{{100, 9}, {216, 30}, {52, 21}, {261, 24}}) {
                        int off = box[0] / 2;
                        int x = g.boxX(col, off, box[0]);
                        int y = g.boxY(row, box[1]);
                        assertTrue(x >= 0 && x + box[0] <= size[0] && y >= 0 && y + box[1] <= size[1], size[0] + "x" + size[1] + " " + col + "/" + row);
                        boolean freeX = x == g.cellLeft(col) - off;
                        boolean freeY = y == Math.round((row + 0.5F) * g.cellHeight() - Math.min(box[1], g.cellHeight()) * 0.5F);
                        if (freeX) {
                            assertEquals(col, g.colForBox(x, off), size[0] + " Spalte " + col + " zurückgerechnet");
                        }
                        if (freeY) {
                            assertEquals(row, g.rowForBox(y, box[1]), size[1] + " Zeile " + row + " zurückgerechnet");
                        }
                    }
                }
            }
        }
    }

    @Test
    void everyDefaultPlaceIsAGridCell() {
        for (int[] size : SCREENS) {
            OsdGrid grid = new OsdGrid(size[0], size[1]);
            for (OsdPart part : OsdPart.values()) {
                int h = HudLayout.reserved(part);
                int w = 120;
                int off = HudLayout.anchorOffset(part, w);
                int x = grid.boxX(part.defaultCol(), off, w);
                int y = grid.boxY(part.defaultRow(), h);
                assertEquals(part.defaultCol(), grid.colForBox(x, off), part.id() + " " + size[0]);
                assertEquals(part.defaultRow(), grid.rowForBox(y, h), part.id() + " " + size[1]);
            }
        }
    }

    @Test
    void lookReadoutFloorFollowsTheBottomElements() {
        int height = 270;
        OsdGrid grid = new OsdGrid(480, height);
        ClientConfig config = ClientConfig.defaults();
        int job = grid.boxY(OsdPart.JOB.defaultRow(), HudLayout.BAND_HEIGHT);
        int water = grid.boxY(OsdPart.WATER.defaultRow(), HudLayout.BAND_HEIGHT);
        assertEquals(job, HudLayout.floor(config, grid, height), "Oberkante der Auftragszeile");
        config.toggle(OsdPart.JOB);
        assertEquals(water, HudLayout.floor(config, grid, height), "ohne Auftragszeile: Wasserzeile");
        config.toggle(OsdPart.JOB);
        config.move(OsdPart.JOB, 0, 0);
        assertEquals(water, HudLayout.floor(config, grid, height), "Auftragszeile oben zählt nicht");
        config.move(OsdPart.WATER, 3, 9);
        assertEquals(grid.boxY(9, HudLayout.BAND_HEIGHT), HudLayout.floor(config, grid, height), "verschobene Wasserzeile unter der Mitte");
        for (OsdPart part : new OsdPart[]{OsdPart.WATER, OsdPart.DIST, OsdPart.FLIGHT}) {
            config.toggle(part);
        }
        config.toggle(OsdPart.JOB);
        assertEquals(Integer.MAX_VALUE, HudLayout.floor(config, grid, height), "nichts darunter");
    }

    @Test
    void defaultStackDoesNotOverlapAtCommonSizes() {
        for (int[] size : new int[][]{{480, 270}, {756, 423}, {640, 360}, {960, 540}}) {
            OsdGrid grid = new OsdGrid(size[0], size[1]);
            OsdPart[] stack = {OsdPart.JOB, OsdPart.WATER, OsdPart.DIST, OsdPart.FLIGHT};
            for (int i = 0; i + 1 < stack.length; i++) {
                int bottom = grid.boxY(stack[i].defaultRow(), HudLayout.reserved(stack[i])) + HudLayout.reserved(stack[i]);
                int next = grid.boxY(stack[i + 1].defaultRow(), HudLayout.reserved(stack[i + 1]));
                assertTrue(bottom <= next, size[0] + "x" + size[1] + ": " + stack[i].id() + " endet " + bottom + ", " + stack[i + 1].id() + " beginnt " + next);
            }
            int status = grid.boxY(OsdPart.STATUS.defaultRow(), HudLayout.CHIP_HEIGHT) + HudLayout.CHIP_HEIGHT;
            assertTrue(status <= grid.boxY(OsdPart.WARNINGS.defaultRow(), 21), size[0] + "x" + size[1] + ": Status über Warnungen");
        }
    }
}
