package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;

import java.util.Arrays;
import java.util.Collections;

import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;

public final class LibraryPinEditLayoutTest {
    public static void main(String[] args) {
        layoutOrderAndNativeIndex();
        preserveIdentityAndFallbackAfterRemoval();
        unknownOrEmptyModel();
        System.out.println("LibraryPinEditLayoutTest: 3 scenarios passed");
    }

    private static void layoutOrderAndNativeIndex() {
        LibraryPinEditLayout ltr = layout(false, "a", "b", "c", "d", "e");
        assert ltr.first.equals(key("a"));
        assert ltr.slots.get(key("a")).index == 7;
        assert ltr.slots.get(key("e")).index == 11;
        assert move(ltr, "a", RIGHT).equals(key("b"));
        assert move(ltr, "b", DOWN).equals(key("d"));
        assert ltr.destination(key("e"), RIGHT) == null;
        assert ltr.destination(key("missing"), DOWN) == null;
        assert ltr.slots.get(move(ltr, "b", DOWN)).index == ltr.slots.get(key("d")).index;
        LibraryPinEditLayout rtl = layout(true, "a", "b", "c", "d", "e");
        assert move(rtl, "a", LEFT).equals(key("b"));
        assert move(rtl, "b", DOWN).equals(key("d"));
        assert !rtl.sameLayout(ltr);
    }

    private static void preserveIdentityAndFallbackAfterRemoval() {
        LibraryPinEditLayout before = layout(false, "a", "b", "c", "d");
        LibraryPinEditLayout moved = layout(false, "d", "b", "c", "a");
        assert moved.graph.restore(before.graph.cursor(key("d")), ignored -> null).key.equals(key("d"));
        assert moved.slots.get(key("d")).index == 7;
        assert !before.sameLayout(moved);
        LibraryPinEditLayout removed = layout(false, "a", "c", "d");
        assert removed.graph.restore(before.graph.cursor(key("b")), ignored -> null).key.equals(key("c"));
        LibraryPinEditLayout removedLast = layout(false, "a", "b", "c");
        assert removedLast.graph.restore(before.graph.cursor(key("d")), ignored -> null).key.equals(key("c"));
        assert removedLast.sameLayout(layout(false, "a", "b", "c"));
    }

    private static void unknownOrEmptyModel() {
        LibraryPinEditLayout empty = new LibraryPinEditLayout(Collections.emptyList(), 0, 2, false);
        assert empty.first == null && empty.slots.isEmpty();
        try {
            layout(false, "a", "a");
            throw new AssertionError("Duplicate source pin accepted");
        } catch (IllegalArgumentException expected) {
            assert expected.getMessage().equals("Duplicate native pin");
        }
    }

    private static LibraryPinEditLayout layout(boolean rtl, String... ids) {
        return new LibraryPinEditLayout(Arrays.asList(ids), 7, 2, rtl);
    }

    private static Key key(String id) {
        return new Key(LibraryPinEditLayout.GROUP, id);
    }

    private static Key move(LibraryPinEditLayout layout, String id, Direction direction) {
        return layout.destination(key(id), direction);
    }
}
