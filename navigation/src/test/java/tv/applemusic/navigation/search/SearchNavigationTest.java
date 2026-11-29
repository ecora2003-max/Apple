package tv.applemusic.navigation.search;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Builder;
import tv.applemusic.navigation.NavigationGraph.Destination;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.toolbar.ToolbarRegistration;
import tv.applemusic.navigation.toolbar.TopToolbar;
import tv.applemusic.navigation.toolbar.TopToolbar.Action;
import tv.applemusic.navigation.toolbar.TopToolbar.ActionRole;
import tv.applemusic.navigation.toolbar.TopToolbar.Control;
import tv.applemusic.navigation.toolbar.TopToolbar.Surface;
import tv.applemusic.navigation.toolbar.TopToolbar.Tab;

public final class SearchNavigationTest {
    private static final Function<String, Key> NO_HISTORY = group -> null;
    private static final Node FIELD = node("header", "search-entry", "overview-field");
    private static final Node INPUT = node("input-header", "input", "text-field");
    private static final Node EMBEDDED_BACK = node("input-header", "back", "embedded-back");
    private static final Node TOP = node("top", "tab-search", "tab");
    private static final Node MORE = node("top", "overflow", "overflow");
    private static final Node PLAYER = node("player", "playPause", "player");
    private static final Node GENRE_A = cell("genre:3", 0, 0);
    private static final Node GENRE_B = cell("genre:7", 0, 1);
    private static final Node GENRE_C = cell("genre:2", 1, 0);
    private static final Node GENRE_D = cell("genre:9", 1, 1);
    private static final Node CLEAR = node("history-header", "clear", "clear");
    private static final Node A = node("recent", "query:8", "recent-query");
    private static final Node B = node("recent", "query:1", "recent-query");
    private static final Node C = node("recent", "query:3", "recent-query");
    private static final Node D = node("recent", "query:2", "recent-query");
    private static final Node OPTIONS = node("recent-actions", "query:3/overflow", "row-options");

    public static void main(String[] args) {
        searchTabAndEverySideActionUseTheirOwnDownEdge();
        followsTheGridModelAndExplicitScopeBoundaries();
        respectsAnEmptyGridAndMissingPlayer();
        walksTheRecentTitlesBeforeClearAndField();
        skipsAnUnavailableClearAndRestoresFieldAfterRemoval();
        contextActionsRemainInTheirNativeRowOrder();
        System.out.println("P4 search fixtures passed (6 scenarios, no native UI).");
    }

    private static void searchTabAndEverySideActionUseTheirOwnDownEdge() {
        NavigationGraph graph = overview(Arrays.asList(GENRE_A, GENRE_B, GENRE_C, GENRE_D), true);
        Function<String, Key> previous = group -> group.equals("genres") ? GENRE_D.key : null;
        move(FIELD, graph, TOP, DOWN, false, previous);
        move(TOP, graph, FIELD, UP);
        move(GENRE_A, graph, FIELD, DOWN);
        move(GENRE_D, graph, FIELD, DOWN, false, previous);
        move(MORE, graph, TOP, RIGHT);
        move(GENRE_D, graph, MORE, DOWN, false, previous);
    }

    private static void followsTheGridModelAndExplicitScopeBoundaries() {
        NavigationGraph graph = overview(Arrays.asList(GENRE_A, GENRE_B, GENRE_C, GENRE_D), true);
        move(GENRE_D, graph, GENRE_B, DOWN);
        move(GENRE_B, graph, GENRE_D, UP);
        move(FIELD, graph, GENRE_B, UP);
        move(FIELD, graph, GENRE_D, UP, true, NO_HISTORY);
        move(GENRE_C, graph, GENRE_D, LEFT);
        move(null, graph, GENRE_D, RIGHT);
        move(null, graph, GENRE_D, DOWN);
        move(PLAYER, graph, GENRE_D, DOWN, true, NO_HISTORY);
    }

    private static void respectsAnEmptyGridAndMissingPlayer() {
        NavigationGraph empty = overview(Collections.emptyList(), false);
        move(FIELD, empty, TOP, DOWN);
        move(null, empty, FIELD, DOWN);

        NavigationGraph noPlayer = overview(Arrays.asList(GENRE_A, GENRE_D), false);
        move(GENRE_D, noPlayer, GENRE_A, DOWN);
        move(null, noPlayer, GENRE_D, DOWN, true, NO_HISTORY);
        check(!noPlayer.hasHold(GENRE_D.key, DOWN, NO_HISTORY));
    }

