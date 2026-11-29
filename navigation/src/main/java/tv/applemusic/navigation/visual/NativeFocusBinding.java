package tv.applemusic.navigation.visual;

import java.util.Objects;

/** Connects one recycled native UI component to the active item for its current bind. */
public final class NativeFocusBinding {
    public interface Component {
        /**
         * Read actual component focus and real model or widget state for this binding. Reconcile
         * retained focus with the current item after recycling. Focus on a child action does not
         * confirm focus on its parent row.
         */
        FocusStyle.State readNativeState(Item item);

        /**
         * Apply presentation through the component's own focus states or modifiers. Keep native
         * shape, fill (for primary buttons), pressed effects, warnings and activity indicators.
         * Scale drawing within the group and dim content with brightness, leaving layout sizes
         * and status markers intact. The tab bubble belongs to the actual toolbar container.
         * Android Views use component focus state. Compose uses the item's actual focus target.
         */
        void present(FocusStyle.Presentation presentation);

        /** Cancel animations and restore the component's normal drawing before detaching or recycling it. */
        void clearPresentation();
    }

    public static final class Item {
        public final String routeId;
        public final String scopeId;
        public final String groupId;
        public final String itemId;
        public final FocusStyle.Role role;
        private final NativeFocusBinding owner;

        private Item(String routeId, String scopeId, String groupId, String itemId,
                FocusStyle.Role role, NativeFocusBinding owner) {
            this.routeId = Objects.requireNonNull(routeId, "routeId");
            this.scopeId = Objects.requireNonNull(scopeId, "scopeId");
            this.groupId = Objects.requireNonNull(groupId, "groupId");
            this.itemId = Objects.requireNonNull(itemId, "itemId");
            this.role = Objects.requireNonNull(role, "role");
            this.owner = owner;
        }

        boolean sameGroup(Item other) {
            return routeId.equals(other.routeId) && scopeId.equals(other.scopeId)
                    && groupId.equals(other.groupId);
        }

        FocusStyle.State liveState() {
            return owner.current == this ? owner.readState(this) : null;
        }
    }

    private final Component component;
    private Item current;

    public NativeFocusBinding(Component component) {
        this.component = Objects.requireNonNull(component, "component");
    }

    /** Bind from the real item/role registration on the UI thread. */
    public Item bind(String routeId, String scopeId, String groupId, String itemId,
            FocusStyle.Role role) {
        Item next = new Item(routeId, scopeId, groupId, itemId, role, this);
        if (current != null) {
            detach(current);
        }
        current = next;
        return next;
    }

    /**
     * Refresh affected items after a focus or model event. The adapter provides the actual scope
     * and any changed group's confirmed native focus. Call again on scope or input mode changes.
     * Stale callbacks from a prior bind have no effect.
     */
    public boolean present(Item item, Item focusedPeer, boolean activeScope, boolean tvAppearance,
            boolean reduceMotion) {
        if (item == null || current != item) {
            return false;
        }
        FocusStyle.State state = readState(item);
        FocusStyle.Role peerRole = null;
        if (focusedPeer != null && focusedPeer != item && item.sameGroup(focusedPeer)) {
            FocusStyle.State peerState = focusedPeer.liveState();
            if (peerState != null && peerState.confirmsFocus(focusedPeer.role)) {
                peerRole = focusedPeer.role;
            }
        }
        component.present(FocusStyle.resolve(item.role, state, peerRole, activeScope, tvAppearance,
                reduceMotion));
        return true;
    }

    public void detach(Item item) {
        if (item != null && current == item) {
            current = null;
            component.clearPresentation();
        }
    }

    private FocusStyle.State readState(Item item) {
        return Objects.requireNonNull(component.readNativeState(item), "nativeState");
    }
}
