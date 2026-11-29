package tv.applemusic.navigation.search;

import android.animation.ValueAnimator;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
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

/** Models and real Epoxy holders of the native Apple Music suggestions pane. */
final class PinnedSearchHintList {
    final Object fragment;
    final ViewGroup recycler;
    final IndexedContainer indexed;
    private final Object controller;
    private final Runnable invalidated;
    private final SearchLibraryHintOwner libraryEvidence;
    private final Object adapter;
    private final Field modelId;
    private final Field boundModel;
    private final Field nativeHolder;
    private final Field textHint;
    private final Field textPrefix;
    private final Field mediaEntity;
    private final Field mediaPrefix;
    private final Method searchTerm;
    private final Method mediaId;
    private final Method mediaType;
    private final Method persistentId;
    private final Method mediaMenu;
    private final Method mediaMode;
    private final Method readModels;
    private final Method holderAt;
    private final Method adapterIndex;
    private final Method addModelListener;
    private final Method removeModelListener;
    private final Method addChildListener;
    private final Field childListeners;
    private final Method readOffset;
    private final Method readRange;
    private final Method readExtent;
    private final Class<?> textType;
    private final Class<?> mediaModelType;
    private final Object modelListener;
    private final Object childListener;
    private final View.OnLayoutChangeListener layoutListener = (v, l, t, r, b, ol, ot, or, ob) -> invalidate();
    private final Map<View, Integer> focusability = new IdentityHashMap<>();
    private final Map<Key, SearchEditorOwner.ItemView> currentViews = new LinkedHashMap<>();
    private final Map<Key, Integer> currentSlots = new HashMap<>();
    private boolean closed;
    private volatile boolean modelCurrent;
    private final AtomicLong publishedRevision = new AtomicLong();
    private String query;
    private SearchEditorOwner editor;
    private Object librarySection;
    private Set<Object> libraryEntities;

    PinnedSearchHintList(Object fragment, ViewGroup recycler, Object controller, Runnable invalidated)
            throws ReflectiveOperationException {
        this(fragment, recycler, controller, invalidated, null);
    }

    PinnedSearchHintList(Object fragment, ViewGroup recycler, Object controller, Runnable invalidated,
            SearchLibraryHintOwner libraryEvidence) throws ReflectiveOperationException {
        this.fragment = fragment;
        this.recycler = recycler;
        this.controller = controller;
        this.invalidated = invalidated;
        this.libraryEvidence = libraryEvidence;
        ClassLoader loader = controller.getClass().getClassLoader();
        Class<?> rootRecycler = Class.forName("androidx.recyclerview.widget.RecyclerView", false, loader);
        Class<?> rootHolder = Class.forName("androidx.recyclerview.widget.RecyclerView$D", false, loader);
        Class<?> epoxyHolder = Class.forName("com.airbnb.epoxy.K", false, loader);
        Class<?> epoxyModel = Class.forName("com.airbnb.epoxy.w", false, loader);
        Class<?> entity = Class.forName("com.apple.android.music.mediaapi.models.MediaEntity", false, loader);
        Class<?> hint = Class.forName("com.apple.android.music.mediaapi.models.Search2Hint", false, loader);
        Class<?> hintText = Class.forName("Ea.d", false, loader);
        Class<?> hintMedia = Class.forName("Ea.f", false, loader);
        textType = Class.forName("Ea.e", false, loader);
        mediaModelType = Class.forName("Ea.g", false, loader);
        textHint = hintText.getField("k");
        textPrefix = hintText.getField("l");
        mediaEntity = hintMedia.getField("x");
        mediaPrefix = hintMedia.getField("U");
        mediaMode = hintMedia.getMethod("K");
        searchTerm = hint.getMethod("getSearchTerm");
        mediaType = entity.getMethod("getContentType");
        mediaId = entity.getMethod("getId");
        persistentId = entity.getMethod("getPersistentId");
        mediaMenu = Class.forName("Ea.c", false, loader).getMethod("i");
        modelId = epoxyModel.getField("a");
        boundModel = epoxyHolder.getField("u");
        nativeHolder = epoxyHolder.getField("w");
        holderAt = rootRecycler.getMethod("N", View.class);
        adapterIndex = rootHolder.getMethod("b");
        readOffset = rootRecycler.getMethod("computeVerticalScrollOffset");
        readRange = rootRecycler.getMethod("computeVerticalScrollRange");
        readExtent = rootRecycler.getMethod("computeVerticalScrollExtent");
        Class<?> changes = Class.forName("com.airbnb.epoxy.d0", false, loader);
        addModelListener = controller.getClass().getMethod("addModelBuildListener", changes);
        removeModelListener = controller.getClass().getMethod("removeModelBuildListener", changes);
        Class<?> children = Class.forName("androidx.recyclerview.widget.RecyclerView$p", false, loader);
        addChildListener = rootRecycler.getMethod("h", children);
        childListeners = rootRecycler.getField("i0");
        adapter = SearchEditorOwner.call(controller, "getAdapter");
        if (adapter != SearchEditorOwner.call(recycler, "getAdapter")) {
            throw new IllegalArgumentException("Native cloud hint adapter does not match controller");
        }
        readModels = adapter.getClass().getMethod("x");
        modelListener = listener(changes, true);
        childListener = listener(children, false);
        indexed = new IndexedContainer(new PinnedRecyclerLayout(recycler, this::offset,
                new PinnedRecyclerLayout.Placement() {
                    @Override public void plan(RegisteredComponentAdapter.Control control,
                            FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                        if (!request.isCancelled()) ready.accept(measuredPlan(control, request));
                    }
                    @Override public void cancel(FocusController.Request request) {}
                }));
    }

