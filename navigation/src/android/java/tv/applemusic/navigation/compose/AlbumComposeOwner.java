package tv.applemusic.navigation.compose;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.RectF;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.compose.AlbumRelatedShelves.Target;
import tv.applemusic.navigation.detail.AlbumLazyTrackSlots;
import tv.applemusic.navigation.detail.AlbumLazyTrackSlots.LoadedTrack;
import tv.applemusic.navigation.detail.DetailNavigation;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PagerShelfPosition;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.visual.FocusStyle;

/** Original Compose album header and Paging tracks scoped to the actual album View. */
public final class AlbumComposeOwner implements View.OnAttachStateChangeListener {
    private static final String TAG = "TVAlbumCompose";
    private static final String SCOPE = "album";
    private static final String FRAGMENT = "com.apple.android.music.collection2.fragment.AlbumPageFragment";
    private static final String TRACK_OPTIONS_ACTION = "com.apple.android.music.collection.mediaapi.fragment.P0";
    private static final String HEADER_KEY = "header";
    private static final String FULL_ALBUM_KEY = "show_complete_album";
    private static final int TRACK_GAP = 0x7f07012d;
    private static final int SHELF_GAP = 0x7f070130;
    private static final int REMEMBER = 0x72544217;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<View, AlbumComposeOwner> OWNERS = new IdentityHashMap<>();
    private static final Map<Object, RouteState> ROUTES = new WeakHashMap<>();
    private static final List<Tag> TAGS = new ArrayList<>();
    private static int nextRoute;
    private static Api api;
    private static AlbumFooterIndication footerIndication;

    private enum Role {
        ARTIST("a"), NOTES("b"), SHUFFLE("d"), PLAY("c"), ACTION("e");
        final String field;
        Role(String field) { this.field = field; }
    }

    private final Activity activity;
    private final View root;
    private final WindowRouteCoordinator regions;
    private final RegisteredComponentAdapter adapter;
    private final ComposeFocusDrawing.WindowPresentation presentation;
    private final ComposeMediaStack mediaStack = new ComposeMediaStack();
    private final IndexedContainer indexed;
    private final Map<Key, Entry> entries = new LinkedHashMap<>();
    private final EnumSet<Role> headerRoles = EnumSet.noneOf(Role.class);
    private final Set<Object> disabledTracks = Collections.newSetFromMap(new IdentityHashMap<>());
    private final String route;
    private final RouteState routeState;
    private final AlbumRelatedShelves related;
    private final Runnable update = this::publish;
    private Map<Key, Integer> published = Collections.emptyMap();
    private LazyState lazy;
    private Object trackFlow, trackEvents, nativeBuilder;
    private AlbumLazyTrackSlots trackSlots;
    private Map<Key, Object> trackModels = Collections.emptyMap();
    private int headerIndex = -1, fullAlbumIndex = -1, pagingEnd, totalItems;
    private boolean publishedNativeDown;
    private boolean unownedFooter;
    private Key publishedEntry, lastTrackKey, measuredTailTrack;
    private WeakReference<Object> footerAction = new WeakReference<>(null);
    private Object footerEvents;
    private WindowRouteCoordinator.Handle handle;
    private boolean requestedEntry, closed;
    private FocusController.Request shelfRequest;
    private boolean pagerRevealed;

