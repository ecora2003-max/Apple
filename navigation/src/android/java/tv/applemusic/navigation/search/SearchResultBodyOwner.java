package tv.applemusic.navigation.search;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.player.MiniPlayerOwner;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.AndroidViewFocusTint;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

/** Owns the exact active native page within a Search2ResultsPagerFragment. */
public final class SearchResultBodyOwner implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnPreDrawListener, ViewTreeObserver.OnGlobalFocusChangeListener {
    private static final String PAGER =
            "com.apple.android.music.search.fragments.viewpager.Search2ResultsPagerFragment";
    private static final String EDITOR = "androidx.appcompat.widget.SearchView$SearchAutoComplete";
    private static final int HEADER_ID = 0x7f0a0972;
    private static final int EMBEDDED_BACK = 0x7f0a017c;
    private static final int NATIVE_EDITOR = 0x7f0a098a;
    private static final String CONTENT_SCOPE = "result-body";
    private static final Map<Object, SearchResultBodyOwner> PAGERS = new IdentityHashMap<>();
    private static final Map<Object, SearchResultBodyOwner> PAGES = new IdentityHashMap<>();
    private static final Map<Object, NativeResultQuery> QUERY_EPOCHS = new WeakHashMap<>();
    private static int nextRoute;

    private final Object pager;
    private final Activity activity;
    private final View root;
    private final View header;
    private final Method activePage;
    private final Method resumed;
    private final Field nativeEditor;
    private final Field searchViewModel;
    private final Method currentQuery;
    private final String route = "search-results:" + ++nextRoute;
    private final Map<Object, NativeResultPage> pages = new IdentityHashMap<>();
    private final Map<Key, Control> controls = new LinkedHashMap<>();
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = this::refreshSafely;
    private ViewTreeObserver observer;
    private RegisteredComponentAdapter adapter;
    private WindowRouteCoordinator regions;
    private WindowRouteCoordinator.Handle handle;
    private NativeResultPage active;
    private Object querySource;
    private NativeResultQuery queryAtEntry;
    private NavigationHistory.Frame originatingResult;
    private boolean returning;
    private SearchResultBodyModel published;
    private Map<String, View> evaluatedCategories = Collections.emptyMap();
    private View currentField;
    private View evaluatedField;
    private View evaluatedBack;
    private boolean evaluatedRtl;
    private boolean rtl;
    private boolean acquiredEntry;
    private boolean dirty = true;
    private boolean closed;

    public static void attach(Object fragment, View recycler) {
        if (Build.VERSION.SDK_INT < 30) return;
        detach(fragment);
        SearchResultBodyOwner owner = null;
        try {
            Object pager = SearchEditorOwner.call(fragment, "getParentFragment");
            Activity activity = (Activity) SearchEditorOwner.call(fragment, "getActivity");
            if (!supported(activity) || pager == null || !PAGER.equals(pager.getClass().getName())
                    || Boolean.TRUE.equals(SearchEditorOwner.call(fragment, "isAddMusicToPlaylistMode"))) return;
            Object controller = fragment.getClass().getField("i0").get(fragment);
            owner = PAGERS.get(pager);
            if (owner == null) {
                owner = new SearchResultBodyOwner(pager, activity);
                PAGERS.put(pager, owner);
                owner.root.addOnAttachStateChangeListener(owner);
                if (owner.root.isAttachedToWindow()) owner.onViewAttachedToWindow(owner.root);
            }
            if (owner.closed) return;
            NativeResultPage page = new NativeResultPage(owner, fragment, recycler, controller);
            owner.pages.put(fragment, page);
            PAGES.put(fragment, owner);
            page.start();
            owner.invalidate();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            detach(fragment);
            if (owner != null && owner.pages.isEmpty()) owner.close();
        }
    }

    public static void detach(Object fragment) {
        SearchResultBodyOwner owner = PAGES.remove(fragment);
        if (owner == null) return;
        NativeResultPage page = owner.pages.remove(fragment);
        if (page == owner.active) {
            owner.releaseScope();
            owner.active = null;
        }
        if (page != null) page.close();
        if (owner.pages.isEmpty()) owner.close();
        else owner.invalidate();
    }

    /** Called only after the native SearchViewModel stores a new submitted query. */
    public static void queryCommitted(Object model, String term) {
        synchronized (QUERY_EPOCHS) {
            NativeResultQuery previous = QUERY_EPOCHS.get(model);
            NativeResultQuery next = previous == null ? new NativeResultQuery(term) : previous.commit(term);
            if (next == previous) return;
            QUERY_EPOCHS.put(model, next);
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            for (SearchResultBodyOwner owner : PAGERS.values()) {
                if (owner.querySource == model) owner.invalidate();
            }
        }
    }

