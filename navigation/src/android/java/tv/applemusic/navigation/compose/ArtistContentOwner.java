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
import java.util.function.DoubleSupplier;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.compose.ArtistPagerShelves.Shelf;
import tv.applemusic.navigation.compose.ArtistPagerShelves.Target;
import tv.applemusic.navigation.content.ContentSections.Block;
import tv.applemusic.navigation.detail.ArtistNavigation;
import tv.applemusic.navigation.detail.ArtistTrackPosition;
import tv.applemusic.navigation.detail.ArtistViewLifetime;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PagerShelfPosition;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.visual.FocusStyle;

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

    private enum Role { BANNER, INFO, PLAY, FAVORITE }

    private final View root;
    private final Object fragment;
    private final ArtistViewLifetime lifetime;
    private final ViewObserver viewObserver;
    private NavigationHistory.Frame detachedOrigin;
    private final IndexedContainer indexed;
    private final Map<String, Song> songs = new LinkedHashMap<>();
    private final Map<Key, Entry> live = new LinkedHashMap<>();
    private final EnumSet<Role> headerRoles = EnumSet.noneOf(Role.class);
    private final ArtistPagerShelves shelves;
    private LazyState lazy;
    private Object builder;
    private Object nativeSongClick;
    private Object nativeSongList;
    private Song lastTopSong;
    private Object nativeTitleAction;
    private int headerIndex = -1, titleIndex = -1, firstSongIndex = -1, totalItems;
    private boolean publishedNativeDown;
    private boolean publishedRtl;
    private boolean publishedNativePrelude;
    private boolean collecting;
    private final WindowRouteCoordinator regions;
    private final RegisteredComponentAdapter adapter;
    private final ComposeFocusDrawing.WindowPresentation presentation;
    private final ComposeMediaStack mediaStack = new ComposeMediaStack();
    private final String route;
    private final Runnable reconcile = this::reconcileSafely;
    private Map<Key, Integer> published = Collections.emptyMap();
    private Map<Key, Integer> publishedPagerRows = Collections.emptyMap();
    private WindowRouteCoordinator.Handle handle;
    private boolean requestedEntry;
    private Key routeEntry;
    private FocusController.Request shelfRequest;
    private boolean requestedPage;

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

    /** The shared button factory renders both alternate and responsive identity models. */
    public static void alternateHeaderButton(Object model, Object click, int icon) {
        if (!type(model, "la.C0") || click == null || Looper.myLooper() != Looper.getMainLooper()) return;
        Role role;
        switch (icon) {
            case 0x7f08036c: role = Role.INFO; break;
            case 0x7f08036d: role = Role.PLAY; break;
            case 0x7f0805e5:
            case 0x7f0805e6: role = Role.FAVORITE; break;
            default: return;
        }
        try {
            ArtistContentOwner owner = headerActionOwner(model);
            if (owner == null || owner.builder == null) return;
            Object bannerClick = field(model, "o");
            if (field(model, "n") != null && bannerClick != null && !isBanner(action(bannerClick), owner)) return;
            tag(click, owner, owner.key(role));
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist header button unavailable", stale);
        }
    }

    /** Capture the original callback only where an identity renderer emits its banner. */
    public static void alternateHeaderBanner(Object model, Object click) {
        if (!type(model, "la.C0") || click == null || Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            if (field(model, "n") == null || field(model, "o") != click) return;
            ArtistContentOwner owner = headerActionOwner(model);
            if (owner != null && owner.builder != null) tag(click, owner, owner.key(Role.BANNER));
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist banner unavailable", stale);
        }
    }

    public static Object decorateAlternateBanner(Object modifier, Object click, Object composer) {
        if (click == null || Looper.myLooper() != Looper.getMainLooper()) return modifier;
        Action tagged = action(click);
        return tagged != null && isBanner(tagged, tagged.owner) ? decorate(modifier, click, composer, true) : modifier;
    }

    private static boolean isBanner(Action action, ArtistContentOwner owner) {
        return action != null && action.owner == owner && action.key.equals(owner.key(Role.BANNER));
    }

    private static ArtistContentOwner headerActionOwner(Object model) throws ReflectiveOperationException {
        // T and U already registered this exact model with the fragment that supplied it.
        ArtistContentOwner registered = modelOwner(model);
        if (registered != null) return registered;
        // The separate S producer supplies its fragment through these three action wrappers.
        Object first = field(model, "h"), second = field(model, "i"), third = field(model, "j");
        if (!type(first, "bb.J") || !type(second, "c9.a") || !type(third, "Rb.H")
                || (Integer) field(first, "a") != 3 || (Integer) field(second, "a") != 2
                || (Integer) field(third, "a") != 2) return null;
        Object callbacks = field(first, "b"), entity = field(first, "c");
        if (entity == null || callbacks != field(second, "b") || callbacks != field(third, "b")
                || entity != field(second, "c") || entity != field(third, "c")) return null;
        return forCallbacks(callbacks);
    }

    private static ArtistContentOwner modelOwner(Object model) {
        ArtistContentOwner owner = null;
        for (Iterator<HeaderModel> iterator = MODELS.iterator(); iterator.hasNext();) {
            HeaderModel tagged = iterator.next();
            Object current = tagged.model.get();
            if (current == null || tagged.owner.lifetime.closed()) iterator.remove();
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
        if (!eligible(activity) || root == null) return null;
        Object viewOwner = fragment.getClass().getMethod("getViewLifecycleOwner").invoke(fragment);
        ArtistContentOwner owner = OWNERS.get(root);
        if (owner != null && owner.lifetime.matches(fragment, activity, root, viewOwner, activity.getWindow())) {
            return owner;
        }
        if (owner != null) owner.lifetime.destroy();
        owner = new ArtistContentOwner(fragment, activity, root, viewOwner);
        if (owner.lifetime.closed()) return null;
        OWNERS.put(root, owner);
        return owner;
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
            owner.firstSongIndex = -1;
            owner.songs.clear();
            owner.lastTopSong = null;
            owner.shelves.begin();
            owner.reconcileLater();
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Could not bind Artist declarations", stale);
        }
    }

    /** One declared stacked-shelf title immediately before its original native item. */
    public static void title(Object scope, Object titleRenderer) {
        if (!type(titleRenderer, "Rb.N3") || Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            Object nativeAction = field(titleRenderer, "c");
            if (nativeAction == null) {
                for (ArtistContentOwner owner : OWNERS.values()) {
                    if (!owner.lifetime.closed() && owner.builder == scope && owner.collecting) {
                        owner.shelves.gridTitle(itemCount(scope), null);
                        return;
                    }
                }
                return;
            }
            if (type(nativeAction, "la.m")) {
                ArtistContentOwner owner = forCallbacks(field(nativeAction, "a"));
                if (owner != null && owner.builder == scope && owner.collecting) {
                    owner.shelves.gridTitle(itemCount(scope), nativeAction);
                }
                return;
            }
            if (!type(nativeAction, "la.q")) return;
            ArtistContentOwner owner = forCallbacks(field(nativeAction, "a"));
            if (owner == null || owner.builder != scope || !owner.collecting) return;
            owner.nativeTitleAction = nativeAction;
            owner.titleIndex = itemCount(scope);
            tag(nativeAction, owner, owner.titleKey());
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist title unavailable", stale);
        }
    }

    /** Read the actual grouped branch of Rb.S3 immediately before its native interval is declared. */
    public static void declareGrid(Object scope, Object factory, Object renderer, int rows) {
        if (!type(factory, "Rb.M3") || !type(renderer, "Rb.R3")
                || Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            Object callback = field(renderer, "g");
            if (!type(callback, "la.n")) return;
            ArtistContentOwner owner = forCallbacks(field(callback, "a"));
            if (owner == null || owner.builder != scope || !owner.collecting) return;
            Target heading = owner.shelves.declareGrid(renderer, factory, callback, itemCount(scope), rows);
            if (heading != null) tag(owner.shelves.gridHeadingAction(), owner, heading.key);
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist native grid unavailable", stale);
        }
    }

    /** The one-native-item-per-entity branch of Rb.S3, after its optional title item. */
    public static void tracks(Object scope, Object factory, Object renderer) {
        if (!type(renderer, "Rb.P3") || !type(factory, "Rb.L3")
                || Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            Object callback = field(renderer, "e");
            boolean ordinarySection = type(callback, "la.n");
            if (!ordinarySection && !type(callback, "la.s")) return;
            ArtistContentOwner owner = forCallbacks(field(callback, "a"));
            if (owner == null || owner.builder != scope || !owner.collecting) return;
            int first = itemCount(scope);
            if (ordinarySection) {
                Target heading = owner.shelves.declareSingleColumn(renderer, factory, callback, first);
                if (heading != null) tag(owner.shelves.gridHeadingAction(), owner, heading.key);
                return;
            }
            List<?> media = (List<?>) field(renderer, "c");
            if (field(factory, "c") != media) return;
            int firstKnownSlot = owner.shelves.firstStackedItem(first);
            if (owner.firstSongIndex < 0) owner.firstSongIndex = firstKnownSlot;
            Method keyAt = factory.getClass().getMethod("invoke", Object.class);
            Song last = null;
            for (int offset = 0; offset < media.size(); offset++) {
                Object entity = media.get(offset);
                String id = (String) entity.getClass().getMethod("getId").invoke(entity);
                Object nativeKey = keyAt.invoke(factory, offset);
                if (id == null || id.isEmpty() || !(nativeKey instanceof String)) continue;
                String key = (String) nativeKey;
                Song row = new Song(key, first + offset, offset);
                if (owner.songs.put(key, row) != null) {
                    throw new IllegalArgumentException("Duplicate native Artist song key");
                }
                if (offset == media.size() - 1) last = row;
            }
            owner.lastTopSong = last;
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
                    int end = Math.max(owner.headerIndex, owner.titleIndex);
                    for (Song song : owner.songs.values()) end = Math.max(end, song.index);
                    owner.shelves.complete(end + 1, owner.totalItems);
                    owner.collecting = false;
                    owner.reconcileLater();
                    break;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist item count unavailable", stale);
        }
    }

    /** Read the original swiping item before the actual LazyColumn declaration. */
    public static void declarePagerShelf(Object scope, Object key, Object renderer) {
        if (!type(renderer, "la.e0") || !(key instanceof String)
                || Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            ArtistContentOwner owner = forCallbacks(field(renderer, "H"));
            if (owner != null && owner.builder == scope && owner.collecting) {
                owner.shelves.declare(renderer, (String) key, itemCount(scope));
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist pager shelf unavailable", stale);
        }
    }

    /** Skip only the exact stock spacer or impression intervals with no action. */
    public static void decorativeInterval(Object scope, Object wrapper) {
        if (!type(wrapper, "H0.h") || Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            Object renderer = field(wrapper, "c");
            if (!type(renderer, "la.M$b") && !type(renderer, "la.f0")
                    && !type(renderer, "la.V") && !type(renderer, "la.W") && !type(renderer, "la.a0")) return;
            for (ArtistContentOwner owner : OWNERS.values()) {
                if (!owner.lifetime.closed() && owner.builder == scope && owner.collecting) {
                    owner.shelves.decorative(itemCount(scope));
                    return;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist decoration unavailable", stale);
        }
    }

    public static void shelfPager(Object renderer) {
        if (!type(renderer, "Rb.I4") || Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            Object callback = field(renderer, "j");
            if (!type(callback, "la.c0")) return;
            ArtistContentOwner owner = forCallbacks(field(callback, "a"));
            if (owner == null) return;
            Shelf shelf = owner.shelves.match((List<?>) field(renderer, "f"), callback);
            Object state = field(renderer, "b");
            if (shelf == null || !type(state, "X.c") || shelf.capacity != (Integer) field(renderer, "g")) return;
            if (shelf.pager == null || shelf.pager.state != state) {
                shelf.pager = new AlbumRelatedShelves.Pager(state);
                owner.reconcileLater();
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned Artist pager unavailable", stale);
        }
    }

    public static Object shelfHeading(Object modifier, Object source, Object click, Object composer) {
        if ((!type(source, "la.b0") && !type(source, "la.q") && !type(source, "la.m"))
                || !type(click, "N5.P") || Looper.myLooper() != Looper.getMainLooper()) return modifier;
        try {
            if ((Integer) field(click, "a") != 1 || field(click, "b") != source) return modifier;
            if (!type(source, "la.b0")) {
                Action bound = action(source);
                if (bound == null || type(source, "la.m") && bound.owner.shelves.target(bound.key) == null) return modifier;
                return decorate(modifier, source, composer, true);
            }
            ArtistContentOwner owner = forCallbacks(field(source, "a"));
            Target target = owner == null ? null : owner.shelves.heading(source);
            if (target != null) {
                tag(click, owner, target.key);
                return decorate(modifier, click, composer, true);
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Original Artist shelf heading preserved", stale);
        }
        return modifier;
    }

    /** Share the native combined-clickable with this exact row, including its original long press. */
    public static Object decorateTrack(Object modifier, Object originalAction, Object composer) {
        if (!type(originalAction, "la.s1") || Looper.myLooper() != Looper.getMainLooper()) return modifier;
        try {
            Object callback = field(originalAction, "b");
            if (type(callback, "la.c0") || type(callback, "la.n")) {
                return decorateShelfCard(modifier, originalAction, callback, composer);
            }
            if (!type(callback, "la.s")) return modifier;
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

    private static Object decorateShelfCard(Object modifier, Object click, Object callback, Object composer)
            throws ReflectiveOperationException {
        ArtistContentOwner owner = forCallbacks(field(callback, "a"));
        if (owner == null) return modifier;
        List<?> list = (List<?>) field(click, "d");
        Shelf shelf = type(callback, "la.n") ? owner.shelves.matchGrid(list, callback) : owner.shelves.match(list, callback);
        int index = (Integer) field(click, "c");
        if (shelf == null || index < 0 || index >= shelf.cards.size()) return modifier;
        tag(click, owner, shelf.cards.get(index).key);
        return decorate(modifier, click, composer, true);
    }

    public static Object decorateTitle(Object modifier, Object originalAction, Object composer) {
        // Rb.N3's outer hook precedes native title padding. Bind once at Rb.Z3's actual inner clickable.
        return modifier;
    }

    private static Object field(Object object, String name) throws ReflectiveOperationException {
        return object.getClass().getField(name).get(object);
    }

    private static boolean type(Object object, String name) {
        return object != null && name.equals(object.getClass().getName());
    }

    private static int itemCount(Object scope) throws ReflectiveOperationException {
        if (!"U.o".equals(scope.getClass().getName())) throw new IllegalArgumentException("Unexpected LazyColumn builder");
        return (Integer) field(field(scope, "a"), "b");
    }

    /** Appends to the exact original modifier immediately before its existing clickable. */
    public static Object decorate(Object modifier, Object nativeAction, Object composer, boolean enabled) {
        if (nativeAction == null || composer == null || Looper.myLooper() != Looper.getMainLooper()) return modifier;
        Action action = action(nativeAction);
        if (action == null || action.owner.lifetime.closed()) return modifier;
        try {
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            api.start.invoke(composer, REMEMBER);
            try {
                Object saved = api.read.invoke(composer);
                Entry entry = saved != null && Proxy.isProxyClass(saved.getClass())
                        && Proxy.getInvocationHandler(saved) instanceof Entry
                        ? (Entry) Proxy.getInvocationHandler(saved) : null;
                Target target = action.owner.shelves.target(action.key);
                Object model = target == null ? null : target.shelf.renderer;
                if (entry == null || entry.owner != action.owner || !entry.key.equals(action.key)
                        || entry.shelfModel != model) {
                    entry = new Entry(action.owner, action.key, nativeAction, enabled, model);
                    api.write.invoke(composer, Proxy.newProxyInstance(api.observer.getClassLoader(),
                            new Class<?>[]{api.observer}, entry));
                } else {
                    entry.action = nativeAction;
                    entry.enabled = enabled;
                    entry.owner.reconcileLater();
                }
                Object requested = api.requestModifier.invoke(null, modifier, entry.requester);
                Object focused = api.focusModifier.invoke(null, requested, entry.focusCallback);
                Object positioned = api.placedModifier.invoke(null, focused, entry.positionCallback);
                return entry.drawing == null ? positioned : entry.drawing.modifier(positioned);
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
            if (original == null || candidate.owner.lifetime.closed()) iterator.remove();
            else if (original == nativeAction) action = candidate;
        }
        return action;
    }

    private ArtistContentOwner(Object fragment, Activity activity, View root, Object viewOwner)
            throws ReflectiveOperationException {
        this.fragment = fragment;
        this.root = root;
        lifetime = new ArtistViewLifetime(fragment, activity, root, viewOwner, activity.getWindow(),
                this::resumeInput, this::suspendInput, this::release);
        viewObserver = new ViewObserver(viewOwner, lifetime::destroy);
        presentation = new ComposeFocusDrawing.WindowPresentation(root, this::reconcileLater);
        route = "artist-header/" + ++next;
        shelves = new ArtistPagerShelves(route);
        AndroidWindowNavigation window = AndroidWindowNavigation.forActivity(activity);
        regions = window.session().regions();
        adapter = new RegisteredComponentAdapter(window.session().focus(), new PositionController());
        indexed = new IndexedContainer(new IndexedContainer.NativeLayout() {
            @Override public void realizeIndex(int index, FocusController.Request request) {
                if (lazy == null) throw new IndexedContainer.NativeUnavailable();
                Target target = shelves.target(request.target.key);
                if (target == null || !target.shelf.paged) {
                    lazy.materialize(index);
                } else {
                    shelfRequest = request;
                    requestedPage = false;
                    if (!lazy.isLaidOut(index, target.nativeKey)) lazy.materialize(index);
                    revealShelfCard();
                }
            }
            @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
                Runnable deadline = () -> { shelfRequest = null; timeout.run(); };
                MAIN.postDelayed(deadline, 1500L);
                return () -> MAIN.removeCallbacks(deadline);
            }
            @Override public void plan(RegisteredComponentAdapter.Control control, FocusController.Request request,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {
                Integer index = published.get(request.target.key);
                if (lazy != null && index != null && !request.isCancelled()) {
                    Target target = shelves.target(request.target.key);
                    if (target != null && target.shelf.paged) {
                        if (shelfRequest == request) shelfRequest = null;
                        if (target.page() >= 0 && target.shelf.pager != null) {
                            try { target.shelf.pager.align(target.page()); }
                            catch (ReflectiveOperationException | RuntimeException stale) { /* Pager is leaving. */ }
                        }
                        Target source = shelves.target(request.source);
                        boolean sameShelf = source != null && source.shelf == target.shelf;
                        ready.accept(lazy.planShelf(request, target, live.get(target.key), sameShelf, activity, root));
                        return;
                    }
                    if (target != null) {
                        ready.accept(lazy.plan(request, index, target.nativeKey, target.innerIndex >= 0, root));
                        return;
                    }
                    Song song = songKey(request.target.key.item).equals(request.target.key)
                            ? songs.get(request.target.key.item) : null;
                    if (song != null && request.direction == Direction.DOWN && lastTopSong != null
                            && song.sameInterval(lastTopSong) && shelves.hasContentAfter(lastTopSong.index)) {
                        ready.accept(lazy.planTopSongDown(request, song, activity, ArtistContentOwner.this));
                    } else {
                        ready.accept(lazy.plan(request, index, song, root));
                    }
                }
            }
            @Override public void cancel(FocusController.Request request) {
                if (shelfRequest == request) shelfRequest = null;
            }
            @Override public int offset() { return lazy == null ? 0 : lazy.firstIndex(); }
        });
        adapter.registerContainer(route, indexed);
        root.addOnAttachStateChangeListener(this);
        try {
            if (!viewObserver.observe()) lifetime.destroy();
            else if (root.isAttachedToWindow()) onViewAttachedToWindow(root);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            lifetime.destroy();
            throw failure;
        }
    }

    private FocusStyle.Role visualRole(Key key) {
        if (key.equals(key(Role.PLAY))) return FocusStyle.Role.PRIMARY_FILLED;
        if (songKey(key.item).equals(key)) return FocusStyle.Role.MEDIA;
        Target target = shelves.target(key);
        if (target != null) return ArtistNavigation.shelfRole(target.innerIndex);
        return key.equals(titleKey()) || key.equals(key(Role.BANNER)) ? FocusStyle.Role.LINK : FocusStyle.Role.ACTION;
    }

    private Key key(Role role) {
        return new Key(route + (role == Role.BANNER ? "/banner" : "/actions"), role.name());
    }
    private Key titleKey() { return new Key(route + "/top-songs-title", "open"); }
    private Key songKey(String nativeKey) { return new Key(route + "/top-songs", nativeKey); }

    private void updateMediaStack() {
        Key key = adapter.nativeFocusedKey();
        Entry entry = live.get(key);
        if (entry == null || entry.visualRole != FocusStyle.Role.MEDIA || !entry.focused || !entry.current()
                || lazy == null || !regions.ownsInput(handle)) {
            mediaStack.clear();
            return;
        }
        Target target = shelves.target(key);
        boolean paged = target != null && target.page() >= 0;
        Object boundary = paged ? (target.shelf.pager == null ? null : target.shelf.pager.state) : lazy.state;
        List<Object> peers = new ArrayList<>();
        for (Entry peer : live.values()) {
            if (peer != entry && peer.visualRole == FocusStyle.Role.MEDIA && key.group.equals(peer.key.group)
                    && peer.current() && peer.isPlaced()) peers.add(peer.coordinates.get());
        }
        Object coordinates = entry.coordinates.get();
        mediaStack.update(root, boundary, paged, coordinates, peers, () -> entry.control != null
                && entry.focused && entry.current() && entry.coordinates.get() == coordinates
                && regions.ownsInput(handle) && key.equals(adapter.nativeFocusedKey()));
    }

    private void revealShelfCard() {
        if (shelfRequest == null || shelfRequest.isCancelled() || requestedPage || lazy == null) return;
        Target target = shelves.target(shelfRequest.target.key);
        if (target == null || target.page() < 0 || target.shelf.pager == null
                || !lazy.isLaidOut(target.outerIndex, target.nativeKey)) return;
        requestedPage = true;
        if (!materializeShelfPage(target)) {
            indexed.unavailable(shelfRequest);
            shelfRequest = null;
        }
    }

    private boolean materializeShelfPage(Target target) {
        try {
            if (target.shelf.pager == null) return false;
            target.shelf.pager.snap(target.page());
            return true;
        } catch (ReflectiveOperationException | RuntimeException stale) {
            return false;
        }
    }

    private void reconcileLater() {
        if (!lifetime.attached()) return;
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
        } finally {
            if (lifetime.attached()) {
                presentation.refresh(regions.ownsInput(handle));
                updateMediaStack();
            }
        }
    }

    private void reconcile() {
        if (!lifetime.attached()) return;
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
        Node banner = null;
        for (Role role : headerRoles) {
            Key key = key(role);
            indices.put(key, headerIndex);
            Node target = new Node(key, role.name(), true);
            if (role == Role.BANNER) banner = target;
            else actions.add(target);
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
        List<Block> blocks = new ArrayList<>();
        List<Key> cards = new ArrayList<>();
        Map<Key, Integer> pagerRows = shelves.append(indices, blocks, cards);
        if (indices.isEmpty()) {
            regions.remove(handle);
            handle = null;
            published = Collections.emptyMap();
            return;
        }
        int lastNativeIndex = Collections.max(indices.values());
        int functionalCount = shelves.trailingFunctionalCount(totalItems);
        boolean nativeDown = functionalCount > lastNativeIndex + 1;
        boolean rtl = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int bodyStart = titleIndex < 0 ? firstSongIndex : titleIndex;
        boolean nativePrelude = headerIndex >= 0 && bodyStart > headerIndex
                && shelves.hasUnregisteredInterval(headerIndex + 1, bodyStart);
        if (!published.equals(indices) || !publishedPagerRows.equals(pagerRows)
                || !regions.isRegistered(handle) || nativeDown != publishedNativeDown || rtl != publishedRtl
                || nativePrelude != publishedNativePrelude) {
            Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
            indices.forEach((key, index) -> slots.put(key, new RegisteredComponentAdapter.Slot(route, index)));
            ArtistNavigation.Layout layout = ArtistNavigation.register(route, SCOPE, banner, actions, title, tracks,
                    blocks, cards, indices, functionalCount, rtl, nativePrelude);
            published = indices;
            publishedPagerRows = pagerRows;
            routeEntry = layout.entry;
            publishedNativeDown = nativeDown;
            publishedRtl = rtl;
            publishedNativePrelude = nativePrelude;
            for (Entry actual : live.values()) if (!published.containsKey(actual.key)) actual.dispose();
            adapter.setModel(slots);
            bindCurrent();
            if (regions.isRegistered(handle)) regions.updateContent(handle, layout.graph, layout.entry, layout.exits);
            else handle = regions.registerContent(layout.graph, adapter, layout.entry, layout.exits);
        } else {
            bindCurrent();
        }
        Entry eligibleEntry = live.get(routeEntry);
        boolean restore = detachedOrigin != null && detachedOrigin.focus != null
                && published.containsKey(detachedOrigin.focus.key);
        boolean entryReady = (!nativePrelude || banner != null || !actions.isEmpty()) && eligibleEntry != null
                && eligibleEntry.control != null && eligibleEntry.isPlaced();
        if (!requestedEntry && (restore || entryReady)) {
            requestedEntry = regions.requestEntry(handle, detachedOrigin);
            if (requestedEntry) detachedOrigin = null;
        }
        Key focused = adapter.nativeFocusedKey();
        if (focused == null) regions.reconcile();
        else regions.focused(handle, focused);
    }

    private void bindCurrent() {
        for (Entry item : live.values()) {
            Integer index = published.get(item.key);
            if (index == null || !item.current() || !item.isPlaced()) {
                item.dispose();
                continue;
            }
            Song song = songs.get(item.key.item);
            Target shelf = shelves.target(item.key);
            String nativeKey = shelf != null ? shelf.nativeKey
                    : song != null ? song.key : item.key.group.equals(titleKey().group) ? null : "artist-identity";
            if (!lazy.isLaidOut(index, nativeKey)) {
                item.dispose();
                continue;
            }
            item.bind();
            indexed.onItemBound(item.key, index);
        }
        revealShelfCard();
    }

    @Override public void onViewAttachedToWindow(View view) {
        try {
            Activity activity = (Activity) fragment.getClass().getMethod("getActivity").invoke(fragment);
            Object currentRoot = fragment.getClass().getMethod("getView").invoke(fragment);
            Object viewOwner = fragment.getClass().getMethod("getViewLifecycleOwner").invoke(fragment);
            if (!eligible(activity) || !viewObserver.alive() || view != root || view.getWindowToken() == null
                    || !view.getWindowToken().equals(activity.getWindow().getDecorView().getWindowToken())
                    || viewObserver.treeOwner(view) != viewOwner) {
                lifetime.destroy();
                return;
            }
            lifetime.attach(fragment, activity, currentRoot, viewOwner, activity.getWindow());
        } catch (ReflectiveOperationException | RuntimeException stale) {
            lifetime.destroy();
        }
    }

    @Override public void onViewDetachedFromWindow(View view) { lifetime.detach(); }

    private void resumeInput() {
        presentation.observe();
        reconcileLater();
    }

    private void suspendInput() {
        MAIN.removeCallbacks(reconcile);
        if (regions.ownsInput(handle)) {
            NavigationHistory.Frame origin = regions.captureFocusedOrigin();
            if (origin != null && origin.focus != null && published.containsKey(origin.focus.key)) detachedOrigin = origin;
        }
        regions.remove(handle);
        handle = null;
        requestedEntry = false;
        shelfRequest = null;
        presentation.refresh(false);
        mediaStack.clear();
        presentation.close();
        for (Entry item : live.values()) {
            item.dispose();
            item.focused = false;
        }
    }

    private void release() {
        viewObserver.close();
        MAIN.removeCallbacks(reconcile);
        detachedOrigin = null;
        for (Entry item : live.values()) item.dispose();
        live.clear();
        OWNERS.remove(root, this);
        ACTIONS.removeIf(action -> action.owner == this);
        MODELS.removeIf(model -> model.owner == this);
        mediaStack.clear();
        presentation.close();
        root.removeOnAttachStateChangeListener(this);
    }

    /** The same fragment view lifecycle used by the native p1.o1$c composition strategy. */
    private static final class ViewObserver {
        final Object lifecycle, destroyedState, listener;
        final Method add, remove, state, ownerOf;
        boolean registered;

        ViewObserver(Object viewOwner, Runnable destroy) throws ReflectiveOperationException {
            ClassLoader loader = viewOwner.getClass().getClassLoader();
            Class<?> lifecycleType = Class.forName("androidx.lifecycle.u", false, loader);
            Class<?> base = Class.forName("androidx.lifecycle.B", false, loader);
            Class<?> observer = Class.forName("androidx.lifecycle.A", false, loader);
            lifecycle = Class.forName("androidx.lifecycle.C", false, loader).getMethod("getLifecycle").invoke(viewOwner);
            state = lifecycleType.getMethod("b");
            destroyedState = state.getReturnType().getField("DESTROYED").get(null);
            Object destroyedEvent = Class.forName("androidx.lifecycle.u$a", false, loader).getField("ON_DESTROY").get(null);
            add = lifecycleType.getMethod("a", base);
            remove = lifecycleType.getMethod("d", base);
            ownerOf = Class.forName("F2.a", false, loader).getMethod("e", View.class);
            listener = Proxy.newProxyInstance(loader, new Class<?>[]{observer}, (proxy, method, args) -> {
                if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method, args);
                if ("c".equals(method.getName()) && args[0] == viewOwner && args[1] == destroyedEvent) destroy.run();
                return null;
            });
        }

        Object treeOwner(View view) throws ReflectiveOperationException { return ownerOf.invoke(null, view); }
        boolean alive() throws ReflectiveOperationException { return state.invoke(lifecycle) != destroyedState; }

        boolean observe() throws ReflectiveOperationException {
            if (!alive()) return false;
            registered = true;
            add.invoke(lifecycle, listener);
            return true;
        }

        void close() {
            if (!registered) return;
            registered = false;
            try { remove.invoke(lifecycle, listener); }
            catch (ReflectiveOperationException stale) { Log.w(TAG, "Artist view lifecycle unavailable", stale); }
        }
    }

    private static final class Song {
        final String key;
        final int index, offset;
        Song(String key, int index, int offset) {
            this.key = key;
            this.index = index;
            this.offset = offset;
        }
        boolean sameInterval(Song other) { return index - offset == other.index - other.offset; }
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
            return plan(request, index, song == null ? null : song.key, song != null, root);
        }

        RegisteredComponentAdapter.Plan planTopSongDown(FocusController.Request request, Song target,
                Activity activity, ArtistContentOwner owner) {
            boolean reduced = !ValueAnimator.areAnimatorsEnabled();
            int gap = owner.root.getResources().getDimensionPixelSize(0x7f07012d);
            DoubleSupplier remaining = () -> {
                Song last = owner.lastTopSong;
                if (request.isCancelled() || owner.lazy != this || owner.collecting || last == null
                        || !target.sameInterval(last) || !owner.shelves.hasContentAfter(last.index)) return 0;
                try {
                    Object layout = readLayout.invoke(state);
                    PositionPlanner.Span row = rowSpan(layout, target);
                    if (row == null) return 0;
                    PositionPlanner.Span viewport = ComposePagerBounds.viewportInList(activity, owner.root,
                            state, (Integer) readStart.invoke(layout));
                    return viewport == null ? 0 : ArtistTrackPosition.downDelta(viewport, row, rowSpan(layout, last), gap);
                } catch (ReflectiveOperationException | RuntimeException stale) {
                    return 0;
                }
            };
            double desired = remaining.getAsDouble();
            return new RegisteredComponentAdapter.Plan(null, desired == 0 ? null : new PositionController.Placement(
                    new RelativeMotion(request, remaining), desired), reduced);
        }

        private PositionPlanner.Span rowSpan(Object layout, Song song) throws ReflectiveOperationException {
            Object row = item(layout, song.index, song.key);
            if (row == null) return null;
            int top = (Integer) itemOffset.invoke(row), height = (Integer) itemSize.invoke(row);
            return height <= 0 ? null : new PositionPlanner.Span(top, (double) top + height);
        }

        RegisteredComponentAdapter.Plan planShelf(FocusController.Request request, Target target, Entry entry,
                boolean sameShelf, Activity activity, View root) {
            boolean reduced = !ValueAnimator.areAnimatorsEnabled();
            RegisteredComponentAdapter.Plan unchanged = new RegisteredComponentAdapter.Plan(null, null, reduced);
            if (entry == null || !entry.current() || !entry.focused
                    || PagerShelfPosition.horizontalWithinShelf(sameShelf, request.direction)
                    || !isLaidOut(target.outerIndex, target.nativeKey)) return unchanged;
            try {
                Object pagerState = target.shelf.pager == null ? null : target.shelf.pager.state;
                double desired = ComposePagerBounds.scrollDelta(activity, root, state, pagerState,
                        entry.coordinates.get(), target.page() >= 0, sameShelf || request.restoreFrame != null,
                        root.getResources().getDimensionPixelSize(0x7f070130));
                if (desired == 0) return unchanged;
                return new RegisteredComponentAdapter.Plan(null,
                        new PositionController.Placement(new RelativeMotion(request), desired), reduced);
            } catch (ReflectiveOperationException | RuntimeException stale) {
                return unchanged;
            }
        }

        private RegisteredComponentAdapter.Plan plan(FocusController.Request request, int index, String key,
                boolean track, View root) {
            boolean reduced = !ValueAnimator.areAnimatorsEnabled();
            try {
                Object layout = readLayout.invoke(state);
                Object nativeItem = item(layout, index, key);
                if (nativeItem == null) return new RegisteredComponentAdapter.Plan(null, null, reduced);
                int start = (Integer) readStart.invoke(layout), end = (Integer) readEnd.invoke(layout);
                int offset = (Integer) itemOffset.invoke(nativeItem), size = (Integer) itemSize.invoke(nativeItem);
                if (end <= start || size < 0) return new RegisteredComponentAdapter.Plan(null, null, reduced);
                PositionPlanner.Span target = new PositionPlanner.Span(offset, offset + size);
                double range = Math.max(end - start, size);
                PositionPlanner.AxisSnapshot axis = new PositionPlanner.AxisSnapshot(
                        new PositionPlanner.Span(start, end), -range, range, 0);
                double desired;
                if (track) {
                    desired = PositionPlanner.rowBottom(axis, target, target,
                            root.getResources().getDimensionPixelSize(0x7f07012d));
                } else {
                    desired = PositionPlanner.ensureVisible(axis, target);
                }
                PositionController.Placement vertical = new PositionController.Placement(
                        new RelativeMotion(request), desired);
                return new RegisteredComponentAdapter.Plan(null, vertical, reduced);
            } catch (ReflectiveOperationException | RuntimeException stale) {
                return new RegisteredComponentAdapter.Plan(null, null, reduced);
            }
        }

        private final class RelativeMotion implements PositionController.ScrollAxis {
            private final FocusController.Request request;
            private final DoubleSupplier remaining;
            private double consumed;
            RelativeMotion(FocusController.Request request) { this(request, null); }
            RelativeMotion(FocusController.Request request, DoubleSupplier remaining) {
                this.request = request;
                this.remaining = remaining;
            }
            @Override public double currentOffset() { return consumed; }
            @Override public void moveTo(double offset) {
                if (request.isCancelled()) return;
                double delta = offset - consumed;
                if (remaining != null) {
                    // The native end can enter the viewport during an in-flight RowBottom animation.
                    double allowed = remaining.getAsDouble();
                    delta = delta >= 0 ? Math.max(0, Math.min(delta, allowed)) : Math.min(0, Math.max(delta, allowed));
                }
                if (delta == 0) return;
                try { consumed += (Float) consumePixels.invoke(state, (float) delta); }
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
        final Object shelfModel;
        final Object requester, focusCallback, positionCallback;
        final FocusStyle.Role visualRole;
        final ComposeFocusDrawing drawing;
        WeakReference<Object> coordinates = new WeakReference<>(null);
        Object action;
        NativeComposeControl control;
        boolean enabled, focused;
        Entry(ArtistContentOwner owner, Key key, Object action, boolean enabled, Object shelfModel)
                throws ReflectiveOperationException {
            this.owner = owner;
            this.key = key;
            this.shelfModel = shelfModel;
            this.action = action;
            this.enabled = enabled;
            visualRole = owner.visualRole(key);
            Target target = owner.shelves.target(key);
            boolean shelfHeading = key.equals(owner.titleKey()) || target != null && target.innerIndex < 0;
            if (api.drawing == null) drawing = null;
            else if (shelfHeading) {
                drawing = api.drawing.createLink(owner.root, true, () -> current() && isPlaced(), () -> focused);
            } else {
                drawing = api.drawing.create(visualRole, () -> current() && isPlaced(), () -> focused);
            }
            requester = api.requester.getConstructor().newInstance();
            focusCallback = Proxy.newProxyInstance(api.event.getClassLoader(), new Class<?>[]{api.event},
                    (proxy, method, args) -> {
                        if (!"invoke".equals(method.getName())) return objectMethod(proxy, method, args);
                        focused = owner.lifetime.attached() && (args[0] == api.active || args[0] == api.captured);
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
            if ("d".equals(method.getName()) && !owner.lifetime.closed()) {
                Entry previous = owner.live.put(key, this);
                if (previous != null && previous != this) previous.dispose();
            } else if ("e".equals(method.getName()) || "f".equals(method.getName())) {
                owner.live.remove(key, this);
                dispose();
            }
            if (!owner.lifetime.closed()) owner.reconcileLater();
            return null;
        }
        void bind() {
            if (control != null) return;
            control = new NativeComposeControl(owner.adapter, key, owner.route, SCOPE,
                    () -> current() && isPlaced(), this::activate,
                    new PinnedComposeRequester(requester));
            if (drawing != null) control.bindPresentation(owner.presentation.group, visualRole, drawing);
            if (focused) control.onFocusChanged(true);
        }
        void dispose() {
            if (control != null) control.close();
            control = null;
        }
        boolean current() {
            if (owner.lifetime.closed() || !enabled || owner.live.get(key) != this) return false;
            if (shelfModel == null) return true;
            Target target = owner.shelves.target(key);
            return target != null && target.shelf.renderer == shelfModel
                    && (target.page() < 0 || target.shelf.pager != null);
        }
        boolean activate() {
            if (!focused || !isPlaced() || !current()) return false;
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
        final ComposeFocusDrawing.Api drawing;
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
            drawing = ComposeFocusDrawing.Api.optional(loader, unit);
        }
    }
}
