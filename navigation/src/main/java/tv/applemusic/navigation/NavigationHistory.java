package tv.applemusic.navigation;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** In-memory route, modal and group history. Contains only stable IDs and layout offsets. */
public final class NavigationHistory {
    public static final class Frame {
        public final String route;
        public final String scope;
        public final String activeTab;
        public final NavigationGraph.Cursor focus;
        public final Map<String, Integer> scrollOffsets;

        public Frame(NavigationGraph graph, String activeTab, NavigationGraph.Key focus,
                Map<String, Integer> scrollOffsets) {
            route = Objects.requireNonNull(graph).route;
            scope = graph.scope;
            this.activeTab = activeTab;
            this.focus = graph.cursor(focus);
            this.scrollOffsets = Collections.unmodifiableMap(new LinkedHashMap<>(scrollOffsets));
        }

        public boolean matches(NavigationGraph graph) {
            return route.equals(graph.route) && scope.equals(graph.scope);
        }
    }

    private final Deque<Frame> routes = new ArrayDeque<>();
    private final Deque<Frame> modals = new ArrayDeque<>();
    private final Map<String, Map<String, Map<String, NavigationGraph.Cursor>>> groups = new HashMap<>();

    public void enterRoute(Frame origin) {
        routes.push(Objects.requireNonNull(origin));
        modals.clear();
    }

    public void openModal(Frame origin) {
        modals.push(Objects.requireNonNull(origin));
    }

    public Frame back() {
        return modals.isEmpty() ? routes.poll() : modals.pop();
    }

    public void remember(NavigationGraph graph, NavigationGraph.Key key) {
        NavigationGraph.Cursor cursor = graph.cursor(key);
        if (cursor != null) {
            Map<String, NavigationGraph.Cursor> remembered = groups.computeIfAbsent(graph.route, route -> new HashMap<>())
                    .computeIfAbsent(graph.scope, scope -> new HashMap<>());
            remembered.put(key.group, cursor);
            graph.visitZones(key, zone -> remembered.put(zone, cursor));
        }
    }

    public NavigationGraph.Key remembered(NavigationGraph graph, String group) {
        NavigationGraph.Cursor cursor = groups.getOrDefault(graph.route, Collections.emptyMap())
                .getOrDefault(graph.scope, Collections.emptyMap()).get(group);
        NavigationGraph.Node node = graph.restoreWithinGroup(cursor);
        return node == null ? null : node.key;
    }

    /** Release remembered state once the owning route cannot be revisited. */
    public void discardRememberedRoute(String route) {
        groups.remove(route);
    }

    public void clear() {
        routes.clear();
        modals.clear();
        groups.clear();
    }
}
