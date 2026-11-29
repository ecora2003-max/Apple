package tv.applemusic.navigation.search;

import android.view.View;
import android.view.ViewGroup;

/** Positions the original fixed header after a measured native top-chrome layout. */
final class SearchHeaderPosition {
    private final View header;
    private final int[] location = new int[2];
    private int baseMargin;
    private int addedMargin;

    SearchHeaderPosition(View header) {
        this.header = header;
        if (header.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            baseMargin = ((ViewGroup.MarginLayoutParams) header.getLayoutParams()).topMargin;
        }
    }

    /** Returns false when another layout is required before this frame can be painted. */
    boolean settle(int topBarBottom) {
        if (!(header.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)
                || !header.isLaidOut() || header.isLayoutRequested()) return true;
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) header.getLayoutParams();
        if (params.topMargin != baseMargin + addedMargin) {
            baseMargin = params.topMargin;
            addedMargin = 0;
        }
        header.getLocationInWindow(location);
        int required = topBarBottom < 0 ? 0 : Math.max(0, topBarBottom - location[1] + addedMargin);
        if (required == addedMargin) return true;
        addedMargin = required;
        params.topMargin = baseMargin + addedMargin;
        header.setLayoutParams(params);
        return false;
    }

    void restore() {
        if (addedMargin == 0 || !(header.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) header.getLayoutParams();
        if (params.topMargin == baseMargin + addedMargin) {
            params.topMargin = baseMargin;
            header.setLayoutParams(params);
        }
        addedMargin = 0;
    }
}
