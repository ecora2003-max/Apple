package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.compose.PinnedRememberObserver.ABANDONED;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.FORGOTTEN;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.REMEMBERED;

import static tv.applemusic.navigation.library.LibraryLayout.GRID;
import static tv.applemusic.navigation.library.LibraryLayout.ROUTE;
import static tv.applemusic.navigation.library.LibraryLayout.SCOPE;
import static tv.applemusic.navigation.library.PinnedLibraryApi.call;
import static tv.applemusic.navigation.library.PinnedLibraryApi.field;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory.Frame;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.RegisteredComponentAdapter.Control;
import tv.applemusic.navigation.RegisteredComponentAdapter.Plan;
import tv.applemusic.navigation.RegisteredComponentAdapter.Slot;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.library.LibraryLayout.Item;
import tv.applemusic.navigation.library.LibraryLayout.Section;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner.AxisSnapshot;
import tv.applemusic.navigation.position.PositionPlanner.Span;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;
import tv.applemusic.navigation.visual.NativeFocusBinding;

/** Structural binding for the original LibraryComposeContentFragment LazyGrid. */
public final class LibraryContentOwner {
    private static final String LOG = "TVLibraryContent";
    private static final String STOCK = "com.apple.android.music.library3.";
    private static final String FRAGMENT = STOCK + "LibraryComposeContentFragment";
    private static final int GRID_GROUP = 0x132bc460;
    private static final int ITEM_GROUP = 0x132bc461;
    private static final long GRAY_RGB = 0x0057575700000000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Object, Owner> OWNERS = new WeakHashMap<>();
    private static final Map<Object, LibraryMediaOrigin> ORIGINS = new WeakHashMap<>();
    private static PinnedLibraryApi api;
    private static ArtworkDrawApi artworkDrawApi;
    private static LibraryMediaModifiers mediaModifiers;
    private static PinnedLibraryFocusNode libraryFocusNode;
    private static final float PEER_ARTWORK_BRIGHTNESS = 0.65f;

    private LibraryContentOwner() {}

    /** Compose hook immediately before the native grid render. */
    public static Object grid(Object modifier, Object grid, Object builder, Object composer) {
        if (!onMain()) return modifier;
        Owner owner = null;
        try {
            Object fragment = field(builder, "c");
            Object activity = call(fragment, "getActivity");
            if (!(activity instanceof Activity) || !isTv((Activity) activity)) return modifier;
            if (api == null) {
                api = new PinnedLibraryApi(composer.getClass().getClassLoader());
                artworkDrawApi = ArtworkDrawApi.optional();
                try {
                    libraryFocusNode = new PinnedLibraryFocusNode(api.type("O0.i$c"), api.type("B0.c"), api.requester,
                            api.type("T0.F"), api.type("K.b"));
                }
                catch (ReflectiveOperationException failure) {
                    Log.w(LOG, "Native Library focus-scroll identity unavailable", failure);
                }
                try { mediaModifiers = new LibraryMediaModifiers(api); }
                catch (ReflectiveOperationException | RuntimeException failure) {
                    Log.w(LOG, "Native Library stacking and click indication unavailable", failure);
                }
            }
            owner = OWNERS.get(fragment);
            if (owner == null || owner.disposed || owner.grid != grid) {
                if (owner != null) owner.close();
                owner = new Owner(fragment, (Activity) activity, grid);
                OWNERS.put(fragment, owner);
            }
            Owner rememberedOwner = owner;
            owner.hidden = Boolean.TRUE.equals(call(fragment, "isHidden"));
            remember(composer, GRID_GROUP, Owner.class, current -> {
                if (current != rememberedOwner) api.remember.invoke(composer, rememberedOwner.observer);
                return rememberedOwner;
            });
            return api.position(modifier, (proxy, method, args) -> {
                rememberedOwner.coordinates = args[0];
                return api.unit;
            });
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(owner, "Native library grid binding", failure);
            return modifier;
        }
    }

    /** Runs after the stock LazyGridScope builder has emitted all conditional intervals. */
    public static void model(Object builder, Object nativeScope) {
        if (!onMain()) return;
        Owner owner = null;
        try {
            owner = owner(field(builder, "c"));
            if (owner == null) return;
            Object pageState = api.value.invoke(field(builder, "k"));
            owner.model = pageState == null || "NORMAL".equals(((Enum<?>) pageState).name())
                    ? new Snapshot(builder, nativeScope, owner.rtl()) : null;
            owner.schedule();
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(owner, "Native library model binding", failure);
        }
    }

    public static void hidden(Object fragment, boolean hidden) {
        Owner owner = owner(fragment);
        if (owner == null) return;
        owner.hidden = hidden;
        if (hidden) {
            owner.markDeparture(fragment);
            owner.removeHandle();
        }
        owner.schedule();
    }

    public static void detach(Object fragment) {
        if (!onMain()) return;
        Owner owner = OWNERS.remove(fragment);
        LibraryMediaOrigin origin = ORIGINS.get(fragment);
        if (owner != null) {
            owner.markDeparture(fragment);
        } else if (origin != null) {
            try {
                Object host = call(fragment, "getActivity");
                if (host instanceof Activity) origin.point.obscured(fragment, ((Activity) host).getWindow());
            }
            catch (ReflectiveOperationException failure) { Log.w(LOG, "Library view departure unavailable", failure); }
        }
        if (owner != null) owner.close();
    }

    public static Object category(Object modifier, Object action, Object composer) {
        if (!onMain() || api == null) return modifier;
        Owner owner = null;
        try {
            if (!named(action, STOCK + "J") || ((Integer) field(action, "a")) != 0) return modifier;
            Object nativeAction = field(action, "b");
            if (!named(nativeAction, "Pi.b") || ((Integer) field(nativeAction, "a")) != 1) return modifier;
            Object routeAction = field(nativeAction, "b");
            owner = owner(field(routeAction, "b"));
            return decorate(modifier, composer, owner, Section.CATEGORIES, field(action, "d"), action);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(owner, "Native library category binding", failure);
            return modifier;
        }
    }

