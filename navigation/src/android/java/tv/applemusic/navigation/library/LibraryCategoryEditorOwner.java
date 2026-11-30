package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.compose.PinnedRememberObserver.ABANDONED;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.FORGOTTEN;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.REMEMBERED;

import static tv.applemusic.navigation.library.PinnedLibraryApi.call;
import static tv.applemusic.navigation.library.PinnedLibraryApi.field;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;
import tv.applemusic.navigation.visual.NativeFocusBinding;

/** The in-place native category checkbox editor, scoped independently of the read-only Library. */
public final class LibraryCategoryEditorOwner {
    private static final String LOG = "TVLibraryCategoryEdit";
    private static final String STOCK = "com.apple.android.music.library3.";
    private static final String FRAGMENT = STOCK + "LibraryComposeContentFragment";
    private static final String EDIT = "LIBRARY_EDIT_CATEGORIES";
    private static final String ROUTE = "library-category-editor";
    private static final String SCOPE = ROUTE + ":content";
    private static final String GROUP = ROUTE + ":toggles";
    private static final String GRID = ROUTE + ":lazy";
    private static final int GRID_GROUP = 0x132bc462;
    private static final int ITEM_GROUP = 0x132bc463;
    private static final long GRAY = 0xff57575700000000L;
    private static final long MOVING_GRAY = 0xff79797900000000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Object, Owner> OWNERS = new WeakHashMap<>();
    private static PinnedLibraryApi api;

    private LibraryCategoryEditorOwner() {}

    /** Prepare the real V.Y state in the rendered stock grid. */
    public static void grid(Object builder, Object grid, Object composer) {
        if (!main()) return;
        Owner owner = null;
        try {
            Object fragment = field(builder, "c");
            if (!named(fragment, FRAGMENT)) return;
            owner = OWNERS.get(fragment);
            Object activity = call(fragment, "getActivity");
            if (!(activity instanceof Activity) || !tv((Activity) activity)) return;
            if (api == null) api = new PinnedLibraryApi(composer.getClass().getClassLoader());
            if (!editing(api.value.invoke(field(builder, "k")))) {
                if (owner != null) owner.retireAfterComposition();
                return;
            }
            if (owner == null || owner.closed || owner.retiring || owner.grid != grid) {
                if (owner != null) owner.retireAfterComposition();
                AndroidWindowNavigation window = AndroidWindowNavigation.forActivity((Activity) activity);
                if (window == null) return;
                owner = new Owner(fragment, grid, window);
                OWNERS.put(fragment, owner);
            }
            Owner active = owner;
            inGroup(composer, GRID_GROUP, Owner.class, remembered -> {
                if (remembered != active) api.remember.invoke(composer, active.observer);
                return active;
            });
        } catch (ReflectiveOperationException | RuntimeException failure) {
            failed(owner, failure);
        }
    }

    /** Read the exact stock category interval after LazyGridScope construction. */
    public static void model(Object builder, Object nativeScope) {
        if (!main() || api == null) return;
        Owner owner = null;
        try {
            owner = OWNERS.get(field(builder, "c"));
            if (owner == null || owner.closed || owner.retiring) return;
            if (!editing(api.value.invoke(field(builder, "k")))) {
                owner.retireAfterComposition();
                return;
            }
            owner.model = categories(nativeScope, owner);
            owner.schedule();
        } catch (ReflectiveOperationException | RuntimeException failure) {
            failed(owner, failure);
        }
    }

    public static void hidden(Object fragment, boolean hidden) {
        if (!main()) return;
        Owner owner = OWNERS.get(fragment);
        if (owner == null || owner.closed) return;
        owner.hidden = hidden;
        if (hidden) owner.removeHandle();
        else owner.schedule();
    }

    public static void detach(Object fragment) {
        if (!main()) return;
        Owner owner = OWNERS.remove(fragment);
        if (owner != null) owner.close();
    }

