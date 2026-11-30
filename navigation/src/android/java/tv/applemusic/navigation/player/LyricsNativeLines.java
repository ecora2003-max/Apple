package tv.applemusic.navigation.player;

import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Original timed-lyrics position, line IDs and active native RecyclerView holder state. */
final class LyricsNativeLines {
    private static final int LINE_HOLDER_TAG = 0x7f0a0735;
    private static final String LINE_ADAPTER = "com.apple.android.music.player.S0";
    private static final String WORD_ADAPTER = "com.apple.android.music.player.x";

    private final ViewGroup recycler;
    private final Object fragment;
    private final Method getAdapter, currentLineCount, typeAt, idAt, songPointer, holderForView, holderPosition;
    private final Method verticalOffset, verticalRange, verticalExtent;
    private final Field holderId, playingItem, forceFollow, playingLineIndex, timedAdapter;

    private Object adapter;
    private Object item;
    private Object lyrics;
    private int count;
    private long generation;
    private Map<Integer, Long> lineIds = new LinkedHashMap<>();

    LyricsNativeLines(ViewGroup recycler, Object fragment) throws ReflectiveOperationException {
        this.recycler = recycler;
        this.fragment = fragment;
        ClassLoader loader = recycler.getClass().getClassLoader();
        Class<?> nativeRecycler = Class.forName("androidx.recyclerview.widget.RecyclerView", false, loader);
        Class<?> nativeAdapter = Class.forName("androidx.recyclerview.widget.RecyclerView$f", false, loader);
        Class<?> holder = Class.forName("androidx.recyclerview.widget.RecyclerView$D", false, loader);
        Class<?> timed = Class.forName("com.apple.android.music.player.g1", false, loader);
        if (!nativeRecycler.isInstance(recycler)) throw new IllegalArgumentException("Wrong native lyrics list");
        getAdapter = nativeRecycler.getMethod("getAdapter");
        currentLineCount = nativeAdapter.getMethod("d");
        typeAt = nativeAdapter.getMethod("f", int.class);
        idAt = nativeAdapter.getMethod("e", int.class);
        songPointer = timed.getMethod("z");
        holderForView = nativeRecycler.getMethod("N", View.class);
        holderPosition = holder.getMethod("b");
        holderId = holder.getField("e");
        playingItem = fragment.getClass().getField("c");
        forceFollow = fragment.getClass().getField("T0");
        playingLineIndex = fragment.getClass().getField("G0");
        timedAdapter = fragment.getClass().getField("n0");
        verticalOffset = nativeRecycler.getMethod("computeVerticalScrollOffset");
        verticalRange = nativeRecycler.getMethod("computeVerticalScrollRange");
        verticalExtent = nativeRecycler.getMethod("computeVerticalScrollExtent");
    }

    /** Rebuild only for an actual native playback/lyrics model operation. */
    boolean refresh() throws ReflectiveOperationException {
        Object nextAdapter = getAdapter.invoke(recycler);
        String name = nextAdapter == null ? "" : nextAdapter.getClass().getName();
        int lineType = LINE_ADAPTER.equals(name) ? 0 : WORD_ADAPTER.equals(name) ? 3 : -1;
        Object nextItem = playingItem.get(fragment);
        Object nextLyrics = lineType == -1 ? null : songPointer.invoke(nextAdapter);
        int size = nextLyrics == null || nextItem == null ? 0 : (int) currentLineCount.invoke(nextAdapter);
        if (adapter == nextAdapter && item == nextItem && lyrics == nextLyrics && count == size) return false;

        Map<Integer, Long> lines = new LinkedHashMap<>();
        Set<Long> seen = new HashSet<>();
        Set<Long> duplicate = new HashSet<>();
        for (int index = 0; index < size; index++) {
            if ((int) typeAt.invoke(nextAdapter, index) != lineType) continue;
            long id = (long) idAt.invoke(nextAdapter, index);
            if (!seen.add(id)) duplicate.add(id);
            lines.put(index, id);
        }
        if (!duplicate.isEmpty()) lines.values().removeIf(duplicate::contains);
        if (item != nextItem) generation++;
        adapter = nextAdapter;
        item = nextItem;
        lyrics = nextLyrics;
        count = size;
        lineIds = lines;
        return true;
    }

    Map<Integer, Long> lineIds() { return lineIds; }

    long generation() { return generation; }

    boolean isCurrent() throws ReflectiveOperationException {
        return adapter != null && adapter == getAdapter.invoke(recycler) && item == playingItem.get(fragment)
                && lyrics != null && lyrics == songPointer.invoke(adapter);
    }

    /** K.b stores the timed adapter index before native positioning, including while its scroll is gated. */
    Long currentLineId() throws ReflectiveOperationException {
        if (!isCurrent() || adapter != timedAdapter.get(fragment)) return null;
        int index = playingLineIndex.getInt(fragment);
        Long id = lineIds.get(index);
        return id != null && isLiveLine(index, id) ? id : null;
    }

    private boolean isLiveLine(int index, long expectedId) throws ReflectiveOperationException {
        if (index < 0 || index >= (int) currentLineCount.invoke(adapter)) return false;
        int lineType = LINE_ADAPTER.equals(adapter.getClass().getName()) ? 0 : 3;
        return (int) typeAt.invoke(adapter, index) == lineType && (long) idAt.invoke(adapter, index) == expectedId;
    }

    int boundIndex(View line) throws ReflectiveOperationException {
        if (line.getParent() != recycler || !line.isAttachedToWindow()) return -1;
        Object holder = holderForView.invoke(recycler, line);
        if (holder == null || line.getTag(LINE_HOLDER_TAG) != holder) return -1;
        int index = (int) holderPosition.invoke(holder);
        Long expectedId = lineIds.get(index);
        return expectedId != null && holderId.getLong(holder) == expectedId && isLiveLine(index, expectedId) ? index : -1;
    }

    void resumeFollowing() {
        try {
            // Original pane asks for realignment through this same force-follow flag.
            forceFollow.setBoolean(fragment, true);
        } catch (IllegalAccessException ignored) {
            // The native view continues normal playback even if the flag is unavailable.
        }
    }

    int offset() { return metric(verticalOffset); }

    int maximum() { return Math.max(0, metric(verticalRange) - metric(verticalExtent)); }

    private int metric(Method method) {
        try {
            return (int) method.invoke(recycler);
        } catch (ReflectiveOperationException ignored) {
            return 0;
        }
    }
}
