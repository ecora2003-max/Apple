package tv.applemusic.navigation.modal;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeScrollAxis;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.host.PinnedRecyclerLayout;
import tv.applemusic.navigation.input.AndroidInputDispatcher;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.position.IndexedContainer;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.AndroidViewFocusTint;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

/** Native TV owner of the ActionSheetDialogFragment Recycler command list, independently of its media header. */
public final class PinnedActionSheetOwner implements AutoCloseable, DialogInterface.OnKeyListener,
        View.OnAttachStateChangeListener, ViewTreeObserver.OnWindowFocusChangeListener {
    private static final String TAG = "TVActionSheet";
    private static final String PACKAGE = "com.apple.android.music.common.actionsheet.";
    private static final String FRAGMENT = PACKAGE + "ActionSheetDialogFragment";
    private static final String ROW_MODEL = "com.apple.android.music.model.CommonHeaderCollectionItem";
    private static final String ROUTE = "native-action-sheet";
    private static final String SCOPE = "dialog";
    private static final int RECYCLER = 0x7f0a0094;
    private static final int ALTERNATE = 0x7f0a008d;
    private static final int ROW_VIEW = 0x7f0a06ff;
    private static final ColorStateList GRAY = ColorStateList.valueOf(Color.rgb(94, 94, 94));
    private static final Map<Object, NavigationHistory.Frame> ORIGINS = new WeakHashMap<>();
    private static final Map<Object, PinnedActionSheetOwner> FRAGMENTS = new IdentityHashMap<>();
    private static final Map<Object, PinnedActionSheetOwner> ADAPTERS = new IdentityHashMap<>();

    private final Object fragment;
    private final Activity activity;
    private final Dialog dialog;
    private final View decor;
    private final ViewGroup recycler;
    private final NativeList nativeList;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = this::refreshSafely;
    private final ViewTreeObserver.OnGlobalLayoutListener layout = this::scheduleRefresh;
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();
    private final AndroidWindowNavigation host;
    private final AndroidInputDispatcher dispatcher;
    private final BoundNavigationSession session;
    private final RegisteredComponentAdapter adapter;
    private final IndexedContainer indexed;
    private final Map<Object, Evidence> evidence = new WeakHashMap<>();
    private final Map<NavigationGraph.Key, RowBinding> bindings = new HashMap<>();
    private AndroidWindowNavigation.ModalToken token;
    private ViewTreeObserver observer;
    private ActionSheetRows rows;
    private NavigationGraph graph;
    private BoundNavigationSession.Scope scope;
    private NavigationHistory.Frame suspendedFrame;
    private boolean owning, entered;
    private RowBinding attemptedEntry;
    private boolean listenerInstalled;
    private boolean closed;

    /** The native opener clears underlying focus after scheduling the dialog transaction. */
    public static void prepare(Object fragment, Activity activity) {
        if (!named(fragment, FRAGMENT) || !tv(activity)) return;
        try {
            AndroidWindowNavigation host = AndroidWindowNavigation.forActivity(activity);
            NavigationHistory.Frame origin = host.session().regions().captureFocusedOrigin();
            if (origin != null) ORIGINS.put(fragment, origin);
        } catch (RuntimeException failure) {
            Log.w(TAG, "Native action sheet origin unavailable");
        }
    }

    /** Called after the original view creation has assigned the native Recycler adapter. */
    public static void attach(Object fragment, View root) {
        if (fragment == null || root == null || !FRAGMENT.equals(fragment.getClass().getName())) return;
        NavigationHistory.Frame origin = ORIGINS.remove(fragment);
        detach(fragment);
        PinnedActionSheetOwner owner = null;
        try {
            Activity activity = (Activity) fragment.getClass().getMethod("getActivity").invoke(fragment);
            Dialog dialog = (Dialog) fragment.getClass().getMethod("getDialog").invoke(fragment);
            View recycler = root.findViewById(RECYCLER);
            View alternate = root.findViewById(ALTERNATE);
            if (!tv(activity) || dialog == null || !named(dialog, PACKAGE + "v")
                    || dialog.getWindow() == null || !(recycler instanceof ViewGroup)
                    || recycler.getVisibility() != View.VISIBLE || alternate == null
                    || alternate.getVisibility() == View.VISIBLE) return;
            NativeList list = new NativeList(recycler, fragment);
            ActionSheetRows rows = list.readRows();
            if (rows == null) return;
            owner = new PinnedActionSheetOwner(fragment, activity, dialog, (ViewGroup) recycler, list);
            owner.start(rows, origin);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            if (owner != null) owner.closeSafely();
            Log.w(TAG, "Pinned native action sheet unavailable");
        }
    }

    /** Runs before original fragment teardown; detach also ends the actual dialog window. */
    public static void detach(Object fragment) {
        ORIGINS.remove(fragment);
        PinnedActionSheetOwner owner = FRAGMENTS.get(fragment);
        if (owner != null) owner.closeSafely();
    }

    /** Exact ungrouped native bind point, after the original generated binding receives the model. */
    public static void modelBound(Object adapter, Object holder, int index, Object item) {
        PinnedActionSheetOwner owner = ADAPTERS.get(adapter);
        if (owner == null || owner.closed) return;
        try {
            Object command = owner.nativeList.commandAt(index);
            if (command != null) owner.evidence.put(holder, new Evidence(command, item, index));
            else owner.evidence.remove(holder);
            owner.scheduleRefresh();
        } catch (ReflectiveOperationException | RuntimeException failure) {
            owner.closeSafely();
        }
    }

    private PinnedActionSheetOwner(Object fragment, Activity activity, Dialog dialog,
            ViewGroup recycler, NativeList nativeList) {
        this.fragment = fragment;
        this.activity = activity;
        this.dialog = dialog;
        this.recycler = recycler;
        this.nativeList = nativeList;
        decor = dialog.getWindow().getDecorView();
        host = AndroidWindowNavigation.forActivity(activity);
        InputRouter router = new InputRouter();
        dispatcher = new AndroidInputDispatcher(router);
        session = new BoundNavigationSession(router, dispatcher::setContext);
        session.suspend();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        indexed = new IndexedContainer(new PinnedRecyclerLayout(recycler, nativeList::offset,
                new PinnedRecyclerLayout.Placement() {
                    @Override public void plan(RegisteredComponentAdapter.Control control,
                            FocusController.Request request, Consumer<RegisteredComponentAdapter.Plan> ready) {
                        ready.accept(ensureVisible((NativeViewControl) control));
                    }
                    @Override public void cancel(FocusController.Request request) {}
                }));
        adapter.registerContainer(ActionSheetRows.GROUP, indexed);
    }

    private void start(ActionSheetRows initial, NavigationHistory.Frame origin) {
        FRAGMENTS.put(fragment, this);
        ADAPTERS.put(nativeList.adapter, this);
        token = host.pushModal(origin != null ? origin : host.session().regions().captureFocusedOrigin());
        for (PinnedActionSheetOwner owner : new ArrayList<>(FRAGMENTS.values())) {
            if (owner != this && owner.host == host) owner.updateOwnership();
        }
        installRows(initial);
        dialog.setOnKeyListener(this);
        listenerInstalled = true;
        decor.addOnAttachStateChangeListener(this);
        if (decor.isAttachedToWindow()) onViewAttachedToWindow(decor);
    }

    @Override public boolean onKey(DialogInterface source, int ignored, KeyEvent event) {
        if (closed || source != dialog || !AndroidInputDispatcher.isNavigationEvent(event)) return false;
        if (event.getKeyCode() != KeyEvent.KEYCODE_BACK) refreshSafely();
        updateOwnership();
        return dispatcher.dispatch(event);
    }

    private void scheduleRefresh() {
        if (closed) return;
        if (!handler.hasCallbacks(update)) handler.post(update);
    }

    private void refreshSafely() {
        if (closed || !recycler.isAttachedToWindow()) return;
        try {
            ActionSheetRows next = nativeList.readRows();
            if (next == null) {
                closeSafely();
                return;
            }
            if (!rows.matches(next)) installRows(next);
            syncHolders();
            updateOwnership();
            confirmInitialEntry();
        } catch (ReflectiveOperationException | RuntimeException failure) {
            closeSafely();
            Log.w(TAG, "Native action sheet binding changed");
        }
    }

    private void confirmInitialEntry() {
        if (!owning || entered) return;
        NavigationGraph.Node first = graph.entry(group -> null);
        if (first == null) return;
        RowBinding binding = bindings.get(first.key);
        if (binding == null) return;
        if (!first.key.equals(session.focus().confirmedFocus()) && !session.focus().hasPendingFocus()
                && attemptedEntry != binding) {
            // An initial realization may have expired before the native holder attached.
            attemptedEntry = binding;
            scope = session.enter(graph, adapter, null, null, null);
        }
        if (first.key.equals(session.focus().confirmedFocus()) && binding.view.isFocused()) {
            entered = true;
            attemptedEntry = null;
        }
    }

    private void installRows(ActionSheetRows next) {
        clearBindings();
        rows = next;
        graph = rows.graph(ROUTE, SCOPE);
        adapter.setModel(rows.slots());
        if (scope == null) scope = session.enter(graph, adapter, null, null, null);
        else session.update(scope, graph);
    }

    private void syncHolders() throws ReflectiveOperationException {
        for (RegisteredComponentAdapter.Slot slot : rows.slots().values()) {
            int index = slot.index;
            ActionSheetRows.Row row = rows.at(index);
            Object holder = nativeList.holderAt.invoke(recycler, index);
            Evidence bound = evidence.get(holder);
            View view = nativeList.actionView(holder, bound, row, index);
            RowBinding previous = bindings.get(row.key);
            if (previous != null && (previous.view != view || previous.evidence != bound
                    || !previous.view.isAttachedToWindow())) {
                previous.close();
                bindings.remove(row.key);
                previous = null;
            }
            if (view != null && previous == null) {
                RowBinding binding = new RowBinding(row, bound, holder, view);
                bindings.put(row.key, binding);
                indexed.onItemBound(row.key, index);
            }
        }
    }

    private RegisteredComponentAdapter.Plan ensureVisible(NativeViewControl control) {
        View target = control.view();
        Rect rect = new Rect(0, 0, target.getWidth(), target.getHeight());
        recycler.offsetDescendantRectToMyCoords(target, rect);
        int offset = nativeList.offset();
        int bottom = recycler.getHeight() - recycler.getPaddingBottom();
        int top = recycler.getPaddingTop();
        int maximum = nativeList.maximum();
        if (bottom <= top || rect.isEmpty()) return new RegisteredComponentAdapter.Plan(null, null, true);
        PositionPlanner.AxisSnapshot snapshot = new PositionPlanner.AxisSnapshot(
                new PositionPlanner.Span(top, bottom), 0, maximum, offset);
        double goal = PositionPlanner.ensureVisible(snapshot, new PositionPlanner.Span(rect.top, rect.bottom));
        if (goal == offset) return new RegisteredComponentAdapter.Plan(null, null, true);
        NativeScrollAxis axis = new NativeScrollAxis(nativeList::offset, nativeList::maximum,
                next -> recycler.scrollBy(0, next - nativeList.offset()));
        return new RegisteredComponentAdapter.Plan(null, new PositionController.Placement(axis, goal),
                !ValueAnimator.areAnimatorsEnabled());
    }

    private void updateOwnership() {
        if (closed) return;
        WindowInsets insets = decor.getRootWindowInsets();
        boolean available = host.isTopModal(token) && dialog.isShowing() && decor.isShown()
                && decor.isAttachedToWindow() && decor.hasWindowFocus() && tv(activity)
                && recycler.isAttachedToWindow()
                && Objects.equals(decor.getWindowToken(), recycler.getWindowToken())
                && (insets == null || !insets.isVisible(WindowInsets.Type.ime()));
        if (available == owning) return;
        owning = available;
        if (available) {
            if (suspendedFrame != null) scope = session.enter(graph, adapter, null, null, suspendedFrame);
            suspendedFrame = null;
            session.resume();
        } else {
            suspendedFrame = session.snapshot(scope, null);
            session.suspend();
        }
        presentation.context(owning, true, !ValueAnimator.areAnimatorsEnabled());
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        observer = decor.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        observer.addOnGlobalLayoutListener(layout);
        refreshSafely();
        updateOwnership();
    }

    @Override public void onViewDetachedFromWindow(View view) { closeSafely(); }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        if (hasFocus) refreshSafely();
        updateOwnership();
    }

    private void clearBindings() {
        for (RowBinding binding : bindings.values()) binding.close();
        bindings.clear();
    }

    private void closeSafely() {
        try { close(); }
        catch (RuntimeException failure) { Log.w(TAG, "Native action sheet teardown unavailable"); }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        FRAGMENTS.remove(fragment, this);
        ADAPTERS.remove(nativeList.adapter, this);
        handler.removeCallbacks(update);
        decor.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) {
            observer.removeOnWindowFocusChangeListener(this);
            observer.removeOnGlobalLayoutListener(layout);
        }
        if (listenerInstalled) dialog.setOnKeyListener(null);
        try {
            session.close();
            dispatcher.detach();
            clearBindings();
            evidence.clear();
        } finally {
            if (token != null) host.closeModal(token);
            for (PinnedActionSheetOwner owner : new ArrayList<>(FRAGMENTS.values())) {
                if (owner.host == host) owner.updateOwnership();
            }
        }
    }

    private static boolean tv(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()
                || (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                != Configuration.UI_MODE_TYPE_TELEVISION) return false;
        AccessibilityManager accessibility = activity.getSystemService(AccessibilityManager.class);
        return accessibility == null || !accessibility.isTouchExplorationEnabled();
    }

    private static boolean named(Object value, String className) {
        return value != null && className.equals(value.getClass().getName());
    }

    private final class RowBinding implements AutoCloseable {
        final Evidence evidence;
        final View view;
        final NativeViewControl control;
        final int originalFocusable;

        RowBinding(ActionSheetRows.Row row, Evidence evidence, Object holder, View view) {
            this.evidence = evidence;
            this.view = view;
            originalFocusable = view.getFocusable();
            view.setFocusable(View.FOCUSABLE);
            control = new NativeViewControl(adapter, row.key, ROUTE, SCOPE, view,
                    () -> activate(row, evidence, holder, view));
            control.bindPresentation(presentation, FocusStyle.Role.ACTION, null,
                    () -> new AndroidViewFocusBinding.Flags(
                            nativeList.checked(evidence.item), false, false, false),
                    new AndroidViewFocusTint(view, GRAY));
        }

        @Override public void close() {
            control.close();
            if (view.getFocusable() == View.FOCUSABLE) view.setFocusable(originalFocusable);
        }
    }

    private boolean activate(ActionSheetRows.Row row, Evidence bound, Object holder, View view) {
        try {
            if (!owning || !view.isFocused() || evidence.get(holder) != bound
                    || nativeList.holderAt.invoke(recycler, bound.index) != holder
                    || nativeList.actionView(holder, bound, row, bound.index) != view
                    || nativeList.commandAt(bound.index) != row.command
                    || !nativeList.enabled(bound.item)
                    || !nativeList.enabledAt(bound.index)) return false;
            return view.performClick();
        } catch (ReflectiveOperationException failure) {
            return false;
        }
    }

    private static final class Evidence {
        final Object command;
        final Object item;
        final int index;

        Evidence(Object command, Object item, int index) {
            this.command = command;
            this.item = item;
            this.index = index;
        }
    }

    private static final class NativeList {
        final Object adapter;
        final Object source;
        final Object controller;
        final View recycler;
        final Field adapterSource;
        final Field adapterController;
        final Field ordered, mediaHeader;
        final Field handlerCommands;
        final Field rowBinding;
        final Field rowModel;
        final Field rowPosition;
        final Field rowController;
        final Field rowClickView;
        final Method currentAdapter;
        final Method itemCount;
        final Method itemAt;
        final Method isEnabled;
        final Method isChecked;
        final Method holderAt;
        final Method offset;
        final Method range;
        final Method extent;

        NativeList(View recycler, Object fragment) throws ReflectiveOperationException {
            this.recycler = recycler;
            ClassLoader loader = fragment.getClass().getClassLoader();
            Class<?> nativeRecycler = Class.forName("androidx.recyclerview.widget.RecyclerView", false, loader);
            Class<?> nativeHolder = Class.forName("Z6.d$b", false, loader);
            Class<?> binding = Class.forName("q8.Kd", false, loader);
            Class<?> rowClass = Class.forName(ROW_MODEL, false, loader);
            currentAdapter = nativeRecycler.getMethod("getAdapter");
            adapter = currentAdapter.invoke(recycler);
            if (!named(adapter, "Z6.b")) throw new IllegalArgumentException("Unsupported action sheet adapter");
            Class<?> adapterClass = adapter.getClass();
            adapterSource = adapterClass.getField("d");
            adapterController = adapterClass.getField("k");
            source = adapterSource.get(adapter);
            controller = adapterController.get(adapter);
            Object renderer = adapterClass.getField("e").get(adapter);
            boolean standard = named(renderer, PACKAGE + "E") && named(source, PACKAGE + "t")
                    && named(controller, PACKAGE + "e");
            boolean recommendations = named(renderer, "M7.c") && named(source, "M7.b") && named(controller, "M7.a");
            if (!standard && !recommendations) throw new IllegalArgumentException("Unsupported action sheet controller");
            ordered = source.getClass().getField(standard ? "c" : "h");
            mediaHeader = source.getClass().getField(standard ? "b" : "g");
            if (controller.getClass().getField("T").get(controller) != fragment
                    || controller.getClass().getField(standard ? "W" : "V").get(controller) != mediaHeader.get(source)) {
                throw new IllegalArgumentException("Mismatched action sheet owner");
            }
            handlerCommands = controller.getClass().getField("U");
            itemCount = source.getClass().getMethod("getItemCount");
            itemAt = source.getClass().getMethod("getItemAtIndex", int.class);
            isEnabled = rowClass.getMethod("isEnabled");
            isChecked = rowClass.getMethod("isShowCheckMark");
            holderAt = nativeRecycler.getMethod("J", int.class);
            rowBinding = nativeHolder.getField("u");
            rowModel = binding.getField("f0");
            rowPosition = binding.getField("h0");
            rowController = binding.getField("g0");
            rowClickView = binding.getField("a0");
            offset = nativeRecycler.getMethod("computeVerticalScrollOffset");
            range = nativeRecycler.getMethod("computeVerticalScrollRange");
            extent = nativeRecycler.getMethod("computeVerticalScrollExtent");
        }

        ActionSheetRows readRows() throws ReflectiveOperationException {
            if (!isCurrent()) return null;
            List<?> commands = (List<?>) ordered.get(source);
            List<?> actions = (List<?>) handlerCommands.get(controller);
            int first = firstCommandIndex(commands.size());
            if (commands.size() != actions.size() || first < 0) return null;
            List<ActionSheetRows.Row> rows = new ArrayList<>();
            for (int index = 0; index < commands.size(); index++) {
                Object command = commands.get(index);
                if (command != actions.get(index)) return null;
                String id = commandId(command);
                if (id == null) return null;
                rows.add(new ActionSheetRows.Row(command, id, enabledAt(first + index)));
            }
            return new ActionSheetRows(rows, first);
        }

        private int firstCommandIndex(int count) throws ReflectiveOperationException {
            int total = (int) itemCount.invoke(source);
            if (total == count) return 0;
            // In the header branch t.getItemAtIndex(0) returns the controller's original media object.
            Object header = mediaHeader.get(source);
            if (total == count + 1 && header != null && itemAt.invoke(source, 0) == header) return 1;
            return -1;
        }

        private String commandId(Object command) throws ReflectiveOperationException {
            if (named(command, PACKAGE + "A")) return ((Enum<?>) command).name();
            if (!named(command, PACKAGE + "D")) return null;
            Object concert = command.getClass().getField("a").get(command);
            if (!named(concert, "com.apple.android.music.model.Concert")) return null;
            Object id = concert.getClass().getMethod("getId").invoke(concert);
            if (!(id instanceof String) || ((String) id).isEmpty()) return null;
            return "ticket:" + id + ":" + command.getClass().getField("b").getInt(command);
        }

        Object commandAt(int index) throws ReflectiveOperationException {
            if (!isCurrent()) return null;
            List<?> commands = (List<?>) ordered.get(source);
            List<?> actions = (List<?>) handlerCommands.get(controller);
            int first = firstCommandIndex(commands.size());
            int ordinal = index - first;
            if (first < 0 || ordinal < 0 || ordinal >= commands.size() || ordinal >= actions.size()) return null;
            Object command = commands.get(ordinal);
            return command == actions.get(ordinal) ? command : null;
        }

        boolean enabledAt(int index) throws ReflectiveOperationException {
            return enabled(itemAt.invoke(source, index));
        }

        boolean enabled(Object item) throws ReflectiveOperationException {
            return named(item, ROW_MODEL) && (boolean) isEnabled.invoke(item);
        }

        private boolean isCurrent() throws ReflectiveOperationException {
            return currentAdapter.invoke(recycler) == adapter && adapterSource.get(adapter) == source
                    && adapterController.get(adapter) == controller;
        }

        boolean checked(Object item) {
            try { return (boolean) isChecked.invoke(item); }
            catch (ReflectiveOperationException failure) { return false; }
        }

        View actionView(Object holder, Evidence evidence, ActionSheetRows.Row row, int index)
                throws ReflectiveOperationException {
            if (evidence == null || !row.enabled || evidence.command != row.command
                    || evidence.index != index || !named(holder, "Z6.d$b")
                    || !named(evidence.item, ROW_MODEL)) return null;
            Object binding = rowBinding.get(holder);
            if (!named(binding, "q8.Ld") || rowModel.get(binding) != evidence.item
                    || rowPosition.getInt(binding) != index || rowController.get(binding) != controller) return null;
            View view = (View) rowClickView.get(binding);
            return view != null && view.getId() == ROW_VIEW && view.isAttachedToWindow()
                    && view.isShown() && view.isEnabled() && view.hasOnClickListeners() ? view : null;
        }

        int offset() { return metric(offset); }
        int maximum() { return Math.max(offset(), metric(range) - metric(extent)); }

        private int metric(Method method) {
            try { return (int) method.invoke(recycler); }
            catch (ReflectiveOperationException failure) { return 0; }
        }
    }
}
