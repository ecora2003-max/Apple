package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.RIGHT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;

import java.util.Arrays;
import java.util.Collections;

import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;

public final class LibraryListLayoutTest {
    public static void main(String[] args) {
        projectsNativeMatricesWithSections();
        includesOnlyNativeMediaAtTheirTrueAdapterIndices();
        usesDeclaredSpansAndRtl();
        preservesIdentityAcrossDifferentHeaderAndMediaOrder();
        rejectsContradictoryNativeSectionMetadata();
        System.out.println("LibraryListLayoutTest: 5 native section, layout and stable-ID scenarios passed");
    }

    private static void projectsNativeMatricesWithSections() {
        LibraryListLayout.NativeOrder nativeOrder = new LibraryListLayout.NativeOrder(10, 4, 1,
                Arrays.asList(3, 7), true);
        assert nativeOrder.featuredIndex == 2;
        long[] ids = nativeOrder.place(new long[]{11, 12, 13, 14}, 15, 10);
        assert Arrays.equals(ids, new long[]{0, 0, 15, 0, 0, 11, 12, 0, 13, 14});
    }

    private static void includesOnlyNativeMediaAtTheirTrueAdapterIndices() {
        LibraryListLayout list = layout(new long[]{0, 41, 42, 0, 43}, new int[]{1, 1, 1, 1, 1},
                1, false, -1);
        assert list.byIndex.size() == 3;
        assert list.top.equals(Collections.singletonList(list.byIndex.get(1).key));
        assert list.slots.get(list.byIndex.get(4).key).index == 4;
        assert move(list, 1, UP) == null;
        assert move(list, 2, DOWN).equals(list.byIndex.get(4).key);
        assert move(list, 4, DOWN) == null;
    }

    private static void usesDeclaredSpansAndRtl() {
        long[] ids = {0, 21, 22, 0, 31, 32, 33};
        int[] spans = {4, 2, 1, 4, 1, 2, 1};
        LibraryListLayout ltr = layout(ids, spans, 4, false, -1);
        assert ltr.top.size() == 2;
        assert move(ltr, 1, RIGHT).equals(ltr.byIndex.get(2).key);
        assert move(ltr, 2, DOWN).equals(ltr.byIndex.get(5).key)
                : "Logical nearest column ties use the lower column";
        LibraryListLayout rtl = layout(ids, spans, 4, true, -1);
        assert move(rtl, 1, LEFT).equals(rtl.byIndex.get(2).key);
        assert move(rtl, 1, RIGHT) == null;
    }

    private static void preservesIdentityAcrossDifferentHeaderAndMediaOrder() {
        LibraryListLayout old = layout(new long[]{0, 51, 0, 51, 52}, new int[]{1, 1, 1, 1, 1},
                1, false, 1);
        LibraryListLayout updated = layout(new long[]{0, 0, 52, 51, 0, 51}, new int[]{1, 1, 1, 1, 1, 1},
                1, false, 3);
        assert !old.byIndex.get(1).key.equals(old.byIndex.get(3).key);
        assert updated.graph.restore(old.graph.cursor(old.byIndex.get(3).key), group -> null)
                .key.equals(updated.byIndex.get(5).key);
    }

    private static void rejectsContradictoryNativeSectionMetadata() {
        try {
            new LibraryListLayout.NativeOrder(4, 2, 1, Collections.singletonList(0), false);
            throw new AssertionError("Duplicate native prefix/section model position accepted");
        } catch (IllegalArgumentException expected) {
            assert expected.getMessage().contains("section");
        }
    }

    private static LibraryListLayout layout(long[] ids, int[] spans, int columns, boolean rtl, int featured) {
        return new LibraryListLayout("fixture-library-list", ids, spans, columns, rtl, featured);
    }

    private static Key move(LibraryListLayout layout, int index, Direction direction) {
        tv.applemusic.navigation.NavigationGraph.Destination result =
                layout.graph.move(layout.byIndex.get(index).key, direction, false, group -> null);
        return result == null ? null : result.node.key;
    }
}
