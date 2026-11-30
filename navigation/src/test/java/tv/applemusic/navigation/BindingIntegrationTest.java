package tv.applemusic.navigation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.position.PositionPlanner.AxisSnapshot;
import tv.applemusic.navigation.position.PositionPlanner.Span;

public final class BindingIntegrationTest {
    private static final NavigationGraph.Key A = new NavigationGraph.Key("rows", "a");
    private static final NavigationGraph.Key B = new NavigationGraph.Key("rows", "b");
    private static final NavigationGraph.Key C = new NavigationGraph.Key("rows", "c");

    public static void main(String[] args) {
        directModelIndexAndPositionAfterFocus();
        staleBindingCannotActivateRecycledItem();
        asyncConfirmationAndCancellation();
        stalePlanDoesNotAnimate();
        horizontalTailAtMaximumOffsetKeepsTheConfirmedTarget();
        layoutChangeCannotReplacePendingTailWithAnIncidentalNativeFocus();
        nativeHandoffCancelsOwnedPress();
        oldScopeCannotReplaceNewScope();
        inactiveAdapterCannotAdoptFocus();
        wrongIndexCannotCompleteRealization();
        stageNewScopeDuringNativeHandoff();
        asyncNativeRejectionDoesNotPosition();
        materializationNativeFocusCannotStealTarget();
        boundedRealizationAndStaleDeadline();
        identicalModelRetainsPendingRequest();
        changedModelInvalidatesButRestoresLogicalTarget();
        pendingRecycledControlIsCancelledAndCanRebind();
        actualFocusLossCancelsPosition();
        confirmedRecycledBindingCannotAnimate();
        scopedHandoffCannotSuspendReplacement();
        suspendedNativeEventsCannotAdoptFocus();
        independentFocusChangeCancelsArmedHold();
        actualFocusLossCancelsArmedHold();
        failedTargetReconcilesActualNativeFocus();
        synchronousIndexFailureEndsRequest();
        nativeCancellationDoesNotInvalidateFreshPress();
        System.out.println("BindingIntegrationTest: 26 integration-model scenarios passed (no Android runtime)");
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

    private static NavigationGraph horizontalTail() {
        List<NavigationGraph.Node> cards = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            cards.add(new NavigationGraph.Node(card(i), "card", true, 0, i));
        }
        return new NavigationGraph.Builder("route", "page")
                .group("rows", NavigationGraph.Layout.HORIZONTAL, cards, A).entryGroup("rows").build();
    }

    private static NavigationGraph.Key card(int i) {
        if (i >= 17) return Arrays.asList(A, B, C).get(i - 17);
        return new NavigationGraph.Key("rows", "card-" + i);
    }

    private static Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> tailSlots(int prefix) {
        Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
        for (int i = 0; i < 20; i++) {
            slots.put(card(i), new RegisteredComponentAdapter.Slot("list", prefix + i));
        }
        return slots;
    }

    private static RegisteredComponentAdapter.Plan tailPosition(Axis axis, int column) {
        // Twenty 100px cards, three visible. The last three share the natural end offset.
        AxisSnapshot snapshot = new AxisSnapshot(new Span(0, 300), 0, 1700, axis.currentOffset());
        double left = column * 100 - snapshot.currentOffset;
        Span bounds = new Span(left, left + 100);
        double target = PositionPlanner.shelfLeading(snapshot, bounds, bounds, 0);
        equal(snapshot.maximumOffset, target);
        return new RegisteredComponentAdapter.Plan(new PositionController.Placement(axis, target), null, false);
    }

