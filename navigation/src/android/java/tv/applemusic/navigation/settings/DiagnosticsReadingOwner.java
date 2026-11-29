package tv.applemusic.navigation.settings;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.mode.ViewportReadingMode;
import tv.applemusic.navigation.position.PositionController;

/** Focuses the original scrollable diagnostics viewport and reads its real ScrollState. */
public final class DiagnosticsReadingOwner implements InvocationHandler, View.OnAttachStateChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener, ViewTreeObserver.OnGlobalLayoutListener {
    private static final String FRAGMENT = "com.apple.android.music.settings2.fragment.DiagnosticsFragment";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Api api;
    private static long nextRoute;

    private final Activity activity;
    private final Object fragment, nativeState, requester, focusCallback, observer;
    private final View view;
    private final ScrollState scroll;
    private final String route = "diagnostics/" + ++nextRoute;
    private final NavigationGraph.Key viewport = new NavigationGraph.Key(route, "viewport");
    private final Runnable reconcile = this::update;
    private final ViewportReadingMode mode = new ViewportReadingMode(this::ownsReading,
            this::scroll, this::leaveReading);

    private WindowRouteCoordinator regions;
    private WindowRouteCoordinator.Handle content, reading;
    private RegisteredComponentAdapter adapter;
    private NativeComposeControl control;
    private ViewTreeObserver viewObserver;
    private ValueAnimator animation;
    private boolean remembered, focused, requested;

