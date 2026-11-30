package tv.applemusic.navigation.player;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.accessibility.AccessibilityManager;

import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.host.AndroidWindowNavigation;

/** Retains the originating TV route across this native dialog's lifetime. The dialog owns every key. */
public final class LyricsShareDialogBoundary implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener, ViewTreeObserver.OnGlobalLayoutListener {
    private static final String FRAGMENT =
            "com.apple.android.music.common.actionsheet.lyrics.ShareLyricsActionSheetFragment";
    private static final String DIALOG = "com.apple.android.music.common.actionsheet.v";
    private static final String TAG = "TVLyricsShare";
    private final Activity activity;
    private final Dialog dialog;
    private final View root;
    private final View activityDecor;
    private final AndroidWindowNavigation host;
    private final LyricsShareWindowState state = new LyricsShareWindowState();
    private NavigationHistory.Frame origin;
    private AndroidWindowNavigation.ModalToken token;
    private ViewTreeObserver sheetObserver;
    private ViewTreeObserver activityObserver;

    private LyricsShareDialogBoundary(Activity activity, Dialog dialog, View root, AndroidWindowNavigation host,
            NavigationHistory.Frame origin) {
        this.activity = activity;
        this.dialog = dialog;
        this.root = root;
        this.host = host;
        this.origin = origin;
        activityDecor = activity.getWindow().getDecorView();
    }

    /** Original binding root, immediately before the fragment registers its own window-focus observer. */
    public static void attach(Object fragment, View root) {
        if (root == null || fragment == null || !FRAGMENT.equals(fragment.getClass().getName())) return;
        try {
            Activity activity = (Activity) fragment.getClass().getMethod("getActivity").invoke(fragment);
            Dialog dialog = (Dialog) fragment.getClass().getMethod("getDialog").invoke(fragment);
            if (activity == null || activity.isFinishing() || activity.isDestroyed()
                    || (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                    != Configuration.UI_MODE_TYPE_TELEVISION || dialog == null
                    || !DIALOG.equals(dialog.getClass().getName()) || dialog.getWindow() == null
                    || !activity.getWindow().getDecorView().isAttachedToWindow()
                    || !activity.getWindow().getDecorView().hasWindowFocus()) return;
            if (touchExploration(activity)) return;
            AndroidWindowNavigation host = AndroidWindowNavigation.forActivity(activity);
            NavigationHistory.Frame origin = LyricsShareWindowState.confirmedOrigin(null, host.session().regions().captureFocusedOrigin(),
                    host.session().focus().hasPendingFocus());
            if (origin == null) return;
            LyricsShareDialogBoundary boundary = new LyricsShareDialogBoundary(activity, dialog, root, host, origin);
            root.addOnAttachStateChangeListener(boundary);
            if (root.isAttachedToWindow()) boundary.onViewAttachedToWindow(root);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Could not observe the native Lyrics Share window", error);
        }
    }

    private static boolean touchExploration(Activity activity) {
        AccessibilityManager access = (AccessibilityManager) activity.getSystemService(Context.ACCESSIBILITY_SERVICE);
        return access != null && access.isTouchExplorationEnabled();
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (sheetObserver != null) return;
        Window window = dialog.getWindow();
        if (window == null || window.peekDecorView() != root.getRootView()
                || !activityDecor.isAttachedToWindow() || root.getRootView() == activityDecor) {
            onViewDetachedFromWindow(root);
            return;
        }
        sheetObserver = root.getViewTreeObserver();
        activityObserver = activityDecor.getViewTreeObserver();
        sheetObserver.addOnGlobalLayoutListener(this);
        sheetObserver.addOnWindowFocusChangeListener(this);
        activityObserver.addOnWindowFocusChangeListener(this);
        refresh();
    }

    @Override public void onWindowFocusChanged(boolean focused) { refresh(); }
    @Override public void onGlobalLayout() { refresh(); }

    private void refresh() {
        if (sheetObserver == null) return;
        Window window = dialog.getWindow();
        View decor = window == null ? null : window.peekDecorView();
        if (activity.isDestroyed() || activity.isFinishing() || !activityDecor.isAttachedToWindow()
                || !root.isAttachedToWindow() || decor == null || root.getRootView() != decor) {
            onViewDetachedFromWindow(root);
            return;
        }
        boolean showing = dialog.isShowing() && decor.isShown() && decor.getWindowVisibility() == View.VISIBLE;
        switch (state.observe(showing, decor.hasWindowFocus(), activityDecor.hasWindowFocus())) {
            case OPEN:
                try {
                    Object activation = state.activation();
                    NavigationHistory.Frame live = LyricsShareWindowState.confirmedOrigin(origin,
                            host.session().regions().captureFocusedOrigin(), host.session().focus().hasPendingFocus());
                    if (state.activation() != activation) return;
                    if (live == null || touchExploration(activity)) {
                        onViewDetachedFromWindow(root);
                        return;
                    }
                    origin = null;
                    AndroidWindowNavigation.ModalToken opened = host.pushModal(live);
                    // The callback may have retired this root while the activity session suspended.
                    if (state.activation() == activation) token = opened;
                    else host.closeModal(opened);
                } catch (IllegalStateException staleHost) {
                    onViewDetachedFromWindow(root);
                }
                break;
            case RELEASE:
                release();
                break;
            default:
                break;
        }
    }

    private void release() {
        AndroidWindowNavigation.ModalToken old = token;
        token = null;
        host.closeModal(old);
    }

    @Override public void onViewDetachedFromWindow(View view) {
        state.detach();
        root.removeOnAttachStateChangeListener(this);
        if (sheetObserver != null && sheetObserver.isAlive()) {
            sheetObserver.removeOnGlobalLayoutListener(this);
            sheetObserver.removeOnWindowFocusChangeListener(this);
        }
        if (activityObserver != null && activityObserver.isAlive())
            activityObserver.removeOnWindowFocusChangeListener(this);
        sheetObserver = null;
        activityObserver = null;
        origin = null;
        release();
    }
}
