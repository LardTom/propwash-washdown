package de.lardtom.washdown.dirt.client;

import de.lardtom.propwash.ui.client.theme.Metrics;
import de.lardtom.propwash.ui.client.theme.Palette;
import de.lardtom.propwash.ui.client.theme.ThemeDraw;
import de.lardtom.propwash.ui.client.theme.ThemeStats;
import de.lardtom.propwash.ui.client.theme.ThemeText;
import de.lardtom.propwash.ui.client.theme.ThemedScreen;
import de.lardtom.propwash.ui.client.widget.FlatButton;
import de.lardtom.propwash.ui.client.widget.ScrollPanel;
import de.lardtom.washdown.dirt.CannonSettings;
import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.dirt.DirtRegistry;
import de.lardtom.washdown.dirt.net.CannonSettingsC2S;
import de.lardtom.washdown.platform.ClientServices;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class DirtCannonScreen extends Screen implements ThemedScreen {
    public static final String KEY = "washdown.dirt.screen.";
    private static final int MAX_WIDTH = 300;
    private static final int PAD = 8;
    private static final int ROW_GAP = 4;
    private static final int KIND_COLUMNS = 3;
    private static final int SWATCH = 6;

    private final InteractionHand hand;
    private CannonSettings settings;
    private int left;
    private int top;
    private int right;
    private int bottom;
    private int bodyTop;
    private int bodyBottom;
    private @Nullable ScrollPanel panel;
    private final List<FlatButton> kindButtons = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private List<FormattedCharSequence> hint = List.of();
    private int hintY;
    private int amountY;
    private int amountBarLeft;
    private int amountBarRight;

    private record Label(Component text, int contentY) {
    }

    public DirtCannonScreen(InteractionHand hand) {
        super(Component.translatable(KEY + "title"));
        this.hand = hand;
        this.settings = CannonSettings.read(this.stack());
    }

    private ItemStack stack() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getItemInHand(this.hand);
    }

    public CannonSettings settings() {
        return this.settings;
    }

    @Override
    protected void init() {
        this.kindButtons.clear();
        this.labels.clear();
        int w = Math.min(this.width - 16, MAX_WIDTH);
        this.left = (this.width - w) / 2;
        this.right = this.left + w;
        int inner = w - 2 * PAD - Metrics.SCROLLBAR_WIDTH - 2;
        int x0 = this.left + PAD;
        int content = 0;
        List<Integer> positions = new ArrayList<>();
        content += PAD;
        this.labels.add(new Label(Component.translatable(KEY + "kind"), content));
        content += Metrics.SECTION_HEIGHT;
        int kindWidth = (inner - (KIND_COLUMNS - 1) * ROW_GAP) / KIND_COLUMNS;
        DirtKind[] kinds = DirtKind.values();
        int kindTop = content;
        for (int i = 0; i < kinds.length; i++) {
            positions.add(kindTop + (i / KIND_COLUMNS) * (Metrics.CONTROL_HEIGHT + ROW_GAP));
        }
        content = kindTop + ((kinds.length + KIND_COLUMNS - 1) / KIND_COLUMNS) * (Metrics.CONTROL_HEIGHT + ROW_GAP);
        this.hint = ThemeText.balanced(this.font, Component.translatable(this.settings.kind().langKey() + ".hint"), Math.max(40, inner));
        this.hintY = content;
        content += Math.max(2, this.hint.size()) * Metrics.LINE_HEIGHT + Metrics.SECTION_GAP;
        this.labels.add(new Label(Component.translatable(KEY + "size"), content));
        content += Metrics.SECTION_HEIGHT;
        int sizeTop = content;
        content += Metrics.CONTROL_HEIGHT + Metrics.SECTION_GAP;
        this.labels.add(new Label(Component.translatable(KEY + "amount"), content));
        content += Metrics.SECTION_HEIGHT;
        this.amountY = content;
        content += Metrics.CONTROL_HEIGHT + PAD;

        int header = Metrics.HEADER_HEIGHT;
        int footer = Metrics.FOOTER_HEIGHT;
        int room = Math.max(60, this.height - 8 - header - footer);
        int body = Math.min(content, room);
        int h = header + body + footer;
        this.top = Math.max(4, (this.height - h) / 2);
        this.bottom = this.top + h;
        this.bodyTop = this.top + header;
        this.bodyBottom = this.bodyTop + body;
        ScrollPanel scroll = new ScrollPanel(this.left, this.bodyTop, w - 1, body, 0.0);
        this.panel = scroll;

        for (int i = 0; i < kinds.length; i++) {
            DirtKind kind = kinds[i];
            int col = i % KIND_COLUMNS;
            FlatButton button = new FlatButton(x0 + col * (kindWidth + ROW_GAP), this.bodyTop + positions.get(i), kindWidth, Metrics.CONTROL_HEIGHT,
                    Component.translatable(kind.langKey()), FlatButton.Style.NORMAL, () -> this.settings.kind() == kind, () -> this.pick(kind));
            button.setTooltip(Tooltip.create(Component.translatable(kind.langKey() + ".hint")));
            this.kindButtons.add(this.addRenderableWidget(scroll.add(button)));
        }
        CannonSettings.Size[] sizes = CannonSettings.Size.values();
        int sizeWidth = (inner - (sizes.length - 1) * ROW_GAP) / sizes.length;
        for (int i = 0; i < sizes.length; i++) {
            CannonSettings.Size size = sizes[i];
            FlatButton button = new FlatButton(x0 + i * (sizeWidth + ROW_GAP), this.bodyTop + sizeTop, sizeWidth, Metrics.CONTROL_HEIGHT,
                    Component.translatable(size.langKey()), FlatButton.Style.NORMAL, () -> this.settings.size() == size, () -> this.pick(size));
            button.setTooltip(Tooltip.create(Component.translatable(KEY + "size.tooltip", Math.round(size.radius() * 100.0))));
            this.addRenderableWidget(scroll.add(button));
        }
        int step = Metrics.CONTROL_HEIGHT + 6;
        FlatButton less = new FlatButton(x0, this.bodyTop + this.amountY, step, Metrics.CONTROL_HEIGHT, Component.literal("−"), FlatButton.Style.NORMAL,
                () -> this.amount(-1));
        less.setTooltip(Tooltip.create(Component.translatable(KEY + "amount.less")));
        FlatButton more = new FlatButton(x0 + inner - step, this.bodyTop + this.amountY, step, Metrics.CONTROL_HEIGHT, Component.literal("+"),
                FlatButton.Style.NORMAL, () -> this.amount(1));
        more.setTooltip(Tooltip.create(Component.translatable(KEY + "amount.more")));
        this.addRenderableWidget(scroll.add(less));
        this.addRenderableWidget(scroll.add(more));
        this.amountBarLeft = x0 + step + ROW_GAP;
        this.amountBarRight = x0 + inner - step - ROW_GAP;
        scroll.setContentHeight(content);

        Component done = Component.translatable(KEY + "done");
        int doneWidth = Math.max(56, this.font.width(done) + 20);
        int buttonY = this.bottom - footer + (footer - Metrics.CONTROL_HEIGHT) / 2;
        this.addRenderableWidget(new FlatButton(this.right - Metrics.PADDING - doneWidth, buttonY, doneWidth, Metrics.CONTROL_HEIGHT, done,
                FlatButton.Style.PRIMARY, this::onClose));
    }

    private void pick(DirtKind kind) {
        this.apply(new CannonSettings(kind, this.settings.size(), this.settings.amount()));
        this.rebuildWidgets();
    }

    private void pick(CannonSettings.Size size) {
        this.apply(new CannonSettings(this.settings.kind(), size, this.settings.amount()));
    }

    private void amount(int delta) {
        this.apply(new CannonSettings(this.settings.kind(), this.settings.size(), this.settings.amount() + delta));
    }

    private void apply(CannonSettings next) {
        this.settings = next;
        ItemStack stack = this.stack();
        if (stack.is(DirtRegistry.cannon())) {
            next.write(stack);
        }
        ClientServices.PLATFORM.sendToServer(new CannonSettingsC2S(this.hand == InteractionHand.OFF_HAND, next.kind().code(), next.size().ordinal(),
                next.amount()));
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.stack().is(DirtRegistry.cannon())) {
            this.onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.panel != null && mouseY >= this.bodyTop && mouseY < this.bodyBottom && this.panel.scroll(scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (this.panel != null && this.panel.mouseClicked(event.x(), event.y())) {
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (this.panel != null && this.panel.mouseDragged(event.y())) {
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (this.panel != null) {
            this.panel.mouseReleased();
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
        ThemeDraw.brandedHeader(g, this.font, this.left, this.top, this.right, Metrics.HEADER_HEIGHT, this.title, this.right - 8);
        ScrollPanel scroll = this.panel;
        int offset = scroll == null ? 0 : scroll.offset();
        int x0 = this.left + PAD;
        int width = this.right - this.left - 2 * PAD - Metrics.SCROLLBAR_WIDTH - 2;
        g.enableScissor(this.left, this.bodyTop, this.right, this.bodyBottom);
        for (Label label : this.labels) {
            ThemeDraw.sectionTitle(g, this.font, label.text(), x0, this.bodyTop + label.contentY() - offset, width);
        }
        int y = this.bodyTop + this.hintY - offset;
        for (FormattedCharSequence line : this.hint) {
            ThemeText.text(g, this.font, line, x0, y, Palette.TEXT_MUTED);
            y += Metrics.LINE_HEIGHT;
        }
        int barTop = this.bodyTop + this.amountY - offset;
        ThemeDraw.valueBar(g, this.amountBarLeft, barTop + 2, this.amountBarRight, barTop + Metrics.CONTROL_HEIGHT - 2,
                this.settings.amount() / (double) DirtFace.MAX_AMOUNT, 0xFF000000 | this.settings.kind().color());
        ThemeText.textCentered(g, this.font, Component.translatable(KEY + "amount.value", this.settings.amount(), DirtFace.MAX_AMOUNT),
                (this.amountBarLeft + this.amountBarRight) / 2, Metrics.textY(barTop, Metrics.CONTROL_HEIGHT), Palette.TEXT);
        g.disableScissor();
        ThemeDraw.footerBar(g, this.left, this.bottom - Metrics.FOOTER_HEIGHT, this.right, this.bottom);
        Component fire = Component.translatable(KEY + "fire", Component.keybind("key.use"));
        ThemeText.fitted(g, this.font, fire, this.left + Metrics.PADDING, Metrics.textY(this.bottom - Metrics.FOOTER_HEIGHT, Metrics.FOOTER_HEIGHT),
                this.right - this.left - 2 * Metrics.PADDING - 70, Palette.TEXT_FAINT);
        super.extractRenderState(g, mouseX, mouseY, a);
        g.enableScissor(this.left, this.bodyTop, this.right, this.bodyBottom);
        for (int i = 0; i < this.kindButtons.size(); i++) {
            FlatButton button = this.kindButtons.get(i);
            if (button.visible) {
                int sy = button.getY() + (button.getHeight() - SWATCH) / 2;
                g.fill(button.getX() + 4, sy, button.getX() + 4 + SWATCH, sy + SWATCH, 0xFF000000 | DirtKind.byCode(i).color());
            }
        }
        g.disableScissor();
        if (scroll != null) {
            scroll.extractScrollbar(g);
        }
        ThemeDraw.windowBorder(g, this.left, this.top, this.right, this.bottom);
    }
}