    /** Add focus observation before the existing vertical-scroll Modifier supplies its own focus target. */
    public static Object decorate(Object modifier, Object fragment, Object state, Object composer) {
        if (Looper.myLooper() != Looper.getMainLooper() || fragment == null || state == null
                || !FRAGMENT.equals(fragment.getClass().getName()) || !"K.j1".equals(state.getClass().getName())) {
            return modifier;
        }
        try {
            Object ownerActivity = fragment.getClass().getMethod("getActivity").invoke(fragment);
            if (!(ownerActivity instanceof Activity)) return modifier;
            Activity activity = (Activity) ownerActivity;
            if ((activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                    != Configuration.UI_MODE_TYPE_TELEVISION) return modifier;
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            Object candidate = api.consume.invoke(composer, api.localView);
            if (!(candidate instanceof View)) return modifier;
            View view = (View) candidate;
            api.start.invoke(composer, 0x05db74d1);
            try {
                Object saved = api.read.invoke(composer);
                DiagnosticsReadingOwner owner = null;
                if (saved != null && api.lifecycle.isInstance(saved) && Proxy.isProxyClass(saved.getClass())) {
                    InvocationHandler handler = Proxy.getInvocationHandler(saved);
                    if (handler instanceof DiagnosticsReadingOwner) owner = (DiagnosticsReadingOwner) handler;
                }
                if (owner == null || owner.fragment != fragment || owner.nativeState != state || owner.view != view) {
                    owner = new DiagnosticsReadingOwner(activity, fragment, state, view);
                    api.remember.invoke(composer, owner.observer);
                }
                Object target = api.requestModifier.invoke(null, modifier, owner.requester);
                return api.focusModifier.invoke(null, target, owner.focusCallback);
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException mismatch) {
            return modifier;
        }
    }

    private DiagnosticsReadingOwner(Activity activity, Object fragment, Object state, View view)
            throws ReflectiveOperationException {
        this.activity = activity;
        this.fragment = fragment;
        nativeState = state;
        this.view = view;
        scroll = new ScrollState(state);
        requester = api.requester.getConstructor().newInstance();
        observer = Proxy.newProxyInstance(api.lifecycle.getClassLoader(), new Class<?>[]{api.lifecycle}, this);
        focusCallback = Proxy.newProxyInstance(api.callback.getClassLoader(), new Class<?>[]{api.callback}, this);
    }

    @Override public Object invoke(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "d":
                remembered = true;
                view.addOnAttachStateChangeListener(this);
                if (view.isAttachedToWindow()) onViewAttachedToWindow(view);
                return null;
            case "e":
            case "f":
                remembered = false;
                view.removeOnAttachStateChangeListener(this);
                onViewDetachedFromWindow(view);
                return null;
            case "invoke":
                focused = args[0] == api.active || args[0] == api.captured;
                if (control != null) control.onFocusChanged(focused);
                post();
                return api.unit;
            case "hashCode": return System.identityHashCode(proxy);
            case "equals": return proxy == args[0];
            case "toString": return "DiagnosticsViewportFocus";
            default: throw new IllegalStateException("Unexpected diagnostics lifecycle callback");
        }
    }

    @Override public void onViewAttachedToWindow(View attached) {
        if (viewObserver != null || view.getRootView() != activity.getWindow().getDecorView().getRootView()) return;
        viewObserver = view.getViewTreeObserver();
        viewObserver.addOnWindowFocusChangeListener(this);
        viewObserver.addOnGlobalLayoutListener(this);
        post();
    }

    @Override public void onViewDetachedFromWindow(View detached) {
        MAIN.removeCallbacks(reconcile);
        if (viewObserver != null && viewObserver.isAlive()) {
            viewObserver.removeOnWindowFocusChangeListener(this);
            viewObserver.removeOnGlobalLayoutListener(this);
        }
        viewObserver = null;
        release();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        if (!hasFocus) stop();
        post();
    }

    @Override public void onGlobalLayout() { post(); }

    private void post() {
        MAIN.removeCallbacks(reconcile);
        MAIN.post(reconcile);
    }

    private void update() {
        if (!remembered || viewObserver == null) return;
        try {
            if (!usable() || !scroll.canRead()) {
                release();
                return;
            }
            if (content == null) publish();
            if (!focused || !view.hasWindowFocus()) leaveReading();
            if (focused) {
                requested = true;
                regions.focused(reading == null ? content : reading, viewport);
            } else if (!requested && view.hasWindowFocus() && !view.isInTouchMode()) {
                requested = regions.requestEntry(content);
            }
            regions.reconcile();
        } catch (RuntimeException unavailable) {
            release();
        }
    }

    private void publish() {
        AndroidWindowNavigation window = AndroidWindowNavigation.forActivity(activity);
        regions = window.session().regions();
        adapter = new RegisteredComponentAdapter(window.session().focus(), new PositionController());
        adapter.registerContainer(route, new RegisteredComponentAdapter.Container() {
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> done) {
                done.accept(false);
            }
            @Override public void cancel(FocusController.Request request) {}
            @Override public void position(RegisteredComponentAdapter.Control target,
                    FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
            }
            @Override public int offset() { return scroll.current(); }
        });
        adapter.setModel(Collections.singletonMap(viewport, new RegisteredComponentAdapter.Slot(route, 0)));
        control = new NativeComposeControl(adapter, viewport, route, route, this::usable, this::enterReading,
                new PinnedComposeRequester(requester));
        control.onFocusChanged(focused);
        WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(Collections.singleton(viewport),
                Collections.emptySet(), Collections.emptySet(), Collections.emptySet());
        content = regions.registerContent(graph(route), adapter, viewport, exits);
    }

    private NavigationGraph graph(String page) {
        NavigationGraph.Node node = new NavigationGraph.Node(viewport, "READ", true);
        return new NavigationGraph.Builder(page, page)
                .group(route, NavigationGraph.Layout.EXPLICIT, Collections.singletonList(node), viewport)
                .entryItem(viewport).build();
    }

    private boolean usable() {
        if (!remembered || !view.isAttachedToWindow() || !view.isShown() || activity.isDestroyed()
                || activity.isFinishing()) return false;
        AccessibilityManager accessibility = view.getContext().getSystemService(AccessibilityManager.class);
        if (accessibility != null && accessibility.isTouchExplorationEnabled()) return false;
        try {
            return Boolean.TRUE.equals(fragment.getClass().getMethod("isResumed").invoke(fragment))
                    && !Boolean.TRUE.equals(fragment.getClass().getMethod("isHidden").invoke(fragment));
        } catch (ReflectiveOperationException mismatch) { return false; }
    }

