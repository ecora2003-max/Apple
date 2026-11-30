package tv.applemusic.navigation;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import tv.applemusic.navigation.input.InputRouter;

public final class NavigationCoreTest {
    private static final NavigationGraph.Key TAB = key("top", "library");
    private static final NavigationGraph.Key SIDE = key("top", "playlist");
    private static final NavigationGraph.Key CATEGORY = key("categories", "films");
    private static final NavigationGraph.Key FIRST = key("grid", "album-1");
    private static final NavigationGraph.Key SECOND = key("grid", "album-2");
    private static final NavigationGraph.Key THIRD = key("grid", "album-3");

    public static void main(String[] args) {
        useDeclaredOrderingAndExplicitEdges();
        skipUnavailableItemsAndPreventWrapping();
        retainStableIdentityAndChooseLogicalFallback();
        returnFromTopToExactContentAcrossGroups();
        routeRemoteInputThroughConfirmedFocus();
        onlyFocusConfirmedNativeBindings();
        resolveRapidInputsBeforeLazyRealization();
        invalidateRequestsAcrossDataAndScopeChanges();
        restoreMatchingRouteAndNestedModalHistory();
        rejectInvalidGraphData();
        System.out.println("NavigationCoreTest: 10 scenarios passed");
    }

    private static void useDeclaredOrderingAndExplicitEdges() {
        NavigationGraph graph = library();
        equal(FIRST, graph.move(CATEGORY, DOWN, false, name -> null).node.key);
        equal(SECOND, graph.move(CATEGORY, DOWN, false, name -> name.equals("grid") ? SECOND : null).node.key);
        NavigationGraph.Destination up = graph.move(FIRST, UP, false, name -> null);
        equal(CATEGORY, up.node.key);
        equal(true, up.alignToStart);
        equal(TAB, graph.move(SECOND, UP, true, name -> SIDE).node.key);
        equal(SIDE, graph.move(TAB, RIGHT, false, name -> null).node.key);
        equal(THIRD, graph.move(SECOND, DOWN, false, name -> null).node.key);
    }

    private static void skipUnavailableItemsAndPreventWrapping() {
        NavigationGraph graph = library();
        equal(SECOND, graph.move(FIRST, RIGHT, false, name -> null).node.key);
        equal(null, graph.move(SECOND, RIGHT, false, name -> null));
        equal(null, graph.move(THIRD, DOWN, false, name -> null));
        equal(null, graph.move(TAB, LEFT, false, name -> null));
        equal(false, graph.hasHold(SIDE, UP, name -> null));
        equal(true, graph.hasHold(FIRST, UP, name -> null));
    }

    private static void retainStableIdentityAndChooseLogicalFallback() {
        NavigationGraph graph = library();
        NavigationGraph.Cursor cursor = graph.cursor(SECOND);
        NavigationGraph updated = new NavigationGraph.Builder("library", "page")
                .group("grid", NavigationGraph.Layout.GRID, Arrays.asList(
                        node(THIRD, true, 0, 0), node(FIRST, true, 0, 1), node(SECOND, false, 1, 0)), null)
                .build();
        equal(THIRD, updated.restore(cursor, name -> null).key);
        equal(FIRST, updated.restore(graph.cursor(FIRST), name -> null).key);
    }

    private static void returnFromTopToExactContentAcrossGroups() {
        FocusController controller = new FocusController(new NavigationHistory());
        TestAdapter adapter = new TestAdapter();
        controller.bind(library(), adapter, null);
        equal(null, adapter.positioned.source);
        controller.move(DOWN, false);
        equal(CATEGORY, adapter.positioned.source);
        equal(false, adapter.positioned.horizontalWithinRow);
        controller.move(RIGHT, false);
        equal(FIRST, adapter.positioned.source);
        equal(true, adapter.positioned.horizontalWithinRow);
        controller.move(UP, true);
        controller.move(RIGHT, false);
        equal(SIDE, controller.confirmedFocus());
        equal(false, adapter.positioned.horizontalWithinRow);
        controller.move(DOWN, false);
        equal(SECOND, controller.confirmedFocus());
        equal(Integer.valueOf(62), adapter.positioned.restoreFrame.scrollOffsets.get("grid"));
    }

