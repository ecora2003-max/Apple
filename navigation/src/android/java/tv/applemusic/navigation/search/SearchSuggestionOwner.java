package tv.applemusic.navigation.search;

import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.visual.FocusStyle;

/** Adds verified native scope tabs and suggestion lists to the existing editor scope. */
public final class SearchSuggestionOwner {
    private static final String PAGER_TAG = "SEARCH_VIEW_PAGER_FRAGMENT_TAG";
    private static final String CLOUD = "com.apple.android.music.search.fragments.viewpager.SearchHintsEpoxyController";
    private static final int ACTIVE_SCOPE_BLUE = 0xff65b2ff;
    private static final Map<Object, SearchSuggestionOwner> BY_EDITOR = new IdentityHashMap<>();
    private static final Map<Object, SearchSuggestionOwner> BY_PAGER = new IdentityHashMap<>();
    private static final Map<Object, String> NATIVE_QUERIES = new IdentityHashMap<>();
    private final Object fragment;
    private final Object editorFragment;
    private final View root;
    private final View pager;
    private final View tabs;
    private final Method currentItem;
    private final Method countTabs;
    private final Method tabAt;
    private final Field tabView;
    private final Map<View, Integer> tabFocusability = new IdentityHashMap<>();
    private final Field tabPosition;
    private final Field indicatorColor;
    private final Method setIndicatorColor;
    private Integer originalIndicatorColor;
    private PinnedSearchHintList cloud;
    private PinnedSearchHintList library;
    private boolean dirty = true;
    private int observedPage = -1;
    private String query;
    private long generation;
    private long publicationFloor = -1;
    private boolean closed;
    private final View.OnLayoutChangeListener tabsLayout =
            (view, l, t, r, b, oldL, oldT, oldR, oldB) -> invalidate();

    public static void attachPager(Object fragment) {
        detachPager(fragment);
        try {
            Object editor = SearchEditorOwner.call(fragment, "getParentFragment");
            if (editor == null || !PAGER_TAG.equals(SearchEditorOwner.call(fragment, "getTag"))
                    || !SearchEditorOwner.hasEditor(editor)) return;
            SearchSuggestionOwner next = new SearchSuggestionOwner(fragment, editor);
            SearchSuggestionOwner old = BY_EDITOR.put(editor, next);
            if (old != null) old.close();
            BY_PAGER.put(fragment, next);
            SearchEditorOwner.invalidateSuggestions(editor);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            detachPager(fragment);
        }
    }

    public static void detachPager(Object fragment) {
        SearchSuggestionOwner owner = BY_PAGER.get(fragment);
        if (owner != null) owner.close();
    }

    public static void attachCloudHints(Object fragment, View recycler, Object controller) {
        if (!(recycler instanceof ViewGroup) || controller == null
                || !CLOUD.equals(controller.getClass().getName())) return;
        try {
            Object pager = SearchEditorOwner.call(fragment, "getParentFragment");
            SearchSuggestionOwner owner = BY_PAGER.get(pager);
            if (owner == null || !"f0".equals(SearchEditorOwner.call(fragment, "getTag"))) return;
            if (owner.cloud != null) owner.cloud.close();
            owner.cloud = new PinnedSearchHintList(fragment, (ViewGroup) recycler, controller, owner::invalidate);
            owner.publicationFloor = -1;
            owner.cloud.start();
            owner.invalidate();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            detachCloudHints(fragment);
        }
    }

    public static void detachCloudHints(Object fragment) {
        for (SearchSuggestionOwner owner : BY_PAGER.values()) {
            if (owner.cloud != null && owner.cloud.fragment == fragment) {
                owner.cloud.close();
                owner.cloud = null;
                owner.invalidate();
            }
        }
    }

    static void attachLibrary(Object fragment, View recycler, Object controller, SearchLibraryHintOwner proof)
            throws ReflectiveOperationException {
        if (!(recycler instanceof ViewGroup)) return;
        SearchSuggestionOwner owner = BY_PAGER.get(SearchEditorOwner.call(fragment, "getParentFragment"));
        if (owner == null || !"f1".equals(SearchEditorOwner.call(fragment, "getTag"))) return;
        if (owner.library != null) owner.library.close();
        owner.library = new PinnedSearchHintList(fragment, (ViewGroup) recycler, controller, owner::invalidate, proof);
        owner.library.start();
        owner.invalidate();
    }

