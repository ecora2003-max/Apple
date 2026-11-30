package tv.applemusic.navigation.search;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;
import android.widget.EditText;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.compose.PinnedTopComposeOwner;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.player.MiniPlayerOwner;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.AndroidViewFocusTint;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

/** Owns only the original global search editor and its real recent-history child. */
public final class SearchEditorOwner implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnPreDrawListener, ViewTreeObserver.OnGlobalFocusChangeListener {
    private static final int SEARCH_BAR = 0x7f0a0972;
    private static final int SEARCH_BACKGROUND = 0x7f0a0993;
    private static final int BACK = 0x7f0a017c;
    private static final int RECENT_MENU = 0x7f0a076c;
    private static final int EDITOR = 0x7f0a098a;
    private static final int PANE = 0x7f0a03fe;
    private static final ColorStateList FOCUS_TINT = ColorStateList.valueOf(Color.rgb(96, 96, 96));
    private static final String RECENT_TAG = "SEARCH_RECENTLY_SEARCHED_FRAGMENT_TAG";
    private static final String EDITOR_TYPE = "androidx.appcompat.widget.SearchView$SearchAutoComplete";
    private static final String SEARCH_TYPE = "androidx.appcompat.widget.SearchView";
    private static final Map<Object, SearchEditorOwner> OWNERS = new IdentityHashMap<>();
    private static final Map<View, SearchEditorOwner> EDITORS = new IdentityHashMap<>();
    private static final WindowRouteCoordinator.Exits EXITS = new WindowRouteCoordinator.Exits(
            Collections.singleton(RecentSearchModel.FIELD), Collections.emptyList(),
            Collections.emptyList(), Collections.emptyList());

    private final Object fragment;
    private final Activity activity;
    private final View root;
    private final View header;
    private final SearchHeaderPosition headerPosition;
    final View pane;
    private final View search;
    private final View editor;
    private final View back;
    private final Method iconify;
    private final Method resumed;
    private final Runnable restoreOverview;
    private final int originalBackFocus;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();
    private RegisteredComponentAdapter adapter;
    private WindowRouteCoordinator regions;
    private final Map<Key, NativeViewControl> controls = new LinkedHashMap<>();
    private WindowRouteCoordinator.Handle handle;
    private RecentSearchModel publishedModel;
    private SearchSuggestionModel publishedSuggestions;
    private ViewTreeObserver observer;
    private RecentSearchOwner recent;
    private boolean backAvailable;
    private boolean closed;
    private boolean queuedOpen;
    private boolean awaitingIme;
    private boolean shownIme;
    private boolean restoreAfterIme;
    private boolean recentRemoved;
    private long backDownTime = -1L;
    private boolean bypassTrackedBack;
    private final Runnable inputDeadline = this::endAwait;
    private final Runnable focusUpdate = this::reconcileSafely;

    /** Hook before the native one-shot layout callback can request the keyboard. */
    public static void attach(Object fragment, View root) {
        detach(fragment);
        if (root == null || Build.VERSION.SDK_INT < 30) return;
        try {
            Activity activity = (Activity) fragment.getClass().getMethod("getActivity").invoke(fragment);
            if (!supported(activity) || Boolean.TRUE.equals(call(fragment, "isAddMusicMode"))) return;
            SearchEditorOwner owner = new SearchEditorOwner(fragment, activity, root);
            OWNERS.put(fragment, owner);
            EDITORS.put(owner.editor, owner);
            root.addOnAttachStateChangeListener(owner);
            if (root.isAttachedToWindow()) owner.onViewAttachedToWindow(root);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            detach(fragment);
        }
    }

    public static void detach(Object fragment) {
        SearchEditorOwner owner = OWNERS.get(fragment);
        if (owner != null) owner.close();
    }

    static boolean hasEditor(Object fragment) { return OWNERS.containsKey(fragment); }

    static void invalidateSuggestions(Object fragment) {
        SearchEditorOwner owner = OWNERS.get(fragment);
        if (owner != null) owner.scheduleReconcile();
    }

    /** Replaces precisely the stock automatic expansion call. Other surfaces use stock behavior. */
    public static void openAutomatically(Object fragment, View nativeSearch) {
        SearchEditorOwner owner = OWNERS.get(fragment);
        if (owner != null && owner.search == nativeSearch && owner.queueOpen()) return;
        try {
            nativeIconify(nativeSearch).invoke(nativeSearch, false);
        } catch (ReflectiveOperationException unavailable) {
            throw new IllegalStateException("Pinned native SearchView method unavailable", unavailable);
        }
    }

