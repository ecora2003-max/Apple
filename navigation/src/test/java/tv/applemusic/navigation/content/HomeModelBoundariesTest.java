package tv.applemusic.navigation.content;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.content.ContentSections.Block;
import tv.applemusic.navigation.input.InputRouter;

public final class HomeModelBoundariesTest {
    private static final Node TOP = node("tabs", "home");
    private static final Node PLAYER = node("player", "mini");
    private static final Node ROW_A = node("upper", "a");
    private static final Node ROW_C1 = node("lower", "c1");
    private static final Node ROW_C2 = node("lower", "c2");
    private static final Node ROW_D = node("next", "d");
    private static final Node TITLE = node("shelf-title", "open");
    private static final Node CARD_A = node("cards", "a");
    private static final Node CARD_C = node("cards", "c");
    private static final Node CARD_D = node("cards", "d");

    public static void main(String[] args) {
        verticalGapsStopBothAdjacentSections();
        horizontalGapsStopBothAdjacentCards();
        heldDirectionsAndModelRebuildPreserveTheirContracts();
        System.out.println("HomeModelBoundariesTest: 3 original-slot boundary scenarios passed");
    }

    private static void verticalGapsStopBothAdjacentSections() {
        NavigationGraph gap = vertical(true);
        check(target(gap, ROW_A, Direction.DOWN, false) == null, "Down skips over an unbound row");
        for (Node card : Arrays.asList(ROW_C1, ROW_C2)) {
            check(target(gap, card, Direction.UP, false) == null, "Up skips over an unbound row from a sibling card");
            check(target(gap, card, Direction.DOWN, false) == ROW_D, "known next section was disconnected");
        }
        check(target(gap, ROW_A, Direction.UP, false) == TOP, "natural top exit was blocked");
        NavigationGraph staticTitle = vertical(false);
        check(target(staticTitle, ROW_A, Direction.DOWN, false) == ROW_C1, "proven static row became a barrier");
        check(target(staticTitle, ROW_C2, Direction.UP, false) == ROW_A, "static row breaks the reverse move");

        NavigationGraph.Builder edge = frame();
        edge.group(ROW_A.key.group, Layout.EXPLICIT, only(ROW_A), ROW_A.key);
        edge.boundary(ROW_A.key.group, Direction.UP, Edge.to(TOP.key));
        HomeModelBoundaries.stopAtGaps(Arrays.asList(null, only(ROW_A), null), Direction.UP, Direction.DOWN,
                (key, direction) -> edge.edge(key, direction, Edge.stop()));
        check(target(edge.build(), ROW_A, Direction.UP, false) == null,
                "an unsupported first row became a short exit to the toolbar");
    }

    private static void horizontalGapsStopBothAdjacentCards() {
        NavigationGraph gap = horizontal(true);
        check(target(gap, CARD_A, Direction.RIGHT, false) == null, "Right skips over an unbound card");
        check(target(gap, CARD_C, Direction.LEFT, false) == null, "Left skips over an unbound card");
        check(target(gap, CARD_C, Direction.RIGHT, false) == CARD_D, "known adjacent card was disconnected");
        check(target(gap, CARD_A, Direction.UP, false) == TITLE, "native title is no longer a separate target");
        check(target(gap, TITLE, Direction.DOWN, false) == CARD_A, "native title no longer enters the shelf");
        check(target(horizontal(false), CARD_A, Direction.RIGHT, false) == CARD_C, "removed card gap stayed blocked");

        BoundNavigationSession session = new BoundNavigationSession();
        ConfirmingAdapter adapter = new ConfirmingAdapter();
        BoundNavigationSession.Scope scope = session.enter(gap, adapter, null, null, null);
        check(CARD_A.key.equals(session.focus().confirmedFocus()), "shelf must enter on its first real card");
        InputRouter router = session.router();
        check(router.handle(InputRouter.Key.RIGHT, InputRouter.Phase.DOWN, 100), "unbound direction leaked on down");
        check(router.handle(InputRouter.Key.RIGHT, InputRouter.Phase.REPEAT, 800), "unbound direction leaked on repeat");
        check(router.handle(InputRouter.Key.RIGHT, InputRouter.Phase.UP, 850), "unbound direction leaked on release");
        check(CARD_A.key.equals(session.focus().confirmedFocus()), "horizontal repeat crossed the gap");
        check(session.update(scope, horizontal(false)), "horizontal gap removal was rejected");
        shortPress(router, InputRouter.Key.RIGHT, 1_000);
        check(CARD_C.key.equals(session.focus().confirmedFocus()), "horizontal gap removal did not reconnect known cards");
        check(session.update(scope, horizontal(true)), "horizontal gap insertion was rejected");
        shortPress(router, InputRouter.Key.LEFT, 1_100);
        check(CARD_C.key.equals(session.focus().confirmedFocus()), "horizontal gap insertion reused a stale edge");
    }