    /** Runs before the actual native clickable and retains its own editable selection state. */
    public static Object toggle(Object modifier, Object action, Object composer) {
        if (!main() || api == null || !named(action, STOCK + "J")) return modifier;
        Owner owner = null;
        try {
            if ((Integer) field(action, "a") != 0 || !editing(field(action, "c"))) return modifier;
            Object callback = field(action, "b");
            if (!named(callback, "Pi.b") || (Integer) field(callback, "a") != 1) return modifier;
            Object fragment = field(field(callback, "b"), "b");
            owner = OWNERS.get(fragment);
            if (owner == null || owner.closed || owner.retiring) return modifier;
            Owner active = owner;
            Key key = category(field(action, "d"));
            if (!active.model.containsKey(key)) return modifier;
            Entry entry = inGroup(composer, ITEM_GROUP, Entry.class, remembered -> {
                if (remembered != null && remembered.owner == active && remembered.key.equals(key)) return remembered;
                Entry created = new Entry(active, key);
                api.remember.invoke(composer, created.observer);
                return created;
            });
            entry.action = action;
            entry.checked = field(action, "e");
            if (entry.attached && active.live.get(key) != entry) active.add(entry);
            boolean moving = Boolean.TRUE.equals(api.value.invoke(entry.moving));
            Object next = Boolean.TRUE.equals(api.value.invoke(entry.drawing))
                    ? api.colorBackground.invoke(null, modifier, moving ? MOVING_GRAY : GRAY, api.categoryShape) : modifier;
            next = active.reorder.modifier(next, entry.onKey);
            next = api.position(next, entry.onPosition);
            next = api.requesterHook.invoke(null, next, entry.requester);
            return api.focusEvent.invoke(null, next, entry.onFocus);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            failed(owner, failure);
            return modifier;
        }
    }

    private static Map<Key, RegisteredComponentAdapter.Slot> categories(Object nativeScope, Owner owner)
            throws ReflectiveOperationException {
        Object vec = field(field(nativeScope, "b"), "a");
        Object[] intervals = (Object[]) field(vec, "a");
        int length = (Integer) field(vec, "c");
        for (int i = 0; i < length; i++) {
            Object interval = intervals[i];
            Object method = field(interval, "c");
            Object renderer = field(field(method, "d"), "c");
            if (!named(renderer, STOCK + "N0")) continue;
            List<?> rows = (List<?>) field(renderer, "a");
            int start = (Integer) field(interval, "a");
            if (rows.size() != (Integer) field(interval, "b")) throw new IllegalStateException("Category count drift");
            Map<Key, RegisteredComponentAdapter.Slot> items = new LinkedHashMap<>();
            for (int item = 0; item < rows.size(); item++) {
                Key key = category(rows.get(item));
                if (items.put(key, new RegisteredComponentAdapter.Slot(GRID, start + item)) != null) {
                    throw new IllegalStateException("Duplicate Library category editor item");
                }
            }
            owner.bindReorder(renderer, field(method, "a"), start, rows, items);
            return items;
        }
        owner.reorder.bind(null, null, 0, Collections.emptyList(), Collections.emptyMap());
        return Collections.emptyMap();
    }

    private static Key category(Object model) {
        if (!(model instanceof Enum<?>) || !"com.apple.android.music.library.model.LibrarySections"
                .equals(((Enum<?>) model).getDeclaringClass().getName())) {
            throw new IllegalArgumentException("Unexpected Library category model");
        }
        return new Key(GROUP, ((Enum<?>) model).name());
    }

    private static final class Owner implements InvocationHandler, IndexedContainer.NativeLayout, LibraryReorderMode.Host {
        final Object grid, observer;
        final LibraryReorderMode reorder;
        final WindowRouteCoordinator regions;
        final RegisteredComponentAdapter adapter;
        final IndexedContainer container;
        final FocusPresentationGroup presentation = new FocusPresentationGroup();
        final Map<Key, Entry> live = new LinkedHashMap<>();
        Map<Key, RegisteredComponentAdapter.Slot> model = Collections.emptyMap();
        Map<Key, RegisteredComponentAdapter.Slot> installed = Collections.emptyMap();
        WindowRouteCoordinator.Handle handle;
        boolean attached, hidden, queued, entered, retiring, closed;
        NavigationGraph graph;
        boolean delegatedOk;

        Owner(Object fragment, Object grid, AndroidWindowNavigation window) throws ReflectiveOperationException {
            this.grid = grid;
            observer = remember(this);
            regions = window.session().regions();
            reorder = new LibraryReorderMode(api, LibraryReorderBinding.Kind.CATEGORIES, grid, fragment, regions, this);
            adapter = new RegisteredComponentAdapter(window.session().focus(), new PositionController());
            container = new IndexedContainer(this);
            adapter.registerContainer(GRID, container);
            presentation.context(true, true, !ValueAnimator.areAnimatorsEnabled());
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case REMEMBERED: attached = true; schedule(); return null;
                case FORGOTTEN:
                case ABANDONED: close(); return null;
                default: return proxyObject(proxy, method, args);
            }
        }

        void schedule() {
            if (queued || retiring || closed) return;
            queued = true;
            MAIN.post(() -> {
                queued = false;
                try { apply(); }
                catch (RuntimeException failure) { failed(this, failure); }
            });
        }

