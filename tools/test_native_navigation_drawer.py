"""Execute the real wide-drawer owner against a synthetic Material presenter and window."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "navigation/src/main/java"
ANDROID = ROOT / "navigation/src/android/java"
PACKAGE = "tv.applemusic.navigation.compose"

STUBS = {
    "android.animation.ValueAnimator": "public class ValueAnimator { public static boolean areAnimatorsEnabled(){return false;} }",
    "android.content.res.Configuration": """public class Configuration {
        public static final int UI_MODE_TYPE_MASK=15, UI_MODE_TYPE_TELEVISION=4; public int uiMode=4; }""",
    "android.content.res.Resources": """public class Resources {
        public Configuration getConfiguration(){return new Configuration();} public int getDimensionPixelSize(int id){return 4;} }""",
    "android.graphics.Rect": "public class Rect { public Rect(){} public Rect(int a,int b,int c,int d){} }",
    "android.view.Gravity": "public class Gravity { public static final int START=8388611; }",
    "android.view.MenuItem": """public interface MenuItem { int getItemId(); boolean isEnabled(); boolean isVisible();
        boolean hasSubMenu(); Menu getSubMenu(); boolean isChecked(); }""",
    "android.view.Menu": "public interface Menu { int size(); MenuItem getItem(int i); MenuItem findItem(int id); }",
    "android.view.accessibility.AccessibilityManager": """public class AccessibilityManager { public boolean isTouchExplorationEnabled(){return false;} }""",
    "android.view.ViewTreeObserver": """public class ViewTreeObserver {
        public interface OnGlobalFocusChangeListener {void onGlobalFocusChanged(View a, View b);}
        public interface OnGlobalLayoutListener {void onGlobalLayout();}
        public interface OnWindowFocusChangeListener {void onWindowFocusChanged(boolean b);}
        public OnGlobalFocusChangeListener focus; public OnGlobalLayoutListener layout;
        public void addOnGlobalFocusChangeListener(OnGlobalFocusChangeListener a){focus=a;}
        public void removeOnGlobalFocusChangeListener(OnGlobalFocusChangeListener a){focus=null;}
        public void addOnGlobalLayoutListener(OnGlobalLayoutListener a){layout=a;}
        public void removeOnGlobalLayoutListener(OnGlobalLayoutListener a){layout=null;}
        public void addOnWindowFocusChangeListener(OnWindowFocusChangeListener a){}
        public void removeOnWindowFocusChangeListener(OnWindowFocusChangeListener a){}
        public boolean isAlive(){return true;} }""",
    "android.view.View": """import android.content.res.Resources; import android.graphics.Rect;
      public class View {
        public interface OnAttachStateChangeListener {void onViewAttachedToWindow(View v); void onViewDetachedFromWindow(View v);}
        public ViewGroup parent; public OnAttachStateChangeListener attach; public Runnable posted;
        public View active; public int requests; public boolean windowFocused=true,touch=false,visible=true;
        public final ViewTreeObserver observer=new ViewTreeObserver();
        public ViewGroup getParent(){return parent;} public View getRootView(){return parent==null?this:parent.getRootView();}
        public View findFocus(){return getRootView().active;}
        public boolean requestFocus(){requests++; View old=findFocus(); getRootView().active=this;
            ViewTreeObserver o=getRootView().observer; if(o.focus!=null) o.focus.onGlobalFocusChanged(old,this);return true;}
        public boolean isFocused(){return this==findFocus();} public boolean isFocusable(){return true;}
        public boolean isShown(){return visible;} public boolean isEnabled(){return true;} public boolean isPressed(){return false;}
        public boolean hasOnClickListeners(){return true;} public boolean getLocalVisibleRect(Rect r){return visible;}
        public int getWidth(){return 128;} public int getHeight(){return 48;}
        public Resources getResources(){return new Resources();} public boolean isAttachedToWindow(){return true;}
        public boolean hasWindowFocus(){return windowFocused;} public boolean isInTouchMode(){return touch;}
        public void postOnAnimation(Runnable r){posted=r;} public void removeCallbacks(Runnable r){if(posted==r)posted=null;}
        public void frame(){Runnable r=posted;posted=null;if(r!=null)r.run();}
        public void addOnAttachStateChangeListener(OnAttachStateChangeListener l){attach=l;}
        public void removeOnAttachStateChangeListener(OnAttachStateChangeListener l){attach=null;}
        public ViewTreeObserver getViewTreeObserver(){return observer;} }""",
    "android.view.ViewGroup": """import java.util.*; public class ViewGroup extends View {
        public List<View> children=new ArrayList<>(); public int getChildCount(){return children.size();}
        public View getChildAt(int i){return children.get(i);} public void add(View v){v.parent=this;children.add(v);} }""",
    "android.view.Window": "public class Window { public View decor; public View getDecorView(){return decor;} }",
    "android.app.Activity": """import android.content.res.*; import android.view.*;
        public class Activity { public final Window window=new Window(); public Window getWindow(){return window;}
        public Resources getResources(){return new Resources();} public <T>T getSystemService(Class<T> c){return null;} }""",
    "androidx.drawerlayout.widget.DrawerLayout": """import android.view.*; import java.util.*;
      public class DrawerLayout extends ViewGroup {
        public interface e { void a(View view); void b(View view); void c(View view,float fraction); }
        public final List<e> U=new ArrayList<>(); public boolean open; public View start;
        public View e(int gravity){return start;} public void a(e listener){U.add(listener);}
        public boolean l(View v){return open&&start==v;}
        public void slide(View v,float f){U.get(0).c(v,f);}
        public void opened(){open=true;U.get(0).a(start);} public void closed(){open=false;U.get(0).b(start);} }""",
    "com.google.android.material.internal.NavigationMenuView": "public class NavigationMenuView extends android.view.ViewGroup {}",
    "com.google.android.material.internal.NavigationMenuItemView": """public class NavigationMenuItemView extends android.view.View {
        private final android.view.MenuItem item; public NavigationMenuItemView(android.view.MenuItem i){item=i;}
        public android.view.MenuItem getItemData(){return item;} }""",
    "com.google.android.material.navigation.NavigationView": """import com.google.android.material.internal.NavigationMenuView;
        public class NavigationView extends android.view.ViewGroup {
        public static class Presenter {public NavigationMenuView a=new NavigationMenuView();}
        public final Presenter j=new Presenter(); public android.view.Menu menu;
        public android.view.Menu getMenu(){return menu;} public NavigationView(){add(j.a);} }""",
    "com.apple.android.music.common.MainActivity": """import androidx.drawerlayout.widget.DrawerLayout;
        import com.google.android.material.navigation.NavigationView; public class MainActivity extends android.app.Activity {
        public final DrawerLayout drawer=new DrawerLayout(); public final NavigationView nav=new NavigationView();
        public MainActivity(){window.decor=drawer;drawer.add(nav);drawer.start=nav;}
        public DrawerLayout f1(){return drawer;} public NavigationView g1(){return nav;} }""",
    "tv.applemusic.navigation.host.AndroidWindowNavigation": """import android.app.Activity; import tv.applemusic.navigation.*;
        import tv.applemusic.navigation.input.InputRouter;
        public class AndroidWindowNavigation {
            public static class ModalToken{} public static final AndroidWindowNavigation HOST=new AndroidWindowNavigation();
            public static AndroidWindowNavigation forActivity(Activity a){return HOST;}
            public final BoundNavigationSession session=new BoundNavigationSession(new InputRouter(), ctx -> {});
            public BoundNavigationSession session(){return session;} public ModalToken current; public int pushes,closes;
            public ModalToken pushModal(NavigationHistory.Frame f){pushes++;return current=new ModalToken();}
            public boolean isTopModal(ModalToken t){return t==current;} public void closeModal(ModalToken t){
                if(current!=t)throw new AssertionError();current=null;closes++;} }""",
    "tv.applemusic.navigation.visual.AndroidViewFocusBackground": """import java.util.function.Supplier;
        import android.view.View; import android.graphics.Rect; public class AndroidViewFocusBackground {
        public final View view; public static View drawn; public AndroidViewFocusBackground(View v,int c,boolean b,Supplier<Rect>s){view=v;}
        public void present(FocusStyle.Presentation p){if(p.highlight==FocusStyle.Highlight.NATIVE_GRAY_FILL)drawn=view;}
        public void clear(){if(drawn==view)drawn=null;} }""",
    PACKAGE+".PinnedTopComposeOwner": """class PinnedTopComposeOwner {
        static Object objectMethod(Object p,java.lang.reflect.Method m,Object[] a){
            return m.getName().equals("equals")?p==a[0]:System.identityHashCode(p);}}""",
}

FIXTURE = """
import android.view.*;
import com.apple.android.music.common.MainActivity;
import com.google.android.material.internal.*;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.visual.AndroidViewFocusBackground;
public final class DrawerFixture {
    static class Item implements MenuItem {
        final int id; boolean enabled=true; Item(int id){this.id=id;}
        public int getItemId(){return id;} public boolean isEnabled(){return enabled;}
        public boolean isVisible(){return true;} public boolean isChecked(){return false;}
        public boolean hasSubMenu(){return false;} public Menu getSubMenu(){return null;}
    }
    static class Model implements Menu {
        final Item[] items; Model(Item... items){this.items=items;} public int size(){return items.length;}
        public Item getItem(int i){return items[i];} public Item findItem(int id){for(Item i:items)if(i.id==id)return i;return null;}
    }
    public static void main(String[] args){
        MainActivity a=new MainActivity();
        Item disabled=new Item(10),first=new Item(11),second=new Item(12);disabled.enabled=false;
        a.nav.menu=new Model(disabled,first,second); NavigationMenuView list=a.nav.j.a;
        NavigationMenuItemView r1=new NavigationMenuItemView(first),r2=new NavigationMenuItemView(second);
        NavigationMenuItemView stale=new NavigationMenuItemView(new Item(11));
        list.add(new View());list.add(stale);list.add(r2);list.add(new NavigationMenuItemView(disabled));list.add(r1);
        NativeNavigationDrawer.observe(a);NativeNavigationDrawer.observe(a);
        AndroidWindowNavigation host=AndroidWindowNavigation.HOST; assert a.drawer.U.size()==1;
        a.drawer.slide(new View(),1f);assert host.pushes==0;
        a.drawer.slide(a.nav,.2f);assert host.pushes==1;
        a.drawer.slide(a.nav,0f);assert host.closes==1 && r1.requests==0;
        a.drawer.slide(a.nav,.5f);a.drawer.opened();a.drawer.frame();
        assert host.pushes==2 && r1.requests==1 && r2.requests==0 && stale.requests==0;
        assert AndroidViewFocusBackground.drawn==r1;
        r2.requestFocus();a.drawer.frame();assert r1.requests==1 && AndroidViewFocusBackground.drawn==r2;
        a.drawer.slide(a.nav,0f);assert host.closes==1;
        a.drawer.closed();assert host.closes==2 && AndroidViewFocusBackground.drawn==null;
        a.drawer.active=null;a.drawer.touch=true;a.drawer.opened();a.drawer.frame();assert r1.requests==1;
        a.drawer.closed();a.drawer.touch=false;a.drawer.active=null;r1.visible=false;
        a.drawer.opened();a.drawer.frame();assert r2.requests==2;
        a.drawer.attach.onViewDetachedFromWindow(a.drawer);assert a.drawer.U.isEmpty() && host.current==null;
    }
}
"""

class DrawerTest(unittest.TestCase):
    def test_live_owner_and_native_focus(self):
        with tempfile.TemporaryDirectory() as temp:
            out = Path(temp)
            sources = list(MAIN.rglob("*.java"))
            for name, content in {**STUBS, PACKAGE+".DrawerFixture":FIXTURE}.items():
                package, simple = name.rsplit(".", 1)
                p = out / (simple + ".java")
                p.write_text("package " + package + ";\n" + content)
                sources.append(p)
            sources.append(ANDROID / "tv/applemusic/navigation/compose/NativeNavigationDrawer.java")
            subprocess.run(["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-d", str(out),
                            *map(str, sources)], check=True)
            subprocess.run(["java", "-ea", "-cp", str(out), PACKAGE+".DrawerFixture"], check=True)

if __name__ == "__main__":
    unittest.main()
