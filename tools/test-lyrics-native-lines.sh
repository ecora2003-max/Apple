#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
fixture="$(mktemp -d)"
trap 'rm -rf -- "$fixture"' EXIT
cd "$fixture"
mkdir -p android/view androidx/recyclerview/widget com/apple/android/music/player tv/applemusic/navigation/player classes

# Double the pinned Android/original API only. Exercise the production model and holder reader.
cat > android/view/View.java <<'JAVA'
package android.view;
public class View {
    public ViewGroup parent;
    public Object tag;
    public boolean attached = true;
    public ViewGroup getParent() { return parent; }
    public Object getTag(int key) { return key == 0x7f0a0735 ? tag : null; }
    public boolean isAttachedToWindow() { return attached; }
}
JAVA
cat > android/view/ViewGroup.java <<'JAVA'
package android.view;
public class ViewGroup extends View {}
JAVA
cat > androidx/recyclerview/widget/RecyclerView.java <<'JAVA'
package androidx.recyclerview.widget;
import android.view.View;
import android.view.ViewGroup;
public class RecyclerView extends ViewGroup {
    public static abstract class f {
        public abstract int d();
        public abstract int f(int index);
        public abstract long e(int index);
    }
    public static class D {
        public long e;
        public int index;
        public int b() { return index; }
    }
    public f adapter;
    public D holder;
    public f getAdapter() { return adapter; }
    public D N(View view) { return view.getParent() == this ? holder : null; }
    public int computeVerticalScrollOffset() { return 0; }
    public int computeVerticalScrollRange() { return 0; }
    public int computeVerticalScrollExtent() { return 0; }
}
JAVA
cat > com/apple/android/music/player/g1.java <<'JAVA'
package com.apple.android.music.player;
import androidx.recyclerview.widget.RecyclerView;
public abstract class g1 extends RecyclerView.f {
    public Object songInfo = new Object();
    public int[] types;
    public long[] ids = {100, 300, 200, 900, 200};
    protected g1(int lineType) { types = new int[] {1, lineType, lineType, lineType, lineType}; }
    public Object z() { return songInfo; }
    public int d() { return ids.length; }
    public int f(int index) { return types[index]; }
    public long e(int index) { return ids[index]; }
}
JAVA
for adapter in S0 x; do
    line_type=0
    if [[ "$adapter" = x ]]; then line_type=3; fi
    cat > "com/apple/android/music/player/$adapter.java" <<JAVA
package com.apple.android.music.player;
public final class $adapter extends g1 {
    public $adapter() { super($line_type); }
}
JAVA
done
cat > tv/applemusic/navigation/player/LyricsNativeLinesFixture.java <<'JAVA'
package tv.applemusic.navigation.player;
import android.view.View;
import androidx.recyclerview.widget.RecyclerView;
import com.apple.android.music.player.g1;
public final class LyricsNativeLinesFixture {
    public static final class Fragment {
        public Object c = new Object();
        public boolean T0;
        public int G0 = -1;
        public g1 n0;
    }
    public static void main(String[] args) throws Exception {
        check(new com.apple.android.music.player.S0());
        check(new com.apple.android.music.player.x());
        System.out.println("Lyrics native line identity passed for both timed adapter fixtures.");
    }
    private static void check(g1 adapter) throws Exception {
        RecyclerView list = new RecyclerView();
        Fragment fragment = new Fragment();
        fragment.n0 = adapter;
        list.adapter = adapter;
        LyricsNativeLines lines = new LyricsNativeLines(list, fragment);
        assert lines.refresh();
        assert lines.currentLineId() == null;
        fragment.G0 = 0;
        assert lines.currentLineId() == null; // Non-verse.
        fragment.G0 = 2;
        assert lines.currentLineId() == null; // Duplicate model identity.
        fragment.G0 = 3;
        assert lines.currentLineId() == 900L;
        View row = new View();
        row.parent = list;
        list.holder = new RecyclerView.D();
        row.tag = list.holder;
        list.holder.index = 1;
        list.holder.e = 300;
        assert lines.boundIndex(row) == 1;
        assert lines.currentLineId() == 900L; // Manual focus never updates playback.
        list.holder.index = 3;
        assert lines.boundIndex(row) == -1; // Old stable ID on a re-positioned holder.
        list.holder.e = 900;
        assert lines.boundIndex(row) == 3;
        adapter.ids[3] = 123;
        assert lines.boundIndex(row) == -1 && lines.currentLineId() == null;
        adapter.ids[3] = 900;
        adapter.types[3] = 1;
        assert lines.boundIndex(row) == -1 && lines.currentLineId() == null;
        adapter.types[3] = adapter.types[1];
        row.tag = new Object();
        assert lines.boundIndex(row) == -1;
        row.tag = list.holder;
        row.attached = false;
        assert lines.boundIndex(row) == -1;
        row.attached = true;
        fragment.n0 = null;
        assert lines.currentLineId() == null;
        fragment.n0 = adapter;
        list.adapter = null;
        assert !lines.isCurrent() && lines.currentLineId() == null;
        list.adapter = adapter;
        adapter.songInfo = new Object();
        assert !lines.isCurrent() && lines.currentLineId() == null;
        assert lines.refresh();
        fragment.c = new Object();
        assert !lines.isCurrent() && lines.currentLineId() == null;
        long oldSong = lines.generation();
        assert lines.refresh() && lines.generation() != oldSong;
        assert !fragment.T0 && fragment.G0 == 3;
        lines.resumeFollowing();
        assert fragment.T0 && fragment.G0 == 3; // Original follow flag only.
    }
}
JAVA
mapfile -d '' -t sources < <(find . -name '*.java' -print0)
java -m jdk.compiler/com.sun.tools.javac.Main -source 8 -target 8 -Xlint:all,-options -Werror -d classes \
    "${sources[@]}" "$root/navigation/src/android/java/tv/applemusic/navigation/player/LyricsNativeLines.java"
java -ea -cp classes tv.applemusic.navigation.player.LyricsNativeLinesFixture
