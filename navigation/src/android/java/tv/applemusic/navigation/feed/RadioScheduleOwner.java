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
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.compose.ComposeMediaStack;

/** Binds the original Radio schedule's chronological list and station grid renderers. */
public final class RadioScheduleOwner {
    private static final String LOG = "TVRadioSchedule";
    private static final String ROUTE = "radio:schedule";
    private static final String SCOPE = "stacked-list";
    private static final String GROUP = "radio:schedule-rows";
    private static final int REMEMBER_LIST = 0x53c24106;
    private static final int REMEMBER_ROW = 0x41e3a179;
    private static final List<Source> SOURCES = new ArrayList<>();
    private static Api api;

    private RadioScheduleOwner() {}

    /** Before v1 hands the actual list, station identifier and lockup continuation to K3. */
    public static void model(Object fragment, Object rows, Object action, Object identifier) {
        if (!mainThread() || !(rows instanceof List) || action == null || !(identifier instanceof String)) return;
        try {
            Object host = call(fragment, "getActivity");
            if (!(host instanceof Activity)) return;
            Activity activity = (Activity) host;
            if ((activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                    != Configuration.UI_MODE_TYPE_TELEVISION) return;
            Source source = find(action);
            if (source == null) {
                source = new Source(activity, action, call(fragment, "getLockupFactory"), 1);
                SOURCES.add(source);
            }
            source.updateModel((List<?>) rows);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native schedule model unavailable", error);
        }
    }

    /** At the original LazyColumn call after its native state has been resolved. */
    public static void list(Object state, Object content, Object composer) {
        if (!mainThread() || state == null || content == null) return;
        try {
            Source source;
            switch (content.getClass().getName()) {
                case "Rb.H3":
                    source = find(field(content, "d"));
                    if (source == null || source.rows.get() != field(content, "b")) return;
                    break;
                case "oa.i":
                    source = grid(content);
                    break;
                default:
                    return;
            }
            if (source == null || source.enabled.isEmpty()) return;
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            Object nativeView = api.consume.invoke(composer, api.localView);
            if (!(nativeView instanceof View) || !source.inWindow((View) nativeView)) return;
            rememberList(source, state, composer, (View) nativeView);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native schedule list unavailable", error);
        }
    }

    private static Source grid(Object content) throws ReflectiveOperationException {
        Object fragment = field(content, "d");
        Object activity = call(fragment, "getActivity");
        Object model = field(content, "c");
        int columns = content.getClass().getField("b").getInt(content);
        if (!(activity instanceof Activity) || !(model instanceof List) || columns < 2) return null;
        Activity host = (Activity) activity;
        if ((host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                != Configuration.UI_MODE_TYPE_TELEVISION) return null;
        Source source = find(content);
        if (source == null) {
            source = new Source(host, content, call(fragment, "getLockupFactory"), columns);
            SOURCES.add(source);
        }
        source.updateModel((List<?>) model);
        return source;
    }

    /** The exact original click continuation immediately before oa.i submits the native grid. */
    public static void gridClick(Object content, Object action) {
        if (!mainThread() || action == null) return;
        Source source = find(content);
        if (source != null && source.columns > 1) source.gridAction = new WeakReference<>(action);
    }

    private static void rememberList(Source source, Object state, Object composer, View view)
            throws ReflectiveOperationException {
        api.start.invoke(composer, REMEMBER_LIST);
        try {
            ListBinding binding = remembered(composer, ListBinding.class);
            if (binding == null || binding.source != source || binding.state != state) {
                binding = new ListBinding(source, state, view);
                api.remember.invoke(composer, binding.observer);
            }
            // Composition creates row modifiers before RememberObserver onRemembered applies them.
            source.binding = new WeakReference<>(binding);
            binding.handler.post(binding::reconcile);
        } finally {
            api.end.invoke(composer);
        }
    }

    /** Adds native focus modifiers at the actual radio lockup combined-clickable call. */
    public static Object decorate(Object modifier, Object action, Object composer) {
        if (!mainThread() || action == null || !"oa.l".equals(action.getClass().getName())) return modifier;
        try {
            if (field(action, "a") == null) return modifier;
            Source source = find(field(action, "b"));
            if (source == null || source.rows.get() != field(action, "d") || source.factory.get() != field(action, "e")) {
                return modifier;
            }
            ListBinding binding = source.binding.get();
            int index = action.getClass().getField("c").getInt(action);
            if (binding == null || index < 0 || index >= source.ids.size()) return modifier;
            api.start.invoke(composer, REMEMBER_ROW);
            try {
                NavigationGraph.Key key = source.ids.get(index);
                if (!source.enabled.contains(key)) return modifier;
                Row row = remembered(composer, Row.class);
                if (row == null || row.list != binding || !row.key.equals(key) || row.modelIndex != index) {
                    row = new Row(binding, key, index, action);
                    api.remember.invoke(composer, row.observer);
                } else {
                    row.action = action;
                }
                Object requested = api.requesterModifier.invoke(null, modifier, row.requester);
                Object observed = api.focusModifier.invoke(null, requested, row.focus);
                Object placed = api.placed == null ? observed : api.placed.invoke(null, observed, row.placed);
                return api.graphics.invoke(null, placed, row.layer);
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native schedule row unavailable", error);
            return modifier;
        }
    }

    private static <T> T remembered(Object composer, Class<T> kind) throws ReflectiveOperationException {
        Object item = api.remembered.invoke(composer);
        if (!api.observer.isInstance(item) || !Proxy.isProxyClass(item.getClass())) return null;
        InvocationHandler handler = Proxy.getInvocationHandler(item);
        return kind.isInstance(handler) ? kind.cast(handler) : null;
    }

    private static Source find(Object action) {
        if (action == null) return null;
        for (Iterator<Source> it = SOURCES.iterator(); it.hasNext();) {
            Source source = it.next();
            Object candidate = source.callback.get();
            if (candidate == null || source.activity.get() == null) it.remove();
            else if (candidate == action || source.gridAction.get() == action) return source;
        }
        return null;
    }

    private static boolean mainThread() { return Looper.myLooper() == Looper.getMainLooper(); }

    private static Object field(Object object, String name) throws ReflectiveOperationException {
        return object.getClass().getField(name).get(object);
    }

    private static Object call(Object object, String name) throws ReflectiveOperationException {
        return object.getClass().getMethod(name).invoke(object);
    }

    private static final class Source {
        final WeakReference<Activity> activity;
        final WeakReference<Object> callback, factory;
        final int columns;
        WeakReference<Object> gridAction = new WeakReference<>(null);
        WeakReference<List<?>> rows = new WeakReference<>(null);
        WeakReference<ListBinding> binding = new WeakReference<>(null);
        List<NavigationGraph.Key> ids = Collections.emptyList();
        Set<NavigationGraph.Key> enabled = Collections.emptySet();

        Source(Activity activity, Object callback, Object factory, int columns) {
            this.activity = new WeakReference<>(activity);
            this.callback = new WeakReference<>(callback);
            this.factory = new WeakReference<>(factory);
            this.columns = columns;
        }

        boolean inWindow(View view) {
            Activity owner = activity.get();
            return owner != null && view.isAttachedToWindow() && view.getWindowToken() != null
                    && view.getWindowToken().equals(owner.getWindow().getDecorView().getWindowToken());
        }

        void updateModel(List<?> next) throws ReflectiveOperationException {
            List<NavigationGraph.Key> keys = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            Set<NavigationGraph.Key> available = new HashSet<>();
            for (Object row : next) {
                Object id = call(row, "getId");
                if (!(id instanceof String) || ((String) id).isEmpty() || !ids.add((String) id)
                        || call(row, "getType") == null) {
                    // The combined native click can still have a distinct long action.
                    // Keep the whole original surface while a short-action model is incomplete.
                    this.ids = Collections.emptyList();
                    enabled = Collections.emptySet();
                    rows = new WeakReference<>(null);
                    return;
                }
                NavigationGraph.Key key = new NavigationGraph.Key(GROUP, (String) id);
                keys.add(key);
                available.add(key);
            }
            this.ids = keys;
            enabled = available;
            rows = new WeakReference<>(next);
        }
    }

    private static final class ListBinding extends Lifecycle implements IndexedContainer.NativeLayout {
        final Handler handler = new Handler(Looper.getMainLooper());
        final Source source;
        final Object state;
        final WeakReference<View> view;
        final Map<NavigationGraph.Key, Row> mounted = new LinkedHashMap<>();
        final IndexedContainer container = new IndexedContainer(this);
        final ComposeMediaStack mediaStack = new ComposeMediaStack();
        List<NavigationGraph.Key> bound = Collections.emptyList();
        Set<NavigationGraph.Key> enabled = Collections.emptySet();
        WindowRouteCoordinator regions;
        WindowRouteCoordinator.Handle scope;
        RegisteredComponentAdapter adapter;

        ListBinding(Source source, Object state, View view) {
            this.source = source;
            this.state = state;
            this.view = new WeakReference<>(view);
        }

        @Override void attached() { handler.post(this::reconcile); }
        @Override void detached() { release(); }
        @Override public void cancel(FocusController.Request request) {}

        void reconcile() {
            Activity activity = source.activity.get();
            View surface = view.get();
            if (!live || activity == null || surface == null || !source.inWindow(surface)
                    || !surface.isShown() || source.enabled.isEmpty() || source.binding.get() != this) {
                release();
                return;
            }
            try {
                if (adapter == null) {
                    BoundNavigationSession session = AndroidWindowNavigation.forActivity(activity).session();
                    regions = session.regions();
                    adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
                    adapter.registerContainer(GROUP, container);
                }
                boolean changed = !bound.equals(source.ids) || !enabled.equals(source.enabled);
                if (changed) configure();
                for (Row row : mounted.values()) row.bind();
                if (scope == null || changed) {
                    NavigationGraph graph = RadioScheduleLayout.graph(ROUTE, SCOPE, GROUP, bound, enabled, source.columns);
                    NavigationGraph.Key first = graph.entry(ignored -> null).key;
                    Set<NavigationGraph.Key> top = new HashSet<>();
                    int firstRow = RadioScheduleLayout.lazyIndex(bound.indexOf(first), source.columns);
                    for (int index = 0; index < bound.size(); index++) {
                        NavigationGraph.Key key = bound.get(index);
                        if (enabled.contains(key) && RadioScheduleLayout.lazyIndex(index, source.columns) == firstRow) {
                            top.add(key);
                        }
                    }
                    WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(
                            top, Collections.singleton(GROUP), Collections.emptySet(),
                            Collections.singleton(GROUP), null, enabled);
                    if (scope == null) scope = regions.registerContent(graph, adapter, first, exits);
                    else regions.updateContent(scope, graph, first, exits);
                }
                NavigationGraph.Key nativeFocus = null;
                for (Row row : mounted.values()) {
                    if (row.control != null && row.focused && row.usable()) nativeFocus = row.key;
                }
                if (nativeFocus != null) regions.focused(scope, nativeFocus);
                regions.reconcile();
                updateStack(nativeFocus);
            } catch (RuntimeException error) {
                Log.w(LOG, "Native schedule region unavailable", error);
                release();
            }
        }

        private void configure() {
            for (Row row : mounted.values()) row.close();
            Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
            bound = new ArrayList<>(source.ids);
            enabled = new HashSet<>(source.enabled);
            for (int index = 0; index < bound.size(); index++) {
                NavigationGraph.Key key = bound.get(index);
                if (enabled.contains(key)) {
                    slots.put(key, new RegisteredComponentAdapter.Slot(GROUP, RadioScheduleLayout.lazyIndex(index, source.columns)));
                }
            }
            adapter.setModel(slots);
        }

        void updateStack(NavigationGraph.Key key) {
            View root = view.get();
            Row selected = mounted.get(key);
            if (root == null || selected == null || !selected.focused || !selected.usable() || regions == null
                    || !regions.ownsInput(scope) || !key.equals(adapter.nativeFocusedKey())) {
                mediaStack.clear();
                return;
            }
            List<Object> peers = new ArrayList<>();
            for (Row peer : mounted.values()) {
                if (peer != selected && peer.usable()) peers.add(peer.coordinates.get());
            }
            Object coordinates = selected.coordinates.get();
            mediaStack.update(root, state, false, coordinates, peers, () -> regions != null && regions.ownsInput(scope)
                    && selected.focused && selected.usable() && selected.control != null && selected.control.focused()
                    && mounted.get(key) == selected && key.equals(adapter.nativeFocusedKey())
                    && selected.coordinates.get() == coordinates && source.binding.get() == this);
        }

        void release() {
            mediaStack.clear();
            if (scope != null) regions.remove(scope);
            for (Row row : mounted.values()) row.close();
            scope = null;
            adapter = null;
            regions = null;
            bound = Collections.emptyList();
            enabled = Collections.emptySet();
        }

        @Override public void realizeIndex(int index, FocusController.Request request) {
            try { api.directIndex.invoke(state, index, 0, true); }
            catch (ReflectiveOperationException | RuntimeException error) { throw new IndexedContainer.NativeUnavailable(); }
        }

        @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
            handler.postDelayed(timeout, 800);
            return () -> handler.removeCallbacks(timeout);
        }

        @Override public void plan(RegisteredComponentAdapter.Control target, FocusController.Request request,
                Consumer<RegisteredComponentAdapter.Plan> ready) {
            // The original list controls visibility; precise row positioning remains a separate owner task.
            ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
        }

        @Override public int offset() {
            try { return (Integer) api.firstOffset.invoke(state); }
            catch (ReflectiveOperationException error) { return 0; }
        }
    }

    private static final class Row extends Lifecycle {
        final ListBinding list;
        final NavigationGraph.Key key;
        final int modelIndex, lazyIndex;
        final Object requester, focus, layer, scale, placed;
        WeakReference<Object> coordinates = new WeakReference<>(null);
        Object action;
        NativeComposeControl control;
        boolean focused;

        Row(ListBinding list, NavigationGraph.Key key, int modelIndex, Object action) throws ReflectiveOperationException {
            this.list = list;
            this.key = key;
            this.modelIndex = modelIndex;
            lazyIndex = RadioScheduleLayout.lazyIndex(modelIndex, list.source.columns);
            this.action = action;
            placed = api.callback((proxy, method, args) -> {
                if (coordinates.get() != args[0]) {
                    coordinates = new WeakReference<>(args[0]);
                    list.handler.post(list::reconcile);
                }
                return api.unit;
            });
            requester = api.requester.getConstructor().newInstance();
            scale = api.createState.invoke(null, 1f);
            focus = api.callback((proxy, method, args) -> {
                focused = args[0] == api.active || args[0] == api.captured;
                if (control != null) control.onFocusChanged(focused);
                View view = list.view.get();
                api.setState.invoke(scale, focused && view != null && !view.isInTouchMode() ? 1.07f : 1f);
                list.handler.post(list::reconcile);
                return api.unit;
            });
            layer = api.callback((proxy, method, args) -> {
                float factor = (Float) api.getState.invoke(scale);
                api.scaleX.invoke(args[0], factor);
                api.scaleY.invoke(args[0], factor);
                return api.unit;
            });
        }

        @Override void attached() {
            Row previous = list.mounted.put(key, this);
            if (previous != null && previous != this) previous.close();
            list.handler.post(list::reconcile);
        }

        @Override void detached() {
            if (list.mounted.remove(key, this)) close();
            list.handler.post(list::reconcile);
        }

        boolean usable() {
            return live && list.live && modelIndex < list.source.ids.size()
                    && key.equals(list.source.ids.get(modelIndex)) && list.source.enabled.contains(key);
        }

        void bind() {
            if (control != null || !usable()) return;
            control = new NativeComposeControl(list.adapter, key, ROUTE, SCOPE, this::usable, this::activate,
                    new PinnedComposeRequester(requester));
            control.onFocusChanged(focused);
            list.container.onItemBound(key, lazyIndex);
        }

        boolean activate() {
            if (!focused || !usable()) return false;
            try { api.action.invoke(action); return true; }
            catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(LOG, "Original schedule action failed", error);
                return false;
            }
        }

        void close() {
            if (control != null) control.close();
            control = null;
        }
    }

    private abstract static class Lifecycle implements InvocationHandler {
        final Object observer = Proxy.newProxyInstance(api.observer.getClassLoader(), new Class<?>[]{api.observer}, this);
        boolean live;
        abstract void attached();
        abstract void detached();

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "NativeRadioSchedule";
                case "d": live = true; attached(); return null;
                case "e":
                case "f": live = false; detached(); return null;
                default: throw new IllegalStateException("Unexpected native schedule lifecycle callback");
            }
        }
    }

    private static final class Api extends FeedRetryOwner.Api {
        final Method directIndex, firstOffset, placed;
        Api(ClassLoader loader) throws ReflectiveOperationException {
            super(loader);
            Class<?> lazy = Class.forName("U.P", false, loader);
            directIndex = lazy.getMethod("l", int.class, int.class, boolean.class);
            firstOffset = lazy.getMethod("i");
            Method optional = null;
            try {
                optional = loader.loadClass("m1.n0").getMethod("a", loader.loadClass("O0.i"), loader.loadClass("pi.l"));
            } catch (ReflectiveOperationException unavailable) { /* Native radio navigation still works. */ }
            placed = optional;
        }
    }
}
