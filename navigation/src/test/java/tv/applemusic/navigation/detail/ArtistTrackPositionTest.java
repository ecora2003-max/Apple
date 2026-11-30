package tv.applemusic.navigation.detail;

import tv.applemusic.navigation.position.PositionPlanner.Span;

public final class ArtistTrackPositionTest {
    public static void main(String[] args) {
        Span viewport = new Span(100, 400);
        Span first = new Span(125, 180);
        Span last = new Span(305, 365);
        // A short list already fits above the normal 20-pixel player gap.
        close(0, ArtistTrackPosition.downDelta(viewport, first, last, 20));
        close(0, ArtistTrackPosition.downDelta(viewport, last, last, 20));
        // The last real row starts below the clip and becomes measurable as the list moves.
        close(36, ArtistTrackPosition.downDelta(viewport, new Span(356, 416), null, 20));
        close(6, ArtistTrackPosition.downDelta(viewport, new Span(326, 386), new Span(386, 446), 20));
        close(0, ArtistTrackPosition.downDelta(viewport, new Span(320, 380), new Span(380, 440), 20));
        // On DOWN, only a genuinely occluded target justifies a correction towards the top.
        close(-5.1, ArtistTrackPosition.downDelta(viewport, new Span(97, 157), last, 20));
        // Final focus scale needs 2.8 extra pixels at the bottom despite a zero layout gap.
        close(2.8, ArtistTrackPosition.downDelta(viewport, new Span(320, 400), new Span(320, 400), 0));
        System.out.println("Finite Artist Top Songs end, late row placement and clipped focus passed");
    }

    private static void close(double expected, double actual) {
        assert Math.abs(expected - actual) < 0.00001 : expected + " != " + actual;
    }
}
