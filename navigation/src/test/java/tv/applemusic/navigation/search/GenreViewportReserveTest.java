package tv.applemusic.navigation.search;

import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.position.PositionPlanner.Span;

public final class GenreViewportReserveTest {
    public static void main(String[] args) {
        // Native first-row top 48 is partly behind the fixed header's clip at 60.
        Span initial = GenreViewportReserve.scaled(48, 100, 50);
        assert initial.leading == 44 && initial.trailing == 152;
        int padded = GenreViewportReserve.firstPadding(20, 20, 60, initial.leading);
        assert padded == 36;
        Span settled = GenreViewportReserve.scaled(64, 100, 50);
        assert settled.leading == 60 && settled.trailing == 168;
        assert GenreViewportReserve.firstPadding(20, 36, 60, settled.leading) == 36;
        // A larger native gap is preserved and a geometry change cannot erase base padding.
        assert GenreViewportReserve.firstPadding(20, 20, 60, 90) == 20;
        assert GenreViewportReserve.firstPadding(20, 36, 40, settled.leading) == 20;
        // All actual pivots, including an unusual native bottom pivot, have reserve.
        assert GenreViewportReserve.scaled(64, 100, 0).leading == 64;
        assert GenreViewportReserve.scaled(64, 100, 100).leading == 56;
        PositionPlanner.AxisSnapshot start = new PositionPlanner.AxisSnapshot(new Span(60, 350), 0, 900, 0);
        assert GenreViewportReserve.position(start, new Span(64, 164), settled, false, true) == 0;
        assert GenreViewportReserve.position(start, new Span(64, 164), settled, true, false) == 0;
        PositionPlanner.AxisSnapshot scrolled = new PositionPlanner.AxisSnapshot(new Span(60, 350), 0, 900, 150);
        // A real upper clipping deficit is corrected minimally, not recentered on horizontal movement.
        Span clipped = GenreViewportReserve.scaled(62, 100, 50);
        assert GenreViewportReserve.position(scrolled, new Span(62, 162), clipped, true, false) == 148;
        System.out.println("Genre first-row and focused-scale viewport reserve passed");
    }
}
