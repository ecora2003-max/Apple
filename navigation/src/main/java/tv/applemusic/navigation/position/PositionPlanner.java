package tv.applemusic.navigation.position;

/**
 * Calculates offsets for a target already chosen by the navigation graph.
 * Measurements share the stationary viewport coordinate system. For horizontal
 * RTL containers the adapter supplies coordinates and offsets in reading order.
 */
public final class PositionPlanner {
    private PositionPlanner() {}

    public static final class Span {
        public final double leading;
        public final double trailing;

        public Span(double leading, double trailing) {
            requireFinite(leading, "leading edge");
            requireFinite(trailing, "trailing edge");
            if (leading > trailing) {
                throw new IllegalArgumentException("Reversed span");
            }
            this.leading = leading;
            this.trailing = trailing;
        }

        public double length() {
            return trailing - leading;
        }

        public double center() {
            return leading + length() / 2;
        }

        /** Whether a component drawn with a center pivot fits at its final focus scale. */
        private boolean containsAtScale(Span component, double scale) {
            requireFinite(scale, "scale");
            if (scale <= 0) throw new IllegalArgumentException("Non-positive scale");
            double half = component.length() * scale / 2;
            return component.center() - half >= leading && component.center() + half <= trailing;
        }
    }

    public static final class AxisSnapshot {
        public final Span viewport;
        public final double minimumOffset;
        public final double maximumOffset;
        public final double currentOffset;

        public AxisSnapshot(Span viewport, double minimumOffset, double maximumOffset,
                            double currentOffset) {
            if (viewport == null) {
                throw new NullPointerException("viewport");
            }
            requireFinite(minimumOffset, "minimum offset");
            requireFinite(maximumOffset, "maximum offset");
            requireFinite(currentOffset, "current offset");
            if (minimumOffset > maximumOffset) {
                throw new IllegalArgumentException("Reversed scroll range");
            }
            this.viewport = viewport;
            this.minimumOffset = minimumOffset;
            this.maximumOffset = maximumOffset;
            this.currentOffset = currentOffset;
        }

        private double restrict(double offset) {
            return clamp(offset, minimumOffset, maximumOffset);
        }
    }

    /** Intersects the native safe area with measured fixed UI edges. */
    public static Span contentViewport(Span safeArea, double headerEnd, double footerStart) {
        requireFinite(headerEnd, "header edge");
        requireFinite(footerStart, "footer edge");
        double leading = clamp(headerEnd, safeArea.leading, safeArea.trailing);
        double trailing = clamp(footerStart, leading, safeArea.trailing);
        return new Span(leading, trailing);
    }

    /** This span also serves as the hard vertical clip for the genre grid. */
    public static Span genreClip(Span available, double searchFieldEnd, double gridGap) {
        requireGap(gridGap);
        return contentViewport(available, searchFieldEnd + gridGap, available.trailing);
    }

    /** The item may be taller than its artwork. Only artwork sets the preferred anchor. */
    public static double artworkCenter(AxisSnapshot axis, Span artwork, Span focusedBounds) {
        return aligned(axis, artwork.center(), axis.viewport.center(), focusedBounds);
    }

    /** Keep the vertical offset when moving between visible columns of one media row. */
    public static double gridArtworkCenter(AxisSnapshot axis, Span artwork, Span card,
            boolean horizontalWithinRow, double focusScale) {
        if (horizontalWithinRow && axis.viewport.containsAtScale(card, focusScale)) return axis.currentOffset;
        return artworkCenter(axis, artwork, card);
    }

    /** Down within a bounded track list may advance only until its measured end reaches the player gap. */
    public static double trackGroupDown(AxisSnapshot axis, double requestedOffset, Span groupEnd, double gap) {
        requireFinite(requestedOffset, "requested offset");
        requireGap(gap);
        double current = axis.restrict(axis.currentOffset);
        if (axis.viewport.length() == 0) return current;
        double limit = groupEnd == null ? axis.maximumOffset
                : current + Math.max(0, groupEnd.trailing - bottomAnchor(axis, gap));
        return axis.restrict(Math.max(current, Math.min(limit, requestedOffset)));
    }

    public static double rowBottom(AxisSnapshot axis, Span row, Span focusedBounds, double gap) {
        return aligned(axis, row.trailing, bottomAnchor(axis, gap), focusedBounds);
    }

