package tv.applemusic.navigation.library;

import tv.applemusic.navigation.NavigationGraph.Direction;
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
        upperBrowsePlacement();
        System.out.println("LibraryListPositionTest: obscured restores, native anchors and clipped viewport passed");
    }

    private static void upperBrowsePlacement() {
        for (String name : new String[]{"PLAYLISTS", "ARTISTS", "ALBUMS", "SONGS", "SHOWS"}) {
            assert LibraryListPosition.upperSection(name, true, false);
            assert !LibraryListPosition.upperSection(name, false, false);
            assert !LibraryListPosition.upperSection(name, true, true);
        }
        for (String name : new String[]{null, "DOWNLOADED", "RECENTLY_ADDED", "MUSICVIDEOS", "GENRES", "PINS"}) {
            assert !LibraryListPosition.upperSection(name, true, false);
        }
        Span viewport = LibraryListPosition.viewport(new Span(80, 780), 120, 720);
        AxisSnapshot axis = new AxisSnapshot(viewport, -1000, 1000, 0);
        Span row = new Span(505, 575), tile = new Span(391, 563), art = new Span(405, 505);
        assert LibraryListPosition.browse(axis, row, null, Direction.DOWN, false) == 220;
        assert LibraryListPosition.browse(axis, tile, art, Direction.DOWN, false) == 135;
        assert LibraryListPosition.browse(axis, tile, art, Direction.RIGHT, false) == 0;
        assert LibraryListPosition.browse(axis, tile, art, Direction.DOWN, true) == 0;
        assert LibraryListPosition.browse(axis, row, null, null, false) == 0;
        assert LibraryListPosition.browse(axis, row, null, Direction.UP, false) == 0;
        assert LibraryListPosition.browse(axis, new Span(651, 750), null, Direction.LEFT, false) == 30;
        assert LibraryListPosition.browse(axis, new Span(75, 145), null, Direction.UP, true) == -45;
        assert LibraryListPosition.browse(axis, new Span(155, 225), null, Direction.UP, false) == -130;
        // Both media image and trailing caption must fit when the preferred image anchor would clip the label.
        assert LibraryListPosition.browse(axis, new Span(250, 805), new Span(250, 345),
                Direction.DOWN, false) == 85;
        AxisSnapshot start = new AxisSnapshot(viewport, 0, 1000, 0);
        AxisSnapshot end = new AxisSnapshot(viewport, -1000, 30, 0);
        assert LibraryListPosition.browse(start, new Span(155, 225), null, Direction.UP, false) == 0;
        assert LibraryListPosition.browse(end, row, null, Direction.DOWN, false) == 30;
        // The same relative anchor follows a shorter native viewport on rotation or player resize.
        AxisSnapshot small = new AxisSnapshot(new Span(120, 480), -1000, 1000, 0);
        assert LibraryListPosition.browse(small, new Span(270, 310), null, Direction.DOWN, false) == 50;
    }
}