    static boolean nativeEditorHasFocus(Activity activity) {
        for (SearchResultBodyOwner owner : PAGERS.values()) {
            if (owner.activity == activity && owner.currentField == activity.getCurrentFocus()
                    && owner.currentField != null && EDITOR.equals(owner.currentField.getClass().getName())) return true;
        }
        return false;
    }

    private static boolean supported(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()
                || (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                != Configuration.UI_MODE_TYPE_TELEVISION) return false;
        AccessibilityManager accessibility = activity.getSystemService(AccessibilityManager.class);
        return accessibility == null || !accessibility.isTouchExplorationEnabled();
    }

    private SearchResultBodyOwner(Object pager, Activity activity) throws ReflectiveOperationException {
        this.pager = pager;
        this.activity = activity;
        root = (View) SearchEditorOwner.call(pager, "getView");
        if (root == null) throw new IllegalArgumentException("Missing original result pager view");
        header = root.findViewById(HEADER_ID);
        activePage = pager.getClass().getMethod("J1");
        resumed = pager.getClass().getMethod("isResumed");
        nativeEditor = pager.getClass().getField("h0");
        searchViewModel = pager.getClass().getField("c0");
        currentQuery = pager.getClass().getMethod("getMetricPageSearchTerm");
    }

    private void attachWindow() {
        BoundNavigationSession session = AndroidWindowNavigation.forActivity(activity).session();
        regions = session.regions();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        adapter.registerContainer(SearchResultBodyModel.FIXED, new RegisteredComponentAdapter.Container() {
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                ready.accept(false);
            }
            @Override public void cancel(FocusController.Request request) {}
            @Override public void position(RegisteredComponentAdapter.Control control,
                    FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                ready.accept(SearchEditorOwner.noScroll());
            }
            @Override public int offset() { return 0; }
        });
        adapter.registerContainer(SearchResultBodyModel.LIST, new RegisteredComponentAdapter.Container() {
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                if (active == null || !current(active)) ready.accept(false);
                else active.indexed.materialize(index, request, ready);
            }
            @Override public void cancel(FocusController.Request request) {
                if (active != null) active.indexed.cancel(request);
            }
            @Override public void position(RegisteredComponentAdapter.Control control,
                    FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                if (active == null || !current(active)) ready.accept(SearchEditorOwner.noScroll());
                else active.indexed.position(control, request, ready);
            }
            @Override public int offset() { return active == null ? 0 : active.offset(); }
        });
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        try {
            attachWindow();
            observer = root.getViewTreeObserver();
            observer.addOnPreDrawListener(this);
            observer.addOnGlobalFocusChangeListener(this);
        } catch (RuntimeException unavailable) {
            close();
        }
    }

    @Override public void onViewDetachedFromWindow(View view) { close(); }

    @Override public void onGlobalFocusChanged(View old, View next) { scheduleRefresh(); }

    @Override public boolean onPreDraw() {
        refreshSafely();
        return true;
    }

    void invalidate() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dirty = true;
            scheduleRefresh();
        } else {
            handler.post(this::invalidate);
        }
    }

    private void scheduleRefresh() {
        if (closed) return;
        handler.removeCallbacks(update);
        handler.post(update);
    }

    private void refreshSafely() {
        if (closed || adapter == null) return;
        try {
            refresh();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            releaseScope();
        }
    }

    boolean current(NativeResultPage page) {
        try {
            return !closed && active == page && page.visible() && root.isShown()
                    && activePage.invoke(pager) == page.fragment && queryIsCurrent();
        } catch (ReflectiveOperationException unavailable) {
            return false;
        }
    }

    private boolean queryIsCurrent() throws ReflectiveOperationException {
        Object source = searchViewModel.get(pager);
        String query = (String) currentQuery.invoke(pager);
        if (source == null || query == null || query.isEmpty()) return false;
        synchronized (QUERY_EPOCHS) {
            NativeResultQuery version = QUERY_EPOCHS.computeIfAbsent(source, unused -> new NativeResultQuery(query));
            if (querySource == null) {
                querySource = source;
                queryAtEntry = version;
            }
            return source == querySource && queryAtEntry.matches(query, version);
        }
    }

    private void refresh() throws ReflectiveOperationException {
        if (!supported(activity)) {
            originatingResult = null;
            returning = false;
            releaseScope();
            return;
        }
        if (!root.isShown() || !Boolean.TRUE.equals(resumed.invoke(pager))) {
            returning = originatingResult != null;
            dirty = true;
            releaseScope();
            return;
        }
        if (!queryIsCurrent()) {
            originatingResult = null;
            returning = false;
            releaseScope();
            return;
        }
        NativeResultPage selected = pages.get(activePage.invoke(pager));
        if (selected == null || !selected.visible()) {
            dirty = true;
            releaseScope();
            return;
        }
        if (active != selected) {
            releaseScope();
            active = selected;
            dirty = true;
        }
        Map<String, View> tabs = SearchResultCategoryOwner.liveCategories(pager);
        View field = actualEditor();
        View back = header == null ? null : header.findViewById(EMBEDDED_BACK);
        if (!SearchEditorOwner.isAction(back)) back = null;
        boolean rightToLeft = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        if (dirty || !tabs.equals(evaluatedCategories) || field != evaluatedField
                || back != evaluatedBack || rightToLeft != evaluatedRtl) {
            evaluatedCategories = tabs;
            evaluatedField = field;
            evaluatedBack = back;
            evaluatedRtl = rightToLeft;
            bind(tabs, field, back, rightToLeft);
        }
        if (handle == null) return;
        active.clip(upperClip(tabs), MiniPlayerOwner.topInWindow(activity));
        View focus = activity.getCurrentFocus();
        for (Map.Entry<Key, Control> control : controls.entrySet()) {
            if (focus == control.getValue().view && control.getValue().control.usable()) {
                if (!returning && originatingResult != null && originatingResult.focus != null
                        && !originatingResult.focus.key.equals(control.getKey())) originatingResult = null;
                regions.focused(handle, control.getKey());
                acquiredEntry = true;
                break;
            }
        }
        boolean nativeIme = isImeVisible();
        if (!nativeIme && returning && root.hasWindowFocus() && originatingResult != null) {
            if (originatingResult.focus != null && published.graph.available(originatingResult.focus.key) != null) {
                regions.requestEntry(handle, originatingResult);
            }
            returning = false;
            originatingResult = null;
        }
        if (!nativeIme && !acquiredEntry && root.hasWindowFocus()
                && (focus == null || focus == root || focus == active.list)
                && adapter.nativeFocusedKey() == null) {
            acquiredEntry = regions.requestEntry(handle);
        }
        regions.setNativeInput(handle, nativeIme);
        if (!nativeIme) regions.reconcile();
        presentation.context(regions.ownsInput(handle) && root.hasWindowFocus(), true,
                !ValueAnimator.areAnimatorsEnabled());
    }

    boolean invoke(NativeResultPage page, Key key, View view) {
        if (!current(page)) return false;
        if (SearchResultBodyModel.ROWS.equals(key.group)) originatingResult = regions.capture();
        boolean clicked = view.performClick();
        if (!clicked && SearchResultBodyModel.ROWS.equals(key.group)) originatingResult = null;
        return clicked;
    }

    private View actualEditor() throws ReflectiveOperationException {
        View search = (View) nativeEditor.get(pager);
        if (search == null || header == null || !SearchEditorOwner.within(search, header)) return null;
        View field = search.findViewById(NATIVE_EDITOR);
        return SearchEditorOwner.isAction(field) && EDITOR.equals(field.getClass().getName()) ? field : null;
    }

    private boolean isImeVisible() {
        WindowInsets insets = root.getRootWindowInsets();
        return insets != null && insets.isVisible(WindowInsets.Type.ime());
    }

    private static int bottomInWindow(View view) {
        if (view == null || !view.isShown() || !view.isLaidOut()) return -1;
        int[] location = new int[2];
        view.getLocationInWindow(location);
        return location[1] + view.getHeight();
    }

    private int upperClip(Map<String, View> tabs) {
        int bottom = bottomInWindow(header);
        for (View tab : tabs.values()) bottom = Math.max(bottom, bottomInWindow(tab));
        return bottom;
    }

    private void bind(Map<String, View> tabs, View field, View back, boolean rightToLeft)
            throws ReflectiveOperationException {
        dirty = false;
        String section = active.section();
        if (section == null || !tabs.isEmpty() && !tabs.containsKey(section)) {
            releaseScope();
            return;
        }
        Map<Key, SearchEditorOwner.ItemView> items = new LinkedHashMap<>();
        List<SearchResultBodyModel.Row> rows = active.read(section, items);
        if (rows == null || rows.isEmpty()) {
            releaseScope();
            return;
        }
        for (Map.Entry<String, View> tab : tabs.entrySet()) {
            View view = tab.getValue();
            items.put(SearchResultBodyModel.category(tab.getKey()), new SearchEditorOwner.ItemView(
                    view, view, view, FocusStyle.Role.ACTION,
                    () -> active != null && current(active) && view.isFocused()
                            && view.isEnabled() && view.isShown() && view.performClick()));
        }
        if (field != null) fixed(SearchResultBodyModel.FIELD, field, FocusStyle.Role.TEXT_FIELD, items);
        if (back != null) fixed(SearchResultBodyModel.BACK, back, FocusStyle.Role.ACTION, items);
        SearchResultBodyModel model = new SearchResultBodyModel(route, field != null, back != null,
                new ArrayList<>(tabs.keySet()), section, rows, rightToLeft);
        adapter.setModel(model.slots);
        controls.entrySet().removeIf(item -> {
            SearchEditorOwner.ItemView next = items.get(item.getKey());
            if (next != null && next.control == item.getValue().view && item.getValue().control.realized()) {
                return false;
            }
            item.getValue().close();
            return true;
        });
        for (Map.Entry<Key, SearchEditorOwner.ItemView> item : items.entrySet()) {
            if (!controls.containsKey(item.getKey())) controls.put(item.getKey(), new Control(item.getKey(), item.getValue()));
        }
        if (!regions.isRegistered(handle)) {
            handle = regions.registerContent(model.graph, adapter, model.entry, WindowRouteCoordinator.Exits.none());
        } else if (published == null || !published.order.equals(model.order)
                || !Objects.equals(published.selected, model.selected) || rtl != rightToLeft) {
            regions.updateContent(handle, model.graph, model.entry, WindowRouteCoordinator.Exits.none());
        }
        published = model;
        currentField = field;
        rtl = rightToLeft;
        active.reportMounted();
    }

    private void fixed(Key key, View view, FocusStyle.Role role, Map<Key, SearchEditorOwner.ItemView> result) {
        result.put(key, new SearchEditorOwner.ItemView(view, view, view, role,
                () -> active != null && current(active) && view.isFocused()
                        && SearchEditorOwner.isAction(view) && view.performClick()));
    }

    private void releaseScope() {
        if (handle != null && regions != null) regions.remove(handle);
        handle = null;
        for (Control item : controls.values()) item.close();
        controls.clear();
        published = null;
        currentField = null;
        if (active != null) active.releaseBindings();
    }

    private void close() {
        if (closed) return;
        closed = true;
        PAGERS.remove(pager, this);
        handler.removeCallbacksAndMessages(null);
        root.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) {
            observer.removeOnPreDrawListener(this);
            observer.removeOnGlobalFocusChangeListener(this);
        }
        releaseScope();
        for (NativeResultPage page : pages.values()) {
            PAGES.remove(page.fragment, this);
            page.close();
        }
        pages.clear();
    }

    private final class Control implements AutoCloseable {
        final View view;
        final NativeViewControl control;
        private final boolean ownsFocusability;
        private final int originalFocusable;

        Control(Key key, SearchEditorOwner.ItemView item) {
            view = item.control;
            ownsFocusability = SearchResultBodyModel.HEADER.equals(key.group);
            originalFocusable = view.getFocusable();
            if (ownsFocusability) view.setFocusable(View.FOCUSABLE);
            control = new NativeViewControl(adapter, key, route, CONTENT_SCOPE, view, item.action);
            // The existing category owner is still responsible for rendering its own bound TabViews.
            if (!SearchResultBodyModel.TABS.equals(key.group)) {
                AndroidViewFocusBinding.Drawing style = item.role == FocusStyle.Role.MEDIA
                        ? new SearchEditorOwner.RowBrightness(item.row)
                        : new AndroidViewFocusTint(view, ColorStateList.valueOf(Color.rgb(96, 96, 96)));
                control.bindPresentation(presentation, item.role,
                        item.role == FocusStyle.Role.MEDIA ? item.row : null,
                        () -> new AndroidViewFocusBinding.Flags(view.isSelected(), false, false, false), style);
            }
        }

        @Override public void close() {
            control.close();
            if (ownsFocusability && view.getFocusable() == View.FOCUSABLE) view.setFocusable(originalFocusable);
        }
    }
}
