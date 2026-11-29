package tv.applemusic.navigation.settings;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.IdentityHashMap;
import java.util.Map;

import tv.applemusic.navigation.host.AndroidWindowNavigation;

/** Owns the safe focus entry and host boundary of the original audio-quality warning. */
public final class AudioQualityConfirmationOwner implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnWindowFocusChangeListener {
    private static final String TAG = "TvAudioQualityWarning";
    private static final String SETTINGS = "com.apple.android.music.settings2.fragment.";
    private static final String DISMISS = SETTINGS + "AudioQualityOptionsSettingsFragment$e";
    private static final String ACCEPT_BUTTON = SETTINGS + "m";
    private static final String CANCEL_BUTTON = SETTINGS + "n";
    private static final Map<View, AudioQualityConfirmationOwner> WINDOWS = new IdentityHashMap<>();

    private final Dialog dialog;
    private final View decor;
    private final AndroidWindowNavigation host;
    private final AndroidWindowNavigation.ModalToken token;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable requestEntry = this::focusCancel;
    private ViewTreeObserver observer;
    private Button cancel;
    private boolean requested, closed;

    /** Called before the original Compose dialog creates its content or takes window focus. */
    public static void opening(Dialog dialog) {
        if (Looper.myLooper() != Looper.getMainLooper() || dialog == null
                || !"S1.I".equals(dialog.getClass().getName())) return;
        AudioQualityConfirmationOwner installed = null;
        try {
            Object dismiss = dialog.getClass().getField("d").get(dialog);
            if (dismiss == null || !DISMISS.equals(dismiss.getClass().getName())) return;
            View source = (View) dialog.getClass().getField("f").get(dialog);
            Activity activity = source == null ? null : activity(source.getContext());
            if (activity == null || activity.isFinishing() || activity.isDestroyed() || !television(activity)) return;
            Window window = dialog.getWindow();
            if (window == null || source.getRootView() != activity.getWindow().getDecorView().getRootView()) return;
            View decor = window.getDecorView();
            if (WINDOWS.containsKey(decor)) return;
            AudioQualityConfirmationOwner owner = new AudioQualityConfirmationOwner(dialog, decor, activity);
            installed = owner;
            WINDOWS.put(decor, owner);
            decor.addOnAttachStateChangeListener(owner);
            if (decor.isAttachedToWindow()) owner.onViewAttachedToWindow(decor);
            owner.main.post(() -> {
                if (!dialog.isShowing()) owner.close();
            });
        } catch (ReflectiveOperationException | RuntimeException error) {
            if (installed != null) installed.close();
            Log.w(TAG, "Native audio quality warning unavailable", error);
        }
    }

    private AudioQualityConfirmationOwner(Dialog dialog, View decor, Activity activity) {
        this.dialog = dialog;
        this.decor = decor;
        host = AndroidWindowNavigation.forActivity(activity);
        token = host.pushModal();
    }

    /** Called on the real text-button Modifier after original default parameters are resolved. */
    public static Object decorate(Object modifier, Object callback, Object composer) {
        if (WINDOWS.isEmpty() || callback == null || Looper.myLooper() != Looper.getMainLooper()) return modifier;
        String type = callback.getClass().getName();
        boolean cancelButton = CANCEL_BUTTON.equals(type);
        if (!cancelButton && !ACCEPT_BUTTON.equals(type)) return modifier;
        try {
            Api api = Api.forComposer(composer);
            Object local = api.consume.invoke(composer, api.localView);
            if (!(local instanceof View)) return modifier;
            View view = (View) local;
            AudioQualityConfirmationOwner owner = WINDOWS.get(view.getRootView());
            if (owner == null || owner.closed) return modifier;
            api.start.invoke(composer, 0x5092a6bc);
            try {
                Object remembered = api.read.invoke(composer);
                Button button = null;
                if (remembered != null && api.lifecycle.isInstance(remembered)
                        && Proxy.isProxyClass(remembered.getClass())) {
                    InvocationHandler handler = Proxy.getInvocationHandler(remembered);
                    if (handler instanceof Button) button = (Button) handler;
                }
                if (button == null || button.owner != owner || button.cancel != cancelButton) {
                    button = new Button(owner, cancelButton, api);
                    api.remember.invoke(composer, button.observer);
                }
                Object target = api.requesterModifier.invoke(null, modifier, button.requester);
                Object observed = api.focusModifier.invoke(null, target, button.focus);
                if (Boolean.TRUE.equals(api.getState.invoke(button.tint)) && !view.isInTouchMode()) {
                    return api.background.invoke(null, observed, 0x90a7a7aa00000000L, api.shape);
                }
                return observed;
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Native audio quality warning action unavailable", error);
            return modifier;
        }
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        observer = decor.getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(this);
        scheduleEntry();
    }

    @Override public void onViewDetachedFromWindow(View view) { close(); }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        if (hasFocus) scheduleEntry();
    }

