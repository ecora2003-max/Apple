package tv.applemusic.navigation.settings;

public final class LinkedAppsRevokeTargetTest {
    public static final class Page {
        Object root = new Object();
        boolean resumed = true, visible = true, hidden;
        public boolean isResumed() { return resumed; }
        public boolean isVisible() { return visible; }
        public boolean isHidden() { return hidden; }
        public Object getView() { return root; }
        @Override public boolean equals(Object other) { return other instanceof Page; }
        @Override public int hashCode() { return 1; }
    }

    public static final class Callback {
        Object receiver;
        Callback(Object receiver) { this.receiver = receiver; }
        public Object getBoundReceiver() { return receiver; }
        public void invoke() { throw new AssertionError("Original callback must never be invoked by the gate"); }
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        Page page = new Page(), other = new Page();
        Callback callback = new Callback(page);
        assert page.equals(other) && !LinkedAppsRevokeTarget.boundTo(other, callback);
        assert LinkedAppsRevokeTarget.activeRoot(other, callback) == null;
        assert !LinkedAppsRevokeTarget.boundTo(page, new Object());
        assert !LinkedAppsRevokeTarget.boundTo(null, new Callback(null));
        assert LinkedAppsRevokeTarget.activeRoot(page, callback) == page.root;
        page.visible = false;
        assert LinkedAppsRevokeTarget.activeRoot(page, callback) == null;
        page.visible = true;
        page.hidden = true;
        assert LinkedAppsRevokeTarget.activeRoot(page, callback) == null;
        page.hidden = false;
        page.resumed = false;
        assert LinkedAppsRevokeTarget.activeRoot(page, callback) == null;
        page.resumed = true;
        Object oldRoot = page.root;
        page.root = null;
        assert LinkedAppsRevokeTarget.activeRoot(page, callback) == null;
        page.root = new Object();
        assert LinkedAppsRevokeTarget.activeRoot(page, callback) != oldRoot;
        callback.receiver = other;
        assert LinkedAppsRevokeTarget.activeRoot(page, callback) == null;
        System.out.println("Linked Apps callback receiver and fragment view lifecycle verified");
    }
}
