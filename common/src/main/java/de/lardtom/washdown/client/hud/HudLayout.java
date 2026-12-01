package de.lardtom.washdown.client.hud;

import de.lardtom.washdown.client.config.ClientConfig;
import de.lardtom.washdown.client.osd.OsdGrid;
import de.lardtom.washdown.client.osd.OsdPart;
import de.lardtom.washdown.client.osd.OsdSlot;
import de.lardtom.washdown.dirt.client.LookReadout;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2fStack;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class HudLayout {
    public static final int LINE = 12;
    public static final int CHIP_HEIGHT = 14;
    public static final int FLIGHT_PANEL = 216;
    public static final int FLIGHT_HEIGHT = 30;
    public static final int BAND_HEIGHT = 13;
    public static final int TEXT_HEIGHT = 9;

    private static final int WHITE = 0xFFFFFFFF;
    private static final int YELLOW = 0xFFFFBB00;
    private static final int GREEN = 0xFF4CD964;
    private static final int RED = 0xFFFF453A;
    private static final int GREY = 0xFFB0B4BA;
    private static final int TRACK = 0x66FFFFFF;
    private static final int PANEL = 0x99101114;
    private static final int THEME_PANEL = 0xC81A1A1A;
    private static final OsdPart[] BELOW = {OsdPart.JOB, OsdPart.WATER, OsdPart.DIST, OsdPart.FLIGHT};

    private HudLayout() {
    }

    public static final class Box {
        public boolean shown;
        public int x;
        public int y;
        public int w;
        public int h;

        public boolean contains(double px, double py) {
            return this.shown && px >= this.x && py >= this.y && px < this.x + this.w && py < this.y + this.h;
        }

        void set(int x, int y, int w, int h) {
            this.shown = true;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    public static Box[] boxes() {
        Box[] boxes = new Box[OsdPart.values().length];
        for (int i = 0; i < boxes.length; i++) {
            boxes[i] = new Box();
        }
        return boxes;
    }

    public static int anchorOffset(OsdPart part, int width) {
        return switch (part) {
            case FLIGHT -> FLIGHT_PANEL / 2;
            case LOOK -> (width - 1) / 2;
            default -> width / 2;
        };
    }

    public static void render(GuiGraphicsExtractor g, Font font, HudFrame frame, ClientConfig config, int width, int height, Box @Nullable [] boxes) {
        if (boxes != null) {
            for (Box box : boxes) {
                box.shown = false;
            }
        }
        OsdGrid grid = new OsdGrid(width, height);
        OsdSlot status = config.slot(OsdPart.STATUS);
        if (status.enabled() && !frame.chips().isEmpty()) {
            int w = chipsWidth(font, frame.chips());
            int x = grid.boxX(config.col(OsdPart.STATUS), anchorOffset(OsdPart.STATUS, w), w);
            int y = grid.boxY(config.row(OsdPart.STATUS), CHIP_HEIGHT);
            chips(g, font, frame.chips(), x, y);
            record(boxes, OsdPart.STATUS, x, y, w, CHIP_HEIGHT);
        }
        HudFrame.Flight flight = frame.flight();
        if (config.slot(OsdPart.FLIGHT).enabled() && flight != null) {
            int w = flightWidth(font, flight);
            int x = grid.boxX(config.col(OsdPart.FLIGHT), anchorOffset(OsdPart.FLIGHT, w), w);
            int y = grid.boxY(config.row(OsdPart.FLIGHT), FLIGHT_HEIGHT);
            flight(g, font, flight, x, y);
            record(boxes, OsdPart.FLIGHT, x, y, w, FLIGHT_HEIGHT);
        }
        HudFrame.Text dist = frame.dist();
        if (config.slot(OsdPart.DIST).enabled() && dist != null) {
            int w = font.width(dist.text());
            int x = grid.boxX(config.col(OsdPart.DIST), anchorOffset(OsdPart.DIST, w), w);
            int y = grid.boxY(config.row(OsdPart.DIST), TEXT_HEIGHT);
            g.centeredText(font, dist.text(), x + w / 2, y, dist.color());
            record(boxes, OsdPart.DIST, x, y, w, TEXT_HEIGHT);
        }
        band(g, font, frame.water(), config, OsdPart.WATER, grid, boxes);
        band(g, font, frame.job(), config, OsdPart.JOB, grid, boxes);
        int cx = width / 2;
        if (frame.countdown() > 0) {
            Matrix3x2fStack pose = g.pose();
            pose.pushMatrix();
            pose.translate(cx, height / 2.0F - 48.0F);
            pose.scale(4.0F, 4.0F);
            g.centeredText(font, Integer.toString(frame.countdown()), 0, 0, YELLOW);
            pose.popMatrix();
        }
        List<HudFrame.Text> warnings = frame.warnings();
        if (config.slot(OsdPart.WARNINGS).enabled() && !warnings.isEmpty()) {
            int w = 0;
            for (HudFrame.Text line : warnings) {
                w = Math.max(w, font.width(line.text()));
            }
            int h = LINE * (warnings.size() - 1) + TEXT_HEIGHT;
            int x = grid.boxX(config.col(OsdPart.WARNINGS), anchorOffset(OsdPart.WARNINGS, w), w);
            int y = grid.boxY(config.row(OsdPart.WARNINGS), h);
            for (int i = 0; i < warnings.size(); i++) {
                HudFrame.Text line = warnings.get(i);
                g.centeredText(font, line.text(), x + w / 2, y + LINE * i, line.color());
            }
            record(boxes, OsdPart.WARNINGS, x, y, w, h);
        }
        OsdSlot lookSlot = config.slot(OsdPart.LOOK);
        List<LookReadout.Line> look = frame.look();
        if (lookSlot.enabled() && !look.isEmpty()) {
            int pw = 0;
            for (LookReadout.Line line : look) {
                pw = Math.max(pw, font.width(line.text()) + 8);
            }
            int w = pw + 1;
            int h = LINE * look.size();
            int row = config.row(OsdPart.LOOK);
            if (!lookSlot.placed() && frame.pilot() && grid.boxY(row, h) + h > floor(config, grid, height)) {
                row = OsdPart.LOOK_ABOVE_ROW;
            }
            int x = grid.boxX(config.col(OsdPart.LOOK), anchorOffset(OsdPart.LOOK, w), w);
            int y = grid.boxY(row, h);
            int panel = frame.pilot() ? PANEL : THEME_PANEL;
            int center = x + pw / 2;
            for (int i = 0; i < look.size(); i++) {
                LookReadout.Line line = look.get(i);
                int lw = font.width(line.text()) + 8;
                int top = y + LINE * i;
                g.fill(center - lw / 2, top, center + lw / 2 + 1, top + LINE, panel);
                g.centeredText(font, line.text(), center, top + 2, line.color());
            }
            record(boxes, OsdPart.LOOK, x, y, w, h);
        }
    }

    public static int floor(ClientConfig config, OsdGrid grid, int height) {
        int floor = Integer.MAX_VALUE;
        for (OsdPart part : BELOW) {
            if (!config.slot(part).enabled()) {
                continue;
            }
            int top = grid.boxY(config.row(part), reserved(part));
            if (top > height / 2) {
                floor = Math.min(floor, top);
            }
        }
        return floor;
    }

    public static int reserved(OsdPart part) {
        return switch (part) {
            case JOB, WATER -> BAND_HEIGHT;
            case DIST -> TEXT_HEIGHT;
            case STATUS -> CHIP_HEIGHT;
            default -> FLIGHT_HEIGHT;
        };
    }

    private static void record(Box @Nullable [] boxes, OsdPart part, int x, int y, int w, int h) {
        if (boxes != null) {
            boxes[part.ordinal()].set(x, y, w, h);
        }
    }

    private static void band(GuiGraphicsExtractor g, Font font, HudFrame.@Nullable Text text, ClientConfig config, OsdPart part, OsdGrid grid,
                             Box @Nullable [] boxes) {
        if (!config.slot(part).enabled() || text == null) {
            return;
        }
        int w = (font.width(text.text()) + 10) / 2 * 2;
        int x = grid.boxX(config.col(part), anchorOffset(part, w), w);
        int y = grid.boxY(config.row(part), BAND_HEIGHT);
        g.fill(x, y, x + w, y + BAND_HEIGHT, PANEL);
        g.centeredText(font, text.text(), x + w / 2, y + 3, text.color());
        record(boxes, part, x, y, w, BAND_HEIGHT);
    }

    static int chipsWidth(Font font, List<HudFrame.Text> chips) {
        int total = -6;
        for (HudFrame.Text chip : chips) {
            total += font.width(chip.text()) + 16;
        }
        return Math.max(0, total);
    }

    private static void chips(GuiGraphicsExtractor g, Font font, List<HudFrame.Text> chips, int x, int y) {
        int at = x;
        for (HudFrame.Text chip : chips) {
            int w = font.width(chip.text()) + 10;
            g.fill(at, y, at + w, y + CHIP_HEIGHT, PANEL);
            g.text(font, chip.text(), at + 5, y + 3, chip.color(), false);
            at += w + 6;
        }
    }

    static int flightWidth(Font font, HudFrame.Flight flight) {
        return FLIGHT_PANEL + 8 + 22 + Math.max(font.width(flight.percent()), font.width(flight.rest()));
    }

    private static void flight(GuiGraphicsExtractor g, Font font, HudFrame.Flight flight, int x, int y) {
        g.fill(x, y, x + FLIGHT_PANEL, y + FLIGHT_HEIGHT, PANEL);
        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(x + 40, y + 4);
        pose.scale(2.0F, 2.0F);
        g.centeredText(font, flight.speed(), 0, 0, WHITE);
        pose.popMatrix();
        g.centeredText(font, "km/h", x + 40, y + 21, TRACK);
        g.centeredText(font, flight.height(), x + 112, y + 5, WHITE);
        g.centeredText(font, flight.heightLabel(), x + 112, y + 17, TRACK);
        g.centeredText(font, flight.climb(), x + 176, y + 5, flight.climbColor());
        g.centeredText(font, "m/s", x + 176, y + 17, TRACK);
        int bx = x + FLIGHT_PANEL + 8;
        float level = flight.battery();
        g.fill(bx, y, bx + 18, y + FLIGHT_HEIGHT, PANEL);
        int fill = Math.round((FLIGHT_HEIGHT - 4) * Mth.clamp(level, 0.0F, 1.0F));
        int color = level > 0.4F ? GREEN : level > 0.2F ? YELLOW : RED;
        g.fill(bx + 3, y + FLIGHT_HEIGHT - 2 - fill, bx + 15, y + FLIGHT_HEIGHT - 2, color);
        g.text(font, flight.percent(), bx + 22, y + 4, WHITE, true);
        g.text(font, flight.rest(), bx + 22, y + 17, GREY, true);
    }
}
