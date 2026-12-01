package de.lardtom.washdown.dirt;

import de.lardtom.washdown.rules.WashdownRules;
import de.lardtom.washdown.water.Cleaning;
import de.lardtom.washdown.water.JetHit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class DirtServer {
    public static final int TICKS_PER_SECOND = 20;
    public static final int MAX_HITS_PER_CALL = 256;
    private static final Direction[] DIRECTIONS = Direction.values();

    private DirtServer() {
    }

    public static void init() {
        Cleaning.sink = DirtServer::clean;
        Cleaning.drip = DirtServer::dripColor;
    }

    public static DirtCleaner.Result clean(ServerLevel level, ServerPlayer pilot, List<JetHit> hits) {
        if (hits == null || hits.isEmpty()) {
            return DirtCleaner.Result.NONE;
        }
        List<JetHit> limited = hits.size() > MAX_HITS_PER_CALL ? hits.subList(0, MAX_HITS_PER_CALL) : hits;
        DirtStore store = DirtStore.get(level);
        int before = store.map().version();
        DirtCleaner.Result result = DirtCleaner.apply(store.map(), new LevelSurface(level), limited, level.getGameTime(),
                WashdownRules.cleaningSpeed(level), WashdownRules.runoff(level));
        if (store.map().version() != before) {
            store.setDirty();
        }
        return result;
    }

    public static int splat(ServerLevel level, Vec3 point, Direction face, DirtKind kind, double radius, int amount, long seed) {
        DirtStore store = DirtStore.get(level);
        int cells = Splat.apply(store.map(), new LevelSurface(level), point, face, kind, radius, amount, seed);
        if (cells > 0) {
            store.setDirty();
        }
        return cells;
    }

    public static int dripColor(Level level, BlockPos pos, Direction face) {
        if (level == null || pos == null || face == null) {
            return Cleaning.DEFAULT_DRIP_COLOR;
        }
        if (level.isClientSide()) {
            return DirtHooks.clientDrip.color(level, pos, face);
        }
        if (level instanceof ServerLevel server) {
            DirtFace dirt = DirtStore.get(server).map().get(pos, face);
            DirtKind kind = dirt == null ? null : dirt.dominant();
            if (kind != null) {
                return kind.color();
            }
        }
        return Cleaning.DEFAULT_DRIP_COLOR;
    }

    public static void blockChanged(ServerLevel level, BlockPos pos, BlockState old, BlockState now) {
        DirtStore store = DirtStore.peek(level);
        if (store == null || store.map().isEmpty() || !level.getServer().isSameThread()) {
            return;
        }
        DirtMap map = store.map();
        if (!nearDirt(map, pos)) {
            return;
        }
        int before = map.version();
        BlockPos at = pos.immutable();
        LevelSurface surface = new LevelSurface(level);
        if (old.getBlock() != now.getBlock()) {
            for (Direction dir : DIRECTIONS) {
                map.remove(at, dir);
            }
        } else if (old.getShape(level, at) != now.getShape(level, at)) {
            for (Direction dir : DIRECTIONS) {
                if (DirtOps.revalidate(map, surface, at, dir) == 0 && map.get(at, dir) != null) {
                    map.changed(at, dir);
                }
            }
        }
        for (Direction dir : DIRECTIONS) {
            BlockPos next = at.relative(dir);
            if (map.get(next, dir.getOpposite()) != null) {
                DirtOps.revalidate(map, surface, next, dir.getOpposite());
            }
        }
        if (map.version() != before) {
            store.setDirty();
        }
    }

    private static boolean nearDirt(DirtMap map, BlockPos pos) {
        int cx = pos.getX() >> 4;
        int cz = pos.getZ() >> 4;
        int lx = pos.getX() & 15;
        int lz = pos.getZ() & 15;
        return map.hasChunk(ChunkPos.pack(cx, cz))
                || lx == 0 && map.hasChunk(ChunkPos.pack(cx - 1, cz))
                || lx == 15 && map.hasChunk(ChunkPos.pack(cx + 1, cz))
                || lz == 0 && map.hasChunk(ChunkPos.pack(cx, cz - 1))
                || lz == 15 && map.hasChunk(ChunkPos.pack(cx, cz + 1));
    }

    public static int sweep(ServerLevel level, DirtStore store) {
        long now = level.getGameTime();
        CleaningSpeed speed = WashdownRules.cleaningSpeed(level);
        long dry = (long) speed.dwellTicks() + speed.dryTicks();
        long loose = speed.looseTicks();
        DirtMap map = store.map();
        List<BlockPos> positions = new ArrayList<>();
        List<Direction> dirs = new ArrayList<>();
        map.forEachFoamed((pos, dir) -> {
            positions.add(pos);
            dirs.add(dir);
        });
        int changed = 0;
        for (int i = 0; i < positions.size(); i++) {
            BlockPos pos = positions.get(i);
            Direction dir = dirs.get(i);
            DirtFace face = map.get(pos, dir);
            if (face == null) {
                continue;
            }
            if (face.foam() > 0 && now - face.foamTick() > dry) {
                face.setFoam(0, 0L);
            } else if (face.loosened() && now - face.foamTick() > loose) {
                face.clearLoosened();
            } else {
                continue;
            }
            if (face.empty()) {
                map.remove(pos, dir);
            } else {
                map.changed(pos, dir);
            }
            changed++;
        }
        if (changed > 0) {
            store.setDirty();
        }
        return changed;
    }
}
