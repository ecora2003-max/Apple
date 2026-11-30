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
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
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

/** A fully composed editorial menu column in the actual Radio feed. */
public final class RadioFeaturedOwner {
    private static final String LOG = "TVRadioFeatured";
    static final String ROUTE = "radio:featured-actions";
    static final String SCOPE = "editorial-menu";
    private static final int REMEMBER_GROUP = 0x6e02ad8c;
    private static final List<Tag> ACTIONS = new ArrayList<>();
    private static final Map<Activity, Owner> OWNERS = new WeakHashMap<>();
    private static Api api;

    private RadioFeaturedOwner() {}

    /** The original EditorialElement and the native Link iteration prescribe identity and order. */
    public static void tag(Object renderer, Object action) {
        if (!mainThread() || renderer == null || action == null) return;
        try {
            Object links = get(renderer, "c");
            Object key = get(renderer, "a").getClass().getMethod("getId").invoke(get(renderer, "a"));
            if (!(key instanceof String) || ((String) key).isEmpty()
                    || !(links instanceof List) || get(action, "c") != links) return;
            int index = action.getClass().getField("b").getInt(action);
            if (index < 0 || index >= ((List<?>) links).size()) return;
            Object id = get(action, "f");
            if (!(id instanceof String) || ((String) id).isEmpty()) {
                Object link = ((List<?>) links).get(index);
                id = link.getClass().getMethod("getUrl").invoke(link);
            }
            if (!(id instanceof String) || ((String) id).isEmpty()) return;
            for (Iterator<Tag> it = ACTIONS.iterator(); it.hasNext();) {
                Object current = it.next().action.get();
                if (current == null || current == action) it.remove();
            }
            ACTIONS.add(new Tag(action, renderer, links, (String) key, (String) id, index));
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native Radio featured model unavailable", error);
        }
    }

