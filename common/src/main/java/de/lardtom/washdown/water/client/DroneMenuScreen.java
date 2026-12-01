package de.lardtom.washdown.water.client;

import de.lardtom.washdown.client.osd.WashdownConfigTab;
import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.platform.ClientServices;
import de.lardtom.washdown.sim.water.LanceAngle;
import de.lardtom.washdown.sim.water.Nozzle;
import de.lardtom.washdown.water.net.DroneMenuC2S;
import de.lardtom.propwash.ui.client.theme.Metrics;
import de.lardtom.propwash.ui.client.theme.Palette;
import de.lardtom.propwash.ui.client.theme.ThemeDraw;
import de.lardtom.propwash.ui.client.theme.ThemeText;
import de.lardtom.propwash.ui.client.theme.ThemedScreen;
import de.lardtom.propwash.ui.client.widget.FlatButton;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.Locale;

public final class DroneMenuScreen extends Screen implements ThemedScreen {
    public static final double REACH = 8.0;
    private static final int MAX_WIDTH = 340;
    private static final int PAD = 8;

    private final WashDrone drone;
    private FlatButton pickUp;
    private FlatButton detach;
    private int left;
    private int top;
    private int right;
    private int bottom;
    private int footerTop;
    private int nozzleY;
    private int angleY;
    private int hoseY;
    private List<FormattedCharSequence> angleHint = List.of();

    public DroneMenuScreen(WashDrone drone) {
        super(Component.translatable("washdown.water.menu.title", drone.label()));
        this.drone = drone;
    }

    private static Component hint(Nozzle nozzle) {
        return Component.translatable("washdown.water.nozzle." + nozzle.name().toLowerCase(Locale.ROOT) + ".hint");
    }

    private void send(int action, int value) {
        ClientServices.PLATFORM.sendToServer(new DroneMenuC2S(this.drone.getId(), action, value));
    }

    @Override
    protected void init() {
        int w = Math.min(this.width - 16, MAX_WIDTH);
        int x0 = (this.width - w) / 2;
        int inner = w - 2 * PAD;
        int nozzleLines = 1;
        for (Nozzle each : Nozzle.values()) {
            nozzleLines = Math.max(nozzleLines, this.font.split(hint(each), inner).size());
        }
        this.angleHint = this.font.split(Component.translatable("washdown.water.menu.angle_hint"), inner);
        int nozzleRow = Metrics.HEADER_HEIGHT + PAD + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP;
        int angleRow = nozzleRow + Metrics.CONTROL_HEIGHT + 3 + nozzleLines * Metrics.LINE_HEIGHT + PAD + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP;
        int hoseRow = angleRow + Metrics.CONTROL_HEIGHT + 3 + this.angleHint.size() * Metrics.LINE_HEIGHT + PAD;
        int needed = hoseRow + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP + Metrics.CONTROL_HEIGHT + PAD + Metrics.FOOTER_HEIGHT;
        int h = Math.min(this.height - 12, needed);
        this.left = x0;
        this.right = this.left + w;
        this.top = (this.height - h) / 2;
        this.bottom = this.top + h;
        this.footerTop = this.bottom - Metrics.FOOTER_HEIGHT;
        int x = this.left + PAD;
        this.nozzleY = this.top + nozzleRow;
        Nozzle[] nozzles = Nozzle.values();
        int bw = (inner - Metrics.GAP * (nozzles.length - 1)) / nozzles.length;
        for (int i = 0; i < nozzles.length; i++) {
            Nozzle nozzle = nozzles[i];
            this.addRenderableWidget(new FlatButton(x + i * (bw + Metrics.GAP), this.nozzleY, bw, Metrics.CONTROL_HEIGHT,
                    Component.translatable("washdown.water.nozzle." + nozzle.name().toLowerCase(Locale.ROOT)), FlatButton.Style.TAB,
                    () -> this.drone.water().nozzle() == nozzle, () -> this.send(DroneMenuC2S.NOZZLE, nozzle.ordinal())));
        }
        this.angleY = this.top + angleRow;
        int presets = LanceAngle.PRESETS.length;
        int aw = (inner - Metrics.GAP * (presets - 1)) / presets;
        for (int i = 0; i < presets; i++) {
            int index = i;
            this.addRenderableWidget(new FlatButton(x + i * (aw + Metrics.GAP), this.angleY, aw, Metrics.CONTROL_HEIGHT,
                    Component.translatable("washdown.water.menu.angle_value", String.format(Locale.ROOT, "%+.0f", LanceAngle.PRESETS[i])),
                    FlatButton.Style.TAB, () -> this.drone.water().presetIndex() == index, () -> this.send(DroneMenuC2S.ANGLE, index)));
        }
        this.hoseY = this.top + hoseRow;
        Component detach = Component.translatable("washdown.water.menu.detach");
        int dw = Math.max(90, this.font.width(detach) + 16);
        this.detach = new FlatButton(this.right - PAD - dw, this.hoseY + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP, dw,
                Metrics.CONTROL_HEIGHT, detach, FlatButton.Style.DANGER, () -> this.send(DroneMenuC2S.DISCONNECT, 0));
        this.addRenderableWidget(this.detach);
        int buttonY = this.footerTop + (Metrics.FOOTER_HEIGHT - Metrics.CONTROL_HEIGHT) / 2;
        Component close = Component.translatable("washdown.water.menu.close");
        int cw = Math.max(60, this.font.width(close) + 16);
        this.addRenderableWidget(new FlatButton(this.right - PAD - cw, buttonY, cw, Metrics.CONTROL_HEIGHT, close, FlatButton.Style.NORMAL, this::onClose));
        Component pick = Component.translatable("washdown.water.menu.pick_up");
        int pw = Math.max(70, this.font.width(pick) + 16);
        this.pickUp = new FlatButton(this.right - PAD - cw - Metrics.GAP - pw, buttonY, pw, Metrics.CONTROL_HEIGHT, pick, FlatButton.Style.NORMAL, () -> {
            this.send(DroneMenuC2S.PICK_UP, 0);
            this.onClose();
        });
        this.addRenderableWidget(this.pickUp);
        Component osd = Component.translatable("washdown.water.menu.osd");
        int ow = Math.min(this.right - PAD - cw - Metrics.GAP - pw - Metrics.GAP - (this.left + PAD), Math.max(70, this.font.width(osd) + 16));
        this.addRenderableWidget(new FlatButton(this.left + PAD, buttonY, ow, Metrics.CONTROL_HEIGHT, osd, FlatButton.Style.NORMAL,
                this::openSettings));
        this.updateStates();
    }

