import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.smali.SmaliReader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Composable hooks at each actual ListenNow controller assignment and destroy. */
class PatchHomeContentOwner {
    private static final String FRAGMENT = "Lcom/apple/android/music/listennow/ListenNowFragment;->";
    private static final String BRIDGE = "Ltv/applemusic/navigation/content/HomeContentOwner;->";
    private static final MethodKey CONTROLLER = MethodKey.parse(
            "Lcom/airbnb/epoxy/EpoxyRecyclerView;->setController(Lcom/airbnb/epoxy/r;)V");
    private static final MethodKey ATTACH = MethodKey.parse(BRIDGE
            + "controllerAssigned(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V");
    private static final MethodKey DETACH = MethodKey.parse(BRIDGE + "detach(Ljava/lang/Object;)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            insert(dex, "onCreateView(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;",
                    18, 0x9f, 14, 0, 8, "p0, v0, v8");
            insert(dex, "E1()V", 6, 0x15, 5, 3, 0, "p0, v3, v0");
            insert(dex, "z1()V", 8, 0x68, 7, 5, 1, "p0, v5, v1");
            DexMethod destroy = require(dex, "onDestroyView()V", 3);
            rewrite(destroy, "    .locals 2", "\n    invoke-static {p0}, " + DETACH);
            dex.refreshFull();
            try (var output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void insert(DexFile dex, String signature, int registers, int address,
            int fragment, int recycler, int controller, String operands) throws Exception {
        DexMethod method = require(dex, signature, registers);
        Iterator<DexInstruction> calls = method.getInstructionsIfMethodKey(CONTROLLER::equals);
        if (!calls.hasNext()) throw new IllegalStateException("Missing ListenNow controller call: " + signature);
        DexInstruction call = calls.next();
        if (calls.hasNext() || call.getAddress() != address || !call.is(Opcode.INVOKE_VIRTUAL)
                || !Arrays.equals(call.getRegisters(), new int[]{recycler, controller}) || fragment > 15) {
            throw new IllegalStateException("Changed ListenNow controller contract: " + signature);
        }
        rewrite(method, "    invoke-virtual {v" + recycler + ", v" + controller + "}, " + CONTROLLER,
                "\n    invoke-static {" + operands + "}, " + ATTACH);
    }

    private static DexMethod require(DexFile dex, String signature, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(FRAGMENT + signature));
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(ATTACH::equals).hasNext()
                || method.getInstructionsIfMethodKey(DETACH::equals).hasNext()) {
            throw new IllegalStateException("Unexpected or already patched ListenNow method: " + signature);
        }
        return method;
    }

    private static void rewrite(DexMethod method, String marker, String addition) throws Exception {
        String smali = method.toSmaliString();
        int split = smali.indexOf(marker);
        if (split < 0 || smali.indexOf(marker, split + 1) >= 0) {
            throw new IllegalStateException("Missing or ambiguous ListenNow insertion point");
        }
        split += marker.length();
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(smali.substring(0, split) + addition + "\n" +
                smali.substring(split))).clearDebug();
    }
}