    static void detachLibrary(Object fragment) {
        for (SearchSuggestionOwner owner : BY_PAGER.values()) {
            if (owner.library != null && owner.library.fragment == fragment) {
                owner.library.close();
                owner.library = null;
                owner.invalidate();
            }
        }
    }

    /** Original normalized search text was committed to SearchViewModel in r1. */
    public static void queryChanged(Object editorFragment, String query) {
        if (!SearchEditorOwner.hasEditor(editorFragment)) return;
        NATIVE_QUERIES.put(editorFragment, query);
        SearchSuggestionOwner owner = BY_EDITOR.get(editorFragment);
        if (owner != null) owner.updateQuery(query);
    }

    static SearchSuggestionOwner forEditor(Object editorFragment) { return BY_EDITOR.get(editorFragment); }
    static String currentQuery(Object editorFragment) { return NATIVE_QUERIES.get(editorFragment); }

    static void releaseEditor(Object editorFragment) {
        NATIVE_QUERIES.remove(editorFragment);
        SearchSuggestionOwner owner = BY_EDITOR.get(editorFragment);
        if (owner != null) owner.close();
    }

    private SearchSuggestionOwner(Object fragment, Object editorFragment) throws ReflectiveOperationException {
        this.fragment = fragment;
        this.editorFragment = editorFragment;
        query = currentQuery(editorFragment);
        generation = 1;
        root = (View) SearchEditorOwner.call(fragment, "getView");
        pager = (View) fragment.getClass().getField("f0").get(fragment);
        tabs = (View) fragment.getClass().getField("h0").get(fragment);
        if (root == null || pager == null || !SearchEditorOwner.within(pager, root)) {
            throw new IllegalArgumentException("Pinned search pager unavailable");
        }
        currentItem = pager.getClass().getMethod("getCurrentItem");
        if (tabs == null || !SearchEditorOwner.within(tabs, root)) {
            countTabs = null;
            tabAt = null;
            tabView = null;
            tabPosition = null;
            indicatorColor = null;
            setIndicatorColor = null;
        } else {
            countTabs = tabs.getClass().getMethod("getTabCount");
            tabAt = tabs.getClass().getMethod("h", int.class);
            tabView = tabAt.getReturnType().getField("g");
            tabPosition = tabAt.getReturnType().getField("d");
            indicatorColor = tabs.getClass().getField("M");
            setIndicatorColor = tabs.getClass().getMethod("setSelectedTabIndicatorColor", int.class);
            tabs.addOnLayoutChangeListener(tabsLayout);
        }
    }

    boolean ownsCurrentPage(SearchEditorOwner editor) {
        if (closed || !root.isAttachedToWindow() || !root.isShown()
                || !SearchEditorOwner.within(root, editor.pane)) {
            observedPage = -1;
            return false;
        }
        try {
            int page = (Integer) currentItem.invoke(pager);
            if (observedPage != page) {
                observedPage = page;
                dirty = true;
                if (page != 0 && cloud != null) cloud.suspend();
                if (page != 1 && library != null) library.suspend();
            }
            return page == 0 || page == 1 && library != null && library.hasNativeProof(query);
        } catch (ReflectiveOperationException unavailable) {
            observedPage = -1;
            return false;
        }
    }

    boolean isLibraryPage() { return observedPage == 1; }
    PinnedSearchHintList currentList() { return observedPage == 1 ? library : cloud; }

    boolean isCurrentList(PinnedSearchHintList list) {
        try {
            int page = (Integer) currentItem.invoke(pager);
            return page == 0 && list == cloud || page == 1 && list == library;
        } catch (ReflectiveOperationException unavailable) {
            return false;
        }
    }

    void cancel(FocusController.Request request) {
        if (cloud != null) cloud.indexed.cancel(request);
        if (library != null) library.indexed.cancel(request);
    }

    boolean needsRefresh() {
        return dirty || visibleTabCount() != lastTabCount;
    }

    private int visibleTabCount() {
        if (countTabs == null || !tabs.isShown()) return 0;
        try {
            return (Integer) countTabs.invoke(tabs);
        } catch (ReflectiveOperationException unavailable) {
            return 0;
        }
    }

    private int lastTabCount;

    private void updateQuery(String next) {
        if (Objects.equals(query, next)) return;
        query = next;
        generation++;
        if (cloud != null) {
            publicationFloor = cloud.publication();
            cloud.invalidateModel();
        }
        if (library != null) library.invalidateModel();
        invalidate();
    }

