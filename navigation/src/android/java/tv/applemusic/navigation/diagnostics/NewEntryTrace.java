package tv.applemusic.navigation.diagnostics;

import android.util.Log;

import tv.applemusic.navigation.RegisteredComponentAdapter.Control;
import tv.applemusic.navigation.WindowRouteCoordinator.ContentEntryState;

/** Private diagnostic for the first mounted native New editorial action. */
public final class NewEntryTrace {
    private static final String TAG = "TVNewEntryTrace";

    /** Monotonic observations within one cold process. These never establish current entry readiness. */
    public enum Stage { MODEL_OTHER, MODEL_RETRY, MODEL_CONTENT, PAGE_RENDER, PAGE_MOUNT,
                        SHELF_OBSERVED, FIRST_BOUND, REGION_REGISTERED }

    private static int reportedStages;

    /** All observed renderer and lifecycle callbacks run on the main thread. */
    public static void stage(Stage stage) {
        if (!TopNavigationTrace.enabled()) return;
        int bit = 1 << stage.ordinal();
        if ((reportedStages & bit) != 0) return;
        reportedStages |= bit;
        Log.i("TVNewMountTrace", "event=NEW_MOUNT stage=" + stage);
    }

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
