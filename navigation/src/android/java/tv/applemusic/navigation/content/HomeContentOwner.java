package tv.applemusic.navigation.content;

import android.util.Log;
import android.view.View;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.visual.FocusStyle;

/** Listen Now's subscribed standard recommendation shelves in native Epoxy order. */
public final class HomeContentOwner {
    private static final String TAG = "TVHomeContent";
    private static final String CONTROLLER = "com.apple.android.music.listennow.ListenNowEpoxyController";
    private static final String STANDARD_SHELF = CONTROLLER + "$W";
    private static final String TITLE_MODEL = "com.apple.android.music.G0";
    private static final String STANDARD_CARD_A = "com.apple.android.music.w1";
    private static final String STANDARD_CARD_B = "com.apple.android.music.y1";
    private static final int TITLE = 0x7f0a0651;
    private static final int CARD_A = 0x7f0a0a84;
    private static final int CARD_B = 0x7f0a0a85;
    private static final int STANDARD_SHELF_GAP = 0x7f070205;
    private static final Map<Object, PinnedEpoxyPage> OWNERS = new IdentityHashMap<>();

    private HomeContentOwner() {}

    public static void controllerAssigned(Object fragment, View recycler, Object controller) {
        detach(fragment);
        if (fragment == null || recycler == null || controller == null
                || !CONTROLLER.equals(controller.getClass().getName())) return;
        try {
            Object adapter = controller.getClass().getMethod("getAdapter").invoke(controller);
            PinnedEpoxyPage page = PinnedEpoxyPage.attach(fragment, recycler, controller, adapter,
                    "home", false, STANDARD_SHELF_GAP, HomeContentOwner::build);
            if (page != null) OWNERS.put(fragment, page);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(TAG, "Pinned Home controller unavailable", failure);
        }
    }

    public static void detach(Object fragment) {
        PinnedEpoxyPage previous = OWNERS.remove(fragment);
        if (previous != null) {
            try { previous.close(); }
            catch (RuntimeException failure) { Log.w(TAG, "Could not release Home controller", failure); }
        }
    }

    private static Map<Key, ContentSections.Positioning> build(PinnedEpoxyPage.Model model,
            NavigationGraph.Builder graph) throws ReflectiveOperationException {
        List<ContentSections.Block> blocks = new ArrayList<>();
        for (int index = 0; index < model.rows.size(); index++) {
            Object item = model.rows.get(index);
            if (!STANDARD_SHELF.equals(item.getClass().getName())) continue;
            String recommendation = (String) model.property(item, "H");
            if (recommendation == null || recommendation.isEmpty()
                    || model.id(item) != model.hash("recommendation:" + recommendation + ":carousel")) continue;
            String section = "recommendation:" + recommendation;
            int titleIndex = associatedTitle(model, index, recommendation);
            Node title = titleIndex >= 0 && model.property(model.rows.get(titleIndex), "H") != null
                    ? model.row(section + "/title", "open", titleIndex, TITLE, FocusStyle.Role.LINK) : null;
            List<Node> cards = new ArrayList<>();
            List<?> nativeCards = (List<?>) model.property(item, "W");
            if (nativeCards == null) continue;
            for (int column = 0; column < nativeCards.size(); column++) {
                Object card = nativeCards.get(column);
                int resource = cardResource(model, card);
                if (resource != 0) cards.add(model.card(section + "/cards", Long.toString(model.id(card)),
                        index, column, card, resource));
            }
            if (title == null && cards.isEmpty()) continue;
            model.visualUnit(section, titleIndex, index, STANDARD_SHELF_GAP);
            blocks.add(ContentSections.Block.shelf(section, title, NavigationGraph.Layout.HORIZONTAL, cards));
        }
        return MainContentNavigation.registerFeed(graph, model.name + "/main", null,
                blocks, null, null).positions;
    }

    private static int associatedTitle(PinnedEpoxyPage.Model model, int listIndex, String recommendation)
            throws ReflectiveOperationException {
        if (listIndex == 0) return -1;
        Object previous = model.rows.get(listIndex - 1);
        long expected = model.hash("recommendation:" + recommendation + ":title");
        return TITLE_MODEL.equals(previous.getClass().getName()) && model.id(previous) == expected ? listIndex - 1 : -1;
    }

    private static int cardResource(PinnedEpoxyPage.Model model, Object card) throws ReflectiveOperationException {
        String type = card.getClass().getName();
        if (!STANDARD_CARD_A.equals(type) && !STANDARD_CARD_B.equals(type)) return 0;
        Object originalBind = model.property(card, "k");
        if (originalBind == null) return 0;
        if (STANDARD_CARD_A.equals(type) && (CONTROLLER + "$Q").equals(originalBind.getClass().getName())) return CARD_A;
        if (STANDARD_CARD_B.equals(type) && (CONTROLLER + "$N").equals(originalBind.getClass().getName())) return CARD_B;
        return 0;
    }
}
