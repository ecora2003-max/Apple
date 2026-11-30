package tv.applemusic.navigation.visual;

public final class LinkedTextPillTest {
    public static void main(String[] args) {
        LinkedTextPill.Bounds title = LinkedTextPill.measure(149, 50, 1.5f, true);
        if (title == null || title.left != -9 || title.top != -9 || title.right != 158
                || title.bottom != 39 || title.radius != 24) throw new AssertionError("Inline chevron/title bounds");
        LinkedTextPill.Bounds artist = LinkedTextPill.measure(90, 30, 1.5f, false);
        if (artist.bottom != title.bottom || artist.top != title.top || artist.radius != title.radius) {
            throw new AssertionError("Unequal text padding");
        }
        if (LinkedTextPill.measure(100, 19, 1.5f, true) != null) throw new AssertionError("Missing title content");
        System.out.println("Linked text geometry passed (intrinsic title, spacer, density, standalone link).");
    }
}
