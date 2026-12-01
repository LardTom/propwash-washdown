package de.lardtom.washdown.job.client;

import com.mojang.blaze3d.platform.InputConstants;
import de.lardtom.propwash.ui.client.theme.Metrics;
import de.lardtom.propwash.ui.client.theme.Palette;
import de.lardtom.propwash.ui.client.theme.ThemeDraw;
import de.lardtom.propwash.ui.client.theme.ThemeStats;
import de.lardtom.propwash.ui.client.theme.ThemeText;
import de.lardtom.propwash.ui.client.theme.ThemedScreen;
import de.lardtom.propwash.ui.client.widget.FlatButton;
import de.lardtom.propwash.ui.client.widget.ScrollPanel;
import de.lardtom.propwash.ui.client.widget.TextField;
import de.lardtom.washdown.dirt.CleaningSpeed;
import de.lardtom.washdown.job.JobArea;
import de.lardtom.washdown.job.JobNames;
import de.lardtom.washdown.job.JobSnapshot;
import de.lardtom.washdown.job.net.JobActionC2S;
import de.lardtom.washdown.job.net.JobDataS2C;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class JobScreen extends Screen implements ThemedScreen {
    public static final String KEY = "washdown.job.screen.";
    private static final int MAX_WIDTH = 440;
    private static final int CREATE_WIDTH = 320;
    private static final int MAX_HEIGHT = 300;
    private static final int PAD = 8;
    private static final int LIST_WIDTH = 150;

    private JobDataS2C data;
    private boolean create;
    private Component heading;
    private @Nullable String selected;
    private @Nullable String pendingSelect;
    private String typed = "";
    private @Nullable TextField nameField;
    private @Nullable FlatButton createButton;
    private @Nullable ScrollPanel list;
    private int left;
    private int top;
    private int right;
    private int bottom;
    private int bodyTop;
    private int bodyBottom;
    private int detailX;
    private int detailButtonsBottom;
    private List<FormattedCharSequence> nameHint = List.of();
    private List<FormattedCharSequence> stateLines = List.of();

    public JobScreen(JobDataS2C data) {
        super(Component.translatable(KEY + "title"));
        this.heading = this.title;
        this.data = data;
        this.create = data.mode() == JobDataS2C.CREATE;
    }

    public JobDataS2C data() {
        return this.data;
    }

    public boolean creating() {
        return this.create;
    }

    public @Nullable String selected() {
        return this.selected;
    }

    public void update(JobDataS2C next) {
        this.data = next;
        this.create = next.mode() == JobDataS2C.CREATE;
        this.rebuildWidgets();
    }

    public void select(String name) {
        this.selected = name;
        this.rebuildWidgets();
    }

    public void press(int action) {
        String name = this.create ? this.typed : this.selected;
        if (action == JobActionC2S.CREATE) {
            this.pendingSelect = JobNames.sanitize(this.typed);
        }
        JobClient.send(action, name == null ? "" : name);
    }

    private JobDataS2C.@Nullable Row row() {
        for (JobDataS2C.Row row : this.data.jobs()) {
            if (row.name().equals(this.selected)) {
                return row;
            }
        }
        return null;
    }

    @Override
    protected void init() {
        this.createButton = null;
        this.nameField = null;
        this.list = null;
        if (this.create) {
            this.initCreate();
        } else {
            this.initOverview();
        }
    }

    private void initCreate() {
        this.heading = Component.translatable(KEY + "create_title");
        int w = Math.min(this.width - 16, CREATE_WIDTH);
        int inner = w - 2 * PAD;
        this.nameHint = this.font.split(Component.translatable(KEY + "name_rules", JobNames.MAX_LENGTH), inner);
        int content = PAD + Metrics.SECTION_HEIGHT + 3 * Metrics.LINE_HEIGHT + Metrics.SECTION_GAP + Metrics.SECTION_HEIGHT + Metrics.CONTROL_HEIGHT + 3
                + this.nameHint.size() * Metrics.LINE_HEIGHT + PAD;
        int h = Math.min(this.height - 12, Metrics.HEADER_HEIGHT + content + Metrics.FOOTER_HEIGHT);
        this.left = (this.width - w) / 2;
        this.right = this.left + w;
        this.top = (this.height - h) / 2;
        this.bottom = this.top + h;
        this.bodyTop = this.top + Metrics.HEADER_HEIGHT;
        this.bodyBottom = this.bottom - Metrics.FOOTER_HEIGHT;
        int fieldY = this.bodyTop + PAD + Metrics.SECTION_HEIGHT + 3 * Metrics.LINE_HEIGHT + Metrics.SECTION_GAP + Metrics.SECTION_HEIGHT;
        TextField field = new TextField(this.font, this.left + PAD, fieldY, inner, Metrics.CONTROL_HEIGHT, Component.translatable(KEY + "name"))
                .hint(Component.translatable(KEY + "name_hint"));
        field.setMaxLength(JobNames.MAX_LENGTH);
        field.setValue(this.typed);
        field.setResponder(value -> {
            String clean = typeable(value);
            if (!clean.equals(value)) {
                field.setValue(clean);
                return;
            }
            this.typed = value;
            this.updateCreate();
        });
        this.nameField = this.addRenderableWidget(field);
        this.setInitialFocus(field);
        int buttonY = this.bottom - Metrics.FOOTER_HEIGHT + (Metrics.FOOTER_HEIGHT - Metrics.CONTROL_HEIGHT) / 2;
        Component createText = Component.translatable(KEY + "create");
        Component cancelText = Component.translatable(KEY + "cancel");
        Component clearText = Component.translatable(KEY + "clear_corners");
        int cw = Math.max(64, this.font.width(createText) + 16);
        int nw = Math.max(64, this.font.width(cancelText) + 16);
        int lw = Math.max(64, this.font.width(clearText) + 16);
        FlatButton make = new FlatButton(this.right - PAD - cw, buttonY, cw, Metrics.CONTROL_HEIGHT, createText, FlatButton.Style.PRIMARY,
                () -> this.press(JobActionC2S.CREATE));
        this.createButton = this.addRenderableWidget(make);
        this.addRenderableWidget(new FlatButton(this.right - PAD - cw - Metrics.GAP - nw, buttonY, nw, Metrics.CONTROL_HEIGHT, cancelText,
                FlatButton.Style.NORMAL, this::onClose));
        this.addRenderableWidget(new FlatButton(this.left + PAD, buttonY, lw, Metrics.CONTROL_HEIGHT, clearText, FlatButton.Style.NORMAL,
                () -> this.press(JobActionC2S.CLEAR)));
        this.updateCreate();
    }

    static String typeable(String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length() && out.length() < JobNames.MAX_LENGTH; i++) {
            char c = value.charAt(i);
            if (c == ' ' || JobNames.allowed(c)) {
                out.append(c);
            }
        }
        return out.toString();
    }

    private void updateCreate() {
        if (this.createButton != null) {
            this.createButton.active = this.data.manage() && this.data.preview().status() == JobDataS2C.STATUS_OK && !JobNames.sanitize(this.typed).isEmpty();
        }
    }

    private void initOverview() {
        this.heading = Component.translatable(KEY + "title");
        int w = Math.min(this.width - 16, MAX_WIDTH);
        int h = Math.min(this.height - 12, MAX_HEIGHT);
        this.left = (this.width - w) / 2;
        this.right = this.left + w;
        this.top = (this.height - h) / 2;
        this.bottom = this.top + h;
        this.bodyTop = this.top + Metrics.HEADER_HEIGHT;
        this.bodyBottom = this.bottom - Metrics.FOOTER_HEIGHT;
        if (this.pendingSelect != null && this.data.jobs().stream().anyMatch(row -> row.name().equals(this.pendingSelect))) {
            this.selected = this.pendingSelect;
            this.pendingSelect = null;
        }
        if (this.row() == null) {
            this.selected = this.data.jobs().isEmpty() ? null : this.data.jobs().getFirst().name();
        }
        int listWidth = Math.min(LIST_WIDTH, (w - 3 * PAD) / 2);
        ScrollPanel scroll = new ScrollPanel(this.left + PAD, this.bodyTop + PAD, listWidth, this.bodyBottom - this.bodyTop - 2 * PAD, 0.0);
        this.list = scroll;
        int y = 0;
        int buttonWidth = listWidth - Metrics.SCROLLBAR_WIDTH - 2;
        for (JobDataS2C.Row row : this.data.jobs()) {
            Component label = row.pilot().isEmpty() ? Component.literal(row.name()) : Component.translatable(KEY + "row_running", row.name());
            FlatButton button = new FlatButton(this.left + PAD, this.bodyTop + PAD + y, buttonWidth, Metrics.CONTROL_HEIGHT, label, FlatButton.Style.TAB,
                    () -> row.name().equals(this.selected), () -> this.select(row.name()));
            this.addRenderableWidget(scroll.add(button));
            y += Metrics.CONTROL_HEIGHT + 2;
        }
        scroll.setContentHeight(y);
        this.detailX = this.left + PAD + listWidth + PAD;
        int detailWidth = this.right - PAD - this.detailX;
        JobDataS2C.Row row = this.row();
        this.stateLines = row == null ? List.of() : this.font.split(row.pilot().isEmpty() ? Component.translatable(KEY + "idle")
                : Component.translatable(KEY + "running", row.pilot()), detailWidth);
        int buttonsY = this.bodyTop + PAD + Metrics.SECTION_HEIGHT + (2 + Math.max(1, this.stateLines.size())) * Metrics.LINE_HEIGHT + Metrics.GAP;
        this.detailButtonsBottom = buttonsY;
        if (row != null) {
            boolean running = !row.pilot().isEmpty();
            boolean manage = this.data.manage();
            int third = (detailWidth - 2 * Metrics.GAP) / 3;
            int half = (detailWidth - Metrics.GAP) / 2;
            FlatButton start = this.button(this.detailX, buttonsY, third, "start", FlatButton.Style.PRIMARY, JobActionC2S.START);
            start.active = manage && !running && row.amount() > 0;
            FlatButton stop = this.button(this.detailX + third + Metrics.GAP, buttonsY, third, "stop", FlatButton.Style.NORMAL, JobActionC2S.STOP);
            stop.active = running;
            FlatButton delete = this.button(this.detailX + 2 * (third + Metrics.GAP), buttonsY, third, "delete", FlatButton.Style.DANGER, JobActionC2S.DELETE);
            delete.active = manage;
            int second = buttonsY + Metrics.CONTROL_HEIGHT + Metrics.GAP;
            FlatButton reset = this.button(this.detailX, second, half, "reset", FlatButton.Style.NORMAL, JobActionC2S.RESET);
            reset.active = manage;
            FlatButton snapshot = this.button(this.detailX + half + Metrics.GAP, second, half, "snapshot", FlatButton.Style.NORMAL, JobActionC2S.SNAPSHOT);
            snapshot.active = manage && !running;
            this.detailButtonsBottom = second + Metrics.CONTROL_HEIGHT;
        }
        Component close = Component.translatable(KEY + "close");
        int cw = Math.max(64, this.font.width(close) + 16);
        int buttonY = this.bottom - Metrics.FOOTER_HEIGHT + (Metrics.FOOTER_HEIGHT - Metrics.CONTROL_HEIGHT) / 2;
        this.addRenderableWidget(new FlatButton(this.right - PAD - cw, buttonY, cw, Metrics.CONTROL_HEIGHT, close, FlatButton.Style.NORMAL, this::onClose));
    }

    private FlatButton button(int x, int y, int w, String key, FlatButton.Style style, int action) {
        return this.addRenderableWidget(new FlatButton(x, y, w, Metrics.CONTROL_HEIGHT, Component.translatable(KEY + key), style, () -> this.press(action)));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.create && (event.input() == InputConstants.KEY_RETURN || event.input() == InputConstants.KEY_NUMPADENTER) && this.createButton != null && this.createButton.active) {
            this.press(JobActionC2S.CREATE);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.list != null && mouseX < this.detailX && mouseY >= this.bodyTop && mouseY < this.bodyBottom && this.list.scroll(scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (this.list != null && this.list.mouseClicked(event.x(), event.y())) {
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.list != null && this.list.mouseDragged(event.y())) {
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.list != null) {
            this.list.mouseReleased();
        }
        return super.mouseReleased(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        ThemeDraw.backdrop(g, this.width, this.height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        ThemeStats.frame(this);
        ThemeDraw.window(g, this.left, this.top, this.right, this.bottom);
        ThemeDraw.brandedHeader(g, this.font, this.left, this.top, this.right, Metrics.HEADER_HEIGHT, this.heading, this.right - PAD);
        if (this.create) {
            this.renderCreate(g);
        } else {
            this.renderOverview(g);
        }
        ThemeDraw.footerBar(g, this.left, this.bottom - Metrics.FOOTER_HEIGHT, this.right, this.bottom);
        if (!this.create) {
            ThemeDraw.footerText(g, this.font, Component.translatable(KEY + "footer", Component.keybind("key.use"), Component.keybind("key.sneak")),
                    this.left + PAD, this.bottom - Metrics.FOOTER_HEIGHT, Metrics.FOOTER_HEIGHT, this.right - this.left - 2 * PAD - 80, Palette.TEXT_FAINT);
        }
        super.extractRenderState(g, mouseX, mouseY, a);
        if (this.list != null) {
            this.list.extractScrollbar(g);
        }
        ThemeDraw.windowBorder(g, this.left, this.top, this.right, this.bottom);
    }

    public static boolean flatWarning(JobDataS2C.Preview p) {
        return p.status() == JobDataS2C.STATUS_OK && JobArea.flatLayer(p.sizeX(), p.sizeY(), p.sizeZ());
    }

    private void renderCreate(GuiGraphicsExtractor g) {
        int x = this.left + PAD;
        int width = this.right - this.left - 2 * PAD;
        int y = this.bodyTop + PAD;
        ThemeDraw.sectionTitle(g, this.font, Component.translatable(KEY + "area"), x, y, width);
        y += Metrics.SECTION_HEIGHT;
        JobDataS2C.Preview p = this.data.preview();
        String size = String.format(Locale.ROOT, "%d x %d x %d", p.sizeX(), p.sizeY(), p.sizeZ());
        ThemeText.text(g, this.font, Component.translatable(KEY + "size", size, JobArea.MAX_SIDE), x, y, Palette.TEXT);
        y += Metrics.LINE_HEIGHT;
        Component status = switch (p.status()) {
            case JobDataS2C.STATUS_OK -> p.amount() > 0 ? Component.translatable(KEY + "faces", p.faces(), p.amount())
                    : Component.translatable(KEY + "no_dirt");
            case JobDataS2C.STATUS_TOO_BIG -> Component.translatable("washdown.job.error.too_big", size, JobArea.MAX_SIDE);
            case JobDataS2C.STATUS_TOO_MANY_FACES -> Component.translatable("washdown.job.error.too_many_faces", p.faces(), JobSnapshot.MAX_FACES);
            case JobDataS2C.STATUS_OTHER_DIMENSION -> Component.translatable("washdown.job.error.other_dimension");
            default -> Component.translatable("washdown.job.error.no_corners");
        };
        int color = p.status() == JobDataS2C.STATUS_OK ? p.amount() > 0 ? Palette.SUCCESS : Palette.WARNING : Palette.ERROR;
        ThemeText.text(g, this.font, ThemeText.fit(this.font, status, width), x, y, color);
        y += Metrics.LINE_HEIGHT;
        if (!this.data.manage()) {
            ThemeText.text(g, this.font, ThemeText.fit(this.font, Component.translatable("washdown.job.error.permission"), width), x, y, Palette.ERROR);
        } else if (flatWarning(p)) {
            ThemeText.text(g, this.font, ThemeText.fit(this.font, Component.translatable(KEY + "flat"), width), x, y, Palette.WARNING);
        }
        y += Metrics.LINE_HEIGHT + Metrics.SECTION_GAP;
        ThemeDraw.sectionTitle(g, this.font, Component.translatable(KEY + "name"), x, y, width);
        y += Metrics.SECTION_HEIGHT + Metrics.CONTROL_HEIGHT + 3;
        for (FormattedCharSequence line : this.nameHint) {
            ThemeText.text(g, this.font, line, x, y, Palette.TEXT_FAINT);
            y += Metrics.LINE_HEIGHT;
        }
    }

    private void renderOverview(GuiGraphicsExtractor g) {
        ThemeDraw.verticalSeparator(g, this.detailX - PAD / 2, this.bodyTop + PAD, this.bodyBottom - PAD);
        int x = this.detailX;
        int width = this.right - PAD - x;
        int y = this.bodyTop + PAD;
        JobDataS2C.Row row = this.row();
        if (row == null) {
            int line = y;
            for (FormattedCharSequence text : this.font.split(Component.translatable(KEY + "empty"), width)) {
                ThemeText.text(g, this.font, text, x, line, Palette.TEXT_MUTED);
                line += Metrics.LINE_HEIGHT;
            }
            return;
        }
        ThemeDraw.sectionTitle(g, this.font, Component.literal(row.name()), x, y, width);
        y += Metrics.SECTION_HEIGHT;
        String size = String.format(Locale.ROOT, "%d x %d x %d", row.sizeX(), row.sizeY(), row.sizeZ());
        Component where = row.distance() < 0 ? Component.translatable(KEY + "elsewhere") : Component.translatable(KEY + "distance", row.distance());
        ThemeText.text(g, this.font, ThemeText.fit(this.font, Component.translatable(KEY + "size_short", size, where), width), x, y, Palette.TEXT_MUTED);
        y += Metrics.LINE_HEIGHT;
        Component dirt = row.amount() > 0 ? Component.translatable(KEY + "faces", row.faces(), row.amount()) : Component.translatable(KEY + "no_dirt");
        ThemeText.text(g, this.font, ThemeText.fit(this.font, dirt, width), x, y, row.amount() > 0 ? Palette.TEXT_MUTED : Palette.WARNING);
        y += Metrics.LINE_HEIGHT;
        for (FormattedCharSequence line : this.stateLines) {
            ThemeText.text(g, this.font, line, x, y, row.pilot().isEmpty() ? Palette.TEXT_MUTED : Palette.SUCCESS);
            y += Metrics.LINE_HEIGHT;
        }
        y = this.detailButtonsBottom + PAD;
        ThemeDraw.sectionTitle(g, this.font, Component.translatable(KEY + "board"), x, y, width);
        y += Metrics.SECTION_HEIGHT;
        if (row.board().isEmpty()) {
            ThemeText.text(g, this.font, ThemeText.fit(this.font, Component.translatable(KEY + "board_empty"), width), x, y, Palette.TEXT_FAINT);
            return;
        }
        int rank = 0;
        for (JobDataS2C.Line line : row.board()) {
            if (y + Metrics.LINE_HEIGHT > this.bodyBottom) {
                break;
            }
            rank++;
            String stats = String.format(Locale.ROOT, "%d  %s  %d %%  ", line.score(), JobHud.clock(line.ticks()), line.cover() / 10)
                    + Component.translatable(KEY + "speed", CleaningSpeed.label(line.speed())).getString();
            int nameWidth = Math.max(24, width - this.font.width(stats) - this.font.width(rank + ". ") - 12);
            ThemeText.text(g, this.font, rank + ". " + ThemeText.fit(this.font, line.name(), nameWidth), x, y, rank == 1 ? Palette.ACCENT : Palette.TEXT);
            ThemeText.textRight(g, this.font, stats, this.right - PAD, y, Palette.TEXT_MUTED);
            y += Metrics.LINE_HEIGHT;
        }
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(null);
    }
}
