package tv.applemusic.navigation.feed;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;

/** Builds edges only between adjacent native slots whose controls have been proven. */
public final class EditorialShelfOrder {
    private EditorialShelfOrder() {}

    static boolean startsAtTop(int index, int firstIndex, boolean plainPrefix) {
        return plainPrefix && index == firstIndex;
    }

    public static final class Section {
        public final boolean links;
        public final Key heading;
        public final List<Key> cards;

        public Section(Key heading, List<Key> cards) {
            this(heading, cards, false);
        }

        static Section links(List<Key> items) { return new Section(null, items, true); }

        private Section(Key heading, List<Key> cards, boolean links) {
            this.links = links;
            this.heading = heading;
            this.cards = Collections.unmodifiableList(new ArrayList<>(cards));
        }

        public Key entry() { return cards.get(0); }

        boolean contains(Key key) { return key != null && (key.equals(heading) || cards.contains(key)); }

        @Override public boolean equals(Object other) {
            if (!(other instanceof Section)) return false;
            Section section = (Section) other;
            return links == section.links && Objects.equals(heading, section.heading) && cards.equals(section.cards);
        }

        @Override public int hashCode() { return Objects.hash(heading, cards, links); }
    }

    public static NavigationGraph graph(String route, String scope, NavigableMap<Integer, Section> shelves) {
        NavigationGraph.Builder graph = new NavigationGraph.Builder(route, scope);
        for (Map.Entry<Integer, Section> item : shelves.entrySet()) {
            int index = item.getKey();
            Section section = item.getValue();
            Key first = section.cards.get(0);
            List<Node> nodes = new ArrayList<>();
            for (Key card : section.cards) nodes.add(new Node(card, section.links ? "LINK" : "MEDIA", true));
            graph.group(first.group, section.links ? NavigationGraph.Layout.VERTICAL : NavigationGraph.Layout.HORIZONTAL, nodes, first);
            Key heading = section.heading;
            if (heading != null) {
                graph.group(heading.group, NavigationGraph.Layout.VERTICAL,
                        Collections.singletonList(new Node(heading, "SHELF_TITLE", true)), heading);
                graph.boundary(heading.group, Direction.DOWN, Edge.enter(first.group));
                graph.boundary(first.group, Direction.UP, Edge.to(heading));
            }
            Section above = shelves.get(index - 1);
            Section below = shelves.get(index + 1);
            if (above != null) {
                String exitUp = heading == null ? first.group : heading.group;
                graph.boundary(exitUp, Direction.UP, above.links ? Edge.to(above.cards.get(above.cards.size() - 1))
                        : Edge.enter(above.entry().group));
            }
            if (below != null) graph.boundary(first.group, Direction.DOWN, below.links ? Edge.to(below.entry()) : Edge.enter(below.entry().group));
        }
        return graph.entryItem(shelves.firstEntry().getValue().entry()).build();
    }
}
