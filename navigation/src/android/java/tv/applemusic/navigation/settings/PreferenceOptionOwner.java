package tv.applemusic.navigation.settings;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.position.PositionController;

/** Native settings options, with original selection and validation. */
public final class PreferenceOptionOwner {
    private static final String TAG = "TVPreferenceOptions";
    private static final String SOURCE = "com.apple.android.music.settings2.fragment.ListPreferenceFragment$a";
    private static final String AUDIO_SOURCE =
            "com.apple.android.music.settings2.fragment.AudioQualityOptionsSettingsFragment";
    private static final String AUDIO_CALLBACK = "U5.z";
    private static final String AUDIO_VALUE = "com.apple.android.music.playback.model.AudioQuality";
    private static final List<Source> SOURCES = new ArrayList<>();
    // A callback or a remembered row can be replaced while this same native page stays open.
    private static final Map<Object, WeakReference<View>> ENTERED = new WeakHashMap<>();
    private static final int REMEMBER = 0x48bd940a;
    private static int nextId;
    private static Api api;

    private PreferenceOptionOwner() {}

    /** Only this native page producer marks its actual list and original callback. */
    public static void model(Object producer, Object callback) {
        if (!main() || producer == null || callback == null || !SOURCE.equals(producer.getClass().getName())) return;
        try {
            Object fragment = field(producer, "b");
            Object preferences = field(producer, "a");
            Object preference = field(fragment, "f");
            if (!(preference instanceof String) || ((String) preference).isEmpty()) return;
            register(fragment, preferences, callback);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Original preference model unavailable", error);
        }
    }