    public static void attachRecent(Object fragment, View recycler, Object controller) {
        try {
            SearchEditorOwner owner = OWNERS.get(call(fragment, "getParentFragment"));
            if (owner == null || !RECENT_TAG.equals(call(fragment, "getTag"))) return;
            if (owner.recent != null) owner.recent.close();
            owner.recent = new RecentSearchOwner(owner, fragment, recycler, controller);
            owner.recent.start();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            detachRecent(fragment);
        }
    }

    public static void detachRecent(Object fragment) {
        for (SearchEditorOwner owner : OWNERS.values().toArray(new SearchEditorOwner[0])) {
            if (owner.recent != null && owner.recent.fragment == fragment) {
                owner.recent.close();
                owner.recent = null;
                owner.recentRemoved = true;
                owner.scheduleReconcile();
            }
        }
    }

    /** Physical Enter is handled by the native editor; D-pad Center still activates our field node. */
    public static boolean hasNativeEnter(Activity activity, KeyEvent key) {
        int code = key.getKeyCode();
        if (code != KeyEvent.KEYCODE_ENTER && code != KeyEvent.KEYCODE_NUMPAD_ENTER) return false;
        SearchEditorOwner owner = EDITORS.get(activity.getCurrentFocus());
        return (owner != null && owner.activity == activity && owner.active())
                || SearchResultBodyOwner.nativeEditorHasFocus(activity);
    }

