package tv.applemusic.navigation.settings;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.os.Build;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationInputTarget;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeViewControl;
import tv.applemusic.navigation.input.AndroidInputDispatcher;
import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.search.NativeImeRequest;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.AndroidViewFocusTint;
import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;

import static tv.applemusic.navigation.settings.GiftCardFocusLayout.CLOSE;
import static tv.applemusic.navigation.settings.GiftCardFocusLayout.EDITOR;
import static tv.applemusic.navigation.settings.GiftCardFocusLayout.GROUP;
import static tv.applemusic.navigation.settings.GiftCardFocusLayout.REDEEM;

/** Focus and IME ownership for the real gift card dialog. Native buttons receive their own input. */
public final class GiftCardDialogOwner implements DialogInterface.OnKeyListener, View.OnAttachStateChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener, ViewTreeObserver.OnGlobalLayoutListener,
        ViewTreeObserver.OnPreDrawListener {
    private static final String TAG = "TvGiftCardDialog";
    private static final String FRAGMENT = "com.apple.android.music.settings.fragment.GiftCardRedeemDialog";
    private static final ColorStateList GRAY = ColorStateList.valueOf(0x90a7a7aa);
    private static final Map<Object, GiftCardDialogOwner> OWNERS = new WeakHashMap<>();

    private final Object fragment;
    private final Activity activity;
    private final Dialog dialog;
    private final Window window;
    private final View root, decor, close, redeem, busyIndicator;
    private final EditText editor;
    private final AndroidWindowNavigation host;
    private final AndroidInputDispatcher dispatcher;
    private final BoundNavigationSession session;
    private final RegisteredComponentAdapter adapter;
    private final FocusPresentationGroup presentation = new FocusPresentationGroup();
    private final NativeImeRequest ime = new NativeImeRequest();
    private final Map<NavigationGraph.Key, Control> controls = new LinkedHashMap<>();
    private final Runnable imeTimeout = this::expireIme;
    private final int originalSoftMode, navigationSoftMode;
    private final boolean originalShowOnFocus;
    private AndroidWindowNavigation.ModalToken token;
    private BoundNavigationSession.Scope scope;
    private ViewTreeObserver observer;
    private boolean redeemAvailable, editing, imeSeen, consumeBackRelease, closed, keyListener;

    /**
     * The native unfilled branch retains requestFocus. Only a successfully
     * installed TV owner replaces its automatic keyboard toggle.
     */
    public static boolean attach(Object fragment, View root) {
        if (fragment == null || root == null || !FRAGMENT.equals(fragment.getClass().getName())) return false;
        GiftCardDialogOwner existing = OWNERS.get(fragment);
        if (existing != null && existing.root == root) return !existing.closed;
        if (existing != null) existing.dispose();
        GiftCardDialogOwner owner = null;
        try {
            Object host = fragment.getClass().getMethod("getActivity").invoke(fragment);
            if (!(host instanceof Activity) || !television((Activity) host)) return false;
            Dialog dialog = (Dialog) fragment.getClass().getMethod("getDialog").invoke(fragment);
            if (dialog == null || dialog.getWindow() == null) return false;
            owner = new GiftCardDialogOwner(fragment, (Activity) host, dialog, root);
            owner.start();
            return true;
        } catch (ReflectiveOperationException | RuntimeException error) {
            if (owner != null) owner.dispose();
            Log.w(TAG, "Original dialog focus unavailable");
            return false;
        }
    }

    public static void detach(Object fragment) {
        GiftCardDialogOwner owner = OWNERS.get(fragment);
        if (owner != null) owner.dispose();
    }

    private GiftCardDialogOwner(Object fragment, Activity activity, Dialog dialog, View root)
            throws ReflectiveOperationException {
        this.fragment = fragment;
        this.activity = activity;
        this.dialog = dialog;
        this.root = root;
        window = dialog.getWindow();
        decor = window.getDecorView();
        close = control(fragment, root, "a", 0x7f0a01bb);
        redeem = control(fragment, root, "b", 0x7f0a02b6);
        busyIndicator = control(fragment, root, "c", 0x7f0a0724);
        editor = (EditText) control(fragment, root, "d", 0x7f0a0332);
        if (!close.hasOnClickListeners() || !redeem.hasOnClickListeners())
            throw new IllegalArgumentException("Original dialog actions unavailable");

        originalShowOnFocus = editor.getShowSoftInputOnFocus();
        originalSoftMode = window.getAttributes().softInputMode;
        navigationSoftMode = (originalSoftMode & ~WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE)
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN;
        host = AndroidWindowNavigation.forActivity(activity);
        InputRouter router = new InputRouter();
        dispatcher = new AndroidInputDispatcher(router);
        session = new BoundNavigationSession(router, dispatcher::setContext);
        session.suspend();
        adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
        adapter.registerContainer(GROUP, new RegisteredComponentAdapter.Container() {
            @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                ready.accept(false); // The three real views are inflated together.
            }
            @Override public void cancel(FocusController.Request request) {}
            @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                    Consumer<RegisteredComponentAdapter.Plan> ready) {
                ready.accept(new RegisteredComponentAdapter.Plan(null, null, !ValueAnimator.areAnimatorsEnabled()));
            }
            @Override public int offset() { return 0; }
        });
        Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
        slots.put(CLOSE, new RegisteredComponentAdapter.Slot(GROUP, 0));
        slots.put(EDITOR, new RegisteredComponentAdapter.Slot(GROUP, 1));
        slots.put(REDEEM, new RegisteredComponentAdapter.Slot(GROUP, 2));
        adapter.setModel(slots);
    }

    private static View control(Object fragment, View root, String field, int id) throws ReflectiveOperationException {
        Object bound = fragment.getClass().getField(field).get(fragment);
        if (!(bound instanceof View) || ((View) bound).getId() != id || root.findViewById(id) != bound) {
            throw new IllegalArgumentException("Original dialog view contract changed");
        }
        return (View) bound;
    }

    private void start() {
        OWNERS.put(fragment, this);
        editor.setShowSoftInputOnFocus(false);
        window.setSoftInputMode(navigationSoftMode);
        token = host.pushModal();
        controls.put(CLOSE, new Control(CLOSE, close, FocusStyle.Role.ACTION));
        controls.put(EDITOR, new Control(EDITOR, editor, FocusStyle.Role.TEXT_FIELD));
        controls.put(REDEEM, new Control(REDEEM, redeem, FocusStyle.Role.PRIMARY_FILLED));
        dialog.setOnKeyListener(this);
        keyListener = true;
        root.addOnAttachStateChangeListener(this);
        if (root.isAttachedToWindow()) onViewAttachedToWindow(root);
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        observer = root.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        observer.addOnGlobalLayoutListener(this);
        observer.addOnPreDrawListener(this);
        refresh();
    }

    @Override public void onViewDetachedFromWindow(View view) { dispose(); }
    @Override public void onWindowFocusChanged(boolean hasFocus) { refresh(); }
    @Override public void onGlobalLayout() { refresh(); }
    @Override public boolean onPreDraw() {
        observeIme();
        return true;
    }

    private boolean top() {
        return !closed && root.isAttachedToWindow() && root.isShown() && host.isTopModal(token)
                && television(activity);
    }

    private boolean busy() { return busyIndicator.getVisibility() == View.VISIBLE && busyIndicator.isShown(); }

    private void refresh() {
        if (closed) return;
        if (!top() || !decor.hasWindowFocus()) {
            session.suspend();
            presentation.context(false, true, true);
            return;
        }
        observeIme();
        if (busy() && scope == null) return;
        boolean canRedeem = redeem.isShown() && redeem.isEnabled() && redeem.isClickable()
                && redeem.hasOnClickListeners();
        if (scope == null) {
            scope = session.enter(GiftCardFocusLayout.graph(canRedeem), adapter, null, new Input(), null);
        } else if (canRedeem != redeemAvailable) {
            session.update(scope, GiftCardFocusLayout.graph(canRedeem));
        }
        redeemAvailable = canRedeem;
        session.resume();
        presentation.context(!editing && !busy(), !root.isInTouchMode(), !ValueAnimator.areAnimatorsEnabled());
    }

    private void observeIme() {
        if (!editing || !top() || !decor.hasWindowFocus()) return;
        if (imeVisible()) {
            imeSeen = true;
            root.removeCallbacks(imeTimeout);
        } else if (imeSeen || !editor.isFocused() || busy()) {
            finishIme();
        }
    }

    private void beginIme() {
        if (editing || busy() || !top() || !decor.hasWindowFocus() || !editor.isFocused()
                || !EDITOR.equals(session.focus().confirmedFocus())) return;
        if (!session.setNativeInput(scope, true)) return;
        editing = true;
        imeSeen = false;
        editor.setShowSoftInputOnFocus(true);
        ime.openWhenReady(editor, () -> editing && top() && !busy() && editor.isFocused());
        root.postDelayed(imeTimeout, 1500L);
    }

    private boolean imeVisible() {
        WindowInsets insets = editor.getRootWindowInsets();
        return insets != null && insets.isVisible(WindowInsets.Type.ime());
    }

    private void expireIme() {
        if (editing && !imeSeen && !imeVisible()) cancelPendingIme();
    }

    private void cancelPendingIme() {
        finishIme();
        if (!top() || !decor.hasWindowFocus() || editor.getWindowToken() == null) return;
        InputMethodManager input = activity.getSystemService(InputMethodManager.class);
        if (input != null) input.hideSoftInputFromWindow(editor.getWindowToken(), 0);
    }

    private void finishIme() {
        if (!editing) return;
        editing = false;
        imeSeen = false;
        root.removeCallbacks(imeTimeout);
        ime.cancel();
        editor.setShowSoftInputOnFocus(false);
        session.setNativeInput(scope, false);
    }

    @Override public boolean onKey(DialogInterface source, int key, KeyEvent event) {
        if (source != dialog || closed || !AndroidInputDispatcher.isNavigationEvent(event)) return false;
        if (key == KeyEvent.KEYCODE_BACK) {
            if (consumeBackRelease) {
                if (event.getAction() == KeyEvent.ACTION_UP) consumeBackRelease = false;
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN && editing && !imeVisible() && top()) {
                cancelPendingIme();
                consumeBackRelease = true;
                return true;
            }
        }
        refresh();
        boolean consumed = dispatcher.dispatch(event);
        if (consumed || !top() || !decor.hasWindowFocus()) return consumed;
        if (busy() && key != KeyEvent.KEYCODE_BACK) return true;
        return editing && !imeSeen && !imeVisible();
    }

    private void dispose() {
        if (closed) return;
        closed = true;
        OWNERS.remove(fragment, this);
        root.removeOnAttachStateChangeListener(this);
        root.removeCallbacks(imeTimeout);
        ime.cancel();
        if (observer != null && observer.isAlive()) {
            observer.removeOnWindowFocusChangeListener(this);
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnPreDrawListener(this);
        }
        if (keyListener) dialog.setOnKeyListener(null);
        editor.setShowSoftInputOnFocus(originalShowOnFocus);
        if (window.getAttributes().softInputMode == navigationSoftMode) window.setSoftInputMode(originalSoftMode);
        session.close();
        dispatcher.detach();
        for (Control control : controls.values()) control.close();
        if (token != null) host.closeModal(token);
    }

    private static boolean television(Activity activity) {
        AccessibilityManager accessibility = activity.getSystemService(AccessibilityManager.class);
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                && !activity.isDestroyed() && !activity.isFinishing()
                && (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                   == Configuration.UI_MODE_TYPE_TELEVISION
                && (accessibility == null || !accessibility.isTouchExplorationEnabled());
    }

    private final class Input implements InputRouter.Target {
        private final NavigationInputTarget nativeNavigation = new NavigationInputTarget(session.focus(), null);

        @Override public InputRouter.Policy policy(InputRouter.Key key) {
            if (key == InputRouter.Key.BACK || key == InputRouter.Key.OTHER) return InputRouter.Policy.DELEGATE;
            if (busy()) return InputRouter.Policy.CONSUME;
            if (key != InputRouter.Key.OK) return nativeNavigation.policy(key);
            NavigationGraph.Key actual = session.focus().confirmedFocus();
            if (session.focus().hasPendingFocus() || actual == null || !actual.equals(adapter.nativeFocusedKey())) {
                return InputRouter.Policy.CONSUME;
            }
            if (EDITOR.equals(actual)) return InputRouter.Policy.PRESS;
            if (CLOSE.equals(actual) || REDEEM.equals(actual) && redeemAvailable) return InputRouter.Policy.DELEGATE;
            return InputRouter.Policy.CONSUME;
        }

        @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeat, long held) {
            if (key == InputRouter.Key.OK) beginIme();
            else nativeNavigation.onInput(key, gesture, repeat, held);
        }
    }

    private final class Control {
        final View view;
        final int originalFocusable;
        final NativeViewControl binding;

        Control(NavigationGraph.Key key, View target, FocusStyle.Role role) {
            view = target;
            originalFocusable = view.getFocusable();
            view.setFocusable(View.FOCUSABLE);
            binding = new NativeViewControl(adapter, key, GROUP, GROUP, view, () -> false);
            binding.bindPresentation(presentation, role, role == FocusStyle.Role.PRIMARY_FILLED ? view : null,
                    () -> new AndroidViewFocusBinding.Flags(false, false, busy(), editing && editor == view),
                    new AndroidViewFocusTint(view, GRAY));
        }

        void close() {
            binding.close();
            if (view.getFocusable() == View.FOCUSABLE) view.setFocusable(originalFocusable);
        }
    }
}
