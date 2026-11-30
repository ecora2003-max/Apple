package tv.applemusic.navigation.position;

import tv.applemusic.navigation.position.PositionController.Placement;
import tv.applemusic.navigation.position.PositionPlanner.AxisSnapshot;
import tv.applemusic.navigation.position.PositionPlanner.Span;

public final class PositionFixtureTest {
    public static void main(String[] args) {
        usesMeasuredViewportAndGenreClip();
        centersArtworkWithinNaturalBounds();
        positionsRowsAndLyricsInMeasuredPanes();
        stopsDownAtTheMeasuredTrackGroupEnd();
        anchorsShelfHeaderAndContentsAsOneGroup();
        keepsVisibleShelfAfterCanceledEntryMotion();
        alignsShelfCardsInReadingOrder();
        usesTheThirdHistoryRowAndNaturalEnd();
        replacesAndCancelsNativeMoves();
        keepsUnchangedTargetsAndUnaffectedAxes();
        jumpsToTheFinalOffsetWhenAnimationsAreOff();
        handlesSynchronousCompletionAndCancellation();
        System.out.println("P3 position fixtures passed (12 scenarios, no native UI).");
    }

    private static void usesMeasuredViewportAndGenreClip() {
        Span safeArea = span(12, 768);
        Span content = PositionPlanner.contentViewport(safeArea, 82, 708);
        at(82, content.leading);
        at(708, content.trailing);

        Span genres = PositionPlanner.genreClip(content, 150, 12);
        at(162, genres.leading);
        at(708, genres.trailing);

        Span noPlayer = PositionPlanner.contentViewport(safeArea, 82, safeArea.trailing);
        at(768, noPlayer.trailing);
        Span noRoom = PositionPlanner.genreClip(content, 708, 12);
        at(0, noRoom.length());
        at(70, PositionPlanner.ensureVisible(
                new AxisSnapshot(noRoom, 0, 500, 70), span(160, 260)));
    }

    private static void centersArtworkWithinNaturalBounds() {
        AxisSnapshot axis = axis(80, 720, 0, 600, 180);
        at(310, PositionPlanner.artworkCenter(axis, span(480, 580), span(474, 612)));
        Span card = span(474, 612);
        at(180, PositionPlanner.gridArtworkCenter(axis, span(480, 580), card, true, 1.07));
        at(180, PositionPlanner.gridArtworkCenter(axis, span(480.5, 580.5), card, true, 1.07));
        at(310, PositionPlanner.gridArtworkCenter(axis, span(480, 580), card, false, 1.07));
        // The near-edge card fits at rest, but the 107% focus rendering would clip.
        at(413, PositionPlanner.gridArtworkCenter(axis, span(583, 683), span(580, 718), true, 1.07));
        at(0, PositionPlanner.gridArtworkCenter(axis, span(84, 184), span(82, 220), true, 1.07));

        at(0, PositionPlanner.artworkCenter(axis(80, 720, 0, 600, 0),
                span(100, 200), span(94, 230)));
        at(600, PositionPlanner.artworkCenter(axis(80, 720, 0, 600, 580),
                span(600, 680), span(594, 708)));
        at(0, PositionPlanner.artworkCenter(axis(80, 720, 0, 0, 0),
                span(235, 335), span(225, 365)));
    }

    private static void positionsRowsAndLyricsInMeasuredPanes() {
        Span row = span(642, 726);
        Span scaledRow = span(638, 730);
        at(125, PositionPlanner.rowBottom(axis(86, 700, 0, 500, 85), row, scaledRow, 14));
        at(85, PositionPlanner.rowBottom(axis(86, 768, 0, 500, 85), row, scaledRow, 42));
        at(14, PositionPlanner.absoluteStart(axis(86, 768, 14, 500, 85)));

        AxisSnapshot lyrics = axis(210, 610, 0, 500, 180);
        at(270, PositionPlanner.readingCenter(lyrics, span(480, 520), span(480, 520)));
        at(190, PositionPlanner.ensureVisible(lyrics, span(595, 620)));
        at(165, PositionPlanner.ensureVisible(lyrics, span(195, 240)));
    }

