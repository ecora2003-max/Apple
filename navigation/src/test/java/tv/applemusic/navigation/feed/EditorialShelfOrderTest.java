package tv.applemusic.navigation.feed;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;

public final class EditorialShelfOrderTest {
    public static void main(String[] args) {
        Key first = new Key("featured", "a");
        Key next = new Key("featured", "b");
        Key following = new Key("new-music", "c");
        Key afterUnknown = new Key("new-videos", "d");
        NavigableMap<Integer, List<Key>> shelves = new TreeMap<>();
        shelves.put(2, Arrays.asList(first, next));
        shelves.put(3, Collections.singletonList(following));
        shelves.put(5, Collections.singletonList(afterUnknown));
        NavigationGraph graph = EditorialShelfOrder.graph("new", "feed", shelves);
        assert graph.move(first, Direction.RIGHT, false, ignored -> null).node.key.equals(next);
        assert graph.move(next, Direction.DOWN, false, ignored -> null).node.key.equals(following);
        assert graph.move(following, Direction.UP, false, ignored -> next).node.key.equals(next);
        assert graph.move(following, Direction.DOWN, false, ignored -> null) == null;
        assert graph.move(afterUnknown, Direction.UP, false, ignored -> null) == null;
        System.out.println("Native editorial shelf order passed (edges, remembered entry, unsupported slots).");
    }
}
