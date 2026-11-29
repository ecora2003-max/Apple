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

/** Binds the original Radio schedule's stacked-list renderer and chronological model. */
public final class RadioScheduleOwner {
    private static final String LOG = "TVRadioSchedule";
    private static final String ROUTE = "radio:schedule";
    private static final String SCOPE = "stacked-list";
    private static final String GROUP = "radio:schedule-rows";
    private static final int FIRST_ROW = 2;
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
                source = new Source(activity, action);
                SOURCES.add(source);
            }
            source.updateModel((List<?>) rows);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native schedule model unavailable", error);
        }
    }

    /** At the original LazyColumn call after its native state has been resolved. */
    public static void list(Object state, Object content, Object composer) {
        if (!mainThread() || state == null || content == null || !"Rb.H3".equals(content.getClass().getName())) return;
        try {
            Source source = find(field(content, "d"));
            if (source == null || source.rows.get() != field(content, "b") || source.ids.isEmpty()) return;
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            Object nativeView = api.consume.invoke(composer, api.localView);
            if (!(nativeView instanceof View) || !source.inWindow((View) nativeView)) return;
            rememberList(source, state, composer, (View) nativeView);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native schedule list unavailable", error);
        }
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
            if (source == null || source.rows.get() != field(action, "d")) return modifier;
            ListBinding binding = source.binding.get();
            int index = action.getClass().getField("c").getInt(action);
            if (binding == null || index < 0 || index >= source.ids.size()) return modifier;
            api.start.invoke(composer, REMEMBER_ROW);
            try {
                NavigationGraph.Key key = source.ids.get(index);
                Row row = remembered(composer, Row.class);
                if (row == null || row.list != binding || !row.key.equals(key) || row.index != FIRST_ROW + index) {
                    row = new Row(binding, key, FIRST_ROW + index, action);
                    api.remember.invoke(composer, row.observer);
                } else {
                    row.action = action;
                }
                Object requested = api.requesterModifier.invoke(null, modifier, row.requester);
                Object observed = api.focusModifier.invoke(null, requested, row.focus);
                return api.graphics.invoke(null, observed, row.layer);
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
        for (Iterator<Source> it = SOURCES.iterator(); it.hasNext();) {
            Source source = it.next();
            Object candidate = source.callback.get();
            if (candidate == null || source.activity.get() == null) it.remove();
            else if (candidate == action) return source;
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
        final WeakReference<Object> callback;
        WeakReference<List<?>> rows = new WeakReference<>(null);
        WeakReference<ListBinding> binding = new WeakReference<>(null);
        List<NavigationGraph.Key> ids = Collections.emptyList();

        Source(Activity activity, Object callback) {
            this.activity = new WeakReference<>(activity);
            this.callback = new WeakReference<>(callback);
        }

        boolean inWindow(View view) {
            Activity owner = activity.get();
            return owner != null && view.isAttachedToWindow() && view.getWindowToken()
                    .equals(owner.getWindow().getDecorView().getWindowToken());
        }

        void updateModel(List<?> next) throws ReflectiveOperationException {
            List<NavigationGraph.Key> keys = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            for (Object row : next) {
                Object id = call(row, "getId");
                if (!(id instanceof String) || ((String) id).isEmpty() || !ids.add((String) id)) {
                    // A later live snapshot can restore the route when native IDs are unambiguous.
                    this.ids = Collections.emptyList();
                    rows = new WeakReference<>(null);
                    return;
                }
                keys.add(new NavigationGraph.Key(GROUP, (String) id));
            }
            this.ids = keys;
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
        List<NavigationGraph.Key> bound = Collections.emptyList();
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
                    || !surface.isShown() || source.ids.isEmpty() || source.binding.get() != this) {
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
                boolean changed = !bound.equals(source.ids);
                if (changed) configure();
                for (Row row : mounted.values()) row.bind();
                if (scope == null || changed) {
                    NavigationGraph.Key first = bound.get(0);
                    List<NavigationGraph.Node> nodes = new ArrayList<>();
                    for (NavigationGraph.Key key : bound) nodes.add(new NavigationGraph.Node(key, "MEDIA", true));
                    NavigationGraph graph = new NavigationGraph.Builder(ROUTE, SCOPE)
                            .group(GROUP, NavigationGraph.Layout.VERTICAL, nodes, first)
                            .entryItem(first).build();
                    WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(
                            Collections.singleton(first), Collections.singleton(GROUP),
                            Collections.emptySet(), Collections.singleton(GROUP));
                    if (scope == null) scope = regions.registerContent(graph, adapter, first, exits);
                    else regions.updateContent(scope, graph, first, exits);
                }
                NavigationGraph.Key nativeFocus = null;
                for (Row row : mounted.values()) {
                    if (row.control != null && row.focused && row.usable()) nativeFocus = row.key;
                }
                regions.focused(scope, nativeFocus);
                regions.reconcile();
            } catch (RuntimeException error) {
                Log.w(LOG, "Native schedule region unavailable", error);
                release();
            }
        }

        private void configure() {
            for (Row row : mounted.values()) row.close();
            Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
            bound = new ArrayList<>(source.ids);
            for (int index = 0; index < bound.size(); index++) {
                slots.put(bound.get(index), new RegisteredComponentAdapter.Slot(GROUP, FIRST_ROW + index));
            }
            adapter.setModel(slots);
        }

        void release() {
            if (scope != null) regions.remove(scope);
            for (Row row : mounted.values()) row.close();
            scope = null;
            adapter = null;
            regions = null;
            bound = Collections.emptyList();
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
        final int index;
        final Object requester, focus, layer, scale;
        Object action;
        NativeComposeControl control;
        boolean focused;

        Row(ListBinding list, NavigationGraph.Key key, int index, Object action) throws ReflectiveOperationException {
            this.list = list;
            this.key = key;
            this.index = index;
            this.action = action;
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
            int modelIndex = index - FIRST_ROW;
            return live && list.live && modelIndex < list.source.ids.size()
                    && key.equals(list.source.ids.get(modelIndex));
        }

        void bind() {
            if (control != null || !usable()) return;
            control = new NativeComposeControl(list.adapter, key, ROUTE, SCOPE, this::usable, this::activate,
                    new PinnedComposeRequester(requester));
            control.onFocusChanged(focused);
            list.container.onItemBound(key, index);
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
        final Method directIndex, firstOffset;
        Api(ClassLoader loader) throws ReflectiveOperationException {
            super(loader);
            Class<?> lazy = Class.forName("U.P", false, loader);
            directIndex = lazy.getMethod("l", int.class, int.class, boolean.class);
            firstOffset = lazy.getMethod("i");
        }
    }
}
