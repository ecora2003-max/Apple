package tv.applemusic.navigation.search;

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

/**
 * Historical original-model ownership proof for mounted genre tiles.
 * Native renderer may retain an old tile on an incremental model rebind.
 * Keys must use identity equality, as Android Views do; weak storage avoids
 * retaining obsolete native Views for the lifetime of the search route.
 */
public final class GenreTileEvidence<V> {
    private static final class Identity {
        final long rowId;
        final int column;
        final String mediaId;

        Identity(long rowId, int column, String mediaId) {
            this.rowId = rowId;
            this.column = column;
            this.mediaId = mediaId;
        }

        boolean matches(long id, int col, String media) {
            return rowId == id && column == col && Objects.equals(mediaId, media);
        }
    }

    private final Map<V, Identity> original = new WeakHashMap<>();

    /** Capture original native model evidence without overwriting contradictory history. */
    public void record(V view, long rowId, int column, String mediaId) {
        Objects.requireNonNull(view);
        if (column < 0) throw new IllegalArgumentException("Negative tile column");
        Identity previous = original.get(view);
        if (previous != null && !previous.matches(rowId, column, mediaId)) {
            throw new IllegalArgumentException("Contradictory original tile identity");
        }
        original.put(view, new Identity(rowId, column, mediaId));
    }

    /** Verify a mounted row's actual original tile identity, including filler placeholders. */
    public boolean matches(V view, long rowId, int column, String mediaId) {
        Identity known = original.get(view);
        return known != null && known.matches(rowId, column, mediaId);
    }

    /** A mounted holder can still own its earlier exact model after an equal-model update. */
    public boolean matchesMounted(V view, long rowId, int column, String mediaId,
            V boundView, String boundId) {
        if (view == boundView && Objects.equals(mediaId, boundId)) {
            record(view, rowId, column, mediaId);
        }
        return matches(view, rowId, column, mediaId);
    }

    public void clear() { original.clear(); }
}
