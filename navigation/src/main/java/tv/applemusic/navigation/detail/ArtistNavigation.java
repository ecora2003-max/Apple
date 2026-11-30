package tv.applemusic.navigation.detail;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.content.ContentSections;
import tv.applemusic.navigation.content.MainContentNavigation;
import tv.applemusic.navigation.visual.FocusStyle;

/** Graph for the responsive Artist header and the native one-item-per-song Top Songs branch. */
public final class ArtistNavigation {
    private ArtistNavigation() {}

    /** Native targets use an entity's original list index, or -1 for its distinct heading action. */
    public static FocusStyle.Role shelfRole(int originalIndex) {
        return originalIndex >= 0 ? FocusStyle.Role.MEDIA : FocusStyle.Role.LINK;
    }

    public static Node pagerCard(Key key, int originalIndex, int rowsPerPage) {
        if (originalIndex < 0 || rowsPerPage < 1) throw new IllegalArgumentException("Invalid native pager slot");
        return new Node(key, shelfRole(originalIndex).name(), true, originalIndex % rowsPerPage, originalIndex / rowsPerPage);
    }

    public static Node gridCard(Key key, int originalIndex, int columns) {
        if (originalIndex < 0 || columns < 1) throw new IllegalArgumentException("Invalid native grid slot");
        return new Node(key, shelfRole(originalIndex).name(), true, originalIndex / columns, originalIndex % columns);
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
        return register(route, scope, actions, title, tracks, shelves, cards, indices, declaredNativeCount, false);
    }

    public static Layout register(String route, String scope, List<Node> actions, Node title,
            List<Node> tracks, List<ContentSections.Block> shelves, List<Key> cards,
            Map<Key, Integer> indices, int declaredNativeCount, boolean rightToLeft) {
        return register(route, scope, actions, title, tracks, shelves, cards, indices, declaredNativeCount, rightToLeft, false);
    }

    public static Layout register(String route, String scope, List<Node> actions, Node title,
            List<Node> tracks, List<ContentSections.Block> shelves, List<Key> cards,
            Map<Key, Integer> indices, int declaredNativeCount, boolean rightToLeft, boolean nativePrelude) {
        return register(route, scope, null, actions, title, tracks, shelves, cards, indices,
                declaredNativeCount, rightToLeft, nativePrelude);
    }

    public static Layout register(String route, String scope, Node banner, List<Node> actions, Node title,
            List<Node> tracks, List<ContentSections.Block> shelves, List<Key> cards,
            Map<Key, Integer> indices, int declaredNativeCount, boolean rightToLeft, boolean nativePrelude) {
        if (indices.isEmpty()) throw new IllegalArgumentException("No Artist model targets");
        List<ContentSections.Block> header = new ArrayList<>();
        List<ContentSections.Block> blocks = new ArrayList<>();
        List<Key> top = new ArrayList<>();
        List<Key> nativeOk = new ArrayList<>();
        Key entry = indices.keySet().iterator().next();
        Node firstBody = title != null ? title : tracks.isEmpty() ? null : tracks.get(0);
        boolean splitAtPrelude = nativePrelude && firstBody != null;
        if (banner != null) {
            entry = banner.key;
            header.add(ContentSections.Block.content(NavigationGraph.Layout.EXPLICIT,
                    Collections.singletonList(banner)));
            top.add(banner.key);
        }
        if (!actions.isEmpty()) {
            List<Node> physicalActions = new ArrayList<>(actions);
            if (rightToLeft) Collections.reverse(physicalActions);
            header.add(ContentSections.Block.content(NavigationGraph.Layout.HORIZONTAL, physicalActions));
            entry = actions.get(0).key;
            for (Node action : actions) {
                if (banner == null) top.add(action.key);
                if ("PLAY".equals(action.role)) entry = action.key;
            }
        } else if (banner == null && !splitAtPrelude) {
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
        Set<String> heldUp = new LinkedHashSet<>(groups);
        Set<String> heldDown = new LinkedHashSet<>(groups);
        Map<Key, EnumSet<Direction>> nativeDirections = new LinkedHashMap<>();
        int last = Collections.max(indices.values());
        NavigationGraph.Builder graph = new NavigationGraph.Builder(route, scope);
        if (splitAtPrelude) {
            // Only the original dispatcher can traverse the real interval between these regions.
            MainContentNavigation.registerFeed(graph, route + "/identity", null, header, null, null);
            MainContentNavigation.registerFeed(graph, route + "/main", null, blocks, null, null);
            heldUp.clear();
            for (Node action : actions) {
                heldUp.add(action.key.group);
                heldDown.remove(action.key.group);
                addNativeDirection(nativeDirections, action.key, Direction.DOWN);
            }
            if (banner != null) {
                heldUp.add(banner.key.group);
                heldDown.remove(banner.key.group);
                if (actions.isEmpty()) addNativeDirection(nativeDirections, banner.key, Direction.DOWN);
            }
            addNativeDirection(nativeDirections, firstBody.key, Direction.UP);
        } else {
            header.addAll(blocks);
            MainContentNavigation.registerFeed(graph, route + "/main", null, header, null, null);
        }
        NavigationGraph model = graph.entryItem(entry).build();
        if (declaredNativeCount > last + 1) {
            indices.forEach((key, index) -> {
                if (index == last && model.move(key, Direction.DOWN, false, group -> null) == null) {
                    heldDown.remove(key.group);
                    addNativeDirection(nativeDirections, key, Direction.DOWN);
                }
            });
            // A banner above the final action row shares its boundary with the native tail.
            if (banner != null && !actions.isEmpty() && !heldDown.contains(actions.get(0).key.group)) {
                heldDown.remove(banner.key.group);
            }
        }
        WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(top, heldUp,
                Collections.emptySet(), heldDown, null, nativeOk, nativeDirections);
        return new Layout(model, entry, exits);
    }

    private static void addNativeDirection(Map<Key, EnumSet<Direction>> directions, Key key, Direction direction) {
        directions.computeIfAbsent(key, ignored -> EnumSet.noneOf(Direction.class)).add(direction);
    }
}