    private static void horizontalTailAtMaximumOffsetKeepsTheConfirmedTarget() {
        Fixture f = new Fixture();
        f.adapter.setModel(tailSlots(0));
        Control a = f.bind(A);
        Control b = f.bind(B);
        f.session.enter(horizontalTail(), f.adapter, null, null, null);
        Axis horizontal = new Axis();
        horizontal.offset = 1700;
        f.press(InputRouter.Key.RIGHT, 10);
        FocusController.Request firstB = b.request;
        a.focused = false;
        f.layout.ready.accept(tailPosition(horizontal, 18));
        equal(B, f.session.focus().confirmedFocus());
        f.press(InputRouter.Key.RIGHT, 20);
        Runnable staleTimeout = f.layout.deadline;
        Control c = f.bind(C);
        f.container.onItemBound(C, 19);
        f.layout.ready.accept(tailPosition(horizontal, 19));
        equal(C, f.session.focus().confirmedFocus());
        equal(0, horizontal.moves);

        staleTimeout.run();
        // The old Compose callback still reports B while C already reports focus.
        f.adapter.nativeFocused(b.binding, "route", "page");
        equal(C, f.session.focus().confirmedFocus());
        b.focused = false;
        f.press(InputRouter.Key.RIGHT, 25);
        equal(C, f.session.focus().confirmedFocus());
        f.press(InputRouter.Key.OK, 30);
        equal(1, c.clicks);
        equal(0, b.clicks);

        // A real independent transfer may report its gain before the old loss.
        b.focused = true;
        f.adapter.nativeFocused(b.binding, "route", "page");
        equal(C, f.session.focus().confirmedFocus());
        c.focused = false;
        f.adapter.nativeFocusLost(c.binding);
        equal(B, f.session.focus().confirmedFocus());

        f.press(InputRouter.Key.RIGHT, 40);
        b.focused = false;
        b.async = true;
        f.press(InputRouter.Key.LEFT, 50);
        c.focused = false;
        b.focused = true;
        f.adapter.completeFocus(b.binding, firstB, true);
        equal(C, f.session.focus().confirmedFocus());
        f.adapter.completeFocus(b.binding, b.request, true);
        equal(B, f.session.focus().confirmedFocus());
    }

    private static void layoutChangeCannotReplacePendingTailWithAnIncidentalNativeFocus() {
        Fixture f = new Fixture();
        f.adapter.setModel(tailSlots(0));
        Control a = f.bind(A);
        Control b = f.bind(B);
        BoundNavigationSession.Scope scope = f.session.enter(horizontalTail(), f.adapter, null, null, null);
        f.press(InputRouter.Key.RIGHT, 10);
        a.focused = false;
        f.press(InputRouter.Key.RIGHT, 20); // C is still awaiting its indexed binding.
        f.adapter.setModel(tailSlots(1));
        b.focused = false;
        a.focused = true;
        f.adapter.nativeFocused(a.binding, "route", "page");
        f.session.update(scope, horizontalTail());
        equal(C, f.session.focus().logicalFocus());
        f.bind(C);
        f.container.onItemBound(C, 20);
        equal(C, f.session.focus().confirmedFocus());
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
        equal(true, b.request.isCancelled());
        equal(1, b.cancellations);
        equal(A, f.session.focus().confirmedFocus());
        equal(A, f.layout.positioned);
    }

    private static void materializationNativeFocusCannotStealTarget() {
        Fixture f = new Fixture();
        Control a = f.bind(A);
        Control c = f.bind(C);
        f.enter();
        f.press(InputRouter.Key.DOWN, 10);
        a.focused = false;
        f.adapter.nativeFocusLost(a.binding);
        c.focused = true; // e.g. RecyclerView temporarily focuses the attached neighbor
        f.adapter.nativeFocused(c.binding, "route", "page");
        equal(A, f.session.focus().confirmedFocus());
        equal(B, f.session.focus().logicalFocus());
        f.bind(B);
        f.container.onItemBound(B, 41);
        equal(B, f.session.focus().confirmedFocus());
    }

