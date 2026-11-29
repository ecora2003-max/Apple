package tv.applemusic.navigation.toolbar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Orders the controls already supplied by a route's native shared toolbar. */
public final class TopToolbar {
    public enum Surface {
        SHARED_TOOLBAR, LOCAL_TOOLBAR, OVERFLOW_MENU, CONTENT, MODAL, EXTERNAL
    }

    public enum Tab {
        HOME, NEW, RADIO, LIBRARY, SEARCH
    }

    public enum ActionRole {
        LEADING, BACK, TRAILING, GLOBAL_SEARCH, OVERFLOW_TRIGGER
    }

    public enum DownBehavior {
        RESTORE_CONTENT, SEARCH_FIELD
    }

    public static final class Control {
        public final String id;
        public final boolean visible;
        public final boolean enabled;
        public final boolean focusable;

        public Control(String id, boolean visible, boolean enabled, boolean focusable) {
            this.id = Objects.requireNonNull(id, "id");
            if (id.isEmpty()) {
                throw new IllegalArgumentException("A native control needs a stable ID");
            }
            this.visible = visible;
            this.enabled = enabled;
            this.focusable = focusable;
        }

        private boolean canFocus() {
            return visible && enabled && focusable;
        }
    }

    public static final class Action {
        public final Control control;
        public final ActionRole role;
        public final Surface surface;

        public Action(Control control, ActionRole role, Surface surface) {
            this.control = Objects.requireNonNull(control, "control");
            this.role = Objects.requireNonNull(role, "role");
            this.surface = Objects.requireNonNull(surface, "surface");
        }
    }

    public static final class Placement {
        public final double mainLeft;
        public final double mainRight;
        public final double centerY;
        public final double diameter;
        public final Map<String, Double> bubbleCenters;

        private Placement(double mainLeft, double mainRight, double centerY, double diameter,
                Map<String, Double> bubbleCenters) {
            this.mainLeft = mainLeft;
            this.mainRight = mainRight;
            this.centerY = centerY;
            this.diameter = diameter;
            this.bubbleCenters = Collections.unmodifiableMap(bubbleCenters);
        }
    }

    private final Control activeControl;
    private final boolean searchSelected;
    private final List<String> focusOrder;
    private final Set<String> focusIds;
    private final Set<String> tabIds;
    private final List<Control> leading;
    private final List<Control> trailing;

    private TopToolbar(Control activeControl, boolean searchSelected, List<Control> center, Set<String> tabIds,
            List<Control> leading, List<Control> trailing) {
        this.activeControl = activeControl;
        this.searchSelected = searchSelected;
        this.tabIds = tabIds;
        this.leading = leading;
        this.trailing = trailing;
        List<String> order = new ArrayList<>();
        for (List<Control> segment : Arrays.asList(leading, center, trailing)) {
            for (Control control : segment) {
                if (control.canFocus()) {
                    order.add(control.id);
                }
            }
        }
        focusOrder = Collections.unmodifiableList(order);
        focusIds = new HashSet<>(order);
    }

    /**
     * Accepts one native layout snapshot, with side actions in the order of the owning adapter.
     * The adapter resolves native responsiveness and overflow before passing a new snapshot.
     */
    public static Optional<TopToolbar> shared(Surface surface, Tab activeTab, Control menu,
            Map<Tab, Control> tabs, List<Action> actions) {
        if (Objects.requireNonNull(surface, "surface") != Surface.SHARED_TOOLBAR) {
            return Optional.empty();
        }
        Objects.requireNonNull(activeTab, "activeTab");
        Objects.requireNonNull(tabs, "tabs");
        Objects.requireNonNull(actions, "actions");

        List<Control> center = new ArrayList<>();
        Set<String> centerIds = new HashSet<>();
        Set<String> tabIds = new HashSet<>();
        addCenterControl(menu, center, centerIds);
        for (Tab tab : Tab.values()) {
            Control control = tabs.get(tab);
            if (control != null && control.visible) {
                addCenterControl(control, center, centerIds);
                tabIds.add(control.id);
            }
        }

        Control search = tabs.get(Tab.SEARCH);
        boolean searchInCenter = search != null && search.visible;
        List<Control> leading = new ArrayList<>();
        List<Control> trailing = new ArrayList<>();
        Map<String, Action> sideActions = new LinkedHashMap<>();
        Control back = null;
        Control overflow = null;
        Control globalSearch = null;
        for (Action action : actions) {
            Control control = action.control;
            if (action.surface != Surface.SHARED_TOOLBAR || !control.visible
                    || centerIds.contains(control.id)
                    || (action.role == ActionRole.GLOBAL_SEARCH && searchInCenter)) {
                continue;
            }
            Action previous = sideActions.putIfAbsent(control.id, action);
            if (previous != null) {
                if (previous.role != action.role || previous.control.canFocus() != control.canFocus()) {
                    throw new IllegalArgumentException("Conflicting shared toolbar action: " + control.id);
                }
                continue;
            }
            switch (action.role) {
                case LEADING:
                    leading.add(control);
                    break;
                case BACK:
                    back = singleControl(back, control, action.role);
                    break;
                case TRAILING:
                    trailing.add(control);
                    break;
                case GLOBAL_SEARCH:
                    globalSearch = singleControl(globalSearch, control, action.role);
                    trailing.add(globalSearch);
                    break;
                case OVERFLOW_TRIGGER:
                    overflow = singleControl(overflow, control, action.role);
                    break;
                default:
                    throw new AssertionError(action.role);
            }
        }
        if (back != null) {
            leading.add(back);
        }
        if (overflow != null) {
            trailing.add(overflow);
        }
        return Optional.of(new TopToolbar(tabs.get(activeTab), activeTab == Tab.SEARCH, center,
                tabIds, leading, trailing));
    }

