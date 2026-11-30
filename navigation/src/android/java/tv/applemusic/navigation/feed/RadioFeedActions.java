package tv.applemusic.navigation.feed;

import android.app.Activity;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory.Frame;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.feed.RadioFeaturedOwner.Entry;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.position.PositionController;

/** Joins real action columns in the otherwise mixed Radio LazyColumn. */
public final class RadioFeedActions implements InvocationHandler, RegisteredComponentAdapter.Container {
    private static final String LOG = "TVRadioFeedActions";
    private static final int REMEMBER_GROUP = 0x5cab19e2;
    private static final String CONTAINER = RadioFeaturedOwner.ROUTE + ":section-slots";
    private static final Map<Object, RadioFeedActions> PAGES = new WeakHashMap<>();
    private static final Map<Object, Layout> BUILDING = new WeakHashMap<>();
    private static final Map<Object, Column> RENDERERS = new WeakHashMap<>();
    private static Api api;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final WeakReference<Activity> activity;
    private final WeakReference<View> view;
    private final Object state;
    private final Object observer;
    private final NativeFeedOrigin origin;
    private final Map<Key, Entry> entries = new LinkedHashMap<>();
    private WeakReference<Object> renderer;
    private Layout model, bound;
    private WindowRouteCoordinator regions;
    private WindowRouteCoordinator.Handle handle;
    private RegisteredComponentAdapter adapter;
    private FocusController focus;
    private boolean live, posted, initialEntryOnly;
    private Pending pending;
    private NativeFeedOrigin.Watch visibility;
    private RadioStationMedia stations;

    private RadioFeedActions(Activity activity, View view, Object state, Object renderer, NativeFeedOrigin origin) {
        this.activity = new WeakReference<>(activity);
        this.view = new WeakReference<>(view);
        this.state = state;
        this.origin = origin;
        this.renderer = new WeakReference<>(renderer);
        observer = Proxy.newProxyInstance(api.observer.getClassLoader(), new Class<?>[]{api.observer}, this);
    }

