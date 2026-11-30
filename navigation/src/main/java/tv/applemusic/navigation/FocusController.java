package tv.applemusic.navigation;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/** Coordinates logical moves and native focus on the owning UI thread. */
public final class FocusController {
    public enum FocusResult { CONFIRMED, NOT_REALIZED, PENDING_NATIVE, REJECTED }

    public static final class Request {
        public final String route;
        public final String scope;
        /** A column change relative to confirmed native focus, not a pending logical destination. */
        public final boolean horizontalWithinRow;
        /** Confirmed origin of a direction press; absent on entry and model restoration. */
        public final NavigationGraph.Key source;
        public final NavigationGraph.Node target;
        public final NavigationGraph.Direction direction;
        public final boolean alignToStart;
        /** A model publication retained the same stable key with unique native focus in its original scope. */
        public final boolean retainedNativeFocus;
        public final NavigationHistory.Frame restoreFrame;
        private boolean cancelled;

        private Request(NavigationGraph graph, NavigationGraph.Key previousFocus, NavigationGraph.Node target,
                NavigationGraph.Direction direction, boolean alignToStart,
                NavigationHistory.Frame restoreFrame, boolean retainedNativeFocus) {
            route = graph.route;
            scope = graph.scope;
            NavigationGraph.Node previous = graph.available(previousFocus);
            source = direction == null || previous == null ? null : previous.key;
            horizontalWithinRow = (direction == NavigationGraph.Direction.LEFT || direction == NavigationGraph.Direction.RIGHT)
                    && previous != null && previous.key.group.equals(target.key.group)
                    && previous.row == target.row && previous.column != target.column;
            this.target = target;
            this.direction = direction;
            this.alignToStart = alignToStart;
            this.restoreFrame = restoreFrame;
            this.retainedNativeFocus = retainedNativeFocus;
        }

        public boolean isCancelled() {
            return cancelled;
        }
    }

    /**
     * The component owner resolves the stable key against its current binding. Requests,
     * callbacks, focus changes and native animation submission run on the UI thread.
     */
    public interface Adapter {
        /** Composite window adapters may own disjoint native region adapters. */
        default boolean owns(Adapter candidate) { return this == candidate; }

        default boolean ownsKey(Adapter candidate, NavigationGraph.Key key) {
            return owns(candidate);
        }

        FocusResult tryFocus(Request request);

        /** Resolve the model index directly and report once when its native view is available. */
        void materialize(Request request, Consumer<Boolean> completion);

        /** Coordinate the native container after real focus has been confirmed. */
        void position(Request request);

        /** Stop this request's pending work and release any listeners. */
        void cancel(Request request);

        /** Call the original action on the currently focused live binding, if it is still valid. */
        boolean activate(NavigationGraph.Node node);

        void targetUnavailable(Request request);

        /** Snapshot offsets of the data-model containers owned by this scope. */
        default Map<String, Integer> captureScrollOffsets() {
            return Collections.emptyMap();
        }

        /** Actual focus on a registered live component, e.g. after a native handoff. */
        default NavigationGraph.Key nativeFocusedKey() {
            return null;
        }
    }

    private final NavigationHistory history;
    private NavigationGraph graph;
    private Adapter adapter;
    private NavigationGraph.Key confirmed;
    private Request current;
    private boolean awaitingFocus;
    private boolean awaitingMaterialization;
    private boolean cancelling;
    private boolean nativeAdoptionEnabled = true;
    private NavigationGraph.Cursor invalidatedModelCursor;
    private Runnable nativeFocusObserver = () -> {};

    public FocusController(NavigationHistory history) {
        this.history = Objects.requireNonNull(history);
    }

    /**
     * Install a new data or lifecycle snapshot. A valid focus in the same route and scope
     * takes precedence over a replacement entry. A frame applies only to its original scope.
     */
    public void bind(NavigationGraph next, Adapter nextAdapter, NavigationHistory.Frame frame) {
        Objects.requireNonNull(next);
        Objects.requireNonNull(nextAdapter);
        boolean sameScope = graph != null && graph.route.equals(next.route) && graph.scope.equals(next.scope);
        NavigationGraph.Cursor previous = sameScope
                ? (invalidatedModelCursor == null ? graph.cursor(logicalFocus()) : invalidatedModelCursor)
                : null;
        invalidatedModelCursor = null;
        NavigationGraph.Key priorConfirmed = sameScope && adapter == nextAdapter ? confirmed : null;
        cancelCurrent();
        graph = next;
        adapter = nextAdapter;
        confirmed = next.available(priorConfirmed) == null ? null : priorConfirmed;
        NavigationHistory.Frame restoration = frame != null && frame.matches(next) ? frame : null;
        NavigationGraph.Cursor cursor = restoration == null ? previous : restoration.focus;
        NavigationGraph.Node target = next.restore(cursor, this::remembered);
        if (target != null) {
            boolean retained = restoration == null && hasConfirmedNativeFocus(target.key);
            request(target, null, false, restoration, retained);
        }
    }

