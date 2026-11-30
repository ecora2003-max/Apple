package tv.applemusic.navigation.library;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import tv.applemusic.navigation.input.InputRouter;

/** Horizontal movement between the native page indices of one Cover indicator row. */
final class CoverIndicatorRow implements InputRouter.Target {
    interface Indicator {
        boolean focused();
        boolean requestFocus();
    }

    private final Map<Integer, Indicator> indicators = new HashMap<>();
    private final InputRouter router = new InputRouter();
    private int source, count;
    private boolean rtl;
    private final Map<InputRouter.Key, Long> downTimes = new EnumMap<>(InputRouter.Key.class);
    private Indicator current, movingFrom, expected;
    private final Map<InputRouter.Key, Indicator> waiting = new EnumMap<>(InputRouter.Key.class);

    CoverIndicatorRow() {
        router.setContext(new InputRouter.Context(new InputRouter.Scope(this, null), null));
    }

    void attach(int index, Indicator indicator) {
        Indicator old = indicators.put(index, indicator);
        if (old != null && old != indicator) cancelInput();
    }

    void detach(int index, Indicator indicator) {
        if (indicators.remove(index, indicator)) cancelInput();
    }

    void cancelInput() {
        router.cancelActivePresses();
        downTimes.clear();
        waiting.clear();
        movingFrom = expected = null;
    }

    void focusChanged(int index, Indicator item, boolean active) {
        if (indicators.get(index) != item) return;
        if (active) {
            if (current == item) return;
            current = item;
            if (expected == item) {
                movingFrom = expected = null;
                waiting.clear();
            } else cancelInput();
        } else if (current == item) {
            current = null;
            if (movingFrom != item) cancelInput();
        }
    }

    void reconcileFocus() {
        for (Indicator item : indicators.values()) {
            if (item.focused()) return;
        }
        current = null;
        cancelInput();
    }

    boolean empty() { return indicators.isEmpty(); }

    boolean navigate(int index, Indicator indicator, int pages, boolean rightToLeft,
            InputRouter.Key key, InputRouter.Phase phase, long downTime, long eventTime) {
        if (key != InputRouter.Key.LEFT && key != InputRouter.Key.RIGHT) return false;
        if (!indicator.focused()) return false;
        if (indicators.get(index) != indicator || index < 0 || index >= pages) return true;
        if (current != indicator) focusChanged(index, indicator, true);
        source = index;
        count = pages;
        rtl = rightToLeft;
        Long previous = downTimes.get(key);
        if (phase == InputRouter.Phase.DOWN) {
            // Losing a window can prevent delivery of the matching up.
            if (previous == null || previous.longValue() != downTime) {
                if (router.ownsSequence(key)) router.handle(key, InputRouter.Phase.UP, eventTime);
                waiting.remove(key);
            }
            downTimes.put(key, downTime);
        } else if (previous == null || previous.longValue() != downTime) {
            // A repeat that started elsewhere must not enter through native spatial search.
            return true;
        }
        boolean consumed = router.handle(key, phase, eventTime);
        if (phase == InputRouter.Phase.UP) {
            downTimes.remove(key);
            waiting.remove(key);
        }
        return consumed;
    }

    @Override public InputRouter.Policy policy(InputRouter.Key key) { return InputRouter.Policy.REPEAT; }

    @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeat, long heldMillis) {
        int next = source + ((key == InputRouter.Key.RIGHT) != rtl ? 1 : -1);
        Indicator target = indicators.get(next);
        Indicator from = indicators.get(source);
        if (next < 0 || next >= count || target == null || waiting.get(key) == from) return;
        // The native callback can report focus before requestFocus returns.
        movingFrom = from;
        expected = target;
        waiting.put(key, from);
        if (!target.requestFocus() && expected == target) movingFrom = expected = null;
    }
}
