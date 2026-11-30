package tv.applemusic.navigation.library;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Rect;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ImageView;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.RegisteredComponentAdapter.Control;
import tv.applemusic.navigation.RegisteredComponentAdapter.Plan;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.compose.PinnedTopComposeOwner;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.host.PinnedRecyclerLayout;
import tv.applemusic.navigation.player.MiniPlayerOwner;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner.AxisSnapshot;
import tv.applemusic.navigation.position.PositionPlanner.Span;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

/** Stock Z6/d media rows on the legacy LibraryDetails and RecentlyAdded routes of 1614. */
public final class LibraryListOwner {
    private static final String TAG = "TVLibraryList";
    private static final String FRAGMENTS = "com.apple.android.music.library.fragments.";
    private static final String DETAIL = FRAGMENTS + "LibraryDetailsPageFragment";
    private static final String RECENT = FRAGMENTS + "LibraryRecentlyAddedFragment";
    private static final int ARTWORK = 0x7f0a067b;
    private static final int TRACK_ARTWORK = 0x7f0a0685;
    private static final int GAP = 0x7f0700e6;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Object, Owner> OWNERS = new IdentityHashMap<>();
    private static final Map<Object, Owner> ADAPTERS = new IdentityHashMap<>();
    private static final Map<Object, String> ROUTES = new WeakHashMap<>();
    private static int nextRoute;

    private LibraryListOwner() {}

    public static void attach(Object fragment) {
        if (!main() || fragment == null) return;
        boolean details = named(fragment, DETAIL);
        if (!details && !named(fragment, RECENT)) return;
        detach(fragment);
        try {
            Object view = value(fragment, details ? "L" : "x");
            Object adapter = value(fragment, details ? "U" : "L");
            if (!(view instanceof View) || !named(adapter, "Z6.d")) return;
            Object activity = get(fragment, "getActivity");
            if (!(activity instanceof Activity) || !isTv((Activity) activity)) return;
            if (Boolean.TRUE.equals(get(fragment, "isAddMusicMode"))
                    || details && Boolean.TRUE.equals(get(fragment, "isAddMusicToPlaylistMode"))) return;
            Owner owner = new Owner(fragment, (View) view, adapter, (Activity) activity, details);
            OWNERS.put(fragment, owner);
            ADAPTERS.put(adapter, owner);
            owner.start();
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Could not attach the pinned library list", failure);
        }
    }

    public static void detach(Object fragment) {
        if (!main()) return;
        Owner owner = OWNERS.remove(fragment);
        if (owner != null) {
            ADAPTERS.remove(owner.original);
            owner.close();
        }
    }

    /** Exact native adapter source replacement, including refresh, filtering and sorting. */
    public static void changed(Object adapter) {
        if (!main()) return;
        Owner owner = ADAPTERS.get(adapter);
        if (owner != null) owner.changed();
    }

    /** Runs after Z6/d.l invokes the actual data-binding function with its adapter index. */
    public static void bound(Object adapter, Object holder, int index) {
        if (!main()) return;
        Owner owner = ADAPTERS.get(adapter);
        if (owner != null) owner.bound(holder, index);
    }

    public static void recycled(Object adapter, Object holder) {
        if (!main()) return;
        Owner owner = ADAPTERS.get(adapter);
        if (owner != null) owner.recycle(holder);
    }

    private static final class Owner implements View.OnAttachStateChangeListener, PinnedRecyclerLayout.Placement {
        final Activity activity;
        final View recycler;
        final Object original, fragment;
        final boolean details;
        final String route;
        final Api api;
        final WindowRouteCoordinator regions;
        final RegisteredComponentAdapter adapter;
        final IndexedContainer container;
        final FocusPresentationGroup presentation = new FocusPresentationGroup();
        final Map<Object, Row> rows = new IdentityHashMap<>();
        final Axis axis;
        final int gap;
        boolean browseGrid;
        final Runnable refresh = this::refresh;
        final Runnable focused = this::regionsReconcile;
        final ViewTreeObserver.OnGlobalFocusChangeListener focusListener = (before, after) -> {
            MAIN.removeCallbacks(focused);
            MAIN.post(focused);
        };
        final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::schedule;
        ViewTreeObserver observer;
        WindowRouteCoordinator.Handle handle;
        LibraryListLayout model;
        Object source, data, layoutManager;
        int sourceCount;
        long[] ids;
        int[] spans;
        int columns;
        boolean rtl, dirty = true, queued, closed, entered;

