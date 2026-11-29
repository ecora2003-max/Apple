package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.library.PinnedLibraryApi.field;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.RegisteredComponentAdapter.Slot;

/** Stock category reordering callback and the exact LazyGrid slots it moves. */
final class LibraryCategoryReorder {
    enum Result { UNAVAILABLE, NEED_ITEMS, MOVED }

    private final PinnedLibraryApi api;
    private final Object grid, drag, command, sourceState, offsetState, coroutineScope, draggingKey;
    private final Method visible, itemIndex, itemKey, offset, invoke;
    private final Map<Key, Object> nativeKeys = new LinkedHashMap<>();
    private final List<?> rows;
    private final int start;
    private boolean dispatched;

    LibraryCategoryReorder(PinnedLibraryApi api, Object grid, Object fragment, Object renderer, Object keyFactory,
            int start, List<?> rows, Map<Key, Slot> model) throws ReflectiveOperationException {
        this.api = api;
        this.grid = grid;
        this.start = start;
        this.rows = new ArrayList<>(rows);
        drag = field(renderer, "b");
        if (!api.type("Dk.d0").isInstance(drag) || !api.type("com.apple.android.music.library3.L0").isInstance(keyFactory)) {
            throw new IllegalStateException("Unexpected native category reorder model");
        }
        command = api.value.invoke(field(drag, "c"));
        if (!api.type("com.apple.android.music.library3.LibraryComposeContentFragment$i").isInstance(command)
                || field(command, "e") != fragment) throw new IllegalStateException("Unexpected category move callback");
        sourceState = field(command, "c");
        offsetState = field(command, "d");
        coroutineScope = field(drag, "b");
        draggingKey = field(drag, "k");
        visible = api.type("V.C").getMethod("h");
        Class<?> item = api.type("V.m");
        itemIndex = item.getMethod("getIndex");
        itemKey = item.getMethod("getKey");
        offset = api.type("z0.n0").getMethod("n");
        invoke = api.type("pi.r").getMethod("invoke", Object.class, Object.class, Object.class, Object.class);
        for (Map.Entry<Key, Slot> row : model.entrySet()) {
            Object key = api.keyAction.invoke(keyFactory, row.getValue().index - start);
            if (!(key instanceof String) || !((String) key).startsWith("library-section-item-")) {
                throw new IllegalStateException("Unexpected native category key");
            }
            nativeKeys.put(row.getKey(), key);
        }
    }

    boolean matches(Object renderer, int first, List<?> categories) throws ReflectiveOperationException {
        return first == start && rows.equals(categories) && field(renderer, "b") == drag
                && api.value.invoke(field(drag, "c")) == command;
    }

    boolean current() throws ReflectiveOperationException {
        return !dispatched && api.value.invoke(draggingKey) == null && api.value.invoke(field(drag, "c")) == command
                && (Integer) offset.invoke(offsetState) == start && rows.equals(api.value.invoke(sourceState));
    }

    Result move(Key moving, int direction, Map<Key, Slot> slots) throws ReflectiveOperationException {
        Slot origin = slots.get(moving);
        if (origin == null || !current()) return Result.UNAVAILABLE;
        int destinationIndex = origin.index + direction;
        Key destination = null;
        for (Map.Entry<Key, Slot> candidate : slots.entrySet()) {
            if (candidate.getValue().index == destinationIndex) destination = candidate.getKey();
        }
        if (destination == null) return Result.UNAVAILABLE;
        Object from = null, to = null;
        for (Object item : (List<?>) visible.invoke(api.gridState.invoke(grid))) {
            int index = (Integer) itemIndex.invoke(item);
            Object key = itemKey.invoke(item);
            if (index == origin.index && Objects.equals(nativeKeys.get(moving), key)) from = item;
            if (index == destinationIndex && Objects.equals(nativeKeys.get(destination), key)) to = item;
        }
        if (from == null || to == null) return Result.NEED_ITEMS;
        dispatched = true;
        invoke.invoke(command, coroutineScope, from, to, null);
        return Result.MOVED;
    }
}
