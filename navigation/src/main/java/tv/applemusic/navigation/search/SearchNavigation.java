package tv.applemusic.navigation.search;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import tv.applemusic.navigation.NavigationGraph.Builder;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;

/** Registers the two search layouts separately from their native activation and IME handlers. */
public final class SearchNavigation {
    private SearchNavigation() {}

    /**
     * The fixed overview field is its own group. Supply true grid coordinates on genre nodes
     * in model order. The shared toolbar may supply the explicit Search-tab counterpart edge.
     */
    public static void registerOverview(Builder graph, Node field, List<Node> genres,
            Edge top, Edge heldPlayer) {
        Objects.requireNonNull(field, "field");
        String header = field.key.group;
        graph.group(header, Layout.EXPLICIT, Collections.singletonList(field), field.key);
        if (field.available) {
            graph.entryItem(field.key);
            if (top != null) {
                graph.boundary(header, UP, top);
            }
        }

        if (genres.isEmpty()) {
            return;
        }
        String grid = genres.get(0).key.group;
        graph.group(grid, Layout.GRID, genres, null);
        if (field.available) {
            graph.boundary(header, DOWN, Edge.enter(grid));
            graph.boundary(grid, UP, Edge.to(field.key));
            graph.held(grid, UP, Edge.to(field.key));
        } else {
            graph.entryGroup(grid);
            if (top != null) {
                graph.boundary(grid, UP, top);
            }
        }
        if (heldPlayer != null) {
            graph.held(grid, DOWN, heldPlayer);
        }
    }

    /**
     * The live text field and optional embedded Back share one header group. Clear
     * and recent title rows have their own groups. Title actions are keyed by the
     * associated native row and are registered separately from the title order.
     */
    public static void registerRecent(Builder graph, Node field, Node embeddedBack, Node clear,
            List<Node> titles, Map<Key, Node> titleActions, Edge top) {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(titleActions, "titleActions");
        List<Node> headerNodes = new ArrayList<>();
        if (embeddedBack != null) {
            headerNodes.add(embeddedBack);
        }
        headerNodes.add(field);
        String header = field.key.group;
        graph.group(header, Layout.HORIZONTAL, headerNodes, field.key);

        Node headerEntry = field.available ? field : embeddedBack;
        if (available(headerEntry)) {
            graph.entryItem(headerEntry.key);
            if (top != null) {
                graph.edge(headerEntry.key, UP, top);
            }
        }

        List<Node> availableTitles = new ArrayList<>();
        if (!titles.isEmpty()) {
            graph.group(titles.get(0).key.group, Layout.VERTICAL, titles, null);
            for (Node title : titles) {
                if (title.available) {
                    availableTitles.add(title);
                }
            }
        }

        Edge toHeader = available(headerEntry) ? Edge.to(headerEntry.key) : top;
        Edge beforeTitles = toHeader;
        Edge toTitles = availableTitles.isEmpty() ? null : Edge.to(availableTitles.get(0).key);
        if (available(clear)) {
            String clearGroup = clear.key.group;
            graph.group(clearGroup, Layout.EXPLICIT, Collections.singletonList(clear), clear.key);
            if (toHeader != null) {
                graph.boundary(clearGroup, UP, toHeader);
            }
            if (toTitles != null) {
                graph.boundary(clearGroup, DOWN, toTitles);
            }
            beforeTitles = Edge.to(clear.key);
        }

        Edge afterHeader = available(clear) ? Edge.to(clear.key) : toTitles;
        if (afterHeader != null) {
            graph.boundary(header, DOWN, afterHeader);
        }
        if (!availableTitles.isEmpty()) {
            if (beforeTitles != null) {
                graph.boundary(availableTitles.get(0).key.group, UP, beforeTitles);
            }
            registerTitleActions(graph, availableTitles, titleActions, beforeTitles);
        }
    }

    private static void registerTitleActions(Builder graph, List<Node> titles, Map<Key, Node> actions,
            Edge beforeTitles) {
        Map<String, List<Node>> groups = new LinkedHashMap<>();
        for (int index = 0; index < titles.size(); index++) {
            Node title = titles.get(index);
            Node action = actions.get(title.key);
            if (!available(action)) {
                continue;
            }
            groups.computeIfAbsent(action.key.group, group -> new ArrayList<>()).add(action);
            graph.edge(title.key, RIGHT, Edge.to(action.key));
            graph.edge(action.key, LEFT, Edge.to(title.key));
            Edge above = index == 0 ? beforeTitles : Edge.to(titles.get(index - 1).key);
            if (above != null) {
                graph.edge(action.key, UP, above);
            }
            if (index + 1 < titles.size()) {
                graph.edge(action.key, DOWN, Edge.to(titles.get(index + 1).key));
            }
        }
        groups.forEach((name, nodes) -> graph.group(name, Layout.EXPLICIT, nodes, null));
    }

    private static boolean available(Node node) {
        return node != null && node.available;
    }
}
