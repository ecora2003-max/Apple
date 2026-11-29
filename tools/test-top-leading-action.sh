#!/usr/bin/env bash
set -euo pipefail

if [[ "$#" != 1 ]]; then
    printf 'Usage: %s ANDROID_JAR\n' "$0" >&2
    exit 2
fi

android_jar="$(realpath -- "$1")"
repo_root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
fixture="$(mktemp -d)"
trap 'rm -rf -- "$fixture"' EXIT
cd "$repo_root"
mkdir -p "$fixture/android/os" "$fixture/classes"

# A synchronous main-thread fixture for testing the actual owner registry on the host JVM.
cat > "$fixture/android/os/Looper.java" <<'JAVA'
package android.os;
public final class Looper {
    private static final Looper MAIN = new Looper();
    public static Looper getMainLooper() { return MAIN; }
    public static Looper myLooper() { return MAIN; }
}
JAVA
cat > "$fixture/android/os/Handler.java" <<'JAVA'
package android.os;
public final class Handler {
    public Handler(Looper looper) {}
}
JAVA
cat > "$fixture/TopLeadingActionTest.java" <<'JAVA'
import android.app.Activity;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import tv.applemusic.navigation.compose.ComposeTabRow;
import tv.applemusic.navigation.compose.PinnedTopComposeOwner;

public final class TopLeadingActionTest {
    public static void main(String[] args) throws Exception {
        Class<?> bridge = PinnedTopComposeOwner.class;
        Class<?> ownerType = Class.forName(bridge.getName() + "$Owner");
        Class<?> tagType = Class.forName(bridge.getName() + "$Tag");
        Constructor<?> createOwner = ownerType.getDeclaredConstructor(Activity.class);
        createOwner.setAccessible(true);
        Constructor<?> createTag = tagType.getDeclaredConstructor(ownerType, String.class, int.class, Object.class);
        createTag.setAccessible(true);
        Method remember = bridge.getDeclaredMethod("remember", List.class, Object.class, tagType);
        remember.setAccessible(true);
        Method find = bridge.getDeclaredMethod("find", List.class, Object.class);
        find.setAccessible(true);
        Field registry = bridge.getDeclaredField("TAGS");
        registry.setAccessible(true);
        Object tags = registry.get(null);
        Object owner = createOwner.newInstance((Object) null);
        Object leading = createTag.newInstance(owner, ComposeTabRow.LEADING, 0, null);
        Object menu = createTag.newInstance(owner, ComposeTabRow.MENU, 0, null);
        Object original = new String("native callback");
        Object equalButDifferent = new String("native callback");
        Object wrapped = new Object();
        remember.invoke(null, tags, original, leading);
        remember.invoke(null, tags, equalButDifferent, menu);

        PinnedTopComposeOwner.wrapLeading(equalButDifferent, wrapped);
        expect(find.invoke(null, tags, wrapped) == null, "an equal but distinct non-leading action was transferred");
        PinnedTopComposeOwner.wrapLeading(original, wrapped);
        expect(find.invoke(null, tags, wrapped) == leading, "native wrapped click did not receive the same leading tag");
        expect(find.invoke(null, tags, original) == leading, "original shared tag was lost");
        PinnedTopComposeOwner.wrapLeading(original, wrapped);
        expect(find.invoke(null, tags, wrapped) == leading, "recomposition changed the bound role");
        Object unmatched = new Object();
        PinnedTopComposeOwner.wrapLeading(new Object(), unmatched);
        expect(find.invoke(null, tags, unmatched) == null, "an untagged local dismiss action was transferred");
        Field destroyed = ownerType.getDeclaredField("destroyed");
        destroyed.setAccessible(true);
        destroyed.setBoolean(owner, true);
        PinnedTopComposeOwner.wrapLeading(original, unmatched);
        expect(find.invoke(null, tags, unmatched) == null, "a destroyed activity owner emitted a binding");
        System.out.println("TopLeadingActionTest passed (6 actual owner registry assertions).");
    }

    private static void expect(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
}
JAVA
mapfile -d '' -t source_files < <(find navigation/src/main/java navigation/src/android/java -name '*.java' -print0)
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:all,-options -Werror \
    -classpath "$android_jar" -d "$fixture/classes" "${source_files[@]}"
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:all,-options -Werror \
    -classpath "$fixture/classes:$android_jar" -d "$fixture/classes" \
    "$fixture/android/os/Looper.java" "$fixture/android/os/Handler.java" "$fixture/TopLeadingActionTest.java"
java -ea -cp "$fixture/classes:$android_jar" TopLeadingActionTest
