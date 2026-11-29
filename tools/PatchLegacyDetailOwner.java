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

/** Binds legacy collections at their verified Epoxy adapter installation. */
class PatchLegacyDetailOwner {
    private static final String FRAGMENTS = "Lcom/apple/android/music/collection/mediaapi/fragment/";
    private static final String BRIDGE = "Ltv/applemusic/navigation/detail/LegacyDetailOwner;->";
    private static final MethodKey SET_ADAPTER = MethodKey.parse(
            "Lcom/apple/android/music/common/recyclerview/ExclusiveViewPoolEpoxyRecyclerView;->setAdapter(Landroidx/recyclerview/widget/RecyclerView$f;)V");
    private static final MethodKey ATTACH = MethodKey.parse(BRIDGE
            + "adapterAssigned(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V");
    private static final MethodKey DETACH = MethodKey.parse(BRIDGE + "detach(Ljava/lang/Object;)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            install(dex, "AlbumFragment", 0xa2, 1, 3, "v4, v1, v3");
            install(dex, "PlaylistFragment", 0xcf, 0, 4, "p0, v0, v4");
            dex.refreshFull();
            try (var output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void install(DexFile dex, String owner, int address, int recycler,
            int adapter, String operands) throws Exception {
        DexMethod created = require(dex, owner, "onActivityCreated(Landroid/os/Bundle;)V", 14);
        Iterator<DexInstruction> calls = created.getInstructionsIfMethodKey(SET_ADAPTER::equals);
        if (!calls.hasNext()) throw new IllegalStateException("Missing " + owner + " adapter assignment");
        DexInstruction call = calls.next();
        if (calls.hasNext() || call.getAddress() != address || !call.is(Opcode.INVOKE_VIRTUAL)
                || !Arrays.equals(call.getRegisters(), new int[]{recycler, adapter})) {
            throw new IllegalStateException("Changed " + owner + " adapter contract");
        }
        rewrite(created, "    invoke-virtual {v" + recycler + ", v" + adapter + "}, " + SET_ADAPTER,
                "\n    invoke-static {" + operands + "}, " + ATTACH);
        rewrite(require(dex, owner, "onDestroyView()V", 4),
                "    .locals 3", "\n    invoke-static {p0}, " + DETACH);
    }

    private static DexMethod require(DexFile dex, String owner, String signature, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(FRAGMENTS + owner + ";->" + signature));
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(ATTACH::equals).hasNext()
                || method.getInstructionsIfMethodKey(DETACH::equals).hasNext()) {
            throw new IllegalStateException("Unexpected or already patched " + owner + " method: " + signature);
        }
        return method;
    }

    private static void rewrite(DexMethod method, String marker, String addition) throws Exception {
        String smali = method.toSmaliString();
        int split = smali.indexOf(marker);
        if (split < 0 || smali.indexOf(marker, split + 1) >= 0) {
            throw new IllegalStateException("Missing or ambiguous legacy collection insertion point");
        }
        split += marker.length();
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(smali.substring(0, split) + addition + "\n" +
                smali.substring(split))).clearDebug();
    }
}
