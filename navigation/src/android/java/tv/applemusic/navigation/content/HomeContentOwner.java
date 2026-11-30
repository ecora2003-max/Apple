package tv.applemusic.navigation.content;

import android.util.Log;
import android.view.View;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.visual.FocusStyle;

/** Listen Now's subscribed recommendation shelves and hero actions in native Epoxy order. */
public final class HomeContentOwner {
    private static final String TAG = "TVHomeContent";
    private static final String CONTROLLER = HomeFeedModels.CONTROLLER;
    private static final int TITLE = 0x7f0a0651;
    private static final int STANDARD_SHELF_GAP = 0x7f070205;
    private static final Map<Object, PinnedEpoxyPage> OWNERS = new IdentityHashMap<>();
    private static final Set<String> REPORTED = new HashSet<>();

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
        List<List<Node>> nativeRows = new ArrayList<>(Collections.nCopies(model.rows.size(), null));
        for (int index = 0; index < model.rows.size(); index++) {
            Object item = model.rows.get(index);
            String type = className(item);
            if (HomeFeedModels.TITLE_MODEL.equals(type)) {
                if (staticTitle(model, item)) nativeRows.set(index, Collections.emptyList());
                continue;
            }
            if (HomeFeedModels.HEADER_MODEL.equals(type)) {
                if (staticHeader(model, item)) nativeRows.set(index, Collections.emptyList());
                continue;
            }
            if ((CONTROLLER + "$Z").equals(type)) {
                Object callback = model.property(item, "k");
                if (HomeFeedModels.hero(type, className(callback))) {
                    String id = Long.toString(model.id(item));
                    Node hero = model.row("hero/" + id, "open", index,
                            HomeFeedModels.HERO_ACTION, FocusStyle.Role.MEDIA);
                    model.nativeCombinedOk(hero);
                    nativeRows.set(index, Collections.singletonList(hero));
                    blocks.add(ContentSections.Block.content(NavigationGraph.Layout.EXPLICIT,
                            Collections.singletonList(hero)));
                }
                continue;
            }
            HomeFeedModels.Shelf shelf = HomeFeedModels.shelf(type);
            if (shelf == null) continue;
            String recommendation = (String) model.property(item, "H");
            if (recommendation == null || recommendation.isEmpty()
                    || model.id(item) != model.hash("recommendation:" + recommendation + ":carousel")) continue;
            String section = "recommendation:" + recommendation;
            int titleIndex = associatedTitle(model, index, recommendation);
            Node title = titleIndex >= 0 && model.property(model.rows.get(titleIndex), "H") != null
                    ? model.row(section + "/title", "open", titleIndex, TITLE, FocusStyle.Role.LINK) : null;
            if (title != null) nativeRows.set(titleIndex, Collections.singletonList(title));
            List<Node> cards = new ArrayList<>();
            List<List<Node>> nativeCardSlots = new ArrayList<>();
            List<?> nativeCards = (List<?>) model.property(item, "W");
            int cardCount = nativeCards == null ? 0 : nativeCards.size();
            for (int column = 0; column < cardCount; column++) {
                Object card = nativeCards.get(column);
                int resource = cardResource(model, shelf, card);
                if (resource != 0) {
                    Node node = model.card(section + "/cards", Long.toString(model.id(card)),
                            index, column, card, resource);
                    model.nativeCombinedOk(node);
                    cards.add(node);
                    nativeCardSlots.add(Collections.singletonList(node));
                } else {
                    reportUnsupported("card", card);
                    nativeCardSlots.add(null);
                }
            }
            if (!cards.isEmpty() || nativeCards != null && nativeCards.isEmpty()) nativeRows.set(index, cards);
            HomeModelBoundaries.stopAtGaps(nativeCardSlots, Direction.LEFT, Direction.RIGHT,
                    (key, direction) -> model.stopAt(graph, key, direction));
            if (title == null && cards.isEmpty()) continue;
            model.visualUnit(section, titleIndex, index, STANDARD_SHELF_GAP);
            blocks.add(ContentSections.Block.shelf(section, title, NavigationGraph.Layout.HORIZONTAL, cards));
        }
        for (int index = 0; index < nativeRows.size(); index++) {
            if (nativeRows.get(index) == null) reportUnsupported("row", model.rows.get(index));
        }
        HomeModelBoundaries.stopAtGaps(nativeRows, Direction.UP, Direction.DOWN,
                (key, direction) -> model.stopAt(graph, key, direction));
        return MainContentNavigation.registerFeed(graph, model.name + "/main", null,
                blocks, null, null).positions;
    }

    private static int associatedTitle(PinnedEpoxyPage.Model model, int listIndex, String recommendation)
            throws ReflectiveOperationException {
        if (listIndex == 0) return -1;
        Object previous = model.rows.get(listIndex - 1);
        long expected = model.hash("recommendation:" + recommendation + ":title");
        return HomeFeedModels.TITLE_MODEL.equals(className(previous)) && model.id(previous) == expected
                ? listIndex - 1 : -1;
    }

    private static boolean staticTitle(PinnedEpoxyPage.Model model, Object title)
            throws ReflectiveOperationException {
        if (model.property(title, "H") != null) return false;
        Object binding = model.property(title, "k");
        return binding == null || HomeFeedModels.TITLE_BINDING.equals(className(binding))
                && Boolean.FALSE.equals(model.property(binding, "c"));
    }

    private static boolean staticHeader(PinnedEpoxyPage.Model model, Object header)
            throws ReflectiveOperationException {
        Object visibility = model.property(header, "l");
        if (!HomeFeedModels.HEADER_VISIBILITY.equals(className(visibility))
                || !Integer.valueOf(0).equals(model.property(visibility, "a"))) return false;
        Object binding = model.property(header, "k");
        String type = className(binding);
        return HomeFeedModels.HEADER_STATIC_BINDING.equals(type)
                || HomeFeedModels.HEADER_PROFILE_BINDING.equals(type) && model.property(binding, "b") == null;
    }

    private static void reportUnsupported(String slot, Object model) {
        String type = model == null ? "<null>" : model.getClass().getName();
        if (REPORTED.add(type)) Log.w(TAG, "D03 unsupported Home " + slot + " model " + type);
    }

    private static int cardResource(PinnedEpoxyPage.Model model, HomeFeedModels.Shelf shelf,
            Object card) throws ReflectiveOperationException {
        if (card == null) return 0;
        String type = card.getClass().getName();
        // Do not reflect an unrelated model. Only the pinned supported card types expose
        // the verified original on-bind callback field.
        if (!("com.apple.android.music.w1".equals(type) || "com.apple.android.music.y1".equals(type)
                || "com.apple.android.music.v1".equals(type) || "com.apple.android.music.M0".equals(type)
                || "com.apple.android.music.N0".equals(type))) return 0;
        return HomeFeedModels.cardAction(shelf, type, className(model.property(card, "k")));
    }

    private static String className(Object value) {
        return value == null ? null : value.getClass().getName();
    }
}