        Owner(Object fragment, View recycler, Object original, Activity activity, boolean details)
                throws ReflectiveOperationException {
            this.activity = activity;
            this.original = original;
            this.recycler = recycler;
            this.fragment = fragment;
            this.details = details;
            route = ROUTES.computeIfAbsent(fragment, unused -> "library-list/" + ++nextRoute);
            api = new Api(recycler.getClass().getClassLoader());
            AndroidWindowNavigation window = AndroidWindowNavigation.forActivity(activity);
            if (window == null) throw new IllegalStateException("Library route without an Android navigation window");
            regions = window.session().regions();
            adapter = new RegisteredComponentAdapter(window.session().focus(), new PositionController());
            axis = new Axis(recycler);
            gap = recycler.getResources().getDimensionPixelSize(GAP);
            container = new IndexedContainer(new RecoverableLayout(
                    new PinnedRecyclerLayout(recycler, this::scrollOffset, this)));
            adapter.registerContainer(LibraryListLayout.LIST, container);
            presentation.context(true, true, !ValueAnimator.areAnimatorsEnabled());
        }

        void start() {
            recycler.addOnAttachStateChangeListener(this);
            if (recycler.isAttachedToWindow()) onViewAttachedToWindow(recycler);
            schedule();
        }

        @Override public void onViewAttachedToWindow(View view) {
            observer = view.getViewTreeObserver();
            observer.addOnGlobalLayoutListener(layoutListener);
            observer.addOnGlobalFocusChangeListener(focusListener);
            schedule();
        }

        @Override public void onViewDetachedFromWindow(View view) {
            stopObserving();
            removeHandle();
        }

        private void stopObserving() {
            ViewTreeObserver current = observer;
            observer = null;
            if (current != null && current.isAlive()) {
                current.removeOnGlobalLayoutListener(layoutListener);
                current.removeOnGlobalFocusChangeListener(focusListener);
            }
        }

        void changed() {
            dirty = true;
            schedule();
        }

        void bound(Object holder, int index) {
            recycle(holder);
            try {
                Object bound = value(holder, "A");
                if (!api.itemType.isInstance(bound)) return;
                long id = (Long) api.persistentId.invoke(bound);
                if (id <= 0) return;
                View item = (View) value(holder, "a");
                if (item == null || index < 0) return;
                Row row = new Row(this, holder, item, id);
                rows.put(holder, row);
                item.addOnAttachStateChangeListener(row);
                if (item.isAttachedToWindow()) schedule();
            } catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w(TAG, "Could not bind a native Library item", failure);
            }
        }

        void recycle(Object holder) {
            Row old = rows.remove(holder);
            if (old != null) old.close();
        }

        void schedule() {
            if (closed || queued) return;
            queued = true;
            MAIN.post(refresh);
        }

        void refresh() {
            queued = false;
            if (closed || !recycler.isAttachedToWindow() || !recycler.isShown()) {
                removeHandle();
                return;
            }
            try {
                if (!Boolean.TRUE.equals(get(fragment, "isResumed")) || Boolean.TRUE.equals(get(fragment, "isHidden"))) {
                    removeHandle();
                    return;
                }
                Object newSource = value(original, "d");
                Object newLayout = api.layoutManager.invoke(recycler);
                int newColumns = api.columns(newLayout);
                browseGrid = newColumns > 1 && upperBrowse();
                boolean newRtl = recycler.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                Object newData = scalarSource(newSource) ? api.currentData(newSource) : null;
                int newCount = newData == null ? 0 : (Integer) api.count.invoke(newSource);
                if (dirty || newSource != source || newData != data || sourceCount != newCount
                        || newLayout != layoutManager || newColumns != columns || newRtl != rtl) {
                    data = newData;
                    sourceCount = newCount;
                    rebuild(newSource, newLayout, newColumns, newRtl);
                }
                if (model == null || model.first == null) {
                    removeHandle();
                    return;
                }
                if (handle == null) publish();
                else for (Row row : new ArrayList<>(rows.values())) row.reconcile();
                recoverNativeFocus();
                regionsReconcile();
                if (handle != null && !entered) {
                    if (adapter.nativeFocusedKey() != null || nativeSearchOwnsFocus()) entered = true;
                    else entered = regions.requestEntry(handle);
                }
            } catch (ReflectiveOperationException | RuntimeException failure) {
                disable();
                Log.w(TAG, "Native Library list layout unavailable", failure);
            }
        }