        private void apply() {
            if (!attached || closed || retiring || hidden) return;
            if (model.isEmpty()) {
                removeHandle();
                return;
            }
            boolean changed = !sameSlots() || delegatedOk != reorder.available();
            delegatedOk = reorder.available();
            adapter.setModel(model);
            installed = model;
            for (Entry entry : new ArrayList<>(live.values())) entry.bind();
            if (handle == null || changed) {
                List<Node> nodes = new ArrayList<>();
                for (Key key : model.keySet()) nodes.add(new Node(key, "checkbox", true));
                Key first = nodes.get(0).key;
                graph = new NavigationGraph.Builder(ROUTE, SCOPE)
                        .group(GROUP, NavigationGraph.Layout.VERTICAL, nodes, first)
                        .entryItem(first).build();
                WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(
                        Collections.singletonList(first), Collections.singletonList(GROUP),
                        Collections.emptyList(), Collections.emptyList(), null,
                        delegatedOk ? model.keySet() : Collections.emptyList());
                if (handle == null) handle = regions.registerContent(graph, adapter, first, exits);
                else regions.updateContent(handle, graph, first, exits);
            }
            Key current = adapter.nativeFocusedKey();
            if (current != null) regions.focused(handle, current);
            else regions.reconcile();
            if (!entered) entered = current != null || regions.requestEntry(handle);
            reorder.confirm(current);
        }

        private boolean sameSlots() {
            if (!installed.keySet().equals(model.keySet())) return false;
            for (Map.Entry<Key, RegisteredComponentAdapter.Slot> item : model.entrySet()) {
                if (installed.get(item.getKey()).index != item.getValue().index) return false;
            }
            return true;
        }

        void bindReorder(Object renderer, Object keyFactory, int start, List<?> rows,
                Map<Key, RegisteredComponentAdapter.Slot> slots) {
            reorder.bind(renderer, keyFactory, start, rows, slots);
        }

        @Override public WindowRouteCoordinator.Handle region() { return handle; }

        @Override public Key destination(Key from, NavigationGraph.Direction direction) {
            if (!model.containsKey(from)) return null;
            NavigationGraph.Destination next = graph.move(from, direction, false, ignored -> null);
            return next == null ? null : next.node.key;
        }

        @Override public boolean visible() { return attached && !closed && !retiring && !hidden && model == installed; }

        void add(Entry entry) {
            if (closed) return;
            Entry previous = live.put(entry.key, entry);
            if (previous != null && previous != entry) previous.closeControl();
            schedule();
        }

        void remove(Entry entry) {
            reorder.forget(entry);
            live.remove(entry.key, entry);
            entry.closeControl();
            schedule();
        }

        void removeHandle() {
            reorder.closeScope();
            WindowRouteCoordinator.Handle old = handle;
            handle = null;
            if (old != null) regions.remove(old);
        }

        void retireAfterComposition() {
            if (closed || retiring) return;
            retiring = true;
            MAIN.post(this::close);
        }

        void close() {
            if (closed) return;
            closed = true;
            removeHandle();
            live.values().forEach(Entry::closeControl);
            live.clear();
            model = installed = Collections.emptyMap();
        }

        @Override public void realizeIndex(int index, FocusController.Request request) {
            try { api.directIndex.invoke(grid, index, 0, true); }
            catch (ReflectiveOperationException failure) { throw new IndexedContainer.NativeUnavailable(); }
        }

