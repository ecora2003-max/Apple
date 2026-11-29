package tv.applemusic.navigation.mode;

import java.util.Objects;

import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.input.InputRouter.Gesture;
import tv.applemusic.navigation.input.InputRouter.Key;
import tv.applemusic.navigation.input.InputRouter.Policy;

/** Routes directional input to a bound native range or a native reorder action on the UI thread. */
public final class NativeEditMode implements InputRouter.Target {
    public enum Axis { HORIZONTAL, VERTICAL }

    public enum Semantics { IMMEDIATE, NATIVE_PREVIEW }

    public enum Exit { CONFIRMED, CLOSED, ROLLED_BACK, ROLLBACK_REJECTED, INVALIDATED }

    public static final class Rules {
        private final Axis axis;
        private final long step;
        private final long repeatInterval;
        private final long accelerationDelay;
        private final int acceleration;

        private Rules(Axis axis, long step, long repeatInterval, long accelerationDelay, int acceleration) {
            this.axis = Objects.requireNonNull(axis, "axis");
            if (step <= 0 || repeatInterval < 0 || accelerationDelay < 0 || acceleration < 1) {
                throw new IllegalArgumentException("Invalid native input step or repeat settings");
            }
            this.step = step;
            this.repeatInterval = repeatInterval;
            this.accelerationDelay = accelerationDelay;
            this.acceleration = acceleration;
        }

        public static Rules range(Axis axis, long step, long repeatIntervalMillis,
                long accelerateAfterMillis, int heldStepMultiplier) {
            return new Rules(axis, step, repeatIntervalMillis, accelerateAfterMillis, heldStepMultiplier);
        }

        public static Rules reorder(long repeatIntervalMillis) {
            return new Rules(Axis.VERTICAL, 1, repeatIntervalMillis, 0, 1);
        }

        private int direction(Key key) {
            if (key == (axis == Axis.HORIZONTAL ? Key.LEFT : Key.UP)) {
                return -1;
            }
            return key == (axis == Axis.HORIZONTAL ? Key.RIGHT : Key.DOWN) ? 1 : 0;
        }

        private long step(Gesture gesture, long heldMillis) {
            int multiplier = gesture == Gesture.REPEAT && heldMillis >= accelerationDelay ? acceleration : 1;
            return step > Long.MAX_VALUE / multiplier ? Long.MAX_VALUE : step * multiplier;
        }
    }

    public static final class Snapshot {
        public final String contextId;
        public final String targetId;
        public final long revision;
        public final long value;
        public final long minimum;
        public final long maximum;

        public Snapshot(String contextId, String targetId, long revision, long value,
                long minimum, long maximum) {
            this.contextId = Objects.requireNonNull(contextId, "contextId");
            this.targetId = Objects.requireNonNull(targetId, "targetId");
            if (contextId.isEmpty() || targetId.isEmpty() || value < minimum || value > maximum) {
                throw new IllegalArgumentException("Invalid native edit snapshot");
            }
            this.revision = revision;
            this.value = value;
            this.minimum = minimum;
            this.maximum = maximum;
        }

        private boolean sameTarget(Snapshot other) {
            return other != null && contextId.equals(other.contextId) && targetId.equals(other.targetId);
        }
    }

    /** The binding atomically validates the expected snapshot against its owning native model. */
    public interface Binding {
        Semantics semantics();

        /** The current value or index and a revision for structural changes to the native model. */
        Snapshot snapshot();

        /** Starts native editing and returns its snapshot. Return null if the action is unavailable. */
        Snapshot begin(Snapshot expected);

        /** Updates the same native target, returning the accepted snapshot or null on rejection. */
        Snapshot change(Snapshot expected, long destination);

        default boolean confirmPreview(Snapshot expected) {
            return false;
        }

        default boolean rollbackPreview(Snapshot expected) {
            return false;
        }

        /** Clears editing presentation and releases listeners. This callback does not edit the model. */
        void end(Exit reason);
    }

    private static final class Session {
        final Binding binding;
        final Rules rules;
        final Semantics semantics;
        Snapshot accepted;
        boolean callingNative;

        Session(Binding binding, Rules rules, Semantics semantics, Snapshot accepted) {
            this.binding = binding;
            this.rules = rules;
            this.semantics = semantics;
            this.accepted = accepted;
        }
    }

    private Session session;
    private boolean beginning;
    private long lifecycle;

