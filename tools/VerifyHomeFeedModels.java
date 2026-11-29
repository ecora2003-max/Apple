import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.key.MethodKey;
import java.io.File;
import java.util.HashMap;
import java.util.Map;

/** Checks the actual model-to-callback contracts used by HomeFeedModels on the pinned DEX. */
class VerifyHomeFeedModels {
    static final String C = "Lcom/apple/android/music/listennow/ListenNowEpoxyController";
    static final String P = "Lcom/apple/android/music/";
    static final String BIND = "->onModelBound(Lcom/airbnb/epoxy/w;Ljava/lang/Object;I)V";
    static final String LONG_CLICK = "Landroid/view/View;->setOnLongClickListener(Landroid/view/View$OnLongClickListener;)V";
    static final String CLICK = "Landroid/view/View;->setOnClickListener(Landroid/view/View$OnClickListener;)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("classes2.dex required");
        try (DexFile dex = DexFile.read(new File(args[0]))) {
            Map<String, DexClass> classes = new HashMap<>();
            var it = dex.getDexClasses();
            while (it.hasNext()) {
                DexClass cls = it.next();
                String key = cls.getKey().toString();
                if (key.startsWith(C) || key.equals(P + "v1;") || key.equals(P + "M0;")
                        || key.equals(P + "N0;") || key.equals(P + "r1;") || key.equals("Lc8/a;")) {
                    classes.put(key, cls);
                }
            }
            has(classes.get(C + "$n;").toSmaliString(), ".super Lc8/a;");
            has(classes.get(C + "$F;").toSmaliString(), ".super Lc8/a;");
            has(classes.get(C + "$Z;").toSmaliString(), ".super " + P + "r1;");
            has(classes.get("Lc8/a;").toSmaliString(), ".field public H:Ljava/lang/String;", ".field public W:Ljava/util/ArrayList;");
            has(method(dex, C + "$Q;" + BIND), CLICK, LONG_CLICK);
            has(method(dex, C + "$N;" + BIND), CLICK, LONG_CLICK);
            checkCard(dex, classes, "v1", "m", "Ne;->c0:", "0x7f0d0770");
            checkCard(dex, classes, "M0", "y", "Ab;->Y:", "0x7f0d04b5");
            checkCard(dex, classes, "N0", "C", "Cb;->Y:", "0x7f0d04b6");
            checkCard(dex, classes, "r1", "X", "se;->X:", "0x7f0d0763");
            has(method(dex, C + ";->buildCircleCoverShelf(Lcom/apple/android/music/mediaapi/models/Recommendation;ILcom/apple/android/music/common/V0;)V"),
                    C + "$n;", C + "$m;", P + "v1;->k:", "Lc8/a;->E(Ljava/lang/String;)", "Lc8/a;->F(Ljava/util/ArrayList;)");
            has(method(dex, C + ";->buildPowerSwoosh(Lcom/apple/android/music/mediaapi/models/Recommendation;Ljava/util/Map;Ljava/util/Map;ILcom/apple/android/music/common/V0;ZZ)Z"),
                    C + "$F;", C + "$y;", C + "$C;", P + "M0;->k:", P + "N0;->k:", "Lc8/a;->F(Ljava/util/ArrayList;)");
            has(method(dex, C + ";->buildSuperHero(Lcom/apple/android/music/mediaapi/models/Recommendation;Ljava/util/Map;Ljava/util/Map;ILcom/apple/android/music/common/V0;Z)V"),
                    C + "$Z;", C + "$X;", P + "r1;->k:", "Lcom/airbnb/epoxy/Y;->add(Lcom/airbnb/epoxy/w;)");
            System.out.println("Verified 4 native Home action models, producers and original listener bindings.");
        }
    }
    static void checkCard(DexFile dex, Map<String, DexClass> classes, String model, String cb, String field, String layout) {
        has(classes.get(P + model + ";").toSmaliString(), ".field public k:", layout);
        has(method(dex, C + "$" + cb + ";" + BIND), "Lq8/" + field, CLICK, LONG_CLICK);
    }
    static String method(DexFile dex, String signature) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (method == null) throw new IllegalStateException("Missing pinned Home model method");
        return method.toSmaliString();
    }
    static void has(String value, String... required) {
        for (String part : required) if (!value.contains(part)) throw new IllegalStateException("Missing Home contract: " + part);
    }
}
