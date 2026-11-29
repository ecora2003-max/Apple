package tv.applemusic.navigation.search;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;

/** Real genre-row model snapshot: adapter indices and tile order, including holes. */
public final class GenreLandingModel {
    public static final String ROUTE = "search-landing";
    public static final String SCOPE = "search-content";
    public static final String HEADER = "search-field";
    public static final String GRID = "genres";
    public static final NavigationGraph.Key FIELD = new NavigationGraph.Key(HEADER, "open-search");

    public static final class Row {
        public final int adapterIndex;
        public final List<String> ids;

        /** Null is an original non-interactive filler slot, never a focus target. */
        public Row(int adapterIndex, List<String> ids) {
            if (adapterIndex < 0) throw new IllegalArgumentException("Negative adapter index");
            this.adapterIndex = adapterIndex;
            this.ids = Collections.unmodifiableList(new ArrayList<>(ids));
        }
    }

    public static final class Tile {
        public final NavigationGraph.Key key;
        public final int index;
        public final int column;
        public final int row;
        private Tile(String id, int index, int row, int column) {
            key = new NavigationGraph.Key(GRID, id);
            this.index = index;
            this.row = row;
            this.column = column;
        }
    }

    private final List<NavigationGraph.Node> nodes = new ArrayList<>();
    private final List<Tile> tiles = new ArrayList<>();
    private final Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();

    public GenreLandingModel(List<Row> rows) {
        slots.put(FIELD, new RegisteredComponentAdapter.Slot(HEADER, 0));
        Set<String> ids = new HashSet<>();
        int previous = -1;
        int logicalRow = 0;
        for (Row row : rows) {
            Objects.requireNonNull(row);
            if (row.adapterIndex <= previous) throw new IllegalArgumentException("Unordered adapter rows");
            previous = row.adapterIndex;
            for (int column = 0; column < row.ids.size(); column++) {
                String id = row.ids.get(column);
                if (id == null) continue;
                if (id.trim().isEmpty() || !ids.add(id)) {
                    throw new IllegalArgumentException("Unidentifiable genre item");
                }
                Tile tile = new Tile(id, row.adapterIndex, logicalRow, column);
                tiles.add(tile);
                nodes.add(new NavigationGraph.Node(tile.key, "genre", true, logicalRow, column));
                slots.put(tile.key, new RegisteredComponentAdapter.Slot(GRID, tile.index));
            }
            logicalRow++;
        }
    }

    public List<Tile> tiles() { return Collections.unmodifiableList(tiles); }
    public Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots() {
        return Collections.unmodifiableMap(slots);
    }

    public NavigationGraph graph(NavigationGraph.Key entry) {
        NavigationGraph.Builder builder = new NavigationGraph.Builder(ROUTE, SCOPE);
        SearchNavigation.registerOverview(builder,
                new NavigationGraph.Node(FIELD, "open-search", true), nodes, null, null);
        if (entry != null && slots.containsKey(entry)) builder.entryItem(entry);
        return builder.build();
    }
}