    boolean refresh(SearchEditorOwner editor, boolean hasBack) {
        dirty = false;
        Map<Key, SearchEditorOwner.ItemView> targets = new LinkedHashMap<>();
        List<Key> scopes = new ArrayList<>();
        List<SearchSuggestionModel.Row> rows = Collections.emptyList();
        PinnedSearchHintList list = currentList();
        boolean inLibrary = isLibraryPage();
        try {
            lastTabCount = visibleTabCount();
            readTabs(scopes, targets);
            boolean published = list != null && list.hasNativeProof(query)
                    && (inLibrary || list.publication() > publicationFloor);
            if (published) {
                rows = list.read(editor, query, generation, targets);
            } else if (list != null) {
                list.suspend();
            }
            if (inLibrary && (rows == null || rows.isEmpty())) {
                if (list != null) list.suspend();
                return false;
            }
            editor.applySuggestions(new SearchSuggestionModel(hasBack, scopes,
                    inLibrary ? SearchSuggestionModel.LIBRARY : SearchSuggestionModel.APPLE, rows), targets);
            if (published) list.reportMounted();
            return true;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            if (list != null) list.suspend();
            if (inLibrary) return false;
            editor.applySuggestions(new SearchSuggestionModel(hasBack, Collections.emptyList(), null,
                    Collections.emptyList()), Collections.emptyMap());
            return true;
        }
    }

    private void readTabs(List<Key> scopes, Map<Key, SearchEditorOwner.ItemView> targets)
            throws ReflectiveOperationException {
        Map<View, Boolean> live = new IdentityHashMap<>();
        if (countTabs != null && tabs.isShown()) {
            int count = (Integer) countTabs.invoke(tabs);
            if (count <= 2) {
                for (int index = 0; index < count; index++) {
                    Object tab = tabAt.invoke(tabs, index);
                    if (tab == null || tabPosition.getInt(tab) != index) continue;
                    View view = (View) tabView.get(tab);
                    if (!tabUsable(view)) continue;
                    if (!tabFocusability.containsKey(view)) {
                        tabFocusability.put(view, view.getFocusable());
                        view.setFocusable(View.FOCUSABLE);
                    }
                    live.put(view, true);
                    Key key = index == 0 ? SearchSuggestionModel.APPLE : SearchSuggestionModel.LIBRARY;
                    scopes.add(key);
                    targets.put(key, new SearchEditorOwner.ItemView(view, view, view, FocusStyle.Role.ACTION,
                            () -> tabUsable(view) && view.isFocused() && view.performClick()));
                }
            }
        }
        restoreTabs(live);
        if (!scopes.isEmpty() && originalIndicatorColor == null) {
            originalIndicatorColor = indicatorColor.getInt(tabs);
            setIndicatorColor.invoke(tabs, ACTIVE_SCOPE_BLUE);
        }
    }

    private boolean tabUsable(View view) {
        return view != null && view.isAttachedToWindow() && view.isShown() && view.isEnabled()
                && view.isClickable() && SearchEditorOwner.within(view, tabs);
    }

    void invalidate() {
        dirty = true;
        SearchEditorOwner.invalidateSuggestions(editorFragment);
    }

    private void restoreTabs(Map<View, Boolean> live) {
        tabFocusability.entrySet().removeIf(entry -> {
            View view = entry.getKey();
            if (live.containsKey(view)) return false;
            if (view.getFocusable() == View.FOCUSABLE) view.setFocusable(entry.getValue());
            return true;
        });
    }

    private void close() {
        if (closed) return;
        closed = true;
        BY_EDITOR.remove(editorFragment, this);
        BY_PAGER.remove(fragment, this);
        if (tabs != null) tabs.removeOnLayoutChangeListener(tabsLayout);
        if (originalIndicatorColor != null) {
            try {
                if (indicatorColor.getInt(tabs) == ACTIVE_SCOPE_BLUE) {
                    setIndicatorColor.invoke(tabs, originalIndicatorColor);
                }
            } catch (ReflectiveOperationException ignored) {
                // The actual TabLayout is leaving the window.
            }
        }
        if (cloud != null) cloud.close();
        if (library != null) library.close();
        restoreTabs(Collections.emptyMap());
        SearchEditorOwner.invalidateSuggestions(editorFragment);
    }
}
