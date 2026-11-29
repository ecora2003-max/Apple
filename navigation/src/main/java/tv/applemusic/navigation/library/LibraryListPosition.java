package tv.applemusic.navigation.library;

import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.position.PositionPlanner.AxisSnapshot;
import tv.applemusic.navigation.position.PositionPlanner.Span;

/** Position the confirmed Library item inside its measured unobscured viewport. */
final class LibraryListPosition {
    private LibraryListPosition() {}

    static Span viewport(Span list, int topBottom, int miniTop) {
        return PositionPlanner.contentViewport(list,
                topBottom < 0 ? list.leading : topBottom,
                miniTop < 0 ? list.trailing : miniTop);
    }

    static double target(AxisSnapshot axis, Span focus, Span artwork, boolean grid, double gap,
            boolean restoring) {
        if (restoring && focus.leading >= axis.viewport.leading && focus.trailing <= axis.viewport.trailing) {
            return axis.currentOffset;
        }
        if (artwork != null) return PositionPlanner.artworkCenter(axis, artwork, focus);
        if (grid) return PositionPlanner.ensureVisible(axis, focus);
        return PositionPlanner.rowBottom(axis, focus, focus, gap);
    }
}
