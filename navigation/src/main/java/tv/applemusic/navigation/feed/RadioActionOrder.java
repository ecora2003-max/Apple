package tv.applemusic.navigation.feed;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.WindowRouteCoordinator;

/** Order of actual consecutive action intervals within a mixed Radio feed. */
public final class RadioActionOrder {
    public final NavigationGraph graph;
    public final Key entry;
    public final WindowRouteCoordinator.Exits exits;

    static boolean startsAtTop(int first, boolean staticPrefix) {
        return first == 0 || first == 1 && staticPrefix;
    }

    public RadioActionOrder(String route, String scope, NavigableMap<Integer, List<Key>> columns,
            int nativeCount, boolean staticPrefix) {
        entry = columns.firstEntry().getValue().get(0);
        NavigationGraph.Builder graph = new NavigationGraph.Builder(route, scope);
        Map<Key, Set<Direction>> nativeDirections = new LinkedHashMap<>();
        Set<Key> shortUp = new HashSet<>();
        Set<String> heldUp = new HashSet<>();
        Set<String> heldDown = new HashSet<>();
        for (Map.Entry<Integer, List<Key>> column : columns.entrySet()) {
            int index = column.getKey();
            List<Key> keys = column.getValue();
            Key first = keys.get(0);
            Key last = keys.get(keys.size() - 1);
            List<NavigationGraph.Node> nodes = new ArrayList<>();
            for (Key key : keys) nodes.add(new NavigationGraph.Node(key, "ACTION", true));
            graph.group(first.group, NavigationGraph.Layout.VERTICAL, nodes, first);
            List<Key> before = columns.get(index - 1);
            List<Key> after = columns.get(index + 1);
            if (before != null) {
                graph.boundary(first.group, Direction.UP, NavigationGraph.Edge.to(before.get(before.size() - 1)));
                heldUp.add(first.group);
            } else if (startsAtTop(index, staticPrefix)) {
                shortUp.add(first);
                heldUp.add(first.group);
            } else {
                nativeDirections.computeIfAbsent(first, key -> EnumSet.noneOf(Direction.class)).add(Direction.UP);
            }
            if (after != null) {
                graph.boundary(first.group, Direction.DOWN, NavigationGraph.Edge.to(after.get(0)));
                heldDown.add(first.group);
            } else if (index == nativeCount - 1) {
                heldDown.add(first.group);
            } else {
                nativeDirections.computeIfAbsent(last, key -> EnumSet.noneOf(Direction.class)).add(Direction.DOWN);
            }
        }
        this.graph = graph.entryItem(entry).build();
        exits = new WindowRouteCoordinator.Exits(shortUp, heldUp, Collections.emptySet(),
                heldDown, null, Collections.emptySet(), nativeDirections, startsAtTop(columns.firstKey(), staticPrefix));
    }
}
