package tv.applemusic.navigation.feed;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;

import tv.applemusic.navigation.diagnostics.NewEntryTrace;
import tv.applemusic.navigation.diagnostics.NewEntryTrace.Stage;
import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.position.PositionController;

/** Owns the actual native Retry CTA from the New and Radio error model branches. */
public final class FeedRetryOwner {
    private static final int REMEMBER_GROUP = 0x2348bbd1;
    private static final String LOG = "TVFeedRetryOwner";
    private static final String NEW = "com.apple.android.music.newtab.NewTabFragment";
    private static final String RADIO = "com.apple.android.music.radio3.RadioFragment";
    private static final String SCOPE = "error-content";
    private static final List<Tag> ACTIONS = new ArrayList<>();
    private static Api pinned;

    private FeedRetryOwner() {}

    public static void model(Object fragment, Object nativeState, Object retry) {
        if (Looper.myLooper() != Looper.getMainLooper() || fragment == null || nativeState == null) {
            return;
        }
        String owner = fragment.getClass().getName();
        String state = nativeState.getClass().getName();
        boolean successful = NEW.equals(owner) && "com.apple.android.music.newtab.f$c".equals(state)
                || RADIO.equals(owner) && "com.apple.android.music.radio3.g$c".equals(state);
        String route;
        if (NEW.equals(owner) && "com.apple.android.music.newtab.f$a".equals(state)) {
            NewEntryTrace.stage(Stage.MODEL_RETRY);
            route = "new:retry";
        } else if (RADIO.equals(owner) && "com.apple.android.music.radio3.g$a".equals(state)) {
            route = "radio:retry";
        } else if (successful) {
            if (NEW.equals(owner)) NewEntryTrace.stage(Stage.MODEL_CONTENT);
            route = null;
        } else {
            if (NEW.equals(owner)) NewEntryTrace.stage(Stage.MODEL_OTHER);
            return;
        }
        try {
            Object window = fragment.getClass().getMethod("getActivity").invoke(fragment);
            if (!(window instanceof Activity) || !isTv((Activity) window)) return;
            if (successful) {
                NativeFeedOrigin.model(fragment, nativeState, (Activity) window);
                return;
            }
            if (retry == null) return;
            for (Iterator<Tag> it = ACTIONS.iterator(); it.hasNext();) {
                Object existing = it.next().action.get();
                if (existing == null || existing == retry) it.remove();
            }
            ACTIONS.add(new Tag((Activity) window, retry, route));
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native feed Retry model unavailable", error);
        }
    }

    public static Object decorate(Object modifier, Object action, Object composer) {
        if (Looper.myLooper() != Looper.getMainLooper() || action == null) return modifier;
        Tag tag = find(action);
        if (tag == null) return modifier;
        Api api = null;
        boolean opened = false;
        try {
            if (pinned == null) pinned = new Api(composer.getClass().getClassLoader());
            api = pinned;
            Object view = api.consume.invoke(composer, api.localView);
            Activity owner = tag.window.get();
            if (owner == null || !(view instanceof View)) return modifier;
            View surface = (View) view;
            if (!surface.isAttachedToWindow() || !surface.getWindowToken()
                    .equals(owner.getWindow().getDecorView().getWindowToken())) return modifier;
            api.start.invoke(composer, REMEMBER_GROUP);
            opened = true;
            Object item = api.remembered.invoke(composer);
            Entry old = null;
            if (api.observer.isInstance(item) && Proxy.isProxyClass(item.getClass())) {
                InvocationHandler saved = Proxy.getInvocationHandler(item);
                if (saved instanceof Entry) old = (Entry) saved;
            }
            Entry entry = old;
            if (entry == null || !entry.route.equals(tag.route) || entry.surface.get() != surface) {
                entry = new Entry(api, owner, surface, tag.route, action);
                api.remember.invoke(composer, entry.observer);
            } else {
                entry.action = action;
            }
            Object request = api.requesterModifier.invoke(null, modifier, entry.requester);
            Object focus = api.focusModifier.invoke(null, request, entry.focusEvent);
            return api.graphics.invoke(null, focus, entry.visual);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native feed Retry focus unavailable", error);
            return modifier;
        } finally {
            if (opened) {
                try { api.end.invoke(composer); }
                catch (ReflectiveOperationException | RuntimeException error) {
                    throw new IllegalStateException("Unable to close native Retry group", error);
                }
            }
        }
    }