    /** Decorates the actual modifier immediately before the original click wrapper. */
    public static Object decorate(Object modifier, Object originalAction, Object nativeClick, Object composer) {
        if (!mainThread() || originalAction == null) return modifier;
        if ("O9.j".equals(originalAction.getClass().getName())) {
            return NewEditorialShelfOwner.link(modifier, originalAction, nativeClick, composer);
        }
        Tag tag = find(originalAction);
        if (tag == null) return modifier;
        try {
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            Object activity = api.consume.invoke(composer, api.localActivity);
            Object nativeView = api.consume.invoke(composer, api.localView);
            if (!(activity instanceof Activity) || !(nativeView instanceof View)) return modifier;
            Activity window = (Activity) activity;
            View view = (View) nativeView;
            if ((window.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                    != Configuration.UI_MODE_TYPE_TELEVISION || !view.isAttachedToWindow()
                    || !view.getWindowToken().equals(window.getWindow().getDecorView().getWindowToken())) {
                return modifier;
            }
            Owner owner = OWNERS.get(window);
            if (owner == null) {
                owner = new Owner(window);
                OWNERS.put(window, owner);
            }
            RadioFeedActions page = RadioFeedActions.forColumn(tag.renderer.get(), tag.key, tag.index, window, view);
            return install(owner, page, tag, view, modifier, nativeClick, composer);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native Radio featured action unavailable", error);
            return modifier;
        }
    }

    private static Object install(Owner owner, RadioFeedActions page, Tag tag, View view, Object modifier,
            Object click, Object composer)
            throws ReflectiveOperationException {
        api.start.invoke(composer, REMEMBER_GROUP);
        try {
            Object stored = api.remembered.invoke(composer);
            Entry entry = null;
            if (api.observer.isInstance(stored) && Proxy.isProxyClass(stored.getClass())) {
                InvocationHandler previous = Proxy.getInvocationHandler(stored);
                if (previous instanceof Entry) entry = (Entry) previous;
            }
            if (entry == null || entry.owner != owner || entry.page != page || !entry.tag.key.equals(tag.key)
                    || entry.tag.index != tag.index || entry.tag.renderer.get() != tag.renderer.get()) {
                entry = new Entry(owner, page, tag, view, click);
                api.remember.invoke(composer, entry.observer);
            } else {
                entry.click = click;
            }
            Object focusRequested = api.requesterModifier.invoke(null, modifier, entry.requester);
            Object focusObserved = api.focusModifier.invoke(null, focusRequested, entry.focus);
            View surface = entry.view.get();
            if (Boolean.TRUE.equals(api.getState.invoke(entry.tint)) && surface != null && !surface.isInTouchMode()) {
                return focusedButton(focusObserved, composer.getClass().getClassLoader());
            }
            return focusObserved;
        } finally {
            api.end.invoke(composer);
        }
    }

    static Object focusedButton(Object modifier, ClassLoader loader) throws ReflectiveOperationException {
        if (api == null) api = new Api(loader);
        return api.background.invoke(null, modifier, 0x90a7a7aa00000000L, api.rounded);
    }

    private static boolean mainThread() { return Looper.myLooper() == Looper.getMainLooper(); }

    private static Tag find(Object requested) {
        for (Iterator<Tag> it = ACTIONS.iterator(); it.hasNext();) {
            Tag tag = it.next();
            Object candidate = tag.action.get();
            if (candidate == null) it.remove();
            else if (candidate == requested) return tag;
        }
        return null;
    }

    private static Object get(Object receiver, String field) throws ReflectiveOperationException {
        return receiver.getClass().getField(field).get(receiver);
    }

    static final class Tag {
        final WeakReference<Object> action, renderer, links;
        final NavigationGraph.Key key;
        final int index;

        Tag(Object action, Object renderer, Object links, String shelfId, String itemId, int index) {
            this.action = new WeakReference<>(action);
            this.renderer = new WeakReference<>(renderer);
            this.links = new WeakReference<>(links);
            key = new NavigationGraph.Key(ROUTE + ":" + shelfId, itemId);
            this.index = index;
        }
    }

    static final class Entry implements InvocationHandler {
        final Owner owner;
        final RadioFeedActions page;
        final Tag tag;
        final WeakReference<View> view;
        final Object observer, requester, focus, tint;
        Object click;
        boolean attached, focused;
        NativeComposeControl control;

        Entry(Owner owner, RadioFeedActions page, Tag tag, View view, Object click) throws ReflectiveOperationException {
            this.owner = owner;
            this.page = page;
            this.tag = tag;
            this.view = new WeakReference<>(view);
            this.click = click;
            observer = Proxy.newProxyInstance(api.observer.getClassLoader(), new Class<?>[]{api.observer}, this);
            requester = api.requester.getConstructor().newInstance();
            tint = api.createState.invoke(null, false);
            focus = api.callback((proxy, method, args) -> {
                focused = args[0] == api.active || args[0] == api.captured;
                if (control != null) control.onFocusChanged(focused);
                api.setState.invoke(tint, focused);
                if (page != null) page.post();
                else owner.post();
                return api.unit;
            });
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "NativeRadioFeaturedAction";
                case "d":
                    attached = true;
                    if (page != null) page.attach(this);
                    else { owner.entries.add(this); owner.post(); }
                    return null;
                case "e":
                case "f":
                    attached = false;
                    if (page != null) page.detach(this);
                    else { owner.entries.remove(this); close(); owner.post(); }
                    return null;
                default: throw new IllegalStateException("Unexpected featured action lifecycle callback");
            }
        }

        boolean usable() {
            View surface = view.get();
            return attached && surface != null && surface.isAttachedToWindow() && surface.isShown();
        }

        void bind(RegisteredComponentAdapter adapter) {
            control = new NativeComposeControl(adapter, tag.key, ROUTE, SCOPE,
                    this::available, this::activate, new PinnedComposeRequester(requester));
            control.onFocusChanged(focused);
        }

        boolean available() { return page == null ? usable() : page.available(this); }

        boolean activate() {
            if (!available() || !focused) return false;
            try {
                if (page != null) page.beforeActivation(tag.key);
                api.action.invoke(click);
                return true;
            }
            catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(LOG, "Native Radio featured click failed", error);
                return false;
            }
        }

