package tv.applemusic.navigation.library;

import java.util.Map;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory.Frame;
import tv.applemusic.navigation.RegisteredComponentAdapter.Slot;
import tv.applemusic.navigation.feed.FeedReturnPoint;

/** A confirmed Library opener and its LazyGrid viewport in the same fragment and window. */
final class LibraryMediaOrigin {
    final FeedReturnPoint point;
    private Frame candidate;
    private Key firstItem;
    private int firstIndex, firstOffset, sourceIndex, columns, width, height;

    LibraryMediaOrigin(Object fragment, Object window) {
        point = new FeedReturnPoint(fragment, window);
    }

    void capture(Object fragment, Object window, Key key, Frame frame, LibraryLayout model,
            int first, int offset, int columns, int width, int height) {
        Slot source = model.slots.get(key);
        if (!point.owns(fragment, window) || frame == null || frame.focus == null
                || !key.equals(frame.focus.key) || !frame.matches(model.graph) || source == null) return;
        point.capture(fragment, window, key, frame);
        candidate = frame;
        sourceIndex = source.index;
        firstIndex = first;
        firstOffset = offset;
        this.columns = columns;
        this.width = width;
        this.height = height;
        firstItem = null;
        for (Map.Entry<Key, Slot> entry : model.slots.entrySet()) {
            if (entry.getValue().index == first) {
                firstItem = entry.getKey();
                break;
            }
        }
    }

    /** Only replay pixels when the anchor and opener still span the same native items. */
    int viewportIndex(Frame frame, Key target, LibraryLayout model, int columns, int width, int height) {
        if (frame == null || frame != candidate || !target.equals(frame.focus.key)
                || this.columns != columns || this.width != width || this.height != height) return -1;
        Slot source = model.slots.get(target);
        Slot first = model.slots.get(firstItem);
        if (source == null || sourceIndex < firstIndex || firstIndex < 0 || firstOffset < 0) return -1;
        if (first == null) return firstItem == null && source.index == sourceIndex ? firstIndex : -1;
        return source.index - first.index == sourceIndex - firstIndex ? first.index : -1;
    }

    int viewportOffset() { return firstOffset; }
}
