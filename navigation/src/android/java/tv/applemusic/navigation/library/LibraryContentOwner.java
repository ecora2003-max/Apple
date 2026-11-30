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
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.lang.reflect.InvocationHandler;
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
import tv.applemusic.navigation.position.PositionPlanner;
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
    private static PinnedLibraryApi api;

    private LibraryContentOwner() {}

    /** Compose hook immediately before the native grid render. */
    public static Object grid(Object modifier, Object grid, Object builder, Object composer) {
        if (!onMain()) return modifier;
        Owner owner = null;
        try {
            Object fragment = field(builder, "c");
            Object activity = call(fragment, "getActivity");
            if (!(activity instanceof Activity) || !isTv((Activity) activity)) return modifier;
            if (api == null) api = new PinnedLibraryApi(composer.getClass().getClassLoader());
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
        if (hidden) owner.removeHandle();
        owner.schedule();
    }

    public static void detach(Object fragment) {
        if (!onMain()) return;
        Owner owner = OWNERS.remove(fragment);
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
            return decorate(modifier, composer, owner, Section.RECENT, field(action, "b"), action);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            fail(owner, "Native library recent binding", failure);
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
        return api.position(modifier, (proxy, method, args) -> {
            owner.artwork.put(item.key, args[0]);
            return api.unit;
        });
    }

    private static Object decorate(Object modifier, Object composer, Owner owner, Section section,
            Object nativeModel, Object action) throws ReflectiveOperationException {
        Item item = owner == null ? null : owner.find(section, nativeModel);
        if (item == null) return modifier;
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
        entry.action = action;
        if (entry.attached && owner.live.get(entry.key) != entry) owner.add(entry);
        Object result = api.position(modifier, entry.onPosition);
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
        return api.focusEvent.invoke(null, result, entry.onFocus);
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
        final Map<Section, Map<Object, Item>> byItem = new EnumMap<>(Section.class);
        final LibraryLayout layout;
        final int pins, recent;
        final boolean rtl;

        Snapshot(Object builder, Object scope, boolean rtl) throws ReflectiveOperationException {
            this.rtl = rtl;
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

    private static final class Owner implements InvocationHandler, IndexedContainer.NativeLayout {
        final Activity activity;
        final Object grid, observer;
        final WindowRouteCoordinator regions;
        final RegisteredComponentAdapter adapter;
        final IndexedContainer container;
        final Map<Key, Entry> live = new HashMap<>();
        final Map<Key, Object> artwork = new HashMap<>();
        final Map<Section, FocusPresentationGroup> presentation = new EnumMap<>(Section.class);
        final Axis axis = new Axis(this);
        Object coordinates;
        Snapshot model, installed;
        WindowRouteCoordinator.Handle handle;
        boolean remembered, hidden, scheduled, disposed;

        Owner(Object fragment, Activity activity, Object grid) {
            this.activity = activity;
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
                FocusPresentationGroup group = new FocusPresentationGroup();
                group.context(true, true, !ValueAnimator.areAnimatorsEnabled());
                presentation.put(section, group);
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
            Snapshot next = model;
            boolean changed = !sameLayout(installed, next);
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
            if (!regions.isRegistered(handle)) handle = null;
            WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(next.layout.shortUp,
                    next.layout.groups, Collections.emptyList(), next.layout.groups);
            if (handle == null) {
                handle = regions.registerContent(next.layout.graph, adapter, next.layout.entry, exits);
            } else if (changed) {
                regions.updateContent(handle, next.layout.graph, next.layout.entry, exits);
            }
            regions.reconcile();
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
            if (handle == null) return;
            WindowRouteCoordinator.Handle old = handle;
            handle = null;
            regions.remove(old);
        }

        void close() {
            if (disposed) return;
            disposed = true;
            removeHandle();
            live.values().forEach(Entry::closeControl);
            live.clear();
            artwork.clear();
            model = installed = null;
        }

        @Override public void realizeIndex(int index, FocusController.Request request) {
            Entry entry = live.get(request.target.key);
            if (entry != null && entry.control != null && entry.item.index == index) {
                container.onItemBound(entry.key, index);
                return;
            }
            try { api.directIndex.invoke(grid, index, 0, true); }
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
                try { ready.accept(placement(entry, request)); }
                catch (ReflectiveOperationException | RuntimeException failure) {
                    Log.w(LOG, "Native Library position unavailable", failure);
                }
            });
        }

        private Plan placement(Entry entry, FocusController.Request request) throws ReflectiveOperationException {
            boolean reduced = !ValueAnimator.areAnimatorsEnabled();
            if (request.alignToStart) {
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
            double offset;
            if (entry.section == Section.CATEGORIES) {
                offset = PositionPlanner.ensureVisible(metrics, target);
            } else {
                RectF image = api.bounds(artwork.get(entry.key));
                if (image == null) return null;
                offset = PositionPlanner.artworkCenter(metrics, new Span(image.top, image.bottom), target);
            }
            return new Plan(null, new PositionController.Placement(axis, offset), reduced);
        }

        @Override public void cancel(FocusController.Request request) {
            // V.Y.j is synchronous. Any post-layout plan also checks this request's cancellation.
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

    private static final class Entry implements InvocationHandler, NativeFocusBinding.Component {
        final Owner owner;
        final Key key;
        final Section section;
        final Object observer, requester, onFocus, layer, presentation;
        final InvocationHandler onPosition;
        Object action, model, coordinates;
        Item item;
        boolean attached, focused;
        NativeComposeControl control;
        Appearance appearance = Appearance.DEFAULT;
        Appearance target = Appearance.DEFAULT;
        ValueAnimator drawMotion;

        Entry(Owner owner, Key key, Section section) throws ReflectiveOperationException {
            this.owner = owner;
            this.key = key;
            this.section = section;
            observer = observer(this);
            requester = api.requester.getConstructor().newInstance();
            presentation = api.makeState.invoke(null, appearance);
            onFocus = api.proxy(api.function, (proxy, method, args) -> {
                focused = args[0] == api.active || args[0] == api.captured;
                if (control != null) control.onFocusChanged(focused);
                if (focused) owner.regions.focused(owner.handle, key);
                owner.schedule();
                return api.unit;
            });
            onPosition = (proxy, method, args) -> {
                coordinates = args[0];
                if (control == null) owner.schedule();
                return api.unit;
            };
            layer = api.proxy(api.function, (proxy, method, args) -> {
                Appearance frame = (Appearance) api.value.invoke(presentation);
                api.scaleX.invoke(args[0], frame.scale);
                api.scaleY.invoke(args[0], frame.scale);
                api.alpha.invoke(args[0], frame.brightness);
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
                        this::activate, new PinnedComposeRequester(requester));
                control.bindPresentation(owner.presentation.get(section), role, this);
                if (focused) control.onFocusChanged(true);
                owner.container.onItemBound(key, item.index);
            }
        }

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
        }

        boolean usable() {
            return attached && !owner.disposed && !owner.hidden && owner.find(section, model) != null;
        }

        boolean activate() {
            if (!usable() || !focused) return false;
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
            boolean present = usable();
            return new FocusStyle.State(present, present, present, focused, false, false, false, false, false);
        }

        @Override public void present(FocusStyle.Presentation style) {
            Appearance next = new Appearance((float) style.visualScale, (float) style.contentBrightness,
                    style.highlight == FocusStyle.Highlight.NATIVE_GRAY_FILL ? 1f : 0f);
            if (target.same(next)) return;
            cancelDrawMotion();
            target = next;
            int duration = section == Section.CATEGORIES ? style.fillDurationMs : style.scaleDurationMs;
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

        @Override public void clearPresentation() {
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
