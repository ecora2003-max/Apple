package tv.applemusic.navigation;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;

public final class BindingIntegrationTest {
    private static final NavigationGraph.Key A = new NavigationGraph.Key("rows", "a");
    private static final NavigationGraph.Key B = new NavigationGraph.Key("rows", "b");
    private static final NavigationGraph.Key C = new NavigationGraph.Key("rows", "c");

    public static void main(String[] args) {
        directModelIndexAndPositionAfterFocus();
        staleBindingCannotActivateRecycledItem();
        asyncConfirmationAndCancellation();
        stalePlanDoesNotAnimate();
        nativeHandoffCancelsOwnedPress();
        oldScopeCannotReplaceNewScope();
        inactiveAdapterCannotAdoptFocus();
        wrongIndexCannotCompleteRealization();
        stageNewScopeDuringNativeHandoff();
        asyncNativeRejectionDoesNotPosition();
        System.out.println("BindingIntegrationTest: 10 integration-model scenarios passed (no Android runtime)");
    }

    private static NavigationGraph graph() {
        return new NavigationGraph.Builder("route", "page")
                .group("rows", NavigationGraph.Layout.VERTICAL, Arrays.asList(
                        new NavigationGraph.Node(A, "row", true),
                        new NavigationGraph.Node(B, "row", true),
                        new NavigationGraph.Node(C, "row", true)), A)
                .entryGroup("rows").build();
    }

    private static void directModelIndexAndPositionAfterFocus() {
        Fixture f = new Fixture();
        f.bind(A);
        f.enter();
        f.press(InputRouter.Key.DOWN, 10);
        equal(41, f.layout.realized);
        equal(A, f.session.focus().confirmedFocus());
        Control b = f.bind(B);
        f.container.onItemBound(B, 41);
        equal(B, f.session.focus().confirmedFocus());
        equal(true, b.focused);
        equal(B, f.layout.positioned);
        equal(0, b.clicks);
        f.press(InputRouter.Key.OK, 20);
        equal(1, b.clicks);
    }

    private static void staleBindingCannotActivateRecycledItem() {
        Fixture f = new Fixture();
        Control a = f.bind(A);
        f.enter();
        RegisteredComponentAdapter.Binding old = a.binding;
        a.binding = f.adapter.bind(B, a); // recycled owner reuses its control
        f.adapter.unbind(old);
        f.press(InputRouter.Key.OK, 10);
        equal(0, a.clicks);
        f.adapter.nativeFocused(a.binding, "route", "page");
        equal(B, f.session.focus().confirmedFocus());
        f.press(InputRouter.Key.OK, 20);
        equal(1, a.clicks);
    }

    private static void asyncConfirmationAndCancellation() {
        Fixture f = new Fixture();
        f.bind(A);
        Control b = f.bind(B);
        Control c = f.bind(C);
        b.async = c.async = true;
        f.enter();
        f.press(InputRouter.Key.DOWN, 10);
        FocusController.Request old = b.request;
        equal(A, f.session.focus().confirmedFocus());
        f.press(InputRouter.Key.OK, 20);
        equal(0, b.clicks);
        f.press(InputRouter.Key.DOWN, 30);
        equal(true, old.isCancelled());
        b.focused = true;
        f.adapter.completeFocus(b.binding, old, true);
        equal(A, f.session.focus().confirmedFocus());
        c.focused = true;
        f.adapter.completeFocus(c.binding, c.request, true);
        equal(C, f.session.focus().confirmedFocus());
        equal(C, f.layout.positioned);
    }

    private static void stalePlanDoesNotAnimate() {
        Fixture f = new Fixture();
        f.bind(A);
        f.bind(B);
        f.enter();
        Consumer<RegisteredComponentAdapter.Plan> old = f.layout.ready;
        f.press(InputRouter.Key.DOWN, 10);
        Axis axis = new Axis();
        old.accept(new RegisteredComponentAdapter.Plan(null,
                new PositionController.Placement(axis, 200), false));
        equal(0, axis.moves);
        f.layout.ready.accept(new RegisteredComponentAdapter.Plan(null,
                new PositionController.Placement(axis, 300), false));
        equal(1, axis.moves);
    }

