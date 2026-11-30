package tv.applemusic.navigation.search;

import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.visual.FocusStyle;

/** Space for an actual first-row tile, including its focus drawing around the native pivot. */
final class GenreViewportReserve {
    static PositionPlanner.Span scaled(int top, int height, float pivotY) {
        double pivot = Math.max(0, Math.min(height, pivotY));
        double expansion = FocusStyle.FOCUSED_SCALE - 1;
        return new PositionPlanner.Span(top - Math.ceil(pivot * expansion),
                top + height + Math.ceil((height - pivot) * expansion));
    }

    static int firstPadding(int basePadding, int currentPadding, int clipTop, double scaledTop) {
        // Measurement is in the current native layout; never consume the native padding itself.
        return (int) Math.min(Integer.MAX_VALUE, Math.max(basePadding,
                currentPadding + Math.ceil(clipTop - scaledTop)));
    }

    static double position(PositionPlanner.AxisSnapshot axis, PositionPlanner.Span artwork,
            PositionPlanner.Span scaledBounds, boolean horizontal, boolean firstAtStart) {
        // No rescan/centering on a move within a row or the already visible first row.
        return horizontal || firstAtStart ? PositionPlanner.ensureVisible(axis, scaledBounds)
                : PositionPlanner.artworkCenter(axis, artwork, scaledBounds);
    }

    private GenreViewportReserve() {}
}