    public void unbind() {
        cancelCurrent();
        graph = null;
        adapter = null;
        invalidatedModelCursor = null;
        confirmed = null;
    }

    /** Initialize a newly bound scope from an already confirmed native control. */
    void bindNativeFocus(NavigationGraph next, Adapter nextAdapter, NavigationGraph.Key key) {
        graph = next;
        adapter = nextAdapter;
        confirmed = key;
        history.remember(graph, key);
    }

    public boolean ownsAdapter(Adapter candidate) {
        return adapter != null && adapter.owns(candidate);
    }

    public void cancelPendingWork() {
        invalidatedModelCursor = null;
        cancelCurrent();
    }

    /** Invalidate old bindings/indices now, but preserve the logical cursor for graph update. */
    void invalidateNativeModel(Adapter source) {
        if (graph != null && ownsAdapter(source)) {
            if (invalidatedModelCursor == null) invalidatedModelCursor = graph.cursor(logicalFocus());
            nativeFocusObserver.run();
            cancelCurrent();
        }
    }

    /** Independent focus transitions invalidate in-progress physical key actions. */
    void setNativeFocusObserver(Runnable observer) {
        nativeFocusObserver = Objects.requireNonNull(observer);
    }

    /** Window/route ownership controls independent focus adoption, including IME handoff. */
    void setNativeAdoptionEnabled(boolean enabled) {
        nativeAdoptionEnabled = enabled;
    }

    /** Reconcile against known live bindings, not against screen coordinates or a View tree. */
    void reconcileNativeFocus() {
        if (graph != null && nativeAdoptionEnabled && !awaitingFocus) {
            NavigationGraph.Key key = adapter.nativeFocusedKey();
            if (graph.available(key) != null) adoptNativeFocus(graph.route, graph.scope, key);
        }
    }

    /**
     * Native loss or recycling ends any position work driven by that live binding.
     * Keep the last confirmed model key for restoration; activation still checks actual focus.
     * Temporary loss during indexed realization is not an independent navigation event.
     */
    public void nativeFocusLost(Adapter source, NavigationGraph.Key key) {
        if (adapter != null && adapter.ownsKey(source, key)
                && !awaitingFocus && !cancelling && Objects.equals(confirmed, key)) {
            // Compose may publish the new gain before releasing the old binding.
            // If a unique successor is now known, adoption cancels the old work.
            reconcileNativeFocus();
            if (Objects.equals(confirmed, key)) {
                nativeFocusObserver.run();
                cancelCurrent();
            }
        }
    }

    public NavigationGraph.Key confirmedFocus() {
        return confirmed;
    }

    /** The same stable key uniquely owns native focus across the active adapter's regions. */
    public boolean hasConfirmedNativeFocus(NavigationGraph.Key key) {
        return !awaitingFocus && adapter != null && key != null && key.equals(confirmed)
                && key.equals(adapter.nativeFocusedKey());
    }

    public boolean isBound() {
        return graph != null;
    }

    public boolean hasPendingFocus() {
        return awaitingFocus;
    }

    public NavigationGraph.Key logicalFocus() {
        return awaitingFocus ? current.target.key : confirmed;
    }

    public boolean reservesHold(NavigationGraph.Direction direction) {
        return graph != null && destination(direction, true) != null;
    }

    boolean hasShortMove(NavigationGraph.Direction direction) {
        return graph != null && destination(direction, false) != null;
    }

    private NavigationGraph.Destination destination(NavigationGraph.Direction direction, boolean held) {
        return graph.move(logicalFocus(), direction, held, this::remembered,
                zone -> history.exactlyRemembered(graph, zone));
    }

    public boolean move(NavigationGraph.Direction direction, boolean held) {
        if (graph == null) {
            return false;
        }
        NavigationGraph.Destination move = destination(direction, held);
        if (move == null || move.node.key.equals(logicalFocus())) {
            return false;
        }
        graph.visitZonesExited(confirmed, move.node.key, zone -> history.captureZone(
                zone, new NavigationHistory.Frame(graph, null, confirmed, adapter.captureScrollOffsets())));
        NavigationHistory.Frame frame = move.restoreZone == null ? null
                : history.zoneFrame(graph, move.restoreZone, move.node.key);
        request(move.node, direction, move.alignToStart, frame, false);
        return true;
    }

