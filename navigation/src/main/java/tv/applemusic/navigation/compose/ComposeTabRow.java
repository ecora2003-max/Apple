package tv.applemusic.navigation.compose;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.input.InputRouter;

/** Existing shared top-row pilot, using only the native rendered model order. */
public final class ComposeTabRow {
    public static final String ROUTE = "shared-top-native-pilot";
    public static final String SCOPE = "shared-tab-row";
    public static final String GROUP = "native-top";
    public static final String MENU = "menu";
    private final List<String> available = new ArrayList<>();
    private final NavigationGraph graph;

    public ComposeTabRow(List<String> nativeOrder, Set<String> enabled, String realFocused) {
        Objects.requireNonNull(nativeOrder);
        Objects.requireNonNull(enabled);
        if (nativeOrder.isEmpty() || !MENU.equals(nativeOrder.get(0))
                || new HashSet<>(nativeOrder).size() != nativeOrder.size()
                || !new HashSet<>(nativeOrder).containsAll(enabled) || !enabled.contains(realFocused)) {
            throw new IllegalArgumentException("Invalid native top-row snapshot");
        }
        List<NavigationGraph.Node> nodes = new ArrayList<>();
        for (String id : nativeOrder) {
            boolean usable = enabled.contains(id);
            nodes.add(new NavigationGraph.Node(key(id), MENU.equals(id) ? "TOP_ACTION" : "TAB", usable));
            if (usable) available.add(id);
        }
        graph = new NavigationGraph.Builder(ROUTE, SCOPE)
                .group(GROUP, NavigationGraph.Layout.HORIZONTAL, nodes, key(realFocused))
                .entryItem(key(realFocused))
                .build();
    }

    public NavigationGraph graph() { return graph; }

    public static NavigationGraph.Key key(String id) { return new NavigationGraph.Key(GROUP, id); }

    /** Only known inner horizontal moves and OK are owned; outside edges remain native in Phase 2. */
    public boolean owns(InputRouter.Key input, NavigationGraph.Key current) {
        if (current == null || !GROUP.equals(current.group)) return false;
        int index = available.indexOf(current.item);
        if (index < 0) return false;
        if (input == InputRouter.Key.OK) return true;
        if (input == InputRouter.Key.LEFT) return index > 0;
        if (input == InputRouter.Key.RIGHT) return index + 1 < available.size();
        return false;
    }
}
