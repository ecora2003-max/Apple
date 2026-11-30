package tv.applemusic.navigation.compose;

import java.util.List;

/** One request per physical popup opening. Its existing native focus always takes precedence. */
final class ToolbarMenuOpening {
    private boolean spent, hadWindowFocus;

    void windowFocus(boolean focused) {
        if (!focused && hadWindowFocus) spent = true;
        hadWindowFocus |= focused;
    }

    static boolean sameWindow(Object anchor, Object actualAnchor, Object windowToken,
            Object anchorToken, Object popupToken) {
        return anchor != null && anchor == actualAnchor && windowToken != null
                && windowToken == anchorToken && windowToken == popupToken;
    }

    boolean claim(boolean ready, boolean hasFocusedRow) {
        if (spent || !ready && !hasFocusedRow) return false;
        spent = true;
        return !hasFocusedRow;
    }

    void finish() {
        spent = true;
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