    /** Mark the native Audio Quality producer's options, current value and original selection callback. */
    public static void audioQualityModel(Object fragment, Object preferences, Object callback, Object selected) {
        if (!main() || fragment == null || callback == null || !AUDIO_SOURCE.equals(fragment.getClass().getName())
                || !AUDIO_CALLBACK.equals(callback.getClass().getName()) || selected == null
                || !AUDIO_VALUE.equals(selected.getClass().getName())) return;
        try {
            if (Integer.valueOf(11).equals(field(callback, "a")) && field(callback, "b") == fragment) {
                register(fragment, preferences, callback);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Original audio quality options unavailable", error);
        }
    }

    private static void register(Object fragment, Object preferences, Object callback)
            throws ReflectiveOperationException {
        if (!(preferences instanceof List)) return;
        Object activity = call(fragment, "getActivity");
        if (!(activity instanceof Activity)) return;
        Activity host = (Activity) activity;
        if ((host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                != Configuration.UI_MODE_TYPE_TELEVISION) return;
        Source source = find(callback);
        if (source == null) {
            source = new Source(fragment, host, callback, "preference/" + ++nextId);
            SOURCES.add(source);
        }
        source.model((List<?>) preferences);
    }

    /** Insert before the original selectable modifier; preserve the original selected flag, role and onClick. */
    public static Object decorate(Object modifier, Object option, Object click, Object composer, Object callback) {
        if (!main() || option == null || click == null || callback == null) return modifier;
        Source source = find(callback);
        if (source == null) return modifier;
        Slot slot = source.slots.get(option);
        if (slot == null) return modifier;
        try {
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            Object view = api.consume.invoke(composer, api.localView);
            Activity activity = source.activity.get();
            if (!(view instanceof View) || activity == null || ((View) view).getRootView()
                    != activity.getWindow().getDecorView().getRootView()) return modifier;
            api.start.invoke(composer, REMEMBER);
            try {
                Object value = api.remembered.invoke(composer);
                Row row = null;
                if (value != null && api.observer.isInstance(value) && Proxy.isProxyClass(value.getClass())) {
                    InvocationHandler handler = Proxy.getInvocationHandler(value);
                    if (handler instanceof Row) row = (Row) handler;
                }
                if (row == null || row.source != source || row.option != option || !row.slot.equals(slot)) {
                    row = new Row(source, option, slot, (View) view, click);
                    api.remember.invoke(composer, row.observer);
                } else row.click = click;
                Object requested = api.requesterModifier.invoke(null, modifier, row.requester);
                Object observed = api.focusModifier.invoke(null, requested, row.focus);
                if (Boolean.TRUE.equals(api.getState.invoke(row.tint)) && !((View) view).isInTouchMode()) {
                    return api.background.invoke(null, observed, 0x90a7a7aa00000000L, api.rounded);
                }
                return observed;
            } finally { api.end.invoke(composer); }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Original preference option unavailable", error);
            return modifier;
        }
    }

    private static boolean main() { return Looper.myLooper() == Looper.getMainLooper(); }
    private static Object field(Object target, String name) throws ReflectiveOperationException {
        return target.getClass().getField(name).get(target);
    }
    private static Object call(Object target, String name) throws ReflectiveOperationException {
        return target.getClass().getMethod(name).invoke(target);
    }

    private static Source find(Object callback) {
        for (Iterator<Source> i = SOURCES.iterator(); i.hasNext();) {
            Source source = i.next();
            Object candidate = source.callback.get();
            if (candidate == null || source.activity.get() == null || source.fragment.get() == null) {
                // Composition is still executing; retire focus ownership later.
                source.main.post(source::release);
                i.remove();
            } else if (candidate == callback) return source;
        }
        return null;
    }

    private static final class Slot {
        final NavigationGraph.Key key;
        final int index;
        Slot(NavigationGraph.Key key, int index) { this.key = key; this.index = index; }
        @Override public boolean equals(Object other) {
            return other instanceof Slot && index == ((Slot) other).index && key.equals(((Slot) other).key);
        }
        @Override public int hashCode() { return 31 * key.hashCode() + index; }
    }

    private static final class Source {
        final WeakReference<Object> fragment, callback;
        final WeakReference<Activity> activity;
        final String group;
        final Handler main = new Handler(Looper.getMainLooper());
        final Map<Object, Slot> slots = new IdentityHashMap<>();
        final Set<Row> rows = Collections.newSetFromMap(new IdentityHashMap<Row, Boolean>());
        List<Row> bound = Collections.emptyList();
        List<NavigationGraph.Key> keys = Collections.emptyList();
        WindowRouteCoordinator coordinator;
        WindowRouteCoordinator.Handle handle;
        boolean queued;
        WeakReference<View> openingRoot = new WeakReference<>(null);
        ViewTreeObserver observer;
        final ViewTreeObserver.OnWindowFocusChangeListener focusWindow = hasFocus -> post();
        final ViewTreeObserver.OnGlobalLayoutListener layout = this::post;

        void watch(View host) {
            ViewTreeObserver next = host == null ? null : host.getViewTreeObserver();
            if (observer == next) return;
            if (observer != null && observer.isAlive()) {
                observer.removeOnWindowFocusChangeListener(focusWindow);
                observer.removeOnGlobalLayoutListener(layout);
            }
            observer = next != null && next.isAlive() ? next : null;
            if (observer != null) {
                observer.addOnWindowFocusChangeListener(focusWindow);
                observer.addOnGlobalLayoutListener(layout);
            }
        }

        Source(Object fragment, Activity activity, Object callback, String group) {
            this.fragment = new WeakReference<>(fragment);
            this.activity = new WeakReference<>(activity);
            this.callback = new WeakReference<>(callback);
            this.group = group;
        }

        void model(List<?> values) throws ReflectiveOperationException {
            List<Object> nativeValues = new ArrayList<>();
            for (Object option : values) {
                if (option == null || !"Ra.P".equals(option.getClass().getName())) {
                    nativeValues.clear();
                    break;
                }
                nativeValues.add(field(option, "a"));
            }
            List<String> identities = PreferenceOptionOrder.keys(nativeValues);
            List<NavigationGraph.Key> order = new ArrayList<>();
            slots.clear();
            if (identities.size() == values.size()) {
                for (int i = 0; i < identities.size(); i++) {
                    NavigationGraph.Key key = new NavigationGraph.Key(group, identities.get(i));
                    slots.put(values.get(i), new Slot(key, i));
                    order.add(key);
                }
            }
            keys = order;
            post();
        }

        void post() {
            if (queued) return;
            queued = true;
            main.post(() -> { queued = false; reconcile(); });
        }

        void reconcile() {
            try {
                Activity host = activity.get();
                Object page = fragment.get();
                if (host == null || host.isDestroyed() || host.isFinishing() || page == null
                        || !Boolean.TRUE.equals(call(page, "isResumed"))
                        || Boolean.TRUE.equals(call(page, "isHidden")) || keys.isEmpty()) { release(); return; }
                Map<NavigationGraph.Key, Row> live = new LinkedHashMap<>();
                Row focused = null;
                for (Row row : rows) {
                    if (!row.usable()) continue;
                    if (live.put(row.slot.key, row) != null) { release(); return; }
                    if (row.focused) {
                        if (focused != null) { release(); return; }
                        focused = row;
                    }
                }
                if (live.size() != keys.size() || !live.keySet().containsAll(keys)) { release(); return; }
                List<Row> ordered = new ArrayList<>();
                for (NavigationGraph.Key key : keys) ordered.add(live.get(key));
                View root = (View) call(page, "getView");
                if (root == null || !root.isShown() || !root.isAttachedToWindow()) { release(); return; }
                WeakReference<View> entered = ENTERED.get(page);
                boolean initial = entered == null || entered.get() != root;
                if (handle == null || !bound.equals(ordered) || !coordinator.isRegistered(handle)) {
                    release();
                    if (!initial && focused == null) return;
                    bind(host, ordered, initial ? keys.get(0) : focused.slot.key);
                }
                if (initial) {
                    if (!root.isLaidOut() || !host.hasWindowFocus()) return;
                    openingRoot = new WeakReference<>(root);
                    // Registration alone can adopt an already focused native option.
                    // Confirm the first actual selectable before marking this view as entered.
                    BoundNavigationSession session = AndroidWindowNavigation.forActivity(host).session();
                    NavigationGraph.Key first = keys.get(0);
                    if (!session.focus().hasPendingFocus() && (focused == null || !first.equals(focused.slot.key)
                            || !coordinator.ownsInput(handle))) coordinator.requestEntry(handle);
                    if (first.equals(session.focus().confirmedFocus()) && ordered.get(0).focused
                            && coordinator.ownsInput(handle)) ENTERED.put(page, new WeakReference<>(root));
                    return;
                }
                if (focused != null) coordinator.focused(handle, focused.slot.key);
                coordinator.reconcile();
            } catch (ReflectiveOperationException | RuntimeException error) {
                release();
                Log.w(TAG, "Preference focus region unavailable", error);
            }
        }

        void bind(Activity activity, List<Row> ordered, NavigationGraph.Key entry) {
            BoundNavigationSession session = AndroidWindowNavigation.forActivity(activity).session();
            coordinator = session.regions();
            RegisteredComponentAdapter adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
            adapter.registerContainer(group, new RegisteredComponentAdapter.Container() {
                @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                    ready.accept(false); // all options share one eagerly composed native list item
                }
                @Override public void cancel(FocusController.Request request) {}
                @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                        Consumer<RegisteredComponentAdapter.Plan> ready) {
                    // Original Compose selectable brings the focused option into view.
                    ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
                }
                @Override public int offset() { return 0; }
            });
            List<NavigationGraph.Node> nodes = new ArrayList<>();
            Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> model = new LinkedHashMap<>();
            for (Row row : ordered) {
                nodes.add(new NavigationGraph.Node(row.slot.key, "PREFERENCE", true));
                model.put(row.slot.key, new RegisteredComponentAdapter.Slot(group, row.slot.index));
            }
            adapter.setModel(model);
            bound = ordered;
            for (Row row : bound) {
                row.control = new NativeComposeControl(adapter, row.slot.key, group, group, row::usable, row::activate,
                        new PinnedComposeRequester(row.requester));
                row.control.onFocusChanged(row.focused);
            }
            NavigationGraph graph = new NavigationGraph.Builder(group, group)
                    .group(group, NavigationGraph.Layout.VERTICAL, nodes, entry).entryItem(entry).build();
            handle = coordinator.registerContent(graph, adapter, entry,
                    new WindowRouteCoordinator.Exits(Collections.singleton(keys.get(0)), Collections.emptySet(),
                            Collections.emptySet(), Collections.emptySet()));
        }

        void release() {
            if (handle != null) coordinator.remove(handle);
            handle = null;
            coordinator = null;
            for (Row row : bound) row.close();
            bound = Collections.emptyList();
        }
    }

