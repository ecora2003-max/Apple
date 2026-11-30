package tv.applemusic.navigation.detail;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.content.ContentSections;
import tv.applemusic.navigation.content.MainContentNavigation;

/** Graph for the responsive Artist header and the native one-item-per-song Top Songs branch. */
public final class ArtistNavigation {
    private ArtistNavigation() {}

    public static Node pagerCard(Key key, int originalIndex, int rowsPerPage) {
        if (originalIndex < 0 || rowsPerPage < 1) throw new IllegalArgumentException("Invalid native pager slot");
        return new Node(key, "MEDIA", true, originalIndex % rowsPerPage, originalIndex / rowsPerPage);
    }

    public static Node gridCard(Key key, int originalIndex, int columns) {
        if (originalIndex < 0 || columns < 1) throw new IllegalArgumentException("Invalid native grid slot");
        return new Node(key, "MEDIA", true, originalIndex / columns, originalIndex % columns);
    }

    public static final class Layout {
        public final NavigationGraph graph;
        public final Key entry;
        public final WindowRouteCoordinator.Exits exits;
        Layout(NavigationGraph graph, Key entry, WindowRouteCoordinator.Exits exits) {
            this.graph = graph;
            this.entry = entry;
            this.exits = exits;
        }
    }

    public static Layout register(String route, String scope, List<Node> actions, Node title,
            List<Node> tracks, Map<Key, Integer> indices, int declaredNativeCount) {
        return register(route, scope, actions, title, tracks, Collections.emptyList(), Collections.emptyList(),
                indices, declaredNativeCount);
    }

    public static Layout register(String route, String scope, List<Node> actions, Node title,
            List<Node> tracks, List<ContentSections.Block> shelves, List<Key> cards,
            Map<Key, Integer> indices, int declaredNativeCount) {
        if (indices.isEmpty()) throw new IllegalArgumentException("No Artist model targets");
        List<ContentSections.Block> blocks = new ArrayList<>();
        List<Key> top = new ArrayList<>();
        List<Key> nativeOk = new ArrayList<>();
        Key entry = indices.keySet().iterator().next();
        if (!actions.isEmpty()) {
            blocks.add(ContentSections.Block.content(NavigationGraph.Layout.HORIZONTAL, actions));
            for (Node action : actions) {
                top.add(action.key);
                if ("PLAY".equals(action.role)) entry = action.key;
            }
        } else {
            top.add(entry);
        }
        if (title != null) blocks.add(ContentSections.Block.content(NavigationGraph.Layout.EXPLICIT,
                Collections.singletonList(title)));
        if (!tracks.isEmpty()) {
            blocks.add(ContentSections.Block.content(NavigationGraph.Layout.VERTICAL, tracks));
            tracks.forEach(track -> nativeOk.add(track.key));
        }
        blocks.addAll(shelves);
        nativeOk.addAll(cards);

        Set<String> groups = new LinkedHashSet<>();
        indices.keySet().forEach(key -> groups.add(key.group));
        Set<String> heldDown = new LinkedHashSet<>(groups);
        Map<Key, List<NavigationGraph.Direction>> nativeDirections = new LinkedHashMap<>();
        int last = Collections.max(indices.values());
        NavigationGraph.Builder graph = new NavigationGraph.Builder(route, scope);
        MainContentNavigation.registerFeed(graph, route + "/main", null, blocks, null, null);
        NavigationGraph model = graph.entryItem(entry).build();
        if (declaredNativeCount > last + 1) {
            indices.forEach((key, index) -> {
                if (index == last && model.move(key, NavigationGraph.Direction.DOWN, false, group -> null) == null) {
                    heldDown.remove(key.group);
                    nativeDirections.put(key, Collections.singletonList(NavigationGraph.Direction.DOWN));
                }
            });
        }
        WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(top, groups,
                Collections.emptySet(), heldDown, null, nativeOk, nativeDirections);
        return new Layout(model, entry, exits);
    }
}
