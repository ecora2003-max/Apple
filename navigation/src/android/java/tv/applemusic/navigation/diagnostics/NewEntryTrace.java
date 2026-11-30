package tv.applemusic.navigation.diagnostics;

import android.util.Log;

import tv.applemusic.navigation.RegisteredComponentAdapter.Control;
import tv.applemusic.navigation.WindowRouteCoordinator.ContentEntryState;

/** Private diagnostic for the first mounted native New editorial action. */
public final class NewEntryTrace {
    private static final String TAG = "TVNewEntryTrace";

    public enum Kind { NONE, HEADING, CARD }

    private Control binding;
    private ContentEntryState state = ContentEntryState.ABSENT;
    private Kind kind = Kind.NONE;

    public void update(ContentEntryState next, Kind nextKind, Control control) {
        if (!TopNavigationTrace.enabled()) return;
        if (next == ContentEntryState.ABSENT || control == null || nextKind == Kind.NONE) {
            clear();
            return;
        }
        if (binding != null && binding != control) clear();
        if (state == next && kind == nextKind) return;
        binding = control;
        state = next;
        kind = nextKind;
        report();
    }

    public void clear() {
        if (!TopNavigationTrace.enabled() || state == ContentEntryState.ABSENT) return;
        binding = null;
        state = ContentEntryState.ABSENT;
        kind = Kind.NONE;
        report();
    }

    private void report() {
        Log.i(TAG, "event=NEW_ENTRY state=" + state + " kind=" + kind);
    }
}
