package tv.applemusic.navigation.library;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.FocusController.Request;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.NavigationInputTarget;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.library.LibraryLayout.Item;
import tv.applemusic.navigation.library.LibraryLayout.Section;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.position.PositionPlanner.AxisSnapshot;
import tv.applemusic.navigation.position.PositionPlanner.Span;

public final class LibraryGridPositionTest {
    private static final AxisSnapshot AXIS = new AxisSnapshot(new Span(0, 1000), -1000, 2000, 50);
    private static final Span CARD = new Span(500, 650);
    private static final Span ARTWORK = new Span(500, 600);

    public static void main(String[] args) throws Exception {
        exactNativeNodeAndSynchronousOwnership();
        for (int count : new int[]{1, 3, 5}) categoriesAndHorizontalInputs(count);
        materializationAndInvalidation();
        System.out.println("LibraryGridPositionTest: native focus-scroll ownership, key dispatch, materialization and category viewport passed");
    }

    private static void exactNativeNodeAndSynchronousOwnership() throws Exception {
        PinnedLibraryFocusNode nodes = new PinnedLibraryFocusNode(Node.class, Vector.class, Requester.class,
                RequesterNode.class, Clickable.class);
        Requester requester = new Requester();
        RequesterNode binding = new RequesterNode();
        binding.L = requester;
        requester.a.a = new Object[]{binding, null};
        Node decoration = new Node();
        Clickable clicked = new Clickable();
        Node gaining = new Node();
        Node other = new Node();
        binding.f = decoration;
        decoration.f = clicked;
        clicked.Z = gaining;
        clicked.c = gaining.c = 1024;
        assert nodes.matches(requester, gaining) && !nodes.matches(requester, other);
        decoration.c = 1024;
        assert !nodes.matches(requester, gaining);
        decoration.c = 0;
        decoration.f = gaining;
        assert nodes.matches(requester, gaining); // Standalone pin focusable.
        requester.a.c = 2;
        assert !nodes.matches(requester, gaining);
        requester.a.c = 1;
        binding.H = false;
        assert !nodes.matches(requester, gaining);
        binding.H = true;
        binding.L = new Requester();
        assert !nodes.matches(requester, gaining);

        boolean[] live = {true};
        assert !LibraryFocusScroll.owns(gaining);
        LibraryFocusScroll.requesting(node -> live[0] && node == gaining, () -> {
            assert !LibraryFocusScroll.owns(other);
            LibraryFocusScroll.requesting(node -> node == other, () -> {
                assert !LibraryFocusScroll.owns(gaining);
                assert LibraryFocusScroll.owns(other);
            });
            live[0] = false;
            assert !LibraryFocusScroll.owns(gaining); // Detach, cancellation, touch or another window.
            live[0] = true;
            assert LibraryFocusScroll.owns(gaining) && !LibraryFocusScroll.owns(gaining);
        });
        assert !LibraryFocusScroll.owns(gaining);
        try { LibraryFocusScroll.requesting(node -> true, () -> { throw new IllegalStateException(); }); }
        catch (IllegalStateException expected) { assert !LibraryFocusScroll.owns(gaining); }
    }

    private static void categoriesAndHorizontalInputs(int count) throws ReflectiveOperationException {
        Fixture fixture = new Fixture(count);
        for (int i = 0; i < count; i++) {
            if (i > 0) fixture.press(InputRouter.Key.DOWN);
            assert fixture.request.target.key.equals(fixture.categories.get(i).key);
            assert LibraryGridPosition.placement(fixture.request, Section.CATEGORIES, AXIS, CARD, null, 1) == 50;
        }
        fixture.press(InputRouter.Key.DOWN);
        assert fixture.request.target.key.equals(fixture.recent.get(0).key);
        assert LibraryGridPosition.placement(fixture.request, Section.RECENT, AXIS, CARD, ARTWORK, 1.07) == 100;
        fixture.position.capture(fixture.request, fixture, 1920, 1080);
        fixture.first = 8;
        fixture.offset = 90;
        fixture.position.capture(fixture.request, fixture, 1920, 1080); // Cannot replace the origin after a jump.
        int requests = fixture.requests;
        fixture.press(InputRouter.Key.RIGHT);
        assert fixture.requests == requests + 1 && fixture.request.direction == NavigationGraph.Direction.RIGHT;
        assert fixture.request.target.key.equals(fixture.recent.get(1).key);
        // Stock O.v$a's TV pivot and the U23 companion disagree on this fully visible same-row transfer.
        assert CARD.leading - AXIS.viewport.length() * 0.3 == 200;
        assert PositionPlanner.gridArtworkCenter(AXIS, ARTWORK, CARD, true, 1.07) == AXIS.currentOffset;
        assert fixture.stockScrolls == 0 && fixture.gains == fixture.requests;
        assert LibraryGridPosition.placement(fixture.request, Section.RECENT, AXIS, CARD, ARTWORK, 1.07) == 50;
        // Slight real clipping requires only the 7px missing from the scaled card (never a recenter).
        assert LibraryGridPosition.placement(fixture.request, Section.RECENT, AXIS,
                new Span(800, 1000), new Span(800, 950), 1.07) == 57;
        fixture.press(InputRouter.Key.LEFT);
        assert fixture.request.target.key.equals(fixture.recent.get(0).key) && fixture.stockScrolls == 0;
        fixture.press(InputRouter.Key.UP);
        assert fixture.request.target.key.equals(fixture.categories.get(count - 1).key);
        assert !fixture.position.restore(fixture.request, fixture, 1280, 720);
        assert fixture.position.restore(fixture.request, fixture, 1920, 1080);
        assert fixture.first == 2 && fixture.offset == 27 && fixture.jumps == 1;
        assert fixture.position.restore(fixture.request, fixture, 1920, 1080) && fixture.jumps == 1;
        fixture.position.discard();
        assert !fixture.position.restore(fixture.request, fixture, 1920, 1080);
    }

