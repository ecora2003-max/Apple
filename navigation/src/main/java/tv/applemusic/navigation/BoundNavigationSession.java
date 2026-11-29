package tv.applemusic.navigation;

import java.util.Objects;
import java.util.function.Consumer;

import tv.applemusic.navigation.input.InputRouter;

/**
 * UI-thread session for one real window. Route owners, not view geometry, enter/leave scopes.
 * Handles are identity tokens so an old owner cannot close or update a replacement scope.
 */
public final class BoundNavigationSession {
    public static final class Scope {
        private NavigationGraph graph;
        private final FocusController.Adapter adapter;
        private final InputRouter.Context input;
        private NavigationHistory.Frame deferredRestore;
        private boolean deferred;

        private Scope(NavigationGraph graph, FocusController.Adapter adapter, InputRouter.Context input) {
            this.graph = graph;
            this.adapter = adapter;
            this.input = input;
        }
    }

    private final NavigationHistory history = new NavigationHistory();
    private final FocusController focus = new FocusController(history);
    private final InputRouter router;
    private final Consumer<InputRouter.Context> inputContext;
    private Scope active;
    private boolean suspended;
    private boolean closed;

    public BoundNavigationSession() {
        this(new InputRouter(), null);
    }

    /** Android supplies the dispatcher context setter, including hold timer invalidation. */
    public BoundNavigationSession(InputRouter router, Consumer<InputRouter.Context> context) {
        this.router = Objects.requireNonNull(router);
        inputContext = context == null ? router::setContext : context;
    }

    public InputRouter router() { return router; }
    public FocusController focus() { return focus; }
    public NavigationHistory history() { return history; }

    public Scope enter(NavigationGraph graph, FocusController.Adapter adapter,
            Runnable scopedBack, InputRouter.Target mode, NavigationHistory.Frame restore) {
        if (closed) {
            throw new IllegalStateException("Window session is closed");
        }
        Objects.requireNonNull(graph);
        Objects.requireNonNull(adapter);
        setNativeInput();
        focus.unbind();
        Scope next = new Scope(graph, adapter, new InputRouter.Context(
                new InputRouter.Scope(new NavigationInputTarget(focus, scopedBack), mode), null));
        active = next;
        if (suspended) {
            next.deferred = true;
            next.deferredRestore = restore;
        } else {
            focus.bind(graph, adapter, restore);
            if (active == next) {
                inputContext.accept(next.input);
            }
        }
        return next;
    }

    public boolean update(Scope scope, NavigationGraph graph) {
        if (!isActive(scope)) {
            return false;
        }
        if (!scope.graph.route.equals(graph.route) || !scope.graph.scope.equals(graph.scope)) {
            throw new IllegalArgumentException("Route owner must enter a new scope");
        }
        setNativeInput();
        scope.graph = graph;
        if (suspended) {
            scope.deferred = true;
        } else {
            focus.bind(graph, scope.adapter, null);
            if (isActive(scope)) {
                inputContext.accept(scope.input);
            }
        }
        return true;
    }

    public boolean isActive(Scope scope) {
        return !closed && scope != null && scope == active;
    }

    public void nativeFocus(Scope scope, NavigationGraph.Key key) {
        if (isActive(scope)) {
            focus.adoptNativeFocus(scope.graph.route, scope.graph.scope, key);
        }
    }

    public NavigationHistory.Frame snapshot(Scope scope, String activeTab) {
        return isActive(scope) ? new NavigationHistory.Frame(scope.graph, activeTab,
                focus.confirmedFocus(), scope.adapter.captureScrollOffsets()) : null;
    }

    /** Retain the scope identity while IME, a different window or a native surface owns input. */
    public void suspend() {
        suspended = true;
        setNativeInput();
        focus.cancelPendingWork();
    }

    public void resume() {
        suspended = false;
        Scope scope = active;
        if (scope != null && !closed) {
            if (scope.deferred) {
                NavigationHistory.Frame restore = scope.deferredRestore;
                scope.deferred = false;
                scope.deferredRestore = null;
                focus.bind(scope.graph, scope.adapter, restore);
            }
            if (isActive(scope) && !suspended) {
                inputContext.accept(scope.input);
            }
        }
    }

    public void leave(Scope scope) {
        if (!isActive(scope)) {
            return;
        }
        setNativeInput();
        active = null;
        focus.unbind();
    }

    public void close() {
        leave(active);
        setNativeInput();
        history.clear();
        closed = true;
    }

    private void setNativeInput() {
        inputContext.accept(InputRouter.Context.nativeSurface());
    }
}