    private static void boundedRealizationAndStaleDeadline() {
        Fixture f = new Fixture();
        f.bind(A);
        f.enter();
        f.press(InputRouter.Key.DOWN, 10);
        Runnable oldTimer = f.layout.deadline;
        FocusController.Request old = f.layout.realization;
        f.press(InputRouter.Key.DOWN, 20);
        Runnable newTimer = f.layout.deadline;
        FocusController.Request next = f.layout.realization;
        equal(true, old.isCancelled());
        equal(1, f.layout.deadlineCancellations);
        oldTimer.run();
        equal(C, f.session.focus().logicalFocus());
        equal(false, next.isCancelled());
        newTimer.run();
        equal(true, next.isCancelled());
        equal(A, f.session.focus().logicalFocus());
        equal(2, f.layout.deadlineCancellations);
        f.bind(C);
        f.container.onItemBound(C, 83);
        equal(A, f.session.focus().confirmedFocus());
    }

    private static void identicalModelRetainsPendingRequest() {
        Fixture f = new Fixture();
        f.bind(A);
        f.enter();
        f.press(InputRouter.Key.DOWN, 10);
        f.adapter.setModel(slots(41));
        equal(false, f.layout.realization.isCancelled());
        f.bind(B);
        f.container.onItemBound(B, 41);
        equal(B, f.session.focus().confirmedFocus());
    }

    private static void changedModelInvalidatesButRestoresLogicalTarget() {
        Fixture f = new Fixture();
        f.bind(A);
        BoundNavigationSession.Scope scope = f.enter();
        f.press(InputRouter.Key.DOWN, 10);
        FocusController.Request old = f.layout.realization;
        f.adapter.setModel(slots(42));
        equal(true, old.isCancelled());
        f.session.update(scope, graph());
        equal(B, f.session.focus().logicalFocus());
        equal(42, f.layout.realized);
        f.bind(B);
        f.container.onItemBound(B, 41); // stale holder index
        equal(A, f.session.focus().confirmedFocus());
        f.container.onItemBound(B, 42);
        equal(B, f.session.focus().confirmedFocus());
    }

    private static void pendingRecycledControlIsCancelledAndCanRebind() {
        Fixture f = new Fixture();
        f.bind(A);
        Control b = f.bind(B);
        b.async = true;
        f.enter();
        f.press(InputRouter.Key.DOWN, 10);
        f.adapter.unbind(b.binding);
        equal(true, b.request.isCancelled());
        equal(1, b.cancellations);
        b.focused = true;
        f.adapter.completeFocus(b.binding, b.request, true);
        equal(A, f.session.focus().confirmedFocus());
        f.bind(B);
        f.press(InputRouter.Key.DOWN, 20);
        equal(B, f.session.focus().confirmedFocus());
    }

    private static void actualFocusLossCancelsPosition() {
        Fixture f = new Fixture();
        Control a = f.bind(A);
        f.enter();
        Axis axis = new Axis();
        Consumer<RegisteredComponentAdapter.Plan> ready = f.layout.ready;
        RegisteredComponentAdapter.Plan plan = new RegisteredComponentAdapter.Plan(null,
                new PositionController.Placement(axis, 200), false);
        ready.accept(plan);
        equal(1, axis.moves);
        a.focused = false;
        f.adapter.nativeFocusLost(a.binding);
        equal(1, axis.cancellations);
        ready.accept(plan);
        equal(1, axis.moves);
        f.press(InputRouter.Key.OK, 10);
        equal(0, a.clicks);
    }

    private static void confirmedRecycledBindingCannotAnimate() {
        Fixture f = new Fixture();
        Control a = f.bind(A);
        f.enter();
        Consumer<RegisteredComponentAdapter.Plan> old = f.layout.ready;
        Axis axis = new Axis();
        RegisteredComponentAdapter.Plan plan = new RegisteredComponentAdapter.Plan(null,
                new PositionController.Placement(axis, 200), false);
        old.accept(plan);
        equal(1, axis.moves);
        Control replacement = f.bind(A);
        equal(1, axis.cancellations);
        old.accept(plan);
        equal(1, axis.moves);
        f.press(InputRouter.Key.OK, 10);
        equal(0, replacement.clicks);
        equal(0, a.clicks);
    }

