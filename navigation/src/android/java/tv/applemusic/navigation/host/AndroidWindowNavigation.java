package tv.applemusic.navigation.host;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.diagnostics.TopNavigationTrace;
import tv.applemusic.navigation.input.AndroidInputDispatcher;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.search.SearchEditorOwner;

/**
 * Explicit TV scope boundary. Installed by a concrete route owner; the original activity
 * dispatch remains untouched for other windows, unowned scopes and native surfaces.
 */
public final class AndroidWindowNavigation implements AutoCloseable,
        View.OnAttachStateChangeListener, ViewTreeObserver.OnWindowFocusChangeListener {
    private static final Map<Activity, AndroidWindowNavigation> WINDOWS = new IdentityHashMap<>();

    private final Activity activity;
    private final View root;
    private final AndroidInputDispatcher dispatcher;
    private final BoundNavigationSession session;
    private final List<ModalToken> modals = new ArrayList<>();
    private NavigationHistory.Frame modalOrigin;
    private ViewTreeObserver observer;
    private boolean nativeInput;
    private boolean closed;

    private AndroidWindowNavigation(Activity activity, View root) {
        this.activity = activity;
        this.root = root;
        InputRouter input = new InputRouter();
        dispatcher = new AndroidInputDispatcher(input);
        session = new BoundNavigationSession(input, dispatcher::setContext);
        root.addOnAttachStateChangeListener(this);
        if (root.isAttachedToWindow()) {
            onViewAttachedToWindow(root);
        } else {
            session.suspend();
        }
    }

    /** Called by the actual TV route owner with its own root, not a discovered view. */
    public static AndroidWindowNavigation attach(Activity activity, View root) {
        Objects.requireNonNull(activity);
        Objects.requireNonNull(root);
        if (!Objects.equals(activity.getWindow().getDecorView().getWindowToken(), root.getWindowToken())
                || !root.isAttachedToWindow()) {
            throw new IllegalArgumentException("Scope root must be attached in the owning activity");
        }
        AndroidWindowNavigation old = WINDOWS.get(activity);
        if (old != null) {
            old.close();
        }
        AndroidWindowNavigation next = new AndroidWindowNavigation(activity, root);
        WINDOWS.put(activity, next);
        return next;
    }

    /**
     * Route owners share the session of the real activity window instead of creating
     * one per holder or route. The decor's detach event releases it.
     */
    public static AndroidWindowNavigation forActivity(Activity activity) {
        AndroidWindowNavigation current = WINDOWS.get(activity);
        if (current != null && !current.closed) return current;
        View decor = activity.getWindow().getDecorView();
        return attach(activity, decor);
    }

    /** Statically inserted at the native activity dispatch boundary. No callback proxy. */
    public static boolean dispatch(Activity activity, KeyEvent event) {
        if (!AndroidInputDispatcher.isNavigationEvent(event)) return false;
        AndroidWindowNavigation window = WINDOWS.get(activity);
        if (window == null && isTelevision(activity)
                && !activity.isFinishing() && !activity.isDestroyed()
                && "com.apple.android.music.common.MainActivity".equals(activity.getClass().getName())) {
            View decor = activity.getWindow().getDecorView();
            if (decor.isAttachedToWindow() && decor.hasWindowFocus()) {
                window = forActivity(activity);
            }
        }
        if (window == null || window.closed) return false;
        window.updateOwnership();
        // Physical Enter belongs to the real search editor, never the generic
        // DPAD click. An already claimed sequence still owes its release.
        if (!window.session.router().ownsSequence(InputRouter.Key.OK)
                && SearchEditorOwner.hasNativeEnter(activity, event)) return false;
        if (AndroidInputDispatcher.beginsFocusNavigationPress(event)) {
            window.session.prepareNavigationPress();
            if (TopNavigationTrace.enabled()) {
                return TopNavigationTrace.dispatch(window.session.regions(), window.dispatcher, event);
            }
        }
        // The router retains ownership of cancelled key sequences until release.
        return window.dispatcher.dispatch(event);
    }

    public BoundNavigationSession session() { return session; }

    /** Identity token for an actual native in-app dialog window. */
    public static final class ModalToken {
        private ModalToken() {}
    }

    public ModalToken pushModal() {
        return pushModal(session.regions().capture());
    }

    /** Exact native opener may capture before original focus clearing. Nested
     * dialogs preserve the first origin; route compatibility is checked on return. */
    public ModalToken pushModal(NavigationHistory.Frame origin) {
        if (closed) throw new IllegalStateException("Owning activity is closed");
        if (modals.isEmpty()) modalOrigin = origin;
        ModalToken token = new ModalToken();
        modals.add(token);
        updateOwnership();
        return token;
    }

    public boolean isTopModal(ModalToken token) {
        return !closed && token != null && !modals.isEmpty()
                && modals.get(modals.size() - 1) == token;
    }

    public void closeModal(ModalToken token) {
        if (closed || token == null || !modals.remove(token)) return;
        if (modals.isEmpty()) {
            NavigationHistory.Frame frame = modalOrigin;
            modalOrigin = null;
            // Binding is deferred until real window focus returns. If the route
            // changed while the dialog was open, the origin frame is discarded.
            session.regions().restore(frame);
        }
        updateOwnership();
    }

    /** Window-wide native handoff. Route owners should use the scoped overload instead. */
    public void setNativeInput(boolean nativeInput) {
        this.nativeInput = nativeInput;
        updateOwnership();
    }

    /** Native handoff declared by the exact live route owner, not a stale callback. */
    public boolean setNativeInput(BoundNavigationSession.Scope scope, boolean nativeInput) {
        updateOwnership();
        return session.setNativeInput(scope, nativeInput);
    }

    private void updateOwnership() {
        AccessibilityManager accessibility = (AccessibilityManager)
                activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (closed || nativeInput || !modals.isEmpty() || !isTelevision(activity) || activity.isFinishing() || activity.isDestroyed()
                || !root.isAttachedToWindow() || !root.hasWindowFocus()
                || (accessibility != null && accessibility.isTouchExplorationEnabled())) {
            session.suspend();
        } else {
            session.resume();
        }
    }

    private static boolean isTelevision(Activity activity) {
        return (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        updateOwnership();
        if (hasFocus) session.regions().reconcile();
    }

    @Override
    public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) {
            return;
        }
        observer = root.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        updateOwnership();
    }

    @Override
    public void onViewDetachedFromWindow(View view) {
        close();
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        WINDOWS.remove(activity, this);
        root.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) {
            observer.removeOnWindowFocusChangeListener(this);
        }
        observer = null;
        modals.clear();
        modalOrigin = null;
        session.close();
        dispatcher.detach();
    }
}
