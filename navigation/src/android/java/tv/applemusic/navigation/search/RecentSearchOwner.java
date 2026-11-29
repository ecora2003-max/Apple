package tv.applemusic.navigation.search;

import android.animation.ValueAnimator;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.host.NativeScrollAxis;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.host.PinnedRecyclerLayout;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.visual.FocusStyle;

/** Exact Epoxy history provider for the native editor's tagged child fragment. */
final class RecentSearchOwner {
    private static final int LIST = 0x7f0a0987;
    private static final String CONTROLLER = "com.apple.android.music.search2.RecentlySearchedEpoxyController";
    final Object fragment;
    final IndexedContainer indexed;
    private final SearchEditorOwner editor;
    private final ViewGroup recycler;
    private final Object controller;
    private final Object adapter;
    private final Object modelListener;
    private final Object childListener;
    private final Method readModels;
    private final Method addModels;
    private final Method removeModels;
    private final Method addChild;
    private final Field childListeners;
    private final Class<?> titleType;
    private final Class<?> headerType;
    private final Field headerHasClear;
    private final Field headerClearView;
    private final Field modelId;
    private final Field boundModel;
    private final Field modelHolder;
    private final Field titleEntity;
    private final Method titleMenu;
    private final Method titleIsAddMode;
    private final Method mediaId;
    private final Method contentType;
    private final Method persistentId;
    private final Method holderPosition;
    private final Method holderForView;
    private final Method readOffset;
    private final Method readRange;
    private final Method readExtent;
    private final Method isHidden;
    private final Rect originalClip;
    private final Map<View, Integer> nativeFocusability = new IdentityHashMap<>();
    private final View.OnLayoutChangeListener layout = (view, l, t, r, b, ol, ot, or, ob) -> invalidate();
    private Map<Key, SearchEditorOwner.ItemView> activeViews = Collections.emptyMap();
    private Map<Key, View> titleRows = Collections.emptyMap();
    private List<RecentSearchModel.Title> activeTitles = Collections.emptyList();
    private Rect clip;
    private Integer thirdStart;
    private String thirdIdentity;
    private int anchorExtent;
    private volatile boolean dirty = true;
    private boolean wasActive;
    private boolean invokedClear;
    private boolean closed;