    private static void stopsDownAtTheMeasuredTrackGroupEnd() {
        AxisSnapshot pane = axis(80, 700, 0, 500, 180);
        // Short album: the action is already above the 12 px gap. Several Down presses stay put.
        Span footer = span(616, 662);
        at(180, PositionPlanner.trackGroupDown(pane, 120, footer, 12));
        at(180, PositionPlanner.trackGroupDown(pane, 256, footer, 12));
        // Without a CTA the native last track is the group end. Reveal only the remaining 34 px.
        Span lastTrack = span(638, 722);
        at(214, PositionPlanner.trackGroupDown(pane, 320, lastTrack, 12));
        at(196, PositionPlanner.trackGroupDown(pane, 196, lastTrack, 12));
        // End not yet laid out in a long album. Use the normal target until its row appears.
        at(300, PositionPlanner.trackGroupDown(pane, 300, null, 12));
        at(180, PositionPlanner.trackGroupDown(pane, 100, null, 12));
        at(500, PositionPlanner.trackGroupDown(pane, 700, span(2040, 2082), 12));
        AxisSnapshot later = axis(80, 700, 0, 500, 248);
        at(260, PositionPlanner.trackGroupDown(later, 300, span(660, 700), 12));
        AxisSnapshot stopped = axis(80, 700, 0, 500, 260);
        at(260, PositionPlanner.trackGroupDown(stopped, 300, span(648, 688), 12));
        // The original unconstrained Up/other-section row planner still moves in either direction.
        at(152, PositionPlanner.rowBottom(pane, footer, footer, 10));
    }

    private static void anchorsShelfHeaderAndContentsAsOneGroup() {
        AxisSnapshot axis = axis(80, 700, 0, 600, 225);
        Span wholeShelf = span(320, 720);
        at(269, PositionPlanner.visualGroupBottom(axis, wholeShelf, span(320, 370), 24));
        at(269, PositionPlanner.visualGroupBottom(axis, wholeShelf, span(393, 730), 24));

        AxisSnapshot afterAlignment = axis(80, 700, 0, 600, 269);
        at(269, PositionPlanner.visualGroupBottom(afterAlignment, span(276, 676),
                span(349, 686), 24));

        Span oversized = span(55, 850);
        at(200, PositionPlanner.visualGroupBottom(axis, oversized, span(55, 100), 24));
        at(315, PositionPlanner.visualGroupBottom(axis, oversized, span(710, 790), 24));

        // A focus target larger than its viewport stays stable while covering it.
        at(225, PositionPlanner.ensureVisible(axis, span(55, 850)));
    }

    private static void keepsVisibleShelfAfterCanceledEntryMotion() {
        PositionController controller = new PositionController();
        FixtureAxis vertical = new FixtureAxis();
        FixtureAxis horizontal = new FixtureAxis();
        vertical.offset = 200;
        AxisSnapshot original = axis(80, 700, 0, 1000, vertical.offset);
        double target = PositionPlanner.visualGroupBottom(original, span(345, 745), span(390, 730), 24);
        at(269, target);
        check(controller.position(controller.begin(), null, new Placement(vertical, target), false));
        FixtureMotion obsolete = vertical.lastMove;

        // The next native focus request cancels both axes while the first is moving.
        vertical.offset = 240;
        controller.cancel();
        equal(1, obsolete.cancels);
        AxisSnapshot interrupted = axis(80, 700, 0, 1000, vertical.offset);
        // An internal move to a fully visible item must not restart the interrupted outer motion.
        target = PositionPlanner.shelfBodyBottom(interrupted, span(350, 705), span(350, 690), 24, true);
        at(240, target);
        check(controller.position(controller.begin(), new Placement(horizontal, 120),
                new Placement(vertical, target), false));
        equal(1, vertical.animations);
        obsolete.finish();
        at(240, vertical.offset);
        at(232, PositionPlanner.shelfBodyBottom(interrupted, span(350, 705), span(72, 113), 24, true));
        at(250, PositionPlanner.shelfBodyBottom(interrupted, null, span(610, 710), 24, false));
        // A tall heading must not suppress entry alignment of the actual shelf body.
        at(269, PositionPlanner.shelfBodyBottom(interrupted, span(350, 705), span(350, 690), 24, false));
    }

