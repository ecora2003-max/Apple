package tv.applemusic.navigation.feed;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.feed.EditorialShelfOrder.Section;

public final class EditorialShelfOrderTest {
    public static void main(String[] args) {
        Key first = new Key("featured", "a");
        Key next = new Key("featured", "b");
        Key heading = new Key("new-music-heading", "title");
        Key following = new Key("new-music", "c");
        Key afterUnknown = new Key("new-videos", "d");
        NavigableMap<Integer, Section> shelves = new TreeMap<>();
        shelves.put(2, new Section(null, Arrays.asList(first, next)));
        shelves.put(3, new Section(heading, Collections.singletonList(following)));
        shelves.put(5, new Section(null, Collections.singletonList(afterUnknown)));
        NavigationGraph graph = EditorialShelfOrder.graph("new", "feed", shelves);
        assert graph.move(first, Direction.RIGHT, false, ignored -> null).node.key.equals(next);
        assert graph.move(next, Direction.DOWN, false, ignored -> null).node.key.equals(heading);
        assert graph.move(heading, Direction.DOWN, false, ignored -> following).node.key.equals(following);
        assert graph.move(following, Direction.UP, false, ignored -> null).node.key.equals(heading);
        assert graph.move(heading, Direction.UP, false, ignored -> next).node.key.equals(next);
        assert graph.move(following, Direction.DOWN, false, ignored -> null) == null;
        assert graph.move(afterUnknown, Direction.UP, false, ignored -> null) == null;
        System.out.println("Native editorial shelf order passed (heading, cards, remembered entry, unsupported slots).");
    }
}
