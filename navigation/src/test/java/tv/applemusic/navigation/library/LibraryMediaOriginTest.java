package tv.applemusic.navigation.library;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory.Frame;
import tv.applemusic.navigation.library.LibraryLayout.Item;
import tv.applemusic.navigation.library.LibraryLayout.Section;

public final class LibraryMediaOriginTest {
    public static void main(String[] args) {
        Object fragment = new Object(), window = new Object();
        LibraryMediaOrigin state = new LibraryMediaOrigin(fragment, window);
        LibraryLayout old = layout(3, "a","b","c","d");
        Key target = new Key(Section.RECENT.group, "c");
        Frame frame = new Frame(old.graph, "library", target, Collections.singletonMap(LibraryLayout.GRID, 74));
        state.capture(fragment, window, target, frame, old, 3, 74, 3, 1200, 800);
        assert state.point.ready(fragment, window, k -> true) == null; // focus alone never requests Back
        state.point.obscured(fragment, window);
        assert state.point.ready(new Object(), window, k -> true) == null;
        assert state.point.ready(fragment, new Object(), k -> true) == null;
        LibraryLayout shifted = layout(7, "a","b","c","d");
        assert state.point.ready(fragment, window, k -> shifted.graph.available(k) != null) == frame;
        assert shifted.graph.restore(frame.focus, g -> null).key.equals(target);
        assert state.viewportIndex(frame, target, shifted, 3, 1200, 800) == 7;
        assert state.viewportOffset() == 74;
        assert state.viewportIndex(frame, target, shifted, 2, 1200, 800) == -1;
        LibraryLayout moved = layout(3, "c","a","b","d");
        assert moved.graph.restore(frame.focus, g -> null).key.equals(target);
        assert state.viewportIndex(frame, target, moved, 3, 1200, 800) == -1;
        LibraryLayout removed = layout(3, "a","b","d");
        Key next = removed.graph.restore(frame.focus, g -> null).key;
        assert "d".equals(next.item);
        assert state.viewportIndex(frame, next, removed, 3, 1200, 800) == -1;
        state.point.restored(frame);
        assert state.point.ready(fragment, window, k -> true) == null;
        System.out.println("LibraryMediaOriginTest: exact stable key, viewport, reorder, removal and window checks passed");
    }

    private static LibraryLayout layout(int start, String... ids) {
        List<Item> recent = new ArrayList<>();
        for (String id : ids) recent.add(new Item(Section.RECENT, id, start++));
        return new LibraryLayout(Collections.emptyList(), 3, Collections.emptyList(), recent, 3, false);
    }
}
