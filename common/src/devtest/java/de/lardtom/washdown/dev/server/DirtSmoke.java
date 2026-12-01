package de.lardtom.washdown.dev.server;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.DataResult;
import de.lardtom.washdown.dirt.CannonSettings;
import de.lardtom.washdown.dirt.DirtCannonItem;
import de.lardtom.washdown.dirt.DirtClump;
import de.lardtom.washdown.dirt.DirtFace;
import de.lardtom.washdown.dirt.DirtKind;
import de.lardtom.washdown.dirt.DirtMap;
import de.lardtom.washdown.dirt.DirtRegistry;
import de.lardtom.washdown.dirt.DirtStore;
import de.lardtom.washdown.platform.Services;
import de.lardtom.washdown.water.Cleaning;
import de.lardtom.washdown.water.JetHit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

public final class DirtSmoke {
    private static final int OFFSET_X = 96;
    private static final int WALL_HALF = 3;
    private static final int WALL_HEIGHT = 6;
    private static final int WALL_Z = 6;
    private static final int BUILD = 5;
    private static final int FIRE = 10;
    private static final int HIT_TIMEOUT = 80;
    private static final int TICKS_PER_SECOND = 20;
    private static BlockPos column = BlockPos.ZERO;
    private static int ground;
    private static boolean built;
    private static boolean fired;
    private static boolean hit;
    private static boolean done;
    private static int firedAt = -1;
    private static int firstDirty;

    private DirtSmoke() {
    }

    public static void start(ServerLevel level, BlockPos spawn) {
        column = spawn.offset(OFFSET_X, 0, 0);
        force(level, true);
    }

    private static void force(ServerLevel level, boolean on) {
        for (int cx = (column.getX() - WALL_HALF - 2) >> 4; cx <= (column.getX() + WALL_HALF + 2) >> 4; cx++) {
            for (int cz = (column.getZ() - 4) >> 4; cz <= (column.getZ() + WALL_Z + 2) >> 4; cz++) {
                level.setChunkForced(cx, cz, on);
            }
        }
    }

    private static boolean ticking(ServerLevel level) {
        for (int dx = -WALL_HALF - 2; dx <= WALL_HALF + 2; dx += WALL_HALF + 2) {
            for (int dz = -4; dz <= WALL_Z + 2; dz++) {
                if (!level.isPositionEntityTicking(column.offset(dx, 0, dz))) {
                    return false;
                }
            }
        }
        return true;
    }

    public static boolean done() {
        return done;
    }

    public static void finish(MinecraftServer server) {
        force(server.overworld(), false);
    }

    public static void tick(ServerLevel level, int t, Consumer<String> line, Consumer<String> fail) {
        if (done) {
            return;
        }
        try {
            if (!built) {
                if (t >= BUILD && ticking(level)) {
                    build(level);
                    built = true;
                }
                return;
            }
            if (!fired && t >= FIRE) {
                fire(level, line, fail);
                fired = true;
                firedAt = t;
                return;
            }
            if (fired && !hit) {
                int dirty = dirtyCells(level);
                boolean flying = !level.getEntitiesOfClass(DirtClump.class, new AABB(column).inflate(16.0)).isEmpty();
                if (dirty > 0 && !flying) {
                    hit = true;
                    firstDirty = dirty;
                    String state = String.format(Locale.ROOT, "Dreckkanone: Klumpen trifft die Wand nach %d Ticks, %d schmutzige Zellen auf %d Flächen",
                            t - firedAt, dirty, dirtyFaces(level));
                    line.accept(state);
                    afterHit(level, line, fail);
                    done = true;
                } else if (t - firedAt > HIT_TIMEOUT) {
                    List<DirtClump> clumps = level.getEntitiesOfClass(DirtClump.class, new AABB(column).inflate(16.0));
                    String where = clumps.isEmpty() ? "-" : String.format(Locale.ROOT, "%.2f/%.2f/%.2f v=%s alter %d, Wand bei z=%d y=%d..%d",
                            clumps.getFirst().getX(), clumps.getFirst().getY(), clumps.getFirst().getZ(), clumps.getFirst().getDeltaMovement(),
                            clumps.getFirst().tickCount, column.getZ() + WALL_Z, ground, ground + WALL_HEIGHT - 1);
                    fail.accept("Dreckkanone trifft die Wand nicht: " + dirty + " Zellen, fliegt noch " + flying + " " + where);
                    done = true;
                }
            }
        } catch (RuntimeException e) {
            fail.accept("Schmutz-Test Ausnahme " + e);
            done = true;
        }
    }

