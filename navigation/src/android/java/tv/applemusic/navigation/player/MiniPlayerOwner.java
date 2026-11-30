package tv.applemusic.navigation.player;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewTreeObserver;

import java.lang.reflect.Field;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

import static tv.applemusic.navigation.player.MiniPlayerNavigation.Action;
import static tv.applemusic.navigation.player.MiniPlayerNavigation.GROUP;
import static tv.applemusic.navigation.player.MiniPlayerNavigation.ROUTE;
import static tv.applemusic.navigation.player.MiniPlayerNavigation.SCOPE;

/** Native fragment and DataBinding entry points for the shared, collapsed player sheet. */
public final class MiniPlayerOwner implements View.OnAttachStateChangeListener,
        View.OnLayoutChangeListener, ViewTreeObserver.OnGlobalFocusChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener {
    private static final int MINI_PLAYER = 0x7f0a078c;
    private static final int ITEM_TEXT = 0x7f0a0797;
    private static final int ITEM_ARTWORK = 0x7f0a0b4b;
    private static final int STATE_COLLAPSED = 4;
    private static final int STATE_HIDDEN = 5;

    private static final Map<Object, MiniPlayerOwner> FRAGMENTS = new IdentityHashMap<>();
    private static final Map<View, MiniPlayerOwner> ROOTS = new IdentityHashMap<>();
    private static final Map<Activity, MiniPlayerOwner> WINDOWS = new IdentityHashMap<>();

    private final View root;
    private final View miniPlayer;
    private final Activity activity;
    private final Object sheetBehavior;
    private final Field sheetState;
    private final EnumMap<Action, View> views = new EnumMap<>(Action.class);
    private final EnumMap<Action, NativeViewControl> controls = new EnumMap<>(Action.class);
    private final EnumMap<Action, Integer> originalFocusability = new EnumMap<>(Action.class);
    private final Runnable refreshNextFrame = this::refresh;
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();
    private final MiniPlayerNavigation.Layout layout;

    private ViewTreeObserver observer;
    private BoundNavigationSession session;
    private RegisteredComponentAdapter adapter;
    private WindowRouteCoordinator.Handle handle;
    private EnumSet<Action> previous = EnumSet.noneOf(Action.class);
    private boolean previousRtl;
    private boolean nativePanel;

    private MiniPlayerOwner(View root, Activity activity, Object sheetBehavior, Field sheetState) {
        this.root = root;
        this.activity = activity;
        this.sheetBehavior = sheetBehavior;
        this.sheetState = sheetState;
        miniPlayer = root.findViewById(MINI_PLAYER);
        if (miniPlayer != null) {
            add(miniPlayer, Action.SHUFFLE, 0x7f0a01ad);
            add(miniPlayer, Action.PREVIOUS, 0x7f0a078e);
            add(miniPlayer, Action.PLAY_PAUSE, 0x7f0a0792);
            add(miniPlayer, Action.NEXT, 0x7f0a0791);
            add(miniPlayer, Action.REPEAT, 0x7f0a01ac);
            add(miniPlayer, Action.CURRENT_ITEM, 0x7f0a0790);
            add(miniPlayer, Action.MORE, 0x7f0a0888);
            add(miniPlayer, Action.LYRICS, 0x7f0a0731);
            add(miniPlayer, Action.QUEUE, 0x7f0a0917);
        }
        layout = MiniPlayerNavigation.Layout.fromNativeControls(views.keySet());
    }

    /** The actual fragment has finished inflation and owns this exact root and sheet behavior. */
    public static void attach(Object fragment, View root, Object sheetBehavior) {
        if (root == null || sheetBehavior == null) return;
        Activity activity = activity(root.getContext());
        if (activity == null || (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_TYPE_MASK) != Configuration.UI_MODE_TYPE_TELEVISION) return;
        try {
            // Pinned native field read by PlayerMainFragment itself; no state is written.
            Field state = sheetBehavior.getClass().getField("n0");
            if (state.getType() != int.class) return;
            detach(fragment);
            MiniPlayerOwner owner = new MiniPlayerOwner(root, activity, sheetBehavior, state);
            if (owner.views.isEmpty()) return;
            FRAGMENTS.put(fragment, owner);
            ROOTS.put(root, owner);
            root.addOnAttachStateChangeListener(owner);
            if (root.isAttachedToWindow()) owner.onViewAttachedToWindow(root);
        } catch (NoSuchFieldException ignored) {
            // Unexpected original behavior: keep its native input and playback.
        }
    }

    /** Native parent DataBinding has applied new enabled, visibility and media values. */
    public static void rendered(View root) {
        MiniPlayerOwner owner = ROOTS.get(root);
        if (owner != null) owner.refresh();
    }

    /** Native bottom-sheet state changed, before the original transition callback runs. */
    public static void stateChanged(Object fragment) {
        MiniPlayerOwner owner = FRAGMENTS.get(fragment);
        if (owner != null) {
            owner.refresh();
            owner.root.removeCallbacks(owner.refreshNextFrame);
            owner.root.postOnAnimation(owner.refreshNextFrame);
        }
    }

    public static void detach(Object fragment) {
        MiniPlayerOwner owner = FRAGMENTS.remove(fragment);
        if (owner == null) return;
        ROOTS.remove(owner.root, owner);
        owner.root.removeCallbacks(owner.refreshNextFrame);
        owner.root.removeOnAttachStateChangeListener(owner);
        owner.onViewDetachedFromWindow(owner.root);
    }

    /** Exact top edge of the native collapsed bar for a route's window-relative viewport. */
    public static int topInWindow(Activity activity) {
        MiniPlayerOwner owner = WINDOWS.get(activity);
        if (owner == null || owner.sheetState() != STATE_COLLAPSED || owner.miniPlayer.getAlpha() <= 0) return -1;
        View bar = owner.views.get(Action.CURRENT_ITEM);
        if (bar == null || !bar.isAttachedToWindow() || !bar.isShown() || bar.getHeight() == 0) return -1;
        int[] location = new int[2];
        bar.getLocationInWindow(location);
        return location[1];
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

    private void add(View player, Action action, int id) {
        View view = player.findViewById(id);
        if (view != null) views.put(action, view);
    }

    @Override
    public void onViewAttachedToWindow(View view) {
        if (session != null || !activity.getWindow().getDecorView().isAttachedToWindow()) return;
        session = AndroidWindowNavigation.forActivity(activity).session();
        WINDOWS.put(activity, this);
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        adapter.registerContainer(GROUP, new StationaryPlayerContainer());
        Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
        for (int i = 0; i < layout.actions.size(); i++) {
            Action action = layout.actions.get(i);
            if (views.containsKey(action)) slots.put(action.key, new RegisteredComponentAdapter.Slot(GROUP, i));
        }
        adapter.setModel(slots);
        for (Action action : layout.actions) {
            View control = views.get(action);
            if (control != null) bind(action, control);
        }
        observer = root.getViewTreeObserver();
        observer.addOnGlobalFocusChangeListener(this);
        observer.addOnWindowFocusChangeListener(this);
        root.addOnLayoutChangeListener(this);
        refresh();
    }

    private void bind(Action action, View view) {
        NativeViewControl control = new NativeViewControl(adapter, action.key, ROUTE, SCOPE, view,
                () -> sheetState() == STATE_COLLAPSED && canAct(view) && view.performClick());
        controls.put(action, control);
        PlayerFocusBackground drawing;
        if (action == Action.CURRENT_ITEM) {
            View artwork = view.findViewById(ITEM_ARTWORK), text = view.findViewById(ITEM_TEXT);
            if (artwork == null || text == null || artwork.getParent() != view || text.getParent() != view) return;
            drawing = new PlayerFocusBackground(view, artwork, text, views.values().toArray(new View[0]));
        } else {
            drawing = new PlayerFocusBackground(view, true);
        }
        control.bindPresentation(presentation, FocusStyle.Role.ACTION, null,
                () -> new AndroidViewFocusBinding.Flags(view.isSelected(), view.isActivated(), false, false), drawing);
    }

    @Override
    public void onViewDetachedFromWindow(View view) {
        if (session == null) return;
        WINDOWS.remove(activity, this);
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalFocusChangeListener(this);
            observer.removeOnWindowFocusChangeListener(this);
        }
        observer = null;
        root.removeCallbacks(refreshNextFrame);
        root.removeOnLayoutChangeListener(this);
        presentation.context(false, true, false);
        if (handle != null) session.regions().remove(handle);
        handle = null;
        for (NativeViewControl control : controls.values()) control.close();
        controls.clear();
        for (Map.Entry<Action, Integer> entry : originalFocusability.entrySet()) {
            views.get(entry.getKey()).setFocusable(entry.getValue());
        }
        originalFocusability.clear();
        previous.clear();
        nativePanel = false;
        adapter = null;
        session = null;
    }

    @Override
    public void onLayoutChange(View view, int left, int top, int right, int bottom,
            int oldLeft, int oldTop, int oldRight, int oldBottom) {
        refresh();
    }

    @Override
    public void onGlobalFocusChanged(View before, View after) {
        if (handle == null) return;
        for (Action action : previous) {
            if (views.get(action) == after && after.isFocused()) {
                session.regions().focused(handle, action.key);
                break;
            }
        }
        updatePresentation();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        if (session != null) refresh();
    }

    private int sheetState() {
        try {
            return sheetState.getInt(sheetBehavior);
        } catch (IllegalAccessException ignored) {
            return STATE_HIDDEN;
        }
    }

    private boolean canAct(View view) {
        return miniPlayer != null && miniPlayer.getAlpha() > 0 && view.isAttachedToWindow()
                && view.isShown() && view.getAlpha() > 0 && view.isEnabled()
                && view.isClickable() && view.hasOnClickListeners();
    }

    private void refresh() {
        if (session == null) return;
        int state = sheetState();
        boolean handoff = state != STATE_COLLAPSED && state != STATE_HIDDEN;
        EnumSet<Action> available = EnumSet.noneOf(Action.class);
        if (state == STATE_COLLAPSED) {
            for (Map.Entry<Action, View> entry : views.entrySet()) {
                if (canAct(entry.getValue())) available.add(entry.getKey());
            }
        }
        for (Map.Entry<Action, View> entry : views.entrySet()) {
            Action action = entry.getKey();
            View view = entry.getValue();
            if (available.contains(action) && !view.isFocusable()) {
                originalFocusability.putIfAbsent(action, view.getFocusable());
                view.setFocusable(true);
            } else if (!available.contains(action) && originalFocusability.containsKey(action)) {
                view.setFocusable(originalFocusability.remove(action));
            }
        }
        boolean rtl = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        boolean changed = !previous.equals(available) || previousRtl != rtl;
        previous = available;
        previousRtl = rtl;
        NavigationGraph.Key entry = layout.entry(available);
        boolean registered = handle != null && session.regions().isRegistered(handle);
        if (!registered) {
            handle = session.regions().registerBottomWithFixedEntry(layout.graph(available, rtl), adapter, entry);
            nativePanel = false;
        }
        if (handoff && !nativePanel) nativePanel = session.regions().setNativeInput(handle, true);
        if (registered && changed) session.regions().updateBottom(handle, layout.graph(available, rtl), entry);
        if (!handoff && nativePanel) {
            session.regions().setNativeInput(handle, false);
            nativePanel = false;
        }
        if (!registered || changed) session.regions().reconcile();
        updatePresentation();
    }

    private void updatePresentation() {
        presentation.context(handle != null && session.regions().ownsInput(handle), true, false);
    }
}
