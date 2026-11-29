package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;

public final class PlaylistChoiceLayoutTest {
    public static void main(String[] args) {
        Node search = new Node(new Key("search", "field"), "TEXT_FIELD", true);
        Node create = new Node(new Key("choices", "new"), "ACTION", true);
        Node recent = new Node(new Key("choices", "recent:10"), "ACTION", true);
        Node playlist = new Node(new Key("choices", "all:10"), "ACTION", true);
        NavigationGraph page = graph(search, Arrays.asList(create, recent, playlist));
        assert page.entry(ignored -> null).key.equals(create.key);
        assert move(page, create, UP, null).equals(search.key);
        assert move(page, search, DOWN, recent.key).equals(recent.key);
        assert move(page, recent, DOWN, null).equals(playlist.key);
        assert page.move(playlist.key, DOWN, false, ignored -> null) == null;
        assert graph(null, Arrays.asList(create, playlist)).move(create.key, UP, false, ignored -> null) == null;
        assert graph(search, Collections.emptyList()).entry(ignored -> null).key.equals(search.key);
        System.out.println("PlaylistChoiceLayoutTest: 3 native group scenarios passed");
    }

    private static NavigationGraph graph(Node search, List<Node> choices) {
        NavigationGraph.Builder builder = new NavigationGraph.Builder("select-playlist", "content");
        PlaylistChoiceLayout.register(builder, search, choices);
        return builder.build();
    }

    private static Key move(NavigationGraph graph, Node from, Direction direction, Key remembered) {
        return graph.move(from.key, direction, false, group -> remembered).node.key;
    }
}
