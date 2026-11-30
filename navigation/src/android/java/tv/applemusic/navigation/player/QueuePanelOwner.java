package tv.applemusic.navigation.player;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.NavigationInputTarget;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeScrollAxis;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.host.PinnedRecyclerLayout;
import tv.applemusic.navigation.mode.NativeEditMode;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

import static tv.applemusic.navigation.player.QueuePanelNavigation.AUXILIARY;
import static tv.applemusic.navigation.player.QueuePanelNavigation.HEADER;
import static tv.applemusic.navigation.player.QueuePanelNavigation.PLAY;
import static tv.applemusic.navigation.player.QueuePanelNavigation.TRANSPORT;

/** Lifecycle and exact holder wiring for the originally expanded playback queue. */
public final class QueuePanelOwner implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnGlobalFocusChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener {
    private static final int DRAG_HANDLE = 0x7f0a0706;
    private static final String LOCAL_TRACK_HOLDER = "ga.j";
    private static final int QUEUE_LIST = 0x7f0a0919;
    private static final String PARENT = "com.apple.android.music.player.fragment.PlayerMainFragment";
    private static final String STATIONARY = "queue-fixed";
    private static final String ROWS = "queue-list";
    private static final Map<Object, QueuePanelOwner> FRAGMENTS = new IdentityHashMap<>();
    private static final Map<Object, QueuePanelOwner> ADAPTERS = new IdentityHashMap<>();

    private final View root;
    private final ViewGroup recycler;
    private final Activity activity;
    private final Object sheet;
    private final Field sheetState;
    private final QueueNativeBindings nativeModel;
    private final NativeEditMode reorderMode = new NativeEditMode();
    private final QueueReorderBinding reorder;
    private final Runnable frame = this::refresh;
    private final Map<NavigationGraph.Key, View> header = new LinkedHashMap<>();
    private final Map<NavigationGraph.Key, View> footer = new LinkedHashMap<>();
    private final Map<NavigationGraph.Key, NativeViewControl> fixedControls = new HashMap<>();
    private final Map<NavigationGraph.Key, BoundRow> nativeRows = new HashMap<>();
    private final Map<String, FocusPresentationGroup> presentation = new HashMap<>();
    private final Map<View, Integer> originalFocusable = new IdentityHashMap<>();
    private final Map<Object, QueueNativeBindings.Row> holderRows = new WeakHashMap<>();

    private BoundNavigationSession session;
    private RegisteredComponentAdapter adapter;
    private IndexedContainer rowsContainer;
    private WindowRouteCoordinator.Handle handle;
    private NavigationHistory.Frame paneRestore;
    private ViewTreeObserver observer;
    private List<?> source;
    private Set<NavigationGraph.Key> reorderTracks = new HashSet<>();
    private Set<NavigationGraph.Key> previousReorder = new HashSet<>();
    private boolean reorderHooksPresent;
    private boolean previewChanged;
    private boolean modelGraphDirty;
    private boolean reorderEditable;
    private Map<Integer, QueueNativeBindings.Row> rows = new LinkedHashMap<>();
    private Set<NavigationGraph.Key> previous = new HashSet<>();
    private boolean previousRtl;
    private boolean hidden;

    private QueuePanelOwner(Object fragment, View root, ViewGroup recycler, Activity activity, Object sheet, Field sheetState,
            QueueNativeBindings nativeModel) {
        this.root = root;
        this.recycler = recycler;
        this.activity = activity;
        this.sheet = sheet;
        this.sheetState = sheetState;
        this.nativeModel = nativeModel;
        QueueReorderBinding binding;
        try {
            binding = new QueueReorderBinding(nativeModel, fragment, () -> {
                previewChanged = true;
                schedule();
            });
        } catch (ReflectiveOperationException ignored) {
            binding = null;
        }
        reorder = binding;
        add(header, HEADER, "favorite", 0x7f0a06fb);
        add(header, HEADER, "more", 0x7f0a0700);
        add(footer, TRANSPORT, "previous", 0x7f0a08ec);
        add(footer, TRANSPORT, PLAY.item, 0x7f0a08b6);
        add(footer, TRANSPORT, "next", 0x7f0a083e);
        add(footer, AUXILIARY, "lyrics", 0x7f0a08c1);
        add(footer, AUXILIARY, "output", 0x7f0a076b);
        add(footer, AUXILIARY, "queue", 0x7f0a08c3);
    }

