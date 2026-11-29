package tv.applemusic.navigation.detail;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;

public final class ArtistNavigationTest {
    private static final Node INFO = node("actions", "info", "INFO");
    private static final Node PLAY = node("actions", "play", "PLAY");
    private static final Node FAVORITE = node("actions", "favorite", "FAVORITE");
    private static final Node TITLE = node("title", "open", "LINK");
    private static final Node ONE = node("songs", "section#one", "MEDIA");
    private static final Node TWO = node("songs", "section#two", "MEDIA");

    public static void main(String[] args) {
        respectsNativeTitleAndTrackOrder();
        skipsMissingOriginalTitleAndActions();
        System.out.println("2 Artist header / Top Songs model scenarios passed");
    }

    private static void respectsNativeTitleAndTrackOrder() {
        Map<Key, Integer> items = new LinkedHashMap<>();
        for (Node action : Arrays.asList(INFO, PLAY, FAVORITE)) items.put(action.key, 0);
        items.put(TITLE.key, 3);
        items.put(ONE.key, 4);
        items.put(TWO.key, 5);
        ArtistNavigation.Layout layout = ArtistNavigation.register("artist", "main", Arrays.asList(INFO, PLAY, FAVORITE),
                TITLE, Arrays.asList(ONE, TWO), items, 7);
        assert layout.entry.equals(PLAY.key);
        assert layout.graph.move(INFO.key, Direction.RIGHT, false, group -> null).node.key.equals(PLAY.key);
        assert layout.graph.move(FAVORITE.key, Direction.DOWN, false, group -> null).node.key.equals(TITLE.key);
        assert layout.graph.move(TITLE.key, Direction.DOWN, false, group -> null).node.key.equals(ONE.key);
        assert layout.graph.move(ONE.key, Direction.DOWN, false, group -> null).node.key.equals(TWO.key);
        assert layout.graph.move(ONE.key, Direction.UP, false, group -> null).node.key.equals(TITLE.key);
        assert layout.graph.move(TWO.key, Direction.DOWN, false, group -> null) == null;
    }

    private static void skipsMissingOriginalTitleAndActions() {
        Map<Key, Integer> items = new LinkedHashMap<>();
        items.put(ONE.key, 2);
        items.put(TWO.key, 3);
        ArtistNavigation.Layout layout = ArtistNavigation.register("artist", "main", Collections.emptyList(), null,
                Arrays.asList(ONE, TWO), items, 4);
        assert layout.entry.equals(ONE.key);
        assert layout.graph.move(ONE.key, Direction.UP, false, group -> null) == null;
        assert layout.graph.move(TWO.key, Direction.UP, false, group -> null).node.key.equals(ONE.key);
    }

    private static Node node(String group, String id, String role) { return new Node(new Key(group, id), role, true); }
}
