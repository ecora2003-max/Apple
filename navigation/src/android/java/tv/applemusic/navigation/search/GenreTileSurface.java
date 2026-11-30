package tv.applemusic.navigation.search;

import android.graphics.Outline;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;

/** Drawing properties of the single enlarged native tile and its exact holder. */
final class GenreTileSurface {
    private final ViewGroup recycler;
    private View tile;
    private ViewGroup row;
    private boolean recyclerClipped, rowClipped, rowPadded;
    private ViewOutlineProvider previousOutline, roundedOutline;

    GenreTileSurface(ViewGroup recycler) {
        this.recycler = recycler;
    }

    void show(View next, float nativeRadius) {
        if (!(next.getParent() instanceof ViewGroup)) return;
        ViewGroup nextRow = (ViewGroup) next.getParent();
        if (nextRow.getParent() != recycler) return;
        if (next == tile && nextRow == row) return;
        clear();
        tile = next;
        row = nextRow;
        // The row is wrap_content. Its parent controls clipping to the row's unscaled box.
        recyclerClipped = recycler.getClipChildren();
        rowClipped = row.getClipChildren();
        rowPadded = row.getClipToPadding();
        if (recyclerClipped) recycler.setClipChildren(false);
        if (rowClipped) row.setClipChildren(false);
        if (rowPadded) row.setClipToPadding(false);

        previousOutline = tile.getOutlineProvider();
        if (nativeRadius > 0 && !tile.getClipToOutline()
                && (previousOutline == null || previousOutline == ViewOutlineProvider.BACKGROUND)) {
            roundedOutline = new ViewOutlineProvider() {
                @Override public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), nativeRadius);
                    outline.setAlpha(0f);
                }
            };
            tile.setOutlineProvider(roundedOutline);
            tile.setClipToOutline(true);
        }
    }

    void hide(View previous) {
        if (tile == previous) clear();
    }

    void clear() {
        if (tile == null) return;
        if (roundedOutline != null && tile.getOutlineProvider() == roundedOutline) {
            tile.setClipToOutline(false);
            tile.setOutlineProvider(previousOutline);
        }
        if (rowPadded && !row.getClipToPadding()) row.setClipToPadding(true);
        if (rowClipped && !row.getClipChildren()) row.setClipChildren(true);
        if (recyclerClipped && !recycler.getClipChildren()) recycler.setClipChildren(true);
        tile = null;
        row = null;
        previousOutline = roundedOutline = null;
    }
}
