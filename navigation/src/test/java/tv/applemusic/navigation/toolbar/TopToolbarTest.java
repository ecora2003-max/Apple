package tv.applemusic.navigation.toolbar;

import static tv.applemusic.navigation.toolbar.TopToolbar.ActionRole.BACK;
import static tv.applemusic.navigation.toolbar.TopToolbar.ActionRole.GLOBAL_SEARCH;
import static tv.applemusic.navigation.toolbar.TopToolbar.ActionRole.LEADING;
import static tv.applemusic.navigation.toolbar.TopToolbar.ActionRole.OVERFLOW_TRIGGER;
import static tv.applemusic.navigation.toolbar.TopToolbar.ActionRole.TRAILING;
import static tv.applemusic.navigation.toolbar.TopToolbar.DownBehavior.RESTORE_CONTENT;
import static tv.applemusic.navigation.toolbar.TopToolbar.DownBehavior.SEARCH_FIELD;
import static tv.applemusic.navigation.toolbar.TopToolbar.Surface.CONTENT;
import static tv.applemusic.navigation.toolbar.TopToolbar.Surface.EXTERNAL;
import static tv.applemusic.navigation.toolbar.TopToolbar.Surface.LOCAL_TOOLBAR;
import static tv.applemusic.navigation.toolbar.TopToolbar.Surface.MODAL;
import static tv.applemusic.navigation.toolbar.TopToolbar.Surface.OVERFLOW_MENU;
import static tv.applemusic.navigation.toolbar.TopToolbar.Surface.SHARED_TOOLBAR;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import tv.applemusic.navigation.toolbar.TopToolbar.Action;
import tv.applemusic.navigation.toolbar.TopToolbar.ActionRole;
import tv.applemusic.navigation.toolbar.TopToolbar.Control;
import tv.applemusic.navigation.toolbar.TopToolbar.Placement;
import tv.applemusic.navigation.toolbar.TopToolbar.Surface;
import tv.applemusic.navigation.toolbar.TopToolbar.Tab;

/** Tests the toolbar model with declared native-control fixtures. */
public final class TopToolbarTest {
    public static void main(String[] args) {
        defaultPageOrders();
        detailActionsShareOneRow();
        conditionalActionsUseActualBindings();
        layoutAcceptsNativeOverflowResolution();
        modelChangesLeaveOnlyCurrentTargets();
        downRespectsNativeScopesAndSearchHeader();
        ambiguousNativeBindingsFail();
        System.out.println("TopToolbarTest passed (7 model scenarios)");
    }

    private static void defaultPageOrders() {
        Action overflow = action("action_overflow", OVERFLOW_TRIGGER);
        for (Tab tab : new Tab[] {Tab.HOME, Tab.NEW, Tab.RADIO, Tab.SEARCH}) {
            TopToolbar toolbar = toolbar(tab, overflow);
            equal(Arrays.asList("menu", "home", "new", "radio", "library", "search", "action_overflow"),
                    toolbar.focusOrder());
            equal(Optional.of(tabs().get(tab).id), toolbar.entryId());
            equal(Optional.of(RESTORE_CONTENT), toolbar.downBehavior("action_overflow", true));
            equal(Arrays.asList("action_overflow"), new ArrayList<>(toolbar.place(0, 1000, 16, 300, 44, 5)
                    .get().bubbleCenters.keySet()));
        }
        TopToolbar library = toolbar(Tab.LIBRARY, overflow, action("new_playlist", TRAILING));
        equal(Arrays.asList("menu", "home", "new", "radio", "library", "search", "new_playlist",
                "action_overflow"), library.focusOrder());
        equal(Optional.of("library"), library.entryId());
        equal(Optional.of(RESTORE_CONTENT), library.downBehavior("new_playlist", false));
    }

