package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.compose.PinnedRememberObserver.ABANDONED;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.FORGOTTEN;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.REMEMBERED;

import static tv.applemusic.navigation.library.LibraryPinEditLayout.GRID;
import static tv.applemusic.navigation.library.LibraryPinEditLayout.ROUTE;
import static tv.applemusic.navigation.library.LibraryPinEditLayout.SCOPE;
import static tv.applemusic.navigation.library.PinnedLibraryApi.call;
import static tv.applemusic.navigation.library.PinnedLibraryApi.field;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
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

/** Binds the native remove icon in the actual pin-editing grid. */
public final class LibraryPinEditorOwner {
    private static final String LOG = "TVLibraryPinEdit";
    private static final String STOCK = "com.apple.android.music.library3.";
    private static final String FRAGMENT = STOCK + "LibraryComposeContentFragment";
    private static final String EDIT = "LIBRARY_EDIT_PINS";
    private static final int GRID_GROUP = 0x132bc464;
    private static final int ITEM_GROUP = 0x132bc465;
    private static final long GRAY = 0xff57575700000000L;
    private static final long MOVING_GRAY = 0xff79797900000000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Object, Owner> OWNERS = new WeakHashMap<>();
    private static PinnedLibraryApi api;

    private LibraryPinEditorOwner() {}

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
            Object mode = field(builder, "k");
            if (!editing(api.value.invoke(mode))) {
                if (owner != null) owner.retireAfterComposition();
                return;
            }
            if (owner == null || owner.closed || owner.retiring || owner.grid != grid) {
                if (owner != null) owner.retireAfterComposition();
                AndroidWindowNavigation window = AndroidWindowNavigation.forActivity((Activity) activity);
                if (window == null) return;
                owner = new Owner(fragment, grid, window, (Activity) activity);
                OWNERS.put(fragment, owner);
            }
            owner.mode = mode;
            owner.hidden = Boolean.TRUE.equals(call(fragment, "isHidden"));
            Owner active = owner;
            inGroup(composer, GRID_GROUP, Owner.class, remembered -> {
                if (remembered != active) api.remember.invoke(composer, active.observer);
                return active;
            });
        } catch (ReflectiveOperationException | RuntimeException failure) {
            failed(owner, failure);
        }
    }

    /** Read the exact stock pin interval after LazyGridScope construction. */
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
            owner.model = new Snapshot(builder, nativeScope, owner.rtl());
            owner.reorder.bind(owner.model.renderer, owner.model.factory, owner.model.start, owner.model.rows,
                    owner.model.layout.slots);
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

    /** The original compose clickable remains installed and retains the same remove callback. */
    public static Object removeBadge(Object modifier, Object action, Object card, Object shape, Object composer) {
        if (!main() || api == null || !named(action, "X.f") || !named(card, STOCK + "p")) return modifier;
        Owner owner = null;
        try {
            Object media = field(card, "a");
            if (!Boolean.TRUE.equals(field(card, "b")) || (Integer) field(action, "a") != 2
                    || field(action, "c") != media) return modifier;
            Object fragment = field(card, "c");
            Object unpin = field(action, "b");
            if (!named(unpin, "Rb.h0") || (Integer) field(unpin, "a") != 8
                    || field(unpin, "b") != fragment) return modifier;
            owner = OWNERS.get(fragment);
            if (owner == null || owner.closed || owner.retiring || owner.model == null) return modifier;
            Owner active = owner;
            Key key = active.model.byModel.get(media);
            if (key == null || active.model.localIndex(key) != (Integer) field(card, "d")) return modifier;
            Entry entry = inGroup(composer, ITEM_GROUP, Entry.class, remembered -> {
                if (remembered != null && remembered.owner == active && remembered.key.equals(key)) return remembered;
                Entry created = new Entry(active, key);
                api.remember.invoke(composer, created.observer);
                return created;
            });
            entry.media = media;
            entry.action = action;
            if (entry.attached && active.live.get(key) != entry) active.add(entry);
            boolean moving = Boolean.TRUE.equals(api.value.invoke(entry.moving));
            Object next = Boolean.TRUE.equals(api.value.invoke(entry.drawing))
                    ? api.colorBackground.invoke(null, modifier, moving ? MOVING_GRAY : GRAY, shape) : modifier;
            next = active.reorder.modifier(next, entry.onKey);
            next = api.position(next, entry.onPosition);
            next = api.requesterHook.invoke(null, next, entry.requester);
            return api.focusEvent.invoke(null, next, entry.onFocus);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            failed(owner, failure);
            return modifier;
        }
    }

    private static final class Snapshot {
        final LibraryPinEditLayout layout;
        final Map<Object, Key> byModel = new IdentityHashMap<>();
        final int start;
        final Object renderer, factory;
        final List<?> rows;

        Snapshot(Object builder, Object nativeScope, boolean rtl) throws ReflectiveOperationException {
            Object fragment = field(builder, "c");
            Object vec = field(field(nativeScope, "b"), "a");
            Object[] intervals = (Object[]) field(vec, "a");
            int length = (Integer) field(vec, "c");
            List<String> identities = new ArrayList<>();
            List<?> models = null;
            Object nativeRenderer = null, nativeFactory = null;
            int first = 0;
            for (int i = 0; i < length; i++) {
                Object interval = intervals[i];
                Object methods = field(interval, "c");
                Object renderer = field(field(methods, "d"), "c");
                if (!named(renderer, STOCK + "o")) continue;
                if (models != null || field(renderer, "c") != fragment || !Boolean.TRUE.equals(field(renderer, "f")))
                    throw new IllegalStateException("Unexpected pin edit interval");
                models = (List<?>) field(renderer, "a");
                first = (Integer) field(interval, "a");
                if (models.size() != (Integer) field(interval, "b")) throw new IllegalStateException("Pin count drift");
                nativeRenderer = renderer;
                nativeFactory = field(methods, "a");
                for (int local = 0; local < models.size(); local++) {
                    Object key = api.keyAction.invoke(nativeFactory, local);
                    if (!(key instanceof String) || !((String) key).startsWith("library-pin_item-key-type:"))
                        throw new IllegalStateException("Unexpected native pin key");
                    identities.add((String) key);
                }
            }
            start = first;
            renderer = nativeRenderer;
            factory = nativeFactory;
            rows = models;
            layout = new LibraryPinEditLayout(identities, first, (Integer) field(builder, "d"), rtl);
            if (models != null) {
                int index = 0;
                for (Key key : layout.slots.keySet()) {
                    if (byModel.put(models.get(index++), key) != null)
                        throw new IllegalStateException("Duplicate native pin model");
                }
            }
        }

        int localIndex(Key key) { return layout.slots.get(key).index - start; }
    }

    private static final class Owner implements InvocationHandler, IndexedContainer.NativeLayout, LibraryReorderMode.Host {
        final Object grid, observer;
        final LibraryReorderMode reorder;
        final Activity activity;
        final WindowRouteCoordinator regions;
        final RegisteredComponentAdapter adapter;
        final IndexedContainer container;
        final FocusPresentationGroup presentation = new FocusPresentationGroup();
        final Map<Key, Entry> live = new LinkedHashMap<>();
        Object mode;
        Snapshot model;
        LibraryPinEditLayout installed;
        WindowRouteCoordinator.Handle handle;
        boolean attached, hidden, queued, entered, retiring, closed, delegatedOk;

        Owner(Object fragment, Object grid, AndroidWindowNavigation window, Activity activity)
                throws ReflectiveOperationException {
            this.grid = grid;
            this.activity = activity;
            observer = remember(this);
            regions = window.session().regions();
            reorder = new LibraryReorderMode(api, LibraryReorderBinding.Kind.PINS, grid, fragment, regions, this);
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
            if (!attached || closed || retiring || hidden || model == null) return;
            LibraryPinEditLayout next = model.layout;
            if (next.first == null) {
                removeHandle();
                adapter.setModel(next.slots);
                installed = null;
                for (Entry entry : new ArrayList<>(live.values())) entry.bind();
                return;
            }
            boolean changed = !next.sameLayout(installed) || delegatedOk != reorder.available();
            delegatedOk = reorder.available();
            adapter.setModel(next.slots);
            installed = next;
            for (Entry entry : new ArrayList<>(live.values())) entry.bind();
            if (handle == null) handle = regions.registerContent(next.graph, adapter, next.first, next.exits(delegatedOk));
            else if (changed) regions.updateContent(handle, next.graph, next.first, next.exits(delegatedOk));
            Key current = adapter.nativeFocusedKey();
            if (current != null) regions.focused(handle, current);
            else regions.reconcile();
            if (!entered) entered = current != null || regions.requestEntry(handle);
            reorder.confirm(current);
        }

        @Override public WindowRouteCoordinator.Handle region() { return handle; }

        @Override public Key destination(Key from, Direction direction) { return model.layout.destination(from, direction); }

        @Override public boolean visible() {
            return attached && !closed && !retiring && !hidden && model != null && model.layout == installed;
        }

        boolean rtl() {
            return activity.getWindow().getDecorView().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        }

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
            model = null;
            installed = null;
            mode = null;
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
            // This small destructive affordance uses stock Compose focus visibility.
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
        Object action, media;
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
            RegisteredComponentAdapter.Slot item = owner.model.layout.slots.get(key);
            if (item == null || !usable()) {
                closeControl();
                return;
            }
            if (control == null) {
                control = new NativeComposeControl(owner.adapter, key, ROUTE, SCOPE, this::usable,
                        this::removePin, new PinnedComposeRequester(requester));
                control.bindPresentation(owner.presentation, FocusStyle.Role.DESTRUCTIVE, this);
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
        @Override public void activate() { removePin(); }
        @Override public void moving(boolean value) throws ReflectiveOperationException { api.setValue.invoke(moving, value); }

        @Override public boolean usable() {
            return !owner.closed && !owner.retiring && !owner.hidden && attached && placed && owner.live.get(key) == this
                    && owner.model != null && key.equals(owner.model.byModel.get(media)) && action != null;
        }

        boolean removePin() {
            if (!usable() || !focused) return false;
            try {
                if (owner.mode == null || !editing(api.value.invoke(owner.mode))) return false;
                api.action.invoke(action);
                return true;
            } catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w(LOG, "Native pin removal unavailable", failure);
                return false;
            }
        }

        @Override public FocusStyle.State readNativeState(NativeFocusBinding.Item ignored) {
            boolean present = usable();
            return new FocusStyle.State(present, present, present, focused, false, false, false, false, true);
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
            case "toString": return "Native Library pin editor";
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
        Log.w(LOG, "Native Library pin edit binding unavailable", failure);
    }
}
