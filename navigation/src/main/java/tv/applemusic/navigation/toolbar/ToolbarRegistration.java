package tv.applemusic.navigation.toolbar;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import tv.applemusic.navigation.NavigationGraph.Builder;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;

/** Adds toolbar groups to the graph of the native route that owns their bindings. */
public final class ToolbarRegistration {
    private ToolbarRegistration() {}

    /**
     * The content edge returns to the route's validated Main cursor or declared entry. Pass the
     * search field key only for a route with the search overview's fixed header. Use the returned
     * active tab as an exact target for edges entering Top from other groups.
     */
    public static Optional<Key> registerShared(Builder graph, String group, TopToolbar toolbar,
            Edge restoreContent, Key searchOverviewField) {
        Objects.requireNonNull(restoreContent, "restoreContent");
        Key activeTab = toolbar.entryId().map(id -> new Key(group, id)).orElse(null);
        boolean connectSearch = activeTab != null && searchOverviewField != null
                && toolbar.downBehavior(activeTab.item, true).orElse(null) == TopToolbar.DownBehavior.SEARCH_FIELD;
        if (connectSearch && group.equals(searchOverviewField.group)) {
            throw new IllegalArgumentException("Search field must be bound outside the shared toolbar");
        }

        List<Node> nodes = new ArrayList<>();
        for (String id : toolbar.focusOrder()) {
            nodes.add(new Node(new Key(group, id), toolbar.isTab(id) ? "TAB" : "TOP_ACTION", true));
        }
        registerRow(graph, group, nodes, activeTab, restoreContent);
        if (connectSearch) {
            graph.edge(activeTab, DOWN, Edge.to(searchOverviewField));
            graph.edge(searchOverviewField, UP, Edge.to(activeTab));
        }
        return Optional.ofNullable(activeTab);
    }

    /** Registers controls already bound in a standalone toolbar's own graph and scope. */
    public static void registerLocal(Builder graph, String group, List<Node> nativeControls,
            Key defaultControl, Edge localContent) {
        registerRow(graph, group, nativeControls, defaultControl, localContent);
    }

    private static void registerRow(Builder graph, String group, List<Node> nodes, Key defaultControl,
            Edge content) {
        Objects.requireNonNull(content, "content");
        graph.group(group, Layout.HORIZONTAL, nodes, defaultControl)
                .boundary(group, LEFT, Edge.stop())
                .boundary(group, RIGHT, Edge.stop())
                .boundary(group, DOWN, content);
    }
}
