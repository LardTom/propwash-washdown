package de.lardtom.washdown.dirt;

import de.lardtom.washdown.dirt.net.DirtChunkS2C;
import de.lardtom.washdown.dirt.net.DirtDeltaS2C;
import de.lardtom.washdown.dirt.net.DirtForgetS2C;
import de.lardtom.washdown.dirt.net.DirtPackets;
import de.lardtom.washdown.platform.Services;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class DirtSync {
    public static final int POLL_TICKS = 10;
    public static final int SWEEP_TICKS = 100;
    private static final Map<UUID, Tracker> TRACKERS = new HashMap<>();
    private static long sentChunks;
    private static long sentDeltas;

    private DirtSync() {
    }

    private static final class Tracker {
        @Nullable ResourceKey<Level> dimension;
        WeakReference<ServerPlayer> player = new WeakReference<>(null);
        final LongOpenHashSet sent = new LongOpenHashSet();
    }

    public static synchronized void tick(MinecraftServer server) {
        int tick = server.getTickCount();
        for (ServerLevel level : server.getAllLevels()) {
            DirtStore store = DirtStore.peek(level);
            if (store == null) {
                continue;
            }
            if (tick % SWEEP_TICKS == 0) {
                DirtServer.sweep(level, store);
            }
            flush(level, store);
        }
        if (tick % POLL_TICKS == 0) {
            poll(server);
        }
    }

    private static void flush(ServerLevel level, DirtStore store) {
        DirtMap map = store.map();
        Long2ObjectMap<IntOpenHashSet> changes = map.drainChanges();
        if (changes.isEmpty()) {
            return;
        }
        List<ServerPlayer> players = level.players();
        for (Long2ObjectMap.Entry<IntOpenHashSet> entry : changes.long2ObjectEntrySet()) {
            long chunk = entry.getLongKey();
            LongArrayList data = new LongArrayList();
            for (int local : entry.getValue()) {
                DirtMap.write(data, DirtMap.posOf(chunk, local), DirtMap.dirOf(local), map.chunk(chunk) == null ? null : map.chunk(chunk).get(local));
            }
            map.prune(chunk);
            for (ServerPlayer player : players) {
                Tracker tracker = TRACKERS.get(player.getUUID());
                if (tracker != null && tracker.player.get() == player && level.dimension().equals(tracker.dimension) && tracker.sent.contains(chunk)) {
                    for (long[] part : split(data.toLongArray())) {
                        Services.PLATFORM.sendToPlayer(player, new DirtDeltaS2C(part));
                        sentDeltas++;
                    }
                }
            }
        }
    }

    private static void poll(MinecraftServer server) {
        TRACKERS.keySet().removeIf(uuid -> server.getPlayerList().getPlayer(uuid) == null);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Tracker tracker = TRACKERS.computeIfAbsent(player.getUUID(), uuid -> new Tracker());
            ServerLevel level = player.level();
            if (tracker.player.get() != player) {
                tracker.player = new WeakReference<>(player);
                tracker.dimension = null;
            }
            if (!level.dimension().equals(tracker.dimension)) {
                tracker.sent.clear();
                tracker.dimension = level.dimension();
            }
            DirtStore store = DirtStore.get(level);
            ChunkTrackingView view = player.getChunkTrackingView();
            for (long chunk : store.map().chunkKeys().toLongArray()) {
                if (tracker.sent.contains(chunk) || !view.contains(ChunkPos.getX(chunk), ChunkPos.getZ(chunk))) {
                    continue;
                }
                long[] faces = store.map().encodeChunk(chunk);
                boolean first = true;
                for (long[] part : split(faces)) {
                    Services.PLATFORM.sendToPlayer(player, new DirtChunkS2C(chunk, first, part));
                    first = false;
                }
                tracker.sent.add(chunk);
                sentChunks++;
            }
            LongArrayList gone = new LongArrayList();
            for (long chunk : tracker.sent) {
                if (!view.contains(ChunkPos.getX(chunk), ChunkPos.getZ(chunk))) {
                    gone.add(chunk);
                }
            }
            if (!gone.isEmpty()) {
                tracker.sent.removeAll(gone);
                for (int i = 0; i < gone.size(); i += DirtPackets.MAX_CHUNKS) {
                    long[] part = gone.subList(i, Math.min(gone.size(), i + DirtPackets.MAX_CHUNKS)).toLongArray();
                    Services.PLATFORM.sendToPlayer(player, new DirtForgetS2C(part));
                }
            }
        }
    }

    static List<long[]> split(long[] faces) {
        int step = DirtPackets.MAX_FACES * DirtMap.LONGS_PER_FACE;
        if (faces.length <= step) {
            return List.of(faces);
        }
        List<long[]> parts = new java.util.ArrayList<>();
        for (int i = 0; i < faces.length; i += step) {
            parts.add(Arrays.copyOfRange(faces, i, Math.min(faces.length, i + step)));
        }
        return parts;
    }

    public static synchronized boolean hasSent(ServerPlayer player, long chunk) {
        Tracker tracker = TRACKERS.get(player.getUUID());
        return tracker != null && tracker.sent.contains(chunk);
    }

    public static synchronized long sentChunks() {
        return sentChunks;
    }

    public static synchronized long sentDeltas() {
        return sentDeltas;
    }
}
