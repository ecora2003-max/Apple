package tv.applemusic.navigation.host;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.input.AndroidInputDispatcher;
import tv.applemusic.navigation.input.InputRouter;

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
        // The router retains ownership of cancelled key sequences until release.
        return window.dispatcher.dispatch(event);
    }

    public BoundNavigationSession session() { return session; }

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
        if (closed || nativeInput || !isTelevision(activity) || activity.isFinishing() || activity.isDestroyed()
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
        session.close();
        dispatcher.detach();
    }
}
