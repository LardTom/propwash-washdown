package de.lardtom.washdown.remote;

import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

public final class RemoteRules {
    public static final int REMOTE_DEBOUNCE_TICKS = 10;
    public static final int REMOTE_AWAY_TICKS = 10;

    private RemoteRules() {
    }

    public enum Held {
        EMPTY,
        REMOTE,
        OTHER
    }

    public enum Access {
        OWNER,
        UNOWNED,
        FRIEND,
        OPERATOR,
        FOREIGN;

        public boolean allowed() {
            return this != FOREIGN;
        }
    }

    public enum Click {
        BIND,
        STOP,
        HINT,
        DENIED,
        OCCUPIED
    }

    public enum Use {
        PASS,
        START,
        STOP,
        STATUS,
        IGNORE
    }

    public static Access access(@Nullable UUID owner, UUID player, Predicate<UUID> trustedByOwner, boolean operator) {
        if (owner == null) {
            return Access.UNOWNED;
        }
        if (owner.equals(player)) {
            return Access.OWNER;
        }
        if (trustedByOwner.test(player)) {
            return Access.FRIEND;
        }
        return operator ? Access.OPERATOR : Access.FOREIGN;
    }

    public static Click click(Held held, Access access, boolean pilotedByOther, boolean pilotedBySelf, boolean remoteBoundHere) {
        if (held != Held.REMOTE) {
            return Click.HINT;
        }
        if (pilotedByOther) {
            return Click.OCCUPIED;
        }
        if (!access.allowed()) {
            return Click.DENIED;
        }
        return pilotedBySelf && remoteBoundHere ? Click.STOP : Click.BIND;
    }

    public static Optional<RemoteBond> effective(Optional<RemoteBond> own, boolean propwashBound) {
        return propwashBound ? Optional.empty() : own;
    }

    public static Use use(boolean mainHand, boolean remote, Optional<RemoteBond> bond, @Nullable UUID flying, boolean sneaking, boolean debounced) {
        if (!mainHand || !remote) {
            return Use.PASS;
        }
        if (flying != null && bond.filter(b -> b.targets(flying)).isPresent()) {
            return debounced ? Use.IGNORE : Use.STOP;
        }
        if (bond.isEmpty()) {
            return Use.PASS;
        }
        if (sneaking) {
            return Use.STATUS;
        }
        return debounced ? Use.IGNORE : Use.START;
    }

    public static boolean debounced(@Nullable Long last, long now) {
        return last != null && now >= last && now - last < REMOTE_DEBOUNCE_TICKS;
    }

    public static final class Away {
        private int ticks;

        public boolean tick(boolean holdingBoundRemote) {
            if (holdingBoundRemote) {
                this.ticks = 0;
                return false;
            }
            if (++this.ticks >= REMOTE_AWAY_TICKS) {
                this.ticks = 0;
                return true;
            }
            return false;
        }

        public void reset() {
            this.ticks = 0;
        }

        public int ticks() {
            return this.ticks;
        }
    }
}