    public static Object recent(Object modifier, Object action, Object composer) {
        if (!onMain() || api == null) return modifier;
        Owner owner = null;
        try {
            if (!named(action, STOCK + "H")) return modifier;
            owner = owner(field(field(action, "a"), "b"));
            // H identifies the origin but is the native long-click. Never publish it as a TV click.
            return decorate(modifier, composer, owner, Section.RECENT, field(action, "b"), null);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(owner, "Native library recent binding", failure);
            return modifier;
        }
    }

    /** Stock K.S.e has already built the exact native clickable from the empty modifier. */
    public static Object recentCard(Object stockClick, Object menuAction, Object primaryAction, Object composer) {
        if (!onMain() || api == null || !named(menuAction, STOCK + "H")) return stockClick;
        Owner owner = null;
        try {
            owner = owner(field(field(menuAction, "a"), "b"));
            if (owner == null) return stockClick;
            return decorate(api.empty, composer, owner, Section.RECENT, field(menuAction, "b"), menuAction,
                    stockClick, primaryAction);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(LOG, "Native recent card presentation unavailable", failure);
            return stockClick;
        }
    }

    /** The padded Dk.Z pin item is the direct grid child. The card itself is nested inside it. */
    public static Object pinStack(Object modifier, Object renderer, Object model) {
        if (!onMain() || mediaModifiers == null || !named(renderer, STOCK + "o")) return modifier;
        try {
            Owner owner = owner(field(renderer, "c"));
            Item item = owner == null ? null : owner.find(Section.PINS, model);
            if (item == null) return modifier;
            ArtworkDrawing drawing = owner.mediaDrawing(item.key);
            // The outer item can compose before its child. Reading the snapshot retains the
            // Boolean state, but does not keep its ArtworkDrawing alive between those calls.
            owner.pinLayers.put(item.key, drawing);
            return mediaModifiers.raise(modifier, drawing.raised, owner.model.dragKeys);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(LOG, "Native pinned item stacking unavailable", failure);
            return modifier;
        }
    }

    public static Object pin(Object modifier, Object action, Object composer) {
        if (!onMain() || api == null) return modifier;
        Owner owner = null;
        try {
            if (!named(action, STOCK + "p") || Boolean.TRUE.equals(field(action, "b"))) return modifier;
            owner = owner(field(action, "c"));
            Object decorated = decorate(modifier, composer, owner, Section.PINS, field(action, "a"), action);
            // The stock card handles pointer gestures directly. Add the platform's
            // native focusable node in the same slot without replacing its gestures.
            return decorated == modifier ? modifier : api.focusable.invoke(null, decorated, true, null);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(owner, "Native library pinned card binding", failure);
            return modifier;
        }
    }

    public static Object recentArtwork(Object modifier, Object model, Object clickRoute) {
        if (!onMain() || api == null) return modifier;
        Owner owner = null;
        try {
            owner = owner(field(clickRoute, "b"));
            return artwork(modifier, owner, Section.RECENT, model);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(owner, "Native recent artwork bounds", failure);
            return modifier;
        }
    }

    public static Object pinArtwork(Object modifier, Object model) {
        if (!onMain() || api == null) return modifier;
        Owner match = null;
        for (Owner owner : OWNERS.values()) {
            if (owner.find(Section.PINS, model) == null) continue;
            if (match != null) return modifier;
            match = owner;
        }
        try {
            return artwork(modifier, match, Section.PINS, model);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(match, "Native pinned artwork bounds", failure);
            return modifier;
        }
    }

    private static Object artwork(Object modifier, Owner owner, Section section, Object model)
            throws ReflectiveOperationException {
        Item item = owner == null ? null : owner.find(section, model);
        if (item == null) return modifier;
        Object positioned = api.position(modifier, (proxy, method, args) -> {
            owner.artwork.put(item.key, args[0]);
            return api.unit;
        });
        return artworkDrawApi == null ? positioned : owner.mediaDrawing(item.key).modifier(positioned);
    }

    private static Object decorate(Object modifier, Object composer, Owner owner, Section section,
            Object nativeModel, Object action) throws ReflectiveOperationException {
        return decorate(modifier, composer, owner, section, nativeModel, action, null, null);
    }

    private static Object decorate(Object modifier, Object composer, Owner owner, Section section,
            Object nativeModel, Object action, Object stockClick, Object primaryAction) throws ReflectiveOperationException {
        Item item = owner == null ? null : owner.find(section, nativeModel);
        if (item == null) return stockClick == null ? modifier : stockClick;
        Entry entry = remember(composer, ITEM_GROUP, Entry.class, current -> {
            if (current == null || current.owner != owner || !current.key.equals(item.key)) {
                Entry created = new Entry(owner, item.key, section);
                api.remember.invoke(composer, created.observer);
                return created;
            }
            return current;
        });
        entry.item = item;
        entry.model = nativeModel;
        entry.action = section == Section.RECENT ? null : action;
        if (entry.attached && owner.live.get(entry.key) != entry) owner.add(entry);
        Object outer = stockClick != null && mediaModifiers != null
                ? mediaModifiers.raise(modifier, entry.artworkDrawing.raised, owner.model.dragKeys) : modifier;
        Object result = api.position(outer, entry.onPosition);
        if (section == Section.CATEGORIES) {
            Appearance style = (Appearance) api.value.invoke(entry.presentation);
            if (style.fill > 0) {
                long gray = GRAY_RGB | ((long) Math.round(255 * style.fill) << 56);
                result = api.colorBackground.invoke(null, result, gray, api.categoryShape);
            }
        } else {
            result = api.graphics.invoke(null, result, entry.layer);
        }
        result = api.requesterHook.invoke(null, result, entry.requester);
        result = api.focusEvent.invoke(null, result, entry.onFocus);
        if (stockClick == null) return result;
        Object click = mediaModifiers == null || entry.interactions == null ? stockClick
                : mediaModifiers.click(stockClick, entry.interactions, primaryAction, action);
        return api.then.invoke(result, click);
    }

