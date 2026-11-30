package tv.applemusic.navigation.compose;

import android.app.Activity;
import android.view.View;

/** Exact search view binding and AndroidX fragment association for the stock Aa.C.o overflow. */
final class PinnedPageToolbar {
    /** MusicContentFragment installs the actual top row on its own q8.Q4.g0 ComposeView. */
    static View topRowHost(Object fragment, Object surface) throws ReflectiveOperationException {
        if (!(surface instanceof View) || fragment == null) return null;
        ClassLoader loader = fragment.getClass().getClassLoader();
        Class<?> producer = Class.forName("com.apple.android.music.common.fragment.MusicContentFragment", false, loader);
        if (!producer.isInstance(fragment)) return null;
        Object binding = producer.getField("a").get(fragment);
        if (binding == null) return null;
        Object host = Class.forName("q8.Q4", false, loader).getField("g0").get(binding);
        if (!(host instanceof View) || (host != surface && ((View) surface).getParent() != host)) return null;
        return (View) host;
    }

    private static final int SEARCH_TOOLBAR = 0x7f0a03f4;
    private static final int SEARCH_ROOT = 0x7f0a0746;
    private static final int FRAGMENT_VIEW_TAG = 0x7f0a03ff;
    private static final String SEARCH = "com.apple.android.music.search.fragments.activityfragment.SearchLandingFragment";

    private PinnedPageToolbar() {}

    static boolean isDefaultBack(Object click, View shellView) {
        if (shellView == null || !shellView.isAttachedToWindow() || !shellView.isShown()
                || click == null || !"Aa.u".equals(click.getClass().getName())) return false;
        try {
            Class<?> type = click.getClass();
            return type.getField("a").getInt(click) == 0 && type.getField("b").get(click) == null
                    && type.getField("c").get(click) == shellView;
        } catch (ReflectiveOperationException | RuntimeException error) {
            return false;
        }
    }

    static boolean isSearchSurface(Activity activity, View inner) throws ReflectiveOperationException {
        View toolbar = inner;
        if (toolbar.getId() != SEARCH_TOOLBAR && inner.getParent() instanceof View) {
            toolbar = (View) inner.getParent();
        }
        if (toolbar.getId() != SEARCH_TOOLBAR || !"androidx.compose.ui.platform.ComposeView".equals(
                toolbar.getClass().getName()) || !(toolbar.getParent() instanceof View)) return false;
        View root = (View) toolbar.getParent();
        if (root.getId() != SEARCH_ROOT || !toolbar.isAttachedToWindow() || !toolbar.isShown()
                || toolbar.getWindowToken() == null
                || toolbar.getWindowToken() != activity.getWindow().getDecorView().getWindowToken()) return false;
        Object fragment = root.getTag(FRAGMENT_VIEW_TAG);
        return fragment != null && SEARCH.equals(fragment.getClass().getName())
                && fragment.getClass().getMethod("getActivity").invoke(fragment) == activity
                && fragment.getClass().getMethod("getView").invoke(fragment) == root;
    }
}
