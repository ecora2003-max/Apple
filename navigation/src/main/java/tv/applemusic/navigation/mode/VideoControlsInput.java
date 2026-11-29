package tv.applemusic.navigation.mode;

import java.util.Objects;
import java.util.function.Consumer;

import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.input.InputRouter.Gesture;
import tv.applemusic.navigation.input.InputRouter.Key;
import tv.applemusic.navigation.input.InputRouter.Policy;

/** Consumes the first remote press while the owning native video controls are hidden. */
public final class VideoControlsInput implements InputRouter.Target {
    public interface Binding {
        boolean controlsVisible();

        /** Reveals the controls, reports when their real layout is ready and returns a cancel action. */
        Runnable reveal(Consumer<Boolean> ready);

        /** Restores a still-valid native control or a declared fallback for the current video. */
        void restoreControlFocus();

        void suspendAutoHide(boolean suspended);

        void noteInteraction();
    }

    private static final class Reveal {
        Runnable cancel;
        boolean cancelled;

        void cancel() {
            cancelled = true;
            if (cancel != null) {
                cancel.run();
            }
        }
    }

    private final Binding binding;
    private final InputRouter.Target controls;
    private Reveal pending;
    private boolean continuingInteraction;
    private boolean suspended;
    private boolean closed;

    public VideoControlsInput(Binding binding, InputRouter.Target controls) {
        this.binding = Objects.requireNonNull(binding, "binding");
        this.controls = Objects.requireNonNull(controls, "controls");
    }

    /** Hold native visibility while the host has an open edit mode or controls dialog. */
    public void setContinuingInteraction(boolean active) {
        if (!closed) {
            continuingInteraction = active;
            updateSuspension();
        }
    }

    public void close() {
        closed = true;
        continuingInteraction = false;
        Reveal old = pending;
        pending = null;
        try {
            if (old != null) {
                old.cancel();
            }
        } finally {
            updateSuspension();
        }
    }

    @Override
    public Policy policy(Key key) {
        if (closed || key == Key.OTHER) {
            return Policy.DELEGATE;
        }
        if (key.isDirection() || key == Key.OK) {
            if (pending != null) {
                return Policy.CONSUME;
            }
            if (!binding.controlsVisible()) {
                return Policy.PRESS;
            }
        }
        return controls.policy(key);
    }

    @Override
    public long repeatIntervalMillis(Key key, int nextRepeatIndex, long heldMillis) {
        return controls.repeatIntervalMillis(key, nextRepeatIndex, heldMillis);
    }

    @Override
    public void onInput(Key key, Gesture gesture, int repeatIndex, long heldMillis) {
        if (closed) {
            return;
        }
        if (key.isDirection() || key == Key.OK) {
            if (pending != null) {
                return;
            }
            if (!binding.controlsVisible()) {
                if (gesture == Gesture.PRESS) {
                    revealControls();
                }
                return;
            }
            binding.noteInteraction();
        }
        controls.onInput(key, gesture, repeatIndex, heldMillis);
    }

    private void revealControls() {
        Reveal request = new Reveal();
        pending = request;
        try {
            updateSuspension();
            if (pending == request) {
                request.cancel = Objects.requireNonNull(binding.reveal(ready -> revealReady(request, ready)),
                        "cancel reveal action");
                if (request.cancelled) {
                    request.cancel.run();
                }
            }
        } catch (RuntimeException | Error failure) {
            if (pending == request) {
                pending = null;
                updateSuspension();
            }
            throw failure;
        }
    }

    private void revealReady(Reveal request, Boolean ready) {
        if (pending != request) {
            return;
        }
        pending = null;
        try {
            if (Boolean.TRUE.equals(ready) && binding.controlsVisible()) {
                binding.restoreControlFocus();
            }
        } finally {
            updateSuspension();
        }
    }

    private void updateSuspension() {
        boolean next = pending != null || continuingInteraction;
        if (next != suspended) {
            suspended = next;
            binding.suspendAutoHide(next);
        }
    }
}