    private boolean enterReading() {
        if (!focused || !view.hasWindowFocus() || !scroll.canRead() || reading != null
                || !regions.ownsInput(content) || !regions.canRegisterPanel()) return false;
        reading = regions.registerPanel(graph(route + "/read"), adapter, viewport, mode);
        return true;
    }

    private boolean ownsReading() {
        return reading != null && focused && view.hasWindowFocus() && usable() && regions.ownsInput(reading);
    }

    private void scroll(int direction) {
        stop();
        int current = scroll.current();
        int distance = Math.max(1, Math.round(scroll.viewport() * .6f));
        int target = (int) Math.max(0, Math.min(scroll.maximum(), current + (long) direction * distance));
        if (current == target || scroll.busy()) return;
        if (!ValueAnimator.areAnimatorsEnabled()) {
            scroll.move(target);
            return;
        }
        animation = ValueAnimator.ofInt(current, target);
        animation.setDuration(140L);
        animation.addUpdateListener(frame -> {
            if (!ownsReading() || scroll.busy()) stop();
            else scroll.move((Integer) frame.getAnimatedValue());
        });
        animation.start();
    }

    private void stop() {
        if (animation == null) return;
        ValueAnimator old = animation;
        animation = null;
        old.cancel();
    }

    private void leaveReading() {
        stop();
        if (reading != null) regions.remove(reading);
        reading = null;
    }

    private void release() {
        leaveReading();
        if (content != null) regions.remove(content);
        if (control != null) control.close();
        content = null;
        control = null;
        requested = false;
    }

    private static final class ScrollState {
        final Object state;
        final Field value, viewport, limit;
        final Method getInt, busy, consume;

        ScrollState(Object state) throws ReflectiveOperationException {
            this.state = state;
            Class<?> type = state.getClass();
            value = type.getField("a");
            viewport = type.getField("b");
            limit = type.getField("e");
            getInt = Class.forName("z0.n1", false, type.getClassLoader()).getMethod("n");
            busy = type.getMethod("b");
            consume = type.getMethod("e", float.class);
        }

        int current() { return measure(value); }
        int viewport() { return measure(viewport); }
        int maximum() { return measure(limit); }
        boolean canRead() {
            int maximum = maximum();
            return viewport() > 0 && maximum > 0 && maximum < Integer.MAX_VALUE;
        }
        boolean busy() {
            try { return Boolean.TRUE.equals(busy.invoke(state)); }
            catch (ReflectiveOperationException mismatch) { return true; }
        }
        void move(int target) {
            try { consume.invoke(state, (float) (target - current())); }
            catch (ReflectiveOperationException ignored) { /* The native state is unavailable. */ }
        }
        int measure(Field metric) {
            try { return (int) getInt.invoke(metric.get(state)); }
            catch (ReflectiveOperationException mismatch) { return 0; }
        }
    }

    private static final class Api {
        final Class<?> lifecycle, requester, callback;
        final Method start, end, read, remember, consume, requestModifier, focusModifier;
        final Object localView, active, captured, unit;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> composer = Class.forName("z0.m", false, loader);
            lifecycle = Class.forName("z0.Z0", false, loader);
            requester = Class.forName("T0.A", false, loader);
            callback = Class.forName("pi.l", false, loader);
            start = composer.getMethod("P", int.class);
            end = composer.getMethod("J");
            read = composer.getMethod("C");
            remember = composer.getMethod("v", Object.class);
            consume = composer.getMethod("A", Class.forName("z0.z", false, loader));
            localView = Class.forName("androidx.compose.ui.platform.AndroidCompositionLocals_androidKt", false, loader)
                    .getField("f").get(null);
            requestModifier = Class.forName("T0.D", false, loader).getMethod("a", modifier, requester);
            focusModifier = Class.forName("T0.e", false, loader).getMethod("a", modifier, callback);
            Class<?> focusState = Class.forName("T0.H", false, loader);
            active = focusState.getField("Active").get(null);
            captured = focusState.getField("Captured").get(null);
            unit = Class.forName("kotlin.Unit", false, loader).getField("a").get(null);
        }
    }
}