    /** A closed IME must not make the native editor consume another Back just to clear focus. */
    public static boolean dispatchClosedImeBack(View view, int key, KeyEvent event) {
        if (key != KeyEvent.KEYCODE_BACK) return false;
        SearchEditorOwner owner = EDITORS.get(view);
        if (owner == null || !owner.active()) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            WindowInsets insets = view.getRootWindowInsets();
            owner.backDownTime = event.getDownTime();
            owner.bypassTrackedBack = insets != null && !owner.awaitingIme
                    && !insets.isVisible(WindowInsets.Type.ime());
        }
        boolean bypass = owner.backDownTime == event.getDownTime() && owner.bypassTrackedBack;
        if (event.getAction() == KeyEvent.ACTION_UP) owner.backDownTime = -1L;
        return bypass;
    }

    /** Runs after the original tracked pre-IME Back has closed its native keyboard. */
    public static void afterNativeImeBack(View view) {
        SearchEditorOwner owner = EDITORS.get(view);
        if (owner == null || !owner.active()) return;
        owner.restoreAfterIme = true;
        owner.endAwait();
        owner.scheduleReconcile();
    }

    private static boolean supported(Activity activity) {
        if (activity == null || (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_TYPE_MASK) != Configuration.UI_MODE_TYPE_TELEVISION) return false;
        AccessibilityManager accessibility = activity.getSystemService(AccessibilityManager.class);
        return accessibility == null || !accessibility.isTouchExplorationEnabled();
    }

    private SearchEditorOwner(Object fragment, Activity activity, View root) throws ReflectiveOperationException {
        this.fragment = fragment;
        this.activity = activity;
        this.root = root;
        header = root.findViewById(SEARCH_BAR);
        pane = root.findViewById(PANE);
        search = (View) fragment.getClass().getField("b").get(fragment);
        if (header == null || pane == null || search == null || !within(search, header)) {
            throw new IllegalArgumentException("Unexpected search fragment layout");
        }
        editor = search.findViewById(EDITOR);
        back = header.findViewById(BACK);
        if (!(editor instanceof EditText) || !EDITOR_TYPE.equals(editor.getClass().getName()) || back == null) {
            throw new IllegalArgumentException("Unexpected search controls");
        }
        headerPosition = new SearchHeaderPosition(header);
        originalBackFocus = back.getFocusable();
        iconify = nativeIconify(search);
        resumed = fragment.getClass().getMethod("isResumed");
        restoreOverview = SearchLandingOwner.claimEditorReturn(activity);
    }

    private void bindWindow() {
        BoundNavigationSession session = AndroidWindowNavigation.forActivity(activity).session();
        regions = session.regions();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        adapter.registerContainer(RecentSearchModel.HEADER, new RegisteredComponentAdapter.Container() {
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                ready.accept(false);
            }
            @Override public void cancel(FocusController.Request request) {}
            @Override public void position(RegisteredComponentAdapter.Control control,
                    FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                ready.accept(noScroll());
            }
            @Override public int offset() { return 0; }
        });
        adapter.registerContainer(RecentSearchModel.LIST, new RegisteredComponentAdapter.Container() {
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                if (recent == null || !recent.active()) ready.accept(false);
                else recent.indexed.materialize(index, request, ready);
            }
            @Override public void cancel(FocusController.Request request) {
                if (recent != null) recent.indexed.cancel(request);
            }
            @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {
                if (recent == null || !recent.active()) ready.accept(noScroll());
                else recent.indexed.position(control, request, ready);
            }
            @Override public int offset() { return recent == null ? 0 : recent.offset(); }
        });
        adapter.registerContainer(SearchSuggestionModel.LIST, new RegisteredComponentAdapter.Container() {
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                IndexedContainer current = suggestionLayout();
                if (current == null) ready.accept(false);
                else current.materialize(index, request, ready);
            }
            @Override public void cancel(FocusController.Request request) {
                SearchSuggestionOwner owner = SearchSuggestionOwner.forEditor(fragment);
                if (owner != null) owner.cancel(request);
            }
            @Override public void position(RegisteredComponentAdapter.Control control,
                    FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                IndexedContainer current = suggestionLayout();
                if (current == null) ready.accept(noScroll());
                else current.position(control, request, ready);
            }
            @Override public int offset() {
                IndexedContainer current = suggestionLayout();
                return current == null ? 0 : current.offset();
            }
        });
    }

    private IndexedContainer suggestionLayout() {
        SearchSuggestionOwner owner = SearchSuggestionOwner.forEditor(fragment);
        PinnedSearchHintList list = owner == null ? null : owner.currentList();
        return list == null ? null : list.indexed;
    }

    boolean isCurrentSuggestionList(PinnedSearchHintList list) {
        SearchSuggestionOwner owner = SearchSuggestionOwner.forEditor(fragment);
        return owner != null && owner.isCurrentList(list);
    }

    String currentNativeQuery() {
        return SearchSuggestionOwner.currentQuery(fragment);
    }

    private static Method nativeIconify(View search) throws ReflectiveOperationException {
        Class<?> type = Class.forName(SEARCH_TYPE, false, search.getClass().getClassLoader());
        return type.getMethod("setIconified", boolean.class);
    }

    static Object call(Object receiver, String method) throws ReflectiveOperationException {
        return receiver.getClass().getMethod(method).invoke(receiver);
    }

    static boolean within(View child, View ancestor) {
        for (View current = child; current != null; ) {
            if (current == ancestor) return true;
            ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
        return false;
    }

    boolean active() {
        if (closed || !root.isAttachedToWindow() || !root.isShown() || activity.isFinishing()
                || activity.isDestroyed() || !supported(activity)) return false;
        try {
            return Boolean.TRUE.equals(resumed.invoke(fragment));
        } catch (ReflectiveOperationException unavailable) {
            return false;
        }
    }

    private boolean queueOpen() {
        if (closed) return false;
        queuedOpen = true;
        root.invalidate();
        return true;
    }

    private boolean layoutReady() {
        return editor.isShown() && editor.isLaidOut() && !editor.isLayoutRequested()
                && editor.getHeight() > 0 && header.isLaidOut() && !header.isLayoutRequested()
                && root.isLaidOut() && !root.isLayoutRequested()
                && header.getParent() == pane.getParent() && pane.getTop() >= header.getBottom();
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        try {
            bindWindow();
            observer = root.getViewTreeObserver();
            observer.addOnPreDrawListener(this);
            observer.addOnGlobalFocusChangeListener(this);
        } catch (RuntimeException unavailable) {
            close();
        }
    }

    @Override public void onViewDetachedFromWindow(View view) { close(); }

    @Override public boolean onPreDraw() {
        try {
            if (active() && !headerPosition.settle(PinnedTopComposeOwner.bottomInWindow(activity))) return false;
            reconcile();
            if (queuedOpen && active() && root.hasWindowFocus() && layoutReady()) {
                queuedOpen = false;
                awaitingIme = true;
                updateIme();
                handler.postDelayed(inputDeadline, 800L);
                // Native expansion, focus, pending InputConnection and click callback run once.
                iconify.invoke(search, false);
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            close();
        }
        return true;
    }

    @Override public void onGlobalFocusChanged(View former, View next) {
        scheduleReconcile();
    }

    void scheduleReconcile() {
        if (closed) return;
        handler.removeCallbacks(focusUpdate);
        handler.post(focusUpdate);
    }

    private void reconcileSafely() {
        try {
            reconcile();
        } catch (RuntimeException unavailable) {
            close();
        }
    }

    private void reconcile() {
        if (closed || regions == null) return;
        if (!active()) {
            if (observer != null && !root.isShown()) queuedOpen = false;
            releaseGraph();
            return;
        }
        if (!layoutReady()) return;
        updateIme();
        boolean hasBack = isAction(back);
        SearchSuggestionOwner suggestions = SearchSuggestionOwner.forEditor(fragment);
        boolean isPager = (recent == null || !recent.active()) && suggestions != null;
        boolean showSuggestions = isPager && suggestions.ownsCurrentPage(this);
        if (isPager && suggestions.isLibraryPage() && !showSuggestions) {
            releaseGraph();
            return;
        }
        if (showSuggestions) {
            if ((handle == null || hasBack != backAvailable || publishedSuggestions == null
                    || suggestions.needsRefresh()) && !suggestions.refresh(this, hasBack)) {
                releaseGraph();
                return;
            }
        } else if (handle == null || hasBack != backAvailable || recentRemoved || publishedSuggestions != null
                || (recent != null && recent.needsRefresh())) {
            recentRemoved = false;
            if (recent != null) recent.refresh(hasBack);
            else apply(new RecentSearchModel(hasBack, -1, Collections.emptyList()), Collections.emptyMap());
        }
        if (handle != null && regions.isRegistered(handle)) {
            View focused = activity.getCurrentFocus();
            for (Map.Entry<Key, NativeViewControl> control : controls.entrySet()) {
                if (focused == control.getValue().view() && control.getValue().usable()) {
                    regions.focused(handle, control.getKey());
                    break;
                }
            }
            regions.setNativeInput(handle, awaitingIme || shownIme);
            regions.reconcile();
            presentation.context(regions.ownsInput(handle) && root.hasWindowFocus(), true,
                    !ValueAnimator.areAnimatorsEnabled());
        }
    }

    void apply(RecentSearchModel model, Map<Key, ItemView> list) {
        applyGraph(model.graph, model.slots, list, !model.sameGraph(publishedModel));
        publishedModel = model;
        publishedSuggestions = null;
    }

    void applySuggestions(SearchSuggestionModel model, Map<Key, ItemView> list) {
        applyGraph(model.graph, model.slots, list, !model.sameGraph(publishedSuggestions));
        publishedModel = null;
        publishedSuggestions = model;
    }

    private void applyGraph(NavigationGraph graph,
            Map<Key, RegisteredComponentAdapter.Slot> slots, Map<Key, ItemView> list, boolean changed) {
        adapter.setModel(slots);
        Map<Key, ItemView> next = new LinkedHashMap<>(list);
        View background = header.findViewById(SEARCH_BACKGROUND);
        next.put(RecentSearchModel.FIELD, new ItemView(editor, editor, background, FocusStyle.Role.TEXT_FIELD,
                this::queueOpen));
        backAvailable = slots.containsKey(RecentSearchModel.BACK);
        if (backAvailable) {
            back.setFocusable(View.FOCUSABLE);
            next.put(RecentSearchModel.BACK, new ItemView(back, back, back, FocusStyle.Role.ACTION,
                    back::performClick));
        }
        controls.entrySet().removeIf(entry -> {
            ItemView item = next.get(entry.getKey());
            if (item != null && entry.getValue().view() == item.control && entry.getValue().realized()) return false;
            entry.getValue().close();
            return true;
        });
        for (Map.Entry<Key, ItemView> entry : next.entrySet()) {
            if (controls.containsKey(entry.getKey())) continue;
            ItemView item = entry.getValue();
            NativeViewControl control = new NativeViewControl(adapter, entry.getKey(), RecentSearchModel.ROUTE,
                    RecentSearchModel.SCOPE, item.control, item.action);
            View drawing = item.background == null ? item.control : item.background;
            AndroidViewFocusBinding.Drawing style;
            if (item.role == FocusStyle.Role.MEDIA) {
                style = new RowBrightness(item.row);
            } else if (item.control == back || item.control.getId() == RECENT_MENU) {
                // The native Back and history context icon have no idle background fill.
                style = new AndroidViewFocusTint(drawing, FOCUS_TINT, true);
            } else if (RecentSearchModel.CLEAR.equals(entry.getKey())) {
                // Keep the original selectableItemBackground ripple and warning text.
                style = new AndroidViewFocusTint(drawing, FOCUS_TINT, false);
            } else {
                style = new AndroidViewFocusTint(drawing, FOCUS_TINT);
            }
            control.bindPresentation(presentation, item.role, item.role == FocusStyle.Role.MEDIA ? item.row : null,
                    () -> new AndroidViewFocusBinding.Flags(item.control.isSelected(), false, false, false),
                    style);
            controls.put(entry.getKey(), control);
        }
        if (handle == null || !regions.isRegistered(handle)) {
            handle = regions.registerContent(graph, adapter, RecentSearchModel.FIELD, EXITS);
        } else if (changed) {
            regions.updateContent(handle, graph, RecentSearchModel.FIELD, EXITS);
        }
    }

    private void endAwait() {
        awaitingIme = false;
        handler.removeCallbacks(inputDeadline);
        scheduleReconcile();
    }

    private void updateIme() {
        WindowInsets insets = editor.getRootWindowInsets();
        if (insets == null) return;
        boolean visible = insets.isVisible(WindowInsets.Type.ime());
        if (visible && awaitingIme) endAwait();
        if (!visible && (shownIme || restoreAfterIme)) {
            boolean restore = restoreAfterIme || activity.getCurrentFocus() == null;
            restoreAfterIme = false;
            if (restore && root.hasWindowFocus() && layoutReady()) editor.requestFocus();
        }
        shownIme = visible;
        if (handle != null) regions.setNativeInput(handle, awaitingIme || shownIme);
    }

    void focusEditor() {
        if (active() && root.hasWindowFocus() && layoutReady()) editor.requestFocus();
    }

    int playerTopInWindow() { return MiniPlayerOwner.topInWindow(activity); }

    private void releaseGraph() {
        if (handle == null && controls.isEmpty()) return;
        if (handle != null && regions != null) regions.remove(handle);
        handle = null;
        publishedModel = null;
        publishedSuggestions = null;
        for (NativeViewControl control : controls.values()) control.close();
        controls.clear();
        presentation.context(false, true, true);
        if (back.getFocusable() == View.FOCUSABLE) back.setFocusable(originalBackFocus);
        if (recent != null) recent.invalidate();
    }

    private void close() {
        if (closed) return;
        closed = true;
        OWNERS.remove(fragment, this);
        SearchSuggestionOwner.releaseEditor(fragment);
        EDITORS.remove(editor, this);
        handler.removeCallbacksAndMessages(null);
        root.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) {
            observer.removeOnPreDrawListener(this);
            observer.removeOnGlobalFocusChangeListener(this);
        }
        releaseGraph();
        headerPosition.restore();
        if (recent != null) recent.close();
        recent = null;
        restoreOverview.run();
    }

    static boolean isAction(View view) {
        return view != null && view.isShown() && view.isEnabled() && view.hasOnClickListeners();
    }

    static RegisteredComponentAdapter.Plan noScroll() {
        return new RegisteredComponentAdapter.Plan(null, null, !ValueAnimator.areAnimatorsEnabled());
    }

    static final class ItemView {
        final View control;
        final View row;
        final View background;
        final FocusStyle.Role role;
        final BooleanSupplier action;

        ItemView(View control, View row, View background, FocusStyle.Role role, BooleanSupplier action) {
            this.control = control;
            this.row = row;
            this.background = background;
            this.role = role;
            this.action = action;
        }
    }

    /** Applies group dimming to the actual native row and restores the original alpha. */
    static final class RowBrightness implements AndroidViewFocusBinding.Drawing {
        private final View row;
        private float initial;
        private float applied = Float.NaN;

        RowBrightness(View row) { this.row = row; }

        @Override public void present(FocusStyle.Presentation value) {
            if (value.contentBrightness >= 1) {
                clear();
                return;
            }
            float current = row.getAlpha();
            if (current != applied) initial = current;
            applied = initial * (float) value.contentBrightness;
            row.setAlpha(applied);
        }

        @Override public void clear() {
            if (row.getAlpha() == applied) row.setAlpha(initial);
            applied = Float.NaN;
        }
    }
}
