package tv.applemusic.navigation.compose;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.accessibility.AccessibilityManager;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.detail.ArtistNavigation;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;

/** Binds the actual responsive Artist header and its native stacked Top Songs list. */
public final class ArtistContentOwner implements View.OnAttachStateChangeListener {
    private static final String TAG = "TVArtistContent";
    private static final String FRAGMENT = "com.apple.android.music.profiles2.ArtistFragment";
    private static final int REMEMBER = 0x701ade41;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<View, ArtistContentOwner> OWNERS = new IdentityHashMap<>();
    private static final List<Action> ACTIONS = new ArrayList<>();
    private static final List<HeaderModel> MODELS = new ArrayList<>();
    private static final String SCOPE = "artist";
    private static int next;
    private static Api api;

    private enum Role { INFO, PLAY, FAVORITE }

    private final View root;
    private final IndexedContainer indexed;
    private final Map<String, Song> songs = new LinkedHashMap<>();
    private final Map<Key, Entry> live = new LinkedHashMap<>();
    private final EnumSet<Role> headerRoles = EnumSet.noneOf(Role.class);
    private LazyState lazy;
    private Object builder;
    private Object nativeSongClick;
    private Object nativeSongList;
    private Object nativeTitleAction;
    private int headerIndex = -1, titleIndex = -1, totalItems;
    private boolean publishedNativeDown;
    private boolean collecting;
    private final WindowRouteCoordinator regions;
    private final RegisteredComponentAdapter adapter;
    private final String route;
    private final Runnable reconcile = this::reconcileSafely;
    private Map<Key, Integer> published = Collections.emptyMap();
    private WindowRouteCoordinator.Handle handle;
    private boolean closed, requestedEntry;
    private Key routeEntry;

    /** Called with the original renderer and its complete native action model. */
    public static void header(Object renderer, Object model) {
        if (renderer == null || model == null || Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            Class<?> type = renderer.getClass();
            if (!("la.T".equals(type.getName()) || "la.U".equals(type.getName()))
                    || !"la.C0".equals(model.getClass().getName())) return;
            ArtistContentOwner owner = forCallbacks(type.getField("f").get(renderer));
            if (owner == null) return;
            if (modelOwner(model) == null) MODELS.add(new HeaderModel(model, owner));
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Pinned artist header model unavailable", failure);
        }
    }

    /** Captures the actual wrappers passed to the shared artist action row. */
    public static void renderActions(Object model, Object info, Object play, Object favorite) {
        if (model == null || Looper.myLooper() != Looper.getMainLooper()) return;
        ArtistContentOwner owner = modelOwner(model);
        if (owner == null) return;
        if (info != null) tag(info, owner, owner.key(Role.INFO));
        if (play != null) tag(play, owner, owner.key(Role.PLAY));
        if (favorite != null) tag(favorite, owner, owner.key(Role.FAVORITE));
    }

    private static ArtistContentOwner modelOwner(Object model) {
        ArtistContentOwner owner = null;
        for (Iterator<HeaderModel> iterator = MODELS.iterator(); iterator.hasNext();) {
            HeaderModel tagged = iterator.next();
            Object current = tagged.model.get();
            if (current == null || tagged.owner.closed) iterator.remove();
            else if (current == model) owner = tagged.owner;
        }
        return owner;
    }

    private static ArtistContentOwner forCallbacks(Object callbacks) throws ReflectiveOperationException {
        if (callbacks == null || !"la.d".equals(callbacks.getClass().getName())) return null;
        Object songs = callbacks.getClass().getField("h").get(callbacks);
        Object fragment = songs.getClass().getField("a").get(songs);
        if (!FRAGMENT.equals(fragment.getClass().getName())
                || Boolean.TRUE.equals(fragment.getClass().getMethod("isAddMusicMode").invoke(fragment))) return null;
        Activity activity = (Activity) fragment.getClass().getMethod("getActivity").invoke(fragment);
        View root = (View) fragment.getClass().getMethod("getView").invoke(fragment);
        return eligible(activity) && root != null
                ? OWNERS.computeIfAbsent(root, view -> new ArtistContentOwner(activity, view)) : null;
    }

