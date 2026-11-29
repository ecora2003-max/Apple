package tv.applemusic.navigation.settings;

/** Exact row carriers produced by DownloadedMusicViewModel.getPreferenceItems. */
final class DownloadedMusicRows {
    private static final String SETTINGS = "com.apple.android.music.settings2.";
    private static final String ITEM = SETTINGS + "model.DownloadedMusicViewModel$b";
    private static final String VARIANT = SETTINGS + "model.b$b$";

    private DownloadedMusicRows() {}

    static boolean owns(Object page) {
        return named(page, SETTINGS + "fragment.DownloadedMusicFragment");
    }

    static String identity(Object model) throws ReflectiveOperationException {
        Object action;
        if (named(model, VARIANT + "b")) {
            if (!Boolean.TRUE.equals(field(model, "d"))) return null;
            action = field(model, "j");
            if (!named(action, "Ra.k")) return null;
        } else if (named(model, VARIANT + "c")) {
            // g is the original edit-only checkbox flag. Its unchecked state is still actionable.
            if (!Boolean.TRUE.equals(field(model, "d")) || !Boolean.TRUE.equals(field(model, "g"))) return null;
            action = field(model, "i");
            if (!named(action, "Ra.l")) return null;
        } else {
            return null;
        }
        if ((Integer) field(action, "a") != 0) return null;
        Object item = field(action, "c");
        if (!named(item, ITEM)) return null;
        Object id = field(item, "a");
        if (!(id instanceof String) || ((String) id).isEmpty()) return null;
        return "downloaded-music:" + id;
    }

    private static Object field(Object target, String name) throws ReflectiveOperationException {
        return target.getClass().getField(name).get(target);
    }

    private static boolean named(Object value, String name) {
        return value != null && name.equals(value.getClass().getName());
    }
}