    private static void alignsShelfCardsInReadingOrder() {
        AxisSnapshot shelf = axis(32, 640, 0, 350, 75);
        at(215, PositionPlanner.shelfLeading(shelf, span(188, 328), span(181, 335), 48));
        at(350, PositionPlanner.shelfLeading(shelf, span(520, 635), span(513, 642), 48));

        // The native adapter has expressed the mirrored RTL axis in reading order.
        AxisSnapshot rtlShelf = axis(-640, -32, 0, 350, 75);
        at(215, PositionPlanner.shelfLeading(rtlShelf,
                span(-484, -344), span(-491, -337), -624));
    }

    private static void usesTheThirdHistoryRowAndNaturalEnd() {
        Span viewport = span(160, 326);
        Span[] rows = {
            span(170, 204), span(209, 244), span(250, 285), span(291, 327), span(332, 365)
        };
        AxisSnapshot start = new AxisSnapshot(viewport, 0, 45, 0);
        for (int index = 0; index < 3; index++) {
            at(0, PositionPlanner.recentThird(start, index, rows.length,
                    rows[index], rows[index], rows[2].leading));
        }
        at(41, PositionPlanner.recentThird(start, 3, rows.length,
                rows[3], rows[3], rows[2].leading));

        AxisSnapshot focusedFourth = new AxisSnapshot(viewport, 0, 45, 41);
        Span fifthVisible = span(291, 324);
        at(41, PositionPlanner.recentThird(focusedFourth, 4, rows.length,
                fifthVisible, fifthVisible, rows[2].leading));

        AxisSnapshot shorter = axis(160, 320, 0, 45, 41);
        at(45, PositionPlanner.recentThird(shorter, 4, rows.length,
                fifthVisible, fifthVisible, rows[2].leading));
        at(0, PositionPlanner.recentThird(focusedFourth, 2, rows.length,
                span(209, 244), span(209, 244), rows[2].leading));
        at(0, PositionPlanner.recentThird(start, 1, 2,
                rows[1], rows[1], Double.NaN));
    }

    private static void replacesAndCancelsNativeMoves() {
        PositionController controller = new PositionController();
        FixtureAxis axis = new FixtureAxis();
        long first = controller.begin();
        check(controller.position(first, null, new Placement(axis, 50), false));
        equal(1, axis.animations);
        equal(PositionController.DEFAULT_DURATION_MS, axis.lastDuration);
        FixtureMotion obsolete = axis.lastMove;
        axis.offset = 14;

        long second = controller.begin();
        equal(1, axis.animations);
        check(!controller.position(first, null, new Placement(axis, 50), false));
        check(controller.position(second, null, new Placement(axis, 84), false));
        check(!controller.position(second, null, new Placement(axis, 50), false));
        equal(2, axis.animations);
        equal(1, obsolete.cancels);
        at(14, axis.offset);
        obsolete.finish();
        at(14, axis.offset);

        FixtureMotion active = axis.lastMove;
        long nextRoute = controller.begin();
        controller.cancel();
        equal(1, active.cancels);
        check(!controller.position(nextRoute, null, new Placement(axis, 90), false));
        active.finish();
        at(14, axis.offset);
    }

