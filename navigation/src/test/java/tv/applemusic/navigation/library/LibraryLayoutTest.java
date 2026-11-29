package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import tv.applemusic.navigation.NavigationGraph.Destination;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.library.LibraryLayout.Item;
import tv.applemusic.navigation.library.LibraryLayout.Section;

public final class LibraryLayoutTest {
    public static void main(String[] args) {
        transitionsRespectNativeOrderAndIndices();
        positionsFollowResponsiveLogicalColumns();
        supportsNativePinsWithoutReplacingTheCategoryExit();
        avoidsNonexistentItems();
        System.out.println("LibraryLayoutTest: 4 responsive native-model layout scenarios passed");
    }

    private static void transitionsRespectNativeOrderAndIndices() {
        List<Item> categories = items(Section.CATEGORIES, "category", 3, 4);
        List<Item> recent = items(Section.RECENT, "persistent", 9, 8);
        LibraryLayout layout = new LibraryLayout(Collections.emptyList(), 4, categories, recent, 4, false);
        Key first = categories.get(0).key, last = categories.get(2).key;
        assert layout.entry.equals(first);
        assert layout.shortUp.equals(Collections.singletonList(first));
        assert layout.slots.get(recent.get(2).key).index == 10;
        assert move(layout, first, DOWN).node.key.equals(categories.get(1).key);
        assert move(layout, last, DOWN).node.key.equals(recent.get(0).key);
        for (int column = 0; column < 4; column++) {
            Destination result = move(layout, recent.get(column).key, UP);
            assert result.node.key.equals(last) && result.alignToStart;
        }
        assert move(layout, recent.get(8).key, DOWN) == null;
        assert move(layout, recent.get(3).key, RIGHT) == null;
    }

    private static void positionsFollowResponsiveLogicalColumns() {
        List<Item> recent = items(Section.RECENT, "persistent", 8, 12);
        LibraryLayout layout = new LibraryLayout(Collections.emptyList(), 4,
                Collections.emptyList(), recent, 3, false);
        assert move(layout, recent.get(2).key, DOWN).node.key.equals(recent.get(5).key);
        assert move(layout, recent.get(5).key, DOWN).node.key.equals(recent.get(7).key);
        assert move(layout, recent.get(4).key, LEFT).node.key.equals(recent.get(3).key);
        LibraryLayout rtl = new LibraryLayout(Collections.emptyList(), 4,
                Collections.emptyList(), recent, 3, true);
        assert move(rtl, recent.get(1).key, RIGHT).node.key.equals(recent.get(0).key);
        assert move(rtl, recent.get(1).key, LEFT).node.key.equals(recent.get(2).key);
    }

    private static void supportsNativePinsWithoutReplacingTheCategoryExit() {
        List<Item> pins = items(Section.PINS, "pin", 2, 2);
        List<Item> categories = items(Section.CATEGORIES, "category", 2, 4);
        List<Item> recent = items(Section.RECENT, "persistent", 4, 7);
        LibraryLayout layout = new LibraryLayout(pins, 4, categories, recent, 3, false);
        assert layout.entry.equals(pins.get(0).key);
        assert move(layout, pins.get(1).key, DOWN).node.key.equals(categories.get(0).key);
        assert layout.shortUp.contains(categories.get(0).key);
        assert move(layout, categories.get(0).key, UP) == null;
        assert move(layout, categories.get(1).key, DOWN).node.key.equals(recent.get(0).key);
    }

    private static void avoidsNonexistentItems() {
        LibraryLayout empty = new LibraryLayout(Collections.emptyList(), 0,
                Collections.emptyList(), Collections.emptyList(), 0, false);
        assert empty.entry == null && empty.shortUp.isEmpty() && empty.slots.isEmpty();
        List<Item> oldItems = items(Section.RECENT, "persistent", 6, 5);
        LibraryLayout old = new LibraryLayout(Collections.emptyList(), 0, Collections.emptyList(), oldItems, 3, false);
        List<Item> nextItems = new ArrayList<>(oldItems);
        nextItems.remove(1);
        LibraryLayout next = new LibraryLayout(Collections.emptyList(), 0, Collections.emptyList(), nextItems, 3, false);
        assert next.graph.restore(old.graph.cursor(oldItems.get(1).key), group -> null)
                .key.equals(oldItems.get(2).key);
    }

    private static List<Item> items(Section section, String prefix, int count, int start) {
        List<Item> items = new ArrayList<>();
        for (int i = 0; i < count; i++) items.add(new Item(section, prefix + i, start + i));
        return items;
    }

    private static Destination move(LibraryLayout model, Key key, Direction direction) {
        return model.graph.move(key, direction, false, group -> null);
    }
}
