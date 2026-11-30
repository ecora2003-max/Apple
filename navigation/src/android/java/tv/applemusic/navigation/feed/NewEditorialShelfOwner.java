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
import tv.applemusic.navigation.compose.LinkedTextFocus;
import tv.applemusic.navigation.compose.ComposePagerAlignment;
import tv.applemusic.navigation.compose.ComposeMediaStack;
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
    private static final int REMEMBER_LINK = 0x32611ac8;
    private static final int REMEMBER_HEADING = 0x6ba83196;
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
            SOURCES.add(new Source((String) id, section, action, field(renderer, "e")));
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
            NativeFeedOrigin origin = NativeFeedOrigin.find(model, activity);
            boolean accountAvailable = model.getClass().getField("a").getBoolean(model);
            boolean notificationHidden = renderer.getClass().getField("b").getBoolean(renderer);
            int prefix = (accountAvailable ? 0 : 1) + (!notificationHidden || accountAvailable ? 1 : 0);
            api.start.invoke(composer, REMEMBER_PAGE);
            try {
                NewEditorialPage page = remembered(composer, NewEditorialPage.class);
                if (page == null || !page.matches(state, (View) nativeView, origin)) {
                    page = new NewEditorialPage(activity, (View) nativeView, state, api.outerReveal, origin);
                    api.remember.invoke(composer, page.observer);
                }
                page.update((List<?>) rows, prefix, accountAvailable && notificationHidden);
                page.linkAction(field(renderer, "d"));
                if (api.position != null) page.gapDp = api.position.gapDp(composer, api.consume);
                PAGES.put(activity, page);
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native New editorial outer list unavailable", error);
        }
    }

    static NewEditorialPage radioPage(Activity activity, View view, Object state, NativeFeedOrigin origin,
            Object composer) throws ReflectiveOperationException {
        if (api == null) api = new Api(composer.getClass().getClassLoader());
        NewEditorialPage page = new NewEditorialPage(activity, view, state, api.outerReveal, origin, RadioStationMedia.ROUTE);
        if (api.position != null) page.gapDp = api.position.gapDp(composer, api.consume);
        return page;
    }

    static void forgetPage(NewEditorialPage page) {
        PAGES.values().removeIf(candidate -> candidate == page);
    }

    /** Original combined-click delegate, immediately before it invokes the native media action. */
    public static void beforeCardAction(Object action) {
        if (!mainThread() || action == null) return;
        try {
            Source source = find(field(action, "a"));
            if (source == null) return;
            ListBinding list = source.binding.get();
            int index = action.getClass().getField("b").getInt(action);
            if (list == null || list.page == null || index < 0 || index >= source.ids.size()) return;
            Row row = list.mounted.get(source.ids.get(index));
            if (row != null && row.focused && row.usable() && row.action == action) {
                list.page.beforeActivation(row.key);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native New media return point unavailable", error);
        }
    }

    /** Ub.F supplies the original O9.j action and the exact clickable wrapper used by the live button. */
    static Object link(Object modifier, Object action, Object click, Object composer) {
        if (api == null || click == null || composer == null) return modifier;
        try {
            Object window = api.consume.invoke(composer, api.localActivity);
            Object surface = api.consume.invoke(composer, api.localView);
            if (!(window instanceof Activity) || !(surface instanceof View) || !television((Activity) window)) return modifier;
            View view = (View) surface;
            NewEditorialPage page = PAGES.get((Activity) window);
            Object items = field(action, "c");
            if (page == null || !(items instanceof List)) return modifier;
            int slot = action.getClass().getField("d").getInt(action);
            int index = action.getClass().getField("b").getInt(action);
            EditorialLinkColumn column = page.column(view, slot, (List<?>) items, index, field(action, "a"));
            if (column == null) return modifier;
            api.start.invoke(composer, REMEMBER_LINK);
            try {
                Link link = remembered(composer, Link.class);
                if (link == null || link.page != page || link.column != column || link.index != index
                        || link.items != items || link.view.get() != view) {
                    link = new Link(column, index, (List<?>) items, page, view, click);
                    api.remember.invoke(composer, link.observer);
                } else link.click = click;
                Object requested = api.requesterModifier.invoke(null, modifier, link.requester);
                Object observed = api.focusModifier.invoke(null, requested, link.focus);
                observed = link.bounds.observe(observed);
                return Boolean.TRUE.equals(api.getState.invoke(link.tint)) && !view.isInTouchMode()
                        ? RadioFeaturedOwner.focusedButton(observed, composer.getClass().getClassLoader()) : observed;
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(LOG, "Original New editorial link unavailable", failure);
            return modifier;
        }
    }

    /** Extends only the New heading click bound by the original room-link callback. */
    public static Object heading(Object modifier, Object route, Object click, Object composer) {
        if (!mainThread() || route == null || click == null || api == null) return modifier;
        String owner = route.getClass().getName();
        if (!"O9.k".equals(owner) && !"oa.q".equals(owner)) return modifier;
        try {
            Object nativeActivity = api.consume.invoke(composer, api.localActivity);
            Object nativeView = api.consume.invoke(composer, api.localView);
            if (!(nativeActivity instanceof Activity) || !(nativeView instanceof View)) return modifier;
            View view = (View) nativeView;
            Source source = "oa.q".equals(owner) ? RadioStationMedia.heading((Activity) nativeActivity, view, route)
                    : findHeading(route);
            if (source == null) return modifier;
            NewEditorialPage page = source.radio == null ? PAGES.get((Activity) nativeActivity) : source.radio.page;
            if (page == null || page.indexOf(source.section.get(), view) < 0) return modifier;
            api.start.invoke(composer, REMEMBER_HEADING);
            try {
                Heading heading = remembered(composer, Heading.class);
                if (heading == null || heading.source != source || heading.page != page) {
                    heading = new Heading(source, page, view, click);
                    api.remember.invoke(composer, heading.observer);
                } else {
                    heading.click = click;
                }
                source.heading = new WeakReference<>(heading);
                Object requested = api.requesterModifier.invoke(null, modifier, heading.requester);
                Object observed = api.focusModifier.invoke(null, requested, heading.focus);
                observed = heading.bounds.observe(observed);
                if (Boolean.TRUE.equals(api.getState.invoke(heading.tint)) && !view.isInTouchMode()) {
                    return LinkedTextFocus.shelfModifier(observed, view, api.unit);
                }
                return observed;
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native New editorial heading unavailable", error);
            return modifier;
        }
    }

    private static boolean television(Activity window) {
        return (window.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    /** From the actual pager renderer before composing its native pages. */
    public static void pager(Object renderer, Object composer) {
        if (!mainThread() || renderer == null) return;
        try {
            Object callback = field(renderer, "j");
            boolean station = callback != null && "oa.v".equals(callback.getClass().getName());
            Source source = station ? null : find(callback);
            if ((!station && source == null) || renderer.getClass().getField("g").getInt(renderer) != 1) return;
            Object rows = field(renderer, "f");
            Object state = field(renderer, "b");
            if (!(rows instanceof List) || state == null) return;
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            Object activity = api.consume.invoke(composer, api.localActivity);
            Object nativeView = api.consume.invoke(composer, api.localView);
            if (!(activity instanceof Activity) || !(nativeView instanceof View)) return;
            Activity window = (Activity) activity;
            if (!television(window)) return;
            if (station) {
                if (renderer.getClass().getField("l").getBoolean(renderer)) return;
                source = RadioStationMedia.pager(window, (View) nativeView, callback, rows);
                if (source == null) return;
            }
            source.activity = new WeakReference<>(window);
            source.updateModel((List<?>) rows);
            if (source.ids.isEmpty() || !source.inWindow((View) nativeView)) return;
            NewEditorialPage page = station ? source.radio.page : PAGES.get(window);
            int sectionIndex = page == null || source.linkedHeading && source.heading.get() == null
                    ? -1 : page.indexOf(source.section.get(), (View) nativeView);
            if (station && sectionIndex < 0) return;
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
            return decorateRow(modifier, action, composer, source, binding, index);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native New editorial row unavailable", error);
            return modifier;
        }
    }

    static Object decorateRow(Object modifier, Object action, Object composer, Source source,
            ListBinding binding, int index) throws ReflectiveOperationException {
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
            return api.graphics.invoke(null, row.bounds.observe(observed), row.layer);
        } finally {
            api.end.invoke(composer);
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

    private static Source findHeading(Object route) {
        Source result = null;
        for (Iterator<Source> it = SOURCES.iterator(); it.hasNext();) {
            Source source = it.next();
            if (source.callback.get() == null) it.remove();
            else if (source.headingAction.get() == route) result = source;
        }
        return result;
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
        final WeakReference<Object> section, callback, headingAction;
        final String group;
        final RadioStationMedia radio;
        final boolean linkedHeading;
        WeakReference<ListBinding> binding = new WeakReference<>(null);
        WeakReference<Heading> heading = new WeakReference<>(null);
        List<NavigationGraph.Key> ids = Collections.emptyList();

        Source(String editorialId, Object section, Object callback, Object headingAction) {
            this(editorialId, section, callback, headingAction, null);
        }

        Source(String editorialId, Object section, Object callback, Object headingAction, RadioStationMedia radio) {
            this.radio = radio;
            group = (radio == null ? ROUTE : RadioStationMedia.ROUTE) + ":" + editorialId;
            this.section = new WeakReference<>(section);
            this.callback = new WeakReference<>(callback);
            this.linkedHeading = headingAction != null;
            this.headingAction = new WeakReference<>(headingAction);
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
                Object id = row != null && (radio != null || "com.apple.android.music.mediaapi.models.EditorialElement"
                        .equals(row.getClass().getName())) ? call(row, "getId") : null;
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

    abstract static class TextControl extends Lifecycle {
        final NewEditorialPage page;
        final WeakReference<View> view;
        final NavigationGraph.Key key;
        final Object requester, focus, tint;
        final Bounds bounds = new Bounds();
        Object click;
        NativeComposeControl control;
        boolean focused;

        TextControl(NavigationGraph.Key key, NewEditorialPage page, View view, Object click)
                throws ReflectiveOperationException {
            this.key = key;
            this.page = page;
            this.view = new WeakReference<>(view);
            this.click = click;
            requester = api.requester.getConstructor().newInstance();
            tint = api.createState.invoke(null, false);
            focus = api.callback((proxy, method, args) -> {
                focused = args[0] == api.active || args[0] == api.captured;
                if (control != null) control.onFocusChanged(focused);
                api.setState.invoke(tint, focused);
                page.post();
                return api.unit;
            });
        }

        @Override void attached() { page.post(); }
        @Override void detached() { close(); page.post(); }

        abstract boolean usable();

        void bind(RegisteredComponentAdapter adapter) {
            if (control != null || !usable()) return;
            control = new NativeComposeControl(adapter, key, page.route, SCOPE, this::usable, this::activate,
                    new PinnedComposeRequester(requester));
            control.onFocusChanged(focused);
        }

        boolean activate() {
            if (!focused || !usable()) return false;
            try {
                page.beforeActivation(key);
                api.action.invoke(click);
                return true;
            } catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(LOG, "Original New editorial action failed", error);
                return false;
            }
        }

        void close() {
            if (control != null) control.close();
            control = null;
        }
    }

    static final class Heading extends TextControl {
        final Source source;
        Heading(Source source, NewEditorialPage page, View view, Object click) throws ReflectiveOperationException {
            super(new NavigationGraph.Key(source.group + ":heading", "title"), page, view, click);
            this.source = source;
        }

        @Override
        boolean usable() {
            View surface = view.get();
            return live && page.live && surface != null && surface.isAttachedToWindow() && surface.isShown()
                    && source.heading.get() == this && page.indexOf(source.section.get(), surface) >= 0;
        }

    }

    static final class Link extends TextControl {
        final EditorialLinkColumn column;
        final int index;
        final List<?> items;

        Link(EditorialLinkColumn column, int index, List<?> items, NewEditorialPage page, View view, Object click)
                throws ReflectiveOperationException {
            super(column.model.cards.get(index), page, view, click);
            this.column = column;
            this.index = index;
            this.items = items;
        }

        @Override void attached() { page.mount(this); }
        @Override void detached() { close(); page.unmount(this); }
        @Override boolean usable() {
            return live && page.owns(this) && column.current(items);
        }
    }

    static final class ListBinding extends Lifecycle implements IndexedContainer.NativeLayout {
        final Handler handler = new Handler(Looper.getMainLooper());
        final Source source;
        final Object state;
        final ComposeMediaStack mediaStack = new ComposeMediaStack();
        private ComposePagerAlignment horizontal;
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
                updateStack();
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

        private boolean ownsCard(NavigationGraph.Key key) {
            return page != null ? page.ownsCard(key) : regions != null && regions.ownsInput(scope)
                    && adapter != null && key.equals(adapter.nativeFocusedKey());
        }

        void updateStack() {
            Row focused = null;
            List<Object> peers = new ArrayList<>();
            for (Row row : mounted.values()) {
                if (!row.usable()) continue;
                if (row.focused) {
                    if (focused != null) { mediaStack.clear(); return; }
                    focused = row;
                } else peers.add(row.bounds.coordinates.get());
            }
            Row selected = focused;
            View root = view.get();
            if (selected == null || root == null || !ownsCard(selected.key)) { mediaStack.clear(); return; }
            Object coordinates = selected.bounds.coordinates.get();
            mediaStack.update(root, state, true, coordinates, peers, () -> ownsCard(selected.key) && selected.focused
                    && selected.control != null && selected.control.focused() && selected.usable()
                    && mounted.get(selected.key) == selected && source.binding.get() == this
                    && selected.bounds.coordinates.get() == coordinates);
        }

        void release() {
            mediaStack.clear();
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
            alignment().materialize(index);
        }

        ComposePagerAlignment alignment() throws ReflectiveOperationException {
            if (horizontal == null) horizontal = new ComposePagerAlignment(state);
            return horizontal;
        }

        void alignFocused(RegisteredComponentAdapter.Control target, FocusController.Request request,
                boolean sameSectionMove) {
            Row row = mounted.get(request.target.key);
            if (request.isCancelled() || !EditorialPagerPosition.alignCard(request, sameSectionMove) || row == null
                    || row.control != target || !row.usable() || !row.focused) return;
            try { alignment().align(row.index); }
            catch (ReflectiveOperationException | RuntimeException unavailable) {
                Log.w(LOG, "Native New pager alignment unavailable", unavailable);
            }
        }

        void reveal(int index, float fraction) throws ReflectiveOperationException {
            api.directIndex.invoke(state, fraction, index, true);
        }

        int pageIndex() throws ReflectiveOperationException {
            return (Integer) api.currentPage.invoke(state);
        }

        float pageFraction() throws ReflectiveOperationException {
            return (Float) api.pageFraction.invoke(state);
        }

        @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
            Runnable expire = () -> { pending = null; timeout.run(); reconcile(); };
            handler.postDelayed(expire, 800);
            return () -> handler.removeCallbacks(expire);
        }

        @Override public void plan(RegisteredComponentAdapter.Control target, FocusController.Request request,
                Consumer<RegisteredComponentAdapter.Plan> ready) {
            alignFocused(target, request, false);
            ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
        }

        @Override public int offset() {
            try { return pageIndex(); }
            catch (ReflectiveOperationException error) { return 0; }
        }
    }

    static final class Row extends Lifecycle {
        final ListBinding list;
        final NavigationGraph.Key key;
        final int index;
        final Object requester, focus, layer, scale;
        final Bounds bounds;
        Object action;
        NativeComposeControl control;
        boolean focused;

        Row(ListBinding list, NavigationGraph.Key key, int index, Object action) throws ReflectiveOperationException {
            this.list = list;
            bounds = new Bounds(() -> list.handler.post(list::reconcile));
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
            return live && list.live && (list.source.radio == null
                    || list.source.radio.currentRow(list.source, action, index, key.item) && bounds.attached())
                    && index < list.source.ids.size()
                    && key.equals(list.source.ids.get(index));
        }

        void bind(RegisteredComponentAdapter adapter) {
            if (control != null || !usable()) return;
            String route = list.page == null ? ROUTE : list.page.route;
            control = new NativeComposeControl(adapter, key, route, SCOPE, this::usable, this::activate,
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

    /** Observe the real, unscaled clickable before its focus-only drawing transforms. */
    static final class Bounds {
        WeakReference<Object> coordinates = new WeakReference<>(null);
        private final Object placed;
        Bounds() { this(null); }
        Bounds(Runnable changed) {
            placed = api.callback((proxy, method, args) -> {
                if (coordinates.get() != args[0]) {
                    coordinates = new WeakReference<>(args[0]);
                    if (changed != null) changed.run();
                }
                return api.unit;
            });
        }

        boolean attached() {
            Object value = coordinates.get();
            if (value == null || api.position == null) return false;
            try { return Boolean.TRUE.equals(api.position.attached.invoke(value)); }
            catch (ReflectiveOperationException detached) { return false; }
        }


        Object observe(Object modifier) throws ReflectiveOperationException {
            return api.position == null ? modifier : api.position.onPlaced.invoke(null, modifier, placed);
        }
    }

    static NewEditorialPosition position() { return api.position; }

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
        final Method directIndex, currentPage, pageFraction, outerReveal;
        final Object localActivity;
        final NewEditorialPosition position;
        Api(ClassLoader loader) throws ReflectiveOperationException {
            super(loader);
            Class<?> pager = Class.forName("X.S", false, loader);
            directIndex = pager.getMethod("v", float.class, int.class, boolean.class);
            currentPage = pager.getMethod("l");
            pageFraction = pager.getMethod("m");
            Class<?> outer = Class.forName("U.P", false, loader);
            outerReveal = outer.getMethod("l", int.class, int.class, boolean.class);
            position = NewEditorialPosition.optional(loader);
            localActivity = Class.forName("f.h", false, loader).getField("a").get(null);
        }
    }
}
