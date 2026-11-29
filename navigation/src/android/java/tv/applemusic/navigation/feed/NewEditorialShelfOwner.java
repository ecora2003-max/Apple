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
import java.util.EnumSet;
import java.util.HashSet;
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
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;

/** Binds a one-card-page native EditorialElement shelf in the New feed. */
public final class NewEditorialShelfOwner {
    private static final String LOG = "TVNewEditorial";
    static final String ROUTE = "new:editorial-shelf";
    static final String SCOPE = "horizontal-pager";
    private static final int REMEMBER_LIST = 0x32a27d65;
    private static final int REMEMBER_ROW = 0x266a61d7;
    private static final int REMEMBER_PAGE = 0x4d7fdcb0;
    private static final List<Source> SOURCES = new ArrayList<>();
    private static final Map<Activity, NewEditorialPage> PAGES = new WeakHashMap<>();
    private static Api api;

    private NewEditorialShelfOwner() {}

    /** Original New EditorialElement and its exact shelf-click continuation. */
    public static void model(Object renderer, Object action) {
        if (!mainThread() || renderer == null || action == null) return;
        try {
            Object section = field(renderer, "c");
            Object id = call(section, "getId");
            if (!(id instanceof String) || ((String) id).isEmpty() || find(action) != null) return;
            SOURCES.add(new Source((String) id, section, action, field(renderer, "e") != null));
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native New editorial shelf model unavailable", error);
        }
    }

