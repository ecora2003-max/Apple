#!/usr/bin/env bash
set -euo pipefail
if [[ $# != 1 ]]; then
    printf 'Usage: %s ANDROID_JAR\n' "$0" >&2
    exit 2
fi
android_jar="$(realpath -- "$1")"
repo="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
fixture="$(mktemp -d)"
trap 'rm -rf -- "$fixture"' EXIT
cd "$repo"
mkdir -p "$fixture/classes" "$fixture/doubles/Aa" "$fixture/doubles/S1" \
    "$fixture/doubles/android/app" "$fixture/doubles/android/content"
# Compile the actual menu source against Android, then supply only the contracts exercised by this host fixture.
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:all,-options -Werror \
    -sourcepath navigation/src/main/java:navigation/src/android/java -classpath "$android_jar" -d "$fixture/classes" \
    navigation/src/android/java/tv/applemusic/navigation/compose/ToolbarMenuEntry.java
cat > "$fixture/doubles/android/content/Context.java" <<'JAVA'
package android.content;
public class Context {}
JAVA
cat > "$fixture/doubles/android/content/ContextWrapper.java" <<'JAVA'
package android.content;
public class ContextWrapper extends Context {
    private final Context base;
    public ContextWrapper(Context base) { this.base = base; }
    public Context getBaseContext() { return base; }
}
JAVA
cat > "$fixture/doubles/android/app/Activity.java" <<'JAVA'
package android.app;
public class Activity extends android.content.ContextWrapper { public Activity() { super(null); } }
JAVA
for type in i k O N P; do
    cat > "$fixture/doubles/Aa/$type.java" <<JAVA
package Aa;
public final class $type {
    public final int a;
    public final Object b;
    public $type(int branch, Object value) { a = branch; b = value; }
    public Object invoke() { throw new AssertionError("Focus invoked a native callback"); }
}
JAVA
done
cat > "$fixture/doubles/S1/K.java" <<'JAVA'
package S1;
public final class K { public Object k; public K(Object dismiss) { k = dismiss; } }
JAVA
cat > "$fixture/doubles/DefaultMenuTest.java" <<'JAVA'
package tv.applemusic.navigation.compose;
import android.app.Activity;
import android.content.ContextWrapper;
import java.util.Collections;
import tv.applemusic.navigation.compose.ToolbarMenuEntry.Source;

public final class DefaultMenuTest {
    public static void main(String[] args) throws Exception {
        Object state = new Object(), unrelated = new Object();
        Activity activity = new Activity(), otherActivity = new Activity();
        Aa.i opener = new Aa.i(0, state);
        Aa.O first = new Aa.O(0, new ContextWrapper(activity));
        S1.K popup = new S1.K(new Aa.k(0, state));
        assert Source.capture(null, state, false) == null && Source.capture(null, state, true) == null;
        assert Source.captureDefault(opener, null) == null;
        assert Source.captureDefault(new Object(), state) == null;
        assert Source.captureDefault(new Aa.k(0, state), state) == null;
        assert Source.captureDefault(new Aa.i(1, state), state) == null;
        assert Source.captureDefault(opener, unrelated) == null;
        Source source = Source.captureDefault(opener, state);
        assert source != null && source.firstAction(first, activity, popup) == first;
        assert source.firstAction(first, otherActivity, popup) == null;
        assert source.firstAction(new Aa.O(1, activity), activity, popup) == null;
        assert source.firstAction(new Aa.P(0, activity), activity, popup) == null;
        assert source.firstAction(new Aa.N(0, activity), activity, popup) == null;
        assert source.firstAction(first, activity, new Object()) == null;
        assert source.firstAction(first, activity, new S1.K(new Aa.i(0, state))) == null;
        assert source.firstAction(first, activity, new S1.K(new Aa.k(1, state))) == null;
        popup.k = new Aa.k(0, unrelated);
        assert source.firstAction(first, activity, popup) == null; // Rebound or sibling popup in the same activity.
        popup.k = new Aa.k(0, state);
        ToolbarMenuOpening opening = new ToolbarMenuOpening();
        assert opening.beginRequest(source.firstAction(first, activity, popup), true);
        opening.result(false);
        assert !opening.beginRequest(source.firstAction(new Aa.O(0, activity), activity, popup), true);
        assert !opening.pending(); // A different remembered row cannot take a rejected row's retry.
        Object modifier = new Object();
        assert ToolbarMenuEntry.decorate(modifier, first, null, false) == modifier;
        Source populated = Source.capture(Collections.singletonList(new Object()), state, false);
        assert populated.firstAction(first, activity, popup) == null;
        System.out.println("Default toolbar popup: actual opener, dismiss state, first action and retry identity passed");
    }
}
JAVA
mapfile -d '' doubles < <(find "$fixture/doubles" -name '*.java' -print0)
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:all,-options -Werror \
    -cp "$fixture/classes:$android_jar" -d "$fixture/classes" "${doubles[@]}"
java -ea -cp "$fixture/classes:$android_jar" tv.applemusic.navigation.compose.DefaultMenuTest