    private static void scopedHandoffCannotSuspendReplacement() {
        Fixture f = new Fixture();
        f.bind(A);
        BoundNavigationSession.Scope old = f.enter();
        equal(true, f.session.setNativeInput(old, true));
        equal(true, f.session.hasActiveScope());
        equal(false, f.session.isInputOwned(old));
        BoundNavigationSession.Scope next = f.enter();
        equal(true, f.session.isInputOwned(next));
        equal(false, f.session.setNativeInput(old, true));
        equal(true, f.session.isInputOwned(next));
        f.session.suspend();
        equal(true, f.session.setNativeInput(next, true));
        f.session.resume();
        equal(false, f.session.isInputOwned(next));
        equal(false, f.session.setNativeInput(old, false));
        equal(false, f.session.isInputOwned(next));
        equal(true, f.session.setNativeInput(next, false));
        equal(true, f.session.isInputOwned(next));
        f.session.leave(next);
        equal(false, f.session.hasActiveScope());
    }

    private static void suspendedNativeEventsCannotAdoptFocus() {
        Fixture f = new Fixture();
        Control a = f.bind(A);
        Control b = f.bind(B);
        BoundNavigationSession.Scope scope = f.enter();
        f.session.setNativeInput(scope, true);
        a.focused = false;
        b.focused = true;
        f.adapter.nativeFocused(b.binding, "route", "page");
        f.session.nativeFocus(scope, B);
        equal(A, f.session.focus().confirmedFocus());
        equal(false, f.session.router().handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 10));
        f.session.setNativeInput(scope, false);
        // Resume reconciles B even if the native event occurred only while suspended.
        equal(B, f.session.focus().confirmedFocus());
        f.press(InputRouter.Key.OK, 20);
        equal(1, b.clicks);
    }

    private static NavigationGraph holdGraph() {
        return new NavigationGraph.Builder("route", "page")
                .group("rows", NavigationGraph.Layout.VERTICAL, Arrays.asList(
                        new NavigationGraph.Node(A, "row", true),
                        new NavigationGraph.Node(B, "row", true),
                        new NavigationGraph.Node(C, "row", true)), A)
                .entryGroup("rows")
                .held("rows", NavigationGraph.Direction.UP, NavigationGraph.Edge.to(C)).build();
    }

    private static void independentFocusChangeCancelsArmedHold() {
        Fixture f = new Fixture();
        Control a = f.bind(A);
        Control b = f.bind(B);
        f.bind(C);
        f.session.enter(holdGraph(), f.adapter, null, null, null);
        InputRouter router = f.session.router();
        router.handle(InputRouter.Key.UP, InputRouter.Phase.DOWN, 10);
        InputRouter.HoldDeadline old = router.pendingHold();
        a.focused = false;
        b.focused = true;
        f.adapter.nativeFocused(b.binding, "route", "page");
        equal(B, f.session.focus().confirmedFocus());
        equal(false, router.onHoldDeadline(old, 600));
        equal(true, router.handle(InputRouter.Key.UP, InputRouter.Phase.UP, 610));
        equal(B, f.session.focus().confirmedFocus());
    }

    private static void actualFocusLossCancelsArmedHold() {
        Fixture f = new Fixture();
        Control a = f.bind(A);
        f.bind(C);
        f.session.enter(holdGraph(), f.adapter, null, null, null);
        InputRouter router = f.session.router();
        router.handle(InputRouter.Key.UP, InputRouter.Phase.DOWN, 10);
        InputRouter.HoldDeadline old = router.pendingHold();
        a.focused = false;
        f.adapter.nativeFocusLost(a.binding);
        equal(false, router.onHoldDeadline(old, 600));
        equal(true, router.handle(InputRouter.Key.UP, InputRouter.Phase.UP, 610));
        equal(A, f.session.focus().confirmedFocus());
    }

    private static void failedTargetReconcilesActualNativeFocus() {
        Fixture f = new Fixture();
        Control a = f.bind(A);
        Control b = f.bind(B);
        b.async = true;
        f.enter();
        f.press(InputRouter.Key.DOWN, 10); // B pending native focus
        f.press(InputRouter.Key.DOWN, 20); // C pending realization
        a.focused = false;
        b.focused = true;
        f.adapter.nativeFocused(b.binding, "route", "page");
        equal(C, f.session.focus().logicalFocus());
        equal(A, f.session.focus().confirmedFocus());
        f.layout.deadline.run();
        equal(B, f.session.focus().confirmedFocus());
        f.press(InputRouter.Key.OK, 30);
        equal(1, b.clicks);
    }

    private static void synchronousIndexFailureEndsRequest() {
        Fixture f = new Fixture();
        f.bind(A);
        f.enter();
        f.layout.rejectRealization = true;
        f.press(InputRouter.Key.DOWN, 10);
        equal(true, f.layout.realization.isCancelled());
        equal(A, f.session.focus().confirmedFocus());
        equal(A, f.session.focus().logicalFocus());
        equal(1, f.layout.deadlineCancellations);
        f.layout.rejectRealization = false;
        f.press(InputRouter.Key.DOWN, 20);
        equal(B, f.session.focus().logicalFocus());
    }

    private static void nativeCancellationDoesNotInvalidateFreshPress() {
        Fixture f = new Fixture();
        Control a = f.bind(A);
        f.bind(B);
        f.bind(C);
        f.enter();
        f.layout.cancelCallback = () -> {
            a.focused = false;
            f.adapter.nativeFocusLost(a.binding);
        };
        InputRouter router = f.session.router();
        router.handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 10);
        equal(B, f.session.focus().confirmedFocus());
        router.handle(InputRouter.Key.DOWN, InputRouter.Phase.REPEAT, 30);
        equal(C, f.session.focus().confirmedFocus());
        router.handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 40);
    }

    private static Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots(int bIndex) {
        Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
        slots.put(A, new RegisteredComponentAdapter.Slot("list", 12));
        slots.put(B, new RegisteredComponentAdapter.Slot("list", bIndex));
        slots.put(C, new RegisteredComponentAdapter.Slot("list", 83));
        return slots;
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
            adapter.setModel(slots(41));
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
        int cancellations;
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
        @Override public void cancel(FocusController.Request request) { cancellations++; }
    }

    private static final class Layout implements IndexedContainer.NativeLayout {
        int realized = -1;
        FocusController.Request realization;
        Runnable deadline;
        Runnable cancelCallback;
        boolean rejectRealization;
        int deadlineCancellations;
        NavigationGraph.Key positioned;
        Consumer<RegisteredComponentAdapter.Plan> ready;
        @Override public void realizeIndex(int index, FocusController.Request request) {
            realized = index;
            realization = request;
            if (rejectRealization) throw new IndexedContainer.NativeUnavailable();
        }
        @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
            deadline = timeout;
            return () -> deadlineCancellations++;
        }
        @Override public void plan(RegisteredComponentAdapter.Control control,
                FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> completion) {
            equal(true, control.focused());
            positioned = request.target.key;
            ready = completion;
        }
        @Override public void cancel(FocusController.Request request) {
            if (cancelCallback != null) cancelCallback.run();
        }
        @Override public int offset() { return 80; }
    }

    private static final class Axis implements PositionController.ScrollAxis {
        int moves;
        int cancellations;
        double offset;
        @Override public double currentOffset() { return offset; }
        @Override public void moveTo(double offset) { moves++; }
        @Override public PositionController.Motion animateTo(double offset, int duration, Runnable complete) {
            moves++;
            return () -> cancellations++;
        }
    }

    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(expected + " != " + actual);
    }
}
