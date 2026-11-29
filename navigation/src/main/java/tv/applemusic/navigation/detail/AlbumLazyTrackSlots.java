package tv.applemusic.navigation.detail;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import tv.applemusic.navigation.NavigationGraph.Key;

/** Maps the original loaded track identities to their declared native Paging indices. */
public final class AlbumLazyTrackSlots {
    public static final class LoadedTrack {
        public final int pagingIndex;
        public final String nativeKey;
        public final Object model;

        public LoadedTrack(int pagingIndex, String nativeKey, Object model) {
            if (pagingIndex < 0 || nativeKey == null || nativeKey.isEmpty()) {
                throw new IllegalArgumentException("Track must have a native index and key");
            }
            this.pagingIndex = pagingIndex;
            this.nativeKey = nativeKey;
            this.model = Objects.requireNonNull(model);
        }
    }

    private final Map<Key, Integer> indices;
    private final Map<Object, Key> byModel;
    private final String group;

    public AlbumLazyTrackSlots(String group, int precedingItems, List<LoadedTrack> tracks) {
        this.group = group;
        Map<Key, Integer> ordered = new LinkedHashMap<>();
        Map<Object, Key> models = new IdentityHashMap<>();
        if (precedingItems < 0) throw new IllegalArgumentException("Invalid track interval");
        int previous = -1;
        for (LoadedTrack track : tracks) {
            Key key = new Key(group, track.nativeKey);
            if (track.pagingIndex <= previous || models.put(track.model, key) != null
                    || ordered.put(key, Math.addExact(precedingItems, track.pagingIndex)) != null) {
                throw new IllegalArgumentException("Ambiguous original album track declaration");
            }
            previous = track.pagingIndex;
        }
        indices = Collections.unmodifiableMap(ordered);
        byModel = Collections.unmodifiableMap(models);
    }

    public Map<Key, Integer> indices() { return indices; }
    public Key keyFor(Object model) { return byModel.get(model); }

    public Key optionsFor(Key row) {
        // A vanished option cannot restore to an option from a different track.
        return indices.containsKey(row) ? new Key(group + "/options/" + row.item, row.item) : null;
    }

    public Key rowFor(Key target) {
        Key row = new Key(group, target.item);
        return indices.containsKey(row) && (row.equals(target) || target.equals(optionsFor(row))) ? row : null;
    }
}
