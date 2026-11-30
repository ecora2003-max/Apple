#!/usr/bin/env bash
set -euo pipefail
repo_root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
temp="$(mktemp -d)"
trap 'rm -rf -- "$temp"' EXIT
cd "$temp"
mkdir -p android/view m1 o1 U X z0 out
cat > android/view/View.java <<'JAVA'
package android.view;
public class View {
    public boolean window = true, touch;
    public int invalidations;
    public boolean hasWindowFocus() { return window; }
    public boolean isInTouchMode() { return touch; }
    public void invalidate() { invalidations++; }
}
JAVA
cat > m1/A.java <<'JAVA'
package m1;
public interface A { boolean b(); }
JAVA
cat > o1/b0.java <<'JAVA'
package o1;
public class b0 implements m1.A {
    public final C M;
    public boolean attached = true;
    public b0(C node) { M = node; }
    public boolean b() { return attached; }
}
JAVA
cat > o1/v.java <<'JAVA'
package o1;
public final class v extends b0 { public v(C node) { super(node); } }
JAVA
cat > o1/Z.java <<'JAVA'
package o1;
public class Z { public final v c; Z(C node) { c = new v(node); } }
JAVA
cat > o1/C.java <<'JAVA'
package o1;
public class C {
    public final Z i0 = new Z(this);
    public C parent;
    public int invalidations;
    public C(C parent) { this.parent = parent; }
    public C H() { return parent; }
    public void N() { invalidations++; }
}
JAVA
cat > z0/A1.java <<'JAVA'
package z0;
public interface A1 { Object getValue(); }
JAVA
cat > X/S.java <<'JAVA'
package X;
public class S { public z0.A1 z; public S(o1.C node) { z = () -> node; } }
JAVA
cat > U/P.java <<'JAVA'
package U;
public class P { public o1.C k; public P(o1.C node) { k = node; } }
JAVA
cat > Check.java <<'JAVA'
import android.view.View;
import java.util.Arrays;
import java.util.Collections;
import o1.C;
import tv.applemusic.navigation.compose.ComposeMediaStack;

public final class Check {
    static Object[] draw(C parent, Object[] original, int size) {
        return ComposeMediaStack.drawOrder(original, size, parent.i0.c);
    }
    public static void main(String[] args) {
        View host = new View();
        boolean[] current = {true};
        C chrome = new C(null), pane = new C(chrome), otherPane = new C(chrome);
        C column = new C(pane), nextColumn = new C(pane), lastColumn = new C(pane);
        C focus = new C(column), sibling = new C(column), overlay = new C(column);
        C peer = new C(nextColumn), last = new C(lastColumn), outsider = new C(otherPane);
        Object[] pageOrder = {column, overlay, nextColumn, lastColumn, null};
        Object[] rowOrder = {focus, overlay, sibling};
        Object[] chromeOrder = {pane, otherPane};
        ComposeMediaStack stack = new ComposeMediaStack();
        X.S pager = new X.S(pane);
        stack.update(host, pager, true, focus.i0.c, Arrays.asList(
                sibling.i0.c, peer.i0.c, last.i0.c, outsider.i0.c), () -> current[0]);
        assert Arrays.equals(draw(pane, pageOrder, 4), new Object[]{nextColumn, overlay, lastColumn, column});
        assert Arrays.equals(draw(column, rowOrder, 3), new Object[]{sibling, overlay, focus});
        assert draw(chrome, chromeOrder, 2) == chromeOrder;
        assert pageOrder[0] == column && rowOrder[0] == focus;
        assert pane.invalidations == 1 && column.invalidations == 1 && host.invalidations == 1;
        current[0] = false;  // recycled key lost before the owner republishes
        assert draw(column, rowOrder, 3) == rowOrder;
        current[0] = true;
        focus.i0.c.attached = false;
        assert draw(pane, pageOrder, 4) == pageOrder;
        focus.i0.c.attached = true;
        focus.parent = otherPane;
        assert draw(column, rowOrder, 3) == rowOrder && draw(pane, pageOrder, 4) == pageOrder;
        focus.parent = column;
        pager.z = () -> otherPane;
        assert draw(pane, pageOrder, 4) == pageOrder;
        pager.z = () -> pane;
        host.touch = true;
        assert draw(column, rowOrder, 3) == rowOrder;
        host.touch = false;
        host.window = false;
        assert draw(pane, pageOrder, 4) == pageOrder;
        host.window = true;
        Object[] replaced = {new C(column), sibling};
        assert draw(column, replaced, 2) == replaced;
        stack.update(host, new U.P(column), false, sibling.i0.c, Collections.singletonList(focus.i0.c), () -> true);
        assert draw(pane, pageOrder, 4) == pageOrder;
        assert draw(column, rowOrder, 3) == rowOrder;  // chosen child already draws last
        stack.update(host, new U.P(otherPane), false, focus.i0.c, Collections.singletonList(sibling.i0.c), () -> true);
        assert draw(column, rowOrder, 3) == rowOrder;
        focus.i0.c.attached = false;
        stack.update(host, pager, true, focus.i0.c, Collections.singletonList(sibling.i0.c), () -> true);
        assert draw(column, rowOrder, 3) == rowOrder;
        focus.i0.c.attached = true;
        stack.update(host, pager, true, focus.i0.c, Collections.singletonList(sibling.i0.c), () -> true);
        stack.clear();
        assert draw(column, rowOrder, 3) == rowOrder;
        assert draw(column, rowOrder, 100) == rowOrder;
        System.out.println("Scoped native Compose media drawing order passed.");
    }
}
JAVA
java -m jdk.compiler/com.sun.tools.javac.Main -d out android/view/View.java m1/*.java o1/*.java U/*.java X/*.java z0/*.java \
    "$repo_root/navigation/src/main/java/tv/applemusic/navigation/visual/MediaSiblingOrder.java" \
    "$repo_root/navigation/src/android/java/tv/applemusic/navigation/compose/ComposeMediaStack.java" Check.java
java -ea -cp out Check
