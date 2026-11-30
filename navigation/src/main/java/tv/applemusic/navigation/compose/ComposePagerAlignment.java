package tv.applemusic.navigation.compose;

import java.lang.reflect.Method;
import java.util.List;

/** Position the real Compose pager independently of the focused stable card ID. */
public final class ComposePagerAlignment {
    private final Object state;
    private final Method count, current, fraction, pitch, forward, backward, consume, snap, layout, pages, index;

    public ComposePagerAlignment(Object state) throws ReflectiveOperationException {
        this(state, Class.forName("X.l", false, state.getClass().getClassLoader()));
    }

    ComposePagerAlignment(Object state, Class<?> pageType) throws ReflectiveOperationException {
        this.state = state;
        Class<?> type = state.getClass();
        count = type.getMethod("o");
        current = type.getMethod("l");
        fraction = type.getMethod("m");
        pitch = type.getMethod("q");
        forward = type.getMethod("d");
        backward = type.getMethod("c");
        consume = type.getMethod("e", float.class);
        snap = type.getMethod("v", float.class, int.class, boolean.class);
        layout = type.getMethod("n");
        pages = layout.getReturnType().getMethod("i");
        index = pageType.getMethod("getIndex");
    }

    /** An unbound child may need one direct native realization, even while its outer list is stationary. */
    public void materialize(int page) throws ReflectiveOperationException {
        if (!valid(page)) return;
        for (Object item : (List<?>) pages.invoke(layout.invoke(state))) {
            if ((Integer) index.invoke(item) == page) return;
        }
        snap.invoke(state, 0f, page, true);
    }

    /** Both indices must occur in one measured visible-pages snapshot of this native pager. */
    public boolean measuresBoth(int primary, int focused) throws ReflectiveOperationException {
        boolean anchorFound = false, focusFound = false;
        for (Object item : (List<?>) pages.invoke(layout.invoke(state))) {
            int page = (Integer) index.invoke(item);
            anchorFound |= page == primary;
            focusFound |= page == focused;
        }
        return anchorFound && focusFound;
    }

    /** Exact native viewport size, layout offsets, page size/spacing and reversal for paired restoration. */
    public String measuredLayout(int layoutDirection) throws ReflectiveOperationException {
        Object measured = layout.invoke(state);
        Class<?> type = layout.getReturnType();
        int size = (Integer) type.getMethod("h").invoke(measured);
        long viewport = (Long) type.getMethod("c").invoke(measured);
        if (size <= 0 || (int) (viewport >>> 32) <= 0 || (int) viewport <= 0) return null;
        return layoutDirection + ":" + viewport + ":" + size + ":" + type.getMethod("k").invoke(measured)
                + ":" + type.getMethod("d").invoke(measured) + ":" + type.getMethod("f").invoke(measured)
                + ":" + type.getMethod("b").invoke(measured);
    }

    /** After focus, move only as far as the native pixel scroll actually permits. */
    public void align(int page) throws ReflectiveOperationException {
        if (!valid(page)) return;
        int pageSizeWithSpacing = (Integer) pitch.invoke(state);
        if (pageSizeWithSpacing <= 0) return;
        long wholePages = (long) page - (Integer) current.invoke(state);
        int fractionPixels = Math.round((Float) fraction.invoke(state) * pageSizeWithSpacing);
        // N5.a0.i uses currentPage * pitch + round(currentFraction * pitch) in these same coordinates.
        float pixels = wholePages * pageSizeWithSpacing - fractionPixels;
        if ((pixels > 0 && (Boolean) forward.invoke(state)) || (pixels < 0 && (Boolean) backward.invoke(state))) {
            consume.invoke(state, pixels);
        }
    }

    private boolean valid(int page) throws ReflectiveOperationException {
        return page >= 0 && page < (Integer) count.invoke(state);
    }
}
