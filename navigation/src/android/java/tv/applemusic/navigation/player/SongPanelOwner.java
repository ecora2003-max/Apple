package tv.applemusic.navigation.player;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.SeekBar;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.NavigationInputTarget;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.mode.NativeEditMode;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

import static tv.applemusic.navigation.player.PlayerPanelNavigation.Action;

/** The expanded native song pane, scoped to its actual PlayerSongViewFragment. */
public final class SongPanelOwner implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnGlobalFocusChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener {
    private static final int EXPANDED = 3;
    private static final String PARENT = "com.apple.android.music.player.fragment.PlayerMainFragment";
    private static final String CAST_CONTROL =
            "com.apple.android.music.player.mediarouter.cast.CustomMediaRouteButton";
    private static final String CONTAINER = "full-player-controls";
    private static final Map<Object, SongPanelOwner> FRAGMENTS = new IdentityHashMap<>();
    private static final Map<Object, SongPanelOwner> PLAYERS = new IdentityHashMap<>();
    private static final Map<Object, SongPanelOwner> RENDERERS = new IdentityHashMap<>();

    private final View root;
    private final Activity activity;
    private final Object player;
    private final Object controlsRenderer;
    private final Object sheet;
    private final Field sheetState;
    private final Runnable refreshNextFrame = this::refresh;
    private final EnumMap<Action, View> views = new EnumMap<>(Action.class);
    private final EnumMap<Action, NativeViewControl> controls = new EnumMap<>(Action.class);
    private final EnumMap<Action, Integer> focusability = new EnumMap<>(Action.class);
    private final NativeEditMode seekMode = new NativeEditMode();
    private PlayerSeekBinding seekBinding;
    private final Map<String, FocusPresentationGroup> presentation = new HashMap<>();

    private ViewTreeObserver observer;
    private BoundNavigationSession session;
    private RegisteredComponentAdapter adapter;
    private WindowRouteCoordinator.Handle handle;
    private EnumSet<Action> previous = EnumSet.noneOf(Action.class);
    private boolean hidden;
    private boolean expanded;
    private boolean previousRtl;
    private NavigationHistory.Frame paneRestore;

    private SongPanelOwner(View root, Activity activity, Object player, Object controlsRenderer,
            Object sheet, Field sheetState) {
        this.root = root;
        this.activity = activity;
        this.player = player;
        this.controlsRenderer = controlsRenderer;
        this.sheet = sheet;
        this.sheetState = sheetState;
        add(Action.VIDEO, 0x7f0a035e);       // enter_full_screen
        add(Action.TITLE, 0x7f0a0ad7);       // title
        add(Action.ARTIST, 0x7f0a0a6d);      // subtitle
        add(Action.REACTION, 0x7f0a0345);    // emoji_button
        add(Action.FAVORITE, 0x7f0a06fb);    // list_favorite_icon
        add(Action.MORE, 0x7f0a0700);        // list_left_icon
        add(Action.PROGRESS, 0x7f0a08fe);    // progress
        add(Action.PREVIOUS, 0x7f0a08ec);    // previous_rewind
        add(Action.PLAY_PAUSE, 0x7f0a08b6);  // play_pause
        add(Action.NEXT, 0x7f0a083e);        // next_fast_forward
        add(Action.LYRICS, 0x7f0a08c1);      // player_lyrics
        add(Action.OUTPUT, 0x7f0a076b);      // media_route_button
        add(Action.QUEUE, 0x7f0a08c3);       // player_queue
    }

