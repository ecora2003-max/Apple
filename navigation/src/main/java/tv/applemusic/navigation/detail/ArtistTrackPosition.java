package tv.applemusic.navigation.detail;

import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.position.PositionPlanner.AxisSnapshot;
import tv.applemusic.navigation.position.PositionPlanner.Span;
import tv.applemusic.navigation.visual.FocusStyle;

/** RowBottom for the finite, single-column Artist Top Songs preview. */
public final class ArtistTrackPosition {
    private ArtistTrackPosition() {}

    public static double downDelta(Span viewport, Span row, Span lastRow, int gap) {
        double extra = row.length() * (FocusStyle.FOCUSED_SCALE - 1) / 2;
        Span focused = new Span(row.leading - extra, row.trailing + extra);
        double range = Math.max(Math.abs(focused.leading - viewport.trailing),
                Math.abs(focused.trailing - viewport.leading));
        AxisSnapshot axis = new AxisSnapshot(viewport, -range, range, 0);
        double visible = PositionPlanner.ensureVisible(axis, focused);
        if (visible < 0) return visible;
        double preferred = PositionPlanner.rowBottom(axis, row, focused, gap);
        return Math.max(visible, PositionPlanner.trackGroupDown(axis, preferred, lastRow, gap));
    }
}
