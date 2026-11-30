package tv.applemusic.navigation.position;

import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.position.PositionPlanner.Span;

public final class PagerShelfPositionTest {
    public static void main(String[] args) {
        Span viewport = new Span(100, 400);
        Span body = new Span(130, 320);
        Span card = new Span(160, 240);
        // Another block enters the pager. The body ends at 320, irrespective of its outer title/padding.
        close(-60, PagerShelfPosition.scrollDelta(viewport, body, card, true, false, 20));
        close(0, PagerShelfPosition.scrollDelta(viewport, body, card, true, true, 20));
        close(0, PagerShelfPosition.scrollDelta(viewport, body, new Span(115, 145), false, true, 20));
        // A newly shown fixed header covers 12 pixels of the selected original heading.
        close(-12, PagerShelfPosition.scrollDelta(viewport, body, new Span(88, 120), false, true, 20));
        Span heading = PagerShelfPosition.headingFocusBounds(new Span(105, 155), 120, 1);
        close(-1, PagerShelfPosition.scrollDelta(viewport, body, heading, false, true, 20));
        Span bottomHeading = PagerShelfPosition.headingFocusBounds(new Span(356, 406), 120, 1);
        close(0, PagerShelfPosition.scrollDelta(viewport, body, bottomHeading, false, true, 20));
        Span unavailable = new Span(105, 155);
        assert PagerShelfPosition.headingFocusBounds(unavailable, 120, 0) == unavailable;
        // A late mini-player obscures the card, including its final 107% focus scale.
        close(8.5, PagerShelfPosition.scrollDelta(viewport, body, new Span(305, 405), true, true, 20));
        close(0, PagerShelfPosition.scrollDelta(viewport, new Span(-40, 480), card, true, false, 20));
        close(0, PagerShelfPosition.scrollDelta(viewport, null, card, true, false, 20));
        close(0, PagerShelfPosition.scrollDelta(new Span(200, 200), body, card, true, false, 20));
        assert PagerShelfPosition.horizontalWithinShelf(true, Direction.LEFT);
        assert PagerShelfPosition.horizontalWithinShelf(true, Direction.RIGHT);
        assert !PagerShelfPosition.horizontalWithinShelf(true, Direction.DOWN);
        assert !PagerShelfPosition.horizontalWithinShelf(false, Direction.RIGHT);
        System.out.println("Pager body anchor, visible internal moves, minimum reveal and horizontal stability passed");
    }

    private static void close(double expected, double actual) {
        assert Math.abs(expected - actual) < 0.00001 : expected + " != " + actual;
    }
}
