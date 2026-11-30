package tv.applemusic.navigation.library;

import android.app.UiModeManager;
import android.content.Context;
import android.content.res.Configuration;
import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** Holds the original Library refresh callback and its native busy guard. */
public final class LibraryRefreshAction {
    private static final String TAG = "AppleMusicTv";
    private static MenuBinding binding;
    private static boolean unavailable;

    private LibraryRefreshAction() {}

    public static List<?> append(Object library, List<?> actions) {
        if (unavailable) {
            return actions;
        }
        try {
            Method getContext = library.getClass().getMethod("getContext");
            Context context = (Context) getContext.invoke(library);
            if (context == null || !isTelevision(context)) {
                return actions;
            }
            int icon = context.getResources().getIdentifier("quickactions_refresh", "drawable",
                    context.getPackageName());
            if (icon == 0) {
                throw new IllegalStateException("Refresh icon missing");
            }
            if (binding == null) {
                binding = new MenuBinding(library.getClass());
            }
            Object action = binding.create(library, label(context), icon);
            List<Object> updated = actions == null ? new ArrayList<>() : new ArrayList<>(actions);
            updated.add(action);
            return updated;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            unavailable = true;
            Log.w(TAG, "Library refresh binding unavailable", failure);
            return actions;
        }
    }

    /** The legacy fixture calls append; the current toolbar stage uses this same callback directly. */
    public static Object click(Object fragment) throws ReflectiveOperationException {
        if (binding == null) binding = new MenuBinding(fragment.getClass());
        return binding.callback(fragment);
    }

    public static Object refreshingState(Object fragment) throws ReflectiveOperationException {
        if (binding == null) binding = new MenuBinding(fragment.getClass());
        return binding.getRefreshingState.invoke(binding.getViewModel.invoke(fragment));
    }

    private static boolean isTelevision(Context context) {
        UiModeManager modes = context.getSystemService(UiModeManager.class);
        return modes != null && modes.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    public static String busyLabel(Context context) {
        String language = context.getResources().getConfiguration().getLocales().get(0).getLanguage();
        return "de".equals(language) ? "Mediathek wird aktualisiert" : "Refreshing library";
    }

    public static String label(Context context) {
        String language = context.getResources().getConfiguration().getLocales().get(0).getLanguage();
        return "de".equals(language) ? "Neu laden" : "Reload";
    }

    private static final class MenuBinding {
        private final Constructor<?> itemConstructor;
        private final Constructor<?> refreshConstructor;
        private final Class<?> callbackType;
        private final Method invoke;
        private final Method getViewModel;
        private final Method getRefreshingState;
        private final Method getValue;

        MenuBinding(Class<?> fragment) throws ReflectiveOperationException {
            ClassLoader loader = fragment.getClassLoader();
            Class<?> item = Class.forName("Aa.C$d", false, loader);
            Class<?> refresh = Class.forName("N5.A", false, loader);
            refreshConstructor = refresh.getConstructor(Object.class, int.class);
            invoke = refresh.getMethod("invoke");
            callbackType = refresh.getInterfaces()[0];
            itemConstructor = findItemConstructor(item, callbackType);
            getViewModel = fragment.getMethod("getLibraryViewModel");
            getRefreshingState = getViewModel.getReturnType().getMethod("getLibraryRefreshingState");
            getValue = getRefreshingState.getReturnType().getMethod("getValue");
        }

        Object create(Object fragment, String label, int icon) throws ReflectiveOperationException {
            return itemConstructor.newInstance(label, icon, null, null, callback(fragment));
        }

        Object callback(Object fragment) throws ReflectiveOperationException {
            Object action = refreshConstructor.newInstance(fragment, 2);
            return Proxy.newProxyInstance(callbackType.getClassLoader(), new Class<?>[]{callbackType},
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "equals":
                                return proxy == args[0];
                            case "hashCode":
                                return System.identityHashCode(proxy);
                            case "toString":
                                return "Library refresh";
                            case "invoke":
                                return refresh(fragment, action);
                            default:
                                throw new UnsupportedOperationException(method.getName());
                        }
                    });
        }

        private Object refresh(Object fragment, Object action) throws Throwable {
            try {
                Object model = getViewModel.invoke(fragment);
                Object state = getRefreshingState.invoke(model);
                if (!Boolean.TRUE.equals(getValue.invoke(state))) {
                    return invoke.invoke(action);
                }
                return null;
            } catch (InvocationTargetException failure) {
                throw failure.getCause();
            }
        }

        private static Constructor<?> findItemConstructor(Class<?> item, Class<?> callback)
                throws NoSuchMethodException {
            for (Constructor<?> constructor : item.getConstructors()) {
                Class<?>[] parameters = constructor.getParameterTypes();
                if (parameters.length == 5 && parameters[0] == String.class
                        && parameters[1] == int.class && parameters[4] == callback) {
                    return constructor;
                }
            }
            throw new NoSuchMethodException("Library overflow item constructor");
        }
    }
}
