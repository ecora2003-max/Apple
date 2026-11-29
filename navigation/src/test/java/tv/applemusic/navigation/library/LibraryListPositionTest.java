package tv.applemusic.navigation.library;

import tv.applemusic.navigation.position.PositionPlanner.AxisSnapshot;
import tv.applemusic.navigation.position.PositionPlanner.Span;

public final class LibraryListPositionTest {
    public static void main(String[] args) {
        Span list = new Span(100, 1000);
        Span visible = LibraryListPosition.viewport(list, 180, 850);
        assert visible.leading == 180 && visible.trailing == 850;
        AxisSnapshot withChrome = new AxisSnapshot(visible, -1200, 1200, 120);
        AxisSnapshot noChrome = new AxisSnapshot(LibraryListPosition.viewport(list, -1, -1), -1200, 1200, 120);

        Span lowerRow = new Span(805, 925);
        assert LibraryListPosition.target(noChrome, lowerRow, null, false, 20, true) == 120;
        assert LibraryListPosition.target(withChrome, lowerRow, null, false, 20, true) == 215;
        assert LibraryListPosition.target(withChrome, lowerRow, null, false, 20, false) == 215;

        Span upperTile = new Span(150, 270);
        Span upperArt = new Span(170, 230);
        assert LibraryListPosition.target(noChrome, upperTile, upperArt, true, 0, true) == 120;
        assert LibraryListPosition.target(withChrome, upperTile, upperArt, true, 0, true) == -195;
        assert LibraryListPosition.target(withChrome, upperTile, null, true, 0, true) == 90;

        Span clear = new Span(310, 400);
        assert LibraryListPosition.target(withChrome, clear, null, false, 20, true) == 120;
        assert LibraryListPosition.viewport(list, 900, 800).length() == 0;
        assert LibraryListPosition.viewport(new Span(200, 750), 180, 850).leading == 200;
        assert LibraryListPosition.viewport(new Span(200, 750), 180, 850).trailing == 750;
        System.out.println("LibraryListPositionTest: obscured restores, native anchors and clipped viewport passed");
    }
}