    /** The original successful Radio page before it passes its resolved state to LazyColumn. */
    public static void page(Object renderer, Object state, Object composer) {
        if (!mainThread() || renderer == null || !"oa.o".equals(renderer.getClass().getName())) return;
        try {
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            Object context = api.consume.invoke(composer, api.localActivity);
            Object surface = api.consume.invoke(composer, api.localView);
            if (!(context instanceof Activity) || !(surface instanceof View)) return;
            Activity activity = (Activity) context;
            if ((activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                    != Configuration.UI_MODE_TYPE_TELEVISION) return;
            NativeFeedOrigin origin = NativeFeedOrigin.find(field(renderer, "a"), activity);
            View view = (View) surface;
            api.start.invoke(composer, REMEMBER_GROUP);
            try {
                Object observed = api.remembered.invoke(composer);
                InvocationHandler remembered = api.observer.isInstance(observed) && Proxy.isProxyClass(observed.getClass())
                        ? Proxy.getInvocationHandler(observed) : null;
                RadioFeedActions page = remembered instanceof RadioFeedActions ? (RadioFeedActions) remembered : null;
                if (page == null || page.state != state || page.view.get() != view || page.origin != origin) {
                    page = new RadioFeedActions(activity, view, state, renderer, origin);
                    if (origin != null) {
                        try { page.stations = new RadioStationMedia(activity, view, state, origin, composer); }
                        catch (ReflectiveOperationException | RuntimeException unavailable) {
                            Log.w(LOG, "Native Radio station pager unavailable", unavailable);
                        }
                    }
                    api.remember.invoke(composer, page.observer);
                } else if (page.renderer.get() != renderer) {
                    PAGES.remove(page.renderer.get(), page);
                    page.renderer = new WeakReference<>(renderer);
                    page.model = null;
                }
                PAGES.put(renderer, page);
                page.post();
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native Radio page state unavailable", error);
        }
    }

    /** Begins a real LazyListIntervalContent build, before any native intervals are added. */
    public static void start(Object renderer, Object scope) {
        if (!mainThread()) return;
        RadioFeedActions page = PAGES.get(renderer);
        if (page == null || !api.lazyScope.isInstance(scope)) return;
        try {
            Object state = field(renderer, "a");
            boolean plainPrefix = state.getClass().getField("a").getBoolean(state)
                    && renderer.getClass().getField("b").getBoolean(renderer);
            BUILDING.put(scope, new Layout(page, plainPrefix));
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native Radio lazy builder unavailable", error);
        }
    }

    /** From the exact native oa.u renderer that contributes one actual lazy interval. */
    public static void column(Object scope, Object renderer) {
        if (!mainThread()) return;
        Layout layout = BUILDING.get(scope);
        if (layout == null) return;
        try {
            Object raw = field(renderer, "c");
            Object editorial = field(renderer, "a");
            String section = (String) editorial.getClass().getMethod("getId").invoke(editorial);
            if (!(raw instanceof List) || section == null || section.isEmpty()) return;
            int index = api.count(scope);
            String group = RadioFeaturedOwner.ROUTE + ":" + section;
            List<Key> keys = new ArrayList<>();
            Set<Key> unique = new HashSet<>();
            for (Object link : (List<?>) raw) {
                Object url = link.getClass().getMethod("getUrl").invoke(link);
                if (!(url instanceof String) || ((String) url).isEmpty()) return;
                String target = Uri.parse((String) url).getQueryParameter("fcId");
                Key key = new Key(group, target == null || target.isEmpty() ? (String) url : target);
                if (!unique.add(key)) return;
                keys.add(key);
            }
            if (keys.isEmpty()) return;
            Column column = new Column(layout, index, keys, raw);
            layout.columns.put(index, column);
            RENDERERS.put(renderer, column);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native Radio editorial interval unavailable", error);
        }
    }

    /** Captures the native actual count after mixed blocks and all their spacers have contributed. */
    public static void finish(Object scope) {
        if (!mainThread()) return;
        Layout next = BUILDING.remove(scope);
        if (next == null) return;
        try {
            next.size = api.count(scope);
            Set<String> groups = new HashSet<>();
            Set<String> duplicates = new HashSet<>();
            for (Column column : next.columns.values()) {
                String group = column.keys.get(0).group;
                if (!groups.add(group)) duplicates.add(group);
            }
            next.columns.values().removeIf(column -> duplicates.contains(column.keys.get(0).group));
            for (Column column : next.columns.values()) next.keys.addAll(column.keys);
            next.page.model = next;
            next.page.post();
            if (next.page.stations != null) next.page.stations.update(scope, next.size, next.plainPrefix);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native Radio model commit unavailable", error);
        }
    }

    static RadioFeedActions forColumn(Object renderer, Key item, int ordinal, Activity activity, View view) {
        Column column = RENDERERS.get(renderer);
        if (column == null || ordinal >= column.keys.size() || !item.equals(column.keys.get(ordinal))) return null;
        RadioFeedActions page = column.layout.page;
        return page.activity.get() == activity && page.view.get() == view && page.model == column.layout
                && column.layout.columns.get(column.index) == column ? page : null;
    }

    private static Object field(Object receiver, String name) throws ReflectiveOperationException {
        return receiver.getClass().getField(name).get(receiver);
    }

    private static boolean mainThread() { return Looper.myLooper() == Looper.getMainLooper(); }

    @Override public Object invoke(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "hashCode": return System.identityHashCode(proxy);
            case "equals": return proxy == args[0];
            case "toString": return "NativeRadioFeedActions";
            case "d":
                live = true;
                if (stations != null) stations.attach();
                if (origin != null) visibility = origin.watch(view.get(), this::post);
                post();
                return null;
            case "e":
            case "f":
                live = false;
                if (stations != null) stations.close();
                if (visibility != null) {
                    visibility.check();
                    visibility.close();
                    visibility = null;
                }
                release();
                PAGES.remove(renderer.get(), this);
                RENDERERS.values().removeIf(column -> column.layout.page == this);
                BUILDING.values().removeIf(layout -> layout.page == this);
                entries.clear();
                model = null;
                return null;
            default: throw new IllegalStateException("Unexpected native Radio page lifecycle callback");
        }
    }

    void attach(Entry entry) {
        Entry old = entries.put(entry.tag.key, entry);
        if (old != null && old != entry) old.close();
        post();
    }

    void detach(Entry entry) {
        if (entries.remove(entry.tag.key, entry)) entry.close();
        post();
    }

    void post() {
        if (!live || posted) return;
        posted = true;
        handler.post(() -> {
            posted = false;
            reconcile();
        });
    }

    private boolean current(Entry entry, Layout layout) {
        Column column = RENDERERS.get(entry.tag.renderer.get());
        return entry.usable() && column != null && column.layout.page == this && layout.columns.get(column.index) == column
                && column.links.get() == entry.tag.links.get() && column.keys.contains(entry.tag.key);
    }

    boolean available(Entry entry) { return live && model != null && current(entry, model); }

    void beforeActivation(Key key) {
        if (origin != null) origin.beforeActivation(regions, handle, key);
    }

    private void reconcile() {
        Activity window = activity.get();
        View surface = view.get();
        if (!live || model == null || model.columns.isEmpty() || window == null || surface == null
                || !surface.isAttachedToWindow() || !surface.isShown()
                || !Objects.equals(surface.getWindowToken(), window.getWindow().getDecorView().getWindowToken())) {
            release();
            return;
        }
        Key nativeFocus = null;
        for (Entry entry : entries.values()) {
            if (!current(entry, model)) entry.close();
            else if (entry.focused) {
                if (nativeFocus != null) return;
                nativeFocus = entry.tag.key;
            }
        }
        Frame restore = origin == null ? null : origin.ready(model.keys::contains);
        boolean passive = nativeFocus == null && restore == null;
        if (passive) {
            if (handle == null || initialEntryOnly) {
                Column first = model.columns.firstEntry().getValue();
                Entry entry = entries.get(first.keys.get(0));
                if (!RadioActionOrder.startsAtTop(first.index, model.plainPrefix)
                        || origin == null || !origin.ownsVisibleView(surface)
                        || entry == null || !current(entry, model)) {
                    if (initialEntryOnly) release();
                    return;
                }
            } else if (!focus.hasPendingFocus()
                    && (focus.confirmedFocus() == null || bound.keys.contains(focus.confirmedFocus()))) {
                release();
                return;
            }
        } else {
            initialEntryOnly = false;
        }
        try {
            if (adapter == null) {
                BoundNavigationSession session = AndroidWindowNavigation.forActivity(window).session();
                focus = session.focus();
                regions = session.regions();
                adapter = new RegisteredComponentAdapter(focus, new PositionController());
                adapter.registerContainer(CONTAINER, this);
            }
            boolean changed = bound == null || !model.sameSlots(bound);
            if (changed) {
                Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
                for (Column column : model.columns.values()) {
                    for (Key key : column.keys) slots.put(key, new RegisteredComponentAdapter.Slot(CONTAINER, column.index));
                }
                adapter.setModel(slots);
            }
            for (Entry entry : entries.values()) {
                if (entry.control == null && current(entry, model)) entry.bind(adapter);
            }
            if (changed || handle == null || !regions.isRegistered(handle)) register(passive);
            bound = model;
            if (restore != null && regions.requestEntry(handle, restore)) origin.restored(restore);
            if (nativeFocus != null) {
                if (origin != null) origin.nativeFocus(nativeFocus);
                regions.focused(handle, nativeFocus);
            }
            regions.reconcile();
            if (pending != null) pending.attached();
        } catch (RuntimeException error) {
            Log.w(LOG, "Native Radio live scope unavailable", error);
            release();
        }
    }

    private void register(boolean passive) {
        NavigableMap<Integer, List<Key>> columns = new TreeMap<>();
        for (Column column : model.columns.values()) columns.put(column.index, column.keys);
        RadioActionOrder order = new RadioActionOrder(RadioFeaturedOwner.ROUTE, RadioFeaturedOwner.SCOPE,
                columns, model.size, model.plainPrefix);
        if (handle == null || !regions.isRegistered(handle)) {
            handle = regions.registerContent(order.graph, adapter, order.entry, order.exits);
            initialEntryOnly = passive;
        } else {
            regions.updateContent(handle, order.graph, order.entry, order.exits);
        }
    }

    private void release() {
        if (pending != null) pending.finish(false);
        if (handle != null) regions.remove(handle);
        for (Entry entry : entries.values()) entry.close();
        handle = null;
        initialEntryOnly = false;
        adapter = null;
        focus = null;
        regions = null;
        bound = null;
    }

    @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
        Column column = model == null ? null : model.columns.get(index);
        if (column == null || !column.keys.contains(request.target.key)) {
            ready.accept(false);
            return;
        }
        if (pending != null) pending.finish(false);
        Pending waiting = new Pending(index, request, ready);
        pending = waiting;
        handler.postDelayed(waiting.timeout, 800);
        try {
            api.reveal.invoke(state, index, 0, true);
        } catch (ReflectiveOperationException | RuntimeException error) {
            waiting.finish(false);
        }
    }

