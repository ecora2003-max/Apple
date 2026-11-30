package tv.applemusic.navigation.library;

import tv.applemusic.navigation.FocusController.Request;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.library.LibraryLayout.Section;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.position.PositionPlanner.AxisSnapshot;
import tv.applemusic.navigation.position.PositionPlanner.Span;

/** The native viewport just before the actual category-to-media boundary, scoped to one grid. */
final class LibraryGridPosition {
    interface Grid {
        int first() throws ReflectiveOperationException;
        int firstOffset() throws ReflectiveOperationException;
        void jump(int index, int offset) throws ReflectiveOperationException;
        boolean displays(int index, String key) throws ReflectiveOperationException;
    }

    private Request departure;
    private int first, offset, width, height;

    void discard() { departure = null; }

    void capture(Request request, Grid grid, int width, int height) throws ReflectiveOperationException {
        if (request == departure || request.direction != Direction.DOWN || request.source == null
                || !request.source.group.equals(Section.CATEGORIES.group)
                || !request.target.key.group.equals(Section.RECENT.group)) return;
        int firstIndex = grid.first();
        int firstOffset = grid.firstOffset();
        departure = request;
        this.first = firstIndex;
        this.offset = firstOffset;
        this.width = width;
        this.height = height;
    }

    boolean restore(Request request, Grid grid, int width, int height) throws ReflectiveOperationException {
        if (departure == null || !request.alignToStart || request.direction != Direction.UP
                || width != this.width || height != this.height || request.source == null
                || !Section.RECENT.group.equals(request.source.group)
                || !request.target.key.equals(departure.source)) return false;
        if (grid.first() != first || grid.firstOffset() != offset) grid.jump(first, offset);
        return true;
    }

    void materialize(Request request, Grid grid, int index, int width, int height)
            throws ReflectiveOperationException {
        capture(request, grid, width, height);
        if (restore(request, grid, width, height)) return;
        // The exact native key may already be visible while the companion's onItemBound is pending.
        if (!grid.displays(index, request.target.key.item)) grid.jump(index, 0);
    }

    static double placement(Request request, Section section, AxisSnapshot axis, Span card,
            Span artwork, double focusScale) {
        if (section == Section.CATEGORIES) {
            // Entering the overview and moving between categories retains its original viewport.
            if (request.restoreFrame == null && (request.source == null
                    || !Section.PINS.group.equals(request.source.group)
                    && !Section.RECENT.group.equals(request.source.group))) return axis.currentOffset;
            return PositionPlanner.ensureVisible(axis, card);
        }
        // Library's graph has no horizontal row or group exits. A quick repeat can
        // supersede a vertical request before its destination acknowledges focus.
        if (request.direction == Direction.LEFT || request.direction == Direction.RIGHT || request.retainedNativeFocus) {
            double half = card.length() * focusScale / 2;
            return PositionPlanner.ensureVisible(axis, new Span(card.center() - half, card.center() + half));
        }
        return artwork == null ? PositionPlanner.ensureVisible(axis, card)
                : PositionPlanner.artworkCenter(axis, artwork, card);
    }
}
