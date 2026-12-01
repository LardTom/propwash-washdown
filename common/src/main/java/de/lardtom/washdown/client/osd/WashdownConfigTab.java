package de.lardtom.washdown.client.osd;

import com.mojang.blaze3d.platform.InputConstants;
import de.lardtom.propwash.api.client.PropwashClientApi;
import de.lardtom.propwash.ui.client.config.ConfigTab;
import de.lardtom.propwash.ui.client.theme.Metrics;
import de.lardtom.propwash.ui.client.theme.Palette;
import de.lardtom.propwash.ui.client.theme.ThemeDraw;
import de.lardtom.propwash.ui.client.theme.ThemeText;
import de.lardtom.propwash.ui.client.theme.WidgetState;
import de.lardtom.propwash.ui.client.widget.FlatButton;
import de.lardtom.washdown.Washdown;
import de.lardtom.washdown.client.WashdownKeys;
import de.lardtom.washdown.client.config.ClientConfig;
import de.lardtom.washdown.client.config.ClientSettings;
import de.lardtom.washdown.client.config.HighlightColor;
import de.lardtom.washdown.client.hud.HudFrame;
import de.lardtom.washdown.client.hud.HudLayout;
import de.lardtom.washdown.dirt.FaceReadout;
import de.lardtom.washdown.dirt.client.LookReadout;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class WashdownConfigTab extends ConfigTab {
    public static final String ID = Washdown.MOD_ID + ":settings";
    public static final String KEY = "washdown.tab.";
    public static final int ORDER = 1000;
    private static final int PAD = 6;
    private static final int MAX_HINT = 6;
    private static final int OSD_WHITE = 0xFFFFFFFF;
    private static final int OSD_YELLOW = 0xFFFFBB00;
    private static final int OSD_GREEN = 0xFF4CD964;
    private static final int OSD_RED = 0xFFFF453A;
    private static final int OSD_CYAN = 0xFF64D2FF;
    private static final int OSD_GREY = 0xFFB0B4BA;
    private static final OsdPart[] PARTS = OsdPart.values();
    private static boolean registered;

    private final ClientConfig working = ClientSettings.get().copy();
    private final HudLayout.Box[] boxes = HudLayout.boxes();
    private final HudFrame sample = sample();
    private boolean dirty;
    private @Nullable OsdPart selected;
    private @Nullable OsdPart dragging;
    private double grabX;
    private double grabY;
    private int dragCol;
    private int dragRow;
    private int dragW;
    private int dragH;
    private int listX;
    private int listY;
    private int listW;
    private int row;
    private int colorY;
    private int areaX;
    private int areaW;
    private int previewX;
    private int previewY;
    private int previewW;
    private int previewH;
    private int screenW = 1;
    private int screenH = 1;
    private float scale = 1.0F;
    private int hintY;
    private List<FormattedCharSequence> hint = List.of();

    public static synchronized void register() {
        if (!registered) {
            registered = true;
            PropwashClientApi.registerConfigTab(WashdownConfigTab::new);
        }
    }

    public static boolean open(@Nullable Screen parent) {
        return PropwashClientApi.openConfigTab(ID, parent);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Component title() {
        return Component.translatable(KEY + "title");
    }

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public Storage storage() {
        return Storage.GAME;
    }

    @Override
    public boolean scrollsItself() {
        return true;
    }

    @Override
    public boolean hasDefaults() {
        return true;
    }

    @Override
    public void resetDefaults() {
        this.working.resetOsd();
        this.working.setHighlight(HighlightColor.DEFAULT);
        this.dragging = null;
        this.changed();
    }

    @Override
    public void save() {
        if (this.dirty) {
            ClientSettings.set(this.working);
            this.dirty = false;
        }
    }

    @Override
    public void discard() {
        this.dragging = null;
        this.dirty = false;
    }

    public ClientConfig working() {
        return this.working;
    }

    public boolean dirty() {
        return this.dirty;
    }

    public @Nullable OsdPart selected() {
        return this.selected;
    }

    public void select(@Nullable OsdPart part) {
        this.selected = part;
    }

    public HudLayout.Box box(OsdPart part) {
        return this.boxes[part.ordinal()];
    }

    public int screenWidth() {
        return this.screenW;
    }

    public int screenHeight() {
        return this.screenH;
    }

    private void changed() {
        this.dirty = true;
        if (this.host != null) {
            this.host.changed();
        }
    }

    @Override
    protected void build() {
        Screen screen = this.host.screen();
        this.screenW = Math.max(1, screen.width);
        this.screenH = Math.max(1, screen.height);
        this.listX = this.x;
        this.listW = Math.clamp(Math.round(this.width * 0.3F), 104, 156);
        HighlightColor[] colors = HighlightColor.values();
        int label = 0;
        for (HighlightColor color : colors) {
            label = Math.max(label, this.host.font().width(Component.translatable(color.translationKey())) + 8);
        }
        int cols = (this.listW - Metrics.GAP * (colors.length - 1)) / colors.length >= label ? colors.length : 2;
        int colorRows = (colors.length + cols - 1) / cols;
        int colorH = colorRows * Metrics.CONTROL_HEIGHT + (colorRows - 1) * Metrics.GAP;
        int sections = 2 * (Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP);
        int fixed = sections + PAD + colorH;
        this.row = Math.clamp((this.height - fixed) / PARTS.length, 11, Metrics.CONTROL_HEIGHT);
        this.listY = this.y + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP;
        this.colorY = this.listY + PARTS.length * this.row + PAD + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP;
        int cw = (this.listW - Metrics.GAP * (cols - 1)) / cols;
        for (int i = 0; i < colors.length; i++) {
            HighlightColor color = colors[i];
            int bx = this.listX + i % cols * (cw + Metrics.GAP);
            int by = this.colorY + i / cols * (Metrics.CONTROL_HEIGHT + Metrics.GAP);
            this.host.addWidget(new FlatButton(bx, by, cw, Metrics.CONTROL_HEIGHT,
                    Component.translatable(color.translationKey()), FlatButton.Style.TAB, () -> this.working.highlight() == color, () -> {
                if (this.working.highlight() != color) {
                    this.working.setHighlight(color);
                    this.changed();
                }
            }));
        }
        this.areaX = this.listX + this.listW + PAD * 2;
        this.areaW = Math.max(40, this.x + this.width - this.areaX);
        this.hint = this.host.font().split(Component.translatable(KEY + "hint", Component.literal("← ↑ ↓ →")).append(" ").append(highlightHint()),
                this.areaW);
        int lines = Math.min(MAX_HINT, this.hint.size()) + 1;
        int areaH = Math.max(30, this.height - lines * Metrics.LINE_HEIGHT - 4);
        this.scale = Math.max(0.05F, Math.min(this.areaW / (float) this.screenW, areaH / (float) this.screenH));
        this.previewW = Math.max(1, Math.round(this.screenW * this.scale));
        this.previewH = Math.max(1, Math.round(this.screenH * this.scale));
        this.previewX = this.areaX + (this.areaW - this.previewW) / 2;
        this.previewY = this.y;
        this.hintY = this.previewY + this.previewH + 4;
        this.reportBottom(Math.max(this.colorY + colorH, this.hintY + lines * Metrics.LINE_HEIGHT));
    }

    public static Component highlightHint() {
        Component key = WashdownKeys.HIGHLIGHT == null ? Component.literal("?") : WashdownKeys.HIGHLIGHT.getTranslatedKeyMessage();
        Component shift = InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_LSHIFT).getDisplayName();
        return Component.translatable(KEY + "highlight_hint", key, shift, key);
    }

    public void toggle(OsdPart part) {
        this.working.toggle(part);
        this.changed();
    }

    public int shownCol(OsdPart part) {
        HudLayout.Box box = this.box(part);
        return box.shown ? new OsdGrid(this.screenW, this.screenH).colForBox(box.x, HudLayout.anchorOffset(part, box.w)) : this.working.col(part);
    }

    public int shownRow(OsdPart part) {
        HudLayout.Box box = this.box(part);
        return box.shown ? new OsdGrid(this.screenW, this.screenH).rowForBox(box.y, box.h) : this.working.row(part);
    }

    public void nudge(OsdPart part, int dc, int dr) {
        boolean jumped = part == OsdPart.LOOK && !this.working.slot(part).placed();
        int col = jumped ? this.shownCol(part) : this.working.col(part);
        int r = jumped ? this.shownRow(part) : this.working.row(part);
        this.working.move(part, col + dc, r + dr);
        this.changed();
    }

    private static HudFrame sample() {
        List<HudFrame.Text> chips = List.of(new HudFrame.Text(Component.literal("ARMED"), OSD_RED), new HudFrame.Text(Component.literal("MODE P"), OSD_YELLOW),
                new HudFrame.Text(Component.literal("GPS 18"), OSD_GREEN), new HudFrame.Text(Component.translatable("washdown.hud.view.fpv"), OSD_GREY));
        HudFrame.Flight flight = new HudFrame.Flight("2", "2.5 m", Component.translatable("washdown.hud.agl"), "+0.0", OSD_WHITE, 0.82F, "82%",
                Component.translatable("washdown.hud.remaining", "17:40"));
        List<HudFrame.Text> warnings = List.of(new HudFrame.Text(Component.literal("TILT LIMIT"), OSD_RED),
                new HudFrame.Text(Component.literal("HOSE TAUT"), OSD_RED));
        List<LookReadout.Line> look = List.of(
                new LookReadout.Line(Component.translatable("washdown.look.dwell", 62, "6:05"), OSD_YELLOW),
                new LookReadout.Line(Component.translatable("washdown.look.dirt", Component.translatable("washdown.look.kind.moss"), 64, FaceReadout.bar(64),
                        Component.translatable("washdown.look.method.pressure")), OSD_WHITE));
        return new HudFrame(chips, flight, new HudFrame.Text(Component.literal("DIST F 3.2m"), OSD_WHITE),
                new HudFrame.Text(Component.literal("NORM  BAR 66  L/MIN 16  H2O INF  FOAM"), OSD_CYAN),
                new HudFrame.Text(Component.literal("COVER 64%/95  T 1:23"), OSD_WHITE), 0, warnings, look, true);
    }

    @Override
    public void extract(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        var font = this.host.font();
        ThemeDraw.sectionTitle(g, font, Component.translatable(KEY + "elements"), this.listX, this.y, this.listW);
        OsdPart hovered = this.rowAt(mouseX, mouseY);
        for (int i = 0; i < PARTS.length; i++) {
            OsdPart part = PARTS[i];
            int ry = this.listY + i * this.row;
            ThemeDraw.selection(g, this.listX, ry, this.listX + this.listW, ry + this.row, part == this.selected, part == hovered);
            boolean on = this.working.slot(part).enabled();
            int check = Math.min(Metrics.CHECK_SIZE, this.row - 2);
            ThemeDraw.checkbox(g, this.listX + 4, ry + (this.row - check) / 2, check, on,
                    new WidgetState(true, part == hovered && mouseX < this.listX + 18, false, false));
            ThemeText.fitted(g, font, Component.translatable(part.nameKey()), this.listX + 20, Metrics.textY(ry, this.row), this.listW - 24,
                    on ? Palette.TEXT : Palette.TEXT_FAINT);
        }
        ThemeDraw.sectionTitle(g, font, Component.translatable(KEY + "highlight"), this.listX,
                this.colorY - Metrics.SECTION_HEIGHT - Metrics.SECTION_GAP, this.listW);
        this.preview(g, mouseX, mouseY);
        int ty = this.hintY;
        for (int i = 0; i < Math.min(MAX_HINT, this.hint.size()); i++) {
            ThemeText.text(g, font, this.hint.get(i), this.areaX, ty, Palette.TEXT_FAINT);
            ty += Metrics.LINE_HEIGHT;
        }
        ThemeText.fitted(g, font, this.selectionText(), this.areaX, ty, this.areaW, Palette.TEXT_MUTED);
    }

    private Component selectionText() {
        OsdPart part = this.selected;
        if (part == null) {
            return Component.translatable(KEY + "none_selected");
        }
        OsdSlot slot = this.working.slot(part);
        Component name = Component.translatable(part.nameKey());
        return slot.placed() ? Component.translatable(KEY + "at", name, slot.col() + 1, slot.row() + 1)
                : Component.translatable(KEY + "at_default", name);
    }

    private void preview(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x1 = this.previewX + this.previewW;
        int y1 = this.previewY + this.previewH;
        g.fillGradient(this.previewX, this.previewY, x1, y1, Palette.PREVIEW_SKY_TOP, Palette.PREVIEW_SKY_BOTTOM);
        g.fill(this.previewX, this.previewY + this.previewH * 2 / 3, x1, y1, 0x40000000);
        g.enableScissor(this.previewX, this.previewY, x1, y1);
        try {
            if (this.dragging != null) {
                OsdGrid grid = new OsdGrid(this.screenW, this.screenH);
                for (int col = 1; col < OsdGrid.COLS; col++) {
                    int gx = this.previewX + Math.round(grid.cellLeft(col) * this.scale);
                    g.fill(gx, this.previewY, gx + 1, y1, Palette.OVERLAY_GRID);
                }
                for (int r = 1; r < OsdGrid.ROWS; r++) {
                    int gy = this.previewY + Math.round(grid.cellTop(r) * this.scale);
                    g.fill(this.previewX, gy, x1, gy + 1, Palette.OVERLAY_GRID);
                }
            }
            int cx = this.previewX + this.previewW / 2;
            int cy = this.previewY + this.previewH / 2;
            g.fill(cx - 3, cy, cx + 4, cy + 1, Palette.CROSSHAIR);
            g.fill(cx, cy - 3, cx + 1, cy + 4, Palette.CROSSHAIR);
            Matrix3x2fStack pose = g.pose();
            pose.pushMatrix();
            pose.translate(this.previewX, this.previewY);
            pose.scale(this.scale, this.scale);
            HudLayout.render(g, this.host.font(), this.sample, this.working, this.screenW, this.screenH, this.boxes);
            pose.popMatrix();
            OsdPart hovered = this.dragging == null ? this.partAt(mouseX, mouseY) : null;
            for (OsdPart part : PARTS) {
                HudLayout.Box box = this.box(part);
                if (!box.shown || part != this.selected && part != hovered) {
                    continue;
                }
                int bx = this.previewX + Math.round(box.x * this.scale) - 1;
                int by = this.previewY + Math.round(box.y * this.scale) - 1;
                int bw = Math.round(box.w * this.scale) + 2;
                int bh = Math.round(box.h * this.scale) + 2;
                g.outline(bx, by, bw, bh, part == this.selected ? Palette.ACCENT : Palette.HOVER_OUTLINE);
            }
        } finally {
            g.disableScissor();
        }
        g.outline(this.previewX - 1, this.previewY - 1, this.previewW + 2, this.previewH + 2, Palette.BORDER);
    }

    private @Nullable OsdPart rowAt(double mx, double my) {
        if (mx < this.listX || mx >= this.listX + this.listW || my < this.listY) {
            return null;
        }
        int index = (int) ((my - this.listY) / this.row);
        return index >= 0 && index < PARTS.length ? PARTS[index] : null;
    }

    private boolean inPreview(double mx, double my) {
        return mx >= this.previewX && my >= this.previewY && mx < this.previewX + this.previewW && my < this.previewY + this.previewH;
    }

    private @Nullable OsdPart partAt(double mx, double my) {
        if (!this.inPreview(mx, my)) {
            return null;
        }
        double vx = (mx - this.previewX) / this.scale;
        double vy = (my - this.previewY) / this.scale;
        OsdPart best = null;
        double bestArea = Double.MAX_VALUE;
        double slack = 3.0 / this.scale;
        for (int i = PARTS.length - 1; i >= 0; i--) {
            HudLayout.Box box = this.box(PARTS[i]);
            if (box.contains(vx, vy)) {
                return PARTS[i];
            }
            if (box.shown && vx >= box.x - slack && vy >= box.y - slack && vx < box.x + box.w + slack && vy < box.y + box.h + slack) {
                double area = (double) box.w * box.h;
                if (area < bestArea) {
                    best = PARTS[i];
                    bestArea = area;
                }
            }
        }
        return best;
    }

    public void beginDrag(OsdPart part, double vx, double vy) {
        HudLayout.Box box = this.box(part);
        this.selected = part;
        this.dragging = part;
        this.grabX = vx - box.x;
        this.grabY = vy - box.y;
        this.dragW = box.w;
        this.dragH = box.h;
        this.dragCol = this.shownCol(part);
        this.dragRow = this.shownRow(part);
    }

    public void dragTo(double vx, double vy) {
        OsdPart part = this.dragging;
        if (part == null) {
            return;
        }
        OsdGrid grid = new OsdGrid(this.screenW, this.screenH);
        int col = grid.colForBox(vx - this.grabX, HudLayout.anchorOffset(part, this.dragW));
        int r = grid.rowForBox(vy - this.grabY, this.dragH);
        if (col != this.dragCol || r != this.dragRow) {
            this.working.move(part, col, r);
            this.dragCol = col;
            this.dragRow = r;
            this.changed();
        }
    }

    public double screenX(double vx) {
        return this.previewX + vx * this.scale;
    }

    public double screenY(double vy) {
        return this.previewY + vy * this.scale;
    }

    public void endDrag() {
        this.dragging = null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        OsdPart r = this.rowAt(event.x(), event.y());
        if (r != null) {
            this.selected = r;
            if (event.x() < this.listX + 18 || doubleClick) {
                this.toggle(r);
            }
            return true;
        }
        OsdPart part = this.partAt(event.x(), event.y());
        if (part != null) {
            this.beginDrag(part, (event.x() - this.previewX) / this.scale, (event.y() - this.previewY) / this.scale);
            return true;
        }
        return this.inPreview(event.x(), event.y());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (this.dragging == null) {
            return false;
        }
        this.dragTo((event.x() - this.previewX) / this.scale, (event.y() - this.previewY) / this.scale);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.dragging == null) {
            return false;
        }
        this.endDrag();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        OsdPart part = this.selected;
        if (part == null) {
            return false;
        }
        if (event.key() == InputConstants.KEY_SPACE) {
            this.toggle(part);
            return true;
        }
        int dc = event.isLeft() ? -1 : event.isRight() ? 1 : 0;
        int dr = event.isUp() ? -1 : event.isDown() ? 1 : 0;
        if (dc != 0 || dr != 0) {
            this.nudge(part, dc, dr);
            return true;
        }
        return false;
    }

    public List<OsdPart> shownParts() {
        List<OsdPart> out = new ArrayList<>();
        for (OsdPart part : PARTS) {
            if (this.box(part).shown) {
                out.add(part);
            }
        }
        return out;
    }
}
