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

/** One real SearchResultsEpoxyController and its exact mounted native result holders. */
final class NativeResultPage {
    private static final String CONTROLLER =
            "com.apple.android.music.search.fragments.viewpager.SearchResultsEpoxyController";
    private static final int LIST_ID = 0x7f0a0988;
    private static final int ROW_GAP = 0x7f0703c2;
    final Object fragment;
    final ViewGroup list;
    final IndexedContainer indexed;
    private final SearchResultBodyOwner owner;
    private final Object controller;
    private final Object adapter;
    private final Field category;
    private final Field modelId;
    private final Field boundModel;
    private final Field boundHolder;
    private final Field compactEntity;
    private final Field standardEntity;
    private final Method compactIsAddMode;
    private final Method standardIsAddMode;
    private final Method mediaId;
    private final Method mediaPersistentId;
    private final Method mediaType;
    private final Method optionsView;
    private final Method holderFor;
    private final Method indexOf;
    private final Method publishedModels;
    private final Method addModelListener;
    private final Method removeModelListener;
    private final Method addChildListener;
    private final Field childListeners;
    private final Method nativeOffset;
    private final Method nativeRange;
    private final Method nativeExtent;
    private final Class<?> compact;
    private final Class<?> standard;
    private final Object modelsChanged;
    private final Object childrenChanged;
    private final View.OnLayoutChangeListener layoutChanged = (view, l, t, r, b, ol, ot, or, ob) -> ownerChanged();
    private final Map<View, Integer> focusable = new IdentityHashMap<>();
    private final Map<Key, SearchEditorOwner.ItemView> active = new LinkedHashMap<>();
    private final Map<Key, Integer> bindingIndices = new HashMap<>();
    private final Rect originalClip;
    private Rect activeClip;
    private boolean closed;
    private volatile boolean publishedCurrent;
    private final View.OnAttachStateChangeListener lifetime = new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View view) { ownerChanged(); }
        @Override public void onViewDetachedFromWindow(View view) { SearchResultBodyOwner.detach(fragment); }
    };

    NativeResultPage(SearchResultBodyOwner owner, Object fragment, View recycler, Object controller)
            throws ReflectiveOperationException {
        if (!(recycler instanceof ViewGroup) || recycler.getId() != LIST_ID || controller == null
                || !CONTROLLER.equals(controller.getClass().getName())) {
            throw new IllegalArgumentException("Unexpected result recycler/controller");
        }
        this.owner = owner;
        this.fragment = fragment;
        this.list = (ViewGroup) recycler;
        this.controller = controller;
        originalClip = recycler.getClipBounds();
        ClassLoader loader = controller.getClass().getClassLoader();
        Class<?> epoxyModel = Class.forName("com.airbnb.epoxy.w", false, loader);
        Class<?> epoxyHolder = Class.forName("com.airbnb.epoxy.K", false, loader);
        Class<?> recyclerClass = Class.forName("androidx.recyclerview.widget.RecyclerView", false, loader);
        Class<?> holderClass = Class.forName("androidx.recyclerview.widget.RecyclerView$D", false, loader);
        Class<?> entity = Class.forName("com.apple.android.music.mediaapi.models.MediaEntity", false, loader);
        Class<?> compactData = Class.forName("Ea.f", false, loader);
        Class<?> standardData = Class.forName("Ea.m", false, loader);
        compact = Class.forName("Ea.g", false, loader);
        standard = Class.forName("Ea.n", false, loader);
        compactEntity = compactData.getField("x");
        standardEntity = standardData.getField("x");
        compactIsAddMode = compactData.getMethod("K");
        standardIsAddMode = standardData.getMethod("K");
        optionsView = Class.forName("Ea.c", false, loader).getMethod("i");
        mediaType = entity.getMethod("getContentType");
        mediaId = entity.getMethod("getId");
        mediaPersistentId = entity.getMethod("getPersistentId");
        modelId = epoxyModel.getField("a");
        boundModel = epoxyHolder.getField("u");
        boundHolder = epoxyHolder.getField("w");
        holderFor = recyclerClass.getMethod("N", View.class);
        indexOf = holderClass.getMethod("b");
        nativeOffset = recyclerClass.getMethod("computeVerticalScrollOffset");
        nativeRange = recyclerClass.getMethod("computeVerticalScrollRange");
        nativeExtent = recyclerClass.getMethod("computeVerticalScrollExtent");
        Class<?> models = Class.forName("com.airbnb.epoxy.d0", false, loader);
        Class<?> children = Class.forName("androidx.recyclerview.widget.RecyclerView$p", false, loader);
        addModelListener = controller.getClass().getMethod("addModelBuildListener", models);
        removeModelListener = controller.getClass().getMethod("removeModelBuildListener", models);
        addChildListener = recyclerClass.getMethod("h", children);
        childListeners = recyclerClass.getField("i0");
        modelsChanged = listener(models, true);
        childrenChanged = listener(children, false);
        category = controller.getClass().getDeclaredField("mSearchSectionType");
        category.setAccessible(true);
        adapter = SearchEditorOwner.call(controller, "getAdapter");
        if (adapter != SearchEditorOwner.call(recycler, "getAdapter")) {
            throw new IllegalArgumentException("Result controller does not own the native adapter");
        }
        publishedModels = adapter.getClass().getMethod("x");
        indexed = new IndexedContainer(new PinnedRecyclerLayout(recycler, this::offset,
                new PinnedRecyclerLayout.Placement() {
                    @Override public void plan(RegisteredComponentAdapter.Control control,
                            FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                        if (!request.isCancelled()) ready.accept(place(control, request));
                    }
                    @Override public void cancel(FocusController.Request request) {}
                }));
    }

    void start() throws ReflectiveOperationException {
        addModelListener.invoke(controller, modelsChanged);
        addChildListener.invoke(list, childrenChanged);
        list.addOnLayoutChangeListener(layoutChanged);
        list.addOnAttachStateChangeListener(lifetime);
    }

    boolean visible() { return !closed && list.isAttachedToWindow() && list.isShown(); }

    String section() throws ReflectiveOperationException {
        Object nativeCategory = category.get(controller);
        return nativeCategory instanceof Enum<?> ? ((Enum<?>) nativeCategory).name() : null;
    }

    private Object listener(Class<?> type, boolean modelChange) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "NativeResultPage";
                default:
                    if (modelChange) publishedCurrent = false;
                    ownerChanged();
                    return null;
            }
        });
    }

    private void ownerChanged() { owner.invalidate(); }

    List<SearchResultBodyModel.Row> read(String section, Map<Key, SearchEditorOwner.ItemView> views)
            throws ReflectiveOperationException {
        publishedCurrent = false;
        List<?> current = (List<?>) publishedModels.invoke(adapter);
        List<SearchResultBodyModel.Row> data = new ArrayList<>();
        Map<Integer, String> ids = new HashMap<>();
        Map<String, Integer> multiplicity = new HashMap<>();
        for (int index = 0; index < current.size(); index++) {
            Object model = current.get(index);
            // Mixed or unverified result variants remain an entirely native list.
            if (!compact.isInstance(model) && !standard.isInstance(model)) return null;
            String id = identity(model);
            if (id == null) return null;
            ids.put(index, id);
            multiplicity.put(id, multiplicity.getOrDefault(id, 0) + 1);
        }
        Map<Integer, Holder> mounts = readMounts(current);
        Map<View, Boolean> live = new IdentityHashMap<>();
        active.clear();
        bindingIndices.clear();
        for (int index = 0; index < current.size(); index++) {
            Object model = current.get(index);
            String id = ids.get(index);
            if (multiplicity.get(id) > 1) id += "/instance:" + modelId.getLong(model);
            Holder holder = mounts.get(index);
            if (holder != null && !SearchEditorOwner.isAction(holder.row)) continue;
            boolean options = hasOptions(model) && (holder == null || SearchEditorOwner.isAction(holder.options));
            SearchResultBodyModel.Row row = new SearchResultBodyModel.Row(section + "/" + id, index, options);
            data.add(row);
            if (holder != null) {
                bind(live, row.key, holder.row, holder.row, index, FocusStyle.Role.MEDIA);
                if (options) bind(live, row.action(), holder.options, holder.row, index, FocusStyle.Role.ACTION);
            }
        }
        restoreFocusable(live);
        views.putAll(active);
        publishedCurrent = true;
        return data;
    }

    private void bind(Map<View, Boolean> live, Key key, View view, View row, int index, FocusStyle.Role role) {
        if (!focusable.containsKey(view)) {
            focusable.put(view, view.getFocusable());
            view.setFocusable(View.FOCUSABLE);
        }
        live.put(view, true);
        bindingIndices.put(key, index);
        active.put(key, new SearchEditorOwner.ItemView(view, row, view, role, () -> {
            SearchEditorOwner.ItemView current = active.get(key);
            return publishedCurrent && owner.current(this) && current != null && current.control == view
                    && view.isFocused() && SearchEditorOwner.isAction(view) && owner.invoke(this, key, view);
        }));
    }

    void reportMounted() {
        for (Map.Entry<Key, SearchEditorOwner.ItemView> item : active.entrySet()) {
            View view = item.getValue().control;
            if (view.isLaidOut() && !view.isLayoutRequested()) {
                indexed.onItemBound(item.getKey(), bindingIndices.get(item.getKey()));
            }
        }
    }

    private Object entity(Object model) throws ReflectiveOperationException {
        return (compact.isInstance(model) ? compactEntity : standardEntity).get(model);
    }

    private String identity(Object model) throws ReflectiveOperationException {
        Object item = entity(model);
        if (item == null) return null;
        Object type = mediaType.invoke(item);
        Object id = mediaId.invoke(item);
        if (id instanceof String && !((String) id).isEmpty()) return type + "/media:" + id;
        Object local = mediaPersistentId.invoke(item);
        return local == null ? null : type + "/local:" + local;
    }

    private boolean hasOptions(Object model) throws ReflectiveOperationException {
        // Ea.f.J and Ea.m.J use these content types and the original add-mode predicate for Ea.c.i().
        int type = (Integer) mediaType.invoke(entity(model));
        Method isAddMode = compact.isInstance(model) ? compactIsAddMode : standardIsAddMode;
        return (type == 1 || type == 2 || type == 14 || type == 27 || type == 30)
                && Boolean.FALSE.equals(isAddMode.invoke(model));
    }

    private Map<Integer, Holder> readMounts(List<?> current) throws ReflectiveOperationException {
        Map<Integer, Holder> mounts = new HashMap<>();
        for (int child = 0; child < list.getChildCount(); child++) {
            View row = list.getChildAt(child);
            Object holder = holderFor.invoke(list, row);
            if (!boundModel.getDeclaringClass().isInstance(holder)) continue;
            int index = (Integer) indexOf.invoke(holder);
            if (index < 0 || index >= current.size()) continue;
            Object declared = current.get(index);
            Object bound = boundModel.get(holder);
            if (bound == null || bound.getClass() != declared.getClass() || !bound.equals(declared)
                    || modelId.getLong(bound) != modelId.getLong(declared)
                    || !Objects.equals(identity(bound), identity(declared))) continue;
            Object binding = boundHolder.get(holder);
            if (binding == null) continue;
            View options = (View) optionsView.invoke(binding);
            if (options != null && !SearchEditorOwner.within(options, row)) continue;
            if (mounts.put(index, new Holder(row, options)) != null) {
                throw new IllegalArgumentException("More than one native result holder for a position");
            }
        }
        return mounts;
    }

    void clip(int upperWindow, int lowerWindow) {
        if (!list.isLaidOut()) return;
        int[] position = new int[2];
        list.getLocationInWindow(position);
        int top = upperWindow < 0 ? 0 : Math.max(0, Math.min(list.getHeight(), upperWindow - position[1]));
        int bottom = lowerWindow < 0 ? list.getHeight() : Math.min(list.getHeight(), lowerWindow - position[1]);
        Rect next = new Rect(0, top, list.getWidth(), Math.max(top, bottom));
        if (originalClip != null && !next.intersect(originalClip)) next.setEmpty();
        if (!Objects.equals(list.getClipBounds(), next)) list.setClipBounds(next);
        activeClip = next;
    }

    private RegisteredComponentAdapter.Plan place(RegisteredComponentAdapter.Control control,
            FocusController.Request request) {
        SearchEditorOwner.ItemView item = active.get(request.target.key);
        if (!(control instanceof NativeViewControl) || item == null
                || item.control != ((NativeViewControl) control).view()
                || !item.row.isLaidOut() || activeClip == null || activeClip.height() <= 0) {
            return SearchEditorOwner.noScroll();
        }
        int start = item.row.getTop();
        double current = offset();
        double max = Math.max(current, metric(nativeRange) - metric(nativeExtent));
        PositionPlanner.AxisSnapshot axis = new PositionPlanner.AxisSnapshot(
                new PositionPlanner.Span(activeClip.top, activeClip.bottom), 0, max, current);
        PositionPlanner.Span row = new PositionPlanner.Span(start, start + item.row.getHeight());
        int gap = list.getResources().getDimensionPixelSize(ROW_GAP);
        double target = PositionPlanner.rowBottom(axis, row, row, gap);
        NativeScrollAxis motion = new NativeScrollAxis(() -> Math.max(0, Math.min(max,
                current + start - item.row.getTop())), () -> max, next -> {
            if (!publishedCurrent || !owner.current(this) || item.row.getParent() != list
                    || !item.control.isFocused()) return;
            int delta = (int) Math.round(next - current - start + item.row.getTop());
            if (delta != 0 && list.canScrollVertically(delta > 0 ? 1 : -1)) list.scrollBy(0, delta);
        });
        return new RegisteredComponentAdapter.Plan(null, new PositionController.Placement(motion, target),
                !ValueAnimator.areAnimatorsEnabled());
    }

    int offset() { return metric(nativeOffset); }

    private int metric(Method method) {
        try {
            return Math.max(0, (Integer) method.invoke(list));
        } catch (ReflectiveOperationException unavailable) {
            return 0;
        }
    }

    void releaseBindings() {
        publishedCurrent = false;
        active.clear();
        bindingIndices.clear();
        restoreFocusable(Collections.emptyMap());
        if (activeClip != null && Objects.equals(list.getClipBounds(), activeClip)) list.setClipBounds(originalClip);
        activeClip = null;
    }

    private void restoreFocusable(Map<View, Boolean> live) {
        focusable.entrySet().removeIf(item -> {
            View view = item.getKey();
            if (live.containsKey(view)) return false;
            if (view.getFocusable() == View.FOCUSABLE) view.setFocusable(item.getValue());
            return true;
        });
    }

    void close() {
        if (closed) return;
        closed = true;
        releaseBindings();
        list.removeOnLayoutChangeListener(layoutChanged);
        list.removeOnAttachStateChangeListener(lifetime);
        try {
            removeModelListener.invoke(controller, modelsChanged);
            List<?> listeners = (List<?>) childListeners.get(list);
            if (listeners != null) listeners.remove(childrenChanged);
        } catch (ReflectiveOperationException ignored) {
            // The original page owns the native adapter teardown.
        }
    }

    private static final class Holder {
        final View row;
        final View options;
        Holder(View row, View options) {
            this.row = row;
            this.options = options;
        }
    }
}
