package tv.applemusic.navigation.content;

/** Version-pinned native ListenNow model/callback pairs. No visible-view target selection. */
final class HomeFeedModels {
    static final String CONTROLLER = "com.apple.android.music.listennow.ListenNowEpoxyController";
    private static final String APP = "com.apple.android.music.";
    static final String OFFERS_CONTROLLER = APP + "listennow.ListenNowUnsubscribedEpoxyController";
    static final String OFFER_MODEL = APP + "H1";
    static final String OFFER_BINDING = APP + "listennow.W";
    static final String OFFER_HEADER_BINDING = APP + "listennow.V";
    static final int OFFER_ARTWORK = 0x7f0a0b2e;
    static final int PROFILE_BADGE = 0x7f0a0b39;
    static final int PROFILE_MONOGRAM = 0x7f0a0b3b;
    static final String TITLE_MODEL = APP + "G0";
    static final String TITLE_BINDING = "ka.b";
    static final String HEADER_MODEL = APP + "x0";
    static final String HEADER_STATIC_BINDING = APP + "listennow.c";
    static final String HEADER_PROFILE_BINDING = CONTROLLER + "$t";
    static final String HEADER_VISIBILITY = APP + "listennow.g";
    static final int HERO_ACTION = 0x7f0a01c3;

    enum Shelf { STANDARD, CIRCLE, POWER }

    private HomeFeedModels() {}

    static Shelf shelf(String type) {
        if ((CONTROLLER + "$W").equals(type)) return Shelf.STANDARD;
        if ((CONTROLLER + "$n").equals(type)) return Shelf.CIRCLE;
        if ((CONTROLLER + "$F").equals(type)) return Shelf.POWER;
        return null;
    }

    static boolean hero(String type, String callback) {
        return (CONTROLLER + "$Z").equals(type) && (CONTROLLER + "$X").equals(callback);
    }

    static int cardAction(Shelf shelf, String type, String callback) {
        if (shelf == Shelf.STANDARD) {
            if (pair(type, callback, "w1", "$Q")) return 0x7f0a0a84;
            if (pair(type, callback, "y1", "$N")) return 0x7f0a0a85;
        } else if (shelf == Shelf.CIRCLE) {
            if (pair(type, callback, "v1", "$m")) return 0x7f0a0a83;
        } else if (shelf == Shelf.POWER) {
            if (pair(type, callback, "M0", "$y") || pair(type, callback, "N0", "$C")) {
                return 0x7f0a01c3;
            }
        }
        return 0;
    }

    private static boolean pair(String type, String callback, String model, String binding) {
        return (APP + model).equals(type) && (CONTROLLER + binding).equals(callback);
    }
}
