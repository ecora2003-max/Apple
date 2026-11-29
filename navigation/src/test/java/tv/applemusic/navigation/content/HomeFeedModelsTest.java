package tv.applemusic.navigation.content;

public final class HomeFeedModelsTest {
    private static final String C = HomeFeedModels.CONTROLLER;
    private static final String A = "com.apple.android.music.";

    public static void main(String[] args) {
        assert HomeFeedModels.shelf(C + "$W") == HomeFeedModels.Shelf.STANDARD;
        assert HomeFeedModels.shelf(C + "$n") == HomeFeedModels.Shelf.CIRCLE;
        assert HomeFeedModels.shelf(C + "$F") == HomeFeedModels.Shelf.POWER;
        assert HomeFeedModels.shelf(C + "$M") == null; // Different native action groups.
        assert HomeFeedModels.cardAction(HomeFeedModels.Shelf.CIRCLE, A + "v1", C + "$m") == 0x7f0a0a83;
        assert HomeFeedModels.cardAction(HomeFeedModels.Shelf.CIRCLE, A + "v1", C + "$Q") == 0;
        assert HomeFeedModels.cardAction(HomeFeedModels.Shelf.STANDARD, A + "v1", C + "$m") == 0;
        assert HomeFeedModels.cardAction(HomeFeedModels.Shelf.STANDARD, A + "w1", C + "$Q") == 0x7f0a0a84;
        assert HomeFeedModels.cardAction(HomeFeedModels.Shelf.STANDARD, A + "y1", C + "$N") == 0x7f0a0a85;
        assert HomeFeedModels.cardAction(HomeFeedModels.Shelf.POWER, A + "M0", C + "$y") == 0x7f0a01c3;
        assert HomeFeedModels.cardAction(HomeFeedModels.Shelf.POWER, A + "N0", C + "$C") == 0x7f0a01c3;
        assert HomeFeedModels.cardAction(HomeFeedModels.Shelf.POWER, A + "M0", C + "$C") == 0;
        assert HomeFeedModels.cardAction(HomeFeedModels.Shelf.POWER, A + "M0", null) == 0;
        assert HomeFeedModels.hero(C + "$Z", C + "$X");
        assert !HomeFeedModels.hero(C + "$Z", null);
        assert !HomeFeedModels.hero(A + "r1", C + "$X");
        System.out.println("HomeFeedModelsTest passed (16 pinned model/callback assertions)");
    }
}
