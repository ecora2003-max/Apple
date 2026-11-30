"""Exercise the exact search host and default-Back provenance checks on small layout fixtures."""
from pathlib import Path
import subprocess
import tempfile
import unittest

OWNER = (Path(__file__).resolve().parents[1] / 'navigation/src/android/java/tv/applemusic/navigation/'
         'compose/PinnedPageToolbar.java')

SOURCES = {
    'fixture/Fragment.java': '''package fixture;
        public class Fragment {
            public android.app.Activity activity; public android.view.View root;
            public android.app.Activity getActivity() { return activity; }
            public android.view.View getView() { return root; }
        }''',
    'q8/L4.java': '''package q8; public class L4 { public android.view.View Y; }''',
    'com/apple/android/music/listennow/ListenNowFragment.java': '''package com.apple.android.music.listennow;
        public class ListenNowFragment extends fixture.Fragment { public q8.L4 x; }''',
    'com/apple/android/music/newtab/NewTabFragment.java': '''package com.apple.android.music.newtab;
        public class NewTabFragment extends fixture.Fragment {}''',
    'com/apple/android/music/radio3/RadioFragment.java': '''package com.apple.android.music.radio3;
        public class RadioFragment extends fixture.Fragment {}''',
    'com/apple/android/music/library3/LibraryComposeContentFragment.java': '''package com.apple.android.music.library3;
        public class LibraryComposeContentFragment extends fixture.Fragment {}''',
    'q8/Q4.java': '''package q8;
        public class Q4 { public android.view.View g0; }''',
    'com/apple/android/music/common/fragment/MusicContentFragment.java': '''package com.apple.android.music.common.fragment;
        public class MusicContentFragment extends fixture.Fragment { public q8.Q4 a; }''',
    'android/view/View.java': '''package android.view;
        public class View {
            public int id; public View parent; public Object fragment, token; public boolean shown = true;
            public int getId() { return id; } public View getParent() { return parent; }
            public Object getTag(int id) { return id == 0x7f0a03ff ? fragment : null; }
            public boolean isAttachedToWindow() { return token != null; }
            public boolean isShown() { return shown; } public Object getWindowToken() { return token; }
        }''',
    'android/view/Window.java': '''package android.view;
        public class Window { public View decor = new View(); public View getDecorView() { return decor; } }''',
    'android/app/Activity.java': '''package android.app;
        public class Activity { public android.view.Window window = new android.view.Window();
            public android.view.Window getWindow() { return window; } }''',
    'androidx/compose/ui/platform/ComposeView.java': '''package androidx.compose.ui.platform;
        public class ComposeView extends android.view.View {}''',
    'Aa/u.java': '''package Aa; public class u { public int a; public Object b, c; }''',
    'com/apple/android/music/search/fragments/activityfragment/SearchLandingFragment.java': '''
        package com.apple.android.music.search.fragments.activityfragment;
        public class SearchLandingFragment { public android.app.Activity activity; public android.view.View root;
            public android.app.Activity getActivity() { return activity; }
            public android.view.View getView() { return root; } }''',
    'tv/applemusic/navigation/compose/ScopeTest.java': '''package tv.applemusic.navigation.compose;
        import android.app.Activity; import android.view.View; import androidx.compose.ui.platform.ComposeView;
        import com.apple.android.music.search.fragments.activityfragment.SearchLandingFragment;
        public class ScopeTest {
            private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
            public static void main(String[] args) throws Exception {
                Activity activity = new Activity(); View root = new View(), local = new View();
                ComposeView toolbar = new ComposeView(); SearchLandingFragment fragment = new SearchLandingFragment();
                root.id = 0x7f0a0746; root.fragment = fragment; toolbar.id = 0x7f0a03f4;
                fragment.activity = activity; fragment.root = root; toolbar.parent = root; local.parent = toolbar;
                toolbar.token = activity.window.decor.token = local.token = new Object();
                check(PinnedPageToolbar.isSearchSurface(activity, local));
                check(!PinnedPageToolbar.isSearchSurface(new Activity(), local));
                View other = new View(); other.parent = root; other.id = toolbar.id; other.token = toolbar.token;
                check(!PinnedPageToolbar.isSearchSurface(activity, other));
                toolbar.shown = false; check(!PinnedPageToolbar.isSearchSurface(activity, local)); toolbar.shown = true;
                root.fragment = new Object(); check(!PinnedPageToolbar.isSearchSurface(activity, local));
                root.fragment = fragment; fragment.root = other; check(!PinnedPageToolbar.isSearchSurface(activity, local));
                Aa.u back = new Aa.u(); back.c = local;
                for (fixture.Fragment page : new fixture.Fragment[]{
                        new com.apple.android.music.newtab.NewTabFragment(), new com.apple.android.music.radio3.RadioFragment(),
                        new com.apple.android.music.library3.LibraryComposeContentFragment()}) {
                    page.activity = activity; page.root = toolbar; toolbar.fragment = page;
                    check(PinnedPageToolbar.isDefaultMenuSurface(activity, local));
                    check(!PinnedPageToolbar.isDefaultMenuSurface(new Activity(), local));
                    page.root = other;
                    check(!PinnedPageToolbar.isDefaultMenuSurface(activity, local));
                }
                toolbar.fragment = null;
                com.apple.android.music.listennow.ListenNowFragment home = new com.apple.android.music.listennow.ListenNowFragment();
                home.activity = activity; home.root = root; root.fragment = home; root.id = 0x7f0a070e;
                home.x = new q8.L4(); home.x.Y = toolbar;
                check(PinnedPageToolbar.isDefaultMenuSurface(activity, local));
                home.x.Y = other; check(!PinnedPageToolbar.isDefaultMenuSurface(activity, local));
                home.x.Y = toolbar; root.id = 0; check(!PinnedPageToolbar.isDefaultMenuSurface(activity, local));
                com.apple.android.music.common.fragment.MusicContentFragment music =
                    new com.apple.android.music.common.fragment.MusicContentFragment();
                music.a = new q8.Q4();
                music.a.g0 = toolbar;
                check(PinnedPageToolbar.topRowHost(music, local) == toolbar);
                View shell = new View(), center = new ComposeView();
                shell.token = center.token = toolbar.token; root.parent = shell; center.parent = shell;
                shell.fragment = music; music.activity = activity; music.root = shell; music.a.g0 = center;
                check(PinnedPageToolbar.expectedTopHost(activity, local) == center);
                center.parent = null; check(PinnedPageToolbar.expectedTopHost(activity, local) == null);
                center.parent = shell; center.shown = false;
                check(PinnedPageToolbar.expectedTopHost(activity, local) == null);
                center.shown = true; check(PinnedPageToolbar.expectedTopHost(new Activity(), local) == null);
                music.root = other; check(PinnedPageToolbar.expectedTopHost(activity, local) == null);
                music.root = shell; music.a.g0 = toolbar;
                check(PinnedPageToolbar.topRowHost(music, other) == null);
                check(PinnedPageToolbar.topRowHost(fragment, local) == null);
                music.a.g0 = other;
                check(PinnedPageToolbar.topRowHost(music, local) == null);
                music.a = null;
                check(PinnedPageToolbar.topRowHost(music, local) == null);
                check(PinnedPageToolbar.isDefaultBack(back, local));
                check(!PinnedPageToolbar.isDefaultBack(back, toolbar));
                back.b = new Object(); check(!PinnedPageToolbar.isDefaultBack(back, local));
                back.b = null; back.a = 1; check(!PinnedPageToolbar.isDefaultBack(back, local));
                back.a = 0; local.shown = false; check(!PinnedPageToolbar.isDefaultBack(back, local));
            }
        }''',
}


class ScopeTest(unittest.TestCase):
    def test_native_host_and_back_identity(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            sources = [OWNER]
            for name, contents in SOURCES.items():
                path = root / name
                path.parent.mkdir(exist_ok=True, parents=True)
                path.write_text(contents, encoding='utf-8')
                sources.append(path)
            subprocess.run(['java', '-m', 'jdk.compiler/com.sun.tools.javac.Main', '-d', root, *sources], check=True)
            subprocess.run(['java', '-cp', root, 'tv.applemusic.navigation.compose.ScopeTest'], check=True)


if __name__ == '__main__':
    unittest.main()