    /** At the actual LazyColumn call, while this fragment's builder and native LazyListState coexist. */
    public static void attachState(Object state, Object nativeRenderer) {
        if (state == null || nativeRenderer == null || !"la.z".equals(nativeRenderer.getClass().getName())) return;
        try {
            ArtistContentOwner owner = forCallbacks(field(nativeRenderer, "H"));
            if (owner != null && (owner.lazy == null || owner.lazy.state != state)) owner.lazy = new LazyState(state);
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist LazyListState unavailable", stale);
        }
    }

    /** Native interval declarations start before the artist-identity item. */
    public static void beginContent(Object nativeRenderer, Object scope) {
        if (nativeRenderer == null || scope == null || !"U.o".equals(scope.getClass().getName())) return;
        try {
            ArtistContentOwner owner = forCallbacks(field(nativeRenderer, "H"));
            if (owner == null || owner.lazy == null) return;
            owner.builder = scope;
            owner.collecting = true;
            owner.headerIndex = itemCount(scope);
            owner.nativeTitleAction = owner.nativeSongClick = owner.nativeSongList = null;
            owner.titleIndex = -1;
            owner.songs.clear();
            owner.reconcileLater();
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Could not bind Artist declarations", stale);
        }
    }

    /** One declared section title. Only the actual artist Top Songs see-all action is tracked. */
    public static void title(Object scope, Object titleRenderer) {
        if (titleRenderer == null || !"Rb.N3".equals(titleRenderer.getClass().getName())) return;
        try {
            Object nativeAction = field(titleRenderer, "c");
            if (nativeAction == null || !"la.q".equals(nativeAction.getClass().getName())) return;
            ArtistContentOwner owner = forCallbacks(field(nativeAction, "a"));
            if (owner == null || owner.builder != scope || !owner.collecting) return;
            owner.nativeTitleAction = nativeAction;
            owner.titleIndex = itemCount(scope);
            tag(nativeAction, owner, owner.titleKey());
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist title unavailable", stale);
        }
    }

    /** The one-native-item-per-entity branch of Rb.S3, after its optional title item. */
    public static void tracks(Object scope, Object factory, Object renderer) {
        if (renderer == null || factory == null || !"Rb.P3".equals(renderer.getClass().getName())
                || !"Rb.L3".equals(factory.getClass().getName())) return;
        try {
            Object callback = field(renderer, "e");
            if (!"la.s".equals(callback.getClass().getName())) return;
            ArtistContentOwner owner = forCallbacks(field(callback, "a"));
            if (owner == null || owner.builder != scope || !owner.collecting) return;
            List<?> media = (List<?>) field(renderer, "c");
            if (field(factory, "c") != media) return;
            Method keyAt = factory.getClass().getMethod("invoke", Object.class);
            int first = itemCount(scope);
            for (int offset = 0; offset < media.size(); offset++) {
                Object entity = media.get(offset);
                String id = (String) entity.getClass().getMethod("getId").invoke(entity);
                Object nativeKey = keyAt.invoke(factory, offset);
                if (id == null || id.isEmpty() || !(nativeKey instanceof String)) continue;
                String key = (String) nativeKey;
                if (owner.songs.put(key, new Song(key, first + offset, offset)) != null) {
                    throw new IllegalArgumentException("Duplicate native Artist song key");
                }
            }
            owner.nativeSongList = media;
            owner.nativeSongClick = callback;
            owner.reconcileLater();
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist song declaration unavailable", stale);
        }
    }