    /** Capture the native B7.c source before its separately composed subtitle and notes. */
    public static void header(Object model) {
        try {
            AlbumComposeOwner owner = findOwner(model);
            if (owner != null) {
                trackTag(field(model, Role.ARTIST.field), owner, Role.ARTIST);
                trackTag(field(model, Role.NOTES.field), owner, Role.NOTES);
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned album source unavailable", stale);
        }
    }

    public static Object shuffle(Object modifier, Object model, Object composer) {
        return decorateButton(modifier, model, composer, Role.SHUFFLE);
    }

    public static Object play(Object modifier, Object model, Object composer) {
        return decorateButton(modifier, model, composer, Role.PLAY);
    }

    public static Object action(Object modifier, Object model, Object composer) {
        return decorateButton(modifier, model, composer, Role.ACTION);
    }

    /** The real AlbumPageFragment passes its state, track flow and row event callback together. */
    public static void attachState(Object fragment, Object state, Object flow, Object events) {
        try {
            AlbumComposeOwner owner = ownerFor(fragment);
            if (owner == null || state == null || flow == null || events == null) return;
            if (owner.lazy != null && owner.lazy.state == state && owner.trackFlow == flow
                    && owner.trackEvents == events) return;
            owner.lazy = new LazyState(owner, state);
            owner.measuredTailTrack = null;
            owner.trackFlow = flow;
            owner.trackEvents = events;
            owner.nativeBuilder = null;
            owner.headerIndex = -1;
            owner.fullAlbumIndex = -1;
            owner.footerAction.clear();
            owner.footerEvents = null;
            owner.pagingEnd = owner.totalItems = 0;
            owner.unownedFooter = false;
            owner.trackSlots = null;
            owner.trackModels = Collections.emptyMap();
            owner.disabledTracks.clear();
            owner.related.clear();
            owner.schedule();
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned album list state unavailable", stale);
        }
    }

    /** Read the actual Paging snapshot and key factory without accessing or loading an item. */
    public static void declareTracks(Object renderer, Object builder, Object keyFactory, int count) {
        if (!type(renderer, "y7.p") || !type(builder, "U.o") || !type(keyFactory, "U4.b")
                || Looper.myLooper() != Looper.getMainLooper()) return;
        AlbumComposeOwner owner = null;
        try {
            Object paging = field(renderer, "b");
            owner = trackOwner(field(paging, "a"), field(renderer, "x"));
            if (owner == null || field(keyFactory, "b") != paging) return;
            Object originalFactory = field(keyFactory, "a");
            Object snapshotState = field(paging, "d");
            ClassLoader loader = paging.getClass().getClassLoader();
            Object snapshot = Class.forName("z0.A1", false, loader).getMethod("getValue").invoke(snapshotState);
            if (!type(snapshot, "T4.B")) throw new IllegalArgumentException("Unexpected Paging snapshot");
            List<?> loaded = (List<?>) field(snapshot, "c");
            int leading = (Integer) field(snapshot, "a"), trailing = (Integer) field(snapshot, "b");
            if (leading < 0 || trailing < 0 || leading + (long) loaded.size() + trailing != count) {
                throw new IllegalArgumentException("Paging count does not match the original declaration");
            }
            List<?> headers = (List<?>) field(renderer, "a");
            int first = declaredCount(builder);
            if (first != headers.size()) throw new IllegalArgumentException("Unexpected album header interval");
            int header = -1;
            for (int index = 0; index < headers.size(); index++) {
                Object pair = headers.get(index);
                if (HEADER_KEY.equals(pair.getClass().getMethod("component1").invoke(pair))) header = index;
            }
            Method nativeKey = originalFactory.getClass().getMethod("invoke", Object.class);
            List<LoadedTrack> tracks = new ArrayList<>();
            Map<Key, Object> models = new LinkedHashMap<>();
            Object finalTrackModel = null;
            for (int index = 0; index < loaded.size(); index++) {
                Object item = loaded.get(index);
                if (!type(item, "D7.p$b")) continue;
                Object model = field(item, "a");
                finalTrackModel = model;
                Object key = nativeKey.invoke(originalFactory, item);
                if (!(key instanceof String)) continue;
                tracks.add(new LoadedTrack(leading + index, (String) key, model));
                models.put(new Key(owner.trackGroup(), (String) key), model);
            }
            AlbumLazyTrackSlots slots = new AlbumLazyTrackSlots(owner.trackGroup(), first, tracks);
            owner.trackSlots = slots;
            // Paging placeholders after this loaded window cannot certify the physical end.
            owner.measuredTailTrack = trailing == 0 ? slots.keyFor(finalTrackModel) : null;
            owner.trackModels = models;
            owner.disabledTracks.removeIf(model -> slots.keyFor(model) == null);
            owner.nativeBuilder = builder;
            owner.headerIndex = header;
            owner.pagingEnd = owner.totalItems = first + count;
            Object footer = field(renderer, "c");
            owner.unownedFooter = footerHasActions(footer);
            owner.fullAlbumIndex = field(renderer, "d") == null ? -1 : owner.totalItems + (footer == null ? 0 : 1);
            owner.schedule();
        } catch (ReflectiveOperationException | RuntimeException stale) {
            if (owner != null) owner.clearTrackDeclaration();
            Log.w(TAG, "Pinned album Paging declaration unavailable", stale);
        }
    }

    /** Exchange only the modifier of the original enabled combined-clickable. */
    public static Object track(Object modifier, Object model, Object events, Object mode, Object composer) {
        if (!type(mode, "y7.O") || events == null || Looper.myLooper() != Looper.getMainLooper()) return modifier;
        try {
            for (AlbumComposeOwner owner : OWNERS.values()) {
                if (owner.trackEvents != events || owner.trackSlots == null || owner.closed) continue;
                Key key = owner.trackSlots.keyFor(model);
                if (key == null) continue;
                if (!Boolean.TRUE.equals(field(mode, "c"))) {
                    if (owner.disabledTracks.add(model)) owner.schedule();
                    return modifier;
                }
                if (owner.disabledTracks.remove(model)) owner.schedule();
                return decorate(modifier, owner, key, null, model, composer);
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned original album track preserved", stale);
        }
        return modifier;
    }

    /** Binds the original overflow control only for its matching album event and Paging row. */
    public static Object trackOptions(Object modifier, Object source, Object click, Object composer) {
        if (!type(source, TRACK_OPTIONS_ACTION) || !type(click, "I.p0")
                || Looper.myLooper() != Looper.getMainLooper()) return modifier;
        try {
            if ((Integer) field(source, "a") != 4 || (Integer) field(click, "a") != 2
                    || field(click, "b") != source) return modifier;
            Object events = field(source, "b"), model = field(source, "c");
            for (AlbumComposeOwner owner : OWNERS.values()) {
                if (owner.closed || owner.trackEvents != events || owner.trackSlots == null) continue;
                Key row = owner.trackSlots.keyFor(model);
                if (row != null) return decorate(modifier, owner, owner.trackSlots.optionsFor(row), click, model, composer);
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Original album track options preserved", stale);
        }
        return modifier;
    }

    public static void completeList(Object builder) {
        if (Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            for (AlbumComposeOwner owner : OWNERS.values()) {
                if (owner.nativeBuilder == builder && !owner.closed) {
                    owner.totalItems = declaredCount(builder);
                    owner.related.complete(owner.totalItems);
                    owner.schedule();
                    return;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned album footer declarations unavailable", stale);
        }
    }

    public static void declareRelated(Object callback, Object builder) {
        if (!type(callback, "O.d0") || Looper.myLooper() != Looper.getMainLooper()) return;
        AlbumComposeOwner owner = null;
        try {
            if ((Integer) field(callback, "a") != 2) return;
            owner = ownerFor(field(callback, "c"));
            if (owner == null || owner.nativeBuilder != builder) return;
            if (owner.unownedFooter) {
                owner.related.clear();
                return;
            }
            owner.related.declare((List<?>) field(callback, "b"), declaredCount(builder));
        } catch (ReflectiveOperationException | RuntimeException stale) {
            if (owner != null) owner.related.clear();
            Log.w(TAG, "Pinned album related declarations unavailable", stale);
        }
    }

    /** Capture the exact state that K4 has supplied to its original horizontal pager. */
    public static void relatedPager(Object renderer) {
        if (!type(renderer, "Rb.I4") || Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            AlbumComposeOwner owner = relatedCardOwner(field(renderer, "j"));
            if (owner != null && owner.related.bindPager((List<?>) field(renderer, "f"),
                    field(renderer, "b"), (Integer) field(renderer, "g"))) owner.schedule();
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Pinned album pager unavailable", stale);
        }
    }

    public static Object relatedHeading(Object modifier, Object source, Object nativeClick, Object composer) {
        if (!type(source, "b9.f") || Looper.myLooper() != Looper.getMainLooper()) return modifier;
        try {
            if (!type(nativeClick, "N5.P") || field(nativeClick, "b") != source
                    || (Integer) field(source, "a") != 3) return modifier;
            Object action = field(source, "b");
            if (!type(action, "Rb.i5") || (Integer) field(action, "a") != 2) return modifier;
            AlbumComposeOwner owner = ownerFor(field(action, "b"));
            Target target = owner == null ? null : owner.related.heading(field(source, "c"));
            return target == null ? modifier
                    : decorate(modifier, owner, target.key, nativeClick, target.shelf.model, composer);
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Original related album title preserved", stale);
            return modifier;
        }
    }

    public static Object relatedCard(Object modifier, Object nativeClick, Object composer) {
        if (!type(nativeClick, "r7.b") || Looper.myLooper() != Looper.getMainLooper()) return modifier;
        try {
            AlbumComposeOwner owner = relatedCardOwner(field(nativeClick, "a"));
            Target target = owner == null ? null : owner.related.card((List<?>) field(nativeClick, "c"),
                    (Integer) field(nativeClick, "b"));
            return target == null ? modifier : decorate(modifier, owner, target.key, null, target.shelf.model, composer);
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Original related album card preserved", stale);
            return modifier;
        }
    }

    private static AlbumComposeOwner relatedCardOwner(Object action) throws ReflectiveOperationException {
        return type(action, "com.apple.android.music.collection2.fragment.m") ? ownerFor(field(action, "a")) : null;
    }

    private static boolean footerHasActions(Object footer) throws ReflectiveOperationException {
        if (footer == null) return false;
        if (!type(footer, "H0.h")) return true;
        Object content = field(footer, "c");
        if (!type(content, FRAGMENT + "$c")) return true;
        Object model = field(content, "c");
        if (!type(model, "A7.a$a")) return true;
        List<?> credits = (List<?>) field(model, "f");
        return credits != null && !credits.isEmpty();
    }

    /** The optional original album-expansion row is declared independently of the tracks. */
    public static Object fullAlbum(Object modifier, Object fragment, Object action, Object composer) {
        try {
            AlbumComposeOwner owner = ownerFor(fragment);
            if (owner != null && action != null && !owner.unownedFooter && owner.fullAlbumIndex >= 0) {
                if (action != owner.footerAction.get()) {
                    owner.footerAction = new WeakReference<>(action);
                    owner.footerEvents = null;
                }
                return decorate(modifier, owner, owner.fullAlbumKey(), action, null, composer);
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Original full album link preserved", stale);
        }
        return modifier;
    }

    /** Called only after u7.f has built the original full-width clickable with its native callback. */
    public static Object fullAlbumClick(Object stock, Object base, Object palette, Object action) {
        if (Looper.myLooper() != Looper.getMainLooper() || action == null) return stock;
        AlbumComposeOwner match = null;
        for (AlbumComposeOwner owner : OWNERS.values()) {
            if (owner.closed || owner.unownedFooter || owner.fullAlbumIndex < 0 || owner.footerAction.get() != action) continue;
            if (match != null) return stock;
            match = owner;
        }
        if (match == null) return stock;
        try {
            if (footerIndication == null) footerIndication = new AlbumFooterIndication(action.getClass().getClassLoader());
            if (match.footerEvents == null) match.footerEvents = footerIndication.newSource();
            return footerIndication.click(base, palette, action, match.footerEvents);
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Original album footer indication preserved", stale);
            return stock;
        }
    }

    private void clearTrackDeclaration() {
        trackSlots = null;
        measuredTailTrack = null;
        trackModels = Collections.emptyMap();
        nativeBuilder = null;
        fullAlbumIndex = -1;
        footerAction.clear();
        footerEvents = null;
        disabledTracks.clear();
        related.clear();
        schedule();
    }

    private static AlbumComposeOwner trackOwner(Object flow, Object events) {
        for (AlbumComposeOwner owner : OWNERS.values()) {
            if (!owner.closed && owner.trackFlow == flow && owner.trackEvents == events) return owner;
        }
        return null;
    }

    private static int declaredCount(Object builder) throws ReflectiveOperationException {
        return (Integer) field(field(builder, "a"), "b");
    }

    private static boolean type(Object value, String name) {
        return value != null && name.equals(value.getClass().getName());
    }

    public static Object link(Object modifier, Object originalAction, Object composer) {
        if (originalAction != null && Looper.myLooper() == Looper.getMainLooper()) {
            for (Iterator<Tag> iterator = TAGS.iterator(); iterator.hasNext();) {
                Tag tagged = iterator.next();
                Object source = tagged.action.get();
                if (source == null || tagged.owner.closed) iterator.remove();
                else if (source == originalAction) {
                    return decorate(modifier, tagged.owner, tagged.owner.key(tagged.role), originalAction, null, composer);
                }
            }
        }
        return modifier;
    }

    private static void trackTag(Object action, AlbumComposeOwner owner, Role role) {
        if (action == null) return;
        TAGS.removeIf(tag -> tag.action.get() == null || tag.owner.closed
                || tag.owner == owner && tag.role == role);
        TAGS.add(new Tag(action, owner, role));
    }

    private static Object decorateButton(Object modifier, Object model, Object composer, Role role) {
        try {
            AlbumComposeOwner owner = findOwner(model);
            Object action = owner == null ? null : field(model, role.field);
            return action == null ? modifier : decorate(modifier, owner, owner.key(role), action, null, composer);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Pinned album button unavailable", failure);
            return modifier;
        }
    }

    private static AlbumComposeOwner findOwner(Object model) throws ReflectiveOperationException {
        if (model == null || !"B7.c".equals(model.getClass().getName())
                || Looper.myLooper() != Looper.getMainLooper()) return null;
        return ownerFor(field(field(model, "b"), "b"));
    }

    private static AlbumComposeOwner ownerFor(Object fragment) throws ReflectiveOperationException {
        if (!type(fragment, FRAGMENT) || Looper.myLooper() != Looper.getMainLooper()
                || Boolean.TRUE.equals(fragment.getClass().getMethod("isAddMusicMode").invoke(fragment))) return null;
        Activity activity = (Activity) fragment.getClass().getMethod("getActivity").invoke(fragment);
        View root = (View) fragment.getClass().getMethod("getView").invoke(fragment);
        if (activity == null || root == null || !"com.apple.android.music.common.MainActivity".equals(activity.getClass().getName())
                || (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                        != Configuration.UI_MODE_TYPE_TELEVISION) return null;
        AccessibilityManager accessibility = (AccessibilityManager)
                activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (accessibility != null && accessibility.isTouchExplorationEnabled()) return null;
        return OWNERS.computeIfAbsent(root, view -> new AlbumComposeOwner(activity, view,
                ROUTES.computeIfAbsent(fragment, key -> new RouteState("compose-album/" + ++nextRoute))));
    }

    private static Object field(Object object, String name) throws ReflectiveOperationException {
        return object.getClass().getField(name).get(object);
    }

    private static Object decorate(Object modifier, AlbumComposeOwner owner, Key key, Object action,
            Object trackModel, Object composer) {
        if (owner.closed || composer == null || modifier == null) return modifier;
        try {
            if (api == null) api = new Api(composer.getClass().getClassLoader());
            if (action != null && !api.action.isInstance(action)) return modifier;
            api.start.invoke(composer, REMEMBER);
            try {
                Object previous = api.read.invoke(composer);
                InvocationHandler handler = previous != null && Proxy.isProxyClass(previous.getClass())
                        ? Proxy.getInvocationHandler(previous) : null;
                Entry entry = handler instanceof Entry ? (Entry) handler : null;
                if (entry == null || entry.owner != owner || !entry.key.equals(key) || entry.trackModel != trackModel) {
                    entry = new Entry(owner, key, action, trackModel);
                    api.write.invoke(composer, Proxy.newProxyInstance(api.observer.getClassLoader(),
                            new Class<?>[]{api.observer}, entry));
                } else {
                    entry.action = action;
                }
                Object requested = api.requestModifier.invoke(null, modifier, entry.requester);
                Object focused = api.focusModifier.invoke(null, requested, entry.focusCallback);
                Object positioned = api.placeModifier.invoke(null, focused, entry.positionCallback);
                return entry.drawing == null ? positioned : entry.drawing.modifier(positioned);
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            Log.w(TAG, "Original album compose modifier preserved", stale);
            return modifier;
        }
    }

    private AlbumComposeOwner(Activity activity, View root, RouteState routeState) {
        this.activity = activity;
        this.root = root;
        presentation = new ComposeFocusDrawing.WindowPresentation(root, this::schedule);
        this.routeState = routeState;
        route = routeState.route;
        related = new AlbumRelatedShelves(route);
        AndroidWindowNavigation window = AndroidWindowNavigation.forActivity(activity);
        regions = window.session().regions();
        adapter = new RegisteredComponentAdapter(window.session().focus(), new PositionController());
        indexed = new IndexedContainer(new IndexedContainer.NativeLayout() {
            @Override public void realizeIndex(int index, FocusController.Request request) {
                if (lazy == null) throw new IndexedContainer.NativeUnavailable();
                Target target = related.targets().get(request.target.key);
                if (target == null) {
                    // Header children share one native item. A remembered Play may still be
                    // waiting for placement; snapping its already mounted header moves the artwork.
                    if (!lazy.itemIsPlaced(index, nativeLayoutKey(request.target.key))) lazy.reveal(index);
                } else {
                    shelfRequest = request;
                    pagerRevealed = false;
                    if (!lazy.itemIsPlaced(index, target.shelf.nativeKey)) lazy.reveal(index);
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
                if (index == null || lazy == null || request.isCancelled()) return;
                Target target = related.targets().get(request.target.key);
                if (target != null) {
                    ready.accept(positionShelf(request, target, activity));
                    return;
                }
                String nativeKey = nativeLayoutKey(request.target.key);
                if (index == headerIndex && HEADER_KEY.equals(nativeKey) || fullAlbumKey().equals(request.target.key)
                        || DetailNavigation.keepTrackFooterPosition(request.source, request.target.key, lastTrackKey, fullAlbumKey())) {
                    Entry entry = entries.get(request.target.key);
                    ready.accept(lazy.planControl(request, entry, activity, root));
                } else {
                    ready.accept(lazy.planRow(request, index, nativeKey, root));
                }
            }
            @Override public void cancel(FocusController.Request request) {
                if (shelfRequest == request) shelfRequest = null;
            }
            @Override public int offset() { return lazy == null ? 0 : lazy.firstIndex(); }
        });
        adapter.registerContainer(route, indexed);
        root.addOnAttachStateChangeListener(this);
        if (root.isAttachedToWindow()) presentation.observe();
    }

    private FocusStyle.Role visualRole(Key key) {
        if (key.equals(key(Role.PLAY))) return FocusStyle.Role.PRIMARY_FILLED;
        if (trackGroup().equals(key.group)) return FocusStyle.Role.MEDIA;
        Target target = related.targets().get(key);
        if (target != null) return target.card() ? FocusStyle.Role.MEDIA : FocusStyle.Role.LINK;
        if (key.equals(key(Role.ARTIST)) || key.equals(key(Role.NOTES)) || fullAlbumKey().equals(key)) {
            return FocusStyle.Role.LINK;
        }
        return FocusStyle.Role.ACTION;
    }

    private Key key(Role role) {
        String group = role == Role.ARTIST || role == Role.NOTES ? role.name() : "actions";
        return new Key(route + "/" + group, role.name());
    }

    private String trackGroup() { return route + "/tracks"; }
    private Key fullAlbumKey() { return new Key(route + "/full-album", FULL_ALBUM_KEY); }

    private String nativeLayoutKey(Key key) {
        Target target = related.targets().get(key);
        if (target != null) return target.shelf.nativeKey;
        Key row = trackSlots == null ? null : trackSlots.rowFor(key);
        return row != null ? row.item : fullAlbumKey().equals(key) ? FULL_ALBUM_KEY : HEADER_KEY;
    }

    private void updateMediaStack() {
        Key key = adapter.nativeFocusedKey();
        Entry entry = entries.get(key);
        if (entry == null || entry.visualRole != FocusStyle.Role.MEDIA || !entry.focused || !entry.current()
                || lazy == null || !regions.ownsInput(handle)) {
            mediaStack.clear();
            return;
        }
        Target target = related.targets().get(key);
        boolean paged = target != null && target.card();
        Object boundary = paged ? (target.shelf.pager == null ? null : target.shelf.pager.state) : lazy.state;
        List<Object> peers = new ArrayList<>();
        for (Entry peer : entries.values()) {
            if (peer != entry && peer.visualRole == FocusStyle.Role.MEDIA && key.group.equals(peer.key.group)
                    && peer.current() && peer.placed()) peers.add(peer.coordinates.get());
        }
        Object coordinates = entry.coordinates.get();
        mediaStack.update(root, boundary, paged, coordinates, peers, () -> entry.control != null
                && entry.focused && entry.current() && entry.coordinates.get() == coordinates
                && regions.ownsInput(handle) && key.equals(adapter.nativeFocusedKey()));
    }

    private void revealShelfCard() {
        if (shelfRequest == null || shelfRequest.isCancelled() || pagerRevealed || lazy == null) return;
        Target target = related.targets().get(shelfRequest.target.key);
        if (target == null || !target.card() || target.shelf.pager == null
                || !lazy.itemIsPlaced(target.shelf.outerIndex, target.shelf.nativeKey)) return;
        pagerRevealed = true;
        try {
            target.shelf.pager.snap(target.cardIndex);
        } catch (ReflectiveOperationException | RuntimeException stale) {
            indexed.unavailable(shelfRequest);
            shelfRequest = null;
        }
    }

    private RegisteredComponentAdapter.Plan positionShelf(FocusController.Request request, Target target, Activity activity) {
        if (shelfRequest == request) shelfRequest = null;
        Target source = related.targets().get(request.source);
        boolean sameShelf = source != null && target.shelf.group.equals(source.shelf.group);
        if (target.card() && target.shelf.pager != null) {
            try { target.shelf.pager.align(target.cardIndex); }
            catch (ReflectiveOperationException | RuntimeException stale) { /* The original pager is leaving. */ }
        }
        boolean reduced = !ValueAnimator.areAnimatorsEnabled();
        RegisteredComponentAdapter.Plan unchanged = new RegisteredComponentAdapter.Plan(null, null, reduced);
        if (PagerShelfPosition.horizontalWithinShelf(sameShelf, request.direction)) return unchanged;
        Entry entry = entries.get(target.key);
        if (entry == null || !entry.current() || !entry.focused) return unchanged;
        try {
            Object pager = target.shelf.pager == null ? null : target.shelf.pager.state;
            double delta = ComposePagerBounds.scrollDelta(activity, root, lazy.state, pager, entry.coordinates.get(),
                    target.card(), sameShelf || request.restoreFrame != null,
                    root.getResources().getDimensionPixelSize(SHELF_GAP));
            if (delta == 0) return unchanged;
            return new RegisteredComponentAdapter.Plan(null, new PositionController.Placement(
                    lazy.new RelativeMotion(request), delta), reduced);
        } catch (ReflectiveOperationException | RuntimeException stale) {
            return unchanged;
        }
    }

    private void schedule() {
        if (!closed) {
            MAIN.removeCallbacks(update);
            MAIN.post(update);
        }
    }

    private void publish() {
        if (closed) return;
        try {
            if (!root.isShown() || lazy == null || nativeBuilder == null) {
                clearPublication();
                return;
            }
            if (headerIndex >= 0 && lazy.itemIsPlaced(headerIndex, HEADER_KEY)) {
                headerRoles.clear();
                for (Role role : Role.values()) {
                    Entry entry = entries.get(key(role));
                    // The original Play renderer has already remembered this native action.
                    // Keep its logical slot until it leaves composition, including first placement.
                    if (entry != null && (role == Role.PLAY || entry.placed())) headerRoles.add(role);
                }
            }
            Map<Key, Integer> indices = new LinkedHashMap<>();
            if (headerIndex >= 0) for (Role role : headerRoles) indices.put(key(role), headerIndex);
            if (trackSlots != null) trackSlots.indices().forEach((key, index) -> {
                if (disabledTracks.contains(trackModels.get(key))) return;
                indices.put(key, index);
                Key optionKey = trackSlots.optionsFor(key);
                Entry option = entries.get(optionKey);
                if (option != null && option.current() && option.placed()) indices.put(optionKey, index);
            });
            if (!unownedFooter && fullAlbumIndex >= 0 && fullAlbumIndex < totalItems) indices.put(fullAlbumKey(), fullAlbumIndex);
            related.targets().forEach((key, target) -> indices.put(key, target.shelf.outerIndex));
            if (indices.isEmpty()) {
                clearPublication();
                return;
            }
            boolean nativeDown = totalItems > Math.max(pagingEnd, Collections.max(indices.values()) + 1);
            if (!indices.equals(published) || nativeDown != publishedNativeDown || !regions.isRegistered(handle)) {
                publishModel(indices, nativeDown);
            } else {
                bindCurrent();
            }
            Entry first = entries.get(publishedEntry);
            NavigationHistory.Frame restore = routeState.frame;
            boolean canRestore = restore != null && restore.focus != null && indices.containsKey(restore.focus.key);
            if (!requestedEntry && (canRestore || headerRoles.contains(Role.PLAY) && first != null && first.control != null)) {
                requestedEntry = regions.requestEntry(handle, canRestore ? restore : null);
            }
            Key focused = adapter.nativeFocusedKey();
            if (focused == null) regions.reconcile();
            else {
                regions.focused(handle, focused);
                remember(focused);
            }
        } catch (RuntimeException stale) {
            clearPublication();
            Log.w(TAG, "Could not publish pinned album controls", stale);
        } finally {
            presentation.refresh(regions.ownsInput(handle));
            updateMediaStack();
        }
    }

    private void clearPublication() {
        mediaStack.clear();
        regions.remove(handle);
        handle = null;
        published = Collections.emptyMap();
        publishedEntry = null;
        shelfRequest = null;
        for (Entry entry : entries.values()) entry.close();
    }

    private void remember(Key nativeFocus) {
        if (!requestedEntry || nativeFocus == null || !published.containsKey(nativeFocus) || !regions.ownsInput(handle)) return;
        NavigationHistory.Frame frame = regions.capture();
        if (frame != null && route.equals(frame.route) && frame.focus != null && nativeFocus.equals(frame.focus.key)) {
            routeState.frame = frame;
        }
    }

    private void bindCurrent() {
        for (Entry entry : new ArrayList<>(entries.values())) {
            Integer index = published.get(entry.key);
            String nativeKey = nativeLayoutKey(entry.key);
            if (index == null || !entry.placed() || !entry.current() || !lazy.itemIsPlaced(index, nativeKey)) {
                entry.close();
                continue;
            }
            entry.bind();
            indexed.onItemBound(entry.key, index);
        }
        revealShelfCard();
    }

    private void publishModel(Map<Key, Integer> indices, boolean nativeDown) {
        Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
        indices.forEach((key, index) -> slots.put(key, new RegisteredComponentAdapter.Slot(route, index)));
        List<Node> actions = new ArrayList<>();
        List<DetailNavigation.Track> tracks = new ArrayList<>();
        Set<Key> nativeOK = new LinkedHashSet<>();
        Node artist = null, notes = null;
        for (Role role : headerRoles) {
            Key key = key(role);
            if (!indices.containsKey(key)) continue;
            Node node = new Node(key, role.name(), true);
            if (role == Role.ARTIST) artist = node;
            else if (role == Role.NOTES) notes = node;
            else actions.add(node);
        }
        for (Key key : indices.keySet()) {
            if (!trackGroup().equals(key.group)) continue;
            nativeOK.add(key);
            Key optionsKey = trackSlots.optionsFor(key);
            Node options = indices.containsKey(optionsKey) ? new Node(optionsKey, "OPTION", true) : null;
            tracks.add(new DetailNavigation.Track(new Node(key, "MEDIA", true), options));
        }
        NavigationGraph.Builder builder = new NavigationGraph.Builder(route, SCOPE);
        DetailNavigation.Header header = new DetailNavigation.Header(artist, notes, actions,
                indices.containsKey(key(Role.PLAY)) ? key(Role.PLAY) : null);
        lastTrackKey = tracks.isEmpty() ? null : tracks.get(tracks.size() - 1).row.key;
        Key fullAlbum = fullAlbumKey();
        Node more = indices.containsKey(fullAlbum) ? new Node(fullAlbum, "LINK", true) : null;
        related.targets().forEach((key, target) -> { if (target.card()) nativeOK.add(key); });
        DetailNavigation.register(builder, header, tracks, more, related.blocks(), null, null, null);
        NavigationGraph graph = builder.build();
        Key entry = graph.entry(group -> null).key;
        List<Key> top = new ArrayList<>();
        Set<String> groups = new LinkedHashSet<>();
        Set<String> heldDown = new LinkedHashSet<>();
        Map<Key, List<Direction>> nativeDirections = new LinkedHashMap<>();
        for (Key key : slots.keySet()) {
            groups.add(key.group);
            if (graph.move(key, Direction.UP, false, group -> null) == null) top.add(key);
            if (nativeDown && graph.move(key, Direction.DOWN, false, group -> null) == null) {
                nativeDirections.put(key, Collections.singletonList(Direction.DOWN));
            }
        }
        heldDown.addAll(groups);
        nativeDirections.keySet().forEach(key -> heldDown.remove(key.group));
        published = indices;
        publishedEntry = entry;
        publishedNativeDown = nativeDown;
        adapter.setModel(slots);
        bindCurrent();
        WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(top, groups,
                Collections.emptySet(), heldDown, null, nativeOK, nativeDirections);
        if (regions.isRegistered(handle)) regions.updateContent(handle, graph, entry, exits);
        else handle = regions.registerContent(graph, adapter, entry, exits);
    }

    @Override public void onViewAttachedToWindow(View view) {
        presentation.observe();
        schedule();
    }

    @Override public void onViewDetachedFromWindow(View view) {
        remember(adapter.nativeFocusedKey());
        closed = true;
        MAIN.removeCallbacks(update);
        regions.remove(handle);
        for (Entry entry : entries.values()) entry.close();
        entries.clear();
        TAGS.removeIf(tag -> tag.owner == this);
        OWNERS.remove(root, this);
        mediaStack.clear();
        presentation.close();
        root.removeOnAttachStateChangeListener(this);
    }

    private static final class RouteState {
        final String route;
        NavigationHistory.Frame frame;
        RouteState(String route) { this.route = route; }
    }

    private static final class Tag {
        final WeakReference<Object> action;
        final AlbumComposeOwner owner;
        final Role role;
        Tag(Object action, AlbumComposeOwner owner, Role role) {
            this.action = new WeakReference<>(action);
            this.owner = owner;
            this.role = role;
        }
    }

    private static final class Entry implements InvocationHandler {
        final AlbumComposeOwner owner;
        final Key key;
        final Object trackModel;
        final Object requester, focusCallback, positionCallback;
        final FocusStyle.Role visualRole;
        final ComposeFocusDrawing drawing;
        Object action;
        NativeComposeControl control;
        boolean focused;
        WeakReference<Object> coordinates = new WeakReference<>(null);

        Entry(AlbumComposeOwner owner, Key key, Object action, Object trackModel) throws ReflectiveOperationException {
            this.owner = owner;
            this.key = key;
            this.action = action;
            this.trackModel = trackModel;
            visualRole = owner.visualRole(key);
            // The full-width footer uses the same native indication as the surrounding track rows.
            Target related = owner.related.targets().get(key);
            boolean shelfHeading = related != null && !related.card();
            if (api.drawing == null || owner.fullAlbumKey().equals(key)) drawing = null;
            else if (shelfHeading || key.equals(owner.key(Role.ARTIST))) {
                drawing = api.drawing.createLink(owner.root, shelfHeading, () -> current() && placed(), () -> focused);
            } else {
                drawing = api.drawing.create(visualRole, () -> current() && placed(), () -> focused);
            }
            requester = api.requester.getConstructor().newInstance();
            focusCallback = event(value -> {
                focused = value == api.active || value == api.captured;
                if (control != null) control.onFocusChanged(focused);
                owner.schedule();
            });
            positionCallback = event(value -> {
                coordinates = new WeakReference<>(value);
                owner.schedule();
            });
        }

        boolean placed() {
            Object value = coordinates.get();
            try { return value != null && Boolean.TRUE.equals(api.coordinatesAttached.invoke(value)); }
            catch (ReflectiveOperationException stale) { return false; }
        }

        void bind() {
            if (control != null) return;
            control = new NativeComposeControl(owner.adapter, key, owner.route, SCOPE,
                    () -> current() && placed(), this::activate,
                    new PinnedComposeRequester(requester));
            if (drawing != null) control.bindPresentation(owner.presentation.group, visualRole, drawing);
            if (focused) control.onFocusChanged(true);
        }

        boolean current() {
            if (owner.closed || owner.entries.get(key) != this) return false;
            if (trackModel == null) return true;
            Target related = owner.related.targets().get(key);
            if (related != null) return related.shelf.model == trackModel
                    && (!related.card() || related.shelf.pager != null);
            Key row = owner.trackSlots == null ? null : owner.trackSlots.rowFor(key);
            return row != null && owner.trackModels.get(row) == trackModel && !owner.disabledTracks.contains(trackModel);
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method, args);
            if ("d".equals(method.getName()) && !owner.closed) {
                Entry old = owner.entries.put(key, this);
                if (old != null && old != this) old.close();
            } else if ("e".equals(method.getName()) || "f".equals(method.getName())) {
                owner.entries.remove(key, this);
                close();
            }
            owner.schedule();
            return null;
        }

        boolean activate() {
            if (action == null || !focused || !placed() || !current()) return false;
            owner.remember(key);
            try { api.click.invoke(action); return true; }
            catch (ReflectiveOperationException stale) { return false; }
        }

        void close() {
            if (control != null) control.close();
            control = null;
        }
    }

    private static final class LazyState {
        final AlbumComposeOwner owner;
        final Object state;
        final Method reveal, first, layout, items, start, end, index, key, offset, size, consume;

        LazyState(AlbumComposeOwner owner, Object state) throws ReflectiveOperationException {
            this.owner = owner;
            if (!type(state, "U.P")) throw new IllegalArgumentException("Unexpected native list state");
            this.state = state;
            Class<?> stateType = state.getClass();
            ClassLoader loader = stateType.getClassLoader();
            Class<?> layoutType = Class.forName("U.A", false, loader);
            Class<?> itemType = Class.forName("U.p", false, loader);
            reveal = stateType.getMethod("k", int.class, int.class);
            first = stateType.getMethod("h");
            layout = stateType.getMethod("j");
            consume = stateType.getMethod("e", float.class);
            items = layoutType.getMethod("h");
            start = layoutType.getMethod("i");
            end = layoutType.getMethod("k");
            index = itemType.getMethod("getIndex");
            key = itemType.getMethod("getKey");
            offset = itemType.getMethod("a");
            size = itemType.getMethod("getSize");
        }

        void reveal(int targetIndex) {
            try { reveal.invoke(state, targetIndex, 0); }
            catch (ReflectiveOperationException stale) { throw new IndexedContainer.NativeUnavailable(); }
        }

        int firstIndex() {
            try { return (Integer) first.invoke(state); }
            catch (ReflectiveOperationException stale) { return 0; }
        }

        boolean itemIsPlaced(int targetIndex, String targetKey) {
            try { return item(layout.invoke(state), targetIndex, targetKey) != null; }
            catch (ReflectiveOperationException stale) { return false; }
        }

        private Object item(Object measuredLayout, int targetIndex, String targetKey)
                throws ReflectiveOperationException {
            // Measure only the already selected original key/index pair.
            for (Object item : (List<?>) items.invoke(measuredLayout)) {
                if ((Integer) index.invoke(item) == targetIndex && targetKey.equals(key.invoke(item))) return item;
            }
            return null;
        }

        RegisteredComponentAdapter.Plan planControl(FocusController.Request request, Entry entry,
                Activity activity, View root) {
            boolean reduced = !ValueAnimator.areAnimatorsEnabled();
            RegisteredComponentAdapter.Plan unchanged = new RegisteredComponentAdapter.Plan(null, null, reduced);
            try {
                if (entry == null || !entry.current() || !entry.focused) return unchanged;
                RectF bounds = PinnedTopPlacement.screenBounds(entry.coordinates.get());
                PositionPlanner.Span viewport = ComposePagerBounds.viewport(activity, root, state);
                if (bounds == null || viewport == null) return unchanged;
                double delta = DetailNavigation.Header.scrollDelta(viewport,
                        new PositionPlanner.Span(bounds.top, bounds.bottom));
                if (delta == 0) return unchanged;
                return new RegisteredComponentAdapter.Plan(null, new PositionController.Placement(
                        new RelativeMotion(request), delta), reduced);
            } catch (ReflectiveOperationException | RuntimeException stale) {
                return unchanged;
            }
        }

        RegisteredComponentAdapter.Plan planRow(FocusController.Request request, int index, String key, View root) {
            boolean reduced = !ValueAnimator.areAnimatorsEnabled();
            RegisteredComponentAdapter.Plan unchanged = new RegisteredComponentAdapter.Plan(null, null, reduced);
            try {
                Object measured = layout.invoke(state);
                Object item = item(measured, index, key);
                if (item == null) return unchanged;
                int leading = (Integer) start.invoke(measured), trailing = (Integer) end.invoke(measured);
                int top = (Integer) offset.invoke(item), height = (Integer) size.invoke(item);
                if (trailing <= leading || height <= 0) return unchanged;
                PositionPlanner.Span target = new PositionPlanner.Span(top, top + height);
                double range = Math.max(trailing - leading, height);
                PositionPlanner.Span viewport = new PositionPlanner.Span(leading, trailing);
                if (request.direction == Direction.DOWN) {
                    PositionPlanner.Span visible = ComposePagerBounds.viewportInList(owner.activity, root, state, leading);
                    if (visible != null) viewport = visible;
                }
                PositionPlanner.AxisSnapshot axis = new PositionPlanner.AxisSnapshot(viewport, -range, range, 0);
                int gap = root.getResources().getDimensionPixelSize(TRACK_GAP);
                double desired = PositionPlanner.rowBottom(axis, target, target, gap);
                return new RegisteredComponentAdapter.Plan(null, new PositionController.Placement(
                        new RelativeMotion(request), desired), reduced);
            } catch (ReflectiveOperationException | RuntimeException stale) {
                return unchanged;
            }
        }

        private double limitTrackDown(double step) throws ReflectiveOperationException {
            if (step <= 0 || owner.lazy != this || owner.closed) return 0;
            Key footer = owner.fullAlbumKey();
            boolean hasFooter = !owner.unownedFooter && owner.fullAlbumIndex >= 0;
            Key key = hasFooter ? footer : owner.measuredTailTrack;
            Integer endIndex = hasFooter ? Integer.valueOf(owner.fullAlbumIndex)
                    : key == null || owner.trackSlots == null ? null : owner.trackSlots.indices().get(key);
            if (endIndex == null) return step;
            Object measure = layout.invoke(state);
            Object endItem = item(measure, endIndex, key.item);
            if (endItem == null) return step;
            int height = (Integer) size.invoke(endItem);
            PositionPlanner.Span viewport = ComposePagerBounds.viewportInList(owner.activity, owner.root, state,
                    (Integer) start.invoke(measure));
            if (height <= 0 || viewport == null) return step;
            int top = (Integer) offset.invoke(endItem);
            PositionPlanner.Span groupEnd = new PositionPlanner.Span(top, top + height);
            int gap = owner.root.getResources().getDimensionPixelSize(TRACK_GAP);
            return PositionPlanner.trackGroupDown(new PositionPlanner.AxisSnapshot(viewport, 0, step, 0),
                    step, groupEnd, gap);
        }

        private final class RelativeMotion implements PositionController.ScrollAxis {
            private final FocusController.Request request;
            private final boolean stopAtTrackEnd;
            private double consumed;

            RelativeMotion(FocusController.Request request) {
                this.request = request;
                stopAtTrackEnd = request.direction == Direction.DOWN && (owner.fullAlbumKey().equals(request.target.key)
                        || owner.trackSlots != null && owner.trackSlots.rowFor(request.target.key) != null);
            }
            @Override public double currentOffset() { return consumed; }
            @Override public void moveTo(double offset) {
                if (request.isCancelled()) return;
                try {
                    double step = offset - consumed;
                    if (stopAtTrackEnd) step = limitTrackDown(step);
                    if (step != 0) consumed += (Float) consume.invoke(state, (float) step);
                } catch (ReflectiveOperationException | RuntimeException stale) { /* Original layout has ended. */ }
            }
            @Override public PositionController.Motion animateTo(double offset, int duration, Runnable finished) {
                ValueAnimator animator = ValueAnimator.ofFloat((float) consumed, (float) offset);
                animator.setDuration(duration);
                animator.addUpdateListener(frame -> moveTo(((Float) frame.getAnimatedValue()).doubleValue()));
                animator.addListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator animation) { finished.run(); }
                });
                animator.start();
                return animator::cancel;
            }
        }
    }

    private static Object event(Consumer<Object> handler) {
        return Proxy.newProxyInstance(api.event.getClassLoader(), new Class<?>[]{api.event}, (proxy, method, args) -> {
            if (!"invoke".equals(method.getName())) return objectMethod(proxy, method, args);
            handler.accept(args[0]);
            return api.unit;
        });
    }

    private static Object objectMethod(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "hashCode": return System.identityHashCode(proxy);
            case "equals": return proxy == args[0];
            case "toString": return TAG;
            default: throw new IllegalStateException("Unexpected album Compose callback");
        }
    }

    private static final class Api {
        final Class<?> action, requester, observer, event;
        final Method start, read, write, end, requestModifier, focusModifier, placeModifier, coordinatesAttached, click;
        final Object unit, active, captured;
        final ComposeFocusDrawing.Api drawing;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> composer = Class.forName("z0.m", false, loader);
            Class<?> state = Class.forName("T0.H", false, loader);
            action = Class.forName("pi.a", false, loader);
            requester = Class.forName("T0.A", false, loader);
            observer = Class.forName("z0.Z0", false, loader);
            event = Class.forName("pi.l", false, loader);
            start = composer.getMethod("P", int.class);
            read = composer.getMethod("C");
            write = composer.getMethod("v", Object.class);
            end = composer.getMethod("J");
            requestModifier = Class.forName("T0.D", false, loader).getMethod("a", modifier, requester);
            focusModifier = Class.forName("T0.e", false, loader).getMethod("a", modifier, event);
            placeModifier = Class.forName("m1.n0", false, loader).getMethod("a", modifier, event);
            coordinatesAttached = Class.forName("m1.A", false, loader).getMethod("b");
            click = action.getMethod("invoke");
            active = state.getField("Active").get(null);
            captured = state.getField("Captured").get(null);
            unit = Class.forName("kotlin.Unit", false, loader).getField("a").get(null);
            drawing = ComposeFocusDrawing.Api.optional(loader, unit);
        }
    }
}