    /** Supplies the single ordered group to the navigation graph. */
    public List<String> focusOrder() {
        return focusOrder;
    }

    public Optional<String> entryId() {
        return activeControl != null && activeControl.canFocus()
                ? Optional.of(activeControl.id) : Optional.empty();
    }

    boolean isTab(String id) {
        return tabIds.contains(id);
    }

    /** The route supplies the live search overview field and the saved Main context. */
    public Optional<DownBehavior> downBehavior(String focusedId, boolean searchOverviewFieldAvailable) {
        if (!focusIds.contains(focusedId)) {
            return Optional.empty();
        }
        if (searchSelected && searchOverviewFieldAvailable && activeControl != null
                && activeControl.id.equals(focusedId)) {
            return Optional.of(DownBehavior.SEARCH_FIELD);
        }
        return Optional.of(DownBehavior.RESTORE_CONTENT);
    }

    /**
     * Places visible native bubbles, including any displayed in a disabled state. An empty result
     * requests another native sizing or overflow decision for the available width.
     */
    public Optional<Placement> place(double windowLeft, double windowRight, double centerY,
            double mainWidth, double diameter, double gap) {
        double availableWidth = windowRight - windowLeft;
        if (!Double.isFinite(windowLeft) || !Double.isFinite(availableWidth) || availableWidth <= 0
                || !Double.isFinite(centerY) || !Double.isFinite(mainWidth) || mainWidth <= 0
                || !Double.isFinite(diameter) || diameter <= 0 || !Double.isFinite(gap) || gap < 0) {
            throw new IllegalArgumentException("Toolbar dimensions must be finite and usable");
        }
        double step = diameter + gap;
        if (!Double.isFinite(step)) {
            throw new IllegalArgumentException("Bubble diameter and gap exceed the layout range");
        }
        int widestSide = Math.max(leading.size(), trailing.size());
        if (availableWidth - mainWidth < 2 * widestSide * step) {
            return Optional.empty();
        }

        double mainLeft = windowLeft + (availableWidth - mainWidth) / 2;
        double mainRight = mainLeft + mainWidth;
        Map<String, Double> bubbleCenters = new LinkedHashMap<>();
        for (int index = 0; index < leading.size(); index++) {
            double distance = (leading.size() - index) * step - diameter / 2;
            bubbleCenters.put(leading.get(index).id, mainLeft - distance);
        }
        for (int index = 0; index < trailing.size(); index++) {
            double distance = (index + 1) * step - diameter / 2;
            bubbleCenters.put(trailing.get(index).id, mainRight + distance);
        }
        return Optional.of(new Placement(mainLeft, mainRight, centerY, diameter, bubbleCenters));
    }

    private static void addCenterControl(Control control, List<Control> center, Set<String> ids) {
        if (control != null && control.visible) {
            if (!ids.add(control.id)) {
                throw new IllegalArgumentException("Duplicate center control: " + control.id);
            }
            center.add(control);
        }
    }

    private static Control singleControl(Control previous, Control control, ActionRole role) {
        if (previous != null) {
            throw new IllegalArgumentException("Multiple native controls assigned to " + role);
        }
        return control;
    }
}