    /** Marks the final interval count after the actual builder's last declared item. */
    public static void completeContent(Object scope) {
        if (scope == null || Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            for (ArtistContentOwner owner : OWNERS.values()) {
                if (owner.builder == scope) {
                    owner.totalItems = itemCount(scope);
                    owner.collecting = false;
                    owner.reconcileLater();
                    break;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist item count unavailable", stale);
        }
    }

    /** Share the native combined-clickable with this exact row, including its original long press. */
    public static Object decorateTrack(Object modifier, Object originalAction, Object composer) {
        if (originalAction == null || !"la.s1".equals(originalAction.getClass().getName())) return modifier;
        try {
            Object callback = field(originalAction, "b");
            if (!"la.s".equals(callback.getClass().getName())) return modifier;
            ArtistContentOwner owner = forCallbacks(field(callback, "a"));
            if (owner == null || callback != owner.nativeSongClick
                    || field(originalAction, "d") != owner.nativeSongList) return modifier;
            int offset = (Integer) field(originalAction, "c");
            for (Song item : owner.songs.values()) {
                if (item.offset == offset) {
                    tag(originalAction, owner, owner.songKey(item.key));
                    return decorate(modifier, originalAction, composer, true);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist song binding unavailable", stale);
        }
        return modifier;
    }

    public static Object decorateTitle(Object modifier, Object originalAction, Object composer) {
        return decorate(modifier, originalAction, composer, true);
    }

    private static Object field(Object object, String name) throws ReflectiveOperationException {
        return object.getClass().getField(name).get(object);
    }

    private static int itemCount(Object scope) throws ReflectiveOperationException {
        if (!"U.o".equals(scope.getClass().getName())) throw new IllegalArgumentException("Unexpected LazyColumn builder");
        return (Integer) field(field(scope, "a"), "b");
    }

    /** Appends to the exact original modifier immediately before its existing clickable. */
    public static Object decorate(Object modifier, Object nativeAction, Object composer, boolean enabled) {
        if (nativeAction == null || composer == null || Looper.myLooper() != Looper.getMainLooper()) return modifier;
        Action action = action(nativeAction);
        if (action == null || action.owner.closed) return modifier;
        try {
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            api.start.invoke(composer, REMEMBER);
            try {
                Object saved = api.read.invoke(composer);
                Entry entry = saved != null && Proxy.isProxyClass(saved.getClass())
                        && Proxy.getInvocationHandler(saved) instanceof Entry
                        ? (Entry) Proxy.getInvocationHandler(saved) : null;
                if (entry == null || entry.owner != action.owner || !entry.key.equals(action.key)) {
                    entry = new Entry(action.owner, action.key, nativeAction, enabled);
                    api.write.invoke(composer, Proxy.newProxyInstance(api.observer.getClassLoader(),
                            new Class<?>[]{api.observer}, entry));
                } else {
                    entry.action = nativeAction;
                    entry.enabled = enabled;
                    entry.owner.reconcileLater();
                }
                Object requested = api.requestModifier.invoke(null, modifier, entry.requester);
                Object focused = api.focusModifier.invoke(null, requested, entry.focusCallback);
                return api.placedModifier.invoke(null, focused, entry.positionCallback);
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Pinned artist focus modifier unavailable", failure);
            return modifier;
        }
    }

    private static boolean eligible(Activity activity) {
        if (activity == null || !"com.apple.android.music.common.MainActivity".equals(activity.getClass().getName())
                || (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                        != Configuration.UI_MODE_TYPE_TELEVISION) return false;
        AccessibilityManager accessibility = (AccessibilityManager)
                activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        return accessibility == null || !accessibility.isTouchExplorationEnabled();
    }

    private static void tag(Object original, ArtistContentOwner owner, Key key) {
        Action old = action(original);
        if (old != null && old.owner == owner && old.key.equals(key)) return;
        if (old != null) ACTIONS.remove(old);
        ACTIONS.add(new Action(original, owner, key));
    }

    private static Action action(Object nativeAction) {
        Action action = null;
        for (Iterator<Action> iterator = ACTIONS.iterator(); iterator.hasNext();) {
            Action candidate = iterator.next();
            Object original = candidate.nativeAction.get();
            if (original == null || candidate.owner.closed) iterator.remove();
            else if (original == nativeAction) action = candidate;
        }
        return action;
    }

    private ArtistContentOwner(Activity activity, View root) {
        this.root = root;
        route = "artist-header/" + ++next;
        AndroidWindowNavigation window = AndroidWindowNavigation.forActivity(activity);
        regions = window.session().regions();
        adapter = new RegisteredComponentAdapter(window.session().focus(), new PositionController());
        indexed = new IndexedContainer(new IndexedContainer.NativeLayout() {
            @Override public void realizeIndex(int index, FocusController.Request request) {
                if (lazy == null) throw new IndexedContainer.NativeUnavailable();
                lazy.materialize(index);
            }
            @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
                MAIN.postDelayed(timeout, 1500L);
                return () -> MAIN.removeCallbacks(timeout);
            }
            @Override public void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {
                Integer index = published.get(request.target.key);
                if (lazy != null && index != null && !request.isCancelled()) {
                    Song song = songs.get(request.target.key.item);
                    ready.accept(lazy.plan(request, index, song, root));
                }
            }
            @Override public void cancel(FocusController.Request request) {}
            @Override public int offset() { return lazy == null ? 0 : lazy.firstIndex(); }
        });
        adapter.registerContainer(route, indexed);
        root.addOnAttachStateChangeListener(this);
    }

    private Key key(Role role) { return new Key(route + "/actions", role.name()); }
    private Key titleKey() { return new Key(route + "/top-songs-title", "open"); }
    private Key songKey(String nativeKey) { return new Key(route + "/top-songs", nativeKey); }

    private void reconcileLater() {
        MAIN.removeCallbacks(reconcile);
        MAIN.post(reconcile);
    }

    private void reconcileSafely() {
        try {
            reconcile();
        } catch (RuntimeException stale) {
            regions.remove(handle);
            handle = null;
            published = Collections.emptyMap();
            for (Entry item : live.values()) item.dispose();
            Log.w(TAG, "Artist controls became unavailable", stale);
        }
    }

    private void reconcile() {
        if (closed) return;
        if (!root.isShown() || lazy == null || builder == null || collecting) {
            regions.remove(handle);
            handle = null;
            return;
        }
        if (headerIndex >= 0 && lazy.isLaidOut(headerIndex, "artist-identity")) {
            headerRoles.clear();
            for (Role role : Role.values()) {
                Entry actual = live.get(key(role));
                if (actual != null && actual.enabled) headerRoles.add(role);
            }
        }
        Map<Key, Integer> indices = new LinkedHashMap<>();
        List<Node> actions = new ArrayList<>();
        for (Role role : headerRoles) {
            Key key = key(role);
            indices.put(key, headerIndex);
            actions.add(new Node(key, role.name(), true));
        }
        Node title = null;
        if (nativeTitleAction != null && titleIndex >= 0 && !songs.isEmpty()) {
            Key key = titleKey();
            indices.put(key, titleIndex);
            title = new Node(key, "LINK", true);
        }
        List<Node> tracks = new ArrayList<>();
        for (Song song : songs.values()) {
            Key key = songKey(song.key);
            indices.put(key, song.index);
            tracks.add(new Node(key, "MEDIA", true));
        }
        if (indices.isEmpty()) {
            regions.remove(handle);
            handle = null;
            published = Collections.emptyMap();
            return;
        }
        int lastNativeIndex = Collections.max(indices.values());
        boolean nativeDown = totalItems > lastNativeIndex + 1;
        if (!published.equals(indices) || !regions.isRegistered(handle) || nativeDown != publishedNativeDown) {
            Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
            indices.forEach((key, index) -> slots.put(key, new RegisteredComponentAdapter.Slot(route, index)));
            ArtistNavigation.Layout layout = ArtistNavigation.register(route, SCOPE, actions, title, tracks,
                    indices, totalItems);
            published = indices;
            routeEntry = layout.entry;
            publishedNativeDown = nativeDown;
            for (Entry actual : live.values()) if (!published.containsKey(actual.key)) actual.dispose();
            adapter.setModel(slots);
            bindCurrent();
            if (regions.isRegistered(handle)) regions.updateContent(handle, layout.graph, layout.entry, layout.exits);
            else handle = regions.registerContent(layout.graph, adapter, layout.entry, layout.exits);
        } else {
            bindCurrent();
        }
        Entry eligibleEntry = live.get(routeEntry);
        if (!requestedEntry && eligibleEntry != null && eligibleEntry.control != null && eligibleEntry.isPlaced()) {
            requestedEntry = regions.requestEntry(handle);
        }
        Key focused = adapter.nativeFocusedKey();
        if (focused == null) regions.reconcile();
        else regions.focused(handle, focused);
    }

    private void bindCurrent() {
        for (Entry item : live.values()) {
            Integer index = published.get(item.key);
            if (index == null || !item.enabled || !item.isPlaced()) {
                item.dispose();
                continue;
            }
            Song song = songs.get(item.key.item);
            String nativeKey = song != null ? song.key : item.key.group.equals(titleKey().group) ? null : "artist-identity";
            if (!lazy.isLaidOut(index, nativeKey)) {
                item.dispose();
                continue;
            }
            item.bind();
            indexed.onItemBound(item.key, index);
        }
    }

    @Override public void onViewAttachedToWindow(View view) { reconcileLater(); }

    @Override public void onViewDetachedFromWindow(View view) {
        closed = true;
        MAIN.removeCallbacks(reconcile);
        regions.remove(handle);
        for (Entry item : live.values()) item.dispose();
        live.clear();
        OWNERS.remove(root, this);
        ACTIONS.removeIf(action -> action.owner == this);
        MODELS.removeIf(model -> model.owner == this);
        root.removeOnAttachStateChangeListener(this);
    }

    private static final class Song {
        final String key;
        final int index, offset;
        Song(String key, int index, int offset) {
            this.key = key;
            this.index = index;
            this.offset = offset;
        }
    }

    /** Pinned public methods on this build's real Compose LazyListState and layout data. */
    private static final class LazyState {
        final Object state;
        final Method jump, firstIndex, readLayout, readItems, readStart, readEnd;
        final Method itemIndex, itemKey, itemOffset, itemSize, consumePixels;

        LazyState(Object state) throws ReflectiveOperationException {
            if (!"U.P".equals(state.getClass().getName())) throw new IllegalArgumentException("Expected LazyListState");
            this.state = state;
            Class<?> type = state.getClass();
            Class<?> layout = Class.forName("U.A", false, type.getClassLoader());
            Class<?> item = Class.forName("U.p", false, type.getClassLoader());
            jump = type.getMethod("k", int.class, int.class);
            firstIndex = type.getMethod("h");
            readLayout = type.getMethod("j");
            consumePixels = type.getMethod("e", float.class);
            readItems = layout.getMethod("h");
            readStart = layout.getMethod("i");
            readEnd = layout.getMethod("k");
            itemIndex = item.getMethod("getIndex");
            itemKey = item.getMethod("getKey");
            itemOffset = item.getMethod("a");
            itemSize = item.getMethod("getSize");
        }

        void materialize(int index) {
            try { jump.invoke(state, index, 0); }
            catch (ReflectiveOperationException stale) { throw new IndexedContainer.NativeUnavailable(); }
        }

        int firstIndex() {
            try { return (Integer) firstIndex.invoke(state); }
            catch (ReflectiveOperationException stale) { return 0; }
        }

        boolean isLaidOut(int index, String key) {
            try { return item(readLayout.invoke(state), index, key) != null; }
            catch (ReflectiveOperationException stale) { return false; }
        }

        private Object item(Object layout, int index, String key) throws ReflectiveOperationException {
            // This is measurement of the already chosen native index/key, never target discovery.
            for (Object candidate : (List<?>) readItems.invoke(layout)) {
                if ((Integer) itemIndex.invoke(candidate) == index
                        && (key == null || key.equals(itemKey.invoke(candidate)))) return candidate;
            }
            return null;
        }

        RegisteredComponentAdapter.Plan plan(FocusController.Request request, int index, Song song, View root) {
            boolean reduced = !ValueAnimator.areAnimatorsEnabled();
            try {
                Object layout = readLayout.invoke(state);
                Object nativeItem = item(layout, index, song == null ? null : song.key);
                if (nativeItem == null) return new RegisteredComponentAdapter.Plan(null, null, reduced);
                int start = (Integer) readStart.invoke(layout), end = (Integer) readEnd.invoke(layout);
                int offset = (Integer) itemOffset.invoke(nativeItem), size = (Integer) itemSize.invoke(nativeItem);
                if (end <= start || size < 0) return new RegisteredComponentAdapter.Plan(null, null, reduced);
                PositionPlanner.Span target = new PositionPlanner.Span(offset, offset + size);
                double range = Math.max(end - start, size);
                PositionPlanner.AxisSnapshot axis = new PositionPlanner.AxisSnapshot(
                        new PositionPlanner.Span(start, end), -range, range, 0);
                double desired = song == null ? PositionPlanner.ensureVisible(axis, target)
                        : PositionPlanner.rowBottom(axis, target, target,
                                root.getResources().getDimensionPixelSize(0x7f07012d));
                PositionController.Placement vertical = new PositionController.Placement(
                        new RelativeMotion(request), desired);
                return new RegisteredComponentAdapter.Plan(null, vertical, reduced);
            } catch (ReflectiveOperationException | RuntimeException stale) {
                return new RegisteredComponentAdapter.Plan(null, null, reduced);
            }
        }

        private final class RelativeMotion implements PositionController.ScrollAxis {
            private final FocusController.Request request;
            private double consumed;
            RelativeMotion(FocusController.Request request) { this.request = request; }
            @Override public double currentOffset() { return consumed; }
            @Override public void moveTo(double offset) {
                if (request.isCancelled()) return;
                try { consumed += (Float) consumePixels.invoke(state, (float) (offset - consumed)); }
                catch (ReflectiveOperationException stale) { /* Native layout is leaving. */ }
            }
            @Override public PositionController.Motion animateTo(double offset, int duration, Runnable finished) {
                ValueAnimator motion = ValueAnimator.ofFloat((float) consumed, (float) offset);
                motion.setDuration(duration);
                motion.addUpdateListener(frame -> moveTo(((Float) frame.getAnimatedValue()).doubleValue()));
                motion.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) { finished.run(); }
                });
                motion.start();
                return motion::cancel;
            }
        }
    }

    private static final class HeaderModel {
        final WeakReference<Object> model;
        final ArtistContentOwner owner;
        HeaderModel(Object model, ArtistContentOwner owner) {
            this.model = new WeakReference<>(model);
            this.owner = owner;
        }
    }

    private static final class Action {
        final WeakReference<Object> nativeAction;
        final ArtistContentOwner owner;
        final Key key;
        Action(Object nativeAction, ArtistContentOwner owner, Key key) {
            this.nativeAction = new WeakReference<>(nativeAction);
            this.owner = owner;
            this.key = key;
        }
    }

    private static final class Entry implements InvocationHandler {
        final ArtistContentOwner owner;
        final Key key;
        final Object requester, focusCallback, positionCallback;
        WeakReference<Object> coordinates = new WeakReference<>(null);
        Object action;
        NativeComposeControl control;
        boolean enabled, focused;
        Entry(ArtistContentOwner owner, Key key, Object action, boolean enabled)
                throws ReflectiveOperationException {
            this.owner = owner;
            this.key = key;
            this.action = action;
            this.enabled = enabled;
            requester = api.requester.getConstructor().newInstance();
            focusCallback = Proxy.newProxyInstance(api.event.getClassLoader(), new Class<?>[]{api.event},
                    (proxy, method, args) -> {
                        if (!"invoke".equals(method.getName())) return objectMethod(proxy, method, args);
                        focused = args[0] == api.active || args[0] == api.captured;
                        if (control != null) control.onFocusChanged(focused);
                        owner.reconcileLater();
                        return api.unit;
                    });
            positionCallback = Proxy.newProxyInstance(api.event.getClassLoader(), new Class<?>[]{api.event},
                    (proxy, method, args) -> {
                        if (!"invoke".equals(method.getName())) return objectMethod(proxy, method, args);
                        coordinates = new WeakReference<>(args[0]);
                        owner.reconcileLater();
                        return api.unit;
                    });
        }
        boolean isPlaced() {
            Object current = coordinates.get();
            try { return current != null && Boolean.TRUE.equals(api.coordinatesAttached.invoke(current)); }
            catch (ReflectiveOperationException stale) { return false; }
        }
        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method, args);
            if ("d".equals(method.getName()) && !owner.closed) {
                Entry previous = owner.live.put(key, this);
                if (previous != null && previous != this) previous.dispose();
            } else if ("e".equals(method.getName()) || "f".equals(method.getName())) {
                owner.live.remove(key, this);
                dispose();
            }
            if (!owner.closed) owner.reconcileLater();
            return null;
        }
        void bind() {
            if (control != null) return;
            control = new NativeComposeControl(owner.adapter, key, owner.route, SCOPE,
                    () -> enabled && owner.live.get(key) == this, this::activate,
                    new PinnedComposeRequester(requester));
            if (focused) control.onFocusChanged(true);
        }
        void dispose() {
            if (control != null) control.close();
            control = null;
        }
        boolean activate() {
            if (owner.closed || !focused || !enabled || owner.live.get(key) != this) return false;
            try { api.click.invoke(action); return true; }
            catch (ReflectiveOperationException failure) { return false; }
        }
    }