    private static Tag find(Object action) {
        for (Iterator<Tag> it = ACTIONS.iterator(); it.hasNext();) {
            Tag tag = it.next();
            Object current = tag.action.get();
            if (current == null || tag.window.get() == null) it.remove();
            else if (current == action) return tag;
        }
        return null;
    }

    private static boolean isTv(Activity activity) {
        return (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    private static final class Tag {
        final WeakReference<Activity> window;
        final WeakReference<Object> action;
        final String route;
        Tag(Activity window, Object action, String route) {
            this.window = new WeakReference<>(window);
            this.action = new WeakReference<>(action);
            this.route = route;
        }
    }

    private static final class Entry implements InvocationHandler {
        final Handler handler = new Handler(Looper.getMainLooper());
        final String route;
        final NavigationGraph.Key key;
        final WeakReference<Activity> window;
        final WeakReference<View> surface;
        final Api api;
        final Object requester, observer, focusEvent, visual, scaleState;
        Object action;
        boolean live, focused;
        WindowRouteCoordinator regions;
        WindowRouteCoordinator.Handle handle;
        NativeComposeControl control;

        Entry(Api api, Activity owner, View surface, String route, Object action) throws ReflectiveOperationException {
            this.api = api;
            this.route = route;
            this.action = action;
            this.window = new WeakReference<>(owner);
            this.surface = new WeakReference<>(surface);
            key = new NavigationGraph.Key(route + ":action", "retry");
            requester = api.requester.getConstructor().newInstance();
            scaleState = api.createState.invoke(null, 1f);
            observer = Proxy.newProxyInstance(api.observer.getClassLoader(), new Class<?>[]{api.observer}, this);
            focusEvent = api.callback((proxy, method, args) -> {
                focused = args[0] == api.active || args[0] == api.captured;
                if (control != null) control.onFocusChanged(focused);
                View view = this.surface.get();
                api.setState.invoke(scaleState, focused && view != null && !view.isInTouchMode() ? 1.07f : 1f);
                handler.post(this::reportFocus);
                return api.unit;
            });
            visual = api.callback((proxy, method, args) -> {
                float scale = (Float) api.getState.invoke(scaleState);
                api.scaleX.invoke(args[0], scale);
                api.scaleY.invoke(args[0], scale);
                return api.unit;
            });
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "NativeFeedRetry";
                // Pinned Compose RememberObserver dispatch.
                case "d":
                    live = true;
                    handler.post(this::bind);
                    return null;
                case "e":
                case "f":
                    live = false;
                    if (control != null) control.close();
                    if (handle != null) regions.remove(handle);
                    control = null;
                    handle = null;
                    return null;
                default: throw new IllegalStateException("Unexpected Retry lifecycle callback");
            }
        }

        void bind() {
            Activity owner = window.get();
            if (owner == null || !usable()) return;
            try {
                BoundNavigationSession session = AndroidWindowNavigation.forActivity(owner).session();
                regions = session.regions();
                RegisteredComponentAdapter adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
                adapter.registerContainer(key.group, new RegisteredComponentAdapter.Container() {
                    @Override public void materialize(int index, FocusController.Request request,
                            Consumer<Boolean> ready) { ready.accept(false); }
                    @Override public void cancel(FocusController.Request request) {}
                    @Override public void position(RegisteredComponentAdapter.Control target,
                            FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                        ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
                    }
                    @Override public int offset() { return 0; }
                });
                adapter.setModel(Collections.singletonMap(key, new RegisteredComponentAdapter.Slot(key.group, 0)));
                control = new NativeComposeControl(adapter, key, route, SCOPE, this::usable, this::activate,
                        new PinnedComposeRequester(requester));
                control.onFocusChanged(focused);
                NavigationGraph graph = new NavigationGraph.Builder(route, SCOPE)
                        .group(key.group, NavigationGraph.Layout.VERTICAL,
                                Collections.singletonList(new NavigationGraph.Node(key, "PRIMARY_FILLED", true)), key)
                        .entryItem(key).build();
                handle = regions.registerContent(graph, adapter, key, new WindowRouteCoordinator.Exits(
                        Collections.singleton(key), Collections.singleton(key.group),
                        Collections.emptySet(), Collections.singleton(key.group)));
                reportFocus();
            } catch (RuntimeException error) {
                if (control != null) control.close();
                if (handle != null) regions.remove(handle);
                control = null;
                handle = null;
                Log.w(LOG, "Native Retry binding unavailable", error);
            }
        }

        boolean usable() {
            View view = surface.get();
            return live && view != null && view.isAttachedToWindow() && view.isShown();
        }

        boolean activate() {
            if (!usable() || !focused) return false;
            try {
                api.action.invoke(action);
                return true;
            } catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(LOG, "Native Retry activation failed", error);
                return false;
            }
        }

        void reportFocus() {
            if (handle != null && regions.isRegistered(handle)) {
                regions.focused(handle, focused && usable() ? key : null);
                regions.reconcile();
            }
        }
    }

