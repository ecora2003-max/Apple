#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
fixture="$(mktemp -d)"
trap 'rm -rf -- "$fixture"' EXIT
cd "$fixture"
mkdir -p android/graphics android/view classes

# Local property doubles exercise the actual owner. Android rendering is a separate device check.
cat > android/graphics/Outline.java <<'JAVA'
package android.graphics;
public class Outline {
    public int right, bottom;
    public float radius;
    public void setRoundRect(int l, int t, int r, int b, float radius) {
        assert l == 0 && t == 0;
        right = r; bottom = b; this.radius = radius;
    }
    public void setAlpha(float alpha) { assert alpha == 0; }
}
JAVA
cat > android/view/ViewParent.java <<'JAVA'
package android.view;
public interface ViewParent {}
JAVA
cat > android/view/ViewOutlineProvider.java <<'JAVA'
package android.view;
import android.graphics.Outline;
public abstract class ViewOutlineProvider {
    public static final ViewOutlineProvider BACKGROUND = new ViewOutlineProvider() {
        public void getOutline(View v, Outline o) {}
    };
    public abstract void getOutline(View v, Outline o);
}
JAVA
cat > android/view/View.java <<'JAVA'
package android.view;
public class View {
    public ViewParent parent;
    public float elevation;
    private float z;
    private boolean clip;
    private ViewOutlineProvider outline = ViewOutlineProvider.BACKGROUND;
    public ViewParent getParent() { return parent; }
    public int getWidth() { return 160; }
    public int getHeight() { return 90; }
    public float getElevation() { return elevation; }
    public float getTranslationZ() { return z; }
    public void setTranslationZ(float z) { this.z = z; }
    public boolean getClipToOutline() { return clip; }
    public void setClipToOutline(boolean clip) { this.clip = clip; }
    public ViewOutlineProvider getOutlineProvider() { return outline; }
    public void setOutlineProvider(ViewOutlineProvider outline) { this.outline = outline; }
}
JAVA
cat > android/view/ViewGroup.java <<'JAVA'
package android.view;
public class ViewGroup extends View implements ViewParent {
    private boolean children = true, padding = true;
    public boolean getClipChildren() { return children; }
    public void setClipChildren(boolean value) { children = value; }
    public boolean getClipToPadding() { return padding; }
    public void setClipToPadding(boolean value) { padding = value; }
}
JAVA
cat > GenreSurfaceTest.java <<'JAVA'
package tv.applemusic.navigation.search;
import android.graphics.Outline;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
public class GenreSurfaceTest {
    public static void main(String[] args) {
        ViewGroup recycler = new ViewGroup(), row = new ViewGroup(), nextRow = new ViewGroup();
        row.parent = recycler; nextRow.parent = recycler;
        View first = new View(), second = new View(), other = new View();
        first.parent = row; second.parent = row; other.parent = nextRow;
        GenreTileSurface surface = new GenreTileSurface(recycler);
        surface.show(first, 8f);
        assert !recycler.getClipChildren() && recycler.getClipToPadding();
        assert !row.getClipChildren() && !row.getClipToPadding();
        assert first.getClipToOutline() && first.getTranslationZ() == 1f && row.getTranslationZ() == 1f;
        Outline outline = new Outline();
        first.getOutlineProvider().getOutline(first, outline);
        assert outline.radius == 8f && outline.right == 160 && outline.bottom == 90;
        surface.show(second, 8f);
        surface.hide(first);
        assert !first.getClipToOutline() && first.getOutlineProvider() == ViewOutlineProvider.BACKGROUND;
        assert first.getTranslationZ() == 0f && second.getTranslationZ() == 1f && row.getTranslationZ() == 1f;
        nextRow.setClipChildren(false);
        other.elevation = 4f;
        other.setClipToOutline(true);
        surface.show(other, 8f);
        assert row.getClipChildren() && row.getClipToPadding() && row.getTranslationZ() == 0f;
        assert other.getTranslationZ() == 0f && other.getOutlineProvider() == ViewOutlineProvider.BACKGROUND;
        nextRow.setTranslationZ(3f);
        surface.clear();
        assert !nextRow.getClipChildren() && nextRow.getTranslationZ() == 3f && other.getClipToOutline();
        assert recycler.getClipChildren() && recycler.getClipToPadding();
        surface.show(new View(), 8f);
        assert recycler.getClipChildren();
    }
}
JAVA
java -m jdk.compiler/com.sun.tools.javac.Main -d classes android/graphics/*.java android/view/*.java \
    "$root/navigation/src/android/java/tv/applemusic/navigation/search/GenreTileSurface.java" GenreSurfaceTest.java
java -ea -cp classes tv.applemusic.navigation.search.GenreSurfaceTest
echo 'Genre focus shape, drawing order and lifecycle property checks passed.'
