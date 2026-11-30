package tv.applemusic.navigation;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import tv.applemusic.navigation.position.PositionController;

/**
 * Stable-key binding table shared by native Views, recycled holders and Compose components.
 * Only model owners may declare indices and bind live components. No tree traversal.
 */
public final class RegisteredComponentAdapter implements FocusController.Adapter {
    public interface Control {
        default boolean realized() { return true; }
        boolean usable();
        boolean focused();
        /** Native request; PENDING_NATIVE requires an explicit confirm/reject callback. */
        FocusController.FocusResult requestFocus(FocusController.Request request);
        boolean invokeOriginalAction();
        default void cancel(FocusController.Request request) {}
    }

    public interface Container {
        /** Use the actual adapter/lazy model index, never a search through visible elements. */
        void materialize(int index, FocusController.Request request, Consumer<Boolean> ready);
        void cancel(FocusController.Request request);
        /** Coordinate native automatic scrolling, then supply one post-confirmation plan. */
        void position(Control control, FocusController.Request request, Consumer<Plan> ready);
        int offset();
    }

    public static final class Plan {
        public final PositionController.Placement horizontal;
        public final PositionController.Placement vertical;
        public final boolean reducedMotion;

        public Plan(PositionController.Placement horizontal, PositionController.Placement vertical,
                boolean reducedMotion) {
            this.horizontal = horizontal;
            this.vertical = vertical;
            this.reducedMotion = reducedMotion;
        }
    }

    public static final class Slot {
        public final String container;
        public final int index;

        public Slot(String container, int index) {
            this.container = Objects.requireNonNull(container);
            if (index < 0) {
                throw new IllegalArgumentException("Negative native model index");
            }
            this.index = index;
        }
    }

    public static final class Binding {
        public final NavigationGraph.Key key;
        private final Control control;

        private Binding(NavigationGraph.Key key, Control control) {
            this.key = key;
            this.control = control;
        }
    }

    private final FocusController focus;
    private final PositionController position;
    private final Map<String, Container> containers = new HashMap<>();
    private final Map<NavigationGraph.Key, Slot> model = new HashMap<>();
    private final Map<NavigationGraph.Key, Binding> bindings = new HashMap<>();
    private final Map<Control, Binding> byControl = new IdentityHashMap<>();
    private FocusController.Request pending;
    private Binding pendingBinding;

    public RegisteredComponentAdapter(FocusController focus, PositionController position) {
        this.focus = Objects.requireNonNull(focus);
        this.position = Objects.requireNonNull(position);
    }

    public void registerContainer(String id, Container container) {
        if (containers.putIfAbsent(Objects.requireNonNull(id), Objects.requireNonNull(container)) != null) {
            throw new IllegalArgumentException("Duplicate container " + id);
        }
    }

    /** Replace the owner's model snapshot before rebinding its NavigationGraph. */
    public void setModel(Map<NavigationGraph.Key, Slot> slots) {
        for (Slot slot : slots.values()) {
            if (!containers.containsKey(slot.container)) {
                throw new IllegalArgumentException("Unknown container " + slot.container);
            }
        }
        // A changed native model invalidates both pending indexed requests and any
        // position motion, even before its corresponding graph snapshot is rebound.
        // Identical mapping snapshots might arrive on every native recomposition.
        if (sameModel(slots)) return;
        focus.invalidateNativeModel(this);
        model.clear();
        model.putAll(slots);
        bindings.keySet().retainAll(model.keySet());
        byControl.values().removeIf(binding -> !isCurrent(binding));
    }

    private boolean sameModel(Map<NavigationGraph.Key, Slot> slots) {
        if (!slots.keySet().equals(model.keySet())) return false;
        for (Map.Entry<NavigationGraph.Key, Slot> entry : slots.entrySet()) {
            Slot previous = model.get(entry.getKey());
            Slot next = entry.getValue();
            if (previous.index != next.index || !previous.container.equals(next.container)) return false;
        }
        return true;
    }

    public Binding bind(NavigationGraph.Key key, Control control) {
        if (!model.containsKey(key)) {
            throw new IllegalArgumentException("Unregistered model key " + key);
        }
        Objects.requireNonNull(control);
        Binding old = byControl.get(control);
        if (old != null) {
            unbind(old);
        }
        old = bindings.get(key);
        if (old != null) {
            unbind(old);
        }
        Binding binding = new Binding(key, control);
        bindings.put(key, binding);
        byControl.put(control, binding);
        return binding;
    }

    public void unbind(Binding binding) {
        if (bindings.remove(binding.key, binding)) {
            byControl.remove(binding.control, binding);
            if (pendingBinding == binding) {
                FocusController.Request request = pending;
                pending = null;
                pendingBinding = null;
                binding.control.cancel(request);
                focus.completeNativeFocus(request, false);
            }
            // A detached/recycled target must not continue an animation against
            // an old native instance, even if its stable key remains in the model.
            focus.nativeFocusLost(this, binding.key);
        }
    }

    /** Actual focus-loss callback from the registered native component. */
    public void nativeFocusLost(Binding binding) {
        if (isCurrent(binding) && !binding.control.focused()) {
            focus.nativeFocusLost(this, binding.key);
        }
    }

    public boolean isCurrent(Binding binding) {
        return binding != null && bindings.get(binding.key) == binding;
    }