    private static BlockPos wall(int dx, int dy) {
        return new BlockPos(column.getX() + dx, ground + dy, column.getZ() + WALL_Z);
    }

    private static void build(ServerLevel level) {
        ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ());
        for (int dx = -WALL_HALF; dx <= WALL_HALF; dx++) {
            for (int dy = 0; dy < WALL_HEIGHT; dy++) {
                level.setBlock(wall(dx, dy), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
        }
    }

    private static ServerPlayer shooter(ServerLevel level) {
        ServerPlayer player = Services.PLATFORM.fakePlayer(level, new GameProfile(UUID.fromString("00000000-0000-0000-0000-00000000002a"), "SmokeCannon"));
        player.snapTo(column.getX() + 0.5, ground, column.getZ() - 2.0, 0.0F, -4.0F);
        return player;
    }

    private static void fire(ServerLevel level, Consumer<String> line, Consumer<String> fail) {
        ServerPlayer player = shooter(level);
        ItemStack stack = new ItemStack(DirtRegistry.cannon());
        new CannonSettings(DirtKind.MOSS, CannonSettings.Size.LARGE, 14).write(stack);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        InteractionResult use = stack.getItem().use(level, player, InteractionHand.MAIN_HAND);
        if (use != InteractionResult.CONSUME || !player.isUsingItem()) {
            fail.accept("Benutzen startet die Dreckkanone nicht: " + use + ", benutzt " + player.isUsingItem());
        }
        stack.getItem().onUseTick(level, player, stack, DirtCannonItem.USE_TICKS);
        stack.getItem().onUseTick(level, player, stack, DirtCannonItem.USE_TICKS - 1);
        List<DirtClump> clumps = level.getEntitiesOfClass(DirtClump.class, new AABB(column).inflate(16.0));
        if (clumps.size() != 1) {
            fail.accept("Gehaltenes Benutzen feuert " + clumps.size() + " statt 1 Klumpen im ersten Abstand");
            return;
        }
        CannonSettings carried = clumps.getFirst().settings();
        if (carried.kind() != DirtKind.MOSS || carried.size() != CannonSettings.Size.LARGE || carried.amount() != 14) {
            fail.accept("Klumpen trägt falsche Einstellung: " + carried);
            return;
        }
        player.stopUsingItem();
        line.accept("Dreckkanone: Benutzen gehalten feuert einen Klumpen (Moos, groß, Menge 14)");
    }

    private static List<BlockPos> wallBlocks() {
        List<BlockPos> out = new ArrayList<>();
        for (int dx = -WALL_HALF; dx <= WALL_HALF; dx++) {
            for (int dy = 0; dy < WALL_HEIGHT; dy++) {
                out.add(wall(dx, dy));
            }
        }
        return out;
    }

    private static int dirtyCells(ServerLevel level) {
        DirtMap map = DirtStore.get(level).map();
        int cells = 0;
        for (BlockPos pos : wallBlocks()) {
            DirtFace face = map.get(pos, Direction.NORTH);
            if (face != null) {
                cells += face.dirtyCells();
            }
        }
        return cells;
    }

    private static int dirtyFaces(ServerLevel level) {
        DirtMap map = DirtStore.get(level).map();
        int faces = 0;
        for (BlockPos pos : wallBlocks()) {
            for (Direction dir : Direction.values()) {
                DirtFace face = map.get(pos, dir);
                if (face != null && face.dirty()) {
                    faces++;
                }
            }
        }
        return faces;
    }

    private static int units(ServerLevel level) {
        DirtMap map = DirtStore.get(level).map();
        int units = 0;
        for (BlockPos pos : wallBlocks()) {
            DirtFace face = map.get(pos, Direction.NORTH);
            if (face != null) {
                units += face.total();
            }
        }
        return units;
    }

    private static void afterHit(ServerLevel level, Consumer<String> line, Consumer<String> fail) {
        DirtStore store = DirtStore.get(level);
        if (!store.isDirty()) {
            fail.accept("Schmutzdaten nach dem Treffer nicht als geändert markiert");
        }
        saveLoad(level, line, fail);
        clean(level, line, fail);
        commands(level, line, fail);
        blocks(level, line, fail);
    }

    private static void saveLoad(ServerLevel level, Consumer<String> line, Consumer<String> fail) {
        DirtStore store = DirtStore.get(level);
        DataResult<Tag> encoded = DirtStore.TYPE.codec().encodeStart(NbtOps.INSTANCE, store);
        Tag tag = encoded.result().orElse(null);
        if (tag == null) {
            fail.accept("Schmutzdaten nicht gespeichert: " + encoded.error().map(Object::toString).orElse("?"));
            return;
        }
        DirtStore loaded = DirtStore.TYPE.codec().parse(NbtOps.INSTANCE, tag).result().orElse(null);
        if (loaded == null) {
            fail.accept("Schmutzdaten nicht geladen");
            return;
        }
        long[] before = store.map().encodeAll();
        long[] after = loaded.map().encodeAll();
        Arrays.sort(before);
        Arrays.sort(after);
        String state = String.format(Locale.ROOT, "Speichern/Laden: %d Flächen, %d Bytes NBT, gleich %s", loaded.map().faceCount(), tag.sizeInBytes(),
                Arrays.equals(before, after));
        if (!Arrays.equals(before, after) || loaded.map().faceCount() != store.map().faceCount()) {
            fail.accept(state);
        } else {
            line.accept(state);
        }
    }

    private static void clean(ServerLevel level, Consumer<String> line, Consumer<String> fail) {
        ServerPlayer pilot = shooter(level);
        int before = units(level);
        int drip = Cleaning.DEFAULT_DRIP_COLOR;
        for (BlockPos pos : wallBlocks()) {
            DirtFace face = DirtStore.get(level).map().get(pos, Direction.NORTH);
            if (face != null && face.dirty()) {
                drip = Cleaning.dripColor(level, pos, Direction.NORTH);
                break;
            }
        }
        double perHit = 30.0 / 60.0 / TICKS_PER_SECOND / 8.0;
        int ticks = 0;
        long n = 0;
        while (units(level) > 0 && ticks < 120 * TICKS_PER_SECOND) {
            List<JetHit> hits = new ArrayList<>();
            for (BlockPos pos : wallBlocks()) {
                DirtFace face = DirtStore.get(level).map().get(pos, Direction.NORTH);
                if (face == null || !face.dirty()) {
                    continue;
                }
                for (int h = 0; h < 8; h++) {
                    double u = 0.1 + 0.8 * frac(0.5 + n * 0.7548776662466927);
                    double v = 0.1 + 0.8 * frac(0.5 + n * 0.5698402909980532);
                    n++;
                    hits.add(new JetHit(pos, Direction.NORTH, new Vec3(pos.getX() + u, pos.getY() + v, pos.getZ()), 0.15, perHit, 150.0, -1.0, false));
                }
                break;
            }
            Cleaning.sink.apply(level, pilot, hits);
            ticks++;
        }
        int after = units(level);
        String state = String.format(Locale.ROOT, "Reinigung über Cleaning.sink (HOCH, 150 bar an der Wand): %d -> %d Einheiten in %.1f s Sprühzeit, "
                + "Tropffarbe vorher %06X", before, after, ticks / (double) TICKS_PER_SECOND, drip);
        if (before == 0 || after > 0 || drip != DirtKind.MOSS.color()) {
            fail.accept(state);
        } else {
            line.accept(state);
        }
    }

    private static boolean run(MinecraftServer server, String command) {
        int[] result = new int[1];
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput()
                .withPosition(Vec3.atCenterOf(wall(0, 2)).add(0, 0, -2)).withCallback((success, value) -> result[0] = success ? value : -1), command);
        return result[0] > 0;
    }

