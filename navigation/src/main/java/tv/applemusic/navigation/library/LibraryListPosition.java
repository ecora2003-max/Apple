package tv.applemusic.navigation.library;

import tv.applemusic.navigation.NavigationGraph.Direction;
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

    static boolean upperSection(String nativeName, boolean topSection, boolean downloaded) {
        return topSection && !downloaded && ("PLAYLISTS".equals(nativeName) || "ARTISTS".equals(nativeName)
                || "ALBUMS".equals(nativeName) || "SONGS".equals(nativeName) || "SHOWS".equals(nativeName));
    }

    static double browse(AxisSnapshot axis, Span focus, Span artwork, Direction direction, boolean restoring) {
        double visible = PositionPlanner.ensureVisible(axis, focus);
        if (restoring || direction != Direction.UP && direction != Direction.DOWN) return visible;
        double anchor = axis.viewport.leading + axis.viewport.length() / 3;
        double subject = artwork == null ? focus.center() : artwork.center();
        double desired = PositionPlanner.aligned(axis, subject, anchor, focus);
        // Approaching the anchor from the native first/last layout should not scroll backward.
        if (direction == Direction.DOWN && desired < axis.currentOffset
                || direction == Direction.UP && desired > axis.currentOffset) return visible;
        return desired;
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