    private static void materializationAndInvalidation() throws ReflectiveOperationException {
        Fixture fixture = new Fixture(1);
        fixture.press(InputRouter.Key.DOWN);
        fixture.press(InputRouter.Key.RIGHT);
        Item target = fixture.recent.get(1);
        fixture.visible = target;
        fixture.position.materialize(fixture.request, fixture, target.index, 1920, 1080);
        assert fixture.jumps == 0;
        fixture.visible = new Item(Section.RECENT, "old-key", target.index);
        fixture.position.materialize(fixture.request, fixture, target.index, 1920, 1080);
        assert fixture.jumps == 1 && fixture.first == target.index && fixture.offset == 0;
        fixture.focus.bind(fixture.layout.graph, fixture, null);
        assert fixture.request.retainedNativeFocus;
        assert LibraryGridPosition.placement(fixture.request, Section.RECENT, AXIS, CARD, ARTWORK, 1.07) == 50;
    }

    public static class Node { public Node f; public boolean H = true; public int c; }
    public static final class Clickable extends Node { public Node Z; }
    public static final class RequesterNode extends Node { public Requester L; }
    public static final class Vector { public int c = 1; public Object[] a; }
    public static final class Requester { public Vector a = new Vector(); }

    private static final class Fixture implements FocusController.Adapter, LibraryGridPosition.Grid {
        final LibraryGridPosition position = new LibraryGridPosition();
        final List<Item> categories = new ArrayList<>(), recent = new ArrayList<>();
        final FocusController focus = new FocusController(new NavigationHistory());
        final InputRouter router = new InputRouter();
        final LibraryLayout layout;
        Request request;
        Item visible;
        int first = 2, offset = 27, jumps, gains, requests, stockScrolls;
        long time;

        Fixture(int count) {
            for (int i = 0; i < count; i++) categories.add(new Item(Section.CATEGORIES, "c" + i, i + 2));
            for (int i = 0; i < 6; i++) recent.add(new Item(Section.RECENT, "r" + i, count + i + 3));
            layout = new LibraryLayout(Collections.emptyList(), 0, categories, recent, 3, false);
            focus.bind(layout.graph, this, null);
            router.setContext(new InputRouter.Context(new InputRouter.Scope(new NavigationInputTarget(focus, null), null), null));
        }

        void press(InputRouter.Key key) {
            assert router.handle(key, InputRouter.Phase.DOWN, ++time);
            assert router.handle(key, InputRouter.Phase.UP, ++time);
        }

        @Override public FocusController.FocusResult tryFocus(Request next) {
            requests++;
            Object node = new Object();
            LibraryFocusScroll.requesting(gain -> gain == node, () -> {
                gains++;
                if (!LibraryFocusScroll.owns(node)) stockScrolls++;
            });
            return FocusController.FocusResult.CONFIRMED;
        }
        @Override public NavigationGraph.Key nativeFocusedKey() { return request == null ? null : request.target.key; }
        @Override public void position(Request next) { request = next; }
        @Override public void materialize(Request next, Consumer<Boolean> ready) { throw new AssertionError(); }
        @Override public void cancel(Request next) {}
        @Override public boolean activate(NavigationGraph.Node target) { throw new AssertionError(); }
        @Override public void targetUnavailable(Request next) { throw new AssertionError(); }
        @Override public int first() { return first; }
        @Override public int firstOffset() { return offset; }
        @Override public void jump(int index, int intraRow) { jumps++; first = index; offset = intraRow; }
        @Override public boolean displays(int index, String key) {
            return visible != null && visible.index == index && key.equals(visible.key.item);
        }
    }
}
