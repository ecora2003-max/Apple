package tv.applemusic.navigation.visual;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Refresh only registered peers of the same visual group, never inspect the visible screen. */
public final class FocusPresentationGroup {
    public interface Renderer {
        void refresh(NativeFocusBinding.Item focusedPeer, boolean activeScope,
                boolean tvAppearance, boolean reducedMotion);
    }

    private final Map<NativeFocusBinding.Item, Renderer> items = new LinkedHashMap<>();
    private NativeFocusBinding.Item focused;
    private boolean active;
    private boolean tv;
    private boolean reduced;

    public void bind(NativeFocusBinding.Item item, Renderer renderer) {
        items.put(Objects.requireNonNull(item), Objects.requireNonNull(renderer));
        renderer.refresh(focused, active, tv, reduced);
    }

    public void unbind(NativeFocusBinding.Item item) {
        items.remove(item);
        if (focused == item) {
            focused = null;
            refresh();
        }
    }

    public void onNativeFocusChanged(NativeFocusBinding.Item item, boolean hasFocus) {
        if (!items.containsKey(item)) return;
        if (hasFocus) {
            FocusStyle.State state = item.liveState();
            if (state == null || !state.confirmsFocus(item.role)) return;
            focused = item;
        } else if (focused == item) {
            focused = null;
        } else {
            return;
        }
        refresh();
    }

    public void context(boolean activeScope, boolean tvAppearance, boolean reducedMotion) {
        active = activeScope;
        tv = tvAppearance;
        reduced = reducedMotion;
        refresh();
    }

    /** Item model (selection, playback, busy, pressed) event; independent of focus. */
    public void refreshItem(NativeFocusBinding.Item item) {
        Renderer renderer = items.get(item);
        if (renderer != null) renderer.refresh(focused, active, tv, reduced);
    }

    private void refresh() {
        // Owners may dispose/rebind in a renderer callback; stale entries must not be applied.
        for (NativeFocusBinding.Item item : items.keySet().toArray(new NativeFocusBinding.Item[0])) {
            refreshItem(item);
        }
    }
}
