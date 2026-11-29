package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.library.PinnedLibraryApi.call;
import static tv.applemusic.navigation.library.PinnedLibraryApi.field;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;

import java.lang.reflect.Field;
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
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.input.InputRouter;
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
    private static final long MOVE_LAYOUT_TIMEOUT_MS = 1000L;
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
            next = active.previewKey.invoke(null, next, entry.onKey);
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
        owner.reorder = null;
        return Collections.emptyMap();
    }

    private static Key category(Object model) {
        if (!(model instanceof Enum<?>) || !"com.apple.android.music.library.model.LibrarySections"
                .equals(((Enum<?>) model).getDeclaringClass().getName())) {
            throw new IllegalArgumentException("Unexpected Library category model");
        }
        return new Key(GROUP, ((Enum<?>) model).name());
    }

    private static final class Owner implements InvocationHandler, IndexedContainer.NativeLayout {
        final Object fragment, grid, observer;
        final Method previewKey;
        final Field nativeKeyEvent;
        final WindowRouteCoordinator regions;
        final RegisteredComponentAdapter adapter;
        final IndexedContainer container;
        final FocusPresentationGroup presentation = new FocusPresentationGroup();
        final Map<Key, Entry> live = new LinkedHashMap<>();
        Map<Key, RegisteredComponentAdapter.Slot> model = Collections.emptyMap();
        Map<Key, RegisteredComponentAdapter.Slot> installed = Collections.emptyMap();
        WindowRouteCoordinator.Handle handle;
        boolean attached, hidden, queued, entered, retiring, closed;
        LibraryCategoryReorder reorder, pendingMove;
        int pendingDirection;
        Entry heldEntry;
        Key movingKey;
        NavigationHistory.Frame moveOrigin;
        boolean holdTriggered, reorderWarned;
        long heldDownTime = -1, backDownTime = -1;
        final Runnable hold = this::startMove;
        final Runnable expireMove = this::cancelPendingMove;

        Owner(Object fragment, Object grid, AndroidWindowNavigation window) throws ReflectiveOperationException {
            this.fragment = fragment;
            this.grid = grid;
            previewKey = api.type("g1.e").getMethod("b", api.type("O0.i"), api.function);
            nativeKeyEvent = api.type("g1.b").getField("a");
            observer = remember(this);
            regions = window.session().regions();
            adapter = new RegisteredComponentAdapter(window.session().focus(), new PositionController());
            container = new IndexedContainer(this);
            adapter.registerContainer(GRID, container);
            presentation.context(true, true, !ValueAnimator.areAnimatorsEnabled());
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "f": attached = true; schedule(); return null;
                case "d":
                case "e": close(); return null;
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
            boolean changed = !sameSlots();
            adapter.setModel(model);
            installed = model;
            for (Entry entry : new ArrayList<>(live.values())) entry.bind();
            if (handle == null || changed) {
                List<Node> nodes = new ArrayList<>();
                for (Key key : model.keySet()) nodes.add(new Node(key, "checkbox", true));
                Key first = nodes.get(0).key;
                NavigationGraph graph = new NavigationGraph.Builder(ROUTE, SCOPE)
                        .group(GROUP, NavigationGraph.Layout.VERTICAL, nodes, first)
                        .entryItem(first).build();
                WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(
                        Collections.singletonList(first), Collections.singletonList(GROUP),
                        Collections.emptyList(), Collections.emptyList(), null,
                        reorder == null ? Collections.emptyList() : model.keySet());
                if (handle == null) handle = regions.registerContent(graph, adapter, first, exits);
                else regions.updateContent(handle, graph, first, exits);
            }
            Key current = adapter.nativeFocusedKey();
            if (current != null) regions.focused(handle, current);
            else regions.reconcile();
            if (!entered) entered = current != null || regions.requestEntry(handle);
            confirmMove(current);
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
            LibraryCategoryReorder previous = reorder;
            try {
                if (previous != null && previous.matches(renderer, start, rows)) return;
                reorder = new LibraryCategoryReorder(api, grid, fragment, renderer, keyFactory, start, rows, slots);
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                reorder = null;
                if (!reorderWarned) {
                    reorderWarned = true;
                    Log.w(LOG, "Native category movement unavailable", unavailable);
                }
            }
            if ((previous == null) != (reorder == null)) installed = Collections.emptyMap();
        }

        boolean key(Entry entry, KeyEvent event) {
            int code = event.getKeyCode();
            boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
            boolean up = event.getAction() == KeyEvent.ACTION_UP;
            if (!down && !up || !entry.usable() || !entry.focused) return false;
            if (code == KeyEvent.KEYCODE_BACK && up && backDownTime == event.getDownTime()) {
                backDownTime = -1;
                return true;
            }
            boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                    || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
            if (movingKey != null) {
                if (ok && heldDownTime == event.getDownTime()) {
                    if (up) cancelHold();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_BACK || ok) {
                    if (down && event.getRepeatCount() == 0) {
                        if (!ok) backDownTime = event.getDownTime();
                        finishMove();
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    if (down && event.getRepeatCount() == 0 && movingKey.equals(entry.key)) {
                        tryMove(code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1);
                    }
                    return true;
                }
                return code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT;
            }
            if (!ok || reorder == null || handle == null || !regions.ownsInput(handle)) return false;
            if (down && event.getRepeatCount() == 0) {
                cancelHold();
                heldEntry = entry;
                heldDownTime = event.getDownTime();
                MAIN.postDelayed(hold, InputRouter.DEFAULT_HOLD_MILLIS);
            } else if (up && heldDownTime == event.getDownTime()) {
                if (!event.isCanceled() && !holdTriggered
                        && event.getEventTime() - heldDownTime >= InputRouter.DEFAULT_HOLD_MILLIS) startMove();
                boolean toggle = !event.isCanceled() && !holdTriggered && heldEntry == entry;
                cancelHold();
                if (toggle) entry.toggle();
            }
            return true;
        }

        void startMove() {
            Entry entry = heldEntry;
            if (entry == null) return;
            holdTriggered = true;
            if (!entry.focused || !entry.usable() || reorder == null || model.size() < 2
                    || !regions.ownsInput(handle)) return;
            try {
                Object view = call(fragment, "getView");
                if (!(view instanceof View) || !((View) view).hasWindowFocus() || !reorder.current()) return;
                NavigationHistory.Frame origin = regions.capture();
                if (!regions.setNativeInput(handle, true)) return;
                moveOrigin = origin;
                movingKey = entry.key;
                api.setValue.invoke(entry.moving, true);
            } catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w(LOG, "Native category movement could not start", failure);
                finishMove();
            }
        }

        void tryMove(int direction) {
            if (reorder == null || pendingMove != null) return;
            try {
                if (reorder.move(movingKey, direction, model) != LibraryCategoryReorder.Result.NEED_ITEMS) return;
                int source = model.get(movingKey).index;
                pendingMove = reorder;
                pendingDirection = direction;
                // Realize the known adjacent pair in one grid request. The earlier slot keeps both in view.
                api.directIndex.invoke(grid, Math.min(source, source + direction), 0, true);
                MAIN.postDelayed(expireMove, MOVE_LAYOUT_TIMEOUT_MS);
            } catch (ReflectiveOperationException | RuntimeException failure) {
                cancelPendingMove();
                Log.w(LOG, "Native category movement failed", failure);
                finishMove();
            }
        }

        void confirmMove(Key current) {
            if (pendingMove == null) return;
            if (reorder != pendingMove || movingKey == null) {
                cancelPendingMove();
                return;
            }
            if (!movingKey.equals(current)) return;
            try {
                if (pendingMove.move(movingKey, pendingDirection, model) != LibraryCategoryReorder.Result.NEED_ITEMS) {
                    cancelPendingMove();
                }
            } catch (ReflectiveOperationException | RuntimeException failure) {
                cancelPendingMove();
                Log.w(LOG, "Native category movement failed", failure);
                finishMove();
            }
        }

        void cancelPendingMove() {
            pendingMove = null;
            MAIN.removeCallbacks(expireMove);
        }

        void cancelHold() {
            MAIN.removeCallbacks(hold);
            heldEntry = null;
            heldDownTime = -1;
            holdTriggered = false;
        }

        void finishMove() {
            cancelPendingMove();
            if (movingKey == null) return;
            Entry entry = live.get(movingKey);
            movingKey = null;
            NavigationHistory.Frame origin = moveOrigin;
            moveOrigin = null;
            if (entry != null) {
                try { api.setValue.invoke(entry.moving, false); }
                catch (ReflectiveOperationException error) { Log.w(LOG, "Could not clear movement styling", error); }
            }
            if (handle != null && regions.setNativeInput(handle, false) && entry != null && !entry.focused
                    && attached && !closed && !retiring && !hidden && model.containsKey(entry.key)) {
                regions.requestEntry(handle, origin);
            }
        }

        void add(Entry entry) {
            if (closed) return;
            Entry previous = live.put(entry.key, entry);
            if (previous != null && previous != entry) previous.closeControl();
            schedule();
        }

        void remove(Entry entry) {
            if (heldEntry == entry) cancelHold();
            if (entry.key.equals(movingKey)) finishMove();
            live.remove(entry.key, entry);
            entry.closeControl();
            schedule();
        }

        void removeHandle() {
            cancelHold();
            finishMove();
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

    private static final class Entry implements InvocationHandler, NativeFocusBinding.Component {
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
            onKey = api.proxy(api.function, (proxy, method, args) -> {
                Object event = owner.nativeKeyEvent.get(args[0]);
                return event instanceof KeyEvent && owner.key(this, (KeyEvent) event);
            });
            onFocus = api.proxy(api.function, (proxy, method, args) -> {
                focused = args[0] == api.active || args[0] == api.captured;
                if (control != null) control.onFocusChanged(focused);
                if (!focused && owner.heldEntry == this && owner.movingKey == null) owner.cancelHold();
                owner.schedule();
                return api.unit;
            });
            onPosition = (proxy, method, args) -> {
                if (!placed || owner.pendingMove != null) {
                    placed = true;
                    owner.schedule();
                }
                return api.unit;
            };
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "f": attached = true; owner.add(this); return null;
                case "d":
                case "e": attached = false; owner.remove(this); return null;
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

        boolean usable() {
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
