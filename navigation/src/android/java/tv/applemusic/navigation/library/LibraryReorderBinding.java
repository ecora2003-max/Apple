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

/** Pinned original reorder callbacks and the exact LazyGrid slots they move. */
final class LibraryReorderBinding {
    enum Kind {
        CATEGORIES("i", "L0", "library-section-item-"),
        PINS("j", "m", "library-pin_item-key-type:");

        final String callback, factory, keyPrefix;

        Kind(String callback, String factory, String keyPrefix) {
            String prefix = "com.apple.android.music.library3.";
            this.callback = prefix + "LibraryComposeContentFragment$" + callback;
            this.factory = prefix + factory;
            this.keyPrefix = keyPrefix;
        }
    }

    enum Result { UNAVAILABLE, NEED_ITEMS, MOVED }

    private final PinnedLibraryApi api;
    private final Object grid, drag, command, sourceState, offsetState, coroutineScope, draggingKey;
    private final Method visible, itemIndex, itemKey, offset, invoke;
    private final Map<Key, Object> nativeKeys = new LinkedHashMap<>();
    private final List<?> rows;
    private final int start;
    private boolean dispatched;

    LibraryReorderBinding(PinnedLibraryApi api, Kind kind, Object grid, Object fragment, Object renderer, Object keyFactory,
            int start, List<?> rows, Map<Key, Slot> model) throws ReflectiveOperationException {
        this.api = api;
        this.grid = grid;
        this.start = start;
        this.rows = new ArrayList<>(rows);
        drag = field(renderer, "b");
        if (!api.type("Dk.d0").isInstance(drag) || !api.type(kind.factory).isInstance(keyFactory)) {
            throw new IllegalStateException("Unexpected native reorder model");
        }
        command = api.value.invoke(field(drag, "c"));
        if (!api.type(kind.callback).isInstance(command)
                || field(command, "e") != fragment) throw new IllegalStateException("Unexpected native move callback");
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
            if (!(key instanceof String) || !((String) key).startsWith(kind.keyPrefix)) {
                throw new IllegalStateException("Unexpected native reorder key");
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

    Result move(Key moving, Key destination, Map<Key, Slot> slots) throws ReflectiveOperationException {
        Slot origin = slots.get(moving);
        Slot target = slots.get(destination);
        Object fromKey = nativeKeys.get(moving);
        Object toKey = nativeKeys.get(destination);
        if (origin == null || target == null || origin.index == target.index || fromKey == null || toKey == null
                || !current()) return Result.UNAVAILABLE;
        Object from = null, to = null;
        for (Object item : (List<?>) visible.invoke(api.gridState.invoke(grid))) {
            int index = (Integer) itemIndex.invoke(item);
            Object key = itemKey.invoke(item);
            if (index == origin.index && Objects.equals(fromKey, key)) from = item;
            if (index == target.index && Objects.equals(toKey, key)) to = item;
        }
        if (from == null || to == null) return Result.NEED_ITEMS;
        dispatched = true;
        invoke.invoke(command, coroutineScope, from, to, null);
        return Result.MOVED;
    }
}
