package tv.applemusic.navigation.search;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.HashSet;
import java.util.Set;
import java.util.Collections;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.compose.PinnedTopComposeOwner;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeScrollAxis;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.host.PinnedRecyclerLayout;
import tv.applemusic.navigation.player.MiniPlayerOwner;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.AndroidViewFocusTint;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

/**
 * Version-pinned owner of the original SearchLandingFragment genre browse area.
 * The committed Epoxy row models own target order and the actual clickable tile
 * Views; neither screen coordinates nor the View tree determine destinations.
 * Other surfaces keep their original input path until integrated separately.
 */
public final class SearchLandingOwner implements AutoCloseable,
        View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalFocusChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener, ViewTreeObserver.OnPreDrawListener {
    private static final String TAG = "TVSearchNavigation";
    private static final int HEADER_ROOT = 0x7f0a03f5;
    private static final int SEARCH_FIELD = 0x7f0a032b;
    private static final int FIELD_BACKGROUND = 0x7f0a0993;
    private static final int ARTWORK = 0x7f0a097c;
    private static final int TILE_TITLE = 0x7f0a097d;
    private static final int TILE_CORNER_RADIUS = 0x7f0700d5;
    private static final int GRID_GUTTER = 0x7f07012d;
    private static final String ROW = "com.apple.android.music.Y0";
    private static final String CONTROLLER = "com.apple.android.music.search2.SearchLandingEpoxyController";
    private static final Map<Object, SearchLandingOwner> OWNERS = new IdentityHashMap<>();
    private static final WindowRouteCoordinator.Exits EXITS = new WindowRouteCoordinator.Exits(
            Collections.singleton(GenreLandingModel.FIELD), Collections.emptyList(),
            Collections.emptyList(), Collections.singleton(GenreLandingModel.GRID), GenreLandingModel.FIELD);

    private final Object fragment;
    private final Activity activity;
    private final View root;
    private final View recycler;
    private final View field;
    private final View fieldBackground;
    private final SearchHeaderPosition headerPosition;
    private final Method isResumed;
    private final Object controller;
    private final Object modelListener;
    private final Method readModels;
    private final Method removeListener;
    private final Method addListener;
    private final Method addChildListener;
    private final Method readOffset;
    private final Method readRange;
    private final Method readExtent;
    private final Object epoxyAdapter;
    private final Field tileViews;
    private final Field mediaIds;
    private final Field modelId;
    private final Field holderModel;
    private final Class<?> holderType;
    private final Method holderForRoot;
    private final Method holderPosition;
    private final Object childListener;
    private final Field childListeners;
    private final Map<View, Boolean> mountedRoots = new IdentityHashMap<>();
    private final GenreTileEvidence<View> evidence = new GenreTileEvidence<>();
    private final Map<View, Integer> rowFocusable = new IdentityHashMap<>();
    private final Map<View, Boolean> verifiedRows = new IdentityHashMap<>();
    private final Class<?> rowType;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTask = this::refreshSafely;
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();
    private final Map<View, TileBinding> targets = new IdentityHashMap<>();
    private final Rect originalClip;
    private final GenreTileSurface tileSurface;
    private Rect activeClip;
    private int baseTopPadding;
    private int addedTopPadding;
    private boolean openingEditor;
    private boolean restoreAfterEditor;
    private ViewTreeObserver observer;
    private WindowRouteCoordinator regions;
    private WindowRouteCoordinator.Handle region;
    private RegisteredComponentAdapter adapter;
    private IndexedContainer indexed;
    private GenreLandingModel model;
    private boolean closed;
    private boolean modelListenerAdded;
    private boolean childListenerAdded;
    private final View.OnLayoutChangeListener onMountedRowLayout =
            (v, l, t, r, b, ol, ot, or, ob) -> scheduleRefresh();
    private final View.OnLayoutChangeListener onRecyclerLayout =
            (v, l, t, r, b, ol, ot, or, ob) -> {
                if (model != null) updateClipSafely();
            };

    /** Inserted after the original fragment commits its controller to the RecyclerView. */
    public static void attach(Object fragment, View recycler, Object controller) {
        detach(fragment);
        if (fragment == null || recycler == null || controller == null) return;
        SearchLandingOwner owner = null;
        try {
            Activity activity = (Activity) fragment.getClass().getMethod("getActivity").invoke(fragment);
            if (activity == null || (activity.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_TYPE_MASK) != Configuration.UI_MODE_TYPE_TELEVISION) return;
            AccessibilityManager accessibility = (AccessibilityManager)
                    activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (accessibility != null && accessibility.isTouchExplorationEnabled()) return;
            Object addMusic = fragment.getClass().getMethod("isAddMusicMode").invoke(fragment);
            if (Boolean.TRUE.equals(addMusic)) return;
            View root = (View) fragment.getClass().getMethod("getView").invoke(fragment);
            if (root == null || root.findViewById(HEADER_ROOT) == null) return;
            owner = new SearchLandingOwner(fragment, activity, root, recycler, controller);
            OWNERS.put(fragment, owner);
            owner.start();
        } catch (ReflectiveOperationException | RuntimeException failure) {
            if (owner != null) closeSafely(owner);
            Log.w(TAG, "Pinned search owner unavailable");
        }
    }

    /** Explicit destroy hook; root detach is independently wired for safety. */
    public static void detach(Object fragment) {
        SearchLandingOwner existing = OWNERS.remove(fragment);
        if (existing != null) closeSafely(existing);
    }

    private static void closeSafely(SearchLandingOwner owner) {
        try { owner.close(); }
        catch (RuntimeException failure) { Log.w(TAG, "Search owner teardown failed"); }
    }

    private SearchLandingOwner(Object fragment, Activity activity, View root,
            View recycler, Object controller) throws ReflectiveOperationException {
        this.fragment = fragment;
        this.activity = activity;
        this.root = root;
        this.recycler = recycler;
        this.controller = controller;
        View header = root.findViewById(HEADER_ROOT);
        isResumed = fragment.getClass().getMethod("isResumed");
        headerPosition = new SearchHeaderPosition(header);
        field = header.findViewById(SEARCH_FIELD);
        fieldBackground = header.findViewById(FIELD_BACKGROUND);
        if (field == null || fieldBackground == null || !field.hasOnClickListeners() || !CONTROLLER.equals(controller.getClass().getName())) {
            throw new IllegalArgumentException("Unexpected search surface");
        }
        ClassLoader loader = controller.getClass().getClassLoader();
        rowType = Class.forName(ROW, false, loader);
        tileViews = rowType.getField("x");
        mediaIds = rowType.getField("y");
        epoxyAdapter = controller.getClass().getMethod("getAdapter").invoke(controller);
        readModels = epoxyAdapter.getClass().getMethod("x");
        Class<?> listener = Class.forName("com.airbnb.epoxy.d0", false, loader);
        removeListener = controller.getClass().getMethod("removeModelBuildListener", listener);
        addListener = controller.getClass().getMethod("addModelBuildListener", listener);
        modelListener = Proxy.newProxyInstance(loader, new Class<?>[]{listener}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "a":
                    // Suspend the exact owner until the newly committed model and
                    // mounted identities are verified. No old control activation.
                    if (Looper.myLooper() == Looper.getMainLooper() && regions != null) {
                        regions.setNativeInput(region, true);
                    }
                    scheduleRefresh();
                    return null;
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return TAG;
                default: return null;
            }
        });
        Class<?> nativeRecycler = Class.forName("androidx.recyclerview.widget.RecyclerView", false, loader);
        if (!(recycler instanceof ViewGroup)) throw new IllegalArgumentException("Recycler layout");
        Class<?> epoxyModel = Class.forName("com.airbnb.epoxy.w", false, loader);
        modelId = epoxyModel.getField("a");
        holderType = Class.forName("com.airbnb.epoxy.K", false, loader);
        holderModel = holderType.getField("u");
        Class<?> recyclerHolder = Class.forName("androidx.recyclerview.widget.RecyclerView$D", false, loader);
        holderForRoot = nativeRecycler.getMethod("N", View.class);
        holderPosition = recyclerHolder.getMethod("b");
        Class<?> childListenerType = Class.forName("androidx.recyclerview.widget.RecyclerView$p", false, loader);
        childListeners = nativeRecycler.getField("i0");
        childListener = Proxy.newProxyInstance(loader, new Class<?>[]{childListenerType}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "b":
                case "d":
                    // Both callbacks report one exact direct adapter child. Their
                    // actual attach state is reconciled after the native dispatch.
                    View child = (View) args[0];
                    if ("d".equals(method.getName())) recordMountedRoot(child);
                    else forgetMountedRoot(child);
                    scheduleRefresh();
                    return null;
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return TAG;
                default: return null;
            }
        });
        addChildListener = nativeRecycler.getMethod("h", childListenerType);
        readOffset = nativeRecycler.getMethod("computeVerticalScrollOffset");
        readRange = nativeRecycler.getMethod("computeVerticalScrollRange");
        readExtent = nativeRecycler.getMethod("computeVerticalScrollExtent");
        originalClip = recycler.getClipBounds();
        tileSurface = new GenreTileSurface((ViewGroup) recycler);
        baseTopPadding = recycler.getPaddingTop();
    }

    private void start() throws ReflectiveOperationException {
        addListener.invoke(controller, modelListener);
        modelListenerAdded = true;
        addChildListener.invoke(recycler, childListener);
        childListenerAdded = true;
        root.addOnAttachStateChangeListener(this);
        if (root.isAttachedToWindow()) onViewAttachedToWindow(root);
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        try { attachWindow(); }
        catch (RuntimeException failure) { closeSafely(this); Log.w(TAG, "Cannot bind search window"); }
    }

    private void attachWindow() {
        BoundNavigationSession session = AndroidWindowNavigation.forActivity(activity).session();
        regions = session.regions();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        indexed = new IndexedContainer(new PinnedRecyclerLayout(recycler, this::offset,
                new PinnedRecyclerLayout.Placement() {
                    @Override public void plan(RegisteredComponentAdapter.Control control,
                            FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                        planPlacement(control, request, ready);
                    }
                    @Override public void cancel(FocusController.Request request) {}
                }));
        adapter.registerContainer(GenreLandingModel.GRID, indexed);
        adapter.registerContainer(GenreLandingModel.HEADER, new RegisteredComponentAdapter.Container() {
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                ready.accept(false); // A fixed search field cannot be materialized by scrolling.
            }
            @Override public void cancel(FocusController.Request request) {}
            @Override public void position(RegisteredComponentAdapter.Control control,
                    FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                // Header stays fixed; no content scrolling is required to focus it.
                ready.accept(new RegisteredComponentAdapter.Plan(null, null, reducedMotion()));
            }
            @Override public int offset() { return 0; }
        });
        observer = root.getViewTreeObserver();
        observer.addOnGlobalFocusChangeListener(this);
        observer.addOnWindowFocusChangeListener(this);
        observer.addOnPreDrawListener(this);
        // Seed only the declared Recycler adapter's direct mounted holder registry
        // if a native layout already exists. No descendant search or target ranking.
        ViewGroup group = (ViewGroup) recycler;
        for (int i = 0; i < group.getChildCount(); i++) {
            recordMountedRoot(group.getChildAt(i));
        }
        recycler.addOnLayoutChangeListener(onRecyclerLayout);
        scheduleRefresh();
    }

    @Override public void onViewDetachedFromWindow(View view) { closeSafely(this); }

    @Override public boolean onPreDraw() {
        if (closed || regions == null) return true;
        try {
            if (!nativeRouteVisible()) {
                releaseScope();
                return true;
            }
            if (!headerPosition.settle(PinnedTopComposeOwner.bottomInWindow(activity))) return false;
            // A committed holder/layout can arrive in the same traversal as the posted refresh.
            // Prove the original row before painting its first content frame, not one frame later.
            if (handler.hasCallbacks(refreshTask) && (model == null || model.tiles().isEmpty()
                    || !recycler.canScrollVertically(-1))) {
                handler.removeCallbacks(refreshTask);
                refreshSafely();
            }
            if (closed) return true;
            if (model != null) {
                updateClip();
                if (!settleFirstGenreRow()) return false;
                if (!regions.isRegistered(region)) scheduleRefresh();
            }
            if (restoreAfterEditor && root.hasWindowFocus() && field.isShown() && !field.isLayoutRequested()) {
                restoreAfterEditor = false;
                field.requestFocus();
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            closeSafely(this);
        }
        return true;
    }

    /** Only a native overview click that led to this same Activity owns a return. */
    static Runnable claimEditorReturn(Activity activity) {
        for (SearchLandingOwner owner : OWNERS.values()) {
            if (!owner.closed && owner.activity == activity && owner.openingEditor) {
                owner.openingEditor = false;
                return () -> {
                    if (owner.closed || owner.activity.isFinishing()) return;
                    owner.restoreAfterEditor = true;
                    owner.root.invalidate();
                };
            }
        }
        return () -> {};
    }

    private boolean nativeRouteVisible() throws ReflectiveOperationException {
        return root.isShown() && Boolean.TRUE.equals(isResumed.invoke(fragment));
    }

    private void recordMountedRoot(View row) {
        if (closed || mountedRoots.put(row, Boolean.TRUE) != null) return;
        row.addOnLayoutChangeListener(onMountedRowLayout);
    }

    private void forgetMountedRoot(View row) {
        mountedRoots.remove(row);
        row.removeOnLayoutChangeListener(onMountedRowLayout);
        try { restoreRowFocus(row); }
        catch (RuntimeException stale) { Log.w(TAG, "Could not restore row focusability"); }
    }

    private void scheduleRefresh() {
        if (closed) return;
        handler.removeCallbacks(refreshTask);
        handler.post(refreshTask);
    }

    private void refreshSafely() {
        if (closed || adapter == null) return;
        try {
            refreshModel();
        } catch (ReflectiveOperationException | RuntimeException mismatch) {
            // No guessing about nullable IDs, placeholders or recycled View ownership.
            // Release the route completely rather than consume native input with a partial graph.
            try { discardSnapshot(); } catch (RuntimeException failure) { closeSafely(this); }
            Log.w(TAG, "Search model does not match the pinned genre-row contract");
        }
    }

    private static final class NativeRow {
        final Object nativeModel;
        final long stableId;
        final List<View> views;
        final List<String> ids;

        NativeRow(Object nativeModel, long stableId, List<View> views, List<String> ids) {
            this.nativeModel = nativeModel;
            this.stableId = stableId;
            this.views = views;
            this.ids = ids;
        }
    }

    private NativeRow readRow(Object item) throws ReflectiveOperationException {
        long rowId = modelId.getLong(item);
        List<?> nativeTiles = (List<?>) tileViews.get(item);
        List<?> nativeIds = (List<?>) mediaIds.get(item);
        List<View> views = new ArrayList<>(nativeTiles.size());
        List<String> ids = new ArrayList<>(nativeTiles.size());
        int cursor = 0;
        for (Object nativeTile : nativeTiles) {
            if (!(nativeTile instanceof View)) throw new IllegalArgumentException("Non-View tile");
            View tile = (View) nativeTile;
            String id = null;
            if (tile.hasOnClickListeners()) {
                if (cursor >= nativeIds.size() || !(nativeIds.get(cursor) instanceof String)
                        || !(tile instanceof FrameLayout) || tile.findViewById(ARTWORK) == null) {
                    throw new IllegalArgumentException("Unmatched interactive tile");
                }
                id = (String) nativeIds.get(cursor++);
            }
            views.add(tile);
            ids.add(id);
        }
        if (cursor != nativeIds.size()) throw new IllegalArgumentException("Unmatched media IDs");
        return new NativeRow(item, rowId, views, ids);
    }

    private void refreshModel() throws ReflectiveOperationException {
        List<?> nativeModels = (List<?>) readModels.invoke(epoxyAdapter);
        List<GenreLandingModel.Row> rows = new ArrayList<>();
        Map<Integer, NativeRow> byIndex = new LinkedHashMap<>();
        for (int index = 0; index < nativeModels.size(); index++) {
            Object item = nativeModels.get(index);
            if (!rowType.isInstance(item)) continue;
            NativeRow row = readRow(item);
            for (int column = 0; column < row.ids.size(); column++) {
                evidence.record(row.views.get(column), row.stableId, column, row.ids.get(column));
            }
            rows.add(new GenreLandingModel.Row(index, row.ids));
            byIndex.put(index, row);
        }
        GenreLandingModel next = new GenreLandingModel(rows);
        Map<View, GenreLandingModel.Tile> actual = mountedTiles(byIndex, next);
        boolean same = sameModel(next);
        if (!same) {
            clearBindings();
            model = next;
            adapter.setModel(next.slots());
        }
        // Reconcile only actual mounted, verified native holder tiles. A committed
        // Y0.x may contain freshly created detached views while Epoxy retains the
        // preceding x on a payload bind; no such unattached view becomes a Control.
        for (TileBinding binding : targets.values().toArray(new TileBinding[0])) {
            if (binding.index >= 0 && !actual.containsKey(binding.view)) {
                targets.remove(binding.view);
                binding.close();
            }
        }
        if (!targets.containsKey(field)) bind(field, GenreLandingModel.FIELD, -1);
        for (Map.Entry<View, GenreLandingModel.Tile> item : actual.entrySet()) {
            TileBinding existing = targets.get(item.getKey());
            GenreLandingModel.Tile tile = item.getValue();
            if (existing == null) bind(item.getKey(), tile.key, tile.index);
            else if (!existing.key.equals(tile.key) || existing.index != tile.index) {
                throw new IllegalArgumentException("Mounted holder identity changed");
            } else {
                existing.verified = true;
                existing.bindControl();
                existing.reportBound();
            }
        }
        applyVerifiedRowFocus();
        updateClip();
        if (!nativeRouteVisible()) return;
        if (!regions.isRegistered(region)) {
            region = regions.registerContent(model.graph(null), adapter, GenreLandingModel.FIELD, EXITS);
        } else if (!same) {
            regions.updateContent(region, model.graph(null), GenreLandingModel.FIELD, EXITS);
        }
        regions.setNativeInput(region, false);
        View focused = activity.getCurrentFocus();
        TileBinding binding = targets.get(focused);
        if (binding != null && binding.ready()) regions.focused(region, binding.key);
        regions.reconcile();
        refreshPresentationContext();
    }

    private Map<View, GenreLandingModel.Tile> mountedTiles(Map<Integer, NativeRow> byIndex,
            GenreLandingModel next) throws ReflectiveOperationException {
        Map<View, GenreLandingModel.Tile> actual = new IdentityHashMap<>();
        Map<NavigationGraph.Key, GenreLandingModel.Tile> tileKeys = new LinkedHashMap<>();
        for (GenreLandingModel.Tile tile : next.tiles()) tileKeys.put(tile.key, tile);
        verifiedRows.clear();
        Set<NavigationGraph.Key> seen = new HashSet<>();
        for (View rowView : mountedRoots.keySet().toArray(new View[0])) {
            if (rowView.getParent() != recycler || !rowView.isAttachedToWindow()) continue;
            Object holder = holderForRoot.invoke(recycler, rowView);
            if (holder == null || !holderType.isInstance(holder)) continue;
            Object boundModel = holderModel.get(holder);
            if (!rowType.isInstance(boundModel)) continue;
            int position = ((Number) holderPosition.invoke(holder)).intValue();
            if (position < 0) continue; // Native removal/animation, not a live binding.
            NativeRow row = byIndex.get(position);
            if (row == null || modelId.getLong(boundModel) != row.stableId
                    || !(rowView instanceof LinearLayout)) {
                throw new IllegalArgumentException("Unverified native genre holder");
            }
            LinearLayout children = (LinearLayout) rowView;
            NativeRow bound = boundModel == row.nativeModel ? row : readRow(boundModel);
            if (children.getChildCount() != row.ids.size() || bound.ids.size() != row.ids.size()) {
                throw new IllegalArgumentException("Native row tile count mismatch");
            }
            for (int column = 0; column < row.ids.size(); column++) {
                View tileView = children.getChildAt(column);
                String id = row.ids.get(column);
                if (!evidence.matchesMounted(tileView, row.stableId, column, id,
                            bound.views.get(column), bound.ids.get(column))
                        || tileView.hasOnClickListeners() != (id != null)) {
                    throw new IllegalArgumentException("Native holder retained contradictory tile identity");
                }
                if (id != null) {
                    GenreLandingModel.Tile tile = tileKeys.get(new NavigationGraph.Key(GenreLandingModel.GRID, id));
                    if (tile == null || tile.index != position || tile.column != column
                            || !seen.add(tile.key) || actual.put(tileView, tile) != null) {
                        throw new IllegalArgumentException("Undeclared actual holder tile");
                    }
                }
            }
            verifiedRows.put(rowView, Boolean.TRUE);
        }
        return actual;
    }

    private void applyVerifiedRowFocus() {
        // Native row root is focusable in the stock XML but not a click target.
        // After its tile controls are bound, child controls own D-pad focus.
        // Restore the original row flag at detach/disposal.
        for (View previous : rowFocusable.keySet().toArray(new View[0])) {
            if (!verifiedRows.containsKey(previous)) restoreRowFocus(previous);
        }
        for (View verified : verifiedRows.keySet()) {
            if (!verified.hasOnClickListeners() && !rowFocusable.containsKey(verified)) {
                rowFocusable.put(verified, verified.getFocusable());
                verified.setFocusable(View.NOT_FOCUSABLE);
            }
        }
    }

    private void restoreRowFocus(View row) {
        Integer old = rowFocusable.remove(row);
        if (old != null && row.getFocusable() == View.NOT_FOCUSABLE) row.setFocusable(old);
    }

    private boolean sameModel(GenreLandingModel next) {
        if (model == null || next.tiles().size() != model.tiles().size()) return false;
        for (int i = 0; i < next.tiles().size(); i++) {
            GenreLandingModel.Tile tile = next.tiles().get(i);
            GenreLandingModel.Tile previous = model.tiles().get(i);
            if (!previous.key.equals(tile.key) || previous.index != tile.index
                    || previous.column != tile.column || previous.row != tile.row) return false;
        }
        return true;
    }

    private void bind(View view, NavigationGraph.Key key, int index) {
        if (targets.containsKey(view)) throw new IllegalArgumentException("Duplicate native tile view");
        TileBinding binding = new TileBinding(view, key, index);
        targets.put(view, binding);
        binding.start();
    }

    @Override public void onGlobalFocusChanged(View old, View next) {
        if (closed || model == null) return;
        handler.post(() -> {
            if (closed || !regions.isRegistered(region)) return;
            try {
                TileBinding binding = targets.get(next);
                if (binding != null && binding.ready() && next.isFocused()) regions.focused(region, binding.key);
                regions.reconcile();
                refreshPresentationContext();
            } catch (RuntimeException unavailable) {
                closeSafely(this);
            }
        });
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        refreshPresentationContext();
        if (hasFocus) handler.post(this::refreshPresentationContext);
    }

    private void refreshPresentationContext() {
        presentation.context(!closed && root.hasWindowFocus()
                && regions != null && regions.ownsInput(region), true, reducedMotion());
    }

    private void releaseScope() {
        tileSurface.clear();
        if (regions != null) regions.remove(region);
        region = null;
        presentation.context(false, true, reducedMotion());
    }

    private boolean reducedMotion() { return !ValueAnimator.areAnimatorsEnabled(); }

    private int metric(Method method) {
        try {
            return ((Number) method.invoke(recycler)).intValue();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return 0;
        }
    }

    private int offset() { return Math.max(0, metric(readOffset)); }
    private int maximum() { return Math.max(offset(), metric(readRange) - metric(readExtent)); }

    /** Native layout-coordinate span; ignores the focused artwork drawing scale. */
    private static int unscaledTop(View view, View ancestor) {
        int top = 0;
        View current = view;
        while (current != ancestor) {
            top += current.getTop();
            ViewParent parent = current.getParent();
            if (!(parent instanceof View)) throw new IllegalStateException("View not in declared ancestor");
            current = (View) parent;
            top -= current.getScrollY();
        }
        return top;
    }

    private void updateClipSafely() {
        try { updateClip(); }
        catch (RuntimeException stale) { restoreClip(); }
    }

    private void updateClip() {
        if (!recycler.isLaidOut() || !field.isLaidOut()) return;
        int fieldEnd = unscaledTop(fieldBackground, root) + fieldBackground.getHeight();
        int recyclerTop = unscaledTop(recycler, root);
        // The native list owns its row spacing. Clip between the fixed header
        // plus native gutter and the actual collapsed player, when present.
        int gutter = activity.getResources().getDimensionPixelSize(GRID_GUTTER);
        int clipTop = Math.max(0, Math.min(recycler.getHeight(), fieldEnd + gutter - recyclerTop));
        int clipBottom = recycler.getHeight();
        int player = MiniPlayerOwner.topInWindow(activity);
        if (player >= 0) {
            int[] location = new int[2];
            recycler.getLocationInWindow(location);
            clipBottom = Math.max(clipTop, Math.min(clipBottom, player - location[1]));
        }
        Rect next = new Rect(0, clipTop, recycler.getWidth(), clipBottom);
        if (originalClip != null && !next.intersect(originalClip)) next.setEmpty();
        if (!Objects.equals(recycler.getClipBounds(), next)) recycler.setClipBounds(next);
        activeClip = next;
    }

    /** Reserve the full final scaled first row at the native start, before drawing. */
    private boolean settleFirstGenreRow() {
        if (activeClip == null || activeClip.isEmpty() || model.tiles().isEmpty()
                || recycler.canScrollVertically(-1)) return true;
        if (recycler.isLayoutRequested()) return false;
        int firstIndex = model.tiles().get(0).index;
        double scaledTop = Double.POSITIVE_INFINITY;
        for (TileBinding binding : targets.values()) {
            if (binding.index != firstIndex || !binding.verified || binding.disposed
                    || !binding.view.isLaidOut() || binding.view.getHeight() <= 0
                    || !(binding.view.getParent() instanceof View)
                    || ((View) binding.view.getParent()).getParent() != recycler) continue;
            int top = unscaledTop(binding.view, recycler);
            scaledTop = Math.min(scaledTop, GenreViewportReserve.scaled(top,
                    binding.view.getHeight(), binding.view.getPivotY()).leading);
        }
        if (!Double.isFinite(scaledTop)) return true;
        if (recycler.getPaddingTop() != baseTopPadding + addedTopPadding) {
            baseTopPadding = recycler.getPaddingTop();
            addedTopPadding = 0;
        }
        int next = GenreViewportReserve.firstPadding(baseTopPadding, recycler.getPaddingTop(),
                activeClip.top, scaledTop);
        if (next == recycler.getPaddingTop()) return true;
        addedTopPadding = next - baseTopPadding;
        recycler.setPadding(recycler.getPaddingLeft(), next, recycler.getPaddingRight(),
                recycler.getPaddingBottom());
        return false;
    }

    private void planPlacement(RegisteredComponentAdapter.Control control,
            FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
        if (!(control instanceof NativeViewControl) || request.isCancelled()) return;
        RegisteredComponentAdapter.Plan plan;
        try { plan = measuredPlan((NativeViewControl) control, request); }
        catch (RuntimeException stale) {
            // Native stop/layout may detach a holder; never crash original input dispatch.
            plan = new RegisteredComponentAdapter.Plan(null, null, reducedMotion());
        }
        if (!request.isCancelled()) ready.accept(plan);
    }

    private RegisteredComponentAdapter.Plan measuredPlan(NativeViewControl control, FocusController.Request request) {
        View tile = control.view();
        View artwork = tile.findViewById(ARTWORK);
        if (artwork == null || !tile.isLaidOut() || !artwork.isLaidOut()) {
            return new RegisteredComponentAdapter.Plan(null, null, reducedMotion());
        }
        updateClip();
        if (activeClip == null || activeClip.height() == 0) {
            return new RegisteredComponentAdapter.Plan(null, null, reducedMotion());
        }
        int tileTop = unscaledTop(tile, recycler);
        PositionPlanner.Span viewport = new PositionPlanner.Span(activeClip.top, activeClip.bottom);
        PositionPlanner.Span bounds = GenreViewportReserve.scaled(tileTop, tile.getHeight(), tile.getPivotY());
        double current = offset();
        double max = maximum();
        int artTop = unscaledTop(artwork, recycler);
        PositionPlanner.AxisSnapshot axis = new PositionPlanner.AxisSnapshot(viewport, 0, max, current);
        TileBinding target = targets.get(tile);
        boolean firstAtStart = target != null && !model.tiles().isEmpty()
                && target.index == model.tiles().get(0).index && !recycler.canScrollVertically(-1);
        double preferred = GenreViewportReserve.position(axis,
                new PositionPlanner.Span(artTop, artTop + artwork.getHeight()), bounds,
                request.horizontalWithinRow, firstAtStart);
        if ((preferred < current && !recycler.canScrollVertically(-1))
                || (preferred > current && !recycler.canScrollVertically(1))) {
            preferred = current;
        }
        // Recycler scroll metrics are estimated when row heights vary. During
        // this one settled plan use the same measured artwork's native displacement
        // (not a new candidate search) so each frame moves by actual consumed pixels.
        final double initialOffset = current;
        final double[] last = {current};
        java.util.function.DoubleSupplier consumed = () -> {
            try {
                if (tile.isAttachedToWindow() && artwork.isAttachedToWindow()) {
                    last[0] = Math.max(0, Math.min(max,
                            initialOffset + artTop - unscaledTop(artwork, recycler)));
                }
            } catch (RuntimeException stale) {
                // Cancellation/route exit will stop the pending motion.
            }
            return last[0];
        };
        NativeScrollAxis nativeAxis = new NativeScrollAxis(consumed, () -> max, next -> {
            if (!tile.isAttachedToWindow() || !tile.isFocused()) return;
            int delta = (int) Math.round(next - consumed.getAsDouble());
            if (delta != 0 && recycler.canScrollVertically(delta > 0 ? 1 : -1)) {
                recycler.scrollBy(0, delta);
            }
        });
        return new RegisteredComponentAdapter.Plan(null,
                new PositionController.Placement(nativeAxis, preferred), reducedMotion());
    }

    private void clearBindings() {
        for (TileBinding binding : targets.values().toArray(new TileBinding[0])) {
            try { binding.close(); }
            catch (RuntimeException stale) { Log.w(TAG, "Could not close a native search binding"); }
        }
        targets.clear();
        model = null;
    }

    private void discardSnapshot() {
        releaseScope();
        clearBindings();
        adapter.setModel(Collections.emptyMap());
        for (View row : rowFocusable.keySet().toArray(new View[0])) restoreRowFocus(row);
        restoreClip();
    }

    private void restoreClip() {
        if (activeClip != null && Objects.equals(recycler.getClipBounds(), activeClip)) {
            recycler.setClipBounds(originalClip);
        }
        activeClip = null;
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        OWNERS.remove(fragment, this);
        handler.removeCallbacksAndMessages(null);
        root.removeOnAttachStateChangeListener(this);
        recycler.removeOnLayoutChangeListener(onRecyclerLayout);
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalFocusChangeListener(this);
            observer.removeOnWindowFocusChangeListener(this);
            observer.removeOnPreDrawListener(this);
        }
        observer = null;
        headerPosition.restore();
        if (recycler.getPaddingTop() == baseTopPadding + addedTopPadding) {
            recycler.setPadding(recycler.getPaddingLeft(), baseTopPadding,
                    recycler.getPaddingRight(), recycler.getPaddingBottom());
        }
        try { releaseScope(); }
        catch (RuntimeException ignored) { Log.w(TAG, "Could not release search scope"); }
        try { clearBindings(); }
        catch (RuntimeException ignored) { Log.w(TAG, "Could not release search controls"); }
        for (View row : mountedRoots.keySet().toArray(new View[0])) forgetMountedRoot(row);
        for (View row : rowFocusable.keySet().toArray(new View[0])) {
            try { restoreRowFocus(row); }
            catch (RuntimeException ignored) { Log.w(TAG, "Could not restore search row"); }
        }
        mountedRoots.clear();
        evidence.clear();
        try { if (childListenerAdded) ((List<?>) childListeners.get(recycler)).remove(childListener); }
        catch (ReflectiveOperationException | RuntimeException ignored) {
            Log.w(TAG, "Could not remove pinned child listener");
        }
        try { restoreClip(); }
        catch (RuntimeException ignored) { Log.w(TAG, "Could not restore search clipping"); }
        try { if (modelListenerAdded) removeListener.invoke(controller, modelListener); }
        catch (ReflectiveOperationException | RuntimeException ignored) {
            Log.w(TAG, "Could not remove pinned build listener");
        }
    }

    private final class TileBinding implements AutoCloseable,
            View.OnAttachStateChangeListener, View.OnLayoutChangeListener {
        final View view;
        final NavigationGraph.Key key;
        final int index;
        final int originalFocusable;
        NativeViewControl control;
        boolean disposed;
        boolean verified = true;

        TileBinding(View view, NavigationGraph.Key key, int index) {
            this.view = view;
            this.key = key;
            this.index = index;
            originalFocusable = view.getFocusable();
        }

        void start() {
            view.addOnAttachStateChangeListener(this);
            view.addOnLayoutChangeListener(this);
            view.setFocusable(View.FOCUSABLE);
            if (view.isAttachedToWindow()) bindControl();
        }

        private void bindControl() {
            if (disposed || !verified || control != null || !view.isAttachedToWindow()
                    || !view.isLaidOut() || view.getWidth() <= 0 || view.getHeight() <= 0) return;
            View artwork = index < 0 ? null : view.findViewById(ARTWORK);
            if (index >= 0 && artwork == null) { scheduleRefresh(); return; }
            control = new NativeViewControl(adapter, key, GenreLandingModel.ROUTE,
                    GenreLandingModel.SCOPE, view, () -> {
                        if (disposed || targets.get(view) != this || !view.isFocused()
                                || !view.hasOnClickListeners()) return false;
                        if (index < 0) openingEditor = true;
                        boolean clicked = view.performClick();
                        if (index < 0 && !clicked) openingEditor = false;
                        return clicked;
                    });
            View title = index < 0 ? null : view.findViewById(TILE_TITLE);
            TextView tileTitle = title instanceof TextView && title.getParent() == view ? (TextView) title : null;
            AndroidViewFocusBinding.Drawing drawing = artwork instanceof ImageView && artwork.getParent() == view
                    ? new TileDrawing(view, (ImageView) artwork, tileTitle) : index < 0
                    ? new AndroidViewFocusTint(fieldBackground, ColorStateList.valueOf(Color.rgb(96, 96, 96)))
                    : new AndroidViewFocusBinding.Drawing() {
                        @Override public void present(FocusStyle.Presentation value) {}
                        @Override public void clear() {}
                    };
            control.bindPresentation(presentation, index < 0 ? FocusStyle.Role.TEXT_FIELD
                    : FocusStyle.Role.MEDIA, index < 0 ? null : view,
                    () -> new AndroidViewFocusBinding.Flags(view.isSelected(), false, false, false), drawing,
                    index >= 0 && view.getParent() instanceof View ? (View) view.getParent() : null);
            reportBound();
        }

        boolean ready() { return control != null && control.usable() && view.isLaidOut(); }

        private void reportBound() {
            if (!ready()) return;
            if (index >= 0) indexed.onItemBound(key, index);
            if (!closed && view.isFocused() && regions.isRegistered(region)) regions.focused(region, key);
        }

        @Override public void onViewAttachedToWindow(View v) {
            // A recycled genre holder is not a trusted binding until the next
            // exact holder/model proof; the fixed header is not recyclable.
            if (index >= 0) scheduleRefresh();
            else try { bindControl(); }
            catch (RuntimeException stale) { closeSafely(SearchLandingOwner.this); }
        }
        @Override public void onViewDetachedFromWindow(View v) {
            if (index >= 0) verified = false;
            try {
                if (control != null) control.close();
                control = null;
                scheduleRefresh();
            } catch (RuntimeException stale) {
                closeSafely(SearchLandingOwner.this);
            }
        }
        @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                int oldL, int oldT, int oldR, int oldB) {
            try {
                if (index < 0) updateClipSafely();
                bindControl();
                reportBound();
            } catch (RuntimeException stale) {
                closeSafely(SearchLandingOwner.this);
            }
        }

        @Override public void close() {
            if (disposed) return;
            disposed = true;
            view.removeOnAttachStateChangeListener(this);
            view.removeOnLayoutChangeListener(this);
            try { if (control != null) control.close(); }
            finally {
                control = null;
                if (view.getFocusable() == View.FOCUSABLE) view.setFocusable(originalFocusable);
            }
        }
    }

    /** Dims the native artwork and title without replacing other view state. */
    private final class TileDrawing implements AndroidViewFocusBinding.Drawing {
        private final View tile;
        private final float nativeRadius;
        private final ImageView image;
        private final TextView title;
        private android.graphics.ColorFilter previous;
        private android.graphics.ColorFilter applied;
        private Drawable drawable;
        private ColorStateList originalTitleColors;
        private ColorStateList dimmedTitleColors;

        TileDrawing(View tile, ImageView image, TextView title) {
            this.tile = tile;
            nativeRadius = tile.getResources().getDimension(TILE_CORNER_RADIUS);
            this.image = image;
            this.title = title;
        }

        @Override public void present(FocusStyle.Presentation value) {
            if (value.visualScale > 1 && activeClip != null && !activeClip.isEmpty()
                    && activeClip.equals(recycler.getClipBounds())) {
                tileSurface.show(tile, nativeRadius);
            } else {
                tileSurface.hide(tile);
            }
            if (value.contentBrightness >= 1) {
                clearDim();
                return;
            }
            dimTitle(value.contentBrightness);
            dimArtwork(value.contentBrightness);
        }

        private void dimTitle(double brightness) {
            if (title == null) return;
            ColorStateList colors = title.getTextColors();
            if (colors == dimmedTitleColors) return;
            originalTitleColors = null;
            dimmedTitleColors = null;
            if (colors.isStateful()) return;
            int nativeColor = colors.getDefaultColor();
            int dimmedColor = GenreTileTitleColor.dim(nativeColor, brightness);
            if (dimmedColor == nativeColor) return;
            originalTitleColors = colors;
            dimmedTitleColors = new ColorStateList(new int[][]{new int[0]}, new int[]{dimmedColor});
            title.setTextColor(dimmedTitleColors);
        }

        private void dimArtwork(double brightness) {
            if (applied != null && drawable == image.getDrawable() && image.getColorFilter() == applied) return;
            clearArtwork();
            // Preserve a pre-existing original color treatment instead of overwriting it.
            if (image.getColorFilter() != null) return;
            previous = image.getColorFilter();
            drawable = image.getDrawable();
            float factor = (float) brightness;
            ColorMatrix matrix = new ColorMatrix();
            matrix.setScale(factor, factor, factor, 1);
            applied = new ColorMatrixColorFilter(matrix);
            image.setColorFilter(applied);
        }

        @Override public void clear() {
            tileSurface.hide(tile);
            clearDim();
        }

        private void clearDim() {
            if (dimmedTitleColors != null && title.getTextColors() == dimmedTitleColors) {
                title.setTextColor(originalTitleColors);
            }
            originalTitleColors = null;
            dimmedTitleColors = null;
            clearArtwork();
        }

        private void clearArtwork() {
            if (applied != null && image.getColorFilter() == applied) image.setColorFilter(previous);
            drawable = null;
            applied = null;
            previous = null;
        }
    }
}
