package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.Collections;
import java.util.List;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Node;

/** Search is a separate fixed control above the ordered native playlist choices. */
final class PlaylistChoiceLayout {
    private PlaylistChoiceLayout() {}

    static void register(NavigationGraph.Builder graph, Node search, List<Node> choices) {
        Node first = choices.isEmpty() ? null : choices.get(0);
        if (first != null) graph.group(first.key.group, NavigationGraph.Layout.VERTICAL, choices, first.key);
        if (search != null) {
            graph.group(search.key.group, NavigationGraph.Layout.VERTICAL, Collections.singletonList(search), search.key);
            if (first != null) {
                graph.boundary(first.key.group, UP, Edge.to(search.key));
                graph.boundary(search.key.group, DOWN, Edge.enter(first.key.group));
            }
        }
        if (first != null || search != null) graph.entryItem(first != null ? first.key : search.key);
    }
}
