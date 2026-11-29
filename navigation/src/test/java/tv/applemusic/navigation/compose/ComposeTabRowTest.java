package tv.applemusic.navigation.compose;

import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.compose.ComposeTabRow.LEADING;
import static tv.applemusic.navigation.compose.ComposeTabRow.LIBRARY_EDIT_DONE;
import static tv.applemusic.navigation.compose.ComposeTabRow.MENU;
import static tv.applemusic.navigation.compose.ComposeTabRow.NEW_PLAYLIST;
import static tv.applemusic.navigation.compose.ComposeTabRow.OVERFLOW;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import tv.applemusic.navigation.NavigationGraph;

public final class ComposeTabRowTest {
    public static void main(String[] args) {
        String home = "tab:HOME";
        String radio = "tab:RADIO";
        String library = "tab:LIBRARY";
        String search = "tab:SEARCH";
        List<String> nativeCenter = Arrays.asList(MENU, home, radio, library, search);
        List<String> sideButtons = ComposeTabRow.order(true, nativeCenter,
                Arrays.asList(NEW_PLAYLIST, "side:disabled"), true);
        NavigationGraph graph = new ComposeTabRow(sideButtons,
                new HashSet<>(Arrays.asList(LEADING, MENU, home, library, search, NEW_PLAYLIST, OVERFLOW)),
                library).graph();
        check(graph.entry(group -> null).key.equals(ComposeTabRow.key(library)));
        check(move(graph, MENU, LEFT).equals(LEADING));
        check(move(graph, LEADING, RIGHT).equals(MENU));
        check(move(graph, home, RIGHT).equals(library));
        check(move(graph, search, RIGHT).equals(NEW_PLAYLIST));
        check(move(graph, NEW_PLAYLIST, RIGHT).equals(OVERFLOW));
        check(move(graph, OVERFLOW, LEFT).equals(NEW_PLAYLIST));
        check(graph.move(ComposeTabRow.key(LEADING), LEFT, false, group -> null) == null);
        check(graph.move(ComposeTabRow.key(OVERFLOW), RIGHT, false, group -> null) == null);

        List<String> narrow = ComposeTabRow.order(false, nativeCenter, Collections.emptyList(), true);
        check(narrow.equals(Arrays.asList(MENU, home, radio, library, search, OVERFLOW)));
        NavigationGraph narrowGraph = new ComposeTabRow(narrow, new HashSet<>(narrow), search).graph();
        check(move(narrowGraph, search, RIGHT).equals(OVERFLOW));
        check(narrowGraph.entry(group -> null).key.equals(ComposeTabRow.key(search)));
        List<String> edit = ComposeTabRow.order(false, nativeCenter, Collections.singletonList(LIBRARY_EDIT_DONE), false);
        NavigationGraph editGraph = new ComposeTabRow(edit, new HashSet<>(edit), library).graph();
        check(move(editGraph, search, RIGHT).equals(LIBRARY_EDIT_DONE));
        check(move(editGraph, LIBRARY_EDIT_DONE, LEFT).equals(search));
        check(editGraph.available(ComposeTabRow.key(NEW_PLAYLIST)) == null);
        check(editGraph.entry(group -> null).key.equals(ComposeTabRow.key(library)));
        Map<String, Double> centers = ComposeTabRow.sideCenters(0, 1200, 400, 800, 16, 44,
                LEADING, Arrays.asList(NEW_PLAYLIST, OVERFLOW));
        check(centers.get(LEADING) == 362);
        check(centers.get(NEW_PLAYLIST) == 838);
        check(centers.get(OVERFLOW) == 898);
        check(ComposeTabRow.sideCenters(370, 880, 400, 800, 16, 44,
                LEADING, Arrays.asList(NEW_PLAYLIST, OVERFLOW)).isEmpty());
        System.out.println("Compose native toolbar: 20 assertions passed");
    }

    private static String move(NavigationGraph graph, String id, NavigationGraph.Direction direction) {
        return graph.move(ComposeTabRow.key(id), direction, false, group -> null).node.key.item;
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("Native Compose tab row");
    }
}