    private static Object objectMethod(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "hashCode": return System.identityHashCode(proxy);
            case "equals": return proxy == args[0];
            case "toString": return TAG;
            default: throw new IllegalStateException("Unexpected Compose callback");
        }
    }

    private static final class Api {
        final Class<?> requester, observer, event;
        final Method start, read, write, end, requestModifier, focusModifier, placedModifier, coordinatesAttached, click;
        final Object active, captured, unit;
        Api(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> composer = Class.forName("z0.m", false, loader);
            Class<?> focus = Class.forName("T0.H", false, loader);
            requester = Class.forName("T0.A", false, loader);
            observer = Class.forName("z0.Z0", false, loader);
            event = Class.forName("pi.l", false, loader);
            start = composer.getMethod("P", int.class);
            read = composer.getMethod("C");
            write = composer.getMethod("v", Object.class);
            end = composer.getMethod("J");
            requestModifier = Class.forName("T0.D", false, loader).getMethod("a", modifier, requester);
            focusModifier = Class.forName("T0.e", false, loader).getMethod("a", modifier, event);
            placedModifier = Class.forName("m1.n0", false, loader).getMethod("a", modifier, event);
            coordinatesAttached = Class.forName("m1.A", false, loader).getMethod("b");
            click = Class.forName("pi.a", false, loader).getMethod("invoke");
            active = focus.getField("Active").get(null);
            captured = focus.getField("Captured").get(null);
            unit = Class.forName("kotlin.Unit", false, loader).getField("a").get(null);
        }
    }
}