    /** Called with the actual child root after its onViewCreated starts native binding. */
    public static void attach(Object fragment, View root) {
        Activity activity = activity(root.getContext());
        if (activity == null || (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_TYPE_MASK) != Configuration.UI_MODE_TYPE_TELEVISION) return;
        try {
            Method getParent = fragment.getClass().getMethod("getParentFragment");
            Object player = getParent.invoke(fragment);
            if (player == null || !PARENT.equals(player.getClass().getName())) return;
            Object sheet = player.getClass().getField("c").get(player);
            if (sheet == null) return;
            Field state = sheet.getClass().getField("n0");
            if (state.getType() != int.class) return;
            Object songBinding = fragment.getClass().getField("b0").get(fragment);
            if (songBinding == null) return;
            Object renderer = songBinding.getClass().getField("l0").get(songBinding);
            if (renderer == null) return;
            detach(fragment);
            SongPanelOwner owner = new SongPanelOwner(root, activity, player, renderer, sheet, state);
            owner.hidden = (boolean) fragment.getClass().getMethod("isHidden").invoke(fragment);
            View progress = owner.views.get(Action.PROGRESS);
            if (progress instanceof SeekBar) {
                owner.seekBinding = PlayerSeekBinding.create(fragment, renderer, (SeekBar) progress,
                        () -> owner.shown(progress) && (!owner.seekMode.isActive() || progress.isFocused()));
            }
            FRAGMENTS.put(fragment, owner);
            PLAYERS.put(player, owner);
            RENDERERS.put(renderer, owner);
            root.addOnAttachStateChangeListener(owner);
            if (root.isAttachedToWindow()) owner.onViewAttachedToWindow(root);
        } catch (ReflectiveOperationException ignored) {
            // Pin mismatch leaves the original expanded pane in native control.
        }
    }

    public static void detach(Object fragment) {
        SongPanelOwner owner = FRAGMENTS.remove(fragment);
        if (owner == null) return;
        PLAYERS.remove(owner.player, owner);
        RENDERERS.remove(owner.controlsRenderer, owner);
        owner.root.removeOnAttachStateChangeListener(owner);
        owner.onViewDetachedFromWindow(owner.root);
    }

    /** Actual fragment hide/show, including selection of Queue and Lyrics panes. */
    public static void hidden(Object fragment, boolean hidden) {
        SongPanelOwner owner = FRAGMENTS.get(fragment);
        if (owner == null) return;
        owner.hidden = hidden;
        if (hidden) {
            if (owner.handle != null) owner.paneRestore = owner.session.regions().capture();
            owner.removePanel();
        } else {
            owner.scheduleRefresh();
        }
    }

    /** Original sheet render callback. Reconcile once when the native state changes. */
    public static void sheetChanged(Object player) {
        SongPanelOwner owner = PLAYERS.get(player);
        if (owner == null || owner.expanded == owner.isExpanded()) return;
        owner.expanded = !owner.expanded;
        if (owner.expanded) {
            owner.scheduleRefresh();
        } else {
            owner.paneRestore = null;
            owner.removePanel();
        }
    }

    /** The original transport DataBinding has applied visibility, focus eligibility and range state. */
    public static void controlsRendered(Object binding) {
        SongPanelOwner owner = RENDERERS.get(binding);
        if (owner != null && owner.expanded && !owner.hidden) owner.scheduleRefresh();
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

    private void add(Action action, int id) {
        View view = root.findViewById(id);
        if (view != null) views.put(action, view);
    }

    private boolean isExpanded() {
        try {
            return sheetState.getInt(sheet) == EXPANDED;
        } catch (IllegalAccessException ignored) {
            return false;
        }
    }

    private boolean shown(View view) {
        return expanded && !hidden && view.isAttachedToWindow() && view.isShown()
                && view.getAlpha() > 0f && view.isEnabled();
    }

    private boolean canAct(Action action, View view) {
        if (!shown(view)) return false;
        if (action == Action.PROGRESS) return seekBinding != null && seekBinding.snapshot() != null;
        return view.isClickable() && (view.hasOnClickListeners()
                || action == Action.OUTPUT && view.getClass().getName().equals(CAST_CONTROL));
    }

    private boolean activate(Action action, View view) {
        if (!canAct(action, view)) return false;
        if (action != Action.PROGRESS) return view.performClick();
        return seekMode.begin(seekBinding, NativeEditMode.Rules.range(
                NativeEditMode.Axis.HORIZONTAL, 5, 200, 800, 3));
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (session != null || !activity.getWindow().getDecorView().isAttachedToWindow()) return;
        session = AndroidWindowNavigation.forActivity(activity).session();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        adapter.registerContainer(CONTAINER, new StationaryPlayerContainer());
        Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
        for (Action action : views.keySet()) {
            slots.put(action.key, new RegisteredComponentAdapter.Slot(CONTAINER, action.ordinal()));
        }
        adapter.setModel(slots);
        for (Map.Entry<Action, View> binding : views.entrySet()) {
            Action action = binding.getKey();
            View component = binding.getValue();
            FocusPresentationGroup group = presentation.computeIfAbsent(action.key.group,
                    ignored -> new FocusPresentationGroup());
            NativeViewControl control = new NativeViewControl(adapter, action.key, PlayerPanelNavigation.ROUTE,
                    PlayerPanelNavigation.SCOPE, component, () -> activate(action, component));
            FocusStyle.Role role = action == Action.PROGRESS ? FocusStyle.Role.RANGE
                    : action == Action.TITLE || action == Action.ARTIST ? FocusStyle.Role.LINK : FocusStyle.Role.ACTION;
            control.bindPresentation(group, role, null,
                    () -> new AndroidViewFocusBinding.Flags(component.isSelected(),
                            component.isActivated(), false, action == Action.PROGRESS && seekMode.isActive()),
                    new PlayerFocusBackground(component, role == FocusStyle.Role.ACTION));
            controls.put(action, control);
        }
        observer = root.getViewTreeObserver();
        observer.addOnGlobalFocusChangeListener(this);
        observer.addOnGlobalLayoutListener(this);
        observer.addOnWindowFocusChangeListener(this);
        expanded = isExpanded();
        scheduleRefresh();
    }

    @Override public void onViewDetachedFromWindow(View view) {
        root.removeCallbacks(refreshNextFrame);
        if (session == null) return;
        removePanel();
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalFocusChangeListener(this);
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnWindowFocusChangeListener(this);
        }
        observer = null;
        for (NativeViewControl control : controls.values()) control.close();
        controls.clear();
        presentation.clear();
        session = null;
    }