    private interface Remembered<T> {
        T apply(T current) throws ReflectiveOperationException;
    }

    private static <T extends InvocationHandler> T remember(Object composer, int group, Class<T> type,
            Remembered<T> binding) throws ReflectiveOperationException {
        api.start.invoke(composer, group);
        try {
            Object remembered = api.remembered.invoke(composer);
            InvocationHandler current = api.observer.isInstance(remembered)
                    && java.lang.reflect.Proxy.isProxyClass(remembered.getClass())
                    ? java.lang.reflect.Proxy.getInvocationHandler(remembered) : null;
            // Our native Proxy accepts the handler via an inert tag accessor below.
            if (current instanceof ObserverProxy) current = ((ObserverProxy) current).delegate;
            return binding.apply(type.isInstance(current) ? type.cast(current) : null);
        } finally {
            try { api.end.invoke(composer); }
            catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Unclosed library Compose group", error);
            }
        }
    }

    private static Object observer(InvocationHandler callbacks) {
        ClassLoader loader = api.observer.getClassLoader();
        return java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[]{api.observer},
                new ObserverProxy(callbacks));
    }

    private static final class ObserverProxy implements InvocationHandler {
        final InvocationHandler delegate;

        ObserverProxy(InvocationHandler delegate) { this.delegate = delegate; }

        @Override public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) throws Throwable {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "Library Compose lifecycle";
                default: return delegate.invoke(proxy, method, args);
            }
        }
    }

    private static final class Snapshot {
        final List<Object> dragKeys = new ArrayList<>();
        final Map<Section, Map<Object, Item>> byItem = new EnumMap<>(Section.class);
        final LibraryLayout layout;
        final int pins, recent;
        final boolean rtl, recentPublished;

        Snapshot(Object builder, Object scope, boolean rtl) throws ReflectiveOperationException {
            this.rtl = rtl;
            // The stock builder substitutes an empty interval while its Recent list is null.
            recentPublished = api.value.invoke(field(builder, "U")) instanceof List<?>;
            Object intervals = field(scope, "b");
            Object vector = field(intervals, "a");
            Object[] data = (Object[]) field(vector, "a");
            int count = (Integer) field(vector, "c");
            Map<Section, List<Item>> groups = new EnumMap<>(Section.class);
            for (Section section : Section.values()) groups.put(section, new ArrayList<>());
            for (int index = 0; index < count; index++) {
                Object interval = data[index];
                Object methods = field(interval, "c");
                Object renderer = field(field(methods, "d"), "c");
                Section section = section(renderer);
                if (section == null) continue;
                if (section == Section.PINS || section == Section.CATEGORIES) {
                    // Both native reorderable intervals expose the Section's Dk.d0 through renderer.b.
                    try {
                        Object drag = field(renderer, "b");
                        dragKeys.add(named(drag, "Dk.d0") ? field(drag, "k") : null);
                    } catch (ReflectiveOperationException stale) {
                        dragKeys.add(null); // Navigation remains available; native stacking owns this interval.
                    }
                }
                if (byItem.containsKey(section)) throw new IllegalStateException("Repeated native Library interval");
                Map<Object, Item> identity = new IdentityHashMap<>();
                byItem.put(section, identity);
                List<?> models = (List<?>) field(renderer, "a");
                int start = (Integer) field(interval, "a");
                int itemCount = (Integer) field(interval, "b");
                if (itemCount != models.size()) throw new IllegalStateException("Native Library item count changed");
                Object keyFactory = field(methods, "a");
                for (int item = 0; item < itemCount; item++) {
                    Object key = api.keyAction.invoke(keyFactory, item);
                    if (!(key instanceof String)) throw new IllegalStateException("Native Library item key changed");
                    Item node = new Item(section, (String) key, start + item);
                    if (identity.put(models.get(item), node) != null) {
                        throw new IllegalStateException("Repeated native Library item instance");
                    }
                    groups.get(section).add(node);
                }
            }
            pins = (Integer) field(builder, "d");
            recent = (Integer) field(builder, "h");
            layout = new LibraryLayout(groups.get(Section.PINS), pins, groups.get(Section.CATEGORIES),
                    groups.get(Section.RECENT), recent, rtl);
        }

        Item find(Section section, Object item) {
            Map<Object, Item> group = byItem.get(section);
            return group == null ? null : group.get(item);
        }

        private static Section section(Object renderer) {
            if (named(renderer, STOCK + "o")) return Section.PINS;
            if (named(renderer, STOCK + "N0")) return Section.CATEGORIES;
            if (named(renderer, STOCK + "S0")) return Section.RECENT;
            return null;
        }
    }

    private static final class Owner implements InvocationHandler, IndexedContainer.NativeLayout, LibraryGridPosition.Grid {
        final Activity activity;
        final WeakReference<Object> fragment;
        final LibraryMediaOrigin origin;
        Frame requestedReturn, restoredViewport;
        Entry requestedMount;
        final View decor;
        final Object grid, observer;
        final WindowRouteCoordinator regions;
        final RegisteredComponentAdapter adapter;
        final IndexedContainer container;
        final Map<Key, Entry> live = new HashMap<>();
        final Map<Key, Object> artwork = new HashMap<>();
        final Map<Key, WeakReference<ArtworkDrawing>> mediaDrawing = new HashMap<>();
        final Map<Key, ArtworkDrawing> pinLayers = new HashMap<>();
        final Map<Section, FocusPresentationGroup> presentation = new EnumMap<>(Section.class);
        final Axis axis = new Axis(this);
        final LibraryGridPosition gridPosition = new LibraryGridPosition();
        final Runnable visualRefresh = this::refreshPresentation;
        final ViewTreeObserver.OnWindowFocusChangeListener windowFocus = focused -> {
            scheduleVisualRefresh();
            if (focused) schedule();
        };
        final ViewTreeObserver.OnTouchModeChangeListener touchMode = touch -> scheduleVisualRefresh();
        ViewTreeObserver visualObserver;
        Object coordinates;
        Snapshot model, installed;
        WindowRouteCoordinator.Handle handle;
        Entry presented;
        boolean remembered, hidden, scheduled, disposed;

        Owner(Object fragment, Activity activity, Object grid) {
            this.activity = activity;
            this.fragment = new WeakReference<>(fragment);
            LibraryMediaOrigin previous = ORIGINS.get(fragment);
            origin = previous != null && previous.point.owns(fragment, activity.getWindow())
                    ? previous : new LibraryMediaOrigin(fragment, activity.getWindow());
            ORIGINS.put(fragment, origin);
            decor = activity.getWindow().getDecorView();
            this.grid = grid;
            observer = observer(this);
            AndroidWindowNavigation window = AndroidWindowNavigation.forActivity(activity);
            if (window == null || !named(fragment, FRAGMENT)) {
                throw new IllegalStateException("Library owner outside the native player window");
            }
            regions = window.session().regions();
            adapter = new RegisteredComponentAdapter(window.session().focus(), new PositionController());
            container = new IndexedContainer(this);
            adapter.registerContainer(GRID, container);
            for (Section section : Section.values()) {
                presentation.put(section, new FocusPresentationGroup());
            }
        }

        @Override public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
            if (REMEMBERED.equals(method.getName())) {
                remembered = true;
                schedule();
            } else if (FORGOTTEN.equals(method.getName()) || ABANDONED.equals(method.getName())) {
                close();
            }
            return null;
        }

        void schedule() {
            if (disposed || scheduled) return;
            scheduled = true;
            MAIN.post(() -> {
                scheduled = false;
                try { install(); }
                catch (RuntimeException failure) { fail(this, "Library coordinator binding", failure); }
            });
        }

        void install() {
            if (disposed || !remembered || hidden || model == null || model.layout.entry == null) {
                removeHandle();
                return;
            }
            observePresentation();
            Snapshot next = model;
            boolean changed = !sameLayout(installed, next);
            if (changed) gridPosition.discard();
            adapter.setModel(next.layout.slots);
            installed = next;
            for (Iterator<Entry> iterator = live.values().iterator(); iterator.hasNext();) {
                Entry entry = iterator.next();
                Item item = find(entry.section, entry.model);
                if (item == null || !item.key.equals(entry.key)) {
                    iterator.remove();
                    entry.closeControl();
                } else {
                    entry.item = item;
                    entry.bind();
                }
            }
            artwork.keySet().retainAll(next.layout.slots.keySet());
            pinLayers.keySet().retainAll(next.layout.slots.keySet());
            // A keyed Compose node may survive a temporarily absent model. Keep its shared
            // draw state until both the modifier and the corresponding remembered entry let go.
            mediaDrawing.values().removeIf(reference -> reference.get() == null);
            if (!regions.isRegistered(handle)) handle = null;
            if (handle == null) {
                handle = regions.registerContent(next.layout.graph, adapter, next.layout.entry,
                        next.layout.exits(this::beforeNativeOk));
            } else if (changed) {
                regions.updateContent(handle, next.layout.graph, next.layout.entry, next.layout.exits(this::beforeNativeOk));
            }
            regions.reconcile();
            restoreOpener(next);
            refreshPresentation();
        }

        boolean beforeNativeOk(Key key) {
            Entry entry = live.get(key);
            if (entry == null || !entry.focused || !entry.usable() || entry.control == null
                    || installed != model || !key.equals(find(entry.section, entry.model).key)
                    || !entry.positioned() || !regions.ownsInput(handle)) return false;
            Frame frame = regions.captureFocusedOrigin();
            if (frame == null || frame.focus == null || !key.equals(frame.focus.key)) return false;
            try {
                if (entry.section == Section.RECENT && call(entry.model, "getPersistentId") == null) return true;
                int index = (Integer) api.firstIndex.invoke(grid);
                int offset = (Integer) api.firstOffset.invoke(grid);
                origin.capture(fragment.get(), activity.getWindow(), key, frame, installed.layout, index, offset,
                        columns(entry.section), decor.getWidth(), decor.getHeight());
            } catch (ReflectiveOperationException failure) {
                Log.w(LOG, "Library opener snapshot unavailable", failure);
            }
            return true;
        }

        private int columns(Section section) {
            if (section == Section.PINS) return installed.pins;
            return section == Section.RECENT ? installed.recent : 1;
        }

        private void markDeparture(Object source) {
            Frame current = regions.captureFocusedOrigin();
            if (current != null && ROUTE.equals(current.route) && current.focus != null) {
                origin.point.focusedWithinOrigin(current.focus.key);
            }
            origin.point.obscured(source, activity.getWindow());
        }

        private void restoreOpener(Snapshot next) {
            if (!decor.hasWindowFocus() || decor.isInTouchMode() || !decor.isAttachedToWindow()) return;
            Frame frame = origin.point.ready(fragment.get(), activity.getWindow(), key ->
                    next.layout.graph.available(key) != null || next.layout.groups.contains(key.group)
                            || Section.RECENT.group.equals(key.group) && next.recentPublished);
            if (frame == null) return;
            try {
                Object source = fragment.get();
                if (source == null || call(source, "getActivity") != activity) return;
                View root = (View) call(source, "getView");
                if (root == null || !root.isAttachedToWindow() || !root.isShown()) return;
            } catch (ReflectiveOperationException unavailable) { return; }
            Key expected = next.layout.graph.restore(frame.focus, group -> null).key;
            Entry mounted = live.get(expected);
            if (requestedReturn != frame || requestedMount != mounted) {
                // A late first mount is also a retry after a prior materialization timed out.
                requestedMount = mounted;
                if (regions.requestEntry(handle, frame)) {
                    requestedReturn = frame;
                    requestedMount = live.get(expected);
                }
            }
            Frame confirmed = regions.captureFocusedOrigin();
            if (requestedReturn == frame && confirmed != null && confirmed.focus != null
                    && expected.equals(confirmed.focus.key)) origin.point.restored(frame);
        }

        private boolean restoreViewport(FocusController.Request request) throws ReflectiveOperationException {
            Frame frame = request.restoreFrame;
            if (frame == null || installed == null) return false;
            Key target = request.target.key;
            Section section = Section.RECENT.group.equals(target.group) ? Section.RECENT
                    : Section.PINS.group.equals(target.group) ? Section.PINS : Section.CATEGORIES;
            int index = origin.viewportIndex(frame, target, installed.layout, columns(section),
                    decor.getWidth(), decor.getHeight());
            if (index < 0) return false;
            if (restoredViewport != frame) {
                int offset = origin.viewportOffset();
                if ((Integer) api.firstIndex.invoke(grid) != index || (Integer) api.firstOffset.invoke(grid) != offset)
                    api.directIndex.invoke(grid, index, offset, true);
                restoredViewport = frame;
            }
            return true;
        }

        ArtworkDrawing mediaDrawing(Key key) throws ReflectiveOperationException {
            WeakReference<ArtworkDrawing> reference = mediaDrawing.get(key);
            ArtworkDrawing drawing = reference == null ? null : reference.get();
            if (drawing == null) {
                drawing = new ArtworkDrawing();
                mediaDrawing.put(key, new WeakReference<>(drawing));
            }
            return drawing;
        }

        private void observePresentation() {
            ViewTreeObserver next = decor.getViewTreeObserver();
            if (visualObserver == next || !next.isAlive()) return;
            stopObservingPresentation();
            visualObserver = next;
            next.addOnWindowFocusChangeListener(windowFocus);
            next.addOnTouchModeChangeListener(touchMode);
        }

        private void stopObservingPresentation() {
            if (visualObserver != null && visualObserver.isAlive()) {
                visualObserver.removeOnWindowFocusChangeListener(windowFocus);
                visualObserver.removeOnTouchModeChangeListener(touchMode);
            }
            visualObserver = null;
            MAIN.removeCallbacks(visualRefresh);
        }

        private void scheduleVisualRefresh() {
            MAIN.removeCallbacks(visualRefresh);
            MAIN.post(visualRefresh);
        }

        void refreshPresentation() {
            boolean usable = !disposed && remembered && !hidden && decor.isAttachedToWindow()
                    && decor.hasWindowFocus() && !decor.isInTouchMode() && regions.ownsInput(handle);
            Entry focused = usable ? live.get(adapter.nativeFocusedKey()) : null;
            presented = focused != null && focused.visualItem != null && focused.positioned() ? focused : null;
            boolean active = presented != null;
            boolean reduced = !active || !ValueAnimator.areAnimatorsEnabled();
            for (Map.Entry<Section, FocusPresentationGroup> group : presentation.entrySet()) {
                NativeFocusBinding.Item peer = active && presented.section == group.getKey() ? presented.visualItem : null;
                group.getValue().context(peer, active, true, reduced);
            }
        }

        private boolean sameLayout(Snapshot previous, Snapshot next) {
            if (previous == null || previous.pins != next.pins || previous.recent != next.recent
                    || previous.rtl != next.rtl
                    || !previous.layout.slots.keySet().equals(next.layout.slots.keySet())) return false;
            for (Map.Entry<Key, Slot> item : previous.layout.slots.entrySet()) {
                if (item.getValue().index != next.layout.slots.get(item.getKey()).index) return false;
            }
            return true;
        }

        Item find(Section section, Object item) {
            return disposed || model == null ? null : model.find(section, item);
        }

        boolean rtl() {
            return activity.getWindow().getDecorView().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        }

        void add(Entry entry) {
            if (disposed) return;
            Entry previous = live.put(entry.key, entry);
            if (previous != null && previous != entry) previous.closeControl();
            schedule();
        }

        void remove(Entry entry) {
            if (live.remove(entry.key, entry)) artwork.remove(entry.key);
            entry.closeControl();
            schedule();
        }

        void removeHandle() {
            WindowRouteCoordinator.Handle old = handle;
            handle = null;
            requestedReturn = null;
            requestedMount = null;
            refreshPresentation();
            if (old != null) regions.remove(old);
        }

        void close() {
            if (disposed) return;
            disposed = true;
            stopObservingPresentation();
            removeHandle();
            live.values().forEach(Entry::closeControl);
            live.clear();
            artwork.clear();
            mediaDrawing.clear();
            pinLayers.clear();
            model = installed = null;
        }

        @Override public void realizeIndex(int index, FocusController.Request request) {
            Entry entry = live.get(request.target.key);
            if (entry != null && entry.control != null && entry.item.index == index) {
                container.onItemBound(entry.key, index);
                return;
            }
            try {
                if (!restoreViewport(request)) gridPosition.materialize(request, this, index, decor.getWidth(), decor.getHeight());
            }
            catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w(LOG, "Native Library index unavailable", failure);
                throw new IndexedContainer.NativeUnavailable();
            }
        }

        @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
            MAIN.postDelayed(timeout, 1000L);
            return () -> MAIN.removeCallbacks(timeout);
        }

        @Override public void plan(Control control, FocusController.Request request, Consumer<Plan> ready) {
            // Layout coordinates are available after attachment and layout, never used to choose a target.
            activity.getWindow().getDecorView().postOnAnimation(() -> {
                Entry entry = live.get(request.target.key);
                if (disposed || hidden || request.isCancelled() || entry == null
                        || entry.control != control || !control.focused()) return;
                try { ready.accept(restoreViewport(request) ? null : placement(entry, request)); }
                catch (ReflectiveOperationException | RuntimeException failure) {
                    Log.w(LOG, "Native Library position unavailable", failure);
                }
            });
        }

        private Plan placement(Entry entry, FocusController.Request request) throws ReflectiveOperationException {
            boolean reduced = !ValueAnimator.areAnimatorsEnabled();
            gridPosition.capture(request, this, decor.getWidth(), decor.getHeight());
            if (gridPosition.restore(request, this, decor.getWidth(), decor.getHeight())) return null;
            if (request.alignToStart && request.source != null && entry.section == Section.CATEGORIES
                    && Section.RECENT.group.equals(request.source.group)) {
                if (!Boolean.TRUE.equals(api.canBack.invoke(grid))) return null;
                if ((Integer) api.firstIndex.invoke(grid) == 0) {
                    return new Plan(null, new PositionController.Placement(axis, axis.currentOffset() - offset()), reduced);
                }
                // Lazy state holds an index and intrarow offset. A distant absolute start
                // has no measured pixel distance and uses the original indexed position.
                api.directIndex.invoke(grid, 0, 0, true);
                return null;
            }
            RectF viewportBounds = api.bounds(coordinates);
            RectF focused = api.bounds(entry.coordinates);
            if (viewportBounds == null || focused == null) return null;
            Object layout = api.gridState.invoke(grid);
            float top = viewportBounds.top - (Integer) api.beforePadding.invoke(layout);
            float bottom = viewportBounds.bottom - (Integer) api.afterPadding.invoke(layout);
            if (bottom <= top) return null;
            Span viewport = new Span(top, bottom);
            Span target = new Span(focused.top, focused.bottom);
            double current = axis.currentOffset();
            double range = viewport.length() + target.length();
            double minimum = (Integer) api.firstIndex.invoke(grid) == 0 ? current - offset() : current - range;
            AxisSnapshot metrics = new AxisSnapshot(viewport, minimum, current + range, current);
            if (request.restoreFrame != null && focused.top >= top && focused.bottom <= bottom) {
                return null;
            }
            RectF image = entry.section == Section.CATEGORIES ? null : api.bounds(artwork.get(entry.key));
            Span artworkBounds = image == null ? null : new Span(image.top, image.bottom);
            double offset = LibraryGridPosition.placement(request, entry.section, metrics, target, artworkBounds,
                    FocusStyle.FOCUSED_SCALE);
            return offset == current ? null : new Plan(null, new PositionController.Placement(axis, offset), reduced);
        }

        @Override public void cancel(FocusController.Request request) {
            // V.Y.j is synchronous. Any post-layout plan also checks this request's cancellation.
        }

        @Override public int first() throws ReflectiveOperationException { return (Integer) api.firstIndex.invoke(grid); }
        @Override public int firstOffset() throws ReflectiveOperationException {
            return (Integer) api.firstOffset.invoke(grid);
        }
        @Override public void jump(int index, int offset) throws ReflectiveOperationException {
            api.directIndex.invoke(grid, index, offset, true);
        }
        @Override public boolean displays(int index, String key) throws ReflectiveOperationException {
            Object info = api.gridState.invoke(grid);
            for (Object item : (List<?>) api.visibleItems.invoke(info)) {
                if ((Integer) api.itemIndex.invoke(item) == index && key.equals(api.itemKey.invoke(item))) return true;
            }
            return false;
        }

        @Override public int offset() {
            try { return (Integer) api.firstOffset.invoke(grid); }
            catch (ReflectiveOperationException error) { return 0; }
        }
    }

    private static final class Axis implements PositionController.ScrollAxis {
        private final Owner owner;
        private double traversed;

        Axis(Owner owner) { this.owner = owner; }
        @Override public double currentOffset() { return traversed; }

        @Override public void moveTo(double offset) {
            if (owner.disposed || owner.hidden) return;
            try {
                float request = (float) (offset - traversed);
                if (request == 0f || !Boolean.TRUE.equals(
                        (request < 0 ? api.canBack : api.canForward).invoke(owner.grid))) return;
                traversed += (Float) api.rawDelta.invoke(owner.grid, request);
            } catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w(LOG, "Native Library scroll unavailable", failure);
            }
        }

        @Override public PositionController.Motion animateTo(double offset, int durationMs, Runnable completed) {
            ValueAnimator motion = ValueAnimator.ofFloat((float) traversed, (float) offset);
            motion.setDuration(durationMs);
            motion.addUpdateListener(value -> moveTo((Float) value.getAnimatedValue()));
            motion.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) { completed.run(); }
            });
            motion.start();
            return motion::cancel;
        }
    }

    private static final class Appearance {
        static final Appearance DEFAULT = new Appearance(1, 1, 0);
        final float scale, brightness, fill;

        Appearance(float scale, float brightness, float fill) {
            this.scale = scale;
            this.brightness = brightness;
            this.fill = fill;
        }

        boolean same(Appearance other) {
            return scale == other.scale && brightness == other.brightness && fill == other.fill;
        }

        Appearance interpolate(Appearance other, float fraction) {
            return new Appearance(scale + (other.scale - scale) * fraction,
                    brightness + (other.brightness - brightness) * fraction,
                    fill + (other.fill - fill) * fraction);
        }
    }

    /** Same Compose state drives full-card scale and the isolated native artwork draw. */
    private static final class ArtworkDrawing {
        final Object presentation, raised;
        private final Object drawing;
        private Paint paint;
        private float filteredBrightness = 1;
        private boolean unavailable;

        ArtworkDrawing() throws ReflectiveOperationException {
            presentation = api.makeState.invoke(null, Appearance.DEFAULT);
            raised = api.makeState.invoke(null, false);
            drawing = api.proxy(api.function, (proxy, method, args) -> {
                artworkDrawApi.draw(this, args[0]);
                return api.unit;
            });
        }

        Object modifier(Object modifier) {
            try {
                return artworkDrawApi.drawWithContent.invoke(null, modifier, drawing);
            } catch (ReflectiveOperationException | RuntimeException failure) {
                unavailable(failure);
                return modifier;
            }
        }

        Paint filter(float brightness) {
            if (paint == null) paint = new Paint();
            if (filteredBrightness != brightness) {
                ColorMatrix color = new ColorMatrix();
                color.setScale(brightness, brightness, brightness, 1f);
                paint.setColorFilter(new ColorMatrixColorFilter(color));
                filteredBrightness = brightness;
            }
            return paint;
        }

        void unavailable(Exception failure) {
            if (!unavailable) Log.w(LOG, "Native Library artwork focus drawing unavailable", failure);
            unavailable = true;
        }
    }

    private static final class ArtworkDrawApi {
        final Method drawWithContent, drawContent, drawContext, drawCanvas, androidCanvas, drawSize;

        static ArtworkDrawApi optional() {
            try {
                return new ArtworkDrawApi();
            } catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w(LOG, "Pinned Library artwork drawing unavailable", failure);
                return null;
            }
        }

        private ArtworkDrawApi() throws ReflectiveOperationException {
            Class<?> scope = api.type("X0.e");
            drawWithContent = api.type("S0.l").getMethod("c", api.type("O0.i"), api.function);
            drawContent = api.type("X0.c").getMethod("Z1");
            drawContext = scope.getMethod("G1");
            drawCanvas = api.type("X0.a$b").getMethod("a");
            androidCanvas = api.type("V0.c").getMethod("b", api.type("V0.x"));
            drawSize = scope.getMethod("c");
        }

        void draw(ArtworkDrawing artwork, Object scope) throws ReflectiveOperationException {
            Canvas canvas = null;
            int layer = -1;
            if (!artwork.unavailable) {
                try {
                    Appearance frame = (Appearance) api.value.invoke(artwork.presentation);
                    if (frame.brightness < 1) {
                        long size = (Long) drawSize.invoke(scope);
                        float width = Float.intBitsToFloat((int) (size >>> 32));
                        float height = Float.intBitsToFloat((int) size);
                        if (Float.isFinite(width) && Float.isFinite(height) && width > 0 && height > 0) {
                            Object context = drawContext.invoke(scope);
                            canvas = (Canvas) androidCanvas.invoke(null, drawCanvas.invoke(context));
                            layer = canvas.saveLayer(0, 0, width, height, artwork.filter(frame.brightness));
                        }
                    }
                } catch (ReflectiveOperationException | RuntimeException failure) {
                    artwork.unavailable(failure);
                }
            }
            try {
                drawContent.invoke(scope);
            } catch (InvocationTargetException failure) {
                // Preserve the native renderer's exception and never draw its content twice.
                Throwable cause = failure.getCause();
                if (cause instanceof RuntimeException) throw (RuntimeException) cause;
                if (cause instanceof Error) throw (Error) cause;
                throw failure;
            } finally {
                if (layer >= 0) canvas.restoreToCount(layer);
            }
        }
    }

    private static final class Entry implements InvocationHandler, NativeFocusBinding.Component, NativeComposeControl.Requester {
        final Owner owner;
        final Key key;
        final Section section;
        final Object observer, requester, onFocus, layer, presentation;
        final ArtworkDrawing artworkDrawing;
        final Object interactions;
        final PinnedComposeRequester focusTransfer;
        final NativeFocusBinding visual = new NativeFocusBinding(this);
        final InvocationHandler onPosition;
        Object action, model, coordinates;
        Item item;
        boolean attached, focused;
        NativeComposeControl control;
        NativeFocusBinding.Item visualItem;
        Appearance appearance = Appearance.DEFAULT;
        Appearance target = Appearance.DEFAULT;
        ValueAnimator drawMotion;

        Entry(Owner owner, Key key, Section section) throws ReflectiveOperationException {
            this.owner = owner;
            this.key = key;
            this.section = section;
            observer = observer(this);
            requester = api.requester.getConstructor().newInstance();
            focusTransfer = new PinnedComposeRequester(requester);
            interactions = section == Section.RECENT && mediaModifiers != null ? mediaModifiers.source(api) : null;
            artworkDrawing = section == Section.CATEGORIES ? null : owner.mediaDrawing(key);
            presentation = artworkDrawing == null ? api.makeState.invoke(null, appearance) : artworkDrawing.presentation;
            onFocus = api.proxy(api.function, (proxy, method, args) -> {
                focused = args[0] == api.active || args[0] == api.captured;
                if (control != null) control.onFocusChanged(focused);
                if (focused) {
                    owner.origin.point.focusedWithinOrigin(key);
                    owner.regions.focused(owner.handle, key);
                }
                owner.schedule();
                return api.unit;
            });
            onPosition = (proxy, method, args) -> {
                coordinates = args[0];
                if (control == null) owner.schedule();
                else if (focused && owner.presented != this) owner.scheduleVisualRefresh();
                return api.unit;
            };
            layer = api.proxy(api.function, (proxy, method, args) -> {
                Appearance frame = (Appearance) api.value.invoke(presentation);
                api.scaleX.invoke(args[0], frame.scale);
                api.scaleY.invoke(args[0], frame.scale);
                return api.unit;
            });
        }

        @Override public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
            if (REMEMBERED.equals(method.getName())) {
                attached = true;
                owner.add(this);
            } else if (FORGOTTEN.equals(method.getName()) || ABANDONED.equals(method.getName())) {
                attached = false;
                owner.remove(this);
            }
            return null;
        }

        void bind() {
            if (control == null && attached && positioned()) {
                FocusStyle.Role role = section == Section.CATEGORIES ? FocusStyle.Role.ACTION : FocusStyle.Role.MEDIA;
                control = new NativeComposeControl(owner.adapter, key, ROUTE, SCOPE, this::usable,
                        this::activate, this);
                NativeFocusBinding.Item bound = visual.bind(ROUTE, SCOPE, key.group, key.item, role);
                visualItem = bound;
                owner.presentation.get(section).bind(bound, (peer, active, tv, reduced) ->
                        visual.present(bound, peer, active, tv, reduced));
                if (focused) control.onFocusChanged(true);
                owner.container.onItemBound(key, item.index);
            }
        }

        @Override public void request(FocusController.Request request, Consumer<Boolean> result) {
            try { owner.gridPosition.capture(request, owner, owner.decor.getWidth(), owner.decor.getHeight()); }
            catch (ReflectiveOperationException failure) { owner.gridPosition.discard(); }
            LibraryFocusScroll.requesting(node -> ownsGain(request, node), () -> focusTransfer.request(request, result));
        }

        private boolean ownsGain(FocusController.Request request, Object node) {
            Item current = owner.find(section, model);
            if (libraryFocusNode == null || request.isCancelled() || !request.target.key.equals(key)
                    || current == null || !key.equals(current.key) || item.index != current.index
                    || owner.live.get(key) != this || !attached || owner.hidden || !owner.remembered
                    || !owner.decor.isAttachedToWindow() || !owner.decor.hasWindowFocus()
                    || owner.decor.isInTouchMode() || !owner.regions.ownsFocusRequest(owner.handle, request)) return false;
            try { return libraryFocusNode.matches(requester, node); }
            catch (ReflectiveOperationException | RuntimeException failure) { return false; }
        }

        @Override public void nativeFocusChanged(boolean hasFocus) { focusTransfer.nativeFocusChanged(hasFocus); }
        @Override public void cancel(FocusController.Request request) { focusTransfer.cancel(request); }

        boolean positioned() {
            if (coordinates == null) return false;
            try { return Boolean.TRUE.equals(api.attached.invoke(coordinates)); }
            catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Native library coordinates detached", failure);
            }
        }

        void closeControl() {
            NativeComposeControl old = control;
            control = null;
            if (old != null) old.close();
            if (visualItem != null) {
                owner.presentation.get(section).unbind(visualItem);
                visual.detach(visualItem);
                visualItem = null;
            }
        }

        boolean usable() {
            return attached && !owner.disposed && !owner.hidden && owner.find(section, model) != null;
        }

        boolean activate() {
            // Recently Added has a native combined clickable. The captured H is its long-click.
            if (section == Section.RECENT || !usable() || !focused) return false;
            owner.beforeNativeOk(key);
            try {
                api.action.invoke(action);
                return true;
            } catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w(LOG, "Native Library action failed", failure);
                return false;
            }
        }

        @Override public FocusStyle.State readNativeState(NativeFocusBinding.Item ignored) {
            // The existing clickable/scroll modifiers continue to own native interaction states.
            boolean present = usable() && positioned();
            return new FocusStyle.State(present, present, present, focused && owner.presented == this,
                    false, false, false, false, false);
        }

        @Override public void present(FocusStyle.Presentation style) {
            setRaised(style.visualScale > 1);
            float brightness = artworkDrawing != null && style.contentBrightness < 1
                    ? PEER_ARTWORK_BRIGHTNESS : (float) style.contentBrightness;
            Appearance next = new Appearance((float) style.visualScale, brightness,
                    style.highlight == FocusStyle.Highlight.NATIVE_GRAY_FILL ? 1f : 0f);
            int duration = section == Section.CATEGORIES ? style.fillDurationMs : style.scaleDurationMs;
            if (target.same(next) && (duration > 0 || appearance.same(next))) return;
            cancelDrawMotion();
            target = next;
            if (!attached || duration == 0 || appearance.same(next)) {
                draw(next);
                return;
            }
            Appearance start = appearance;
            drawMotion = ValueAnimator.ofFloat(0, 1);
            drawMotion.setDuration(duration);
            drawMotion.addUpdateListener(animation -> draw(start.interpolate(next, (Float) animation.getAnimatedValue())));
            drawMotion.start();
        }

        private void setRaised(boolean raised) {
            if (artworkDrawing == null) return;
            try { api.setValue.invoke(artworkDrawing.raised, raised); }
            catch (ReflectiveOperationException failure) { Log.w(LOG, "Library card drawing order", failure); }
        }

        @Override public void clearPresentation() {
            setRaised(false);
            cancelDrawMotion();
            target = Appearance.DEFAULT;
            draw(target);
        }

        private void cancelDrawMotion() {
            if (drawMotion != null) {
                drawMotion.cancel();
                drawMotion = null;
            }
        }

        private void draw(Appearance frame) {
            appearance = frame;
            try { api.setValue.invoke(presentation, frame); }
            catch (ReflectiveOperationException failure) { Log.w(LOG, "Library focus draw state", failure); }
        }
    }

    private static Owner owner(Object fragment) {
        return onMain() && named(fragment, FRAGMENT) ? OWNERS.get(fragment) : null;
    }

    private static boolean named(Object value, String className) {
        return value != null && className.equals(value.getClass().getName());
    }

    private static boolean onMain() { return Looper.myLooper() == Looper.getMainLooper(); }

    private static boolean isTv(Activity activity) {
        return (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    private static void fail(Owner owner, String hook, Exception failure) {
        if (owner != null) {
            owner.model = null;
            owner.schedule();
        }
        Log.w(LOG, hook, failure);
    }
}
