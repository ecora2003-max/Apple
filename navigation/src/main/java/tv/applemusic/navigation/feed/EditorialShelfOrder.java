package tv.applemusic.navigation.feed;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;

/** Builds edges only between adjacent native slots whose controls have been proven. */
public final class EditorialShelfOrder {
    private EditorialShelfOrder() {}

    public static NavigationGraph graph(String route, String scope, NavigableMap<Integer, List<Key>> shelves) {
        NavigationGraph.Builder graph = new NavigationGraph.Builder(route, scope);
        for (Map.Entry<Integer, List<Key>> item : shelves.entrySet()) {
            int index = item.getKey();
            List<Key> cards = item.getValue();
            Key first = cards.get(0);
            List<Node> nodes = new ArrayList<>();
            for (Key card : cards) nodes.add(new Node(card, "MEDIA", true));
            graph.group(first.group, NavigationGraph.Layout.HORIZONTAL, nodes, first);
            addEdge(graph, first.group, Direction.UP, shelves.get(index - 1));
            addEdge(graph, first.group, Direction.DOWN, shelves.get(index + 1));
        }
        return graph.entryItem(shelves.firstEntry().getValue().get(0)).build();
    }

    private static void addEdge(NavigationGraph.Builder graph, String from, Direction direction, List<Key> adjacent) {
        if (adjacent != null) graph.boundary(from, direction, Edge.enter(adjacent.get(0).group));
    }
}