        void close() {
            if (control != null) control.close();
            control = null;
        }
    }

    private static final class Owner {
        final WeakReference<Activity> activity;
        final Handler handler = new Handler(Looper.getMainLooper());
        final List<Entry> entries = new ArrayList<>();
        List<Entry> bound = Collections.emptyList();
        WindowRouteCoordinator regions;
        WindowRouteCoordinator.Handle scope;
        boolean pending;

        Owner(Activity activity) { this.activity = new WeakReference<>(activity); }

        void post() {
            if (pending) return;
            pending = true;
            handler.post(() -> { pending = false; reconcile(); });
        }

        void reconcile() {
            Entry focused = null;
            for (Entry entry : entries) {
                if (entry.focused && entry.usable()) {
                    if (focused != null) { release(); return; }
                    focused = entry;
                }
            }
            Activity window = activity.get();
            if (focused == null || window == null) { release(); return; }
            List<Entry> local = new ArrayList<>();
            String group = focused.tag.key.group;
            Set<NavigationGraph.Key> keys = new HashSet<>();
            for (Entry entry : entries) {
                if (entry.usable() && group.equals(entry.tag.key.group)) {
                    if (!keys.add(entry.tag.key)) { release(); return; }
                    local.add(entry);
                }
            }
            local.sort(Comparator.comparingInt(entry -> entry.tag.index));
            try {
                if (scope == null || !bound.equals(local) || !regions.isRegistered(scope)) {
                    release();
                    bind(window, local, focused, group);
                }
                regions.focused(scope, focused.tag.key);
                regions.reconcile();
            } catch (RuntimeException error) {
                release();
                Log.w(LOG, "Native featured action region unavailable", error);
            }
        }

        void bind(Activity activity, List<Entry> local, Entry focused, String group) {
            BoundNavigationSession session = AndroidWindowNavigation.forActivity(activity).session();
            regions = session.regions();
            RegisteredComponentAdapter adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
            adapter.registerContainer(group, new RegisteredComponentAdapter.Container() {
                @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                    ready.accept(false);
                }
                @Override public void cancel(FocusController.Request request) {}
                @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                        Consumer<RegisteredComponentAdapter.Plan> ready) {
                    ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
                }
                @Override public int offset() { return 0; }
            });
            List<NavigationGraph.Node> nodes = new ArrayList<>();
            Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
            for (Entry entry : local) {
                nodes.add(new NavigationGraph.Node(entry.tag.key, "ACTION", true));
                slots.put(entry.tag.key, new RegisteredComponentAdapter.Slot(group, entry.tag.index));
            }
            adapter.setModel(slots);
            bound = local;
            for (Entry entry : local) entry.bind(adapter);
            NavigationGraph graph = new NavigationGraph.Builder(ROUTE, SCOPE)
                    .group(group, NavigationGraph.Layout.VERTICAL, nodes, focused.tag.key)
                    .entryItem(focused.tag.key).build();
            Map<NavigationGraph.Key, Set<NavigationGraph.Direction>> nativeVertical = new LinkedHashMap<>();
            nativeVertical.computeIfAbsent(local.get(0).tag.key,
                    key -> EnumSet.noneOf(NavigationGraph.Direction.class)).add(NavigationGraph.Direction.UP);
            nativeVertical.computeIfAbsent(local.get(local.size() - 1).tag.key,
                    key -> EnumSet.noneOf(NavigationGraph.Direction.class)).add(NavigationGraph.Direction.DOWN);
            WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(
                    Collections.emptySet(), Collections.emptySet(), Collections.emptySet(), Collections.emptySet(),
                    null, Collections.emptySet(), nativeVertical);
            scope = regions.registerContent(graph, adapter, focused.tag.key, exits);
        }

        void release() {
            if (scope != null) regions.remove(scope);
            for (Entry entry : bound) entry.close();
            bound = Collections.emptyList();
            scope = null;
            regions = null;
        }
    }

    private static final class Api extends FeedRetryOwner.Api {
        final Object localActivity, rounded;
        final Method background;
        Api(ClassLoader loader) throws ReflectiveOperationException {
            super(loader);
            Class<?> modifier = Class.forName("O0.i", false, loader);
            localActivity = Class.forName("f.h", false, loader).getField("a").get(null);
            background = Class.forName("K.v", false, loader).getMethod("b",
                    modifier, long.class, Class.forName("V0.g0", false, loader));
            rounded = Class.forName("a0.h", false, loader).getMethod("a", float.class).invoke(null, 8f);
        }
    }
}
