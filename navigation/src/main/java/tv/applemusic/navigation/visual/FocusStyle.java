package tv.applemusic.navigation.visual;

import java.util.Objects;

/** TV presentation derived from native component state. */
public final class FocusStyle {
    public static final double FOCUSED_SCALE = 1.07;
    public static final double DIMMED_BRIGHTNESS = 0.8;
    public static final int FILL_DURATION_MS = 150;
    public static final int SCALE_DURATION_MS = 180;

    public enum Role {
        TAB, TOP_ACTION, ACTION, PRIMARY_FILLED, MEDIA, LINK, OPTION, TEXT_FIELD,
        RANGE, LYRICS, DESTRUCTIVE, STATIC, PLACEHOLDER;

        boolean isFocusTarget() {
            return this != STATIC && this != PLACEHOLDER;
        }

        boolean scales() {
            return this == PRIMARY_FILLED || this == MEDIA;
        }

        boolean dims(Role sibling) {
            if (this == MEDIA) {
                return sibling == MEDIA;
            }
            return this == PRIMARY_FILLED && sibling.isFocusTarget() && sibling != TAB;
        }
    }

    public enum Highlight {
        NONE, NATIVE_GRAY_FILL, TAB_BUBBLE
    }

    public static final class State {
        public final boolean visible;
        public final boolean enabled;
        public final boolean focusable;
        public final boolean focused;
        public final boolean pressed;
        public final boolean selected;
        public final boolean active;
        public final boolean busy;
        public final boolean editing;

        public State(boolean visible, boolean enabled, boolean focusable, boolean focused,
                boolean pressed, boolean selected, boolean active, boolean busy, boolean editing) {
            this.visible = visible;
            this.enabled = enabled;
            this.focusable = focusable;
            this.focused = focused;
            this.pressed = pressed;
            this.selected = selected;
            this.active = active;
            this.busy = busy;
            this.editing = editing;
        }

        boolean confirmsFocus(Role role) {
            return visible && enabled && focusable && focused && role.isFocusTarget();
        }
    }

    public static final class Presentation {
        public final State nativeState;
        public final Highlight highlight;
        public final double visualScale;
        public final double contentBrightness;
        public final boolean blueTabSelection;
        public final boolean rangeEditing;
        public final int fillDurationMs;
        public final int scaleDurationMs;

        private Presentation(State nativeState, Highlight highlight, double visualScale,
                double contentBrightness, boolean blueTabSelection, boolean rangeEditing,
                boolean reduceMotion) {
            this.nativeState = nativeState;
            this.highlight = highlight;
            this.visualScale = visualScale;
            this.contentBrightness = contentBrightness;
            this.blueTabSelection = blueTabSelection;
            this.rangeEditing = rangeEditing;
            this.fillDurationMs = reduceMotion ? 0 : FILL_DURATION_MS;
            this.scaleDurationMs = reduceMotion ? 0 : SCALE_DURATION_MS;
        }
    }

    private FocusStyle() {}

    /** The peer role must come from a currently focused native sibling in the same group. */
    static Presentation resolve(Role role, State state, Role focusedPeer, boolean activeScope,
            boolean tvAppearance, boolean reduceMotion) {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(state, "state");
        boolean showFocus = activeScope && tvAppearance;
        boolean focused = showFocus && state.confirmsFocus(role);
        Highlight highlight = Highlight.NONE;
        if (focused && !role.scales()) {
            highlight = role == Role.TAB ? Highlight.TAB_BUBBLE : Highlight.NATIVE_GRAY_FILL;
        }
        boolean dimmed = showFocus && !focused && state.visible
                && focusedPeer != null && focusedPeer.dims(role);
        return new Presentation(state, highlight, focused && role.scales() ? FOCUSED_SCALE : 1,
                dimmed ? DIMMED_BRIGHTNESS : 1, role == Role.TAB && state.selected,
                role == Role.RANGE && activeScope && state.visible && state.editing, reduceMotion);
    }
}
