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
    private final Map<String, Map<String, Map<String, Frame>>> zoneFrames = new HashMap<>();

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
        NavigationGraph.Node node = graph.restoreWithinGroup(rememberedCursor(graph, group));
        return node == null ? null : node.key;
    }

    NavigationGraph.Key exactlyRemembered(NavigationGraph graph, String zone) {
        NavigationGraph.Cursor cursor = rememberedCursor(graph, zone);
        return cursor != null && graph.available(cursor.key) != null ? cursor.key : null;
    }

    private NavigationGraph.Cursor rememberedCursor(NavigationGraph graph, String group) {
        return groups.getOrDefault(graph.route, Collections.emptyMap())
                .getOrDefault(graph.scope, Collections.emptyMap()).get(group);
    }

    void captureZone(String zone, Frame frame) {
        zoneFrames.computeIfAbsent(frame.route, route -> new HashMap<>())
                .computeIfAbsent(frame.scope, scope -> new HashMap<>()).put(zone, frame);
    }

    Frame zoneFrame(NavigationGraph graph, String zone, NavigationGraph.Key target) {
        Frame frame = zoneFrames.getOrDefault(graph.route, Collections.emptyMap())
                .getOrDefault(graph.scope, Collections.emptyMap()).get(zone);
        return frame != null && frame.focus != null && target.equals(frame.focus.key) ? frame : null;
    }

    /** Release remembered state once the owning route cannot be revisited. */
    public void discardRememberedRoute(String route) {
        groups.remove(route);
        zoneFrames.remove(route);
    }

    public void clear() {
        routes.clear();
        modals.clear();
        groups.clear();
        zoneFrames.clear();
    }
}
