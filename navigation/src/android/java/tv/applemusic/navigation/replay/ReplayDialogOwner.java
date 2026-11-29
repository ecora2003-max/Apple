package tv.applemusic.navigation.replay;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;
import android.webkit.WebView;

import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.AndroidViewFocusTint;
import tv.applemusic.navigation.visual.FocusStyle;
import tv.applemusic.navigation.visual.NativeFocusBinding;

/** Owns the native close affordance at the boundary of the actual Replay web dialog. */
public final class ReplayDialogOwner implements View.OnAttachStateChangeListener, View.OnKeyListener,
        ViewTreeObserver.OnWindowFocusChangeListener, ViewTreeObserver.OnGlobalLayoutListener,
        AndroidViewFocusBinding.Model {
    private static final String TAG = "TvReplayDialog";
    private static final String FRAGMENT = "com.apple.android.music.replay.ReplayFragment";
    private static final String WEB_VIEW = "com.apple.android.music.replay.c";
    private static final int CLOSE_ID = 0x7f0a016a;
    private static final int WEB_CONTAINER_ID = 0x7f0a0943;
    private static final ColorStateList GRAY = ColorStateList.valueOf(0x90a7a7aa);

    private final Activity activity;
    private final Dialog dialog;
    private final View close;
    private final WebView web;
    private final AndroidWindowNavigation host;
    private final NavigationHistory.Frame origin;
    private final AndroidViewFocusBinding presentation;
    private final int originalFocusable;
    private final boolean originalHighlight;
    private NativeFocusBinding.Item item;
    private AndroidWindowNavigation.ModalToken token;
    private ViewTreeObserver observer;
    private int heldDirections;
    private boolean pendingWeb;
    private boolean entryPending = true;
    private boolean disposed;

    /** Exact views passed immediately after the original close listener is installed. */
    public static void attach(Object fragment, View close, WebView web) {
        if (Looper.myLooper() != Looper.getMainLooper() || fragment == null
                || !FRAGMENT.equals(fragment.getClass().getName()) || close == null || web == null
                || close.getId() != CLOSE_ID || !close.hasOnClickListeners() || close.getBackground() == null
                || !WEB_VIEW.equals(web.getClass().getName()) || !(web.getParent() instanceof View)) return;
        View container = (View) web.getParent();
        if (container.getId() != WEB_CONTAINER_ID || container.getParent() != close.getParent()) return;
        ReplayDialogOwner owner = null;
        try {
            Object parent = fragment.getClass().getMethod("getActivity").invoke(fragment);
            Object modal = fragment.getClass().getMethod("getDialog").invoke(fragment);
            if (!(parent instanceof Activity) || !(modal instanceof Dialog)) return;
            Activity activity = (Activity) parent;
            Dialog dialog = (Dialog) modal;
            if (!television(activity) || dialog.getWindow() == null
                    || !activity.getWindow().getDecorView().isAttachedToWindow()) return;
            owner = new ReplayDialogOwner(activity, dialog, close, web);
            owner.start();
        } catch (ReflectiveOperationException | RuntimeException error) {
            if (owner != null) owner.dispose();
            Log.w(TAG, "Original Replay dialog focus unavailable");
        }
    }

    private ReplayDialogOwner(Activity activity, Dialog dialog, View close, WebView web) {
        this.activity = activity;
        this.dialog = dialog;
        this.close = close;
        this.web = web;
        host = AndroidWindowNavigation.forActivity(activity);
        origin = host.session().regions().capture();
        originalFocusable = close.getFocusable();
        originalHighlight = close.getDefaultFocusHighlightEnabled();
        presentation = new AndroidViewFocusBinding(close, null, this, new AndroidViewFocusTint(close, GRAY));
    }

    private void start() {
        close.setFocusable(View.FOCUSABLE);
        close.setDefaultFocusHighlightEnabled(false);
        item = presentation.bind("replay-web", "modal", "native-actions", "close", FocusStyle.Role.ACTION);
        close.setOnKeyListener(this);
        close.addOnAttachStateChangeListener(this);
        if (close.isAttachedToWindow()) onViewAttachedToWindow(close);
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (disposed || observer != null) return;
        if (dialog.getWindow() == null || close.getRootView() != dialog.getWindow().getDecorView()
                || close.getRootView() == activity.getWindow().getDecorView()) {
            dispose();
            return;
        }
        token = origin == null ? host.pushModal() : host.pushModal(origin);
        observer = close.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        observer.addOnGlobalLayoutListener(this);
        refresh();
    }

    @Override public void onViewDetachedFromWindow(View view) { dispose(); }
    @Override public void onWindowFocusChanged(boolean focused) {
        if (!focused) clearDirections();
        refresh();
    }
    @Override public void onGlobalLayout() { refresh(); }

    private boolean active() {
        return !disposed && close.isAttachedToWindow() && close.hasWindowFocus() && close.isShown()
                && host.isTopModal(token) && television(activity);
    }

    private void refresh() {
        boolean active = active();
        if (active && entryPending && close.isLaidOut() && close.isEnabled() && !close.isInTouchMode()) {
            entryPending = false;
            if (observer != null && observer.isAlive()) observer.removeOnGlobalLayoutListener(this);
            close.requestFocus();
        }
        if (item != null) presentation.refresh(item, null, active, !close.isInTouchMode(), true);
    }

    /** Original OK/Back dispatch stays with Android. Only the verified local direction crosses into the web document. */
    @Override public boolean onKey(View view, int key, KeyEvent event) {
        if (!active() || !close.isFocused() || !isDirection(key)) return false;
        int bit = 1 << (key - KeyEvent.KEYCODE_DPAD_UP);
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getRepeatCount() == 0) heldDirections |= bit;
            return (heldDirections & bit) != 0;
        }
        if (event.getAction() != KeyEvent.ACTION_UP || (heldDirections & bit) == 0) return false;
        heldDirections &= ~bit;
        if (!event.isCanceled() && key == KeyEvent.KEYCODE_DPAD_DOWN) pendingWeb = true;
        if (heldDirections == 0 && pendingWeb) {
            pendingWeb = false;
            if (web.isAttachedToWindow() && web.isShown() && web.isEnabled()
                    && web.getRootView() == close.getRootView()) web.requestFocus();
        }
        return true;
    }

    private void clearDirections() {
        heldDirections = 0;
        pendingWeb = false;
    }

    private static boolean isDirection(int key) {
        return key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN
                || key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
    }

    @Override public AndroidViewFocusBinding.Flags read(NativeFocusBinding.Item ignored) {
        return new AndroidViewFocusBinding.Flags(close.isSelected(), false, false, false);
    }

    @Override public void onNativeFocusChanged(NativeFocusBinding.Item changed, boolean focused) {
        if (!focused) clearDirections();
        if (item == changed) presentation.refresh(changed, null, active(), !close.isInTouchMode(), true);
    }

    private void dispose() {
        if (disposed) return;
        disposed = true;
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnWindowFocusChangeListener(this);
        }
        close.removeOnAttachStateChangeListener(this);
        close.setOnKeyListener(null);
        if (item != null) presentation.unbind(item);
        close.setFocusable(originalFocusable);
        close.setDefaultFocusHighlightEnabled(originalHighlight);
        if (token != null) host.closeModal(token);
    }

    private static boolean television(Activity activity) {
        AccessibilityManager accessibility = activity.getSystemService(AccessibilityManager.class);
        return (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION
                && (accessibility == null || !accessibility.isTouchExplorationEnabled());
    }
}