        private void rebuild(Object newSource, Object newLayout, int newColumns, boolean newRtl)
                throws ReflectiveOperationException {
            dirty = false;
            source = newSource;
            layoutManager = newLayout;
            columns = newColumns;
            rtl = newRtl;
            Object snapshot = source;
            if (newColumns < 1 || !scalarSource(snapshot)
                    || Boolean.TRUE.equals(get(snapshot, "isGroupedCollectionItemDataSource"))) {
                disable();
                return;
            }
            int count = sourceCount;
            Object featured = value(snapshot, "k");
            LibraryListLayout.NativeOrder order = api.nativeOrder(snapshot, count, featured != null);
            long[] nextIds = api.identities(snapshot, count, featured, order);
            if (nextIds == null) {
                disable();
                return;
            }
            int[] nextSpans = api.spans(newLayout, newColumns, count);
            if (nextSpans == null) {
                disable();
                return;
            }
            if (model != null && Arrays.equals(ids, nextIds) && Arrays.equals(spans, nextSpans)
                    && model.first != null && previousFeatured == order.featuredIndex
                    && lastModelRtl == newRtl && lastModelColumns == newColumns) {
                publish();
                return;
            }
            ids = nextIds;
            spans = nextSpans;
            lastModelRtl = newRtl;
            lastModelColumns = newColumns;
            previousFeatured = order.featuredIndex;
            model = new LibraryListLayout(route, nextIds, nextSpans, columns, rtl, order.featuredIndex);
            adapter.setModel(model.slots);
            publish();
        }

        private boolean lastModelRtl;
        private int lastModelColumns;
        private int previousFeatured = -1;

        private void publish() throws ReflectiveOperationException {
            if (model.first == null) {
                removeHandle();
                return;
            }
            for (Row row : new ArrayList<>(rows.values())) row.reconcile();
            WindowRouteCoordinator.Exits exits = new WindowRouteCoordinator.Exits(model.top,
                    Collections.singleton(model.group), Collections.emptyList(), Collections.singleton(model.group));
            if (!regions.isRegistered(handle)) {
                handle = regions.registerContent(model.graph, adapter, model.first, exits);
            } else {
                regions.updateContent(handle, model.graph, model.first, exits);
            }
        }

        private void recoverNativeFocus() throws ReflectiveOperationException {
            View nativeFocus = recycler.findFocus();
            if (nativeFocus != null && nativeFocus.getParent() == recycler) {
                Object holder = api.holderForRoot.invoke(recycler, nativeFocus);
                if (holder != null) recover(holder, (Integer) api.position.invoke(holder));
            }
        }

        private Row recover(Object holder, int index) throws ReflectiveOperationException {
            if (holder == null || index < 0 || (Integer) api.position.invoke(holder) != index) return null;
            View root = (View) value(holder, "a");
            if (root == null || root.getParent() != recycler || !root.isAttachedToWindow()) return null;
            if (!rows.containsKey(holder)) bound(holder, index);
            Row row = rows.get(holder);
            if (row != null) row.reconcile();
            return row;
        }

        private final class RecoverableLayout implements IndexedContainer.NativeLayout {
            final PinnedRecyclerLayout nativeLayout;

            RecoverableLayout(PinnedRecyclerLayout nativeLayout) { this.nativeLayout = nativeLayout; }

            @Override public void realizeIndex(int index, FocusController.Request request) {
                try {
                    Object holder = api.holderAtIndex.invoke(recycler, index);
                    if (holder != null) {
                        Row row = recover(holder, index);
                        if (row != null && row.control != null && request.target.key.equals(row.key)) return;
                        // This item is already mounted, but it has no current actionable control.
                        throw new IndexedContainer.NativeUnavailable();
                    }
                } catch (ReflectiveOperationException error) {
                    Log.w(TAG, "Native Library holder index unavailable", error);
                    throw new IndexedContainer.NativeUnavailable();
                }
                nativeLayout.realizeIndex(index, request);
            }

            @Override public PositionController.Motion scheduleRealizationTimeout(Runnable timeout) {
                return nativeLayout.scheduleRealizationTimeout(timeout);
            }