    @Override public void cancel(FocusController.Request request) {
        if (pending != null && pending.request == request) pending.clear();
    }

    @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
            Consumer<RegisteredComponentAdapter.Plan> ready) {
        ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
    }

    @Override public int offset() {
        try { return (Integer) api.offset.invoke(state); }
        catch (ReflectiveOperationException error) { return 0; }
    }

    private final class Pending {
        final int index;
        final FocusController.Request request;
        final Consumer<Boolean> ready;
        final Runnable timeout = () -> finish(false);

        Pending(int index, FocusController.Request request, Consumer<Boolean> ready) {
            this.index = index;
            this.request = request;
            this.ready = ready;
        }

        void attached() {
            Entry entry = entries.get(request.target.key);
            Column column = model.columns.get(index);
            if (!request.isCancelled() && column != null && column.keys.contains(request.target.key)
                    && entry != null && entry.control != null && current(entry, model)) finish(true);
        }

        void finish(boolean ready) {
            if (pending != this) return;
            clear();
            this.ready.accept(ready);
            post();
        }

        void clear() {
            handler.removeCallbacks(timeout);
            if (pending == this) pending = null;
        }
    }

    private static final class Layout {
        final RadioFeedActions page;
        final boolean plainPrefix;
        final NavigableMap<Integer, Column> columns = new TreeMap<>();
        final Set<Key> keys = new HashSet<>();
        int size;

        Layout(RadioFeedActions page, boolean plainPrefix) {
            this.page = page;
            this.plainPrefix = plainPrefix;
        }

        boolean sameSlots(Layout previous) {
            if (size != previous.size || plainPrefix != previous.plainPrefix
                    || !columns.keySet().equals(previous.columns.keySet())) return false;
            for (Map.Entry<Integer, Column> entry : columns.entrySet()) {
                Column before = previous.columns.get(entry.getKey());
                if (!entry.getValue().keys.equals(before.keys) || entry.getValue().links.get() != before.links.get()) return false;
            }
            return true;
        }
    }

    private static final class Column {
        final Layout layout;
        final int index;
        final List<Key> keys;
        final WeakReference<Object> links;

        Column(Layout layout, int index, List<Key> keys, Object links) {
            this.layout = layout;
            this.index = index;
            this.keys = keys;
            this.links = new WeakReference<>(links);
        }
    }

    private static final class Api extends FeedRetryOwner.Api {
        final Class<?> lazyScope;
        final Method reveal, offset;
        final Object localActivity;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            super(loader);
            lazyScope = Class.forName("U.o", false, loader);
            Class<?> state = Class.forName("U.P", false, loader);
            reveal = state.getMethod("l", int.class, int.class, boolean.class);
            offset = state.getMethod("i");
            localActivity = Class.forName("f.h", false, loader).getField("a").get(null);
        }

        int count(Object scope) throws ReflectiveOperationException {
            Object intervals = lazyScope.getField("a").get(scope);
            return intervals.getClass().getField("b").getInt(intervals);
        }
    }
}