    /** Uses the exact outer LazyColumn renderer and its already resolved state. */
    public static void page(Object renderer, Object state, Object composer) {
        if (!mainThread() || renderer == null || state == null) return;
        try {
            Object model = field(renderer, "a");
            Object rows = field(model, "b");
            if (!(rows instanceof List)) return;
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            Object window = api.consume.invoke(composer, api.localActivity);
            Object nativeView = api.consume.invoke(composer, api.localView);
            if (!(window instanceof Activity) || !(nativeView instanceof View)) return;
            Activity activity = (Activity) window;
            if (!television(activity)) return;
            boolean accountAvailable = model.getClass().getField("a").getBoolean(model);
            boolean notificationHidden = renderer.getClass().getField("b").getBoolean(renderer);
            int prefix = (accountAvailable ? 0 : 1) + (!notificationHidden || accountAvailable ? 1 : 0);
            api.start.invoke(composer, REMEMBER_PAGE);
            try {
                NewEditorialPage page = remembered(composer, NewEditorialPage.class);
                if (page == null || !page.matches(state, (View) nativeView)) {
                    page = new NewEditorialPage(activity, (View) nativeView, state, api.outerReveal);
                    api.remember.invoke(composer, page.observer);
                }
                page.update((List<?>) rows, prefix, accountAvailable && notificationHidden);
                PAGES.put(activity, page);
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native New editorial outer list unavailable", error);
        }
    }

    static void forgetPage(NewEditorialPage page) {
        PAGES.values().removeIf(candidate -> candidate == page);
    }

    private static boolean television(Activity window) {
        return (window.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    /** From the actual pager renderer before composing its native pages. */
    public static void pager(Object renderer, Object composer) {
        if (!mainThread() || renderer == null) return;
        try {
            Source source = find(field(renderer, "j"));
            if (source == null || renderer.getClass().getField("g").getInt(renderer) != 1) return;
            Object rows = field(renderer, "f");
            Object state = field(renderer, "b");
            if (!(rows instanceof List) || state == null) return;
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            Object activity = api.consume.invoke(composer, api.localActivity);
            Object nativeView = api.consume.invoke(composer, api.localView);
            if (!(activity instanceof Activity) || !(nativeView instanceof View)) return;
            Activity window = (Activity) activity;
            if (!television(window)) return;
            source.activity = new WeakReference<>(window);
            source.updateModel((List<?>) rows);
            if (source.ids.isEmpty() || !source.inWindow((View) nativeView)) return;
            NewEditorialPage page = PAGES.get(window);
            int sectionIndex = page == null || source.linkedHeading
                    ? -1 : page.indexOf(source.section.get(), (View) nativeView);
            rememberList(source, state, composer, (View) nativeView, sectionIndex < 0 ? null : page, sectionIndex);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native New editorial pager unavailable", error);
        }
    }

    private static void rememberList(Source source, Object state, Object composer, View view,
            NewEditorialPage page, int sectionIndex)
            throws ReflectiveOperationException {
        api.start.invoke(composer, REMEMBER_LIST);
        try {
            ListBinding binding = remembered(composer, ListBinding.class);
            if (binding == null || binding.source != source || binding.state != state || binding.page != page
                    || binding.sectionIndex != sectionIndex) {
                binding = new ListBinding(source, state, view, page, sectionIndex);
                api.remember.invoke(composer, binding.observer);
            }
            // Composition creates row modifiers before RememberObserver onRemembered applies them.
            source.binding = new WeakReference<>(binding);
            binding.handler.post(binding::reconcile);
        } finally {
            api.end.invoke(composer);
        }
    }

    /** Adds native focus to the real editorial artwork clickable. */
    public static Object decorate(Object modifier, Object action, Object composer) {
        if (!mainThread() || action == null || !"O9.d".equals(action.getClass().getName())) return modifier;
        try {
            Source source = find(field(action, "a"));
            if (source == null) return modifier;
            ListBinding binding = source.binding.get();
            int index = action.getClass().getField("b").getInt(action);
            Object original = field(action, "c");
            if (binding == null || index < 0 || index >= source.ids.size() || !(original instanceof List)
                    || ((List<?>) original).size() != source.ids.size()
                    || ((List<?>) original).get(index) != field(action, "e")) return modifier;
            api.start.invoke(composer, REMEMBER_ROW);
            try {
                NavigationGraph.Key key = source.ids.get(index);
                Row row = remembered(composer, Row.class);
                if (row == null || row.list != binding || !row.key.equals(key) || row.index != index) {
                    row = new Row(binding, key, index, action);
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
            Log.w(LOG, "Native New editorial row unavailable", error);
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
            if (candidate == null) it.remove();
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

    static final class Source {
        WeakReference<Activity> activity = new WeakReference<>(null);
        final WeakReference<Object> section, callback;
        final String group;
        final boolean linkedHeading;
        WeakReference<ListBinding> binding = new WeakReference<>(null);
        List<NavigationGraph.Key> ids = Collections.emptyList();

        Source(String editorialId, Object section, Object callback, boolean linkedHeading) {
            group = ROUTE + ":" + editorialId;
            this.section = new WeakReference<>(section);
            this.callback = new WeakReference<>(callback);
            this.linkedHeading = linkedHeading;
        }

        boolean inWindow(View view) {
            Activity owner = activity.get();
            return owner != null && view.isAttachedToWindow() && view.getWindowToken() != null
                    && view.getWindowToken().equals(owner.getWindow().getDecorView().getWindowToken());
        }

        void updateModel(List<?> next) throws ReflectiveOperationException {
            List<NavigationGraph.Key> keys = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            for (Object row : next) {
                Object id = row != null && "com.apple.android.music.mediaapi.models.EditorialElement"
                        .equals(row.getClass().getName()) ? call(row, "getId") : null;
                if (!(id instanceof String) || ((String) id).isEmpty() || !ids.add((String) id)) {
                    // A later live snapshot can restore the route when native IDs are unambiguous.
                    this.ids = Collections.emptyList();
                    return;
                }
                keys.add(new NavigationGraph.Key(group, (String) id));
            }
            this.ids = keys;
        }
    }

    static final class ListBinding extends Lifecycle implements IndexedContainer.NativeLayout {
        final Handler handler = new Handler(Looper.getMainLooper());
        final Source source;
        final Object state;
        final WeakReference<View> view;
        final NewEditorialPage page;
        final int sectionIndex;
        final Map<NavigationGraph.Key, Row> mounted = new LinkedHashMap<>();
        final IndexedContainer container = new IndexedContainer(this);
        List<NavigationGraph.Key> bound = Collections.emptyList();
        WindowRouteCoordinator regions;
        WindowRouteCoordinator.Handle scope;
        RegisteredComponentAdapter adapter;
        FocusController.Request pending;

        ListBinding(Source source, Object state, View view, NewEditorialPage page, int sectionIndex) {
            this.source = source;
            this.state = state;
            this.view = new WeakReference<>(view);
            this.page = page;
            this.sectionIndex = sectionIndex;
        }

        @Override void attached() { handler.post(this::reconcile); }
        @Override void detached() {
            release();
            if (page != null) page.post();
        }
        @Override public void cancel(FocusController.Request request) {
            if (pending == request) pending = null;
        }

        void reconcile() {
            if (page != null) {
                page.observe(this);
                return;
            }
            Activity activity = source.activity.get();
            View surface = view.get();
            if (!live || activity == null || surface == null || !source.inWindow(surface)
                    || !surface.isShown() || source.ids.isEmpty() || source.binding.get() != this) {
                release();
                return;
            }
            NavigationGraph.Key nativeFocus = null;
            for (Row row : mounted.values()) {
                if (row.focused && row.usable()) nativeFocus = row.key;
            }
            if (nativeFocus == null && (pending == null || pending.isCancelled())) {
                release();
                return;
            }
            if (pending != null && pending.target.key.equals(nativeFocus)) pending = null;
            try {
                if (adapter == null) {
                    BoundNavigationSession session = AndroidWindowNavigation.forActivity(activity).session();
                    regions = session.regions();
                    adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
                    adapter.registerContainer(source.group, container);
                }
                boolean changed = !bound.equals(source.ids);
                if (changed) configure();
                for (Row row : mounted.values()) row.bind(adapter);
                if (scope == null || changed) {
                    NavigationGraph.Key first = bound.get(0);
                    List<NavigationGraph.Node> nodes = new ArrayList<>();
                    for (NavigationGraph.Key key : bound) nodes.add(new NavigationGraph.Node(key, "MEDIA", true));
                    NavigationGraph graph = new NavigationGraph.Builder(ROUTE, SCOPE)
                            .group(source.group, NavigationGraph.Layout.HORIZONTAL, nodes, first)
                            .entryItem(first).build();
                    Map<NavigationGraph.Key, Set<NavigationGraph.Direction>> nativeVertical = new LinkedHashMap<>();
                    for (NavigationGraph.Key key : bound) {
                        nativeVertical.put(key, EnumSet.of(NavigationGraph.Direction.UP, NavigationGraph.Direction.DOWN));
                    }
                    WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(
                            Collections.emptySet(), Collections.emptySet(), Collections.emptySet(),
                            Collections.emptySet(), null, bound, nativeVertical);
                    if (scope == null) scope = regions.registerContent(graph, adapter, first, exits);
                    else regions.updateContent(scope, graph, first, exits);
                }
                if (nativeFocus != null) regions.focused(scope, nativeFocus);
                regions.reconcile();
            } catch (RuntimeException error) {
                Log.w(LOG, "Native New editorial region unavailable", error);
                release();
            }
        }

        private void configure() {
            for (Row row : mounted.values()) row.close();
            Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
            bound = new ArrayList<>(source.ids);
            for (int index = 0; index < bound.size(); index++) {
                slots.put(bound.get(index), new RegisteredComponentAdapter.Slot(source.group, index));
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
            pending = request;
            try {
                reveal(index);
            } catch (ReflectiveOperationException | RuntimeException error) {
                pending = null;
                throw new IndexedContainer.NativeUnavailable();
            }
        }

        void reveal(int index) throws ReflectiveOperationException {
            api.directIndex.invoke(state, 0f, index, true);
        }

        @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
            Runnable expire = () -> { pending = null; timeout.run(); reconcile(); };
            handler.postDelayed(expire, 800);
            return () -> handler.removeCallbacks(expire);
        }

        @Override public void plan(RegisteredComponentAdapter.Control target, FocusController.Request request,
                Consumer<RegisteredComponentAdapter.Plan> ready) {
            // The original pager places the materialized page at its own snap origin.
            ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
        }

        @Override public int offset() {
            try { return (Integer) api.firstOffset.invoke(state); }
            catch (ReflectiveOperationException error) { return 0; }
        }
    }

    static final class Row extends Lifecycle {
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
            return live && list.live && index < list.source.ids.size()
                    && key.equals(list.source.ids.get(index));
        }

        void bind(RegisteredComponentAdapter adapter) {
            if (control != null || !usable()) return;
            control = new NativeComposeControl(adapter, key, ROUTE, SCOPE, this::usable, this::activate,
                    new PinnedComposeRequester(requester));
            control.onFocusChanged(focused);
            list.container.onItemBound(key, index);
        }

        boolean activate() {
            if (!focused || !usable()) return false;
            try { api.action.invoke(action); return true; }
            catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(LOG, "Original New editorial action failed", error);
                return false;
            }
        }

        void close() {
            if (control != null) control.close();
            control = null;
        }
    }

    abstract static class Lifecycle implements InvocationHandler {
        final Object observer = Proxy.newProxyInstance(api.observer.getClassLoader(), new Class<?>[]{api.observer}, this);
        boolean live;
        abstract void attached();
        abstract void detached();

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "NativeNewEditorial";
                case "d": live = true; attached(); return null;
                case "e":
                case "f": live = false; detached(); return null;
                default: throw new IllegalStateException("Unexpected native New editorial lifecycle callback");
            }
        }
    }

    private static final class Api extends FeedRetryOwner.Api {
        final Method directIndex, firstOffset, outerReveal;
        final Object localActivity;
        Api(ClassLoader loader) throws ReflectiveOperationException {
            super(loader);
            Class<?> pager = Class.forName("X.S", false, loader);
            directIndex = pager.getMethod("v", float.class, int.class, boolean.class);
            firstOffset = pager.getMethod("l");
            Class<?> outer = Class.forName("U.P", false, loader);
            outerReveal = outer.getMethod("l", int.class, int.class, boolean.class);
            localActivity = Class.forName("f.h", false, loader).getField("a").get(null);
        }
    }
}