    private static void heldDirectionsAndModelRebuildPreserveTheirContracts() {
        BoundNavigationSession session = new BoundNavigationSession();
        ConfirmingAdapter adapter = new ConfirmingAdapter();
        BoundNavigationSession.Scope scope = session.enter(vertical(true), adapter, null, null, null);
        InputRouter router = session.router();
        shortPress(router, InputRouter.Key.DOWN, 0);
        check(ROW_A.key.equals(session.focus().confirmedFocus()), "short down jumped over the unknown model");
        heldPress(router, InputRouter.Key.DOWN, 100);
        check(PLAYER.key.equals(session.focus().confirmedFocus()), "held Down no longer reaches the player");

        session.focus().adoptNativeFocus("home", "content", ROW_C1.key);
        shortPress(router, InputRouter.Key.UP, 1_000);
        check(ROW_C1.key.equals(session.focus().confirmedFocus()), "short up jumped over the unknown model");
        heldPress(router, InputRouter.Key.UP, 1_100);
        check(TOP.key.equals(session.focus().confirmedFocus()), "held Up no longer reaches the toolbar");

        session.focus().adoptNativeFocus("home", "content", ROW_A.key);
        check(session.update(scope, vertical(false)), "same-scope rebuild was rejected");
        check(ROW_A.key.equals(session.focus().confirmedFocus()), "same known key lost focus across rebuild");
        shortPress(router, InputRouter.Key.DOWN, 2_000);
        check(ROW_C1.key.equals(session.focus().confirmedFocus()), "now-transparent intervening row still blocks");
        check(session.update(scope, vertical(true)), "reinstating the original gap was rejected");
        shortPress(router, InputRouter.Key.UP, 2_100);
        check(ROW_C1.key.equals(session.focus().confirmedFocus()), "rebuilt gap did not restore its short boundary");
        check(router.handle(InputRouter.Key.UP, InputRouter.Phase.DOWN, 2_200), "pre-update press was not owned");
        InputRouter.HoldDeadline old = router.pendingHold();
        check(session.update(scope, vertical(false)), "updating an owned sequence failed");
        check(!router.onHoldDeadline(old, 2_900), "a stale held sequence acted on the new model");
        check(router.handle(InputRouter.Key.UP, InputRouter.Phase.UP, 2_950), "old release leaked after rebuild");
        check(ROW_C1.key.equals(session.focus().confirmedFocus()), "an old release moved focus after rebuild");
    }

    private static NavigationGraph vertical(boolean gap) {
        NavigationGraph.Builder graph = frame();
        List<Node> lower = Arrays.asList(ROW_C1, ROW_C2);
        List<Block> blocks = Arrays.asList(Block.content(Layout.EXPLICIT, only(ROW_A)),
                Block.shelf("lower-shelf", null, Layout.HORIZONTAL, lower), Block.content(Layout.EXPLICIT, only(ROW_D)));
        List<List<Node>> rows = Arrays.asList(only(ROW_A), Collections.emptyList(),
                gap ? null : Collections.emptyList(), lower, only(ROW_D));
        HomeModelBoundaries.stopAtGaps(rows, Direction.UP, Direction.DOWN,
                (key, direction) -> graph.edge(key, direction, Edge.stop()));
        MainContentNavigation.registerFeed(graph, "main-zone", null, blocks, TOP.key, Edge.to(PLAYER.key));
        return graph.build();
    }

    private static NavigationGraph horizontal(boolean gap) {
        NavigationGraph.Builder graph = frame();
        List<List<Node>> slots = new ArrayList<>();
        slots.add(only(CARD_A));
        if (gap) slots.add(null);
        slots.add(only(CARD_C));
        slots.add(only(CARD_D));
        HomeModelBoundaries.stopAtGaps(slots, Direction.LEFT, Direction.RIGHT,
                (key, direction) -> graph.edge(key, direction, Edge.stop()));
        Block shelf = Block.shelf("native-shelf", TITLE, Layout.HORIZONTAL, Arrays.asList(CARD_A, CARD_C, CARD_D));
        MainContentNavigation.registerFeed(graph, "main-zone", null, Collections.singletonList(shelf), TOP.key, Edge.to(PLAYER.key));
        return graph.build();
    }

    private static List<Node> only(Node node) { return Collections.singletonList(node); }
    private static Node node(String group, String key) { return new Node(new Key(group, key), "action", true); }
    private static NavigationGraph.Builder frame() {
        return new NavigationGraph.Builder("home", "content")
                .group(TOP.key.group, Layout.EXPLICIT, only(TOP), TOP.key)
                .group(PLAYER.key.group, Layout.EXPLICIT, only(PLAYER), PLAYER.key);
    }
    private static Node target(NavigationGraph graph, Node from, Direction direction, boolean held) {
        NavigationGraph.Destination destination = graph.move(from.key, direction, held, unused -> null);
        return destination == null ? null : destination.node;
    }
    private static void shortPress(InputRouter router, InputRouter.Key key, long start) {
        check(router.handle(key, InputRouter.Phase.DOWN, start), "short Down event leaked to the host");
        check(router.handle(key, InputRouter.Phase.UP, start + 40), "short release leaked to the host");
    }
    private static void heldPress(InputRouter router, InputRouter.Key key, long start) {
        check(router.handle(key, InputRouter.Phase.DOWN, start), "held direction leaked on down");
        check(router.handle(key, InputRouter.Phase.REPEAT, start + 600), "held direction leaked on repeat");
        check(router.handle(key, InputRouter.Phase.UP, start + 650), "held direction leaked on release");
    }
    private static void check(boolean result, String message) { if (!result) throw new AssertionError(message); }

    private static final class ConfirmingAdapter implements FocusController.Adapter {
        @Override public FocusController.FocusResult tryFocus(FocusController.Request request) {
            return FocusController.FocusResult.CONFIRMED;
        }
        @Override public void materialize(FocusController.Request request, Consumer<Boolean> completion) {
            throw new AssertionError("No unbound slot may be materialized");
        }
        @Override public void position(FocusController.Request request) {}
        @Override public void cancel(FocusController.Request request) {}
        @Override public boolean activate(Node node) { throw new AssertionError("A direction activated a native action"); }
        @Override public void targetUnavailable(FocusController.Request request) {
            throw new AssertionError("A direction targeted an unbound slot");
        }
    }
}
