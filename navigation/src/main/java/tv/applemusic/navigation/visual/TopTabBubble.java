package tv.applemusic.navigation.visual;

import java.util.Objects;

/** State and interpolation for the shared tab bubble inside the native toolbar. */
public final class TopTabBubble {
    public static final int DURATION_MS = 180;

    public enum Emphasis {
        HIDDEN, RESTING, FOCUSED
    }

    public static final class Target {
        public final NativeFocusBinding.Item tab;
        public final Emphasis emphasis;
        public final int durationMs;

        private Target(NativeFocusBinding.Item tab, Emphasis emphasis, boolean reduceMotion) {
            this.tab = tab;
            this.emphasis = emphasis;
            this.durationMs = reduceMotion ? 0 : DURATION_MS;
        }
    }

    /** Shape in the toolbar's own coordinates, measured by the layout and never used for navigation. */
    public static final class Frame {
        public final double x;
        public final double width;
        public final double top, height;
        public final double opacity;

        public Frame(double x, double width, double opacity) { this(x, width, 0, 0, opacity); }

        public Frame(double x, double width, double top, double height, double opacity) {
            if (!Double.isFinite(x) || !Double.isFinite(width) || width < 0
                    || !Double.isFinite(top) || !Double.isFinite(height) || height < 0
                    || !Double.isFinite(opacity) || opacity < 0 || opacity > 1) {
                throw new IllegalArgumentException("Invalid toolbar bubble frame");
            }
            this.x = x;
            this.width = width;
            this.top = top;
            this.height = height;
            this.opacity = opacity;
        }

        /** Sample from the current frame so interrupted transitions can continue without a jump. */
        public Frame interpolate(Frame target, double progress) {
            Objects.requireNonNull(target, "target");
            if (!Double.isFinite(progress) || progress < 0 || progress > 1) {
                throw new IllegalArgumentException("Invalid toolbar bubble interpolation progress");
            }
            if (progress == 0) {
                return this;
            }
            if (progress == 1) {
                return target;
            }
            double currentWeight = 1 - progress;
            return new Frame(x * currentWeight + target.x * progress,
                    width * currentWeight + target.width * progress,
                    top * currentWeight + target.top * progress,
                    height * currentWeight + target.height * progress,
                    opacity * currentWeight + target.opacity * progress);
        }
    }

    private TopTabBubble() {}

    /**
     * Supply the actual selected and focused items from this toolbar's tab registration.
     * The native renderer maps emphasis to its palette and retargets the current animation.
     */
    public static Target resolve(NativeFocusBinding.Item selected, NativeFocusBinding.Item focused,
            boolean toolbarHasActiveScope, boolean tvAppearance, boolean reduceMotion) {
        if (!tvAppearance) {
            return new Target(null, Emphasis.HIDDEN, reduceMotion);
        }
        FocusStyle.State selectedState = readTab(selected);
        boolean hasSelection = selectedState != null && selectedState.visible && selectedState.selected;
        FocusStyle.State focusedState = readTab(focused);
        if (toolbarHasActiveScope && focusedState != null && focusedState.confirmsFocus(focused.role)
                && (!hasSelection || selected.sameGroup(focused))) {
            return new Target(focused, Emphasis.FOCUSED, reduceMotion);
        }
        if (!toolbarHasActiveScope && hasSelection) {
            return new Target(selected, Emphasis.RESTING, reduceMotion);
        }
        return new Target(null, Emphasis.HIDDEN, reduceMotion);
    }

    private static FocusStyle.State readTab(NativeFocusBinding.Item item) {
        return item != null && item.role == FocusStyle.Role.TAB ? item.liveState() : null;
    }
}