    /** Read-only native identity check for a diagnostic observation. */
    boolean hasCurrentControl(NavigationGraph.Key key, Control expected) {
        Binding actual = bindings.get(key);
        return actual != null && actual.control == expected && expected.usable();
    }

    /** Called by the actual holder/View/Compose focus callback (not on simulated focus). */
    public void nativeFocused(Binding binding, String route, String scope) {
        if (!focus.ownsAdapter(this) || !isCurrent(binding)
                || !binding.control.usable() || !binding.control.focused()) {
            return;
        }
        if (pending == null) {
            focus.adoptNativeFocus(this, route, scope, binding.key);
        }
    }

    /** A delayed focus result must carry the exact initiating request. */
    public void completeFocus(Binding binding, FocusController.Request request, boolean confirmed) {
        if (pending == request && pendingBinding == binding) {
            finishPending(confirmed);
        }
    }

    private void finishPending(boolean result) {
        FocusController.Request request = pending;
        Binding binding = pendingBinding;
        pending = null;
        pendingBinding = null;
        if (request != null) {
            boolean confirmed = result && isCurrent(binding)
                    && binding.control.usable() && binding.control.focused();
            if (!confirmed) binding.control.cancel(request);
            focus.completeNativeFocus(request, confirmed);
        }
    }

    @Override
    public FocusController.FocusResult tryFocus(FocusController.Request request) {
        Binding binding = bindings.get(request.target.key);
        if (binding == null || !binding.control.realized()) {
            return FocusController.FocusResult.NOT_REALIZED;
        }
        if (!binding.control.usable()) {
            return FocusController.FocusResult.REJECTED;
        }
        if (binding.control.focused()) {
            return FocusController.FocusResult.CONFIRMED;
        }
        pending = request;
        pendingBinding = binding;
        FocusController.FocusResult result = binding.control.requestFocus(request);
        if (pending != request) {
            return result;
        }
        if (result == FocusController.FocusResult.PENDING_NATIVE) {
            return result;
        }
        pending = null;
        pendingBinding = null;
        return isCurrent(binding) && binding.control.usable() && binding.control.focused()
                ? FocusController.FocusResult.CONFIRMED : FocusController.FocusResult.REJECTED;
    }

    @Override
    public void materialize(FocusController.Request request, Consumer<Boolean> completion) {
        Slot slot = model.get(request.target.key);
        if (slot == null) {
            completion.accept(false);
        } else {
            containers.get(slot.container).materialize(slot.index, request, ready ->
                    completion.accept(Boolean.TRUE.equals(ready) && !request.isCancelled()
                            && model.get(request.target.key) == slot));
        }
    }

    @Override
    public void position(FocusController.Request request) {
        Binding binding = bindings.get(request.target.key);
        Slot slot = model.get(request.target.key);
        if (binding == null || slot == null || request.isCancelled()) {
            return;
        }
        long revision = position.begin();
        containers.get(slot.container).position(binding.control, request, plan -> {
            if (plan != null && !request.isCancelled() && isCurrent(binding)
                    && binding.control.usable() && binding.control.focused()
                    && model.get(binding.key) == slot) {
                position.position(revision, plan.horizontal, plan.vertical, plan.reducedMotion);
            }
        });
    }

    @Override
    public void cancel(FocusController.Request request) {
        if (pending == request) {
            Binding binding = pendingBinding;
            pending = null;
            pendingBinding = null;
            binding.control.cancel(request);
        }
        // The model may have changed since this transaction began.
        for (Container container : containers.values()) {
            container.cancel(request);
        }
        position.cancel();
    }

    @Override
    public boolean activate(NavigationGraph.Node node) {
        Binding binding = bindings.get(node.key);
        return binding != null && binding.control.usable() && binding.control.focused()
                && binding.control.invokeOriginalAction();
    }

    @Override
    public void targetUnavailable(FocusController.Request request) {
        cancel(request);
    }

    /** True even if two live bindings transiently report focus during a handoff. */
    boolean hasNativeFocus(NavigationGraph graph) {
        for (Binding binding : bindings.values()) {
            if (graph.available(binding.key) != null && binding.control.usable() && binding.control.focused()) return true;
        }
        return false;
    }

    @Override
    public NavigationGraph.Key nativeFocusedKey() {
        NavigationGraph.Key key = null;
        for (Binding binding : bindings.values()) {
            if (binding.control.usable() && binding.control.focused()) {
                // Inconsistent/pending native state: don't choose between duplicate
                // confirmations based on incidental map ordering.
                if (key != null) return null;
                key = binding.key;
            }
        }
        return key;
    }

    /** A null expectation requires every registered usable control in this region to be unfocused. */
    boolean matchesNativeFocus(NavigationGraph.Key expected) {
        boolean found = false;
        for (Binding binding : bindings.values()) {
            if (!binding.control.usable() || !binding.control.focused()) continue;
            if (found || !binding.key.equals(expected)) return false;
            found = true;
        }
        return found == (expected != null);
    }

    @Override
    public Map<String, Integer> captureScrollOffsets() {
        Map<String, Integer> offsets = new HashMap<>();
        containers.forEach((id, container) -> offsets.put(id, container.offset()));
        return offsets;
    }
}