    RecentSearchOwner(SearchEditorOwner editor, Object fragment, View recycler, Object controller)
            throws ReflectiveOperationException {
        if (!(recycler instanceof ViewGroup) || recycler.getId() != LIST
                || !CONTROLLER.equals(controller.getClass().getName())) {
            throw new IllegalArgumentException("Unexpected recent history layout");
        }
        this.editor = editor;
        this.fragment = fragment;
        this.recycler = (ViewGroup) recycler;
        this.controller = controller;
        originalClip = recycler.getClipBounds();
        ClassLoader loader = controller.getClass().getClassLoader();
        titleType = Class.forName("Ea.l", false, loader);
        headerType = Class.forName("Ea.j", false, loader);
        Class<?> epoxy = Class.forName("com.airbnb.epoxy.K", false, loader);
        Class<?> model = Class.forName("com.airbnb.epoxy.w", false, loader);
        Class<?> nativeRecycler = Class.forName("androidx.recyclerview.widget.RecyclerView", false, loader);
        Class<?> nativeHolder = Class.forName("androidx.recyclerview.widget.RecyclerView$D", false, loader);
        Class<?> nativeEntity = Class.forName("com.apple.android.music.mediaapi.models.MediaEntity", false, loader);
        Class<?> titleData = Class.forName("Ea.k", false, loader);
        Class<?> headerData = Class.forName("Ea.i", false, loader);
        titleEntity = titleData.getField("x");
        titleIsAddMode = titleData.getMethod("K");
        headerHasClear = headerData.getField("l");
        headerClearView = Class.forName("Ea.i$a", false, loader).getField("c");
        titleMenu = Class.forName("Ea.c", false, loader).getMethod("i");
        mediaId = nativeEntity.getMethod("getId");
        contentType = nativeEntity.getMethod("getContentType");
        persistentId = nativeEntity.getMethod("getPersistentId");
        modelId = model.getField("a");
        boundModel = epoxy.getField("u");
        modelHolder = epoxy.getField("w");
        holderForView = nativeRecycler.getMethod("N", View.class);
        holderPosition = nativeHolder.getMethod("b");
        readOffset = nativeRecycler.getMethod("computeVerticalScrollOffset");
        readRange = nativeRecycler.getMethod("computeVerticalScrollRange");
        readExtent = nativeRecycler.getMethod("computeVerticalScrollExtent");
        isHidden = fragment.getClass().getMethod("isHidden");
        adapter = SearchEditorOwner.call(controller, "getAdapter");
        readModels = adapter.getClass().getMethod("x");
        Class<?> modelListenerType = Class.forName("com.airbnb.epoxy.d0", false, loader);
        addModels = controller.getClass().getMethod("addModelBuildListener", modelListenerType);
        removeModels = controller.getClass().getMethod("removeModelBuildListener", modelListenerType);
        Class<?> childListenerType = Class.forName("androidx.recyclerview.widget.RecyclerView$p", false, loader);
        addChild = nativeRecycler.getMethod("h", childListenerType);
        childListeners = nativeRecycler.getField("i0");
        modelListener = listener(loader, modelListenerType);
        childListener = listener(loader, childListenerType);
        indexed = new IndexedContainer(new PinnedRecyclerLayout(recycler, this::offset,
                new PinnedRecyclerLayout.Placement() {
                    @Override public void plan(RegisteredComponentAdapter.Control control,
                            FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                        if (!request.isCancelled()) ready.accept(position(control, request));
                    }
                    @Override public void cancel(FocusController.Request request) {}
                }));
    }