    private static void keepsUnchangedTargetsAndUnaffectedAxes() {
        PositionController controller = new PositionController();
        FixtureAxis horizontal = new FixtureAxis();
        FixtureAxis vertical = new FixtureAxis();
        check(controller.position(controller.begin(), new Placement(horizontal, 30),
                new Placement(vertical, 65), false));
        FixtureMotion originalVertical = vertical.lastMove;
        check(controller.position(controller.begin(), new Placement(horizontal, 30), null, false));
        equal(1, horizontal.animations);
        equal(1, vertical.animations);
        equal(0, originalVertical.cancels);

        vertical.offset = 26;
        check(controller.position(controller.begin(), null, new Placement(vertical, 26), false));
        equal(1, originalVertical.cancels);
        equal(1, vertical.animations);
        horizontal.lastMove.finish();
        at(30, horizontal.offset);
    }

    private static void jumpsToTheFinalOffsetWhenAnimationsAreOff() {
        PositionController controller = new PositionController();
        FixtureAxis axis = new FixtureAxis();
        check(controller.position(controller.begin(), null, new Placement(axis, 35), false));
        FixtureMotion beforeReducedMotion = axis.lastMove;
        check(controller.position(controller.begin(), null, new Placement(axis, 35), true));
        equal(1, beforeReducedMotion.cancels);
        equal(1, axis.directMoves);
        equal(1, axis.animations);
        at(35, axis.offset);

        check(controller.position(controller.begin(), null, new Placement(axis, 35), true));
        equal(1, axis.directMoves);
        at(35, axis.offset);
    }

    private static void handlesSynchronousCompletionAndCancellation() {
        PositionController controller = new PositionController();
        FixtureAxis completedImmediately = new FixtureAxis();
        completedImmediately.onStart = () -> completedImmediately.lastMove.finish();
        check(controller.position(controller.begin(), null,
                new Placement(completedImmediately, 30), false));
        controller.cancel();
        equal(0, completedImmediately.lastMove.cancels);
        at(30, completedImmediately.offset);

        FixtureAxis horizontal = new FixtureAxis();
        FixtureAxis vertical = new FixtureAxis();
        horizontal.onStart = controller::cancel;
        check(!controller.position(controller.begin(), new Placement(horizontal, 15),
                new Placement(vertical, 25), false));
        equal(1, horizontal.lastMove.cancels);
        equal(0, vertical.animations);
    }

    private static AxisSnapshot axis(double start, double end, double minimum, double maximum,
                                     double current) {
        return new AxisSnapshot(span(start, end), minimum, maximum, current);
    }

    private static Span span(double start, double end) {
        return new Span(start, end);
    }

    private static void at(double expected, double actual) {
        if (Math.abs(expected - actual) > 0.0001 || !Double.isFinite(actual)) {
            throw new AssertionError("Expected offset " + expected + ", got " + actual);
        }
    }

    private static void equal(int expected, int actual) {
        if (actual != expected) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError("Unexpected transaction result");
        }
    }

    private static final class FixtureAxis implements PositionController.ScrollAxis {
        double offset;
        int directMoves;
        int animations;
        int lastDuration;
        FixtureMotion lastMove;
        Runnable onStart;

        @Override
        public double currentOffset() {
            return offset;
        }

        @Override
        public void moveTo(double target) {
            directMoves++;
            offset = target;
        }

        @Override
        public PositionController.Motion animateTo(double target, int durationMs, Runnable completed) {
            animations++;
            lastDuration = durationMs;
            lastMove = new FixtureMotion(this, target, completed);
            if (onStart != null) {
                onStart.run();
            }
            return lastMove;
        }
    }

    private static final class FixtureMotion implements PositionController.Motion {
        private final FixtureAxis axis;
        private final double target;
        private final Runnable completed;
        int cancels;

        FixtureMotion(FixtureAxis axis, double target, Runnable completed) {
            this.axis = axis;
            this.target = target;
            this.completed = completed;
        }

        @Override
        public void cancel() {
            cancels++;
        }

        void finish() {
            if (cancels == 0) {
                axis.offset = target;
            }
            completed.run();
        }
    }
}