    private void openSettings() {
        if (!WashdownConfigTab.open(this) && this.minecraft.player != null) {
            this.minecraft.player.sendOverlayMessage(Component.translatable("washdown.tab.unavailable"));
        }
    }

    private void updateStates() {
        if (this.pickUp != null && this.minecraft != null && this.minecraft.player != null) {
            this.pickUp.active = this.drone.canPickUp(this.minecraft.player);
        }
        if (this.detach != null) {
            this.detach.active = this.drone.water().connected();
        }
    }

    @Override
    public void tick() {
        if (this.drone.isRemoved() || this.minecraft.player == null || this.minecraft.player.distanceTo(this.drone) > REACH * 1.5
                && this.drone.pilotId() != this.minecraft.player.getId()) {
            this.onClose();
            return;
        }
        this.updateStates();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        ThemeDraw.backdrop(g, this.width, this.height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        ThemeDraw.window(g, this.left, this.top, this.right, this.bottom);
        ThemeDraw.brandedHeader(g, this.font, this.left, this.top, this.right, Metrics.HEADER_HEIGHT, this.title, this.right - PAD);
        int x = this.left + PAD;
        int width = this.right - this.left - 2 * PAD;
        int y = this.top + Metrics.HEADER_HEIGHT + PAD;
        ThemeDraw.sectionTitle(g, this.font, Component.translatable("washdown.water.menu.nozzle"), x, y, width);
        Nozzle nozzle = this.drone.water().nozzle();
        int lineY = this.nozzleY + Metrics.CONTROL_HEIGHT + 3;
        for (FormattedCharSequence line : this.font.split(hint(nozzle), width)) {
            ThemeText.text(g, this.font, line, x, lineY, Palette.TEXT_FAINT);
            lineY += Metrics.LINE_HEIGHT;
        }
        ThemeDraw.sectionTitle(g, this.font, Component.translatable("washdown.water.menu.angle"), x,
                this.angleY - Metrics.SECTION_HEIGHT - Metrics.SECTION_GAP, width);
        lineY = this.angleY + Metrics.CONTROL_HEIGHT + 3;
        for (FormattedCharSequence line : this.angleHint) {
            ThemeText.text(g, this.font, line, x, lineY, Palette.TEXT_FAINT);
            lineY += Metrics.LINE_HEIGHT;
        }
        ThemeDraw.sectionTitle(g, this.font, Component.translatable("washdown.water.menu.hose"), x, this.hoseY, width);
        Component hose = this.drone.pumpPos()
                .map(p -> (Component) Component.translatable("washdown.water.menu.hose_on", p.getX() + " " + p.getY() + " " + p.getZ()))
                .orElse(Component.translatable("washdown.water.menu.hose_off"));
        int rowY = this.hoseY + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP;
        ThemeText.text(g, this.font, hose, x, Metrics.textY(rowY, Metrics.CONTROL_HEIGHT), this.drone.water().connected() ? Palette.SUCCESS : Palette.TEXT_MUTED);
        ThemeDraw.footerBar(g, this.left, this.footerTop, this.right, this.bottom);
        super.extractRenderState(g, mouseX, mouseY, a);
        ThemeDraw.windowBorder(g, this.left, this.top, this.right, this.bottom);
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(null);
    }
}
