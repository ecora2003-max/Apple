package tv.applemusic.navigation.input;

import java.util.EnumMap;
import java.util.Objects;

/** Routes normalized remote input on the UI thread. All times use the same monotonic clock. */
public final class InputRouter {
    public static final long DEFAULT_HOLD_MILLIS = 500;

    public enum Key {
        UP, DOWN, LEFT, RIGHT, OK, BACK, OTHER;

        public boolean isDirection() {
            return this == UP || this == DOWN || this == LEFT || this == RIGHT;
        }
    }

    public enum Phase { DOWN, REPEAT, UP }

    public enum Gesture { PRESS, REPEAT, HOLD }

    public enum Policy {
        /** Leave the physical sequence with the original active surface. */
        DELEGATE,
        /** Own the sequence without executing an action. */
        CONSUME,
        /** Execute one action on the initial down. */
        PRESS,
        /** Execute one action on down and for each accepted directional repeat. */
        REPEAT,
        /** Wait for short release or the directional hold deadline. */
        HOLD
    }

    public interface Target {
        /** Chooses a policy on the initial down. Reserve HOLD only for a defined direction edge. */
        Policy policy(Key key);

        /** Called with repeat index zero for PRESS and HOLD, and starting at one for REPEAT. */
        void onInput(Key key, Gesture gesture, int repeatIndex, long heldMillis);

        /** Optional minimum interval between direction steps, for example while editing a value. */
        default long repeatIntervalMillis(Key key, int nextRepeatIndex, long heldMillis) {
            return 0;
        }
    }

    public static final class Scope {
        private final Target navigation;
        private final Target mode;

        public Scope(Target navigation, Target mode) {
            this.navigation = Objects.requireNonNull(navigation, "navigation");
            this.mode = mode;
        }
    }

    public static final class Context {
        private static final Context NATIVE = new Context();

        private final Scope active;

        private Context() {
            active = null;
        }

        /** The top modal's scope takes precedence over the route and any mode on the route. */
        public Context(Scope route, Scope topModal) {
            active = topModal == null ? Objects.requireNonNull(route, "route") : topModal;
        }

        /** Used for native IME, system dialogs, external UI and windows without TV input. */
        public static Context nativeSurface() {
            return NATIVE;
        }
    }

    /** Opaque timer identity. A timer for a superseded press can safely call back. */
    public static final class HoldDeadline {
        private final Key key;
        private final long uptimeMillis;

        private HoldDeadline(Key key, long uptimeMillis) {
            this.key = key;
            this.uptimeMillis = uptimeMillis;
        }

        public long uptimeMillis() {
            return uptimeMillis;
        }
    }

    private static final class Press {
        private final Policy policy;
        private final long startedAt;
        private Target target;
        private long lastDispatchAt;
        private int repeatIndex;

        private Press(Target target, Policy policy, long startedAt) {
            this.target = target;
            this.policy = policy;
            this.startedAt = startedAt;
            lastDispatchAt = startedAt;
        }

        private void dispatch(Key key, Gesture gesture, long now) {
            lastDispatchAt = now;
            target.onInput(key, gesture, repeatIndex, Math.max(0, now - startedAt));
        }
    }

    private final long holdMillis;
    private final EnumMap<Key, Press> presses = new EnumMap<>(Key.class);
    private Context context = Context.nativeSurface();
    private HoldDeadline pendingHold;

    public InputRouter() {
        this(DEFAULT_HOLD_MILLIS);
    }

    public InputRouter(long holdMillis) {
        if (holdMillis <= 0) {
            throw new IllegalArgumentException("Hold duration must be positive");
        }
        this.holdMillis = holdMillis;
    }

    /** Replace the context on a route, top modal or mode change. Keep it stable across focus moves. */
    public void setContext(Context context) {
        Objects.requireNonNull(context, "context");
        if (this.context != context) {
            cancelActivePresses();
            this.context = context;
        }
    }

