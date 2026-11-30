package tv.applemusic.navigation.library;

/** One-shot entry for the original Android photo-source ListView. */
final class PhotoSourceEntry {
    /** Dialog.show may return before Android attaches the decor to its ViewRoot. */
    interface Attachment {
        void watchAttachment();
        boolean attached();
        void watchReady();
        void unwatch();
    }

    static final class WindowBinding {
        private final Attachment window;
        private boolean armed, closed;

        WindowBinding(Attachment window) { this.window = window; }

        void start() {
            window.watchAttachment();
            if (window.attached()) onAttach();
        }

        void onAttach() {
            if (closed || armed) return;
            armed = true;
            window.watchReady();
        }

        void close() {
            if (closed) return;
            closed = true;
            window.unwatch();
        }

        boolean closed() { return closed; }
    }

    interface ListPort {
        boolean current();
        boolean hasFocus();
        boolean requestFocus();
        int selected();
        int focusedRow();
        boolean enabled(int index);
        void select(int index);
    }

    private boolean used;

    void initialize(int size, ListPort list) {
        if (used) return;
        used = true;
        if (size <= 0 || !list.current()) return;
        int firstEnabled = 0;
        while (firstEnabled < size && !list.enabled(firstEnabled)) firstEnabled++;
        if (firstEnabled == size) return;
        if (!list.hasFocus() && !list.requestFocus()) return;
        // Native focus can synchronously select a row, change the adapter or dismiss the dialog.
        if (!list.current() || !list.hasFocus()) return;
        if (usable(list.selected(), size, list) || usable(list.focusedRow(), size, list)) return;
        if (list.enabled(firstEnabled)) list.select(firstEnabled);
    }

    private static boolean usable(int index, int size, ListPort list) {
        return index >= 0 && index < size && list.enabled(index);
    }
}
