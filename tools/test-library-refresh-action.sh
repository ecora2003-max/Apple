#!/usr/bin/env bash
set -euo pipefail
android_jar="$(realpath -- "${1:?provide Android SDK android.jar}")"
cd "$(dirname "$0")/.."
fixture="$(mktemp -d)"
trap 'rm -rf -- "$fixture"' EXIT
mkdir -p "$fixture"/{pi,N5,Aa,tests,classes}
cat > "$fixture/pi/a.java" <<'JAVA'
package pi;
public interface a { Object invoke(); }
JAVA
cat > "$fixture/Aa/C.java" <<'JAVA'
package Aa;
public final class C {
    public static final class d {
        public d(String label, int icon, Object tint, Object enable, pi.a click) {}
    }
}
JAVA
cat > "$fixture/N5/A.java" <<'JAVA'
package N5;
import tests.Refresh;
public final class A implements pi.a {
    private final Refresh.Fragment fragment;
    public A(Object fragment, int mode) {
        if (mode != 2) throw new AssertionError("Wrong native callback branch");
        this.fragment = (Refresh.Fragment) fragment;
    }
    public Object invoke() {
        fragment.model.busy.value = true;
        fragment.calls++;
        return Boolean.TRUE;
    }
}
JAVA
cat > "$fixture/tests/Refresh.java" <<'JAVA'
package tests;
import tv.applemusic.navigation.library.LibraryRefreshAction;
public final class Refresh {
    public static final class Busy {
        public boolean value;
        public Object getValue() { return value; }
    }
    public static final class Model {
        public final Busy busy = new Busy();
        public Busy getLibraryRefreshingState() { return busy; }
    }
    public static final class Fragment {
        public final Model model = new Model();
        public int calls;
        public Model getLibraryViewModel() { return model; }
    }
    public static void main(String[] args) throws Exception {
        Fragment fragment = new Fragment();
        pi.a click = (pi.a) LibraryRefreshAction.click(fragment);
        if (LibraryRefreshAction.refreshingState(fragment) != fragment.model.busy)
            throw new AssertionError("Top indicator observes a different state from the click guard");
        if (fragment.calls != 0) throw new AssertionError("Registration activated the callback");
        click.invoke();
        click.invoke();
        ((pi.a) LibraryRefreshAction.click(fragment)).invoke();
        if (fragment.calls != 1) throw new AssertionError("Busy state permitted a duplicate action");
        fragment.model.busy.value = false;
        click.invoke();
        if (fragment.calls != 2) throw new AssertionError("Native ready state did not re-enable refresh");
        System.out.println("Library refresh: registration, busy re-entry, recomposition and retry passed.");
    }
}
JAVA
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:all,-options -Werror -cp "$android_jar" -d "$fixture/classes" \
    navigation/src/android/java/tv/applemusic/navigation/library/LibraryRefreshAction.java \
    "$fixture"/{pi/a,N5/A,Aa/C,tests/Refresh}.java
java -ea -cp "$fixture/classes:$android_jar" tests.Refresh