    private Object listener(ClassLoader loader, Class<?> type) {
        return Proxy.newProxyInstance(loader, new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "RecentSearchOwner";
                default:
                    invalidate();
                    return null;
            }
        });
    }

    void start() throws ReflectiveOperationException {
        addModels.invoke(controller, modelListener);
        addChild.invoke(recycler, childListener);
        recycler.addOnLayoutChangeListener(layout);
        invalidate();
    }

    void invalidate() {
        dirty = true;
        editor.scheduleReconcile();
    }

    boolean active() {
        if (closed || !recycler.isAttachedToWindow() || !recycler.isShown()
                || !SearchEditorOwner.within(recycler, editor.pane)) return false;
        try {
            return Boolean.FALSE.equals(isHidden.invoke(fragment));
        } catch (ReflectiveOperationException unavailable) {
            return false;
        }
    }

    boolean needsRefresh() {
        boolean active = active();
        if (active) {
            updateClip();
            if (thirdStart == null && activeTitles.size() >= 3 && !recycler.canScrollVertically(-1)) {
                measureThird();
            }
        }
        return dirty || active != wasActive;
    }

    void refresh(boolean back) {
        boolean current = active();
        dirty = false;
        wasActive = current;
        if (!current) {
            resetBindings(back);
            return;
        }
        try {
            refreshActive(back);
        } catch (ReflectiveOperationException | RuntimeException mismatch) {
            resetBindings(back);
        }
    }

    private void resetBindings(boolean back) {
        restoreFocusability(Collections.emptyMap());
        restoreClip();
        activeViews = Collections.emptyMap();
        titleRows = Collections.emptyMap();
        activeTitles = Collections.emptyList();
        thirdIdentity = null;
        thirdStart = null;
        editor.apply(new RecentSearchModel(back, -1, activeTitles), activeViews);
    }

    private void refreshActive(boolean back) throws ReflectiveOperationException {
        List<?> models = (List<?>) readModels.invoke(adapter);
        Map<Integer, Row> mounts = readMountedRows(models);
        Map<Integer, String> identities = new HashMap<>();
        Map<String, Integer> multiplicity = new HashMap<>();
        List<RecentSearchModel.Title> titles = new ArrayList<>();
        Map<Key, SearchEditorOwner.ItemView> existing = new LinkedHashMap<>();
        Map<Key, View> measuredRows = new LinkedHashMap<>();
        Map<View, Boolean> wantedFocus = new IdentityHashMap<>();
        for (int index = 0; index < models.size(); index++) {
            Object model = models.get(index);
            if (titleType.isInstance(model)) {
                String id = identity(model);
                if (id != null) {
                    identities.put(index, id);
                    multiplicity.put(id, 1 + multiplicity.getOrDefault(id, 0));
                }
            }
        }
        int clearIndex = -1;
        for (int index = 0; index < models.size(); index++) {
            Object model = models.get(index);
            Row mounted = mounts.get(index);
            if (headerType.isInstance(model) && headerHasClear.getBoolean(model)) {
                if (mounted == null || SearchEditorOwner.isAction(mounted.action)) {
                    if (clearIndex != -1) throw new IllegalArgumentException("Multiple recent headers");
                    clearIndex = index;
                }
                if (mounted != null && SearchEditorOwner.isAction(mounted.action)) {
                    add(existing, wantedFocus, RecentSearchModel.CLEAR, mounted.action, mounted.root,
                            FocusStyle.Role.DESTRUCTIVE);
                }
            } else if (identities.containsKey(index)) {
                String id = identities.get(index);
                if (multiplicity.get(id) > 1) id += "/epoxy:" + modelId.getLong(model);
                boolean available = mounted == null || SearchEditorOwner.isAction(mounted.root);
                boolean mountedAction = mounted != null && SearchEditorOwner.isAction(mounted.action);
                boolean hasMenu = hasMenu(model) && (mounted == null || mountedAction);
                RecentSearchModel.Title title = new RecentSearchModel.Title(id, index, available, hasMenu);
                titles.add(title);
                if (mounted != null) measuredRows.put(title.key, mounted.root);
                if (mounted != null && available) {
                    add(existing, wantedFocus, title.key, mounted.root, mounted.root, FocusStyle.Role.MEDIA);
                    if (hasMenu && mountedAction) add(existing, wantedFocus, title.action(), mounted.action, mounted.root,
                            FocusStyle.Role.ACTION);
                }
            }
        }
        restoreFocusability(wantedFocus);
        RecentSearchModel model = new RecentSearchModel(back, clearIndex, titles);
        activeViews = existing;
        titleRows = measuredRows;
        activeTitles = titles;
        String nextThird = titles.size() < 3 ? null : titles.get(2).key.item;
        if (!Objects.equals(nextThird, thirdIdentity) || recycler.getHeight() != anchorExtent) {
            thirdIdentity = nextThird;
            anchorExtent = recycler.getHeight();
            thirdStart = null;
        }
        updateClip();
        measureThird();
        editor.apply(model, existing);
        for (Map.Entry<Key, SearchEditorOwner.ItemView> binding : existing.entrySet()) {
            View view = binding.getValue().control;
            if (view.isLaidOut() && !view.isLayoutRequested()) {
                indexed.onItemBound(binding.getKey(), model.slots.get(binding.getKey()).index);
            }
        }
        if (invokedClear && titles.isEmpty()) {
            invokedClear = false;
            editor.focusEditor();
        }
    }

    private void measureThird() {
        if (activeTitles.size() < 3 || recycler.canScrollVertically(-1)) return;
        View third = titleRows.get(activeTitles.get(2).key);
        if (third != null && third.isLaidOut() && !third.isLayoutRequested()) {
            thirdStart = third.getTop();
        }
    }

    private Map<Integer, Row> readMountedRows(List<?> models) throws ReflectiveOperationException {
        Map<Integer, Row> mounts = new HashMap<>();
        // Walk only direct children of the proven native adapter. Each control is the
        // exact holder member in the actual title/header class and current model index.
        for (int i = 0; i < recycler.getChildCount(); i++) {
            View row = recycler.getChildAt(i);
            Object holder = holderForView.invoke(recycler, row);
            int index = (Integer) holderPosition.invoke(holder);
            if (index < 0 || index >= models.size() || !boundModel.getDeclaringClass().isInstance(holder)) continue;
            Object expected = models.get(index);
            Object bound = boundModel.get(holder);
            if (bound == null || expected.getClass() != bound.getClass()
                    || modelId.getLong(expected) != modelId.getLong(bound)) continue;
            Object nativeHolder = modelHolder.get(holder);
            View action;
            if (headerType.isInstance(bound)) {
                if (headerHasClear.getBoolean(bound) != headerHasClear.getBoolean(expected)) continue;
                action = (View) headerClearView.get(nativeHolder);
            } else if (titleType.isInstance(bound)) {
                if (!Objects.equals(identity(expected), identity(bound))) continue;
                action = (View) titleMenu.invoke(nativeHolder);
            } else {
                continue;
            }
            if (action != null && !SearchEditorOwner.within(action, row)) continue;
            if (mounts.put(index, new Row(row, action)) != null) {
                throw new IllegalArgumentException("Duplicate recent holder");
            }
        }
        return mounts;
    }

    private String identity(Object model) throws ReflectiveOperationException {
        Object entity = titleEntity.get(model);
        if (entity == null) return null;
        String id = (String) mediaId.invoke(entity);
        Object type = contentType.invoke(entity);
        if (id != null && !id.isEmpty()) return type + "/media:" + id;
        Object persistent = persistentId.invoke(entity);
        return persistent == null ? null : type + "/local:" + persistent;
    }

    private boolean hasMenu(Object model) throws ReflectiveOperationException {
        // Ea.k.J applies this model predicate to the exact Ea.c.i() context button.
        int type = (Integer) contentType.invoke(titleEntity.get(model));
        return (type == 1 || type == 14 || type == 30 || type == 37)
                && Boolean.FALSE.equals(titleIsAddMode.invoke(model));
    }

    private void add(Map<Key, SearchEditorOwner.ItemView> targets, Map<View, Boolean> focusable,
            Key key, View control, View row, FocusStyle.Role role) {
        if (!nativeFocusability.containsKey(control)) {
            nativeFocusability.put(control, control.getFocusable());
            control.setFocusable(View.FOCUSABLE);
        }
        focusable.put(control, true);
        targets.put(key, new SearchEditorOwner.ItemView(control, row, control, role, () -> {
            SearchEditorOwner.ItemView current = activeViews.get(key);
            if (dirty || !active() || current == null || current.control != control
                    || !control.isFocused() || !SearchEditorOwner.isAction(control)) return false;
            if (RecentSearchModel.CLEAR.equals(key)) invokedClear = true;
            return control.performClick();
        }));
    }

    private void restoreFocusability(Map<View, Boolean> live) {
        nativeFocusability.entrySet().removeIf(entry -> {
            View view = entry.getKey();
            if (live.containsKey(view)) return false;
            if (view.getFocusable() == View.FOCUSABLE) view.setFocusable(entry.getValue());
            return true;
        });
    }

    private void updateClip() {
        if (!recycler.isLaidOut()) return;
        int[] listLocation = new int[2];
        int[] paneLocation = new int[2];
        recycler.getLocationInWindow(listLocation);
        editor.pane.getLocationInWindow(paneLocation);
        int localTop = Math.max(0, paneLocation[1] - listLocation[1]);
        int localBottom = Math.min(recycler.getHeight(), paneLocation[1] + editor.pane.getHeight() - listLocation[1]);
        int player = editor.playerTopInWindow();
        if (player >= 0) localBottom = Math.min(localBottom, player - listLocation[1]);
        Rect next = new Rect(0, localTop, recycler.getWidth(), Math.max(localTop, localBottom));
        if (originalClip != null && !next.intersect(originalClip)) next.setEmpty();
        if (!Objects.equals(recycler.getClipBounds(), next)) recycler.setClipBounds(next);
        clip = next;
    }

    private void restoreClip() {
        if (clip != null && Objects.equals(recycler.getClipBounds(), clip)) recycler.setClipBounds(originalClip);
        clip = null;
    }

    int offset() { return metric(readOffset); }

    private int metric(Method method) {
        try {
            return Math.max(0, (Integer) method.invoke(recycler));
        } catch (ReflectiveOperationException unavailable) {
            return 0;
        }
    }

    private RegisteredComponentAdapter.Plan position(RegisteredComponentAdapter.Control control,
            FocusController.Request request) {
        if (!(control instanceof NativeViewControl)) return SearchEditorOwner.noScroll();
        SearchEditorOwner.ItemView item = activeViews.get(request.target.key);
        if (item == null || item.control != ((NativeViewControl) control).view() || !item.row.isLaidOut()) {
            return SearchEditorOwner.noScroll();
        }
        updateClip();
        if (clip == null || clip.height() <= 0) return SearchEditorOwner.noScroll();
        int rowTop = item.row.getTop();
        PositionPlanner.Span row = new PositionPlanner.Span(rowTop, rowTop + item.row.getHeight());
        PositionPlanner.Span viewport = new PositionPlanner.Span(clip.top, clip.bottom);
        double current = offset();
        double max = Math.max(current, metric(readRange) - metric(readExtent));
        PositionPlanner.AxisSnapshot axis = new PositionPlanner.AxisSnapshot(viewport, 0, max, current);
        int titleIndex = ordinal(request.target.key);
        double goal = titleIndex < 0 || thirdStart == null && titleIndex >= 3
                ? PositionPlanner.ensureVisible(axis, row)
                : PositionPlanner.recentThird(axis, titleIndex, activeTitles.size(), row, row,
                        thirdStart == null ? 0 : thirdStart);
        if ((goal < current && !recycler.canScrollVertically(-1))
                || (goal > current && !recycler.canScrollVertically(1))) goal = current;
        DoubleSupplier consumed = () -> Math.max(0,
                Math.min(max, current + rowTop - item.row.getTop()));
        NativeScrollAxis motion = new NativeScrollAxis(consumed, () -> max, target -> {
            if (item.row.getParent() != recycler || !item.control.isFocused()) return;
            int delta = (int) Math.round(target - consumed.getAsDouble());
            if (delta != 0 && recycler.canScrollVertically(delta > 0 ? 1 : -1)) recycler.scrollBy(0, delta);
        });
        return new RegisteredComponentAdapter.Plan(null, new PositionController.Placement(motion, goal),
                !ValueAnimator.areAnimatorsEnabled());
    }

    private int ordinal(Key key) {
        for (int i = 0; i < activeTitles.size(); i++) {
            RecentSearchModel.Title title = activeTitles.get(i);
            if (title.key.equals(key) || title.action().equals(key)) return i;
        }
        return -1;
    }

    void close() {
        if (closed) return;
        closed = true;
        recycler.removeOnLayoutChangeListener(layout);
        restoreFocusability(Collections.emptyMap());
        restoreClip();
        try {
            removeModels.invoke(controller, modelListener);
            List<?> children = (List<?>) childListeners.get(recycler);
            if (children != null) children.remove(childListener);
        } catch (ReflectiveOperationException ignored) {
            // Native fragment teardown will destroy the pinned adapter anyway.
        }
    }

    private static final class Row {
        final View root;
        final View action;
        Row(View root, View action) {
            this.root = root;
            this.action = action;
        }
    }
}
