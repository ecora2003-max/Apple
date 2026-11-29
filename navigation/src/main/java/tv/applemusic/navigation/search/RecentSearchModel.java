package tv.applemusic.navigation.search;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;

/** Published recent-history model; adapter positions and title ordinals are independent. */
final class RecentSearchModel {
    static final String ROUTE = "search-editor";
    static final String SCOPE = "search-entry";
    static final String HEADER = "entry-header";
    static final String LIST = "recent-list";
    static final NavigationGraph.Key FIELD = new NavigationGraph.Key(HEADER, "field");
    static final NavigationGraph.Key BACK = new NavigationGraph.Key(HEADER, "back");
    static final NavigationGraph.Key CLEAR = new NavigationGraph.Key("recent-clear", "clear");

    static final class Title {
        final NavigationGraph.Key key;
        final int adapterIndex;
        final boolean available;
        final boolean hasAction;

        Title(String identity, int adapterIndex, boolean available, boolean hasAction) {
            this.key = new NavigationGraph.Key("recent-titles", identity);
            this.adapterIndex = adapterIndex;
            this.available = available;
            this.hasAction = hasAction;
        }

        NavigationGraph.Key action() {
            return new NavigationGraph.Key("recent-actions", key.item);
        }
    }

    final List<Title> titles;
    final Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots;
    final NavigationGraph graph;

    RecentSearchModel(boolean back, int clearIndex, List<Title> titles) {
        this.titles = Collections.unmodifiableList(new ArrayList<>(titles));
        Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> nextSlots = new LinkedHashMap<>();
        nextSlots.put(FIELD, new RegisteredComponentAdapter.Slot(HEADER, 0));
        if (back) nextSlots.put(BACK, new RegisteredComponentAdapter.Slot(HEADER, 1));
        if (clearIndex >= 0) nextSlots.put(CLEAR, listSlot(clearIndex));

        List<NavigationGraph.Node> titleNodes = new ArrayList<>();
        Map<NavigationGraph.Key, NavigationGraph.Node> actionNodes = new LinkedHashMap<>();
        Set<NavigationGraph.Key> seen = new HashSet<>();
        int previousIndex = clearIndex;
        for (Title title : titles) {
            if (title.adapterIndex <= previousIndex || !seen.add(title.key)) {
                throw new IllegalArgumentException("Ambiguous recent search model");
            }
            previousIndex = title.adapterIndex;
            titleNodes.add(node(title.key, "title", title.available));
            nextSlots.put(title.key, listSlot(title.adapterIndex));
            if (title.available && title.hasAction) {
                actionNodes.put(title.key, node(title.action(), "context-action", true));
                nextSlots.put(title.action(), listSlot(title.adapterIndex));
            }
        }
        slots = Collections.unmodifiableMap(nextSlots);
        NavigationGraph.Builder builder = new NavigationGraph.Builder(ROUTE, SCOPE);
        SearchNavigation.registerRecent(builder, node(FIELD, "editor", true),
                back ? node(BACK, "embedded-back", true) : null,
                clearIndex >= 0 ? node(CLEAR, "clear-history", true) : null, titleNodes, actionNodes, null);
        graph = builder.build();
    }

    private static RegisteredComponentAdapter.Slot listSlot(int index) {
        return new RegisteredComponentAdapter.Slot(LIST, index);
    }

    private static NavigationGraph.Node node(NavigationGraph.Key key, String role, boolean available) {
        return new NavigationGraph.Node(key, role, available);
    }

    boolean sameGraph(RecentSearchModel other) {
        if (other == null || !slots.keySet().equals(other.slots.keySet())
                || titles.size() != other.titles.size()) return false;
        for (int i = 0; i < titles.size(); i++) {
            Title title = titles.get(i);
            Title previous = other.titles.get(i);
            if (!title.key.equals(previous.key) || title.available != previous.available
                    || title.hasAction != previous.hasAction) return false;
        }
        return true;
    }
}
