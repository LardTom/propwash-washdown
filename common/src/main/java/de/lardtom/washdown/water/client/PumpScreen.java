package de.lardtom.washdown.water.client;

import de.lardtom.washdown.drone.WashDrone;
import de.lardtom.washdown.platform.ClientServices;
import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.sim.water.WaterPhysics;
import de.lardtom.washdown.water.PumpBlockEntity;
import de.lardtom.washdown.water.net.PumpActionC2S;
import de.lardtom.propwash.ui.client.theme.Metrics;
import de.lardtom.propwash.ui.client.theme.Palette;
import de.lardtom.propwash.ui.client.theme.ThemeDraw;
import de.lardtom.propwash.ui.client.theme.ThemeText;
import de.lardtom.propwash.ui.client.theme.ThemedScreen;
import de.lardtom.propwash.ui.client.widget.FlatButton;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class PumpScreen extends Screen implements ThemedScreen {
    public static final int MAX_DRONES = 4;
    private static final int MAX_WIDTH = 330;
    private static final int PAD = 8;

    private final BlockPos pos;
    private final List<Row> rows = new ArrayList<>();
    private int left;
    private int top;
    private int right;
    private int bottom;
    private int footerTop;
    private int pressureY;
    private int tankY;
    private int hoseY;
    private List<FormattedCharSequence> pressureHint = List.of();

    public PumpScreen(BlockPos pos) {
        super(Component.translatable("washdown.water.pump.title"));
        this.pos = pos.immutable();
    }

    private record Row(int id, String label, double distance, boolean connected) {
    }

    private @Nullable PumpBlockEntity pump() {
        return this.minecraft != null && this.minecraft.level != null && this.minecraft.level.getBlockEntity(this.pos) instanceof PumpBlockEntity be
                ? be : null;
    }

    private List<Row> scan() {
        List<Row> out = new ArrayList<>();
        PumpBlockEntity pump = this.pump();
        if (pump == null || this.minecraft.level == null) {
            return out;
        }
        double length = WashdownRules.hoseLength(this.minecraft.level);
        Vec3 outlet = pump.outlet();
        for (WashDrone drone : this.minecraft.level.getEntitiesOfClass(WashDrone.class, new AABB(this.pos).inflate(length + 8.0))) {
            Vector3d port = drone.water().portWorld(new Vector3d());
            double distance = outlet.distanceTo(new Vec3(port.x, port.y, port.z));
            boolean connected = drone.pumpPos().map(this.pos::equals).orElse(false);
            if (connected || distance <= length) {
                out.add(new Row(drone.getId(), drone.label(), distance, connected));
            }
        }
        out.sort(Comparator.comparing(Row::connected).reversed().thenComparingDouble(Row::distance));
        return out.size() > MAX_DRONES ? new ArrayList<>(out.subList(0, MAX_DRONES)) : out;
    }

    private void send(int action, int value) {
        ClientServices.PLATFORM.sendToServer(new PumpActionC2S(this.pos, action, value));
    }

    @Override
    protected void init() {
        int w = Math.min(this.width - 16, MAX_WIDTH);
        this.pressureHint = this.font.split(Component.translatable("washdown.water.pump.pressure_hint"), w - 2 * PAD);
        int pressureRow = Metrics.HEADER_HEIGHT + PAD + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP;
        int tankRow = pressureRow + Metrics.CONTROL_HEIGHT + 2 + this.pressureHint.size() * Metrics.LINE_HEIGHT + Metrics.GAP;
        int hoseRow = tankRow + Metrics.CONTROL_HEIGHT + Metrics.GAP + Metrics.LINE_HEIGHT + PAD;
        int shownRows = Math.max(1, this.scan().size());
        int needed = hoseRow + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP + shownRows * (Metrics.ROW_HEIGHT + 2) + PAD + Metrics.FOOTER_HEIGHT;
        int h = Math.min(this.height - 12, needed);
        this.left = (this.width - w) / 2;
        this.right = this.left + w;
        this.top = (this.height - h) / 2;
        this.bottom = this.top + h;
        this.footerTop = this.bottom - Metrics.FOOTER_HEIGHT;
        this.pressureY = this.top + pressureRow;
        int bw = 20;
        int px = this.right - PAD - bw;
        this.addRenderableWidget(new FlatButton(px, this.pressureY, bw, Metrics.CONTROL_HEIGHT, Component.literal("+"), FlatButton.Style.NORMAL,
                () -> this.changePressure(WaterPhysics.PUMP_STEP)));
        this.addRenderableWidget(new FlatButton(px - 64 - bw, this.pressureY, bw, Metrics.CONTROL_HEIGHT, Component.literal("-"),
                FlatButton.Style.NORMAL, () -> this.changePressure(-WaterPhysics.PUMP_STEP)));
        this.tankY = this.top + tankRow;
        Component refill = Component.translatable("washdown.water.pump.refill");
        int rw = Math.max(64, this.font.width(refill) + 16);
        FlatButton fill = new FlatButton(this.right - PAD - rw, this.tankY, rw, Metrics.CONTROL_HEIGHT, refill, FlatButton.Style.PRIMARY,
                () -> this.send(PumpActionC2S.REFILL, 0));
        PumpBlockEntity pump = this.pump();
        fill.active = pump != null && !pump.unlimited();
        this.addRenderableWidget(fill);
        this.hoseY = this.top + hoseRow;
        this.rows.clear();
        this.rows.addAll(this.scan());
        int rowY = this.hoseY + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP;
        Component connect = Component.translatable("washdown.water.pump.connect");
        Component detach = Component.translatable("washdown.water.pump.detach");
        int cw = Math.max(80, Math.max(this.font.width(connect), this.font.width(detach)) + 16);
        for (Row row : this.rows) {
            Component label = row.connected() ? detach : connect;
            FlatButton.Style style = row.connected() ? FlatButton.Style.DANGER : FlatButton.Style.PRIMARY;
            this.addRenderableWidget(new FlatButton(this.right - PAD - cw, rowY, cw, Metrics.CONTROL_HEIGHT, label, style,
                    () -> this.send(row.connected() ? PumpActionC2S.DISCONNECT : PumpActionC2S.CONNECT, row.id())));
            rowY += Metrics.ROW_HEIGHT + 2;
        }
        Component close = Component.translatable("washdown.water.pump.close");
        int closeWidth = Math.max(60, this.font.width(close) + 16);
        int buttonY = this.footerTop + (Metrics.FOOTER_HEIGHT - Metrics.CONTROL_HEIGHT) / 2;
        this.addRenderableWidget(new FlatButton(this.right - PAD - closeWidth, buttonY, closeWidth, Metrics.CONTROL_HEIGHT, close,
                FlatButton.Style.NORMAL, this::onClose));
    }

    private void changePressure(int delta) {
        PumpBlockEntity pump = this.pump();
        if (pump != null) {
            this.send(PumpActionC2S.PRESSURE, Math.max(WaterPhysics.PUMP_MIN, Math.min(WaterPhysics.PUMP_MAX, pump.pressure() + delta)));
        }
    }

    @Override
    public void tick() {
        PumpBlockEntity pump = this.pump();
        if (pump == null || this.minecraft.player == null
                || this.minecraft.player.distanceToSqr(Vec3.atCenterOf(this.pos)) > PumpBlockEntity.REACH * PumpBlockEntity.REACH * 1.5) {
            this.onClose();
            return;
        }
        List<Row> now = this.scan();
        if (!sameRows(now, this.rows)) {
            this.rebuildWidgets();
        }
    }

    private static boolean sameRows(List<Row> a, List<Row> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).id() != b.get(i).id() || a.get(i).connected() != b.get(i).connected() || !Objects.equals(a.get(i).label(), b.get(i).label())) {
                return false;
            }
        }
        return true;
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
        PumpBlockEntity pump = this.pump();
        int x = this.left + PAD;
        int width = this.right - this.left - 2 * PAD;
        int y = this.top + Metrics.HEADER_HEIGHT + PAD;
        ThemeDraw.sectionTitle(g, this.font, Component.translatable("washdown.water.pump.section"), x, y, width);
        if (pump != null) {
            ThemeText.text(g, this.font, Component.translatable("washdown.water.pump.pressure"), x, Metrics.textY(this.pressureY, Metrics.CONTROL_HEIGHT),
                    Palette.TEXT);
            ThemeText.textCentered(g, this.font, Component.translatable("washdown.water.pump.pressure_value", pump.pressure()), this.right - PAD - 20 - 32,
                    Metrics.textY(this.pressureY, Metrics.CONTROL_HEIGHT), Palette.ACCENT);
            int lineY = this.pressureY + Metrics.CONTROL_HEIGHT + 2;
            for (FormattedCharSequence line : this.pressureHint) {
                ThemeText.text(g, this.font, line, x, lineY, Palette.TEXT_FAINT);
                lineY += Metrics.LINE_HEIGHT;
            }
            ThemeText.text(g, this.font, Component.translatable("washdown.water.pump.tank"), x, Metrics.textY(this.tankY, Metrics.CONTROL_HEIGHT),
                    Palette.TEXT);
            Component tank;
            double fraction;
            if (pump.unlimited()) {
                tank = Component.translatable("washdown.water.pump.tank_unlimited");
                fraction = 1.0;
            } else {
                tank = Component.translatable("washdown.water.pump.tank_value", String.format(Locale.ROOT, "%.1f", pump.water()), pump.limit());
                fraction = pump.water() / Math.max(1, pump.limit());
            }
            int barX = x + 40;
            int barRight = this.right - PAD - 80;
            ThemeDraw.valueBar(g, barX, this.tankY + 3, barRight, this.tankY + Metrics.CONTROL_HEIGHT - 3, fraction,
                    fraction < 0.15 ? Palette.ERROR : Palette.INFO);
            ThemeText.text(g, this.font, tank, x, this.tankY + Metrics.CONTROL_HEIGHT + 2, Palette.TEXT_MUTED);
            ThemeText.textRight(g, this.font, Component.translatable("washdown.water.pump.used", String.format(Locale.ROOT, "%.1f", pump.used())),
                    this.right - PAD, this.tankY + Metrics.CONTROL_HEIGHT + 2, Palette.TEXT_FAINT);
        }
        int length = this.minecraft.level == null ? WashdownRules.HOSE_LENGTH_DEFAULT : WashdownRules.hoseLength(this.minecraft.level);
        ThemeDraw.sectionTitle(g, this.font, Component.translatable("washdown.water.pump.hose", length), x, this.hoseY, width);
        int rowY = this.hoseY + Metrics.SECTION_HEIGHT + Metrics.SECTION_GAP;
        if (this.rows.isEmpty()) {
            ThemeText.wrapped(g, this.font, Component.translatable("washdown.water.pump.none", length - 1), x, rowY + 2, width, Palette.TEXT_FAINT);
        }
        for (Row row : this.rows) {
            Component text = Component.translatable("washdown.water.pump.drone_row", row.label(), String.format(Locale.ROOT, "%.0f", row.distance()));
            ThemeText.text(g, this.font, text, x, Metrics.textY(rowY, Metrics.CONTROL_HEIGHT), row.connected() ? Palette.SUCCESS : Palette.TEXT);
            rowY += Metrics.ROW_HEIGHT + 2;
        }
        ThemeDraw.footerBar(g, this.left, this.footerTop, this.right, this.bottom);
        ThemeDraw.footerText(g, this.font, Component.translatable("washdown.water.pump.footer"), this.left + PAD, this.footerTop, Metrics.FOOTER_HEIGHT,
                this.right - this.left - 2 * PAD - 80, Palette.TEXT_FAINT);
        super.extractRenderState(g, mouseX, mouseY, a);
        ThemeDraw.windowBorder(g, this.left, this.top, this.right, this.bottom);
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(null);
    }
}
