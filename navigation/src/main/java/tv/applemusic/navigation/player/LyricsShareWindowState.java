package tv.applemusic.navigation.player;

import tv.applemusic.navigation.NavigationHistory;

/** Lifetime of the underlying route's restore token while the original share sheet owns a window. */
final class LyricsShareWindowState {
    enum Change { NONE, OPEN, RELEASE }

    private Object activation;
    private boolean retired;

    static NavigationHistory.Frame confirmedOrigin(NavigationHistory.Frame prepared,
            NavigationHistory.Frame current, boolean focusPending) {
        if (focusPending || current == null || current.focus == null) return null;
        if (prepared == null) return current;
        if (prepared.focus == null || !prepared.route.equals(current.route)
                || !prepared.scope.equals(current.scope) || !prepared.focus.key.equals(current.focus.key)) return null;
        return prepared;
    }

    Change observe(boolean showing, boolean sheetFocused, boolean activityFocused) {
        if (retired) return Change.NONE;
        if (activation == null && showing && sheetFocused && !activityFocused) {
            activation = new Object();
            return Change.OPEN;
        }
        if (activation != null && !showing && activityFocused) return release();
        return Change.NONE;
    }

    Change detach() {
        retired = true;
        return release();
    }

    Object activation() { return activation; }

    private Change release() {
        if (activation == null) return Change.NONE;
        activation = null;
        return Change.RELEASE;
    }
}
