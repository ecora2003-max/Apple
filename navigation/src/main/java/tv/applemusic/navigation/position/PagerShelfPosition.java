package tv.applemusic.navigation.position;

import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.position.PositionPlanner.AxisSnapshot;
import tv.applemusic.navigation.position.PositionPlanner.Span;
import tv.applemusic.navigation.visual.FocusStyle;

/** Vertical position of a confirmed target in a horizontally paged shelf. */
public final class PagerShelfPosition {
    private PagerShelfPosition() {}

    public static boolean horizontalWithinShelf(boolean sameShelf, Direction direction) {
        return sameShelf && (direction == Direction.LEFT || direction == Direction.RIGHT);
    }

    public static double scrollDelta(Span viewport, Span body, Span target, boolean card,
            boolean preservePosition, int gap) {
        double extra = card ? target.length() * (FocusStyle.FOCUSED_SCALE - 1) / 2 : 0;
        Span focused = new Span(target.leading - extra, target.trailing + extra);
        double range = Math.max(Math.abs(focused.leading - viewport.trailing),
                Math.abs(focused.trailing - viewport.leading));
        AxisSnapshot axis = new AxisSnapshot(viewport, -range, range, 0);
        if (preservePosition || !card || body == null) return PositionPlanner.ensureVisible(axis, focused);
        return PositionPlanner.visualGroupBottom(axis, body, focused, gap);
    }
}