    private static void commands(ServerLevel level, Consumer<String> line, Consumer<String> fail) {
        MinecraftServer server = level.getServer();
        BlockPos a = wall(-WALL_HALF, 0);
        BlockPos b = wall(WALL_HALF, WALL_HEIGHT - 1);
        String fill = String.format(Locale.ROOT, "washdown dirt fill %d %d %d %d %d %d soot 9", a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
        boolean filled = run(server, fill);
        int faces = dirtyFaces(level);
        DirtFace sample = DirtStore.get(level).map().get(wall(0, 2), Direction.NORTH);
        boolean soot = sample != null && sample.kind(5) == DirtKind.SOOT && sample.amount(5) == 9;
        DirtFace hidden = DirtStore.get(level).map().get(wall(0, 2), Direction.EAST);
        boolean unknown = run(server, "washdown dirt fill 0 0 0 1 1 1 glitter 3");
        boolean cleared = run(server, "washdown dirt clear 12");
        int left = dirtyFaces(level);
        String state = String.format(Locale.ROOT, "Befehle: fill -> %d sichtbare Flächen Ruß 9 (verdeckte Seiten leer %s), unbekannte Art abgelehnt %s, clear 12 -> %d übrig",
                faces, hidden == null, !unknown, left);
        int expected = (2 * WALL_HALF + 1) * WALL_HEIGHT * 2 + 2 * WALL_HEIGHT + 2 * WALL_HALF + 1;
        if (!filled || faces != expected || !soot || hidden != null || unknown || !cleared || left != 0) {
            fail.accept(state + " (erwartet " + expected + ")");
        } else {
            line.accept(state);
        }
    }

    private static void blocks(ServerLevel level, Consumer<String> line, Consumer<String> fail) {
        MinecraftServer server = level.getServer();
        BlockPos a = wall(-WALL_HALF, 0);
        BlockPos b = wall(WALL_HALF, WALL_HEIGHT - 1);
        run(server, String.format(Locale.ROOT, "washdown dirt fill %d %d %d %d %d %d rust 12", a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
        DirtMap map = DirtStore.get(level).map();
        BlockPos broken = wall(1, 3);
        boolean hadBroken = map.get(broken, Direction.NORTH) != null;
        level.setBlock(broken, Blocks.AIR.defaultBlockState(), 3);
        boolean goneBroken = map.get(broken, Direction.NORTH) == null;
        BlockPos covered = wall(-1, 2);
        boolean hadCovered = map.get(covered, Direction.NORTH) != null;
        level.setBlock(covered.north(), Blocks.STONE.defaultBlockState(), 3);
        boolean goneCovered = map.get(covered, Direction.NORTH) == null;
        BlockPos replaced = wall(-2, 1);
        level.setBlock(replaced, Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
        boolean goneReplaced = map.get(replaced, Direction.NORTH) == null;
        BlockPos kept = wall(2, 1);
        boolean keptOther = map.get(kept, Direction.NORTH) != null;
        String state = String.format(Locale.ROOT, "Blockwechsel: abgebaut -> Fläche weg %s, davorgesetzter Block deckt ab %s, ersetzt -> weg %s, Nachbar bleibt %s",
                hadBroken && goneBroken, hadCovered && goneCovered, goneReplaced, keptOther);
        if (!(hadBroken && goneBroken && hadCovered && goneCovered && goneReplaced && keptOther)) {
            fail.accept(state);
        } else {
            line.accept(state);
        }
        level.setBlock(covered.north(), Blocks.AIR.defaultBlockState(), 3);
        run(server, "washdown dirt clear 12");
    }

    private static double frac(double x) {
        return x - Math.floor(x);
    }
}
