package tv.applemusic.navigation.compose;

import android.app.Activity;
import android.view.View;

/** Native Fragment and ComposeView provenance for the top row and its page-side controls. */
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

    /** The native fragment binding exists before either sibling ComposeView needs its first layout. */
    static View expectedTopHost(Activity activity, View source) throws ReflectiveOperationException {
        if (source == null || source.getWindowToken() == null
                || source.getWindowToken() != activity.getWindow().getDecorView().getWindowToken()) return null;
        ClassLoader loader = activity.getClass().getClassLoader();
        Class<?> producer = Class.forName("com.apple.android.music.common.fragment.MusicContentFragment", false, loader);
        for (View root = source; root != null; root = parent(root)) {
            Object fragment = root.getTag(FRAGMENT_VIEW_TAG);
            if (!producer.isInstance(fragment)) continue;
            if (producer.getMethod("getView").invoke(fragment) != root
                    || producer.getMethod("getActivity").invoke(fragment) != activity) return null;
            Object binding = producer.getField("a").get(fragment);
            if (binding == null) return null;
            Object value = Class.forName("q8.Q4", false, loader).getField("g0").get(binding);
            if (!(value instanceof View)) return null;
            View dock = (View) value;
            if (!dock.isShown() || dock.getWindowToken() != source.getWindowToken()) return null;
            for (View ancestor = dock; ancestor != null; ancestor = parent(ancestor)) {
                if (ancestor == root) return dock;
            }
            return null;
        }
        return null;
    }

    private static View parent(View child) {
        return child.getParent() instanceof View ? (View) child.getParent() : null;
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

    /** These top-level screens emit their standard menu through Aa.C.o without a custom list. */
    static boolean isDefaultMenuSurface(Activity activity, View inner) throws ReflectiveOperationException {
        View toolbar = inner;
        if (!"androidx.compose.ui.platform.ComposeView".equals(toolbar.getClass().getName())
                && toolbar.getParent() instanceof View) toolbar = (View) toolbar.getParent();
        if (!"androidx.compose.ui.platform.ComposeView".equals(toolbar.getClass().getName())
                || !toolbar.isShown() || !toolbar.isAttachedToWindow() || toolbar.getWindowToken() == null
                || toolbar.getWindowToken() != activity.getWindow().getDecorView().getWindowToken()) return false;
        View root = toolbar;
        Object fragment = root.getTag(FRAGMENT_VIEW_TAG);
        while (fragment == null && root.getParent() instanceof View) {
            root = (View) root.getParent();
            fragment = root.getTag(FRAGMENT_VIEW_TAG);
        }
        if (fragment == null) return false;
        String type = fragment.getClass().getName();
        if ("com.apple.android.music.listennow.ListenNowFragment".equals(type)) {
            if (root.getId() != 0x7f0a070e || toolbar.getId() != SEARCH_TOOLBAR) return false;
            Object binding = fragment.getClass().getField("x").get(fragment);
            if (binding == null || binding.getClass().getField("Y").get(binding) != toolbar) return false;
        } else if (root != toolbar || !("com.apple.android.music.newtab.NewTabFragment".equals(type)
                || "com.apple.android.music.radio3.RadioFragment".equals(type)
                || "com.apple.android.music.library3.LibraryComposeContentFragment".equals(type))) return false;
        return fragment.getClass().getMethod("getActivity").invoke(fragment) == activity
                && fragment.getClass().getMethod("getView").invoke(fragment) == root;
    }
}