    /** Invalidates actions on focus loss while retaining ownership of their repeats and release. */
    public void cancelActivePresses() {
        pendingHold = null;
        for (Press press : presses.values()) {
            press.target = null;
        }
    }

    /** True if this normalized sequence still owes native-event suppression. */
    public boolean ownsSequence(Key key) { return presses.containsKey(key); }

    /** The host schedules this deadline once and cancels or replaces the timer when it changes. */
    public HoldDeadline pendingHold() {
        return pendingHold;
    }

    public boolean onHoldDeadline(HoldDeadline deadline, long uptimeMillis) {
        if (deadline == null || deadline != pendingHold || uptimeMillis < deadline.uptimeMillis) {
            return false;
        }
        pendingHold = null;
        presses.get(deadline.key).dispatch(deadline.key, Gesture.HOLD, uptimeMillis);
        return true;
    }

    /** Returns true when this sequence belongs to TV navigation. Otherwise dispatch it natively. */
    public boolean handle(Key key, Phase phase, long uptimeMillis) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(phase, "phase");
        if (uptimeMillis < 0) {
            throw new IllegalArgumentException("Uptime must be nonnegative");
        }
        if (key == Key.OTHER) {
            return false;
        }

        Press press = presses.get(key);
        if (phase == Phase.DOWN) {
            if (press != null && press.target != null) {
                return true;
            }
            return begin(key, uptimeMillis);
        }
        if (press == null) {
            return false;
        }
        if (phase == Phase.UP) {
            release(key, press, uptimeMillis);
        } else if (press.target != null) {
            repeat(key, press, uptimeMillis);
        }
        return true;
    }

    private boolean begin(Key key, long now) {
        // A fresh down can follow focus loss without the previous window receiving an up.
        presses.remove(key);
        onHoldDeadline(pendingHold, now);
        Scope scope = context.active;
        if (scope == null) {
            return false;
        }

        Target target = scope.mode == null ? scope.navigation : scope.mode;
        Policy policy = Objects.requireNonNull(target.policy(key), "policy");
        if (policy == Policy.DELEGATE && key == Key.BACK && target != scope.navigation) {
            target = scope.navigation;
            policy = Objects.requireNonNull(target.policy(key), "policy");
        }
        if (policy == Policy.DELEGATE) {
            return false;
        }
        if (!key.isDirection() && (policy == Policy.REPEAT || policy == Policy.HOLD)) {
            policy = Policy.PRESS;
        }

        // A newer claimed input supersedes any deferred edge that has not already run.
        if (pendingHold != null) {
            presses.get(pendingHold.key).target = null;
            pendingHold = null;
        }
        Press press = new Press(target, policy, now);
        presses.put(key, press);
        if (policy == Policy.HOLD) {
            long deadline = now + Math.min(holdMillis, Long.MAX_VALUE - now);
            pendingHold = new HoldDeadline(key, deadline);
        } else if (policy != Policy.CONSUME) {
            press.dispatch(key, Gesture.PRESS, now);
        }
        return true;
    }

    private void repeat(Key key, Press press, long now) {
        if (press.policy == Policy.HOLD && pendingHold != null && pendingHold.key == key) {
            onHoldDeadline(pendingHold, now);
        } else if (press.policy == Policy.REPEAT) {
            int next = press.repeatIndex + 1;
            long interval = press.target.repeatIntervalMillis(key, next, Math.max(0, now - press.startedAt));
            if (now - press.lastDispatchAt >= Math.max(0, interval)) {
                press.repeatIndex = next;
                press.dispatch(key, Gesture.REPEAT, now);
            }
        }
    }

    private void release(Key key, Press press, long now) {
        presses.remove(key);
        if (pendingHold == null || pendingHold.key != key) {
            return;
        }
        Gesture gesture = now < pendingHold.uptimeMillis ? Gesture.PRESS : Gesture.HOLD;
        pendingHold = null;
        press.dispatch(key, gesture, now);
    }
}
