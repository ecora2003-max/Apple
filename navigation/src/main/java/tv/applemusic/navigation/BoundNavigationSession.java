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
    private final WindowRouteCoordinator regions = new WindowRouteCoordinator(this);
    private final InputRouter router;
    private final Consumer<InputRouter.Context> inputContext;
    private InputRouter.Context appliedInput = InputRouter.Context.nativeSurface();
    private Scope active;
    private boolean windowSuspended;
    private Scope nativeScope;
    private boolean closed;

    public BoundNavigationSession() {
        this(new InputRouter(), null);
    }

    /** Android supplies the dispatcher context setter, including hold timer invalidation. */
    public BoundNavigationSession(InputRouter router, Consumer<InputRouter.Context> context) {
        this.router = Objects.requireNonNull(router);
        inputContext = context == null ? router::setContext : context;
        focus.setNativeFocusObserver(this::cancelInputForNativeFocusChange);
    }

    public InputRouter router() { return router; }
    public FocusController focus() { return focus; }
    public NavigationHistory history() { return history; }
    public WindowRouteCoordinator regions() { return regions; }

    public Scope enter(NavigationGraph graph, FocusController.Adapter adapter,
            Runnable scopedBack, InputRouter.Target mode, NavigationHistory.Frame restore) {
        Scope next = replaceScope(graph, adapter, scopedBack, mode);
        if (isSuspended()) {
            next.deferred = true;
            next.deferredRestore = restore;
        } else {
            focus.bind(graph, adapter, restore);
            if (isInputOwned(next)) {
                applyInput(next.input);
            }
        }
        return next;
    }

    /** Reconcile only new direction/OK sequences; repeats and releases keep their owner. */
    public void prepareNavigationPress() {
        if (canAcquireNativeFocus()) regions.reconcile();
    }

    boolean canAcquireNativeFocus() {
        return !closed && !isSuspended();
    }

    Scope enterFocused(NavigationGraph graph, FocusController.Adapter adapter,
            InputRouter.Target mode, NavigationGraph.Key key) {
        if (!canAcquireNativeFocus() || graph.available(key) == null) return null;
        Scope next = replaceScope(graph, adapter, null, mode);
        // Replacing a scope cancels its native work, which can itself change focus.
        if (!isActive(next) || !canAcquireNativeFocus() || !key.equals(adapter.nativeFocusedKey())) {
            leave(next);
            return null;
        }
        focus.bindNativeFocus(graph, adapter, key);
        applyInput(next.input);
        return next;
    }

    private Scope replaceScope(NavigationGraph graph, FocusController.Adapter adapter,
            Runnable scopedBack, InputRouter.Target mode) {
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
        // An old owner cannot suspend the newly entered scope.
        nativeScope = null;
        focus.setNativeAdoptionEnabled(!isSuspended());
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
        if (isSuspended()) {
            scope.deferred = true;
        } else {
            focus.bind(graph, scope.adapter, null);
            if (isInputOwned(scope)) {
                applyInput(scope.input);
            }
        }
        return true;
    }

    public boolean isActive(Scope scope) {
        return !closed && scope != null && scope == active;
    }

    /** Includes scopes staged while the native window has input. */
    public boolean hasActiveScope() {
        return !closed && active != null;
    }

    /** Whether this exact scope still owns the window's navigation input. */
    public boolean isInputOwned(Scope scope) {
        return isActive(scope) && !isSuspended() && focus.isBound();
    }

    /** Native code may act only during this exact handoff in the current window. */
    boolean ownsNativeInput(Scope scope) {
        return isActive(scope) && !windowSuspended && nativeScope == scope;
    }

    public void nativeFocus(Scope scope, NavigationGraph.Key key) {
        if (isInputOwned(scope)) {
            focus.adoptNativeFocus(scope.graph.route, scope.graph.scope, key);
        }
    }

    public NavigationHistory.Frame snapshot(Scope scope, String activeTab) {
        return isActive(scope) ? new NavigationHistory.Frame(scope.graph, activeTab,
                focus.confirmedFocus(), scope.adapter.captureScrollOffsets()) : null;
    }

    /** Window lifecycle suspension; separate from native input owned by one route. */
    public void suspend() {
        if (closed || windowSuspended) return;
        boolean wasSuspended = isSuspended();
        windowSuspended = true;
        if (!wasSuspended) suspendOwnership();
    }

    public void resume() {
        if (closed || !windowSuspended) return;
        windowSuspended = false;
        if (!isSuspended()) resumeOwnership();
    }

    /**
     * Scoped IME/edit/modal handoff. A stale owner can neither steal input from a
     * replacement scope nor release a native handoff initiated by a different owner.
     */
    public boolean setNativeInput(Scope scope, boolean nativeInput) {
        if (!isActive(scope)) return false;
        boolean wasSuspended = isSuspended();
        nativeScope = nativeInput ? scope : null;
        boolean nowSuspended = isSuspended();
        if (!wasSuspended && nowSuspended) suspendOwnership();
        else if (wasSuspended && !nowSuspended) resumeOwnership();
        return true;
    }

    private boolean isSuspended() {
        return windowSuspended || nativeScope != null;
    }

    private void suspendOwnership() {
        setNativeInput();
        focus.setNativeAdoptionEnabled(false);
        focus.cancelPendingWork();
    }

    private void resumeOwnership() {
        focus.setNativeAdoptionEnabled(true);
        Scope scope = active;
        if (scope != null && !closed) {
            if (scope.deferred) {
                NavigationHistory.Frame restore = scope.deferredRestore;
                scope.deferred = false;
                scope.deferredRestore = null;
                focus.bind(scope.graph, scope.adapter, restore);
            } else {
                focus.reconcileNativeFocus();
            }
            if (isInputOwned(scope)) {
                applyInput(scope.input);
            }
        }
    }

    public void leave(Scope scope) {
        if (!isActive(scope)) {
            return;
        }
        setNativeInput();
        active = null;
        nativeScope = null;
        focus.unbind();
        focus.setNativeAdoptionEnabled(false);
    }

    public void close() {
        regions.close();
        leave(active);
        setNativeInput();
        history.clear();
        closed = true;
    }

    private void setNativeInput() {
        applyInput(InputRouter.Context.nativeSurface());
    }

    private void applyInput(InputRouter.Context context) {
        appliedInput = context;
        inputContext.accept(context);
    }

    private void cancelInputForNativeFocusChange() {
        router.cancelActivePresses();
        // Keep the current ownership unchanged; the Android dispatcher also
        // invalidates its scheduled hold token when the context is reapplied.
        inputContext.accept(appliedInput);
    }
}