        @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
            MAIN.postDelayed(timeout, 1000L);
            return () -> MAIN.removeCallbacks(timeout);
        }

        @Override public void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                Consumer<RegisteredComponentAdapter.Plan> ready) {
            // Categories use the stock grid's native focus visibility operation.
            // There is no independent position anchor in the editing scope.
        }

        @Override public void cancel(FocusController.Request request) {}

        @Override public int offset() {
            try { return (Integer) api.firstOffset.invoke(grid); }
            catch (ReflectiveOperationException failure) { return 0; }
        }
    }

    private static final class Entry implements InvocationHandler, NativeFocusBinding.Component, LibraryReorderMode.Row {
        final Owner owner;
        final Key key;
        final Object observer, requester, drawing, moving, onFocus, onKey;
        final InvocationHandler onPosition;
        Object action, checked;
        NativeComposeControl control;
        boolean attached, placed, focused;

        Entry(Owner owner, Key key) throws ReflectiveOperationException {
            this.owner = owner;
            this.key = key;
            observer = remember(this);
            requester = api.requester.getConstructor().newInstance();
            drawing = api.makeState.invoke(null, false);
            moving = api.makeState.invoke(null, false);
            onKey = owner.reorder.callback(this);
            onFocus = api.proxy(api.function, (proxy, method, args) -> {
                focused = args[0] == api.active || args[0] == api.captured;
                if (control != null) control.onFocusChanged(focused);
                owner.reorder.focusChanged(this);
                owner.schedule();
                return api.unit;
            });
            onPosition = (proxy, method, args) -> {
                if (!placed || owner.reorder.waitingForLayout()) {
                    placed = true;
                    owner.schedule();
                }
                return api.unit;
            };
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case REMEMBERED: attached = true; owner.add(this); return null;
                case FORGOTTEN:
                case ABANDONED: attached = false; owner.remove(this); return null;
                default: return proxyObject(proxy, method, args);
            }
        }

        void bind() {
            RegisteredComponentAdapter.Slot item = owner.model.get(key);
            if (item == null) {
                closeControl();
                return;
            }
            if (control == null && usable()) {
                control = new NativeComposeControl(owner.adapter, key, ROUTE, SCOPE, this::usable,
                        this::toggle, new PinnedComposeRequester(requester));
                control.bindPresentation(owner.presentation, FocusStyle.Role.OPTION, this);
                if (focused) control.onFocusChanged(true);
            }
            if (control != null) owner.container.onItemBound(key, item.index);
        }

        void closeControl() {
            NativeComposeControl previous = control;
            control = null;
            if (previous != null) previous.close();
        }

        @Override public Key key() { return key; }
        @Override public boolean focused() { return focused; }
        @Override public void activate() { toggle(); }
        @Override public void moving(boolean value) throws ReflectiveOperationException { api.setValue.invoke(moving, value); }

        @Override public boolean usable() {
            return !owner.closed && !owner.retiring && !owner.hidden && attached && placed && owner.live.get(key) == this
                    && owner.model.containsKey(key) && action != null;
        }

        boolean toggle() {
            if (!usable() || !focused) return false;
            try {
                if (!editing(field(action, "c"))) return false;
                api.action.invoke(action);
                return true;
            } catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w(LOG, "Native toggle unavailable", failure);
                return false;
            }
        }

        @Override public FocusStyle.State readNativeState(NativeFocusBinding.Item ignored) {
            boolean present = usable();
            boolean selected = false;
            try { selected = checked != null && Boolean.TRUE.equals(api.value.invoke(checked)); }
            catch (ReflectiveOperationException error) { Log.w(LOG, "Native checked state unavailable", error); }
            return new FocusStyle.State(present, present, present, focused, false, selected, false, false, true);
        }

        @Override public void present(FocusStyle.Presentation style) {
            try { api.setValue.invoke(drawing, style.highlight == FocusStyle.Highlight.NATIVE_GRAY_FILL); }
            catch (ReflectiveOperationException error) { Log.w(LOG, "Native focus drawing unavailable", error); }
        }

        @Override public void clearPresentation() {
            try { api.setValue.invoke(drawing, false); }
            catch (ReflectiveOperationException error) { Log.w(LOG, "Native drawing cleanup unavailable", error); }
        }
    }

    private interface SlotUpdate<T> {
        T apply(T old) throws ReflectiveOperationException;
    }

    private static <T extends InvocationHandler> T inGroup(Object composer, int group, Class<T> type,
            SlotUpdate<T> update) throws ReflectiveOperationException {
        api.start.invoke(composer, group);
        try {
            Object current = api.remembered.invoke(composer);
            InvocationHandler handler = current != null && Proxy.isProxyClass(current.getClass())
                    ? Proxy.getInvocationHandler(current) : null;
            return update.apply(type.isInstance(handler) ? type.cast(handler) : null);
        } finally {
            try { api.end.invoke(composer); }
            catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Native Library edit composition group unclosed", failure);
            }
        }
    }

    private static Object remember(InvocationHandler lifecycle) {
        return Proxy.newProxyInstance(api.observer.getClassLoader(), new Class<?>[]{api.observer}, lifecycle);
    }

    private static Object proxyObject(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "hashCode": return System.identityHashCode(proxy);
            case "equals": return proxy == args[0];
            case "toString": return "Native Library category editor";
            default: throw new IllegalStateException("Unexpected native Library edit lifecycle event");
        }
    }

    private static boolean editing(Object state) {
        return state instanceof Enum<?> && EDIT.equals(((Enum<?>) state).name());
    }

    private static boolean named(Object value, String name) {
        return value != null && name.equals(value.getClass().getName());
    }

    private static boolean main() { return Looper.myLooper() == Looper.getMainLooper(); }

    private static boolean tv(Activity activity) {
        return (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    private static void failed(Owner owner, Exception failure) {
        if (owner != null) owner.retireAfterComposition();
        Log.w(LOG, "Native Library category edit binding unavailable", failure);
    }
}