            @Override public void plan(Control control, FocusController.Request request, Consumer<Plan> ready) {
                nativeLayout.plan(control, request, ready);
            }

            @Override public void cancel(FocusController.Request request) { nativeLayout.cancel(request); }
            @Override public int offset() { return nativeLayout.offset(); }
        }

        boolean nativeSearchOwnsFocus() throws ReflectiveOperationException {
            if (!details) return false;
            Object search = value(fragment, "i0");
            return search instanceof View && ((View) search).isShown() && ((View) search).hasFocus();
        }

        void regionsReconcile() {
            if (closed || handle == null) return;
            Key key = adapter.nativeFocusedKey();
            if (key == null) regions.reconcile();
            else regions.focused(handle, key);
        }

        void disable() {
            model = null;
            ids = null;
            spans = null;
            rows.values().forEach(Row::closeControl);
            adapter.setModel(Collections.emptyMap());
            removeHandle();
        }

        void removeHandle() {
            WindowRouteCoordinator.Handle old = handle;
            handle = null;
            if (old != null) regions.remove(old);
        }

        void close() {
            if (closed) return;
            closed = true;
            MAIN.removeCallbacks(refresh);
            MAIN.removeCallbacks(focused);
            removeHandle();
            stopObserving();
            recycler.removeOnAttachStateChangeListener(this);
            rows.values().forEach(Row::close);
            rows.clear();
        }

        @Override public void plan(Control control, FocusController.Request request, Consumer<Plan> ready) {
            if (!(control instanceof NativeViewControl)) return;
            View target = ((NativeViewControl) control).view();
            recycler.postOnAnimation(() -> {
                if (closed || request.isCancelled() || !target.isFocused() || !target.isShown()) return;
                boolean upper = upperBrowse();
                Span viewport = viewport(upper);
                if (viewport == null || viewport.length() <= 0 || target.getHeight() <= 0) return;
                int[] targetLocation = new int[2];
                target.getLocationInWindow(targetLocation);
                Span bounds = new Span(targetLocation[1], targetLocation[1] + target.getHeight());
                double offset = axis.currentOffset();
                double extent = viewport.length() + bounds.length();
                AxisSnapshot metrics = new AxisSnapshot(viewport, offset - extent, offset + extent, offset);
                View image = null;
                if (columns > 1) image = upper ? browseArtwork(target, control) : artwork(target);
                Span imageBounds = null;
                if (image != null && image.isShown() && image.getHeight() > 0) {
                    int[] location = new int[2];
                    image.getLocationInWindow(location);
                    float imageHeight = image.getHeight();
                    if (upper) {
                        imageHeight *= image.getScaleY();
                        if (image != target) imageHeight *= target.getScaleY();
                    }
                    if (imageHeight > 0) imageBounds = new Span(location[1], location[1] + imageHeight);
                }
                double next;
                if (upper) {
                    // Reserve the final visual extent of the complete native holder, including its captions.
                    double pivot = target.getPivotY();
                    double normalTop = bounds.leading + pivot * (target.getScaleY() - 1);
                    double scale = FocusStyle.FOCUSED_SCALE;
                    Span full = new Span(normalTop - pivot * (scale - 1),
                            normalTop + target.getHeight() + (target.getHeight() - pivot) * (scale - 1));
                    boolean insideList = model != null && request.source != null
                            && model.group.equals(request.source.group);
                    next = LibraryListPosition.browse(metrics, full, imageBounds,
                            insideList ? request.direction : null, request.restoreFrame != null);
                    if (next != offset && !recycler.canScrollVertically(next < offset ? -1 : 1)) next = offset;
                } else {
                    next = LibraryListPosition.target(metrics, bounds, imageBounds, columns > 1, gap,
                            request.restoreFrame != null);
                    if (next == offset) return;
                }
                ready.accept(new Plan(null, new PositionController.Placement(axis, next),
                        !ValueAnimator.areAnimatorsEnabled()));
            });
        }

        private View browseArtwork(View target, Control control) {
            try {
                Object holder = api.holderForRoot.invoke(recycler, target);
                Row row = rows.get(holder);
                if (row != null && row.control == control && row.item == target) {
                    View primary = LibraryGridMedia.artwork(holder, target);
                    if (primary != null) return primary;
                }
            } catch (ReflectiveOperationException unavailable) { /* Native holder is being rebound. */ }
            return artwork(target);
        }