    /** The host calls this only from an explicit, presently focused native edit action. */
    public boolean begin(Binding binding, Rules rules) {
        Objects.requireNonNull(binding, "binding");
        Objects.requireNonNull(rules, "rules");
        if (session != null || beginning) {
            return false;
        }
        beginning = true;
        try {
            long openingLifecycle = lifecycle;
            Semantics semantics = Objects.requireNonNull(binding.semantics(), "semantics");
            Snapshot current = binding.snapshot();
            Snapshot started = current == null ? null : binding.begin(current);
            if (started == null) {
                return false;
            }
            if (openingLifecycle != lifecycle || !current.sameTarget(started) || started.revision < current.revision) {
                binding.end(Exit.INVALIDATED);
                return false;
            }
            Session opened = new Session(binding, rules, semantics, started);
            session = opened;
            return live(opened) != null;
        } finally {
            beginning = false;
        }
    }

    public boolean isActive() {
        return session != null;
    }

    public void modelChanged() {
        if (session != null && !session.callingNative) {
            live(session);
        }
    }

    /** Call when the owner route, focus binding or native scope goes away. */
    public void invalidate() {
        lifecycle++;
        if (session != null) {
            close(session, Exit.INVALIDATED);
        }
    }

    @Override
    public Policy policy(Key key) {
        if (session == null || key == Key.OTHER) {
            return Policy.DELEGATE;
        }
        if (key == Key.OK || key == Key.BACK) {
            return Policy.PRESS;
        }
        return session.rules.direction(key) == 0 ? Policy.CONSUME : Policy.REPEAT;
    }

    @Override
    public long repeatIntervalMillis(Key key, int nextRepeatIndex, long heldMillis) {
        return session == null ? 0 : session.rules.repeatInterval;
    }

    @Override
    public void onInput(Key key, Gesture gesture, int repeatIndex, long heldMillis) {
        Session editing = session;
        if (editing == null || editing.callingNative || gesture == Gesture.HOLD) {
            return;
        }
        if (key == Key.OK || key == Key.BACK) {
            if (gesture == Gesture.PRESS) {
                finish(editing, key == Key.OK);
            }
            return;
        }
        int direction = editing.rules.direction(key);
        if (direction != 0) {
            move(editing, direction, editing.rules.step(gesture, heldMillis));
        }
    }

    private void move(Session editing, int direction, long step) {
        Snapshot current = live(editing);
        if (current == null) {
            return;
        }
        long destination = stepWithinBounds(current, direction, step);
        if (destination == current.value) {
            return;
        }
        Snapshot changed;
        editing.callingNative = true;
        try {
            changed = editing.binding.change(current, destination);
        } finally {
            editing.callingNative = false;
        }
        if (session != editing) {
            return;
        }
        if (changed != null) {
            if (!current.sameTarget(changed) || changed.revision < current.revision) {
                close(editing, Exit.INVALIDATED);
                return;
            }
            editing.accepted = changed;
        }
        live(editing);
    }

    private void finish(Session editing, boolean confirm) {
        Snapshot current = live(editing);
        if (current == null) {
            return;
        }
        if (editing.semantics == Semantics.IMMEDIATE) {
            close(editing, confirm ? Exit.CONFIRMED : Exit.CLOSED);
            return;
        }

        boolean applied;
        editing.callingNative = true;
        try {
            applied = confirm ? editing.binding.confirmPreview(current) : editing.binding.rollbackPreview(current);
        } finally {
            editing.callingNative = false;
        }
        if (confirm && !applied) {
            if (session == editing) {
                live(editing);
            }
        } else if (confirm) {
            close(editing, Exit.CONFIRMED);
        } else {
            close(editing, applied ? Exit.ROLLED_BACK : Exit.ROLLBACK_REJECTED);
        }
    }

    private Snapshot live(Session editing) {
        Snapshot current = editing.binding.snapshot();
        if (!editing.accepted.sameTarget(current) || editing.accepted.revision != current.revision) {
            close(editing, Exit.INVALIDATED);
            return null;
        }
        return session == editing ? current : null;
    }

    private void close(Session editing, Exit reason) {
        if (session == editing) {
            session = null;
            editing.binding.end(reason);
        }
    }

    private static long stepWithinBounds(Snapshot current, int direction, long step) {
        if (direction > 0) {
            long value = current.value > Long.MAX_VALUE - step ? Long.MAX_VALUE : current.value + step;
            return Math.min(value, current.maximum);
        }
        long value = current.value < Long.MIN_VALUE + step ? Long.MIN_VALUE : current.value - step;
        return Math.max(value, current.minimum);
    }
}