    public boolean activate() {
        if (graph == null || awaitingFocus) {
            return false;
        }
        NavigationGraph.Node node = graph.available(confirmed);
        return node != null && adapter.activate(node);
    }

    /** Adopt independently directed native focus, for example after touch or a native handoff. */
    public void adoptNativeFocus(Adapter source, String route, String scope, NavigationGraph.Key key) {
        if (graph == null || adapter == null || key == null || awaitingFocus || cancelling
                || Objects.equals(confirmed, key) || !adapter.ownsKey(source, key)) return;
        // A delayed gain is ambiguous while the newer binding also reports focus.
        if (!key.equals(adapter.nativeFocusedKey())) return;
        // A local region's native binding retains its local route/scope. Only the
        // current composite adapter may map its exact source/key to window identity.
        if (source != adapter) adoptNativeFocus(graph.route, graph.scope, key);
        else adoptNativeFocus(route, scope, key);
    }

    public void adoptNativeFocus(String route, String scope, NavigationGraph.Key key) {
        // Recycler/Compose focus can temporarily move while materializing an indexed
        // target, including the gap between model invalidation and graph publication.
        // The pending logical identity is restored by bind() in the new snapshot.
        if (!nativeAdoptionEnabled || graph == null || !graph.route.equals(route)
                || !graph.scope.equals(scope) || awaitingFocus || cancelling
                || Objects.equals(confirmed, key)
                || invalidatedModelCursor != null && !invalidatedModelCursor.key.equals(confirmed)) {
            return;
        }
        nativeFocusObserver.run();
        if (graph.available(key) != null) {
            graph.visitZonesExited(confirmed, key, zone -> history.captureZone(zone,
                    new NavigationHistory.Frame(graph, null, confirmed, adapter.captureScrollOffsets())));
        }
        invalidatedModelCursor = null;
        cancelCurrent();
        confirmed = graph.available(key) == null ? null : key;
        history.remember(graph, confirmed);
    }

    private NavigationGraph.Key remembered(String group) {
        return history.remembered(graph, group);
    }

    private void request(NavigationGraph.Node target, NavigationGraph.Direction direction,
            boolean alignToStart, NavigationHistory.Frame frame, boolean retainedNativeFocus) {
        invalidatedModelCursor = null;
        cancelCurrent();
        Request request = new Request(graph, confirmed, target, direction, alignToStart, frame, retainedNativeFocus);
        current = request;
        awaitingFocus = true;
        FocusResult result = adapter.tryFocus(request);
        if (!isCurrent(request)) {
            return;
        }
        if (result == FocusResult.NOT_REALIZED) {
            awaitingMaterialization = true;
            adapter.materialize(request, ready -> afterMaterialization(request, Boolean.TRUE.equals(ready)));
        } else if (result != FocusResult.PENDING_NATIVE) {
            finishFocus(request, result == FocusResult.CONFIRMED);
        }
    }

    /** A native component may confirm asynchronously (e.g. a Compose focus event). */
    public void completeNativeFocus(Request request, boolean focused) {
        if (isCurrent(request) && !awaitingMaterialization) {
            finishFocus(request, focused);
        }
    }

    private void afterMaterialization(Request request, boolean ready) {
        if (isCurrent(request) && awaitingMaterialization) {
            awaitingMaterialization = false;
            FocusResult result = ready ? adapter.tryFocus(request) : FocusResult.REJECTED;
            if (result != FocusResult.PENDING_NATIVE) {
                finishFocus(request, result == FocusResult.CONFIRMED);
            }
        }
    }

    private boolean isCurrent(Request request) {
        return current == request && awaitingFocus;
    }

    private void finishFocus(Request request, boolean focused) {
        if (!isCurrent(request)) {
            return;
        }
        awaitingFocus = false;
        awaitingMaterialization = false;
        if (focused) {
            confirmed = request.target.key;
            history.remember(graph, confirmed);
            adapter.position(request);
        } else {
            current = null;
            request.cancelled = true;
            Adapter source = adapter;
            NavigationGraph snapshot = graph;
            source.targetUnavailable(request);
            // During realization a native container may have temporarily focused a
            // different item. If the request fails, synchronize that actual focus
            // rather than navigate/activate from a stale pre-realization cursor.
            if (adapter == source && graph == snapshot && current == null) reconcileNativeFocus();
        }
    }

    private void cancelCurrent() {
        Request old = current;
        current = null;
        awaitingFocus = false;
        awaitingMaterialization = false;
        if (old != null) {
            old.cancelled = true;
            // Native scroll interruption can itself emit focus events. They
            // are part of the superseded transaction, not external movement.
            boolean wasCancelling = cancelling;
            cancelling = true;
            try {
                adapter.cancel(old);
            } finally {
                cancelling = wasCancelling;
            }
        }
    }
}
