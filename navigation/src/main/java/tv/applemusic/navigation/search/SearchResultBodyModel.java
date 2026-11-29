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

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.RegisteredComponentAdapter.Slot;

final class SearchResultBodyModel {
    static final String HEADER = "results-header";
    static final String TABS = "results-categories";
    static final String ROWS = "result-rows";
    static final String MENU = "result-menu";
    static final String FIXED = "result-fixed";
    static final String LIST = "result-list";
    static final Key FIELD = new Key(HEADER, "editor");
    static final Key BACK = new Key(HEADER, "back");

    static final class Row {
        final Key key;
        final int index;
        final boolean menu;

        Row(String identity, int index, boolean menu) {
            key = new Key(ROWS, identity);
            this.index = index;
            this.menu = menu;
        }

        Key action() { return new Key(MENU, key.item); }
    }

    final NavigationGraph graph;
    final Map<Key, Slot> slots;
    final Key entry;
    final Key selected;
    final List<Key> order;

    SearchResultBodyModel(String route, boolean hasField, boolean hasBack, List<String> categoryOrder,
            String activeCategory, List<Row> results, boolean rtl) {
        NavigationGraph.Builder graph = new NavigationGraph.Builder(route, "result-body");
        Map<Key, Slot> mapping = new LinkedHashMap<>();
        List<Node> header = new ArrayList<>();
        List<Node> tabs = new ArrayList<>();
        List<Node> rows = new ArrayList<>();
        List<Node> actions = new ArrayList<>();
        if (hasBack) add(header, mapping, BACK, FIXED, mapping.size());
        if (hasField) add(header, mapping, FIELD, FIXED, mapping.size());
        Key top = hasField ? FIELD : hasBack ? BACK : null;
        if (top != null) graph.group(HEADER, Layout.HORIZONTAL, header, top);
        for (String category : categoryOrder) add(tabs, mapping, category(category), FIXED, mapping.size());
        Key selectedCategory = activeCategory == null ? null : category(activeCategory);
        selected = mapping.containsKey(selectedCategory) ? selectedCategory
                : tabs.isEmpty() ? null : tabs.get(0).key;
        if (selected != null) {
            graph.group(TABS, Layout.EXPLICIT, tabs, selected);
            for (int index = 0; index < tabs.size(); index++) {
                Key key = tabs.get(index).key;
                int left = ResultCategoryOrder.neighbor(index, tabs.size(), false, rtl);
                int right = ResultCategoryOrder.neighbor(index, tabs.size(), true, rtl);
                if (left != index) graph.edge(key, LEFT, Edge.to(tabs.get(left).key));
                if (right != index) graph.edge(key, RIGHT, Edge.to(tabs.get(right).key));
                if (top != null) graph.edge(key, UP, Edge.to(top));
                if (!results.isEmpty()) graph.edge(key, DOWN, Edge.to(results.get(0).key));
            }
            if (top != null) graph.boundary(HEADER, DOWN, Edge.to(selected));
        }
        Key beforeRows = selected == null ? top : selected;
        int previousIndex = -1;
        for (int index = 0; index < results.size(); index++) {
            Row row = results.get(index);
            if (row.index <= previousIndex) throw new IllegalArgumentException("Out-of-order native result row");
            previousIndex = row.index;
            add(rows, mapping, row.key, LIST, row.index);
            if (row.menu) {
                Key action = row.action();
                add(actions, mapping, action, LIST, row.index);
                graph.edge(row.key, RIGHT, Edge.to(action));
                graph.edge(action, LEFT, Edge.to(row.key));
                Key above = index == 0 ? beforeRows : results.get(index - 1).key;
                if (above != null) graph.edge(action, UP, Edge.to(above));
                if (index + 1 < results.size()) graph.edge(action, DOWN, Edge.to(results.get(index + 1).key));
            }
        }
        if (!rows.isEmpty()) {
            graph.group(ROWS, Layout.VERTICAL, rows, rows.get(0).key);
            if (beforeRows != null) graph.boundary(ROWS, UP, Edge.to(beforeRows));
            if (selected == null && top != null) graph.boundary(HEADER, DOWN, Edge.to(rows.get(0).key));
        }
        if (!actions.isEmpty()) graph.group(MENU, Layout.EXPLICIT, actions, null);
        entry = selected != null ? selected : !rows.isEmpty() ? rows.get(0).key : top;
        if (entry != null) graph.entryItem(entry);
        slots = Collections.unmodifiableMap(mapping);
        order = new ArrayList<>(slots.keySet());
        this.graph = graph.build();
    }

    static Key category(String nativeId) { return new Key(TABS, nativeId); }

    private static void add(List<Node> group, Map<Key, Slot> map, Key key, String layout, int position) {
        if (map.put(key, new Slot(layout, position)) != null) throw new IllegalArgumentException("Duplicate result");
        group.add(new Node(key, key.group, true));
    }
}