    private static final class Row implements InvocationHandler {
        final Source source;
        final Object option;
        final Slot slot;
        final WeakReference<View> view;
        final Object observer, requester, focus, tint;
        Object click;
        NativeComposeControl control;
        boolean attached, focused;

        Row(Source source, Object option, Slot slot, View view, Object click) throws ReflectiveOperationException {
            this.source = source;
            this.option = option;
            this.slot = slot;
            this.view = new WeakReference<>(view);
            this.click = click;
            observer = Proxy.newProxyInstance(api.observer.getClassLoader(), new Class<?>[]{api.observer}, this);
            requester = api.requester.getConstructor().newInstance();
            tint = api.createState.invoke(null, false);
            focus = api.callback((proxy, method, args) -> {
                focused = args[0] == api.active || args[0] == api.captured;
                if (control != null) control.onFocusChanged(focused);
                View opening = source.openingRoot.get();
                Object page = source.fragment.get();
                if (focused && opening != null && page != null && !source.keys.isEmpty()
                        && source.keys.get(0).equals(slot.key) && source.handle != null && opening.isShown()) {
                    ENTERED.put(page, new WeakReference<>(opening));
                    source.openingRoot.clear();
                }
                api.setState.invoke(tint, focused);
                source.post();
                return api.unit;
            });
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "NativePreferenceOption";
                case "d":
                    attached = true;
                    source.rows.add(this);
                    source.watch(view.get());
                    source.post();
                    return null;
                case "e":
                case "f":
                    attached = false;
                    source.rows.remove(this);
                    if (source.rows.isEmpty()) source.watch(null);
                    close();
                    source.post();
                    return null;
                default: throw new IllegalStateException("Unexpected preference option lifecycle");
            }
        }