    /**
     * The group includes the header and associated shelf. The focused component
     * alone is kept visible when that whole group cannot fit.
     */
    public static double visualGroupBottom(AxisSnapshot axis, Span group, Span focusedBounds,
                                           double gap) {
        double anchor = bottomAnchor(axis, gap);
        if (group.length() > anchor - axis.viewport.leading) {
            return ensureVisible(axis, focusedBounds);
        }
        return aligned(axis, group.trailing, anchor, focusedBounds);
    }

    /** The shelf body owns entry alignment. Internal moves only uncover the focused item. */
    public static double shelfBodyBottom(AxisSnapshot axis, Span body, Span focusedBounds, double gap,
            boolean sameShelf) {
        return sameShelf || body == null ? ensureVisible(axis, focusedBounds)
                : visualGroupBottom(axis, body, focusedBounds, gap);
    }

    /** Native adapter end in reading order, including the last holder's decoration and margin. */
    public static int shelfMaximum(int currentOffset, int lastDecoratedEnd, int contentEnd) {
        long remaining = Math.max(0L, (long) lastDecoratedEnd - contentEnd);
        return (int) Math.min(Integer.MAX_VALUE, currentOffset + remaining);
    }

    public static double shelfLeading(AxisSnapshot axis, Span card, Span focusedBounds,
                                       double firstSlotLeading) {
        return aligned(axis, card.leading, firstSlotLeading, focusedBounds);
    }

    /**
     * The third-row coordinate is measured at the natural start, before any
     * history scroll. The first three rows keep that starting position when
     * they fit. The last row moves only as far as visibility requires.
     */
    public static double recentThird(AxisSnapshot axis, int index, int count, Span row,
                                      Span focusedBounds, double initialThirdRowLeading) {
        if (index < 0 || index >= count) {
            throw new IllegalArgumentException("History row must exist");
        }
        if (index < 3) {
            return visibleAt(axis, focusedBounds, axis.minimumOffset);
        }
        if (index == count - 1) {
            return ensureVisible(axis, focusedBounds);
        }
        return aligned(axis, row.leading, initialThirdRowLeading, focusedBounds);
    }

    public static double absoluteStart(AxisSnapshot axis) {
        return axis.minimumOffset;
    }

    public static double ensureVisible(AxisSnapshot axis, Span focusedBounds) {
        return visibleAt(axis, focusedBounds, axis.currentOffset);
    }

    public static double readingCenter(AxisSnapshot axis, Span row, Span focusedBounds) {
        return aligned(axis, row.center(), axis.viewport.center(), focusedBounds);
    }

    private static double bottomAnchor(AxisSnapshot axis, double gap) {
        requireGap(gap);
        return Math.max(axis.viewport.leading, axis.viewport.trailing - gap);
    }

    /** Align a measured anchor while keeping the complete focus surface inside the native limits. */
    public static double aligned(AxisSnapshot axis, double currentAnchor, double targetAnchor,
                                 Span focusedBounds) {
        requireFinite(currentAnchor, "current anchor");
        requireFinite(targetAnchor, "target anchor");
        double preferredOffset = axis.currentOffset + (currentAnchor - targetAnchor);
        return visibleAt(axis, focusedBounds, preferredOffset);
    }

    private static double visibleAt(AxisSnapshot axis, Span bounds, double preferredOffset) {
        if (axis.viewport.length() == 0) {
            return axis.restrict(axis.currentOffset);
        }
        double alignTrailing = axis.currentOffset + (bounds.trailing - axis.viewport.trailing);
        double alignLeading = axis.currentOffset + (bounds.leading - axis.viewport.leading);
        // An oversized focus target can cover the viewport without fitting inside it.
        double lowestVisible = Math.min(alignTrailing, alignLeading);
        double highestVisible = Math.max(alignTrailing, alignLeading);
        return axis.restrict(clamp(preferredOffset, lowestVisible, highestVisible));
    }

    private static void requireGap(double gap) {
        requireFinite(gap, "gap");
        if (gap < 0) {
            throw new IllegalArgumentException("Negative gap");
        }
    }

    private static void requireFinite(double value, String name) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("Non-finite " + name);
        }
    }

    private static double clamp(double value, double lower, double upper) {
        return Math.max(lower, Math.min(value, upper));
    }
}
