package tv.applemusic.navigation.library;

public final class PhotoSourceEntryTest {
    public static void main(String[] args) {
        deferredDecorAttachment();
        List menu = new List();
        PhotoSourceEntry entry = new PhotoSourceEntry();
        entry.initialize(3, menu);
        assert menu.requests == 1 && menu.selected == 1 && menu.selections == 1;
        entry.initialize(3, menu);
        assert menu.selections == 1;
        for (boolean child : new boolean[]{false, true}) {
            menu = new List();
            if (child) menu.child = 2;
            else menu.selected = 2;
            new PhotoSourceEntry().initialize(3, menu);
            assert menu.selections == 0;
        }
        menu = new List();
        menu.frameworkSelects = true;
        new PhotoSourceEntry().initialize(3, menu);
        assert menu.selected == 2 && menu.selections == 0;
        menu = new List();
        menu.replaceOnFocus = true;
        new PhotoSourceEntry().initialize(3, menu);
        assert menu.selections == 0;
        menu = new List();
        menu.leaveRouteOnFocus = true;
        new PhotoSourceEntry().initialize(3, menu);
        assert menu.current && !menu.routeCurrent && menu.selections == 0;
        menu = new List();
        menu.accept = false;
        new PhotoSourceEntry().initialize(3, menu);
        assert menu.selections == 0;
        menu = new List();
        new PhotoSourceEntry().initialize(0, menu);
        assert menu.requests == 0;
        menu = new List();
        new PhotoSourceEntry().initialize(1, menu);
        assert menu.requests == 0 && menu.selections == 0;
        menu = new List();
        menu.current = false;
        new PhotoSourceEntry().initialize(3, menu);
        assert menu.requests == 0 && menu.selections == 0;
        System.out.println("Photo source list: initial native focus, preserved selection and invalidation passed");
    }

    private static void deferredDecorAttachment() {
        for (boolean attachedAtShow : new boolean[]{false, true}) {
            Window window = new Window();
            window.attached = attachedAtShow;
            PhotoSourceEntry.WindowBinding binding = new PhotoSourceEntry.WindowBinding(window);
            binding.start();
            assert window.watching && window.layoutSubscriptions == (attachedAtShow ? 1 : 0);
            window.attached = true;
            binding.onAttach();
            binding.onAttach();
            assert window.layoutSubscriptions == 1 && window.menu.selected == 1;
            binding.close();
            binding.onAttach();
            assert !window.watching && window.layoutSubscriptions == 1;
        }
        Window retired = new Window();
        PhotoSourceEntry.WindowBinding binding = new PhotoSourceEntry.WindowBinding(retired);
        binding.start();
        binding.close();
        binding.onAttach();
        assert retired.layoutSubscriptions == 0 && retired.menu.requests == 0;
    }

    private static final class Window implements PhotoSourceEntry.Attachment {
        final List menu = new List();
        boolean watching, attached;
        int layoutSubscriptions;
        @Override public void watchAttachment() { watching = true; }
        @Override public boolean attached() { return attached; }
        @Override public void watchReady() {
            layoutSubscriptions++;
            new PhotoSourceEntry().initialize(3, menu);
        }
        @Override public void unwatch() { watching = false; }
    }

    private static final class List implements PhotoSourceEntry.ListPort {
        int requests, selections;
        int selected = -1, child = -1;
        boolean current = true, routeCurrent = true, focused, accept = true;
        boolean replaceOnFocus, frameworkSelects, leaveRouteOnFocus;
        @Override public boolean current() { return current && routeCurrent; }
        @Override public boolean hasFocus() { return focused; }
        @Override public boolean requestFocus() {
            requests++;
            current = !replaceOnFocus;
            routeCurrent = !leaveRouteOnFocus;
            if (frameworkSelects) selected = 2;
            return focused = accept;
        }
        @Override public int selected() { return selected; }
        @Override public int focusedRow() { return child; }
        @Override public boolean enabled(int index) { return index > 0; }
        @Override public void select(int index) { selections++; selected = index; }
    }
}
