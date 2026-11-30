package tv.applemusic.navigation.feed;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory.Frame;
import tv.applemusic.navigation.WindowRouteCoordinator;

/** Connects the original New or Radio fragment visibility to its saved focus position. */
final class NativeFeedOrigin {
    private static final String TAG = "TVFeedReturn";
    private static final Map<Object, NativeFeedOrigin> FRAGMENTS = new WeakHashMap<>();

    private final WeakReference<Object> fragment;
    private final WeakReference<Activity> activity;
    private final FeedReturnPoint point;
    private final Method getActivity, getView, isResumed, isHidden;
    private final List<Watch> watchers = new ArrayList<>();
    private WeakReference<Object> model = new WeakReference<>(null);
    private boolean destroyed;

    static void model(Object fragment, Object model, Activity activity) throws ReflectiveOperationException {
        NativeFeedOrigin origin = FRAGMENTS.get(fragment);
        if (origin == null || origin.activity.get() != activity) {
            origin = new NativeFeedOrigin(fragment, activity);
            FRAGMENTS.put(fragment, origin);
        }
        origin.model = new WeakReference<>(model);
    }

    static NativeFeedOrigin find(Object model, Activity activity) {
        NativeFeedOrigin found = null;
        for (NativeFeedOrigin origin : FRAGMENTS.values()) {
            if (origin.model.get() == model && !origin.destroyed && origin.activity.get() == activity) {
                if (found != null) return null;
                found = origin;
            }
        }
        return found;
    }

    private NativeFeedOrigin(Object fragment, Activity activity) throws ReflectiveOperationException {
        this.fragment = new WeakReference<>(fragment);
        this.activity = new WeakReference<>(activity);
        point = new FeedReturnPoint(fragment, activity);
        Class<?> type = fragment.getClass();
        getActivity = type.getMethod("getActivity");
        getView = type.getMethod("getView");
        isResumed = type.getMethod("isResumed");
        isHidden = type.getMethod("isHidden");
        ClassLoader loader = type.getClassLoader();
        Class<?> lifecycle = Class.forName("androidx.lifecycle.u", false, loader);
        Class<?> observer = Class.forName("androidx.lifecycle.A", false, loader);
        Object target = type.getMethod("getLifecycle").invoke(fragment);
        Object listener = Proxy.newProxyInstance(loader, new Class<?>[]{observer}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "NativeFeedReturnObserver";
                case "c": lifecycleChanged(((Enum<?>) args[1]).name()); return null;
                default: throw new IllegalStateException("Unexpected native fragment lifecycle callback");
            }
        });
        lifecycle.getMethod("a", Class.forName("androidx.lifecycle.B", false, loader)).invoke(target, listener);
    }

    private void lifecycleChanged(String event) {
        if ("ON_PAUSE".equals(event) || "ON_STOP".equals(event)) markDeparture();
        if ("ON_DESTROY".equals(event)) {
            destroyed = true;
            FRAGMENTS.values().removeIf(origin -> origin == this);
        }
        for (Watch watch : new ArrayList<>(watchers)) watch.changed.run();
    }

    boolean ownsVisibleView(View surface) {
        View root = visibleRoot();
        if (root == null) return false;
        if (root == surface) return true;
        for (ViewParent parent = surface.getParent(); parent instanceof View; parent = parent.getParent()) {
            if (root == parent) return true;
        }
        return false;
    }

    private boolean visible() { return visibleRoot() != null; }

    private View visibleRoot() {
        Object source = fragment.get();
        Activity owner = activity.get();
        if (destroyed || source == null || owner == null) return null;
        try {
            Object view = getView.invoke(source);
            if (!(view instanceof View) || getActivity.invoke(source) != owner
                    || !Boolean.TRUE.equals(isResumed.invoke(source)) || Boolean.TRUE.equals(isHidden.invoke(source))) {
                return null;
            }
            View root = (View) view;
            return root.isAttachedToWindow() && root.isShown() ? root : null;
        } catch (ReflectiveOperationException error) {
            Log.w(TAG, "Original feed visibility unavailable", error);
            return null;
        }
    }

    private void markDeparture() { point.obscured(fragment.get(), activity.get()); }

    void beforeActivation(WindowRouteCoordinator regions, WindowRouteCoordinator.Handle handle, Key key) {
        if (regions != null && regions.ownsInput(handle) && visible()) {
            point.capture(fragment.get(), activity.get(), key, regions.capture());
        }
    }

    void nativeFocus(Key key) { point.focusedWithinOrigin(key); }

    Frame ready(Predicate<Key> available) {
        Activity owner = activity.get();
        return owner != null && owner.hasWindowFocus() && visible()
                ? point.ready(fragment.get(), owner, available) : null;
    }

    void restored(Frame frame) { point.restored(frame); }

    Watch watch(View view, Runnable changed) {
        return watch(view, changed, null);
    }

    Watch watch(View view, Runnable changed, Runnable windowFocusLost) {
        if (view == null) return null;
        Watch watch = new Watch(view, changed, windowFocusLost);
        watchers.add(watch);
        view.addOnAttachStateChangeListener(watch);
        if (view.isAttachedToWindow()) watch.onViewAttachedToWindow(view);
        return watch;
    }

    final class Watch implements View.OnAttachStateChangeListener, AutoCloseable {
        final View view;
        final Runnable changed;
        final ViewTreeObserver.OnGlobalLayoutListener layout = this::check;
        final ViewTreeObserver.OnWindowFocusChangeListener windowFocus;
        ViewTreeObserver observer;
        boolean known, shown;

        Watch(View view, Runnable changed, Runnable windowFocusLost) {
            this.view = view;
            this.changed = changed;
            windowFocus = focused -> {
                if (!focused && windowFocusLost != null) windowFocusLost.run();
                check();
                if (focused) changed.run();
            };
        }

        void check() {
            boolean now = visible();
            if (known && shown == now) return;
            known = true;
            shown = now;
            if (!now) markDeparture();
            changed.run();
        }

        @Override public void onViewAttachedToWindow(View ignored) {
            observer = view.getViewTreeObserver();
            observer.addOnGlobalLayoutListener(layout);
            observer.addOnWindowFocusChangeListener(windowFocus);
            check();
        }

        @Override public void onViewDetachedFromWindow(View ignored) {
            unobserve();
            check();
        }

        private void unobserve() {
            if (observer != null && observer.isAlive()) {
                observer.removeOnGlobalLayoutListener(layout);
                observer.removeOnWindowFocusChangeListener(windowFocus);
            }
            observer = null;
        }

        @Override public void close() {
            unobserve();
            view.removeOnAttachStateChangeListener(this);
            watchers.remove(this);
        }
    }
}
