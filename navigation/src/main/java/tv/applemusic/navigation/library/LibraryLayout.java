package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.RegisteredComponentAdapter.Slot;

/** The logical rows of the native Library grid, with each item's original lazy index. */
public final class LibraryLayout {
    public static final String ROUTE = "library";
    public static final String SCOPE = "library:main";
    public static final String GRID = "library:vertical-grid";

    public enum Section {
        PINS("library:pins"), CATEGORIES("library:categories"), RECENT("library:recent");

        public final String group;

        Section(String group) {
            this.group = group;
        }
    }

    public static final class Item {
        public final Key key;
        public final int index;

        public Item(Section section, String id, int index) {
            this.key = new Key(section.group, id);
            if (index < 0) throw new IllegalArgumentException("Negative native library index");
            this.index = index;
        }
    }

    public final NavigationGraph graph;
    public final Key entry;
    public final List<Key> shortUp;
    private final List<Key> combinedClicks;
    public final List<String> groups;
    public final Map<Key, Slot> slots;

    public LibraryLayout(List<Item> pins, int pinColumns, List<Item> categories,
            List<Item> recent, int recentColumns, boolean rtl) {
        NavigationGraph.Builder builder = new NavigationGraph.Builder(ROUTE, SCOPE);
        List<String> groupOrder = new ArrayList<>();
        Map<Key, Slot> model = new LinkedHashMap<>();
        add(builder, groupOrder, model, Section.PINS, pins, pinColumns, rtl);
        add(builder, groupOrder, model, Section.CATEGORIES, categories, 1, false);
        add(builder, groupOrder, model, Section.RECENT, recent, recentColumns, rtl);
        combinedClicks = new ArrayList<>();
        for (Item item : recent) combinedClicks.add(item.key);
        groups = Collections.unmodifiableList(groupOrder);
        slots = Collections.unmodifiableMap(model);

        List<Key> up = new ArrayList<>();
        if (!pins.isEmpty()) {
            for (int i = 0; i < Math.min(pinColumns, pins.size()); i++) up.add(pins.get(i).key);
            if (!categories.isEmpty()) builder.boundary(Section.PINS.group, DOWN, Edge.enter(Section.CATEGORIES.group));
            else if (!recent.isEmpty()) builder.boundary(Section.PINS.group, DOWN, Edge.to(recent.get(0).key));
        }
        if (!categories.isEmpty()) {
            up.add(categories.get(0).key);
            if (!recent.isEmpty()) {
                builder.boundary(Section.CATEGORIES.group, DOWN, Edge.to(recent.get(0).key));
                builder.boundary(Section.RECENT.group, UP, Edge.toStart(categories.get(categories.size() - 1).key));
            }
        } else if (!recent.isEmpty()) {
            for (int i = 0; i < Math.min(recentColumns, recent.size()); i++) up.add(recent.get(i).key);
        }
        shortUp = Collections.unmodifiableList(up);
        entry = !pins.isEmpty()
                ? pins.get(0).key
                : (!categories.isEmpty() ? categories.get(0).key : (recent.isEmpty() ? null : recent.get(0).key));
        if (entry != null) builder.entryItem(entry);
        graph = builder.build();
    }

    /** Only the original Recently Added card handles short and long OK through a combined clickable. */
    public WindowRouteCoordinator.Exits exits(Predicate<Key> beforeNativeOk) {
        return new WindowRouteCoordinator.Exits(shortUp, groups, Collections.emptyList(), groups,
                null, combinedClicks, Collections.emptyMap(), beforeNativeOk);
    }

    private static void add(NavigationGraph.Builder builder, List<String> order, Map<Key, Slot> slots,
            Section section, List<Item> items, int columns, boolean rtl) {
        if (items.isEmpty()) return;
        if (columns < 1) throw new IllegalArgumentException("Missing native library columns");
        boolean category = section == Section.CATEGORIES;
        List<Node> nodes = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            Item item = Objects.requireNonNull(items.get(i));
            if (!item.key.group.equals(section.group)
                    || slots.put(item.key, new Slot(GRID, item.index)) != null) {
                throw new IllegalArgumentException("Conflicting native library item");
            }
            int column = i % columns;
            nodes.add(new Node(item.key, category ? "action" : "media", true, i / columns, rtl ? columns - 1 - column : column));
        }
        builder.group(section.group, category ? Layout.VERTICAL : Layout.GRID, nodes, items.get(0).key);
        order.add(section.group);
    }
}