        boolean upperBrowse() {
            if (!details) return false;
            try {
                boolean downloaded = Boolean.TRUE.equals(get(fragment, "isDownloadedMusicMode"));
                Object model = value(fragment, "e0");
                if (model == null) return false;
                boolean topSection = Boolean.TRUE.equals(get(model, "isTopLibrarySection"));
                Object type = get(model, "getDetailTypeSection");
                return type instanceof Enum && named(type, "com.apple.android.music.library.model.LibrarySections")
                        && LibraryListPosition.upperSection(((Enum<?>) type).name(), topSection, downloaded);
            } catch (ReflectiveOperationException unavailable) {
                return false;
            }
        }

        private int detailHeaderBottom() {
            try {
                Object view = value(fragment, "h0");
                if (!(view instanceof View)) return -1;
                View appBar = (View) view;
                Rect clip = new Rect();
                if (!appBar.isAttachedToWindow() || !appBar.isShown() || appBar.getAlpha() <= 0
                        || !recycler.getWindowToken().equals(appBar.getWindowToken())
                        || !appBar.getLocalVisibleRect(clip)) return -1;
                int[] position = new int[2];
                appBar.getLocationInWindow(position);
                return position[1] + clip.bottom;
            } catch (ReflectiveOperationException unavailable) { return -1; }
        }

        private Span viewport(boolean upper) {
            Rect visible = new Rect();
            if (!recycler.getLocalVisibleRect(visible)) return null;
            int[] location = new int[2];
            recycler.getLocationInWindow(location);
            int start = location[1] + Math.max(recycler.getPaddingTop(), visible.top);
            int end = location[1] + Math.min(recycler.getHeight() - recycler.getPaddingBottom(), visible.bottom);
            Span list = new Span(start, Math.max(start, end));
            View decor = activity.getWindow().getDecorView();
            IBinder windowToken = recycler.getWindowToken();
            if (windowToken == null || !windowToken.equals(decor.getWindowToken())) return list;
            int header = PinnedTopComposeOwner.bottomInWindow(activity);
            if (upper) header = Math.max(header, detailHeaderBottom());
            return LibraryListPosition.viewport(list, header, MiniPlayerOwner.topInWindow(activity));
        }

        @Override public void cancel(FocusController.Request request) {
            // Native work is canceled by PinnedRecyclerLayout and the shared position controller.
        }