    static class Api {
        final Class<?> observer, function, requester;
        final Method start, end, remembered, remember, consume, action, requesterModifier, focusModifier;
        final Method createState, getState, setState, graphics, scaleX, scaleY;
        final Object localView, unit, active, captured;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> composer = Class.forName("z0.m", false, loader);
            observer = Class.forName("z0.Z0", false, loader);
            function = Class.forName("pi.l", false, loader);
            requester = Class.forName("T0.A", false, loader);
            start = composer.getMethod("P", int.class);
            end = composer.getMethod("J");
            remembered = composer.getMethod("C");
            remember = composer.getMethod("v", Object.class);
            consume = composer.getMethod("A", Class.forName("z0.z", false, loader));
            localView = Class.forName("androidx.compose.ui.platform.AndroidCompositionLocals_androidKt", false, loader)
                    .getField("f").get(null);
            action = Class.forName("pi.a", false, loader).getMethod("invoke");
            requesterModifier = Class.forName("T0.D", false, loader).getMethod("a", modifier, requester);
            focusModifier = Class.forName("T0.e", false, loader).getMethod("a", modifier, function);
            createState = Class.forName("Fi.N", false, loader).getMethod("n", Object.class);
            getState = Class.forName("z0.A1", false, loader).getMethod("getValue");
            setState = Class.forName("z0.p0", false, loader).getMethod("setValue", Object.class);
            graphics = Class.forName("V0.M", false, loader).getMethod("a", modifier, function);
            Class<?> layer = Class.forName("V0.N", false, loader);
            scaleX = layer.getMethod("t0", float.class);
            scaleY = layer.getMethod("g1", float.class);
            unit = Class.forName("kotlin.Unit", false, loader).getField("a").get(null);
            Class<?> state = Class.forName("T0.H", false, loader);
            active = state.getField("Active").get(null);
            captured = state.getField("Captured").get(null);
        }

        Object callback(InvocationHandler invoke) {
            return Proxy.newProxyInstance(function.getClassLoader(), new Class<?>[]{function}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == args[0];
                    case "toString": return "NativeFeedRetry";
                    case "invoke": return invoke.invoke(proxy, method, args);
                    default: throw new IllegalStateException("Unexpected Retry modifier callback");
                }
            });
        }
    }
}