    private static void detailActionsShareOneRow() {
        TopToolbar toolbar = toolbar(Tab.LIBRARY, action("btn_back", BACK),
                action("native_close", LEADING), action("share_menu_item", TRAILING),
                action("action_more", OVERFLOW_TRIGGER), action("open_in_classical", TRAILING));
        equal(Arrays.asList("native_close", "btn_back", "menu", "home", "new", "radio", "library",
                "search", "share_menu_item", "open_in_classical", "action_more"), toolbar.focusOrder());
        equal(Optional.of("library"), toolbar.entryId());
        for (String id : Arrays.asList("btn_back", "native_close", "share_menu_item", "open_in_classical",
                "action_more")) {
            equal(Optional.of(RESTORE_CONTENT), toolbar.downBehavior(id, true));
        }

        Placement placement = toolbar.place(20, 980, 70, 420, 64, 12).get();
        equal(290d, placement.mainLeft);
        equal(710d, placement.mainRight);
        equal(70d, placement.centerY);
        equal(64d, placement.diameter);
        equal(170d, placement.bubbleCenters.get("native_close"));
        equal(246d, placement.bubbleCenters.get("btn_back"));
        equal(754d, placement.bubbleCenters.get("share_menu_item"));
        equal(830d, placement.bubbleCenters.get("open_in_classical"));
        equal(906d, placement.bubbleCenters.get("action_more"));
    }

    private static void conditionalActionsUseActualBindings() {
        Action favorite = action("favorite_artist_item", TRAILING);
        TopToolbar toolbar = toolbar(Tab.RADIO, action("action_search", GLOBAL_SEARCH), favorite,
                favorite, action("action_more", OVERFLOW_TRIGGER),
                new Action(new Control("active_downloads_menu_item", false, true, true), TRAILING,
                        SHARED_TOOLBAR),
                new Action(new Control("share_artist_item", true, false, true), TRAILING, SHARED_TOOLBAR),
                new Action(new Control("app_bar_profile", true, true, false), TRAILING, SHARED_TOOLBAR),
                new Action(control("menu_item_playlist_edit"), TRAILING, OVERFLOW_MENU),
                new Action(control("artist_headerbutton_play"), TRAILING, CONTENT));
        equal(Arrays.asList("menu", "home", "new", "radio", "library", "search", "favorite_artist_item",
                "action_more"), toolbar.focusOrder());
        // The native layout still displays the disabled share and non-focusable profile controls.
        equal(Arrays.asList("favorite_artist_item", "share_artist_item", "app_bar_profile", "action_more"),
                new ArrayList<>(toolbar.place(0, 1000, 40, 400, 44, 6).get().bubbleCenters.keySet()));
        equal(Optional.empty(), toolbar.downBehavior("share_artist_item", false));

        Map<Tab, Control> missingSearch = tabs();
        missingSearch.remove(Tab.SEARCH);
        TopToolbar withoutCenterSearch = TopToolbar.shared(SHARED_TOOLBAR, Tab.RADIO, control("menu"),
                missingSearch, Arrays.asList(action("action_search", GLOBAL_SEARCH))).get();
        equal(Arrays.asList("menu", "home", "new", "radio", "library", "action_search"),
                withoutCenterSearch.focusOrder());
        equal(Optional.of(RESTORE_CONTENT), withoutCenterSearch.downBehavior("action_search", true));
    }

    private static void layoutAcceptsNativeOverflowResolution() {
        Action back = action("btn_back", BACK);
        Action share = action("share_menu_item", TRAILING);
        Action overflow = action("action_more", OVERFLOW_TRIGGER);
        TopToolbar original = toolbar(Tab.HOME, back, share, overflow);
        equal(Optional.empty(), original.place(0, 471, 23, 200, 56, 12));
        Placement atBoundary = original.place(0, 472, 23, 200, 56, 12).get();
        equal(236d, (atBoundary.mainLeft + atBoundary.mainRight) / 2);
        equal(472d, atBoundary.bubbleCenters.get("action_more") + atBoundary.diameter / 2);

        Placement responsive = original.place(0, 410, 21, 200, 42, 8).get();
        equal(205d, (responsive.mainLeft + responsive.mainRight) / 2);

        Action nativeOverflowItem = new Action(share.control, share.role, OVERFLOW_MENU);
        TopToolbar collapsed = toolbar(Tab.HOME, back, nativeOverflowItem, overflow);
        Placement placement = collapsed.place(0, 410, 23, 200, 56, 12).get();
        equal(205d, (placement.mainLeft + placement.mainRight) / 2);
        equal(Arrays.asList("btn_back", "action_more"),
                new ArrayList<>(placement.bubbleCenters.keySet()));
        equal(Arrays.asList("btn_back", "menu", "home", "new", "radio", "library", "search", "action_more"),
                collapsed.focusOrder());
    }

