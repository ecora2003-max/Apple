package tv.applemusic.navigation.settings;

import java.util.List;

import tv.applemusic.navigation.input.InputRouter.Key;

/** Uses the original measurement order and the completed FlowRow groups. */
public final class AudioQualityFlowOrder {
    public enum Role { CANCEL, ACCEPT }

    private final Role first, second;
    private final Key towardFirst, towardSecond;

    private AudioQualityFlowOrder(Role first, Role second, Key towardFirst, Key towardSecond) {
        this.first = first;
        this.second = second;
        this.towardFirst = towardFirst;
        this.towardSecond = towardSecond;
    }

    public static AudioQualityFlowOrder from(Role first, Role second, List<?> rows, boolean rtl) {
        if (first == null || second == null || first == second || rows == null) return null;
        if (rows.size() == 1 && rowSize(rows.get(0)) == 2) {
            Key leading = rtl ? Key.RIGHT : Key.LEFT;
            Key trailing = rtl ? Key.LEFT : Key.RIGHT;
            return new AudioQualityFlowOrder(first, second, leading, trailing);
        }
        if (rows.size() == 2 && rowSize(rows.get(0)) == 1 && rowSize(rows.get(1)) == 1) {
            // The original Material measure inserts each completed row at index zero.
            return new AudioQualityFlowOrder(first, second, Key.DOWN, Key.UP);
        }
        return null;
    }

    private static int rowSize(Object row) {
        return row instanceof List ? ((List<?>) row).size() : 0;
    }

    public Role destination(Role focused, Key key) {
        if (focused == first && key == towardSecond) return second;
        if (focused == second && key == towardFirst) return first;
        return null;
    }
}