    private void scheduleEntry() {
        if (closed || requested) return;
        main.removeCallbacks(requestEntry);
        main.post(requestEntry);
    }

    private void focusCancel() {
        if (closed || requested || cancel == null || !dialog.isShowing() || !decor.hasWindowFocus()
                || decor.isInTouchMode() || !host.isTopModal(token)) return;
        AccessibilityManager accessibility = decor.getContext().getSystemService(AccessibilityManager.class);
        if (accessibility != null && accessibility.isTouchExplorationEnabled()) return;
        requested = true;
        try {
            if (!cancel.focused) cancel.api.request.invoke(null, cancel.requester);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(TAG, "Native audio quality cancel focus unavailable", error);
        }
    }

    private void close() {
        if (closed) return;
        closed = true;
        WINDOWS.remove(decor, this);
        main.removeCallbacks(requestEntry);
        decor.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) observer.removeOnWindowFocusChangeListener(this);
        observer = null;
        cancel = null;
        host.closeModal(token);
    }

    private static Activity activity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            Context base = ((ContextWrapper) context).getBaseContext();
            if (base == context) return null;
            context = base;
        }
        return null;
    }

    private static boolean television(Activity activity) {
        return (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    private static final class Button implements InvocationHandler {
        final AudioQualityConfirmationOwner owner;
        final boolean cancel;
        final Api api;
        final Object requester, tint, observer, focus;
        boolean focused;

        Button(AudioQualityConfirmationOwner owner, boolean cancel, Api api) throws ReflectiveOperationException {
            this.owner = owner;
            this.cancel = cancel;
            this.api = api;
            requester = api.requester.getConstructor().newInstance();
            tint = api.state.invoke(null, false);
            observer = Proxy.newProxyInstance(api.lifecycle.getClassLoader(), new Class<?>[]{api.lifecycle}, this);
            focus = Proxy.newProxyInstance(api.callback.getClassLoader(), new Class<?>[]{api.callback}, this);
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) throws ReflectiveOperationException {
            switch (method.getName()) {
                case "d":
                    if (cancel) {
                        owner.cancel = this;
                        owner.scheduleEntry();
                    }
                    return null;
                case "e":
                case "f":
                    if (owner.cancel == this) owner.cancel = null;
                    return null;
                case "invoke":
                    focused = args[0] == api.active || args[0] == api.captured;
                    api.setState.invoke(tint, focused);
                    return api.unit;
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return TAG;
                default: throw new IllegalStateException("Unexpected warning action lifecycle");
            }
        }
    }

    private static final class Api {
        private static Api instance;
        final Class<?> lifecycle, requester, callback;
        final Method start, end, read, remember, consume, request, requesterModifier, focusModifier;
        final Method state, getState, setState, background;
        final Object localView, shape, active, captured, unit;

        static Api forComposer(Object composer) throws ReflectiveOperationException {
            if (instance == null) instance = new Api(composer.getClass().getClassLoader());
            return instance;
        }

        Api(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> composer = Class.forName("z0.m", false, loader);
            lifecycle = Class.forName("z0.Z0", false, loader);
            requester = Class.forName("T0.A", false, loader);
            callback = Class.forName("pi.l", false, loader);
            start = composer.getMethod("P", int.class);
            end = composer.getMethod("J");
            read = composer.getMethod("C");
            remember = composer.getMethod("v", Object.class);
            consume = composer.getMethod("A", Class.forName("z0.z", false, loader));
            localView = Class.forName("androidx.compose.ui.platform.AndroidCompositionLocals_androidKt", false, loader)
                    .getField("f").get(null);
            request = requester.getMethod("a", requester);
            requesterModifier = Class.forName("T0.D", false, loader).getMethod("a", modifier, requester);
            focusModifier = Class.forName("T0.e", false, loader).getMethod("a", modifier, callback);
            state = Class.forName("Fi.N", false, loader).getMethod("n", Object.class);
            getState = Class.forName("z0.A1", false, loader).getMethod("getValue");
            setState = Class.forName("z0.p0", false, loader).getMethod("setValue", Object.class);
            background = Class.forName("K.v", false, loader).getMethod("b", modifier, long.class,
                    Class.forName("V0.g0", false, loader));
            shape = Class.forName("a0.h", false, loader).getMethod("a", float.class).invoke(null, 8f);
            Class<?> focusState = Class.forName("T0.H", false, loader);
            active = focusState.getField("Active").get(null);
            captured = focusState.getField("Captured").get(null);
            unit = Class.forName("kotlin.Unit", false, loader).getField("a").get(null);
        }
    }
}