    public static void attach(Object fragment, View root) {
        Activity activity = activity(root.getContext());
        if (activity == null || (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_TYPE_MASK) != Configuration.UI_MODE_TYPE_TELEVISION) return;
        View list = root.findViewById(QUEUE_LIST);
        if (!(list instanceof ViewGroup)) return;
        try {
            Object parent = fragment.getClass().getMethod("getParentFragment").invoke(fragment);
            if (parent == null || !PARENT.equals(parent.getClass().getName())) return;
            Object sheet = parent.getClass().getField("c").get(parent);
            if (sheet == null) return;
            Field state = sheet.getClass().getField("n0");
            if (state.getType() != int.class) return;
            QueueNativeBindings model = new QueueNativeBindings((ViewGroup) list);
            detach(fragment);
            QueuePanelOwner owner = new QueuePanelOwner(fragment, root, (ViewGroup) list, activity, sheet, state, model);
            owner.hidden = (boolean) fragment.getClass().getMethod("isHidden").invoke(fragment);
            FRAGMENTS.put(fragment, owner);
            ADAPTERS.put(model.adapter, owner);
            root.addOnAttachStateChangeListener(owner);
            if (root.isAttachedToWindow()) owner.onViewAttachedToWindow(root);
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
            // Keep original input if an original class or holder contract changes.
        }
    }

    public static void detach(Object fragment) {
        QueuePanelOwner owner = FRAGMENTS.remove(fragment);
        if (owner == null) return;
        ADAPTERS.remove(owner.nativeModel.adapter, owner);
        owner.root.removeOnAttachStateChangeListener(owner);
        owner.onViewDetachedFromWindow(owner.root);
    }

    public static void hidden(Object fragment, boolean hidden) {
        QueuePanelOwner owner = FRAGMENTS.get(fragment);
        if (owner == null) return;
        owner.hidden = hidden;
        if (hidden) {
            if (owner.handle != null) owner.paneRestore = owner.session.regions().capture();
            owner.removePanel();
        } else {
            owner.schedule();
        }
    }

    public static void sheetChanged(Object fragment) {
        QueuePanelOwner owner = FRAGMENTS.get(fragment);
        if (owner == null) return;
        if (owner.expanded()) owner.schedule();
        else if (owner.handle != null) owner.removePanel();
    }

    /** Called as the native adapter retrieves the actual row passed to its binding branch. */
    public static void rowBound(Object adapter, Object holder, Object nativeItem) {
        QueuePanelOwner owner = ADAPTERS.get(adapter);
        if (owner == null) return;
        owner.holderRows.remove(holder);
        try {
            QueueNativeBindings.Row row = owner.nativeModel.row(nativeItem);
            if (row != null) owner.holderRows.put(holder, row);
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
            // This holder has no verified action identity.
        }
        owner.schedule();
    }

    /** Runs before the native differ can read the locally previewed order on a background thread. */
    public static void beforeQueueSubmission(Object adapter) {
        QueuePanelOwner owner = ADAPTERS.get(adapter);
        if (owner == null || owner.reorder == null) return;
        owner.reorderHooksPresent = true;
        boolean interrupted = owner.reorderMode.isActive();
        owner.reorderMode.invalidate();
        if (interrupted && owner.root.hasWindowFocus() && owner.root.isShown()) {
            boolean german = "de".equals(owner.root.getResources().getConfiguration().getLocales().get(0).getLanguage());
            Toast.makeText(owner.activity, german ? "Warteschlange aktualisiert. Verschieben beendet."
                    : "Queue updated. Reordering ended.", Toast.LENGTH_SHORT).show();
        }
        owner.schedule();
    }

    /** Gives an original touch drag the committed order before its callback records an index. */
    public static void beforeNativeQueueDrag(Object callback) {
        for (QueuePanelOwner owner : ADAPTERS.values()) {
            if (owner.reorder != null && owner.reorder.ownsDragCallback(callback)) {
                owner.reorderMode.invalidate();
                return;
            }
        }
    }