    private static void modelChangesLeaveOnlyCurrentTargets() {
        TopToolbar previous = toolbar(Tab.LIBRARY, action("collection_state_menu_item", TRAILING),
                action("share_menu_item", TRAILING), action("action_more", OVERFLOW_TRIGGER));
        TopToolbar next = toolbar(Tab.LIBRARY, action("collection_state_menu_item", TRAILING),
                action("action_more", OVERFLOW_TRIGGER));
        equal(Optional.of(RESTORE_CONTENT), previous.downBehavior("share_menu_item", false));
        equal(Optional.empty(), next.downBehavior("share_menu_item", false));
        equal(Optional.of(RESTORE_CONTENT), next.downBehavior("collection_state_menu_item", false));
        equal(previous.entryId(), next.entryId());
        equal(Arrays.asList("menu", "home", "new", "radio", "library", "search", "collection_state_menu_item",
                "action_more"), next.focusOrder());
    }

    private static void downRespectsNativeScopesAndSearchHeader() {
        TopToolbar search = toolbar(Tab.SEARCH, action("btn_back", BACK), action("action_more", OVERFLOW_TRIGGER),
                new Action(control("navbar_close"), BACK, MODAL),
                new Action(control("embedded_search_back"), BACK, CONTENT),
                new Action(control("player_close"), BACK, LOCAL_TOOLBAR));
        equal(Optional.of(SEARCH_FIELD), search.downBehavior("search", true));
        equal(Optional.of(RESTORE_CONTENT), search.downBehavior("search", false));
        equal(Optional.of(RESTORE_CONTENT), search.downBehavior("btn_back", true));
        equal(Optional.of(RESTORE_CONTENT), search.downBehavior("action_more", true));
        equal(Optional.empty(), search.downBehavior("navbar_close", true));
        equal(Optional.empty(), search.downBehavior("embedded_search_back", true));
        equal(Optional.empty(), search.downBehavior("player_close", true));
        equal(Optional.of(RESTORE_CONTENT), toolbar(Tab.RADIO).downBehavior("search", true));
        for (Surface surface : Arrays.asList(LOCAL_TOOLBAR, MODAL, CONTENT, EXTERNAL, OVERFLOW_MENU)) {
            equal(Optional.empty(), TopToolbar.shared(surface, Tab.SEARCH, control("menu"), tabs(),
                    Arrays.asList(action("btn_back", BACK))));
        }

        Map<Tab, Control> missingActive = tabs();
        missingActive.remove(Tab.SEARCH);
        TopToolbar unavailableTab = TopToolbar.shared(SHARED_TOOLBAR, Tab.SEARCH, null, missingActive,
                Arrays.asList(action("btn_back", BACK))).get();
        equal(Optional.empty(), unavailableTab.entryId());
        equal(Optional.of(RESTORE_CONTENT), unavailableTab.downBehavior("btn_back", true));
    }

    private static void ambiguousNativeBindingsFail() {
        rejects(() -> toolbar(Tab.HOME, action("native_overflow", OVERFLOW_TRIGGER),
                action("action_more", OVERFLOW_TRIGGER)));
        rejects(() -> toolbar(Tab.HOME, action("btn_back", BACK), action("other_back", BACK)));
        rejects(() -> toolbar(Tab.HOME, action("action_more", OVERFLOW_TRIGGER),
                action("action_more", TRAILING)));
        rejects(() -> toolbar(Tab.HOME).place(0, 1000, 34, 300, 44, -1));
    }

    private static TopToolbar toolbar(Tab active, Action... actions) {
        return TopToolbar.shared(SHARED_TOOLBAR, active, control("menu"), tabs(), Arrays.asList(actions)).get();
    }

    private static Map<Tab, Control> tabs() {
        Map<Tab, Control> tabs = new EnumMap<>(Tab.class);
        tabs.put(Tab.SEARCH, control("search"));
        tabs.put(Tab.RADIO, control("radio"));
        tabs.put(Tab.HOME, control("home"));
        tabs.put(Tab.LIBRARY, control("library"));
        tabs.put(Tab.NEW, control("new"));
        return tabs;
    }

    private static Control control(String id) {
        return new Control(id, true, true, true);
    }

    private static Action action(String id, ActionRole role) {
        return new Action(control(id), role, SHARED_TOOLBAR);
    }

    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("Expected " + expected + " but got " + actual);
        }
    }

    private static void rejects(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Expected invalid native toolbar inputs to be rejected");
    }
}
