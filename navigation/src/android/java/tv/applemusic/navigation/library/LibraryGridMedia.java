package tv.applemusic.navigation.library;

import android.view.View;
import android.widget.ImageView;

/** Primary artwork from the two pinned scalar library-grid bindings in build 1614. */
final class LibraryGridMedia {
    private LibraryGridMedia() {}

    static ImageView artwork(Object holder, View item) {
        if (holder == null || item == null || !"Z6.d$b".equals(holder.getClass().getName())) return null;
        try {
            Object binding = holder.getClass().getField("u").get(holder);
            if (binding == null) return null;
            Class<?> type = binding.getClass();
            if (!"q8.O5".equals(type.getName()) && !"q8.P5".equals(type.getName())) return null;
            if (type.getField("d").get(binding) != item) return null;
            Object primary = type.getField("b0").get(binding);
            return primary instanceof ImageView && "com.apple.android.music.common.CustomImageView"
                    .equals(primary.getClass().getName()) ? (ImageView) primary : null;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return null;
        }
    }
}