    private static Activity activity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            Context base = ((ContextWrapper) context).getBaseContext();
            if (base == context) break;
            context = base;
        }
        return null;
    }

    private boolean expanded() {
        try {
            return sheetState.getInt(sheet) == 3;
        } catch (IllegalAccessException ignored) {
            return false;
        }
    }

    private void add(Map<NavigationGraph.Key, View> group, String groupId, String item, int id) {
        View view = root.findViewById(id);
        if (view != null) group.put(new NavigationGraph.Key(groupId, item), view);
    }

    private boolean visible(View view) {
        return view.isAttachedToWindow() && view.isShown() && view.getAlpha() > 0 && view.isEnabled();
    }

    private boolean clickable(NavigationGraph.Key key, View view) {
        return visible(view) && view.isClickable() && (view.hasOnClickListeners()
                || "output".equals(key.item) && "com.apple.android.music.player.mediarouter.cast.CustomMediaRouteButton"
                        .equals(view.getClass().getName()));
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (session != null || !activity.getWindow().getDecorView().isAttachedToWindow()) return;
        session = AndroidWindowNavigation.forActivity(activity).session();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        adapter.registerContainer(STATIONARY, new StationaryPlayerContainer());
        PinnedRecyclerLayout layout = new PinnedRecyclerLayout(recycler, nativeModel::offset,
                new PinnedRecyclerLayout.Placement() {
                    @Override public void plan(RegisteredComponentAdapter.Control control,
                            FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                        ready.accept(placement(request));
                    }

                    @Override public void cancel(FocusController.Request request) {}
                });
        rowsContainer = new IndexedContainer(layout);
        adapter.registerContainer(ROWS, rowsContainer);
        observer = root.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(this);
        observer.addOnGlobalFocusChangeListener(this);
        observer.addOnWindowFocusChangeListener(this);
        schedule();
    }

    @Override public void onViewDetachedFromWindow(View view) {
        root.removeCallbacks(frame);
        if (session == null) return;
        removePanel();
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnGlobalFocusChangeListener(this);
            observer.removeOnWindowFocusChangeListener(this);
        }
        observer = null;
        session = null;
    }

    @Override public void onGlobalLayout() { refresh(); }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        if (!hasFocus) reorderMode.invalidate();
        updatePresentation();
    }

    @Override public void onGlobalFocusChanged(View before, View after) {
        if (handle == null) return;
        if (recycler.isInLayout()) schedule();
        else reorderMode.modelChanged();
        NavigationGraph.Key key = adapter.nativeFocusedKey();
        if (key != null) session.regions().focused(handle, key);
        updatePresentation();
    }

    private void schedule() {
        if (!root.isAttachedToWindow()) return;
        root.removeCallbacks(frame);
        root.postOnAnimation(frame);
    }

    private void refresh() {
        if (session == null) return;
        if (!expanded() || hidden || !root.isShown()) {
            if (handle != null) removePanel();
            return;
        }
        if (handle == null && !session.regions().canRegisterPanel()) return;
        try {
            List<?> committed = nativeModel.committed();
            if (committed == null) return;
            reorderMode.modelChanged();
            boolean editable = reorderHooksPresent && nativeModel.editableList() != null;
            boolean modelChanged = committed != source || editable != reorderEditable;
            boolean reordered = previewChanged;
            previewChanged = false;
            reorderEditable = editable;
            if (modelChanged || reordered) rebuild(committed);
            Map<Integer, BoundRow> mounted = currentHolders();

            Set<NavigationGraph.Key> available = new HashSet<>();
            List<QueuePanelNavigation.Target> targets = new ArrayList<>();
            fixedTargets(header, targets, available);
            for (Map.Entry<Integer, QueueNativeBindings.Row> entry : rows.entrySet()) {
                QueueNativeBindings.Row row = entry.getValue();
                BoundRow current = mounted.get(entry.getKey());
                boolean enabled = current == null ? row.track : clickable(row.key, current.action);
                targets.add(new QueuePanelNavigation.Target(row.key, enabled));
                if (enabled) available.add(row.key);
            }
            fixedTargets(footer, targets, available);
            Set<NavigationGraph.Key> handles = new HashSet<>();
            for (NavigationGraph.Key key : reorderTracks) {
                BoundRow mountedHandle = nativeRows.get(QueuePanelNavigation.reorderKey(key));
                if (mountedHandle != null && visible(mountedHandle.action)) handles.add(key);
            }
            NavigationGraph.Key entry = QueuePanelNavigation.first(targets, PLAY);
            if (entry == null) return;

            boolean rtl = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            boolean graphChanged = modelChanged || reordered || modelGraphDirty
                    || rtl != previousRtl || !available.equals(previous) || !handles.equals(previousReorder);
            if (handle == null || !session.regions().isRegistered(handle)) {
                handle = session.regions().registerPanel(
                        QueuePanelNavigation.graph(targets, handles, rtl), adapter, entry,
                        new PlayerEditInput(new NavigationInputTarget(session.focus(), null), reorderMode));
                if (session.regions().requestEntry(handle, paneRestore)) paneRestore = null;
            } else if (graphChanged) {
                modelGraphDirty = reorderMode.isActive();
                if (!modelGraphDirty) {
                    session.regions().updatePanel(handle, QueuePanelNavigation.graph(targets, handles, rtl), entry);
                }
            }
            previous = available;
            previousReorder = handles;
            previousRtl = rtl;
            mounted.forEach((index, row) -> {
                rowsContainer.onItemBound(row.row.key, index);
                NavigationGraph.Key dragKey = QueuePanelNavigation.reorderKey(row.row.key);
                if (handles.contains(row.row.key)) rowsContainer.onItemBound(dragKey, index);
            });
            updatePresentation();
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
            removePanel();
        }
    }

    private void rebuild(List<?> committed) throws ReflectiveOperationException {
        Map<Integer, QueueNativeBindings.Row> nextRows = new LinkedHashMap<>();
        Set<NavigationGraph.Key> unique = new HashSet<>();
        Set<NavigationGraph.Key> ambiguous = new HashSet<>();
        for (int index = 0; index < committed.size(); index++) {
            QueueNativeBindings.Row row = nativeModel.row(committed.get(index));
            if (row == null) continue;
            if (!unique.add(row.key)) ambiguous.add(row.key);
            nextRows.put(index, row);
        }
        if (!ambiguous.isEmpty()) {
            nextRows.values().removeIf(row -> ambiguous.contains(row.key));
        }
        Set<NavigationGraph.Key> editTracks = new HashSet<>();
        if (reorderEditable) {
            Map<Integer, Integer> types = new HashMap<>();
            nextRows.forEach((index, row) -> types.put(index, row.type));
            nextRows.forEach((index, row) -> {
                if (QueuePanelNavigation.canReorder(index, types)) editTracks.add(row.key);
            });
        }
        Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
        for (NavigationGraph.Key key : header.keySet()) {
            slots.put(key, new RegisteredComponentAdapter.Slot(STATIONARY, slots.size()));
        }
        for (NavigationGraph.Key key : footer.keySet()) {
            slots.put(key, new RegisteredComponentAdapter.Slot(STATIONARY, slots.size()));
        }
        nextRows.forEach((index, row) -> {
            RegisteredComponentAdapter.Slot slot = new RegisteredComponentAdapter.Slot(ROWS, index);
            slots.put(row.key, slot);
            if (editTracks.contains(row.key)) slots.put(QueuePanelNavigation.reorderKey(row.key), slot);
        });
        adapter.setModel(slots);
        reorderTracks = editTracks;
        rows = nextRows;
        source = committed;
    }

    private Map<Integer, BoundRow> currentHolders() throws ReflectiveOperationException {
        Map<Integer, BoundRow> mounted = new LinkedHashMap<>();
        for (Map.Entry<Object, QueueNativeBindings.Row> binding : new ArrayList<>(holderRows.entrySet())) {
            if (binding.getKey() == null) continue;
            View itemView = nativeModel.root(binding.getKey());
            if (itemView == null || itemView.getParent() != recycler || !itemView.isAttachedToWindow()) continue;
            int index = nativeModel.position(itemView);
            QueueNativeBindings.Row expected = rows.get(index);
            QueueNativeBindings.Row bound = binding.getValue();
            if (expected == null || expected.type != bound.type || !expected.key.equals(bound.key)) continue;
            View action = nativeModel.action(expected, itemView);
            if (action != null) {
                mounted.put(index, new BoundRow(expected, itemView, action, expected.key));
            }
        }
        Map<NavigationGraph.Key, BoundRow> mountedByKey = new HashMap<>();
        for (BoundRow binding : mounted.values()) {
            mountedByKey.put(binding.key, binding);
            if (!reorderTracks.contains(binding.key)) continue;
            Object holder = nativeModel.holder(binding.itemView);
            View handleView = binding.itemView.findViewById(DRAG_HANDLE);
            if (holder != null && LOCAL_TRACK_HOLDER.equals(holder.getClass().getName())
                    && handleView instanceof ImageView && visible(handleView)) {
                NavigationGraph.Key handleKey = QueuePanelNavigation.reorderKey(binding.key);
                mountedByKey.put(handleKey, new BoundRow(binding.row, binding.itemView, handleView, handleKey));
            }
        }
        for (Iterator<Map.Entry<NavigationGraph.Key, BoundRow>> iter = nativeRows.entrySet().iterator(); iter.hasNext();) {
            Map.Entry<NavigationGraph.Key, BoundRow> old = iter.next();
            BoundRow updated = mountedByKey.get(old.getKey());
            if (updated == null || old.getValue().action != updated.action
                    || !old.getValue().control.realized()) {
                old.getValue().control.close();
                releaseFocusable(old.getValue().action);
                iter.remove();
            }
        }
        for (BoundRow row : mountedByKey.values()) {
            boolean dragHandle = !row.key.equals(row.row.key);
            if (dragHandle || clickable(row.key, row.action)) ensureFocusable(row.action);
            if (nativeRows.containsKey(row.key)) continue;
            row.control = bind(row.key, row.action, row.row.track && !dragHandle, () -> dragHandle
                    ? beginReorder(row) : canActivateRow(row.key, row.action) && row.action.performClick(), row.itemView);
            nativeRows.put(row.key, row);
        }
        return mounted;
    }

    private boolean beginReorder(BoundRow row) {
        if (!reorderAvailable(row) || !reorder.target(row.row.key, (ImageView) row.action,
                () -> reorderAvailable(row))) return false;
        return reorderMode.begin(reorder, NativeEditMode.Rules.reorder(180));
    }

    private boolean reorderAvailable(BoundRow row) {
        return reorder != null && handle != null && expanded() && !hidden && root.hasWindowFocus()
                && session.regions().ownsInput(handle) && nativeRows.get(row.key) == row
                && visible(row.action) && row.action.isFocused() && reorderTracks.contains(row.row.key);
    }

    private boolean canActivateRow(NavigationGraph.Key key, View view) {
        if (!expanded() || hidden || !clickable(key, view)) return false;
        BoundRow binding = nativeRows.get(key);
        if (binding == null || binding.action != view) return false;
        try {
            if (source != nativeModel.committed()) return false;
            QueueNativeBindings.Row current = rows.get(nativeModel.position(binding.itemView));
            QueueNativeBindings.Row bound = holderRows.get(nativeModel.holder(binding.itemView));
            return current != null && bound != null && current.type == bound.type
                    && key.equals(current.key) && key.equals(bound.key);
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private void fixedTargets(Map<NavigationGraph.Key, View> group, List<QueuePanelNavigation.Target> targets,
            Set<NavigationGraph.Key> available) {
        group.forEach((key, view) -> {
            if (!clickable(key, view)) return;
            ensureFocusable(view);
            fixedControls.computeIfAbsent(key, ignored -> bind(key, view, false,
                    () -> expanded() && !hidden && clickable(key, view) && view.performClick()));
            targets.add(new QueuePanelNavigation.Target(key, true));
            available.add(key);
        });
    }

    private void ensureFocusable(View view) {
        if (!view.isFocusable()) {
            originalFocusable.putIfAbsent(view, view.getFocusable());
            view.setFocusable(true);
        }
    }

    private void releaseFocusable(View view) {
        Integer old = originalFocusable.remove(view);
        if (old != null) view.setFocusable(old);
    }

    private NativeViewControl bind(NavigationGraph.Key key, View view, boolean media,
            java.util.function.BooleanSupplier action, View... mediaAncestors) {
        NativeViewControl control = new NativeViewControl(adapter, key, QueuePanelNavigation.ROUTE,
                QueuePanelNavigation.SCOPE, view, action);
        FocusPresentationGroup group = presentation.computeIfAbsent(key.group, ignored -> new FocusPresentationGroup());
        control.bindPresentation(group, media ? FocusStyle.Role.MEDIA : FocusStyle.Role.ACTION,
                media ? view : null, () -> new AndroidViewFocusBinding.Flags(
                        view.isSelected(), view.isActivated(), false, false),
                media ? new RowDrawing(view) : new PlayerFocusBackground(view, false), mediaAncestors);
        return control;
    }

    private RegisteredComponentAdapter.Plan placement(FocusController.Request request) {
        BoundRow row = nativeRows.get(request.target.key);
        if (row == null || !row.action.isFocused() || request.isCancelled()) {
            return new RegisteredComponentAdapter.Plan(null, null, false);
        }
        int current = nativeModel.offset();
        int maximum = nativeModel.range();
        PositionPlanner.Span viewport = new PositionPlanner.Span(recycler.getPaddingTop(),
                Math.max(recycler.getPaddingTop(), recycler.getHeight() - recycler.getPaddingBottom()));
        PositionPlanner.Span bounds = new PositionPlanner.Span(row.itemView.getTop(), row.itemView.getBottom());
        PositionPlanner.AxisSnapshot axis = new PositionPlanner.AxisSnapshot(viewport, 0, maximum, current);
        Integer restore = request.restoreFrame == null ? null : request.restoreFrame.scrollOffsets.get(ROWS);
        double target;
        if (restore == null) {
            target = PositionPlanner.rowBottom(axis, bounds, bounds, 0);
        } else {
            int recovered = Math.max(0, Math.min(maximum, restore));
            int delta = current - recovered;
            PositionPlanner.Span restoredBounds = new PositionPlanner.Span(bounds.leading + delta, bounds.trailing + delta);
            target = PositionPlanner.ensureVisible(
                    new PositionPlanner.AxisSnapshot(viewport, 0, maximum, recovered), restoredBounds);
        }
        NativeScrollAxis scroll = new NativeScrollAxis(nativeModel::offset, nativeModel::range,
                destination -> recycler.scrollBy(0, destination - nativeModel.offset()));
        return new RegisteredComponentAdapter.Plan(null, new PositionController.Placement(scroll, target),
                !ValueAnimator.areAnimatorsEnabled());
    }

    private void removePanel() {
        reorderMode.invalidate();
        if (handle != null) session.regions().remove(handle);
        handle = null;
        updatePresentation();
        fixedControls.values().forEach(NativeViewControl::close);
        fixedControls.clear();
        nativeRows.values().forEach(row -> row.control.close());
        nativeRows.clear();
        for (View view : originalFocusable.keySet().toArray(new View[0])) releaseFocusable(view);
        presentation.clear();
        previous.clear();
        previousReorder.clear();
        modelGraphDirty = false;
        reorderEditable = false;
        source = null;
    }

    private void updatePresentation() {
        boolean active = handle != null && session.regions().ownsInput(handle);
        for (FocusPresentationGroup group : presentation.values()) group.context(active, true, false);
    }

    private static final class BoundRow {
        final QueueNativeBindings.Row row;
        final View itemView;
        final View action;
        final NavigationGraph.Key key;
        NativeViewControl control;

        BoundRow(QueueNativeBindings.Row row, View itemView, View action, NavigationGraph.Key key) {
            this.row = row;
            this.itemView = itemView;
            this.action = action;
            this.key = key;
        }
    }

    private static final class RowDrawing implements AndroidViewFocusBinding.Drawing {
        private final View view;
        private float original;
        private boolean dimmed;

        RowDrawing(View view) { this.view = view; }

        @Override public void present(FocusStyle.Presentation presentation) {
            if (presentation.contentBrightness >= 1) {
                clear();
                return;
            }
            if (!dimmed) original = view.getAlpha();
            dimmed = true;
            view.setAlpha(original * (float) presentation.contentBrightness);
        }

        @Override public void clear() {
            if (dimmed) view.setAlpha(original);
            dimmed = false;
        }
    }
}
