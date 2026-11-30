package tv.applemusic.navigation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;

/** Immutable data-model snapshot for one route and its currently active input scope. */
public final class NavigationGraph {
    public enum Direction { UP, DOWN, LEFT, RIGHT }
    public enum Layout { VERTICAL, HORIZONTAL, GRID, COLUMN_SHELF, EXPLICIT }

    public static final class Key {
        public final String group;
        public final String item;

        public Key(String group, String item) {
            this.group = id(group);
            this.item = id(item);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Key)) {
                return false;
            }
            Key key = (Key) other;
            return group.equals(key.group) && item.equals(key.item);
        }

        @Override
        public int hashCode() {
            return 31 * group.hashCode() + item.hashCode();
        }

        @Override
        public String toString() {
            return group + "/" + item;
        }
    }

    public static final class Node {
        public final Key key;
        public final String role;
        public final int row;
        public final int column;
        public final boolean available;

        public Node(Key key, String role, boolean available) {
            this(key, role, available, 0, 0);
        }

        /** Row and column are supplied by the layout model, in logical reading order. */
        public Node(Key key, String role, boolean available, int row, int column) {
            this.key = Objects.requireNonNull(key);
            this.role = id(role);
            if (row < 0 || column < 0) {
                throw new IllegalArgumentException("Negative layout index");
            }
            this.row = row;
            this.column = column;
            this.available = available;
        }
    }

    public static final class Destination {
        public final Node node;
        public final boolean alignToStart;
        final String restoreZone;

        private Destination(Node node, boolean alignToStart) {
            this(node, alignToStart, null);
        }

        private Destination(Node node, boolean alignToStart, String restoreZone) {
            this.node = node;
            this.alignToStart = alignToStart;
            this.restoreZone = restoreZone;
        }
    }

    public static final class Edge {
        private final Key key;
        private final String group;
        private final String zone;
        private final boolean alignToStart;

        private Edge(Key key, String group, String zone, boolean alignToStart) {
            this.key = key;
            this.group = group;
            this.zone = zone;
            this.alignToStart = alignToStart;
        }

        public static Edge to(Key key) {
            return new Edge(Objects.requireNonNull(key), null, null, false);
        }

        public static Edge toStart(Key key) {
            return new Edge(Objects.requireNonNull(key), null, null, true);
        }

        public static Edge enter(String group) {
            return new Edge(null, id(group), null, false);
        }

        public static Edge returnTo(String zone, String defaultGroup) {
            return new Edge(null, id(defaultGroup), id(zone), false);
        }

        /** Return only to the exact available zone key, without an initial group fallback. */
        static Edge returnToRemembered(String zone) {
            return new Edge(null, null, id(zone), false);
        }

        /** Consume the logical edge at this boundary, even when a group edge exists. */
        public static Edge stop() {
            return new Edge(null, null, null, false);
        }
    }

    public static final class Cursor {
        public final Key key;
        private final List<Key> priorOrder;
        private final int priorIndex;

        private Cursor(Key key, List<Key> priorOrder, int priorIndex) {
            this.key = key;
            this.priorOrder = priorOrder;
            this.priorIndex = priorIndex;
        }
    }

    private static final class Group {
        final String id;
        final Layout layout;
        final List<Key> order;
        final List<Node> available;
        final Map<Key, Integer> orderIndices = new HashMap<>();
        final Map<Key, Integer> focusIndices = new HashMap<>();
        final NavigableMap<Integer, NavigableMap<Integer, Node>> rows = new TreeMap<>();
        final NavigableMap<Integer, NavigableMap<Integer, Node>> columns = new TreeMap<>();
        final Key defaultEntry;

        Group(String id, Layout layout, List<Node> nodes, Key defaultEntry) {
            this.id = id;
            this.layout = layout;
            this.defaultEntry = defaultEntry;
            List<Key> allKeys = new ArrayList<>();
            List<Node> focusable = new ArrayList<>();
            Set<Long> cells = new HashSet<>();
            for (Node node : nodes) {
                if (!id.equals(node.key.group) || orderIndices.put(node.key, allKeys.size()) != null) {
                    throw new IllegalArgumentException("Duplicate or misplaced item");
                }
                allKeys.add(node.key);
                if (layout == Layout.GRID || layout == Layout.COLUMN_SHELF) {
                    long cell = ((long) node.row << 32) | node.column;
                    if (!cells.add(cell)) {
                        throw new IllegalArgumentException("Duplicate layout cell");
                    }
                }
                if (node.available) {
                    focusIndices.put(node.key, focusable.size());
                    focusable.add(node);
                    if (layout == Layout.GRID || layout == Layout.COLUMN_SHELF) {
                        rows.computeIfAbsent(node.row, key -> new TreeMap<>()).put(node.column, node);
                        columns.computeIfAbsent(node.column, key -> new TreeMap<>()).put(node.row, node);
                    }
                }
            }
            if (defaultEntry != null && !orderIndices.containsKey(defaultEntry)) {
                throw new IllegalArgumentException("Entry item is outside the group");
            }
            order = Collections.unmodifiableList(allKeys);
            available = Collections.unmodifiableList(focusable);
        }

        Node neighbor(Node node, Direction direction) {
            switch (layout) {
                case HORIZONTAL:
                    return direction == Direction.LEFT || direction == Direction.RIGHT
                            ? linear(node, direction == Direction.LEFT) : null;
                case VERTICAL:
                    return direction == Direction.UP || direction == Direction.DOWN
                            ? linear(node, direction == Direction.UP) : null;
                case GRID:
                    return grid(node, direction);
                case COLUMN_SHELF:
                    return columnShelf(node, direction);
                default:
                    return null;
            }
        }

        private Node linear(Node node, boolean previous) {
            int next = focusIndices.get(node.key) + (previous ? -1 : 1);
            return next >= 0 && next < available.size() ? available.get(next) : null;
        }

        private Node grid(Node node, Direction direction) {
            NavigableMap<Integer, Node> row = rows.get(node.row);
            switch (direction) {
                case LEFT:
                    return value(row.lowerEntry(node.column));
                case RIGHT:
                    return value(row.higherEntry(node.column));
                default:
                    Map.Entry<Integer, NavigableMap<Integer, Node>> next = direction == Direction.UP
                            ? rows.lowerEntry(node.row) : rows.higherEntry(node.row);
                    if (next == null) {
                        return null;
                    }
                    NavigableMap<Integer, Node> nextRow = next.getValue();
                    Map.Entry<Integer, Node> lower = nextRow.floorEntry(node.column);
                    Map.Entry<Integer, Node> higher = nextRow.ceilingEntry(node.column);
                    if (higher == null || lower != null
                            && node.column - lower.getKey() <= higher.getKey() - node.column) {
                        return value(lower);
                    }
                    return value(higher);
            }
        }

        private Node columnShelf(Node node, Direction direction) {
            switch (direction) {
                case UP:
                    return value(columns.get(node.column).lowerEntry(node.row));
                case DOWN:
                    return value(columns.get(node.column).higherEntry(node.row));
                case LEFT:
                    return value(rows.get(node.row).lowerEntry(node.column));
                default:
                    return value(rows.get(node.row).higherEntry(node.column));
            }
        }

        private static Node value(Map.Entry<Integer, Node> entry) {
            return entry == null ? null : entry.getValue();
        }
    }

    public static final class Builder {
        private final String route;
        private final String scope;
        private final Map<String, Group> groups = new LinkedHashMap<>();
        private final Map<Key, Node> nodes = new HashMap<>();
        private final Map<Key, EnumMap<Direction, Edge>> itemEdges = new HashMap<>();
        private final Map<String, EnumMap<Direction, Edge>> boundaryEdges = new HashMap<>();
        private final Map<String, EnumMap<Direction, Edge>> longEdges = new HashMap<>();
        private final Map<Key, EnumMap<Direction, Edge>> longItemEdges = new HashMap<>();
        private final Map<String, Set<String>> zones = new HashMap<>();
        private String entryGroup;
        private Key entryItem;

        public Builder(String route, String scope) {
            this.route = id(route);
            this.scope = id(scope);
        }

        /** Include a declared region graph, never discovered screen targets. */
        Builder includeRegion(NavigationGraph region) {
            for (Map.Entry<String, Group> item : region.groups.entrySet()) {
                if (groups.putIfAbsent(item.getKey(), item.getValue()) != null) {
                    throw new IllegalArgumentException("Duplicate region group: " + item.getKey());
                }
            }
            for (Map.Entry<Key, Node> item : region.nodes.entrySet()) {
                if (nodes.putIfAbsent(item.getKey(), item.getValue()) != null) {
                    throw new IllegalArgumentException("Duplicate region item: " + item.getKey());
                }
            }
            includeEdges(itemEdges, region.itemEdges);
            includeEdges(boundaryEdges, region.boundaryEdges);
            includeEdges(longEdges, region.longEdges);
            includeEdges(longItemEdges, region.longItemEdges);
            for (Map.Entry<String, Set<String>> zone : region.zones.entrySet()) {
                rememberZone(zone.getKey(), zone.getValue());
            }
            return this;
        }

        private static <K> void includeEdges(Map<K, EnumMap<Direction, Edge>> into,
                Map<K, EnumMap<Direction, Edge>> from) {
            for (Map.Entry<K, EnumMap<Direction, Edge>> entry : from.entrySet()) {
                if (into.putIfAbsent(entry.getKey(), new EnumMap<>(entry.getValue())) != null) {
                    throw new IllegalArgumentException("Duplicate region edge origin");
                }
            }
        }

        /** Only explicit cross-region edges may replace a region's boundary rule. */
        Builder connectItem(Key origin, Direction direction, Edge edge) {
            itemEdges.computeIfAbsent(origin, k -> new EnumMap<>(Direction.class)).put(direction, edge);
            return this;
        }

        Builder connectHeld(String origin, Direction direction, Edge edge) {
            longEdges.computeIfAbsent(origin, k -> new EnumMap<>(Direction.class)).put(direction, edge);
            return this;
        }

        public Builder group(String name, Layout layout, List<Node> nodes, Key defaultEntry) {
            Group group = new Group(id(name), Objects.requireNonNull(layout), nodes, defaultEntry);
            if (groups.putIfAbsent(name, group) != null) {
                throw new IllegalArgumentException("Duplicate group");
            }
            for (Node node : nodes) {
                this.nodes.put(node.key, node);
            }
            return this;
        }

        public Builder entryGroup(String name) {
            entryGroup = id(name);
            return this;
        }

        public Builder entryItem(Key key) {
            entryItem = Objects.requireNonNull(key);
            return this;
        }

        public Builder rememberZone(String zone, Iterable<String> groupIds) {
            Set<String> members = new HashSet<>();
            for (String group : groupIds) {
                members.add(id(group));
            }
            if (members.isEmpty() || zones.putIfAbsent(id(zone), members) != null) {
                throw new IllegalArgumentException("Empty or duplicate zone");
            }
            return this;
        }

        public Builder edge(Key from, Direction direction, Edge edge) {
            putEdge(itemEdges, from, direction, edge);
            return this;
        }

        public Builder boundary(String group, Direction direction, Edge edge) {
            putEdge(boundaryEdges, group, direction, edge);
            return this;
        }

        public Builder held(String group, Direction direction, Edge edge) {
            putEdge(longEdges, group, direction, edge);
            return this;
        }

        public Builder held(Key from, Direction direction, Edge edge) {
            putEdge(longItemEdges, from, direction, edge);
            return this;
        }

        private static <K> void putEdge(Map<K, EnumMap<Direction, Edge>> map, K from,
                Direction direction, Edge edge) {
            EnumMap<Direction, Edge> edges = map.computeIfAbsent(from, key -> new EnumMap<>(Direction.class));
            if (edges.putIfAbsent(direction, Objects.requireNonNull(edge)) != null) {
                throw new IllegalArgumentException("Duplicate direction edge");
            }
        }

        public NavigationGraph build() {
            if (entryGroup != null && !groups.containsKey(entryGroup)) {
                throw new IllegalArgumentException("Unknown entry group");
            }
            if (entryItem != null && !nodes.containsKey(entryItem)) {
                throw new IllegalArgumentException("Unknown entry item");
            }
            for (Map.Entry<String, Set<String>> zone : zones.entrySet()) {
                if (groups.containsKey(zone.getKey()) || !groups.keySet().containsAll(zone.getValue())) {
                    throw new IllegalArgumentException("Invalid zone groups");
                }
            }
            validateEdges(itemEdges, nodes);
            validateEdges(longItemEdges, nodes);
            validateEdges(boundaryEdges, groups);
            validateEdges(longEdges, groups);
            return new NavigationGraph(this);
        }

        private <K> void validateEdges(Map<K, EnumMap<Direction, Edge>> edges, Map<K, ?> origins) {
            for (Map.Entry<K, EnumMap<Direction, Edge>> from : edges.entrySet()) {
                if (!origins.containsKey(from.getKey())) {
                    throw new IllegalArgumentException("Unknown edge origin");
                }
                for (Edge edge : from.getValue().values()) {
                    if (edge.key != null && !nodes.containsKey(edge.key)
                            || edge.group != null && !groups.containsKey(edge.group)
                            || edge.zone != null && !zones.containsKey(edge.zone)) {
                        throw new IllegalArgumentException("Unknown edge destination");
                    }
                    if (edge.zone != null && edge.group != null && !zones.get(edge.zone).contains(edge.group)) {
                        throw new IllegalArgumentException("Default group is outside the zone");
                    }
                }
            }
        }
    }

    public final String route;
    public final String scope;
    private final Map<String, Group> groups;
    private final Map<Key, Node> nodes;
    private final Map<Key, EnumMap<Direction, Edge>> itemEdges;
    private final Map<String, EnumMap<Direction, Edge>> boundaryEdges;
    private final Map<String, EnumMap<Direction, Edge>> longEdges;
    private final Map<Key, EnumMap<Direction, Edge>> longItemEdges;
    private final Map<String, Set<String>> zones;
    private final String entryGroup;
    private final Key entryItem;

    private NavigationGraph(Builder builder) {
        route = builder.route;
        scope = builder.scope;
        groups = new LinkedHashMap<>(builder.groups);
        nodes = new HashMap<>(builder.nodes);
        itemEdges = copyEdges(builder.itemEdges);
        boundaryEdges = copyEdges(builder.boundaryEdges);
        longEdges = copyEdges(builder.longEdges);
        longItemEdges = copyEdges(builder.longItemEdges);
        zones = new HashMap<>(builder.zones);
        entryGroup = builder.entryGroup;
        entryItem = builder.entryItem;
    }

    private static <K> Map<K, EnumMap<Direction, Edge>> copyEdges(Map<K, EnumMap<Direction, Edge>> source) {
        Map<K, EnumMap<Direction, Edge>> copy = new HashMap<>();
        source.forEach((key, value) -> copy.put(key, new EnumMap<>(value)));
        return copy;
    }

    public Node available(Key key) {
        Node node = nodes.get(key);
        return node == null || !node.available ? null : node;
    }

    /** All declared tab slots count, including disabled tabs. Used only by the private trace. */
    int diagnosticTabIndex(Key key) {
        Node node = nodes.get(key);
        if (node == null || !"TAB".equals(node.role)) return -1;
        int index = 0;
        for (Key candidate : groups.get(key.group).order) {
            if (candidate.equals(key)) return index;
            if ("TAB".equals(nodes.get(candidate).role)) index++;
        }
        return -1;
    }

    /** Region composition uses declared keys/groups, not realized view positions. */
    Set<Key> regionKeys() {
        return Collections.unmodifiableSet(nodes.keySet());
    }

    Set<String> regionGroups() {
        return Collections.unmodifiableSet(groups.keySet());
    }

    Set<String> regionZoneNames() {
        return Collections.unmodifiableSet(zones.keySet());
    }

    public Node entry(Function<String, Key> remembered) {
        Node initial = available(entryItem);
        if (initial != null) {
            return initial;
        }
        if (entryGroup != null) {
            Node preferred = groupEntry(entryGroup, remembered);
            if (preferred != null) {
                return preferred;
            }
        }
        for (String group : groups.keySet()) {
            Node node = groupEntry(group, remembered);
            if (node != null) {
                return node;
            }
        }
        return null;
    }

    private Node groupEntry(String name, Function<String, Key> remembered) {
        Group group = groups.get(name);
        Key prior = remembered.apply(name);
        Node node = prior != null && name.equals(prior.group) ? available(prior) : null;
        if (node == null) {
            node = available(group.defaultEntry);
        }
        return node != null || group.available.isEmpty() ? node : group.available.get(0);
    }

    public boolean hasHold(Key key, Direction direction, Function<String, Key> remembered) {
        return available(key) != null && resolve(holdEdge(key, direction), remembered, ignored -> null) != null;
    }

    public Destination move(Key key, Direction direction, boolean held, Function<String, Key> remembered) {
        return move(key, direction, held, remembered, ignored -> null);
    }

    Destination move(Key key, Direction direction, boolean held, Function<String, Key> remembered,
            Function<String, Key> exactlyRemembered) {
        Node node = available(key);
        if (node == null) {
            Node first = entry(remembered);
            return !held && first != null ? new Destination(first, false) : null;
        }
        if (held) {
            return resolve(holdEdge(key, direction), remembered, exactlyRemembered);
        }
        Edge explicit = edge(itemEdges, key, direction);
        if (explicit != null) {
            return resolve(explicit, remembered, exactlyRemembered);
        }
        Node neighbor = groups.get(key.group).neighbor(node, direction);
        if (neighbor != null) {
            return new Destination(neighbor, false);
        }
        return resolve(edge(boundaryEdges, key.group, direction), remembered, exactlyRemembered);
    }

    private Edge holdEdge(Key key, Direction direction) {
        Edge specific = edge(longItemEdges, key, direction);
        return specific == null ? edge(longEdges, key.group, direction) : specific;
    }

    private static <K> Edge edge(Map<K, EnumMap<Direction, Edge>> edges, K from, Direction direction) {
        EnumMap<Direction, Edge> fromEdges = edges.get(from);
        return fromEdges == null ? null : fromEdges.get(direction);
    }

    private Destination resolve(Edge edge, Function<String, Key> remembered,
            Function<String, Key> exactlyRemembered) {
        if (edge == null) {
            return null;
        }
        Node target = null;
        if (edge.zone != null) {
            Key prior = (edge.group == null ? exactlyRemembered : remembered).apply(edge.zone);
            if (prior != null && zones.get(edge.zone).contains(prior.group)) {
                target = available(prior);
            }
        }
        if (target == null) {
            target = edge.group == null ? available(edge.key) : groupEntry(edge.group, remembered);
        }
        return target == null ? null : new Destination(target, edge.alignToStart, edge.zone);
    }

    void visitZonesExited(Key from, Key to, Consumer<String> visit) {
        if (from != null) {
            zones.forEach((zone, members) -> {
                if (members.contains(from.group) && (to == null || !members.contains(to.group))) {
                    visit.accept(zone);
                }
            });
        }
    }

    void visitZones(Key key, Consumer<String> visit) {
        visitZonesExited(key, null, visit);
    }

    public Cursor cursor(Key key) {
        Node node = available(key);
        if (node == null) {
            return null;
        }
        Group group = groups.get(key.group);
        return new Cursor(key, group.order, group.orderIndices.get(key));
    }

    public Node restore(Cursor cursor, Function<String, Key> remembered) {
        if (cursor != null) {
            Node prior = restoreWithinGroup(cursor);
            if (prior != null) {
                return prior;
            }
            if (groups.containsKey(cursor.key.group)) {
                Node fallback = groupEntry(cursor.key.group, remembered);
                if (fallback != null) {
                    return fallback;
                }
            }
        }
        return entry(remembered);
    }

    Node restoreWithinGroup(Cursor cursor) {
        if (cursor == null) {
            return null;
        }
        Node exact = available(cursor.key);
        if (exact != null) {
            return exact;
        }
        for (int index = cursor.priorIndex + 1; index < cursor.priorOrder.size(); index++) {
            Node successor = available(cursor.priorOrder.get(index));
            if (successor != null) {
                return successor;
            }
        }
        for (int index = cursor.priorIndex - 1; index >= 0; index--) {
            Node predecessor = available(cursor.priorOrder.get(index));
            if (predecessor != null) {
                return predecessor;
            }
        }
        return null;
    }

    private static String id(String value) {
        if (Objects.requireNonNull(value).isEmpty()) {
            throw new IllegalArgumentException("Empty navigation identity");
        }
        return value;
    }
}