        int scrollOffset() {
            try { return (Integer) api.offset.invoke(recycler); }
            catch (ReflectiveOperationException error) { return 0; }
        }
    }

    private static final class Row implements View.OnAttachStateChangeListener {
        final Owner owner;
        final Object holder;
        final View item;
        final long id;
        final ImageView gridArtwork;
        boolean enhancedGrid;
        NativeViewControl control;
        Key key;
        int originalFocusable;

        Row(Owner owner, Object holder, View item, long id) {
            this.owner = owner;
            this.holder = holder;
            this.item = item;
            this.id = id;
            gridArtwork = LibraryGridMedia.artwork(holder, item);
        }

        void reconcile() throws ReflectiveOperationException {
            int index = actionable(item) ? (Integer) owner.api.position.invoke(holder) : -1;
            LibraryListLayout.Item binding = owner.model == null ? null : owner.model.byIndex.get(index);
            if (binding == null || binding.persistentId != id
                    || !matchesCommittedHolder()) {
                closeControl();
                return;
            }
            boolean grid = gridArtwork != null && owner.browseGrid && item.getParent() == owner.recycler
                    && owner.spans[index] == 1;
            if (control == null || !binding.key.equals(key) || grid != enhancedGrid) {
                closeControl();
                enhancedGrid = grid;
                key = binding.key;
                originalFocusable = item.getFocusable();
                if (!item.isFocusable()) item.setFocusable(true);
                control = new NativeViewControl(owner.adapter, key, owner.route, owner.model.graph.scope, item,
                        this::activate, this::isLive);
                control.bindPresentation(owner.presentation, FocusStyle.Role.MEDIA, item,
                        () -> new AndroidViewFocusBinding.Flags(item.isSelected(), item.isActivated(), false, false),
                        grid ? new LibraryGridDrawing(item, gridArtwork) : new MediaDrawing(artwork(item)));
            }
            owner.container.onItemBound(key, index);
        }

        private boolean matchesCommittedHolder() throws ReflectiveOperationException {
            Object current = value(holder, "A");
            return owner.api.itemType.isInstance(current) && (Long) owner.api.persistentId.invoke(current) == id;
        }

        // The same committed-holder proof guards focus, drawing and activation. A native
        // RecyclerView can retain focus while the original source or model is replaced.
        private boolean isLive() {
            if (owner.closed || owner.dirty || owner.rows.get(holder) != this || !actionable(item)
                    || item.getParent() != owner.recycler || key == null) return false;
            try {
                if (value(owner.original, "d") != owner.source
                        || owner.api.currentData(owner.source) != owner.data) return false;
                int index = (Integer) owner.api.position.invoke(holder);
                LibraryListLayout.Item current = owner.model == null ? null : owner.model.byIndex.get(index);
                return current != null && current.persistentId == id && current.key.equals(key)
                        && matchesCommittedHolder();
            } catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w(TAG, "Stale native Library item binding", failure);
                return false;
            }
        }

        boolean activate() {
            return item.isFocused() && isLive() && item.performClick();
        }

        @Override public void onViewAttachedToWindow(View view) { owner.schedule(); }
        @Override public void onViewDetachedFromWindow(View view) { closeControl(); }

        void closeControl() {
            if (control == null) return;
            control.close();
            control = null;
            if (item.getFocusable() == View.FOCUSABLE) item.setFocusable(originalFocusable);
        }

        void close() {
            closeControl();
            item.removeOnAttachStateChangeListener(this);
        }
    }

    private static final class MediaDrawing implements AndroidViewFocusBinding.Drawing {
        private final ImageView artwork;
        private ColorFilter applied;

        MediaDrawing(View artwork) {
            this.artwork = artwork instanceof ImageView ? (ImageView) artwork : null;
        }

        @Override public void present(FocusStyle.Presentation style) {
            clear();
            if (artwork == null || artwork.getColorFilter() != null || style.contentBrightness >= 1) return;
            float brightness = (float) style.contentBrightness;
            ColorMatrix color = new ColorMatrix();
            color.setScale(brightness, brightness, brightness, 1f);
            applied = new ColorMatrixColorFilter(color);
            artwork.setColorFilter(applied);
        }

        @Override public void clear() {
            if (applied != null && artwork.getColorFilter() == applied) artwork.clearColorFilter();
            applied = null;
        }
    }

    private static final class Axis implements PositionController.ScrollAxis {
        final View recycler;
        double cumulative;

        Axis(View recycler) { this.recycler = recycler; }
        @Override public double currentOffset() { return cumulative; }

        @Override public void moveTo(double offset) {
            int delta = (int) Math.round(offset - cumulative);
            if (delta != 0 && recycler.canScrollVertically(Integer.signum(delta))) {
                recycler.scrollBy(0, delta);
                cumulative += delta;
            }
        }

        @Override public PositionController.Motion animateTo(double offset, int durationMs, Runnable completed) {
            ValueAnimator motion = ValueAnimator.ofFloat((float) cumulative, (float) offset);
            motion.setDuration(durationMs);
            motion.addUpdateListener(animation -> moveTo((Float) animation.getAnimatedValue()));
            motion.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) { completed.run(); }
            });
            motion.start();
            return motion::cancel;
        }
    }

    private static final class Api {
        final Class<?> itemType, gridType, linearType;
        final Method count, item, bulkIds, persistentId, layoutManager, spanSize, position, offset;
        final Method holderAtIndex, holderForRoot;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> data = Class.forName("Z6.f", false, loader);
            Class<?> results = Class.forName("com.apple.android.medialibrary.results.l", false, loader);
            Class<?> recycler = Class.forName("androidx.recyclerview.widget.RecyclerView", false, loader);
            Class<?> holder = Class.forName("androidx.recyclerview.widget.RecyclerView$D", false, loader);
            Class<?> lookup = Class.forName("androidx.recyclerview.widget.GridLayoutManager$c", false, loader);
            itemType = Class.forName("com.apple.android.music.model.CollectionItemView", false, loader);
            gridType = Class.forName("androidx.recyclerview.widget.GridLayoutManager", false, loader);
            linearType = Class.forName("androidx.recyclerview.widget.LinearLayoutManager", false, loader);
            count = data.getMethod("getItemCount");
            item = data.getMethod("getItemAtIndex", int.class);
            bulkIds = results.getMethod("i");
            persistentId = itemType.getMethod("getPersistentId");
            layoutManager = recycler.getMethod("getLayoutManager");
            spanSize = lookup.getMethod("f", int.class);
            position = holder.getMethod("c");
            offset = recycler.getMethod("computeVerticalScrollOffset");
            holderAtIndex = recycler.getMethod("J", int.class);
            holderForRoot = recycler.getMethod("N", View.class);
        }

        int columns(Object layout) throws ReflectiveOperationException {
            if (gridType.isInstance(layout)) return (Integer) value(layout, "i0");
            return linearType.isInstance(layout) ? 1 : 0;
        }

        int[] spans(Object layout, int columns, int count) throws ReflectiveOperationException {
            int[] result = new int[count];
            if (columns == 1) {
                Arrays.fill(result, 1);
                return result;
            }
            Object lookup = value(layout, "n0");
            if (!named(lookup, FRAGMENTS + "t") && !named(lookup, FRAGMENTS + "u")
                    && !named(lookup, "androidx.recyclerview.widget.GridLayoutManager$b")) return null;
            for (int i = 0; i < count; i++) result[i] = (Integer) spanSize.invoke(lookup, i);
            return result;
        }

        Object currentData(Object source) throws ReflectiveOperationException {
            Object result = value(source, "c");
            return result != null ? result : value(source, "e");
        }

        LibraryListLayout.NativeOrder nativeOrder(Object source, int count, boolean featured)
                throws ReflectiveOperationException {
            int mediaCount = (Integer) value(source, "j");
            if (count == 0) return new LibraryListLayout.NativeOrder(0, 0, 0, Collections.emptyList(), false);
            if (!named(source, "f9.d")) {
                return new LibraryListLayout.NativeOrder(count, mediaCount, 0, Collections.emptyList(), featured);
            }
            int prefix = (Integer) value(source, "W");
            int sectionCount = (Integer) value(source, "T");
            List<Integer> sections = new ArrayList<>();
            Object positions = value(source, "U");
            if (positions instanceof List<?>) {
                for (Object index : (List<?>) positions) sections.add((Integer) index);
            }
            if (sectionCount != sections.size()) {
                throw new IllegalArgumentException("Native library section count changed");
            }
            return new LibraryListLayout.NativeOrder(count, mediaCount, prefix, sections, featured);
        }

        long[] identities(Object source, int count, Object featured, LibraryListLayout.NativeOrder order)
                throws ReflectiveOperationException {
            if (count == 0) return new long[0];
            long featuredId = featured == null ? 0 : (Long) persistentId.invoke(featured);
            Object result = value(source, "c");
            long[] ids;
            if (result != null) {
                ids = (long[]) bulkIds.invoke(result);
                if (ids == null || ids.length != order.mediaIndices.length) return null;
            } else if (value(source, "e") instanceof List<?>) {
                ids = new long[order.mediaIndices.length];
                for (int index = 0; index < ids.length; index++) {
                    Object current = item.invoke(source, order.mediaIndices[index]);
                    if (current != null) ids[index] = (Long) persistentId.invoke(current);
                }
            } else {
                return null;
            }
            return order.place(ids, featuredId, count);
        }
    }

    private static boolean scalarSource(Object source) {
        return named(source, "f9.b") || named(source, "f9.d");
    }

    private static View artwork(View target) {
        View artwork = target.findViewById(ARTWORK);
        return artwork == null ? target.findViewById(TRACK_ARTWORK) : artwork;
    }

    private static boolean actionable(View view) {
        return view.isAttachedToWindow() && view.isShown() && view.isEnabled()
                && view.isClickable() && view.hasOnClickListeners();
    }

    private static Object get(Object object, String method) throws ReflectiveOperationException {
        return object.getClass().getMethod(method).invoke(object);
    }

    private static Object value(Object object, String field) throws ReflectiveOperationException {
        return object.getClass().getField(field).get(object);
    }

    private static boolean main() { return Looper.myLooper() == Looper.getMainLooper(); }

    private static boolean named(Object object, String name) {
        return object != null && name.equals(object.getClass().getName());
    }

    private static boolean isTv(Activity activity) {
        return (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }
}
