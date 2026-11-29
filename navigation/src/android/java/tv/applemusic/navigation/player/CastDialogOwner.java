package tv.applemusic.navigation.player;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;
import android.widget.SeekBar;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationInputTarget;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.input.AndroidInputDispatcher;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.mode.NativeEditMode;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

import static tv.applemusic.navigation.player.CastDialogNavigation.Action;

/** TV input for the native connected Cast bottom-sheet dialog. */
public final class CastDialogOwner implements DialogInterface.OnKeyListener,
        View.OnAttachStateChangeListener, ViewTreeObserver.OnWindowFocusChangeListener,
        ViewTreeObserver.OnGlobalLayoutListener {
    private static final String FRAGMENT = "com.apple.android.music.player.mediarouter.cast.CastControllerDialogFragment";
    private static final String SEEK_LISTENER = FRAGMENT + "$onViewCreated$6";
    private static final String NATIVE_DIALOG = "com.google.android.material.bottomsheet.b";
    private static final String CONTAINER = "cast-controls";
    private static final int VOLUME = 0x7f0a01df;
    private static final Map<Object, CastDialogOwner> OWNERS = new IdentityHashMap<>();

    private final Object fragment;
    private final Activity activity;
    private final Dialog dialog;
    private final View root;
    private final View decor;
    private final AndroidWindowNavigation activityHost;
    private final AndroidInputDispatcher dispatcher;
    private final BoundNavigationSession session;
    private final RegisteredComponentAdapter adapter;
    private final NativeEditMode volumeMode = new NativeEditMode();
    private final CastVolumeBinding volume;
    private final Map<Action, View> views = new EnumMap<>(Action.class);
    private final Map<Action, NativeViewControl> controls = new EnumMap<>(Action.class);
    private final Map<Action, Integer> focusability = new EnumMap<>(Action.class);
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();

    private BoundNavigationSession.Scope scope;
    private AndroidWindowNavigation.ModalToken token;
    private ViewTreeObserver observer;
    private EnumSet<Action> previous = EnumSet.noneOf(Action.class);
    private boolean rtl;
    private boolean closed;
    private boolean nativeKeyListenerInstalled;

    private CastDialogOwner(Object fragment, Activity activity, Dialog dialog, View root, SeekBar slider,
            SeekBar.OnSeekBarChangeListener listener) throws ReflectiveOperationException {
        this.fragment = fragment;
        this.activity = activity;
        this.dialog = dialog;
        this.root = root;
        decor = dialog.getWindow().getDecorView();
        volume = new CastVolumeBinding(fragment, slider, listener, () -> visible(slider)
                && (!volumeMode.isActive() || slider.isFocused()));
        activityHost = AndroidWindowNavigation.forActivity(activity);
        InputRouter router = new InputRouter();
        dispatcher = new AndroidInputDispatcher(router);
        session = new BoundNavigationSession(router, dispatcher::setContext);
        session.suspend();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        adapter.registerContainer(CONTAINER, new StationaryPlayerContainer());

        add(Action.PREVIOUS, 0x7f0a01dc);
        add(Action.PLAY, 0x7f0a01da);
        add(Action.NEXT, 0x7f0a01dd);
        add(Action.DISCONNECT, 0x7f0a01d5);
        views.put(Action.RANGE, slider);
    }

    /** The bridge receives the exact SeekBar and listener just installed by the original fragment. */
    public static void attach(Object fragment, SeekBar slider, SeekBar.OnSeekBarChangeListener listener) {
        if (fragment == null || !FRAGMENT.equals(fragment.getClass().getName()) || slider == null
                || listener == null || !SEEK_LISTENER.equals(listener.getClass().getName())) return;
        CastDialogOwner owner = null;
        try {
            Activity activity = (Activity) fragment.getClass().getMethod("getActivity").invoke(fragment);
            Dialog dialog = (Dialog) fragment.getClass().getMethod("getDialog").invoke(fragment);
            View root = (View) fragment.getClass().getMethod("getView").invoke(fragment);
            if (!tv(activity) || dialog == null || dialog.getWindow() == null
                    || !NATIVE_DIALOG.equals(dialog.getClass().getName())
                    || root == null || root.findViewById(VOLUME) != slider) return;
            detach(fragment);
            owner = new CastDialogOwner(fragment, activity, dialog, root, slider, listener);
            owner.start();
        } catch (ReflectiveOperationException | IllegalStateException ignored) {
            if (owner != null) owner.close();
        }
    }

    public static void detach(Object fragment) {
        CastDialogOwner owner = OWNERS.get(fragment);
        if (owner != null) owner.close();
    }

    private static boolean tv(Activity activity) {
        return activity != null && (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    private void add(Action action, int id) {
        View view = root.findViewById(id);
        if (view != null) views.put(action, view);
    }

    private void start() {
        OWNERS.put(fragment, this);
        token = activityHost.pushModal();
        Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new HashMap<>();
        views.keySet().forEach(action -> slots.put(action.key, new RegisteredComponentAdapter.Slot(CONTAINER, action.ordinal())));
        adapter.setModel(slots);
        views.forEach((action, view) -> {
            NativeViewControl control = new NativeViewControl(adapter, action.key, CastDialogNavigation.ROUTE,
                    CastDialogNavigation.SCOPE, view, () -> activate(action, view));
            FocusStyle.Role role = action == Action.RANGE ? FocusStyle.Role.RANGE
                    : action == Action.DISCONNECT ? FocusStyle.Role.DESTRUCTIVE : FocusStyle.Role.ACTION;
            control.bindPresentation(presentation, role, null,
                    () -> new AndroidViewFocusBinding.Flags(view.isSelected(), view.isActivated(), false,
                            action == Action.RANGE && volumeMode.isActive()),
                    new PlayerFocusBackground(view, role == FocusStyle.Role.ACTION));
            controls.put(action, control);
        });
        dialog.setOnKeyListener(this);
        nativeKeyListenerInstalled = true;
        decor.addOnAttachStateChangeListener(this);
        if (decor.isAttachedToWindow()) onViewAttachedToWindow(decor);
    }

    @Override public boolean onKey(DialogInterface source, int keyCode, KeyEvent event) {
        if (closed || source != dialog || !AndroidInputDispatcher.isNavigationEvent(event)) return false;
        refresh();
        return dispatcher.dispatch(event);
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        observer = decor.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        observer.addOnGlobalLayoutListener(this);
        refresh();
    }

    @Override public void onViewDetachedFromWindow(View view) { close(); }

    @Override public void onWindowFocusChanged(boolean hasFocus) { refresh(); }

    @Override public void onGlobalLayout() { refresh(); }

    private static boolean visible(View view) {
        return view.isAttachedToWindow() && view.isShown() && view.isEnabled() && view.getAlpha() > 0;
    }

    private boolean canAct(Action action, View view) {
        return visible(view) && (action == Action.RANGE ? volume.snapshot() != null
                : view.isClickable() && view.hasOnClickListeners());
    }

    private boolean activate(Action action, View view) {
        if (!canAct(action, view)) return false;
        if (action != Action.RANGE) return view.performClick();
        return volumeMode.begin(volume, NativeEditMode.Rules.range(NativeEditMode.Axis.HORIZONTAL, 1, 180, 750, 2));
    }

    private void refresh() {
        if (closed) return;
        AccessibilityManager accessibility = (AccessibilityManager) activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        boolean focused = decor.isAttachedToWindow() && decor.hasWindowFocus() && root.isShown()
                && activityHost.isTopModal(token) && (accessibility == null || !accessibility.isTouchExplorationEnabled());
        if (!focused) {
            volumeMode.invalidate();
            session.suspend();
            presentation.context(false, true, false);
            return;
        }
        volumeMode.modelChanged();
        EnumSet<Action> available = EnumSet.noneOf(Action.class);
        views.forEach((action, view) -> {
            if (canAct(action, view)) {
                available.add(action);
                if (!view.isFocusable()) {
                    focusability.putIfAbsent(action, view.getFocusable());
                    view.setFocusable(true);
                }
            } else if (focusability.containsKey(action)) {
                view.setFocusable(focusability.remove(action));
            }
        });
        if (available.isEmpty()) {
            if (scope != null) session.leave(scope);
            scope = null;
            session.suspend();
            presentation.context(false, true, false);
            return;
        }
        boolean rightToLeft = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        if (scope == null) {
            scope = session.enter(CastDialogNavigation.graph(available, rightToLeft), adapter, null,
                    new CastInput(), null);
        } else if (!available.equals(previous) || rtl != rightToLeft) {
            session.update(scope, CastDialogNavigation.graph(available, rightToLeft));
        }
        previous = available;
        rtl = rightToLeft;
        session.resume();
        presentation.context(true, true, false);
    }

    private void close() {
        if (closed) return;
        closed = true;
        OWNERS.remove(fragment, this);
        volumeMode.invalidate();
        session.close();
        dispatcher.detach();
        if (nativeKeyListenerInstalled) dialog.setOnKeyListener(null);
        decor.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) {
            observer.removeOnWindowFocusChangeListener(this);
            observer.removeOnGlobalLayoutListener(this);
        }
        presentation.context(false, true, false);
        controls.values().forEach(NativeViewControl::close);
        focusability.forEach((action, old) -> views.get(action).setFocusable(old));
        activityHost.closeModal(token);
    }

    /** The edit mode owns input only while it is explicitly active. */
    private final class CastInput implements InputRouter.Target {
        private final NavigationInputTarget navigation = new NavigationInputTarget(session.focus(), null);

        @Override public InputRouter.Policy policy(InputRouter.Key key) {
            return volumeMode.isActive() ? volumeMode.policy(key) : navigation.policy(key);
        }

        @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeats, long heldMillis) {
            if (volumeMode.isActive()) volumeMode.onInput(key, gesture, repeats, heldMillis);
            else navigation.onInput(key, gesture, repeats, heldMillis);
        }

        @Override public long repeatIntervalMillis(InputRouter.Key key, int repeats, long heldMillis) {
            return volumeMode.repeatIntervalMillis(key, repeats, heldMillis);
        }
    }
}
