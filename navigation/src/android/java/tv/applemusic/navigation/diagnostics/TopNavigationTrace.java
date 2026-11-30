package tv.applemusic.navigation.diagnostics;

import android.util.Log;
import android.view.KeyEvent;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.WindowRouteCoordinator.TopInputSnapshot;
import tv.applemusic.navigation.compose.ComposeTabRow;
import tv.applemusic.navigation.input.AndroidInputDispatcher;
import tv.applemusic.navigation.input.InputRouter;

/** Private, diagnostic-build-only trace for the fixed shared toolbar controls. */
public final class TopNavigationTrace {
    private static final boolean DIAGNOSTIC_BUILD = false;
    private static final String TAG = "TVTopNavTrace";

    public enum Control { NONE, MENU, TAB, LEADING, TRAILING, OVERFLOW }
    public enum Tab { NONE, LIBRARY, NEW, HOME, RADIO, SEARCH, OTHER }
    public enum Ordinal { NONE, FIRST, SECOND, THIRD, FOURTH, FIFTH }

    private TopNavigationTrace() {}

    public static boolean enabled() { return DIAGNOSTIC_BUILD; }

    public static boolean dispatch(WindowRouteCoordinator regions, AndroidInputDispatcher dispatcher,
            KeyEvent event) {
        if (!enabled()) return dispatcher.dispatch(event);
        InputRouter.Key key = AndroidInputDispatcher.navigationKey(event);
        TopInputSnapshot before = observe(regions, key);
        boolean handled = dispatcher.dispatch(event);
        TopInputSnapshot after = observe(regions, key);
        if (before == null || after == null) return handled;
        Log.i(TAG, "event=INPUT key=" + key + " topRegistered=" + before.topRegistered
                + " topOwnsInput=" + before.topOwnsInput + " sourceNativeConfirmed=" + before.nativeConfirmed
                + " sourcePending=" + before.pending + " " + fields("source", before.logical, before.logicalTabIndex)
                + " handled=" + handled + " shortEdge=" + before.shortEdge
                + " " + fields("shortTarget", before.shortTarget, before.targetTabIndex)
                + " " + fields("logicalAfter", after.logical, after.logicalTabIndex)
                + " " + fields("confirmed", after.confirmed, after.confirmedTabIndex)
                + " pending=" + after.pending + " nativeConfirmed=" + after.nativeConfirmed);
        return handled;
    }

    private static TopInputSnapshot observe(WindowRouteCoordinator regions, InputRouter.Key key) {
        try {
            return regions.inspectTopInput(key);
        } catch (RuntimeException staleBinding) {
            // A diagnostic read must never interrupt or replay an actual input.
            return null;
        }
    }

    public static void bind(Key key, int tabIndex, boolean nativeFocused, boolean boundsAvailable) {
        if (enabled()) Log.i(TAG, "event=BIND " + fields("control", key, tabIndex)
                + " nativeFocused=" + nativeFocused + " boundsAvailable=" + boundsAvailable);
    }

    public static void draw(Key key, int tabIndex, boolean nativeFocused, boolean boundsAvailable,
            boolean attempted, boolean succeeded) {
        if (enabled()) Log.i(TAG, "event=DRAW " + fields("control", key, tabIndex)
                + " nativeFocused=" + nativeFocused + " boundsAvailable=" + boundsAvailable
                + " attempted=" + attempted + " succeeded=" + succeeded);
    }

    public static void focus(Key key, int tabIndex, boolean nativeFocused) {
        if (enabled()) Log.i(TAG, "event=FOCUS " + fields("control", key, tabIndex)
                + " nativeFocused=" + nativeFocused);
    }

    private static String fields(String prefix, Key key, int tabIndex) {
        Control control = control(key);
        Tab tab = control == Control.TAB ? tab(key.item) : Tab.NONE;
        Ordinal ordinal = control == Control.TAB && tabIndex >= 0 && tabIndex < 5
                ? Ordinal.values()[tabIndex + 1] : Ordinal.NONE;
        return prefix + "=" + control + " " + prefix + "Tab=" + tab + " " + prefix + "Ordinal=" + ordinal;
    }

    private static Control control(Key key) {
        if (key == null || !ComposeTabRow.GROUP.equals(key.group)) return Control.NONE;
        if (ComposeTabRow.isTab(key.item)) return Control.TAB;
        switch (key.item) {
            case ComposeTabRow.MENU: return Control.MENU;
            case ComposeTabRow.LEADING: return Control.LEADING;
            case ComposeTabRow.OVERFLOW: return Control.OVERFLOW;
            default: return key.item.startsWith("side:") ? Control.TRAILING : Control.NONE;
        }
    }

    private static Tab tab(String item) {
        switch (item) {
            case "tab:LIBRARY": return Tab.LIBRARY;
            case "tab:NEW": return Tab.NEW;
            case "tab:HOME": return Tab.HOME;
            case "tab:RADIO": return Tab.RADIO;
            case "tab:SEARCH": return Tab.SEARCH;
            default: return Tab.OTHER;
        }
    }
}