    private Object listener(Class<?> type, boolean model) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "PinnedSearchHintList";
                default:
                    if (model) {
                        modelCurrent = false;
                        publishedRevision.incrementAndGet();
                    }
                    invalidate();
                    return null;
            }
        });
    }

    void start() throws ReflectiveOperationException {
        addModelListener.invoke(controller, modelListener);
        addChildListener.invoke(recycler, childListener);
        recycler.addOnLayoutChangeListener(layoutListener);
    }

    private void invalidate() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            new Handler(Looper.getMainLooper()).post(this::invalidate);
            return;
        }
        invalidated.run();
    }

    long publication() { return publishedRevision.get(); }

    void invalidateModel() { modelCurrent = false; }

    boolean hasNativeProof(String term) {
        return recycler.isShown() && recycler.isAttachedToWindow()
                && (libraryEvidence == null || libraryEvidence.provenSection(term) != null);
    }

    List<SearchSuggestionModel.Row> read(SearchEditorOwner editor, String nativeQuery, long generation,
            Map<Key, SearchEditorOwner.ItemView> views) throws ReflectiveOperationException {
        this.editor = editor;
        query = nativeQuery;
        if (libraryEvidence != null) {
            librarySection = libraryEvidence.provenSection(nativeQuery);
            if (librarySection == null) return null;
            libraryEntities = libraryEvidence.entityInstances(librarySection);
        }
        List<?> models = (List<?>) readModels.invoke(adapter);
        Map<Integer, Mounted> mounted = mounts(models);
        List<SearchSuggestionModel.Row> rows = new ArrayList<>();
        currentViews.clear();
        currentSlots.clear();
        Map<View, Boolean> active = new IdentityHashMap<>();
        Map<String, Integer> occurrences = new HashMap<>();
        Map<Integer, String> ids = new HashMap<>();
        for (int i = 0; i < models.size(); i++) {
            String id = key(models.get(i), nativeQuery);
            if (id == null && libraryEvidence != null) return null;
            if (id != null) {
                ids.put(i, id);
                occurrences.put(id, 1 + occurrences.getOrDefault(id, 0));
            }
        }
        for (int i = 0; i < models.size(); i++) {
            String id = ids.get(i);
            if (id == null) continue;
            Object model = models.get(i);
            if (occurrences.get(id) > 1) id += "/native:" + modelId.getLong(model);
            Mounted holder = mounted.get(i);
            if (holder != null && !SearchEditorOwner.isAction(holder.row)) continue;
            boolean media = mediaModelType.isInstance(model);
            boolean menu = media && hasMenu(model)
                    && (holder == null || SearchEditorOwner.isAction(holder.menu));
            SearchSuggestionModel.Row row = new SearchSuggestionModel.Row(generation, id, i, menu);
            rows.add(row);
            if (holder != null) {
                bind(active, row.key, holder.row, holder.row, i, media ? FocusStyle.Role.MEDIA : FocusStyle.Role.ACTION);
                if (menu) bind(active, row.action(), holder.menu, holder.row, i, FocusStyle.Role.ACTION);
            }
        }
        restoreFocusability(active);
        views.putAll(currentViews);
        modelCurrent = true;
        return rows;
    }

    void reportMounted() {
        for (Map.Entry<Key, SearchEditorOwner.ItemView> entry : currentViews.entrySet()) {
            View view = entry.getValue().control;
            if (view.isLaidOut() && !view.isLayoutRequested()) {
                indexed.onItemBound(entry.getKey(), currentSlots.get(entry.getKey()));
            }
        }
    }

    private void bind(Map<View, Boolean> live, Key key, View view, View row, int index, FocusStyle.Role role) {
        if (!focusability.containsKey(view)) {
            focusability.put(view, view.getFocusable());
            view.setFocusable(View.FOCUSABLE);
        }
        live.put(view, true);
        currentSlots.put(key, index);
        currentViews.put(key, new SearchEditorOwner.ItemView(view, row, view, role, () -> {
            SearchEditorOwner.ItemView current = currentViews.get(key);
            return modelCurrent && editor.isCurrentSuggestionList(this)
                    && current != null && current.control == view && view.isFocused()
                    && SearchEditorOwner.isAction(view) && query.equals(editor.currentNativeQuery())
                    && (libraryEvidence == null || libraryEvidence.provenSection(query) == librarySection)
                    && view.performClick();
        }));
    }

    private boolean hasMenu(Object model) throws ReflectiveOperationException {
        // Ea.f.J writes the visibility of the exact Ea.c.i() context control.
        int type = (Integer) mediaType.invoke(mediaEntity.get(model));
        return (type == 1 || type == 2 || type == 14 || type == 27 || type == 30)
                && Boolean.FALSE.equals(mediaMode.invoke(model));
    }

    private String key(Object model, String term) throws ReflectiveOperationException {
        if (term == null || term.isEmpty()) return null;
        if (libraryEvidence == null && textType.isInstance(model) && term.equals(textPrefix.get(model))) {
            Object hint = textHint.get(model);
            String value = hint == null ? null : (String) searchTerm.invoke(hint);
            return value == null || value.isEmpty() ? null : "query:" + value;
        }
        if (mediaModelType.isInstance(model)
                && (libraryEvidence != null || term.equals(mediaPrefix.get(model)))) {
            Object item = mediaEntity.get(model);
            if (item == null || libraryEvidence != null && !libraryEntities.contains(item)) return null;
            Object scope = mediaType.invoke(item);
            String prefix = libraryEvidence == null ? "" : "library/";
            String id = (String) mediaId.invoke(item);
            if (id != null && !id.isEmpty()) return prefix + scope + "/media:" + id;
            Object local = persistentId.invoke(item);
            return local == null ? null : prefix + scope + "/local:" + local;
        }
        return null;
    }

    private Map<Integer, Mounted> mounts(List<?> models) throws ReflectiveOperationException {
        Map<Integer, Mounted> result = new HashMap<>();
        for (int i = 0; i < recycler.getChildCount(); i++) {
            View row = recycler.getChildAt(i);
            Object holder = holderAt.invoke(recycler, row);
            if (!boundModel.getDeclaringClass().isInstance(holder)) continue;
            int index = (Integer) adapterIndex.invoke(holder);
            if (index < 0 || index >= models.size()) continue;
            Object expected = models.get(index);
            Object bound = boundModel.get(holder);
            if (bound == null || expected.getClass() != bound.getClass() || !expected.equals(bound)
                    || modelId.getLong(expected) != modelId.getLong(bound)
                    || !Objects.equals(key(expected, query), key(bound, query))) continue;
            if (!textType.isInstance(bound) && !mediaModelType.isInstance(bound)) continue;
            Object binding = nativeHolder.get(holder);
            View menu = mediaModelType.isInstance(bound) && binding != null
                    ? (View) mediaMenu.invoke(binding) : null;
            if (menu != null && !SearchEditorOwner.within(menu, row)) continue;
            if (result.put(index, new Mounted(row, menu)) != null) {
                throw new IllegalArgumentException("Ambiguous cloud suggestion holder");
            }
        }
        return result;
    }

    private RegisteredComponentAdapter.Plan measuredPlan(RegisteredComponentAdapter.Control control,
            FocusController.Request request) {
        SearchEditorOwner.ItemView item = currentViews.get(request.target.key);
        if (!(control instanceof NativeViewControl) || item == null
                || item.control != ((NativeViewControl) control).view() || !item.row.isLaidOut()) {
            return SearchEditorOwner.noScroll();
        }
        int top = item.row.getTop();
        int[] location = new int[2];
        recycler.getLocationInWindow(location);
        int player = editor.playerTopInWindow();
        int bottom = player < 0 ? recycler.getHeight() : Math.min(recycler.getHeight(), player - location[1]);
        if (bottom <= 0) return SearchEditorOwner.noScroll();
        double current = offset();
        double max = Math.max(current, metric(readRange) - metric(readExtent));
        PositionPlanner.AxisSnapshot axis = new PositionPlanner.AxisSnapshot(new PositionPlanner.Span(0, bottom),
                0, max, current);
        PositionPlanner.Span row = new PositionPlanner.Span(top, top + item.row.getHeight());
        double goal = PositionPlanner.ensureVisible(axis, row);
        NativeScrollAxis motion = new NativeScrollAxis(() -> Math.max(0, Math.min(max,
                current + top - item.row.getTop())), () -> max, next -> {
            if (!modelCurrent || !editor.isCurrentSuggestionList(this)
                    || item.row.getParent() != recycler || !item.control.isFocused()) return;
            int delta = (int) Math.round(next - current - top + item.row.getTop());
            if (delta != 0 && recycler.canScrollVertically(delta > 0 ? 1 : -1)) recycler.scrollBy(0, delta);
        });
        return new RegisteredComponentAdapter.Plan(null, new PositionController.Placement(motion, goal),
                !ValueAnimator.areAnimatorsEnabled());
    }

    int offset() { return metric(readOffset); }

    private int metric(Method read) {
        try {
            return Math.max(0, (Integer) read.invoke(recycler));
        } catch (ReflectiveOperationException unavailable) {
            return 0;
        }
    }

    void suspend() {
        modelCurrent = false;
        currentViews.clear();
        currentSlots.clear();
        librarySection = null;
        libraryEntities = null;
        restoreFocusability(java.util.Collections.emptyMap());
    }

    private void restoreFocusability(Map<View, Boolean> active) {
        focusability.entrySet().removeIf(entry -> {
            View view = entry.getKey();
            if (active.containsKey(view)) return false;
            if (view.getFocusable() == View.FOCUSABLE) view.setFocusable(entry.getValue());
            return true;
        });
    }

    void close() {
        if (closed) return;
        closed = true;
        suspend();
        recycler.removeOnLayoutChangeListener(layoutListener);
        try {
            removeModelListener.invoke(controller, modelListener);
            List<?> children = (List<?>) childListeners.get(recycler);
            if (children != null) children.remove(childListener);
        } catch (ReflectiveOperationException ignored) {
            // The native fragment owns adapter teardown.
        }
    }

    private static final class Mounted {
        final View row;
        final View menu;
        Mounted(View row, View menu) {
            this.row = row;
            this.menu = menu;
        }
    }
}
