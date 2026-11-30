package tv.applemusic.navigation.feed;

import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.feed.EditorialShelfOrder.Section;

public final class EditorialLinkColumnTest {
    public static final class Link {
        String url;
        Link(String url) { this.url = url; }
        public String getUrl() { return url; }
        // Deliberately equal rows mimic models from another render.
        @Override public boolean equals(Object other) { return other instanceof Link && url.equals(((Link) other).url); }
        @Override public int hashCode() { return url.hashCode(); }
    }

    public static final class Element {
        String kind = "391";
        Link[] links;
        final String id;
        Element(String id, Link... links) { this.id = id; this.links = links; }
        public String getKind() { return kind; }
        public Link[] getLinks() { return links; }
        public String getId() { return id; }
    }

    public static void main(String[] args) throws Exception {
        Object pageAction = new Object();
        Link a = new Link("apple:a"), b = new Link("apple:b"), c = new Link("apple:c");
        Element first = new Element("featured-links", a, b), second = new Element("more-links", c);
        Map<Object, Integer> slots = new IdentityHashMap<>();
        slots.put(first, 2);
        slots.put(second, 3);
        List<Link> captured = Arrays.asList(a, b);
        EditorialLinkColumn column = EditorialLinkColumn.resolve(slots, 2, 0, captured, 1, pageAction, pageAction);
        assert column != null && column.section == first && column.slot == 2 && column.current(captured);
        assert EditorialLinkColumn.resolve(slots, 2, 0, Arrays.asList(new Link(a.url), b), 1, pageAction, pageAction) == null;
        assert EditorialLinkColumn.resolve(slots, 2, 0, Arrays.asList(b, a), 0, pageAction, pageAction) == null;
        assert EditorialLinkColumn.resolve(slots, 2, 1, captured, 0, pageAction, pageAction) == null;
        assert EditorialLinkColumn.resolve(slots, 2, 0, captured, 2, pageAction, pageAction) == null;
        assert EditorialLinkColumn.resolve(slots, 2, 0, Collections.singletonList(a), 0, pageAction, pageAction) == null;
        assert EditorialLinkColumn.resolve(slots, 2, 0, captured, 0, pageAction, new Object()) == null;
        assert EditorialLinkColumn.resolve(slots, 2, 0, captured, 0, null, null) == null;
        b.url = "apple:changed";
        assert !column.current(captured);
        b.url = "apple:b";
        first.links = new Link[]{a, a};
        assert !column.current(captured);
        assert EditorialLinkColumn.resolve(slots, 2, 0, Arrays.asList(a, a), 0, pageAction, pageAction) == null;
        first.links = new Link[]{a, b};
        List<Link> later = Collections.singletonList(c);
        EditorialLinkColumn column2 = EditorialLinkColumn.resolve(slots, 2, 1, later, 0, pageAction, pageAction);
        assert column2 != null;
        first.kind = "211";
        assert EditorialLinkColumn.resolve(slots, 2, 1, later, 0, pageAction, pageAction) == null;
        slots.remove(first);
        assert EditorialLinkColumn.resolve(slots, 2, 1, later, 0, pageAction, pageAction) == null;

        Key aKey = column.model.cards.get(0), bKey = column.model.cards.get(1), cKey = column2.model.entry();
        Key x = new Key("shelf", "x"), y = new Key("shelf", "y");
        NavigableMap<Integer, Section> proven = new TreeMap<>();
        proven.put(2, column.model);
        proven.put(3, column2.model);
        proven.put(4, new Section(null, Arrays.asList(x, y)));
        NavigationGraph graph = EditorialShelfOrder.graph("new", "feed", proven);
        assert graph.move(aKey, Direction.RIGHT, false, ignored -> null) == null;
        assert graph.move(aKey, Direction.DOWN, false, ignored -> null).node.key.equals(bKey);
        assert graph.move(bKey, Direction.DOWN, false, ignored -> bKey).node.key.equals(cKey);
        assert graph.move(cKey, Direction.UP, false, ignored -> aKey).node.key.equals(bKey);
        assert graph.move(cKey, Direction.DOWN, false, ignored -> y).node.key.equals(y);
        assert graph.move(y, Direction.UP, false, ignored -> null).node.key.equals(cKey);
        assert graph.move(y, Direction.LEFT, false, ignored -> null).node.key.equals(x);
        proven.remove(3);
        graph = EditorialShelfOrder.graph("new", "feed", proven);
        assert graph.move(bKey, Direction.DOWN, false, ignored -> null) == null;
        assert graph.move(x, Direction.UP, false, ignored -> null) == null;
        System.out.println("Leading New editorial Link identity, vertical order, adjacent shelf, unknown gap passed.");
    }
}
