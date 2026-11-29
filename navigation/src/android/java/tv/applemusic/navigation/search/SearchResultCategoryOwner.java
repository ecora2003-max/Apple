package tv.applemusic.navigation.search;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.AndroidViewFocusTint;
import tv.applemusic.navigation.visual.FocusStyle;
import tv.applemusic.navigation.visual.NativeFocusBinding;

/** Exact horizontal relationships on the native, dynamically populated results category bar. */
public final class SearchResultCategoryOwner
        implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
    private static final int TAB_LAYOUT = 0x7f0a0a9a;
    private static final int ACTIVE_TAB_BLUE = 0xff65b2ff;
    private static final String CATEGORY = "z9.f";
    private static final String PAGER_ADAPTER =
            "com.apple.android.music.search.fragments.viewpager.Search2ResultsPagerFragment$a";
    private static final String TAB_VIEW = "com.google.android.material.tabs.TabLayout$i";
    private static final Map<Object, SearchResultCategoryOwner> OWNERS = new IdentityHashMap<>();

    private final Object fragment;
    private final Activity activity;
    private final View root;
    private final View pager;
    private final View tabs;
    private final Field nativeAdapter;
    private final Field nativeCategories;
    private final Field tabPosition;
    private final Field tabView;
    private final Field indicatorColor;
    private final Method setIndicatorColor;
    private final Method tabCount;
    private final Method tabAt;
    private final Method currentAdapter;
    private final List<CategoryView> current = new ArrayList<>();
    private ViewTreeObserver observer;
    private Integer originalIndicator;
    private List<String> identities = Collections.emptyList();
    private boolean rtl;
    private boolean closed;

    public static void attach(Object fragment) {
        detach(fragment);
        try {
            Activity activity = (Activity) SearchEditorOwner.call(fragment, "getActivity");
            if (!supported(activity) || Boolean.TRUE.equals(SearchEditorOwner.call(fragment, "isAddMusicMode"))) return;
            SearchResultCategoryOwner next = new SearchResultCategoryOwner(fragment, activity);
            OWNERS.put(fragment, next);
            next.root.addOnAttachStateChangeListener(next);
            if (next.root.isAttachedToWindow()) next.onViewAttachedToWindow(next.root);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            detach(fragment);
        }
    }

    public static void detach(Object fragment) {
        SearchResultCategoryOwner owner = OWNERS.get(fragment);
        if (owner != null) owner.close();
    }

    /** The result body can reuse the already verified tabs without rediscovering native targets. */
    static Map<String, View> liveCategories(Object fragment) {
        SearchResultCategoryOwner owner = OWNERS.get(fragment);
        if (owner == null || owner.closed || !owner.tabs.isShown()) return Collections.emptyMap();
        Map<String, View> result = new LinkedHashMap<>();
        for (int index = 0; index < owner.current.size(); index++) {
            View tab = owner.current.get(index).view;
            if (tab.isAttachedToWindow() && tab.isShown() && tab.isEnabled()) {
                result.put(owner.identities.get(index), tab);
            }
        }
        return result;
    }

    private static boolean supported(Activity activity) {
        if (activity == null || activity.isDestroyed() || activity.isFinishing()
                || (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                != Configuration.UI_MODE_TYPE_TELEVISION) return false;
        AccessibilityManager accessibility = activity.getSystemService(AccessibilityManager.class);
        return accessibility == null || !accessibility.isTouchExplorationEnabled();
    }

    private SearchResultCategoryOwner(Object fragment, Activity activity) throws ReflectiveOperationException {
        this.fragment = fragment;
        this.activity = activity;
        root = (View) SearchEditorOwner.call(fragment, "getView");
        pager = (View) fragment.getClass().getField("g0").get(fragment);
        tabs = root == null ? null : root.findViewById(TAB_LAYOUT);
        if (tabs == null || !SearchEditorOwner.within(pager, root)
                || !"com.google.android.material.tabs.TabLayout".equals(tabs.getClass().getName())) {
            throw new IllegalArgumentException("Unexpected native results pager");
        }
        nativeAdapter = fragment.getClass().getField("o0");
        if (!PAGER_ADAPTER.equals(nativeAdapter.getType().getName())) {
            throw new IllegalArgumentException("Unexpected native categories adapter");
        }
        nativeCategories = nativeAdapter.getType().getField("n");
        currentAdapter = pager.getClass().getMethod("getAdapter");
        tabCount = tabs.getClass().getMethod("getTabCount");
        tabAt = tabs.getClass().getMethod("h", int.class);
        tabPosition = tabAt.getReturnType().getField("d");
        tabView = tabAt.getReturnType().getField("g");
        indicatorColor = tabs.getClass().getField("M");
        setIndicatorColor = tabs.getClass().getMethod("setSelectedTabIndicatorColor", int.class);
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        observer = root.getViewTreeObserver();
        observer.addOnPreDrawListener(this);
    }

    @Override public void onViewDetachedFromWindow(View view) { close(); }

    @Override public boolean onPreDraw() {
        try {
            if (supported(activity) && root.isShown() && tabs.isShown()) update();
            else restore();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            close();
        }
        return true;
    }

    private void update() throws ReflectiveOperationException {
        Object adapter = nativeAdapter.get(fragment);
        int count = (Integer) tabCount.invoke(tabs);
        if (count == 0 || adapter == null || adapter != currentAdapter.invoke(pager)) {
            restore();
            return;
        }
        Map<?, ?> categories = (Map<?, ?>) nativeCategories.get(adapter);
        if (categories == null || categories.size() != count) {
            restore();
            return;
        }
        for (Object category : categories.values()) {
            if (!(category instanceof Enum<?>) || !CATEGORY.equals(((Enum<?>) category).getDeclaringClass().getName())) {
                restore();
                return;
            }
        }
        List<String> nextIdentities = ResultCategoryOrder.read(categories, count);
        List<View> views = new ArrayList<>(count);
        Set<Integer> originalIds = new HashSet<>();
        for (int index = 0; index < count; index++) {
            Object tab = tabAt.invoke(tabs, index);
            if (tab == null || tabPosition.getInt(tab) != index) {
                restore();
                return;
            }
            View view = (View) tabView.get(tab);
            if (view == null || !TAB_VIEW.equals(view.getClass().getName()) || !view.isClickable()
                    || !view.isEnabled() || !view.isShown() || !SearchEditorOwner.within(view, tabs)
                    || (view.getId() != View.NO_ID && !originalIds.add(view.getId()))) {
                restore();
                return;
            }
            views.add(view);
        }
        boolean layoutRtl = tabs.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        if (sameOrder(views, nextIdentities, layoutRtl)) return;
        restore();
        for (int index = 0; index < views.size(); index++) {
            current.add(new CategoryView(views.get(index), nextIdentities.get(index)));
        }
        for (int index = 0; index < current.size(); index++) {
            int left = ResultCategoryOrder.neighbor(index, count, false, layoutRtl);
            int right = ResultCategoryOrder.neighbor(index, count, true, layoutRtl);
            current.get(index).setNeighbors(current.get(left).id, current.get(right).id);
        }
        identities = nextIdentities;
        rtl = layoutRtl;
        originalIndicator = indicatorColor.getInt(tabs);
        setIndicatorColor.invoke(tabs, ACTIVE_TAB_BLUE);
    }

    private boolean sameOrder(List<View> views, List<String> identity, boolean layoutRtl) {
        if (rtl != layoutRtl || !identities.equals(identity) || views.size() != current.size()) return false;
        for (int index = 0; index < views.size(); index++) {
            if (views.get(index) != current.get(index).view) return false;
        }
        return true;
    }

    private void restore() {
        for (CategoryView item : current) item.close();
        current.clear();
        identities = Collections.emptyList();
        if (originalIndicator != null) {
            try {
                if (indicatorColor.getInt(tabs) == ACTIVE_TAB_BLUE) {
                    setIndicatorColor.invoke(tabs, originalIndicator);
                }
            } catch (ReflectiveOperationException ignored) {
                // The native renderer is leaving the window.
            }
            originalIndicator = null;
        }
    }

    private void close() {
        if (closed) return;
        closed = true;
        OWNERS.remove(fragment, this);
        root.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) observer.removeOnPreDrawListener(this);
        restore();
    }

    private static final class CategoryView implements AutoCloseable {
        final View view;
        final int id;
        private final int originalId;
        private final int originalLeft;
        private final int originalRight;
        private final int originalFocusable;
        private final AndroidViewFocusBinding appearance;
        private final NativeFocusBinding.Item item;
        private int left;
        private int right;

        CategoryView(View view, String key) {
            this.view = view;
            originalId = view.getId();
            originalLeft = view.getNextFocusLeftId();
            originalRight = view.getNextFocusRightId();
            originalFocusable = view.getFocusable();
            id = originalId == View.NO_ID ? View.generateViewId() : originalId;
            view.setId(id);
            view.setFocusable(View.FOCUSABLE);
            appearance = new AndroidViewFocusBinding(view, null, new AndroidViewFocusBinding.Model() {
                @Override public AndroidViewFocusBinding.Flags read(NativeFocusBinding.Item expected) {
                    return new AndroidViewFocusBinding.Flags(view.isSelected(), false, false, false);
                }
                @Override public void onNativeFocusChanged(NativeFocusBinding.Item expected, boolean focused) {
                    appearance.refresh(expected, null, true, true, false);
                }
            }, new AndroidViewFocusTint(view, ColorStateList.valueOf(Color.rgb(96, 96, 96))));
            item = appearance.bind("search-results", "categories", "results-categories", key,
                    FocusStyle.Role.ACTION);
            if (appearance.confirmNativeFocus(item)) appearance.refresh(item, null, true, true, false);
        }

        void setNeighbors(int left, int right) {
            this.left = left;
            this.right = right;
            view.setNextFocusLeftId(left);
            view.setNextFocusRightId(right);
        }

        @Override public void close() {
            appearance.unbind(item);
            if (view.getNextFocusLeftId() == left) view.setNextFocusLeftId(originalLeft);
            if (view.getNextFocusRightId() == right) view.setNextFocusRightId(originalRight);
            if (view.getFocusable() == View.FOCUSABLE) view.setFocusable(originalFocusable);
            if (view.getId() == id) view.setId(originalId);
        }
    }
}
