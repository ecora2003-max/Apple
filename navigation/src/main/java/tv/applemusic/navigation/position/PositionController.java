package tv.applemusic.navigation.position;

import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Coordinates post-focus positioning on the native UI thread. The caller owns
 * target selection, stable layout measurement and indexed materialization.
 */
public final class PositionController {
    public static final int DEFAULT_DURATION_MS = 260;

    /** Each instance addresses one scroll axis of one native container. */
    public interface ScrollAxis {
        double currentOffset();

        void moveTo(double offset);

        /**
         * Starts one continuous native movement to the absolute offset. The
         * adapter stops at its actual offset when its returned handle is canceled.
         * It reports completion on the UI thread, including synchronous completion.
         */
        Motion animateTo(double offset, int durationMs, Runnable completed);
    }

    public interface Motion {
        void cancel();
    }

    public static final class Placement {
        private final ScrollAxis axis;
        private final double offset;

        public Placement(ScrollAxis axis, double offset) {
            this.axis = Objects.requireNonNull(axis, "axis");
            if (!Double.isFinite(offset)) {
                throw new IllegalArgumentException("Non-finite offset");
            }
            this.offset = offset;
        }
    }

    private final AxisMotion horizontal = new AxisMotion();
    private final AxisMotion vertical = new AxisMotion();
    private final int durationMs;
    private long revision;
    private boolean pending;

    public PositionController() {
        this(DEFAULT_DURATION_MS);
    }

    public PositionController(int durationMs) {
        if (durationMs < 0) {
            throw new IllegalArgumentException("Negative duration");
        }
        this.durationMs = durationMs;
    }

    /**
     * Issues a revision for the next logical focus target. Any pending callbacks
     * for preceding targets are now stale. A still-active movement can be
     * reconciled once the new focus target's plan is known.
     */
    public long begin() {
        pending = true;
        return ++revision;
    }

    /**
     * Applies a single plan after native focus is confirmed and layout is stable.
     * Pass null to leave an unaffected axis alone, including its existing motion.
     * To stop an obsolete motion, supply the same axis with its current offset.
     * An adapter that already positioned an item during materialization does
     * not need to move it again.
     *
     * An affected native axis must coordinate focus-induced automatic scrolling
     * with the navigation transaction, so motion starts from the measured offset.
     */
    public boolean position(long request, Placement horizontalPlacement, Placement verticalPlacement,
                            boolean reducedMotion) {
        if (!pending || request != revision) {
            return false;
        }
        if (horizontalPlacement != null && verticalPlacement != null
                && horizontalPlacement.axis == verticalPlacement.axis) {
            throw new IllegalArgumentException("A scroll axis cannot be placed twice");
        }
        pending = false;
        int transition = reducedMotion ? 0 : durationMs;
        BooleanSupplier currentRequest = () -> request == revision;
        if (horizontalPlacement != null) {
            horizontal.replace(horizontalPlacement, transition, currentRequest);
        }
        if (verticalPlacement != null && currentRequest.getAsBoolean()) {
            vertical.replace(verticalPlacement, transition, currentRequest);
        }
        return currentRequest.getAsBoolean();
    }

    /** Invalidates delayed plans and stops movement on route, scope or layout changes. */
    public void cancel() {
        pending = false;
        revision++;
        try {
            horizontal.stop();
        } finally {
            vertical.stop();
        }
    }

    private static final class AxisMotion {
        private ActiveMotion active;

        private void replace(Placement placement, int durationMs, BooleanSupplier currentRequest) {
            if (durationMs != 0 && active != null
                    && active.placement.axis == placement.axis
                    && active.placement.offset == placement.offset) {
                return;
            }
            stop();
            if (!currentRequest.getAsBoolean()
                    || placement.axis.currentOffset() == placement.offset) {
                return;
            }
            if (durationMs == 0) {
                placement.axis.moveTo(placement.offset);
                return;
            }

            ActiveMotion next = new ActiveMotion(placement);
            active = next;
            try {
                next.handle = Objects.requireNonNull(
                        placement.axis.animateTo(placement.offset, durationMs, () -> {
                            if (active == next) {
                                active = null;
                            }
                        }), "motion");
            } catch (RuntimeException failure) {
                if (active == next) {
                    active = null;
                }
                throw failure;
            }
            if (next.canceled) {
                next.handle.cancel();
            }
        }

        private void stop() {
            ActiveMotion previous = active;
            active = null;
            if (previous != null) {
                previous.canceled = true;
                if (previous.handle != null) {
                    previous.handle.cancel();
                }
            }
        }
    }

    private static final class ActiveMotion {
        final Placement placement;
        Motion handle;
        boolean canceled;

        ActiveMotion(Placement placement) {
            this.placement = placement;
        }
    }
}
