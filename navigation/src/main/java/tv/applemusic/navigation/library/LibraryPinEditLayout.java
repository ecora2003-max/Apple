package tv.applemusic.navigation.library;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.RegisteredComponentAdapter.Slot;
import tv.applemusic.navigation.WindowRouteCoordinator;

/** The remove actions follow the native pin interval and declared grid columns. */
final class LibraryPinEditLayout {
    static final String ROUTE = "library-pin-editor";
    static final String SCOPE = ROUTE + ":content";
    static final String GROUP = ROUTE + ":remove";
    static final String GRID = ROUTE + ":lazy";

    final Map<Key, Slot> slots;
    final NavigationGraph graph;
    final Key first;
    private final List<Key> top;
    private final List<String> identities;
    private final int start, columns;
    private final boolean rtl;

    LibraryPinEditLayout(List<String> identities, int start, int columns, boolean rtl) {
        if (start < 0 || columns < 1) throw new IllegalArgumentException("Invalid native pin layout");
        this.identities = new ArrayList<>(identities);
        this.start = start;
        this.columns = columns;
        this.rtl = rtl;
        Map<Key, Slot> ordered = new LinkedHashMap<>();
        List<Node> nodes = new ArrayList<>();
        top = new ArrayList<>();
        for (int index = 0; index < identities.size(); index++) {
            Key key = new Key(GROUP, identities.get(index));
            if (ordered.put(key, new Slot(GRID, start + index)) != null) {
                throw new IllegalArgumentException("Duplicate native pin");
            }
            int column = index % columns;
            int row = index / columns;
            nodes.add(new Node(key, "remove", true, row, rtl ? columns - 1 - column : column));
            if (row == 0) top.add(key);
        }
        slots = Collections.unmodifiableMap(ordered);
        first = nodes.isEmpty() ? null : nodes.get(0).key;
        NavigationGraph.Builder builder = new NavigationGraph.Builder(ROUTE, SCOPE);
        if (first != null) builder.group(GROUP, NavigationGraph.Layout.GRID, nodes, first).entryItem(first);
        graph = builder.build();
    }

    WindowRouteCoordinator.Exits exits(boolean reorder) {
        return new WindowRouteCoordinator.Exits(top, Collections.singletonList(GROUP), Collections.emptyList(),
                Collections.emptyList(), null, reorder ? slots.keySet() : Collections.emptyList());
    }

    Key destination(Key from, Direction direction) {
        if (!slots.containsKey(from)) return null;
        NavigationGraph.Destination next = graph.move(from, direction, false, ignored -> null);
        return next == null ? null : next.node.key;
    }

    boolean sameLayout(LibraryPinEditLayout other) {
        return other != null && start == other.start && columns == other.columns && rtl == other.rtl
                && identities.equals(other.identities);
    }
}
