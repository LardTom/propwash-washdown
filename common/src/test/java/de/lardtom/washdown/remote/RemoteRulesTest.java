package de.lardtom.washdown.remote;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteRulesTest {
    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID FRIEND = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID STRANGER = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID DRONE_A = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID DRONE_B = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

    private static RemoteRules.Access access(UUID owner, UUID player, boolean operator) {
        return RemoteRules.access(owner, player, Set.of(FRIEND)::contains, operator);
    }

    @Test
    void bindingNeedsTheRemoteInHand() {
        assertEquals(RemoteRules.Click.HINT, RemoteRules.click(RemoteRules.Held.EMPTY, RemoteRules.Access.OWNER, false, false, false));
        assertEquals(RemoteRules.Click.HINT, RemoteRules.click(RemoteRules.Held.OTHER, RemoteRules.Access.OWNER, false, false, false));
        assertEquals(RemoteRules.Click.HINT, RemoteRules.click(RemoteRules.Held.EMPTY, RemoteRules.Access.FOREIGN, true, false, false));
        assertEquals(RemoteRules.Click.BIND, RemoteRules.click(RemoteRules.Held.REMOTE, RemoteRules.Access.OWNER, false, false, false));
    }

    @Test
    void rebindingReplacesTheOldTarget() {
        assertEquals(RemoteRules.Click.BIND, RemoteRules.click(RemoteRules.Held.REMOTE, RemoteRules.Access.OWNER, false, false, false));
        CompoundTag data = new RemoteBond(DRONE_A, "WD-4 #1", "wd4").writeTo(new CompoundTag());
        data = new RemoteBond(DRONE_B, "AG-50 #2", "ag50").writeTo(data);
        RemoteBond bond = RemoteBond.read(data).orElseThrow();
        assertEquals(DRONE_B, bond.drone());
        assertEquals("AG-50 #2", bond.label());
        assertEquals("ag50", bond.type());
        assertFalse(bond.targets(DRONE_A));
    }

    @Test
    void bondSurvivesOtherCustomDataAndCanBeCleared() {
        CompoundTag data = new CompoundTag();
        data.putString("other", "x");
        data = new RemoteBond(DRONE_A, "WD-4 #1", "wd4").writeTo(data);
        assertEquals("x", data.getStringOr("other", ""));
        assertTrue(RemoteBond.read(data).isPresent());
        CompoundTag cleared = RemoteBond.clear(data);
        assertTrue(RemoteBond.read(cleared).isEmpty());
        assertEquals("x", cleared.getStringOr("other", ""));
        assertTrue(RemoteBond.read(new CompoundTag()).isEmpty());
    }

    @Test
    void ownerFriendsAndOperatorsMayBindStrangersNot() {
        assertEquals(RemoteRules.Access.OWNER, access(OWNER, OWNER, false));
        assertEquals(RemoteRules.Access.FRIEND, access(OWNER, FRIEND, false));
        assertEquals(RemoteRules.Access.OPERATOR, access(OWNER, STRANGER, true));
        assertEquals(RemoteRules.Access.FOREIGN, access(OWNER, STRANGER, false));
        assertEquals(RemoteRules.Access.UNOWNED, RemoteRules.access(null, STRANGER, id -> false, false));
        assertEquals(RemoteRules.Click.DENIED, RemoteRules.click(RemoteRules.Held.REMOTE, RemoteRules.Access.FOREIGN, false, false, false));
        assertEquals(RemoteRules.Click.BIND, RemoteRules.click(RemoteRules.Held.REMOTE, RemoteRules.Access.UNOWNED, false, false, false));
        assertEquals(RemoteRules.Click.BIND, RemoteRules.click(RemoteRules.Held.REMOTE, RemoteRules.Access.FRIEND, false, false, false));
    }

    @Test
    void someoneElseFlyingBlocksBinding() {
        assertEquals(RemoteRules.Click.OCCUPIED, RemoteRules.click(RemoteRules.Held.REMOTE, RemoteRules.Access.OWNER, true, false, false));
    }

    @Test
    void clickingTheOwnFlownDroneWithItsRemoteStops() {
        assertEquals(RemoteRules.Click.STOP, RemoteRules.click(RemoteRules.Held.REMOTE, RemoteRules.Access.OWNER, false, true, true));
        assertEquals(RemoteRules.Click.BIND, RemoteRules.click(RemoteRules.Held.REMOTE, RemoteRules.Access.OWNER, false, true, false));
    }

    @Test
    void propwashBindingOnTheSameStackWins() {
        Optional<RemoteBond> own = Optional.of(new RemoteBond(DRONE_A, "WD-4 #1", "wd4"));
        assertTrue(RemoteRules.effective(own, true).isEmpty());
        assertEquals(own, RemoteRules.effective(own, false));
    }

    @Test
    void useStartsStopsOrLeavesItToPropwash() {
        Optional<RemoteBond> bond = Optional.of(new RemoteBond(DRONE_A, "WD-4 #1", "wd4"));
        assertEquals(RemoteRules.Use.START, RemoteRules.use(true, true, bond, null, false, false));
        assertEquals(RemoteRules.Use.STOP, RemoteRules.use(true, true, bond, DRONE_A, false, false));
        assertEquals(RemoteRules.Use.STOP, RemoteRules.use(true, true, bond, DRONE_A, true, false));
        assertEquals(RemoteRules.Use.STATUS, RemoteRules.use(true, true, bond, null, true, false));
        assertEquals(RemoteRules.Use.START, RemoteRules.use(true, true, Optional.of(new RemoteBond(DRONE_B, "", "wd4")), DRONE_A, false, false));
        assertEquals(RemoteRules.Use.PASS, RemoteRules.use(true, true, Optional.empty(), null, false, false));
        assertEquals(RemoteRules.Use.PASS, RemoteRules.use(true, false, bond, null, false, false));
        assertEquals(RemoteRules.Use.PASS, RemoteRules.use(false, true, bond, null, false, false));
        assertEquals(RemoteRules.Use.IGNORE, RemoteRules.use(true, true, bond, null, false, true));
        assertEquals(RemoteRules.Use.IGNORE, RemoteRules.use(true, true, bond, DRONE_A, false, true));
    }

    @Test
    void debounceSwallowsQuickRepeats() {
        assertFalse(RemoteRules.debounced(null, 100));
        assertTrue(RemoteRules.debounced(100L, 100));
        assertTrue(RemoteRules.debounced(100L, 100 + RemoteRules.REMOTE_DEBOUNCE_TICKS - 1));
        assertFalse(RemoteRules.debounced(100L, 100 + RemoteRules.REMOTE_DEBOUNCE_TICKS));
        assertFalse(RemoteRules.debounced(100L, 50));
    }

    @Test
    void puttingTheRemoteAwayDisconnectsAfterAwayTicks() {
        RemoteRules.Away away = new RemoteRules.Away();
        for (int i = 1; i < RemoteRules.REMOTE_AWAY_TICKS; i++) {
            assertFalse(away.tick(false), "Tick " + i);
        }
        assertTrue(away.tick(false));
        assertEquals(0, away.ticks());
    }

    @Test
    void holdingTheRemoteAgainResetsTheCountdown() {
        RemoteRules.Away away = new RemoteRules.Away();
        for (int i = 1; i < RemoteRules.REMOTE_AWAY_TICKS; i++) {
            away.tick(false);
        }
        assertFalse(away.tick(true));
        for (int i = 1; i < RemoteRules.REMOTE_AWAY_TICKS; i++) {
            assertFalse(away.tick(false));
        }
        assertTrue(away.tick(false));
    }

    @Test
    void labelIsCapped() {
        RemoteBond bond = new RemoteBond(DRONE_A, "x".repeat(100), "");
        assertEquals(RemoteBond.LABEL_LIMIT, bond.label().length());
        assertEquals("wd4", bond.type());
    }
}