    private static void nativeHandoffCancelsOwnedPress() {
        Fixture f = new Fixture();
        f.bind(A);
        f.bind(B);
        f.enter();
        InputRouter router = f.session.router();
        equal(true, router.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 10));
        f.session.suspend();
        equal(true, router.handle(InputRouter.Key.DOWN, InputRouter.Phase.REPEAT, 20));
        equal(true, router.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 30));
        equal(false, router.handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 40));
        f.session.resume();
        equal(B, f.session.focus().confirmedFocus());
        equal(true, router.handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 50));
    }

    private static void oldScopeCannotReplaceNewScope() {
        Fixture f = new Fixture();
        f.bind(A);
        BoundNavigationSession.Scope old = f.enter();
        BoundNavigationSession.Scope next = f.enter();
        equal(false, f.session.update(old, graph()));
        f.session.leave(old);
        equal(true, f.session.isActive(next));
        f.session.close();
        equal(false, f.session.isActive(next));
        equal(false, f.session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 10));
    }

    private static void inactiveAdapterCannotAdoptFocus() {
        Fixture f = new Fixture();
        f.bind(A);
        Control b = f.bind(B);
        f.enter();
        Fixture next = new Fixture(f.session);
        next.bind(A);
        next.enter();
        b.focused = true;
        f.adapter.nativeFocused(b.binding, "route", "page");
        equal(A, next.session.focus().confirmedFocus());
    }

    private static void wrongIndexCannotCompleteRealization() {
        Fixture f = new Fixture();
        f.bind(A);
        f.enter();
        f.press(InputRouter.Key.DOWN, 10);
        f.bind(B);
        f.container.onItemBound(B, 40);
        f.container.onItemBound(C, 41);
        equal(A, f.session.focus().confirmedFocus());
        f.container.onItemBound(B, 41);
        equal(B, f.session.focus().confirmedFocus());
    }

    private static void stageNewScopeDuringNativeHandoff() {
        Fixture f = new Fixture();
        Control a = f.bind(A);
        f.session.suspend();
        BoundNavigationSession.Scope scope = f.enter();
        equal(true, f.session.isActive(scope));
        equal(false, a.focused);
        f.session.update(scope, graph());
        equal(false, a.focused);
        f.session.resume();
        equal(true, a.focused);
        equal(A, f.session.focus().confirmedFocus());
    }

    private static void asyncNativeRejectionDoesNotPosition() {
        Fixture f = new Fixture();
        f.bind(A);
        Control b = f.bind(B);
        b.async = true;
        f.enter();
        f.press(InputRouter.Key.DOWN, 10);
        f.adapter.completeFocus(b.binding, b.request, true); // no actual focus, rejected
        equal(A, f.session.focus().confirmedFocus());
        equal(A, f.layout.positioned);
    }

    private static final class Fixture {
        final BoundNavigationSession session;
        final RegisteredComponentAdapter adapter;
        final Layout layout = new Layout();
        final IndexedContainer container = new IndexedContainer(layout);

        Fixture() { this(new BoundNavigationSession()); }

        Fixture(BoundNavigationSession session) {
            this.session = session;
            adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
            adapter.registerContainer("list", container);
            Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
            slots.put(A, new RegisteredComponentAdapter.Slot("list", 12));
            slots.put(B, new RegisteredComponentAdapter.Slot("list", 41));
            slots.put(C, new RegisteredComponentAdapter.Slot("list", 83));
            adapter.setModel(slots);
        }

        BoundNavigationSession.Scope enter() { return session.enter(graph(), adapter, null, null, null); }

        Control bind(NavigationGraph.Key key) {
            Control c = new Control();
            c.binding = adapter.bind(key, c);
            return c;
        }

        void press(InputRouter.Key key, long now) {
            equal(true, session.router().handle(key, InputRouter.Phase.DOWN, now));
            equal(true, session.router().handle(key, InputRouter.Phase.UP, now + 1));
        }
    }

    private static final class Control implements RegisteredComponentAdapter.Control {
        RegisteredComponentAdapter.Binding binding;
        boolean focused;
        boolean async;
        int clicks;
        FocusController.Request request;
        @Override public boolean usable() { return true; }
        @Override public boolean focused() { return focused; }
        @Override public FocusController.FocusResult requestFocus(FocusController.Request next) {
            request = next;
            if (async) return FocusController.FocusResult.PENDING_NATIVE;
            focused = true;
            return FocusController.FocusResult.CONFIRMED;
        }
        @Override public boolean invokeOriginalAction() { clicks++; return true; }
    }

    private static final class Layout implements IndexedContainer.NativeLayout {
        int realized = -1;
        NavigationGraph.Key positioned;
        Consumer<RegisteredComponentAdapter.Plan> ready;
        @Override public void realizeIndex(int index, FocusController.Request request) { realized = index; }
        @Override public void plan(RegisteredComponentAdapter.Control control,
                FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> completion) {
            equal(true, control.focused());
            positioned = request.target.key;
            ready = completion;
        }
        @Override public void cancel(FocusController.Request request) { }
        @Override public int offset() { return 80; }
    }

    private static final class Axis implements PositionController.ScrollAxis {
        int moves;
        @Override public double currentOffset() { return 0; }
        @Override public void moveTo(double offset) { moves++; }
        @Override public PositionController.Motion animateTo(double offset, int duration, Runnable complete) {
            moves++;
            return () -> { };
        }
    }

    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(expected + " != " + actual);
    }
}
