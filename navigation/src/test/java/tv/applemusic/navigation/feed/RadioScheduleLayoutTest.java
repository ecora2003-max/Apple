package tv.applemusic.navigation.feed;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;

public final class RadioScheduleLayoutTest {
    public static void main(String[] args) {
        Key a = new Key("rows", "a");
        Key b = new Key("rows", "b");
        Key c = new Key("rows", "c");
        Key d = new Key("rows", "d");
        Key e = new Key("rows", "e");
        List<Key> ids = Arrays.asList(a, b, c, d, e);
        Set<Key> available = new HashSet<>(Arrays.asList(a, b, d, e));
        NavigationGraph grid = RadioScheduleLayout.graph("radio", "schedule", "rows", ids, available, 2);
        assert grid.entry(group -> null).key.equals(a);
        assert grid.move(a, Direction.RIGHT, false, group -> null).node.key.equals(b);
        assert grid.move(b, Direction.DOWN, false, group -> null).node.key.equals(d);
        assert grid.move(d, Direction.DOWN, false, group -> null).node.key.equals(e);
        assert grid.move(d, Direction.LEFT, false, group -> null) == null;
        assert RadioScheduleLayout.lazyIndex(0, 2) == 2;
        assert RadioScheduleLayout.lazyIndex(1, 2) == 2;
        assert RadioScheduleLayout.lazyIndex(3, 2) == 3;
        assert RadioScheduleLayout.lazyIndex(4, 2) == 4;
        NavigationGraph stacked = RadioScheduleLayout.graph("radio", "schedule", "rows", ids, available, 1);
        assert stacked.move(b, Direction.DOWN, false, group -> null).node.key.equals(d);
        assert RadioScheduleLayout.lazyIndex(3, 1) == 5;
        System.out.println("Native Radio schedule passed (row-major grid, unavailable cells and indexed list variant).");
    }
}
