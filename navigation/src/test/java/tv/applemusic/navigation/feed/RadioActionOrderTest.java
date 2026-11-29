package tv.applemusic.navigation.feed;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;

public final class RadioActionOrderTest {
    public static void main(String[] args) {
        Key first = new Key("first", "station");
        Key next = new Key("first", "show");
        Key following = new Key("second", "schedule");
        Key afterUnknown = new Key("third", "station");
        NavigableMap<Integer, List<Key>> columns = new TreeMap<>();
        columns.put(1, Arrays.asList(first, next));
        columns.put(2, Collections.singletonList(following));
        columns.put(4, Collections.singletonList(afterUnknown));
        RadioActionOrder order = new RadioActionOrder("radio", "actions", columns, 5, true);
        assert order.entry.equals(first);
        assert order.graph.move(first, Direction.DOWN, false, ignored -> null).node.key.equals(next);
        assert order.graph.move(next, Direction.DOWN, false, ignored -> null).node.key.equals(following);
        assert order.graph.move(following, Direction.UP, false, ignored -> null).node.key.equals(next);
        assert order.graph.move(following, Direction.DOWN, false, ignored -> null) == null;
        assert order.graph.move(afterUnknown, Direction.UP, false, ignored -> null) == null;
        System.out.println("Native Radio action interval order passed (consecutive slots and preserved mixed gaps).");
    }
}