    @Override public void onGlobalLayout() { refresh(); }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        if (!hasFocus) seekMode.invalidate();
        refresh();
    }

    @Override public void onGlobalFocusChanged(View before, View after) {
        if (handle == null) return;
        if (before == views.get(Action.PROGRESS) && before != after) seekMode.invalidate();
        for (Action action : previous) {
            if (views.get(action) == after && after.isFocused()) {
                session.regions().focused(handle, action.key);
                break;
            }
        }
        updatePresentation();
    }

    private void scheduleRefresh() {
        root.removeCallbacks(refreshNextFrame);
        if (root.isAttachedToWindow()) root.postOnAnimation(refreshNextFrame);
    }

    private void refresh() {
        if (session == null || !expanded || hidden || !root.isShown()) return;
        boolean registering = handle == null || !session.regions().isRegistered(handle);
        if (registering && !session.regions().canRegisterPanel()) return;
        seekMode.modelChanged();
        if (seekBinding != null) seekBinding.refreshTint();
        EnumSet<Action> available = EnumSet.noneOf(Action.class);
        for (Map.Entry<Action, View> entry : views.entrySet()) {
            Action action = entry.getKey();
            View view = entry.getValue();
            if (canAct(action, view)) {
                available.add(action);
                if (!view.isFocusable()) {
                    focusability.putIfAbsent(action, view.getFocusable());
                    view.setFocusable(true);
                }
            } else if (focusability.containsKey(action)) {
                view.setFocusable(focusability.remove(action));
            }
        }

        NavigationGraph.Key entry = PlayerPanelNavigation.entry(available);
        if (entry == null) {
            removePanel();
            return;
        }
        boolean rtl = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        boolean changed = !available.equals(previous) || rtl != previousRtl;
        previous = available;
        previousRtl = rtl;
        if (registering) {
            handle = session.regions().registerPanel(PlayerPanelNavigation.graph(available, rtl), adapter, entry,
                    new PlayerEditInput(new NavigationInputTarget(session.focus(), null), seekMode));
            if (session.regions().requestEntry(handle, paneRestore)) paneRestore = null;
        } else if (changed) {
            session.regions().updatePanel(handle, PlayerPanelNavigation.graph(available, rtl), entry);
        }
        updatePresentation();
    }

    private void removePanel() {
        seekMode.invalidate();
        if (handle != null) session.regions().remove(handle);
        handle = null;
        previous.clear();
        for (Map.Entry<Action, Integer> entry : focusability.entrySet()) {
            views.get(entry.getKey()).setFocusable(entry.getValue());
        }
        focusability.clear();
        updatePresentation();
    }

    private void updatePresentation() {
        boolean active = handle != null && session.regions().ownsInput(handle);
        for (FocusPresentationGroup group : presentation.values()) group.context(active, true, false);
    }
}
