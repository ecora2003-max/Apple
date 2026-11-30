package tv.applemusic.navigation.compose;

import java.util.List;

/** One confirmed entry per physical popup opening. Its existing native focus always takes precedence. */
final class ToolbarMenuOpening {
    private static final int MAX_WAIT_FRAMES = 6;
    private static final int MAX_REQUESTS = 2;
    private boolean spent, hadWindowFocus;
    private int waitFrames, requests;
    private Object firstAction;

    void windowFocus(boolean focused) {
        if (!focused && hadWindowFocus) finish();
        hadWindowFocus |= focused;
    }

    static boolean sameWindow(Object anchor, Object actualAnchor, Object windowToken,
            Object anchorToken, Object popupToken) {
        return anchor != null && anchor == actualAnchor && windowToken != null
                && windowToken == anchorToken && windowToken == popupToken;
    }

    boolean pending() { return !spent; }

    boolean beginRequest(Object action, boolean ready) {
        if (action == null || firstAction != null && firstAction != action) finish();
        if (spent) return false;
        firstAction = action;
        if (!ready) {
            if (++waitFrames >= MAX_WAIT_FRAMES) finish();
            return false;
        }
        requests++;
        return true;
    }

    void result(boolean obtained) {
        if (obtained || requests >= MAX_REQUESTS) finish();
    }

    void finish() {
        spent = true;
        firstAction = null;
    }

    /** The two verified native loops render enabled model actions in original order. */
    static boolean first(List<?> rows, Object model, Object action, Object supplemental) {
        if (model == null || action == null) return false;
        if (rows == null || rows.isEmpty()) return action == supplemental;
        if (rows.get(0) != model) return false;
        for (int index = 1; index < rows.size(); index++) {
            if (rows.get(index) == model) return false;
        }
        return true;
    }
}
