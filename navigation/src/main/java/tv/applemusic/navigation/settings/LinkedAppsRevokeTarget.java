package tv.applemusic.navigation.settings;

/** Reads the pinned Kotlin function reference. Never calls its original action. */
final class LinkedAppsRevokeTarget {
    private LinkedAppsRevokeTarget() {}

    static boolean boundTo(Object fragment, Object callback) {
        if (fragment == null || callback == null) return false;
        try {
            return callback.getClass().getMethod("getBoundReceiver").invoke(callback) == fragment;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return false;
        }
    }

    static Object activeRoot(Object fragment, Object callback) throws ReflectiveOperationException {
        if (!boundTo(fragment, callback)
                || !Boolean.TRUE.equals(fragment.getClass().getMethod("isResumed").invoke(fragment))
                || !Boolean.TRUE.equals(fragment.getClass().getMethod("isVisible").invoke(fragment))
                || !Boolean.FALSE.equals(fragment.getClass().getMethod("isHidden").invoke(fragment))) return null;
        return fragment.getClass().getMethod("getView").invoke(fragment);
    }
}