        boolean usable() {
            View current = view.get();
            return attached && slot.equals(source.slots.get(option)) && current != null
                    && current.isAttachedToWindow() && current.isShown();
        }

        boolean activate() {
            if (!focused || !usable()) return false;
            try { api.action.invoke(click); return true; }
            catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(TAG, "Original preference option click failed", error);
                return false;
            }
        }

        void close() {
            if (control != null) control.close();
            control = null;
        }
    }

    private static final class Api {
        final Class<?> observer, requester, function;
        final Method start, end, remembered, remember, consume, action, requesterModifier, focusModifier;
        final Method createState, getState, setState, background;
        final Object localView, active, captured, unit, rounded;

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
            background = Class.forName("K.v", false, loader).getMethod("b", modifier, long.class,
                    Class.forName("V0.g0", false, loader));
            rounded = Class.forName("a0.h", false, loader).getMethod("a", float.class).invoke(null, 8f);
            unit = Class.forName("kotlin.Unit", false, loader).getField("a").get(null);
            Class<?> state = Class.forName("T0.H", false, loader);
            active = state.getField("Active").get(null);
            captured = state.getField("Captured").get(null);
        }

        Object callback(InvocationHandler handler) {
            return Proxy.newProxyInstance(function.getClassLoader(), new Class<?>[]{function}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == args[0];
                    case "toString": return "NativePreferenceFocus";
                    case "invoke": return handler.invoke(proxy, method, args);
                    default: throw new IllegalStateException("Unexpected preference modifier callback");
                }
            });
        }
    }
}