    private static void walksTheRecentTitlesBeforeClearAndField() {
        NavigationGraph graph = recent(CLEAR, Arrays.asList(A, B, C, D), Collections.emptyMap());
        target(INPUT, graph.entry(NO_HISTORY));
        move(EMBEDDED_BACK, graph, INPUT, LEFT);
        move(INPUT, graph, EMBEDDED_BACK, RIGHT);
        move(CLEAR, graph, EMBEDDED_BACK, DOWN);
        move(CLEAR, graph, INPUT, DOWN);
        move(A, graph, CLEAR, DOWN);
        move(C, graph, D, UP);
        move(B, graph, C, UP);
        move(A, graph, B, UP);
        move(CLEAR, graph, A, UP);
        move(INPUT, graph, CLEAR, UP);
        move(TOP, graph, INPUT, UP);
        for (Node row : Arrays.asList(A, B, C, D)) {
            check(!graph.hasHold(row.key, UP, NO_HISTORY));
            move(null, graph, row, UP, true, NO_HISTORY);
        }
    }

    private static void skipsAnUnavailableClearAndRestoresFieldAfterRemoval() {
        Node disabledClear = new Node(CLEAR.key, CLEAR.role, false);
        NavigationGraph noClear = recent(disabledClear, Arrays.asList(A, B, C), Collections.emptyMap());
        move(A, noClear, INPUT, DOWN, false, group -> C.key);
        move(INPUT, noClear, A, UP);

        NavigationGraph.Cursor savedTitle = noClear.cursor(B.key);
        NavigationGraph empty = recent(null, Collections.emptyList(), Collections.emptyMap());
        target(INPUT, empty.restore(savedTitle, NO_HISTORY));
        move(null, empty, INPUT, DOWN);
        move(TOP, empty, INPUT, UP);
    }

    private static void contextActionsRemainInTheirNativeRowOrder() {
        Node unavailableB = new Node(B.key, B.role, false);
        NavigationGraph graph = recent(CLEAR, Arrays.asList(A, unavailableB, C, D),
                Collections.singletonMap(C.key, OPTIONS));
        move(C, graph, A, DOWN);
        move(OPTIONS, graph, C, RIGHT);
        move(C, graph, OPTIONS, LEFT);
        move(D, graph, OPTIONS, DOWN);
        move(A, graph, OPTIONS, UP);
        move(null, graph, A, RIGHT);
        check(!graph.hasHold(OPTIONS.key, UP, NO_HISTORY));
    }

    private static NavigationGraph overview(List<Node> genres, boolean withPlayer) {
        Builder graph = new Builder("search-overview", "main");
        Map<Tab, Control> tabs = new EnumMap<>(Tab.class);
        tabs.put(Tab.SEARCH, control(TOP.key.item));
        Action overflow = new Action(control(MORE.key.item), ActionRole.OVERFLOW_TRIGGER,
                Surface.SHARED_TOOLBAR);
        TopToolbar toolbar = TopToolbar.shared(Surface.SHARED_TOOLBAR, Tab.SEARCH, null, tabs,
                Collections.singletonList(overflow)).get();
        Edge restore = genres.isEmpty() ? Edge.to(FIELD.key) : Edge.enter("genres");
        Key active = ToolbarRegistration.registerShared(graph, TOP.key.group, toolbar, restore,
                FIELD.key).get();
        if (withPlayer) {
            graph.group(PLAYER.key.group, Layout.HORIZONTAL, Collections.singletonList(PLAYER), PLAYER.key);
        }
        SearchNavigation.registerOverview(graph, FIELD, genres, Edge.to(active),
                withPlayer ? Edge.to(PLAYER.key) : null);
        return graph.build();
    }

    private static NavigationGraph recent(Node clear, List<Node> rows, Map<Key, Node> actions) {
        Builder graph = new Builder("search-history", "input-ready");
        graph.group(TOP.key.group, Layout.HORIZONTAL, Collections.singletonList(TOP), TOP.key);
        graph.boundary(TOP.key.group, DOWN, Edge.to(INPUT.key));
        SearchNavigation.registerRecent(graph, INPUT, EMBEDDED_BACK, clear, rows, actions, Edge.to(TOP.key));
        return graph.build();
    }

    private static Control control(String id) {
        return new Control(id, true, true, true);
    }

    private static Node node(String group, String id, String role) {
        return new Node(new Key(group, id), role, true);
    }

    private static Node cell(String id, int row, int column) {
        return new Node(new Key("genres", id), "genre", true, row, column);
    }

    private static void move(Node expected, NavigationGraph graph, Node from, Direction direction) {
        move(expected, graph, from, direction, false, NO_HISTORY);
    }

    private static void move(Node expected, NavigationGraph graph, Node from, Direction direction,
            boolean held, Function<String, Key> remembered) {
        Destination move = graph.move(from.key, direction, held, remembered);
        target(expected, move == null ? null : move.node);
    }

    private static void target(Node expected, Node actual) {
        if (expected == null ? actual != null : actual == null || !expected.key.equals(actual.key)) {
            throw new AssertionError("Expected " + (expected == null ? null : expected.key)
                    + ", got " + (actual == null ? null : actual.key));
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError("Unexpected hold reservation");
        }
    }
}
