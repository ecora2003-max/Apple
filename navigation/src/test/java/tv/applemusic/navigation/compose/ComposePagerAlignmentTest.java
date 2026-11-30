package tv.applemusic.navigation.compose;

import java.util.ArrayList;
import java.util.List;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;

public final class ComposePagerAlignmentTest {
    public static void main(String[] args) throws ReflectiveOperationException {
        checkRail(3, 360);
        checkRail(4, 390);
        checkRail(15, 360);
        FakePager pager = new FakePager(12, 350);
        ComposePagerAlignment position = new ComposePagerAlignment(pager, Page.class);
        position.materialize(9);
        check(pager.snaps == 1 && pager.offset == 850);
        position.materialize(11);
        check(position.measuresBoth(9, 11));
        check(!position.measuresBoth(7, 11));
        String layout = position.measuredLayout(0);
        check(layout != null && !layout.equals(position.measuredLayout(1)));
        check(!layout.equals(new ComposePagerAlignment(new FakePager(12, 500), Page.class).measuredLayout(0)));
        position.align(11);
        check(pager.snaps == 1 && pager.offset == 850);
        position.align(8);
        check(pager.offset == 800);
        position.materialize(-1);
        position.align(12);
        check(pager.snaps == 1 && pager.offset == 800);
        System.out.println("Pager end fixtures passed (3/4/15 cards, stable focus, native bounds and one realization).");
    }

    private static void checkRail(int count, int width) throws ReflectiveOperationException {
        FakePager pager = new FakePager(count, width);
        ComposePagerAlignment position = new ComposePagerAlignment(pager, Page.class);
        List<Node> cards = new ArrayList<>();
        for (int i = 0; i < count; i++) cards.add(new Node(new Key("row", "id-" + i), "card", true));
        NavigationGraph graph = new NavigationGraph.Builder("album", "related")
                .group("row", NavigationGraph.Layout.HORIZONTAL, cards, cards.get(0).key)
                .entryGroup("row").build();
        Key focused = graph.entry(group -> null).key;
        for (int i = 1; i < count; i++) {
            focused = graph.move(focused, Direction.RIGHT, false, group -> null).node.key;
            check(focused.equals(cards.get(i).key));
            boolean stopped = pager.offset == pager.maximum;
            int calls = pager.scrollCalls;
            position.materialize(i);
            position.align(i);
            check(pager.offset == Math.min(i * 100, pager.maximum));
            if (stopped) check(pager.scrollCalls == calls);
        }
        check(pager.snaps == 0);
        for (int i = 0; i < 3; i++) check(graph.move(focused, Direction.RIGHT, false, group -> null) == null);
        for (int i = count - 2; i >= 0; i--) {
            focused = graph.move(focused, Direction.LEFT, false, group -> null).node.key;
            position.align(i);
            check(focused.equals(cards.get(i).key) && pager.offset == Math.min(i * 100, pager.maximum));
        }
        check(pager.snaps == 0);
    }

    private static void check(boolean success) {
        if (!success) throw new AssertionError("Unexpected pager focus or position");
    }

    public interface Page { int getIndex(); }
    public interface Layout {
        List<Page> i();
        long c();
        default int d() { return 0; }
        default int f() { return 0; }
        default int h() { return 100; }
        default int k() { return 0; }
        default boolean b() { return false; }
    }

    /** Test double with the pinned public pager descriptors and a finite physical scrolling range. */
    public static final class FakePager {
        final int count, width, maximum;
        float offset;
        int snaps, scrollCalls;

        FakePager(int count, int width) {
            this.count = count;
            this.width = width;
            maximum = Math.max(0, 100 * count - width);
        }

        public int o() { return count; }
        public int l() { return Math.round(offset / 100); }
        public float m() { return offset / 100 - l(); }
        public int q() { return 100; }
        public boolean d() { return offset < maximum; }
        public boolean c() { return offset > 0; }
        public float e(float delta) {
            scrollCalls++;
            float previous = offset;
            offset = Math.max(0, Math.min(maximum, previous + delta));
            return offset - previous;
        }
        public void v(float fraction, int page, boolean force) {
            if (!force || fraction != 0) throw new AssertionError("Wrong native realization arguments");
            snaps++;
            offset = Math.min(maximum, 100 * page);
        }
        public Layout n() {
            return new Layout() {
                @Override public long c() { return ((long) width << 32) | 90; }
                @Override public List<Page> i() {
                    List<Page> pages = new ArrayList<>();
                    for (int i = (int) offset / 100; i < count && i * 100 < offset + width; i++) {
                        final int index = i;
                        pages.add(() -> index);
                    }
                    return pages;
                }
            };
        }
    }
}