    private static void routeRemoteInputThroughConfirmedFocus() {
        FocusController controller = new FocusController(new NavigationHistory());
        TestAdapter adapter = new TestAdapter();
        controller.bind(library(), adapter, null);
        InputRouter router = new InputRouter();
        router.setContext(new InputRouter.Context(
                new InputRouter.Scope(new NavigationInputTarget(controller, null), null), null));
        equal(true, router.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 100));
        equal(FIRST, controller.confirmedFocus());
        router.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 180);
        router.handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 200);
        router.handle(InputRouter.Key.OK, InputRouter.Phase.REPEAT, 600);
        router.handle(InputRouter.Key.OK, InputRouter.Phase.UP, 640);
        equal(1, Collections.frequency(adapter.events, "activate:album-1"));
        equal(false, router.handle(InputRouter.Key.BACK, InputRouter.Phase.DOWN, 650));
        router.handle(InputRouter.Key.UP, InputRouter.Phase.DOWN, 700);
        equal(true, router.onHoldDeadline(router.pendingHold(), 1200));
        equal(TAB, controller.confirmedFocus());
    }

    private static void onlyFocusConfirmedNativeBindings() {
        FocusController controller = new FocusController(new NavigationHistory());
        TestAdapter adapter = new TestAdapter();
        controller.bind(library(), adapter, null);
        equal(Arrays.asList("focus:films", "position:films"), adapter.events);
        adapter.events.clear();
        adapter.deferred = true;
        controller.move(DOWN, false);
        equal(CATEGORY, controller.confirmedFocus());
        equal(FIRST, controller.logicalFocus());
        equal(false, controller.activate());
        equal(Arrays.asList("cancel:films", "focus:album-1", "materialize:album-1"), adapter.events);
        adapter.finish(FIRST, true);
        equal(FIRST, controller.confirmedFocus());
        equal(true, controller.activate());
        equal(Arrays.asList("cancel:films", "focus:album-1", "materialize:album-1",
                "focus:album-1", "position:album-1", "activate:album-1"), adapter.events);
    }

    private static void resolveRapidInputsBeforeLazyRealization() {
        FocusController controller = new FocusController(new NavigationHistory());
        TestAdapter adapter = new TestAdapter();
        controller.bind(library(), adapter, null);
        adapter.deferred = true;
        controller.move(DOWN, false);
        controller.move(RIGHT, false);
        controller.move(DOWN, false);
        adapter.finish(SECOND, true);
        adapter.finish(FIRST, true);
        equal(CATEGORY, controller.confirmedFocus());
        adapter.finish(THIRD, true);
        equal(THIRD, controller.confirmedFocus());
        equal(CATEGORY, adapter.positioned.source);
        equal(false, adapter.positioned.horizontalWithinRow);
        equal(false, adapter.events.contains("position:album-1"));
        equal(false, adapter.events.contains("position:album-2"));
        equal(1, Collections.frequency(adapter.events, "position:album-3"));
    }

    private static void invalidateRequestsAcrossDataAndScopeChanges() {
        FocusController controller = new FocusController(new NavigationHistory());
        TestAdapter old = new TestAdapter();
        controller.bind(library(), old, null);
        old.deferred = true;
        controller.move(DOWN, false);
        NavigationGraph.Key read = key("sheet", "read");
        NavigationGraph modal = single("library", "dialog", read);
        TestAdapter current = new TestAdapter();
        controller.bind(modal, current, null);
        old.finish(FIRST, true);
        equal(read, controller.confirmedFocus());
        equal(false, old.events.contains("position:album-1"));
        controller.adoptNativeFocus("library", "page", FIRST);
        equal(read, controller.confirmedFocus());
        controller.unbind();
        equal(null, controller.confirmedFocus());
        equal(false, controller.activate());
    }

    private static void restoreMatchingRouteAndNestedModalHistory() {
        NavigationGraph library = library();
        NavigationHistory history = new NavigationHistory();
        FocusController controller = new FocusController(history);
        Map<String, Integer> offsets = new HashMap<>();
        offsets.put("grid", 104);
        NavigationHistory.Frame origin = new NavigationHistory.Frame(library, "library", SECOND, offsets);
        offsets.clear();
        history.enterRoute(origin);
        NavigationGraph.Key parent = key("sheet", "sort");
        NavigationGraph.Key child = key("sheet", "check");
        NavigationHistory.Frame second = new NavigationHistory.Frame(single("detail", "parent", parent),
                "library", parent, Collections.emptyMap());
        NavigationHistory.Frame third = new NavigationHistory.Frame(single("detail", "child", child),
                "library", child, Collections.emptyMap());
        history.openModal(second);
        history.openModal(third);
        equal(third, history.back());
        equal(second, history.back());
        TestAdapter adapter = new TestAdapter();
        controller.bind(library, adapter, history.back());
        equal(SECOND, controller.confirmedFocus());
        equal(Integer.valueOf(104), adapter.positioned.restoreFrame.scrollOffsets.get("grid"));
        equal(null, history.back());
    }

    private static void rejectInvalidGraphData() {
        try {
            new NavigationGraph.Builder("route", "scope")
                    .group("grid", NavigationGraph.Layout.GRID,
                            Arrays.asList(node(FIRST, true, 0, 0), node(SECOND, true, 0, 0)), FIRST);
            throw new AssertionError("Accepted duplicate cell");
        } catch (IllegalArgumentException expected) {
            equal("Duplicate layout cell", expected.getMessage());
        }
        try {
            new NavigationGraph.Builder("route", "scope").edge(TAB, DOWN, NavigationGraph.Edge.to(FIRST)).build();
            throw new AssertionError("Accepted edge from invalid node");
        } catch (IllegalArgumentException expected) {
            equal("Unknown edge origin", expected.getMessage());
        }
    }

    private static NavigationGraph library() {
        return new NavigationGraph.Builder("library", "page")
                .group("top", NavigationGraph.Layout.HORIZONTAL,
                        Arrays.asList(node(TAB, true), node(SIDE, true)), TAB)
                .group("categories", NavigationGraph.Layout.VERTICAL, Collections.singletonList(node(CATEGORY, true)),
                        CATEGORY)
                .group("grid", NavigationGraph.Layout.GRID, Arrays.asList(node(FIRST, true, 0, 0),
                        node(key("grid", "placeholder"), false, 0, 1),
                        node(SECOND, true, 0, 2), node(THIRD, true, 1, 0)), FIRST)
                .entryGroup("categories")
                .rememberZone("main-content", Arrays.asList("categories", "grid"))
                .boundary("top", DOWN, NavigationGraph.Edge.returnTo("main-content", "categories"))
                .boundary("categories", DOWN, NavigationGraph.Edge.enter("grid"))
                .boundary("grid", UP, NavigationGraph.Edge.toStart(CATEGORY))
                .held("grid", UP, NavigationGraph.Edge.to(TAB))
                .build();
    }

    private static NavigationGraph single(String route, String scope, NavigationGraph.Key key) {
        return new NavigationGraph.Builder(route, scope)
                .group(key.group, NavigationGraph.Layout.VERTICAL, Collections.singletonList(node(key, true)), key)
                .build();
    }

    private static NavigationGraph.Key key(String group, String item) {
        return new NavigationGraph.Key(group, item);
    }

    private static NavigationGraph.Node node(NavigationGraph.Key key, boolean available) {
        return node(key, available, 0, 0);
    }

    private static NavigationGraph.Node node(NavigationGraph.Key key, boolean available, int row, int column) {
        return new NavigationGraph.Node(key, "test", available, row, column);
    }

    private static void equal(Object expected, Object value) {
        if (!Objects.equals(expected, value)) {
            throw new AssertionError("Expected " + expected + " but received " + value);
        }
    }

    private static final class TestAdapter implements FocusController.Adapter {
        final List<String> events = new ArrayList<>();
        final Map<NavigationGraph.Key, Consumer<Boolean>> pending = new HashMap<>();
        final List<NavigationGraph.Key> ready = new ArrayList<>();
        boolean deferred;
        FocusController.Request positioned;

        @Override
        public FocusController.FocusResult tryFocus(FocusController.Request request) {
            events.add("focus:" + request.target.key.item);
            return deferred && !ready.contains(request.target.key)
                    ? FocusController.FocusResult.NOT_REALIZED : FocusController.FocusResult.CONFIRMED;
        }

        @Override
        public void materialize(FocusController.Request request, Consumer<Boolean> completion) {
            events.add("materialize:" + request.target.key.item);
            pending.put(request.target.key, completion);
        }

        void finish(NavigationGraph.Key key, boolean success) {
            if (success) {
                ready.add(key);
            }
            pending.remove(key).accept(success);
        }

        @Override
        public void position(FocusController.Request request) {
            events.add("position:" + request.target.key.item);
            positioned = request;
        }

        @Override
        public void cancel(FocusController.Request request) {
            events.add("cancel:" + request.target.key.item);
            equal(true, request.isCancelled());
        }

        @Override
        public boolean activate(NavigationGraph.Node node) {
            events.add("activate:" + node.key.item);
            return true;
        }

        @Override
        public Map<String, Integer> captureScrollOffsets() {
            return Collections.singletonMap("grid", 62);
        }

        @Override
        public void targetUnavailable(FocusController.Request request) {
            events.add("unavailable:" + request.target.key.item);
        }
    }
}
