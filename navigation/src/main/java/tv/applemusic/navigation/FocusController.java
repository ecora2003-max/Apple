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
        public final NavigationGraph.Node target;
        public final NavigationGraph.Direction direction;
        public final boolean alignToStart;
        public final NavigationHistory.Frame restoreFrame;
        private boolean cancelled;

        private Request(NavigationGraph graph, NavigationGraph.Node target,
                NavigationGraph.Direction direction, boolean alignToStart,
                NavigationHistory.Frame restoreFrame) {
            route = graph.route;
            scope = graph.scope;
            this.target = target;
            this.direction = direction;
            this.alignToStart = alignToStart;
            this.restoreFrame = restoreFrame;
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
    }

    private final NavigationHistory history;
    private NavigationGraph graph;
    private Adapter adapter;
    private NavigationGraph.Key confirmed;
    private Request current;
    private boolean awaitingFocus;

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
        NavigationGraph.Cursor previous = sameScope ? graph.cursor(logicalFocus()) : null;
        NavigationGraph.Key priorConfirmed = sameScope && adapter == nextAdapter ? confirmed : null;
        cancelCurrent();
        graph = next;
        adapter = nextAdapter;
        confirmed = next.available(priorConfirmed) == null ? null : priorConfirmed;
        NavigationHistory.Frame restoration = frame != null && frame.matches(next) ? frame : null;
        NavigationGraph.Cursor cursor = restoration == null ? previous : restoration.focus;
        NavigationGraph.Node target = next.restore(cursor, this::remembered);
        if (target != null) {
            request(target, null, false, restoration);
        }
    }

    public void unbind() {
        cancelCurrent();
        graph = null;
        adapter = null;
        confirmed = null;
    }

    public boolean ownsAdapter(Adapter candidate) {
        return adapter == candidate;
    }

    public void cancelPendingWork() {
        cancelCurrent();
    }

    public NavigationGraph.Key confirmedFocus() {
        return confirmed;
    }

    public boolean isBound() {
        return graph != null;
    }

    public NavigationGraph.Key logicalFocus() {
        return awaitingFocus ? current.target.key : confirmed;
    }

    public boolean reservesHold(NavigationGraph.Direction direction) {
        return graph != null && graph.hasHold(logicalFocus(), direction, this::remembered);
    }

    public boolean move(NavigationGraph.Direction direction, boolean held) {
        if (graph == null) {
            return false;
        }
        NavigationGraph.Destination move = graph.move(logicalFocus(), direction, held, this::remembered);
        if (move == null || move.node.key.equals(logicalFocus())) {
            return false;
        }
        graph.visitZonesExited(confirmed, move.node.key, zone -> history.captureZone(
                zone, new NavigationHistory.Frame(graph, null, confirmed, adapter.captureScrollOffsets())));
        NavigationHistory.Frame frame = move.restoreZone == null ? null
                : history.zoneFrame(graph, move.restoreZone, move.node.key);
        request(move.node, direction, move.alignToStart, frame);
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
    public void adoptNativeFocus(String route, String scope, NavigationGraph.Key key) {
        if (graph == null || !graph.route.equals(route) || !graph.scope.equals(scope)) {
            return;
        }
        if (awaitingFocus && current.target.key.equals(key)) {
            return;
        }
        if (Objects.equals(confirmed, key)) {
            return;
        }
        cancelCurrent();
        confirmed = graph.available(key) == null ? null : key;
        history.remember(graph, confirmed);
    }

    private NavigationGraph.Key remembered(String group) {
        return history.remembered(graph, group);
    }

    private void request(NavigationGraph.Node target, NavigationGraph.Direction direction,
            boolean alignToStart, NavigationHistory.Frame frame) {
        cancelCurrent();
        Request request = new Request(graph, target, direction, alignToStart, frame);
        current = request;
        awaitingFocus = true;
        FocusResult result = adapter.tryFocus(request);
        if (!isCurrent(request)) {
            return;
        }
        if (result == FocusResult.NOT_REALIZED) {
            adapter.materialize(request, ready -> afterMaterialization(request, Boolean.TRUE.equals(ready)));
        } else if (result != FocusResult.PENDING_NATIVE) {
            finishFocus(request, result == FocusResult.CONFIRMED);
        }
    }

    /** A native component may confirm asynchronously (e.g. a Compose focus event). */
    public void completeNativeFocus(Request request, boolean focused) {
        if (isCurrent(request)) {
            finishFocus(request, focused);
        }
    }

    private void afterMaterialization(Request request, boolean ready) {
        if (isCurrent(request)) {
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
        if (focused) {
            confirmed = request.target.key;
            history.remember(graph, confirmed);
            adapter.position(request);
        } else {
            current = null;
            adapter.targetUnavailable(request);
        }
    }

    private void cancelCurrent() {
        Request old = current;
        current = null;
        awaitingFocus = false;
        if (old != null) {
            old.cancelled = true;
            adapter.cancel(old);
        }
    }
}
