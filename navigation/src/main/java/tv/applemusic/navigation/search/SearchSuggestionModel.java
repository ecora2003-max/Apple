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

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.RegisteredComponentAdapter.Slot;

/** Native pager scope controls and published query-local suggestion rows. */
final class SearchSuggestionModel {
    static final String TAB_GROUP = "search-scope-tabs";
    static final String ROW_GROUP = "search-hint-rows";
    static final String MENU_GROUP = "search-hint-menus";
    static final String LIST = "search-hint-list";
    static final Key APPLE = new Key(TAB_GROUP, "apple-music");
    static final Key LIBRARY = new Key(TAB_GROUP, "library");

    static final class Row {
        final Key key;
        final int index;
        final boolean menu;

        Row(long generation, String mediaId, int index, boolean menu) {
            key = new Key(ROW_GROUP, generation + "/" + mediaId);
            this.index = index;
            this.menu = menu;
        }

        Key action() { return new Key(MENU_GROUP, key.item); }
    }

    final NavigationGraph graph;
    final Map<Key, Slot> slots;
    final Key activeTab;
    final List<Row> rows;

    SearchSuggestionModel(boolean back, List<Key> scopes, Key selected, List<Row> rows) {
        this.rows = new ArrayList<>(rows);
        this.activeTab = scopes.contains(selected) ? selected : scopes.isEmpty() ? null : scopes.get(0);
        NavigationGraph.Builder builder = new NavigationGraph.Builder(RecentSearchModel.ROUTE, RecentSearchModel.SCOPE);
        Map<Key, Slot> slots = new LinkedHashMap<>();
        List<Node> header = new ArrayList<>();
        if (back) {
            header.add(new Node(RecentSearchModel.BACK, "embedded-back", true));
            slots.put(RecentSearchModel.BACK, new Slot(RecentSearchModel.HEADER, 1));
        }
        header.add(new Node(RecentSearchModel.FIELD, "editor", true));
        slots.put(RecentSearchModel.FIELD, new Slot(RecentSearchModel.HEADER, 0));
        builder.group(RecentSearchModel.HEADER, Layout.HORIZONTAL, header, RecentSearchModel.FIELD);
        builder.entryItem(RecentSearchModel.FIELD);
        List<Node> tabs = new ArrayList<>();
        for (Key scope : scopes) {
            tabs.add(new Node(scope, "query-scope", true));
            slots.put(scope, new Slot(RecentSearchModel.HEADER, slots.size()));
            builder.edge(scope, UP, Edge.to(RecentSearchModel.FIELD));
        }
        List<Node> hints = new ArrayList<>();
        List<Node> menus = new ArrayList<>();
        Edge returnToHeader = Edge.to(activeTab == null ? RecentSearchModel.FIELD : activeTab);
        int previous = -1;
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            if (row.index <= previous || slots.containsKey(row.key)) {
                throw new IllegalArgumentException("Ambiguous native search suggestion");
            }
            previous = row.index;
            hints.add(new Node(row.key, "suggestion", true));
            slots.put(row.key, new Slot(LIST, row.index));
            if (row.menu) {
                Key action = row.action();
                menus.add(new Node(action, "context-action", true));
                slots.put(action, new Slot(LIST, row.index));
                builder.edge(row.key, RIGHT, Edge.to(action));
                builder.edge(action, LEFT, Edge.to(row.key));
                builder.edge(action, UP, index == 0 ? returnToHeader : Edge.to(rows.get(index - 1).key));
                if (index + 1 < rows.size()) builder.edge(action, DOWN, Edge.to(rows.get(index + 1).key));
            }
        }
        if (!tabs.isEmpty()) {
            builder.group(TAB_GROUP, Layout.HORIZONTAL, tabs, activeTab);
            builder.boundary(RecentSearchModel.HEADER, DOWN, Edge.to(activeTab));
            if (!hints.isEmpty()) builder.boundary(TAB_GROUP, DOWN, Edge.to(rows.get(0).key));
        } else if (!hints.isEmpty()) {
            builder.boundary(RecentSearchModel.HEADER, DOWN, Edge.to(rows.get(0).key));
        }
        if (!hints.isEmpty()) {
            builder.group(ROW_GROUP, Layout.VERTICAL, hints, rows.get(0).key);
            builder.boundary(ROW_GROUP, UP, returnToHeader);
        }
        if (!menus.isEmpty()) builder.group(MENU_GROUP, Layout.EXPLICIT, menus, null);
        this.slots = Collections.unmodifiableMap(slots);
        graph = builder.build();
    }

    boolean sameGraph(SearchSuggestionModel other) {
        if (other == null || !Objects.equals(activeTab, other.activeTab)
                || !slots.keySet().equals(other.slots.keySet()) || rows.size() != other.rows.size()) return false;
        for (int index = 0; index < rows.size(); index++) {
            if (!rows.get(index).key.equals(other.rows.get(index).key)) return false;
        }
        return true;
    }
}
