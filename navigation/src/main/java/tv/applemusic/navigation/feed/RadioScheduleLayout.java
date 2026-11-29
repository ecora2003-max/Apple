package tv.applemusic.navigation.feed;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;

/** Original row-major station schedule with two native items above the listing. */
public final class RadioScheduleLayout {
    private RadioScheduleLayout() {}

    public static int lazyIndex(int modelIndex, int columns) { return 2 + modelIndex / columns; }

    public static NavigationGraph graph(String route, String scope, String group, List<Key> ids,
            Set<Key> available, int columns) {
        List<Node> nodes = new ArrayList<>();
        Key first = null;
        for (int index = 0; index < ids.size(); index++) {
            Key key = ids.get(index);
            boolean enabled = available.contains(key);
            if (first == null && enabled) first = key;
            nodes.add(new Node(key, "MEDIA", enabled, index / columns, index % columns));
        }
        NavigationGraph.Layout layout = columns == 1 ? NavigationGraph.Layout.VERTICAL : NavigationGraph.Layout.GRID;
        return new NavigationGraph.Builder(route, scope).group(group, layout, nodes, first).entryItem(first).build();
    }
}
