package tv.applemusic.navigation.compose;

import android.app.Activity;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import tv.applemusic.navigation.player.MiniPlayerOwner;
import tv.applemusic.navigation.position.PagerShelfPosition;
import tv.applemusic.navigation.position.PositionPlanner;
import tv.applemusic.navigation.position.PositionPlanner.Span;

/** Measures the native lazy viewport, pager body and focused child in screen coordinates. */
public final class ComposePagerBounds {
    private ComposePagerBounds() {}

    /** The native New renderer supplies its actual section spacer in Compose dp. */
    public static double scrollDeltaDp(Activity activity, View root, Object lazyListState, Object pagerState,
            Object focusedCoordinates, boolean card, boolean preservePosition, float gapDp)
            throws ReflectiveOperationException {
        Object list = field(lazyListState, "k");
        if (list == null) return 0;
        Object coordinator = field(field(list, "i0"), "c");
        float density = (Float) coordinator.getClass().getMethod("getDensity").invoke(coordinator);
        boolean knownGap = Float.isFinite(density) && density > 0 && Float.isFinite(gapDp) && gapDp >= 0;
        return scrollDelta(activity, root, lazyListState, pagerState, focusedCoordinates, card,
                preservePosition || !knownGap, knownGap ? Math.round(gapDp * density) : 0);
    }

    static double scrollDelta(Activity activity, View root, Object lazyListState, Object pagerState,
            Object focusedCoordinates, boolean card, boolean preservePosition, int gapPixels)
            throws ReflectiveOperationException {
        Span viewport = viewport(activity, root, lazyListState);
        RectF target = PinnedTopPlacement.screenBounds(focusedCoordinates);
        if (viewport == null || target == null) return 0;
        RectF body = null;
        if (card && !preservePosition && pagerState != null) {
            Object remeasurement = field(pagerState, "z");
            Object node = Class.forName("z0.A1", false, pagerState.getClass().getClassLoader())
                    .getMethod("getValue").invoke(remeasurement);
            body = layoutBounds(node);
        }
        Span focused = new Span(target.top, target.bottom);
        if (!card) {
            focused = PagerShelfPosition.headingFocusBounds(focused, target.width(),
                    root.getResources().getDisplayMetrics().density);
        }
        return PagerShelfPosition.scrollDelta(viewport, body == null ? null : new Span(body.top, body.bottom),
                focused, card, preservePosition, gapPixels);
    }

    static Span viewport(Activity activity, View root, Object lazyListState) throws ReflectiveOperationException {
        return viewport(activity, root, layoutBounds(field(lazyListState, "k")));
    }

    /** The same usable clip expressed in native LazyListItemInfo offset coordinates. */
    static Span viewportInList(Activity activity, View root, Object lazyListState, int nativeStart)
            throws ReflectiveOperationException {
        RectF list = layoutBounds(field(lazyListState, "k"));
        Span visible = viewport(activity, root, list);
        if (visible == null) return null;
        double offset = nativeStart - list.top;
        return new Span(visible.leading + offset, visible.trailing + offset);
    }

    private static Span viewport(Activity activity, View root, RectF list) {
        Rect clip = new Rect();
        if (list == null || !root.isShown() || root.getWindowToken() == null
                || !root.getWindowToken().equals(activity.getWindow().getDecorView().getWindowToken())
                || !root.getLocalVisibleRect(clip)) return null;
        int[] screen = new int[2];
        int[] window = new int[2];
        root.getLocationOnScreen(screen);
        root.getLocationInWindow(window);
        double start = Math.max(list.top, screen[1] + clip.top);
        double end = Math.min(list.bottom, screen[1] + clip.bottom);
        if (start >= end) return null;
        int windowOrigin = screen[1] - window[1];
        int header = PinnedTopComposeOwner.bottomInWindow(activity);
        int footer = MiniPlayerOwner.topInWindow(activity);
        return PositionPlanner.contentViewport(new Span(start, end),
                header < 0 ? start : header + windowOrigin, footer < 0 ? end : footer + windowOrigin);
    }

    // U.O.f0 and X.P.f0 both supply the actual remeasurement LayoutNode.
    // Its inner coordinator is the measured layout, inside surrounding modifier padding.
    private static RectF layoutBounds(Object node) throws ReflectiveOperationException {
        if (node == null || !"o1.C".equals(node.getClass().getName())) return null;
        return PinnedTopPlacement.screenBounds(field(field(node, "i0"), "c"));
    }

    private static Object field(Object value, String name) throws ReflectiveOperationException {
        return value.getClass().getField(name).get(value);
    }
}
