import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.smali.SmaliReader;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/** Guard only the native timer and recycler visibility decisions in the held TV lyrics controls. */
class PatchLyricsControlsAutohide {
    private static final String P = "Lcom/apple/android/music/player/fragment/";
    private static final String OWNER = "Ltv/applemusic/navigation/player/LyricsPanelOwner;->";
    private static final MethodKey ANIMATE = MethodKey.parse(P + "d;->N1(I[I)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input2.dex output2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            guard(dex, P + "d$b;->run()V", 3, 0x14, new int[]{2,1,0}, 0x10,
                    Opcode.CONST_4, new int[]{0}, "holdNativeTimer(Ljava/lang/Object;)Z", new int[]{2}, 0, 0x17);
            guard(dex, P + "a;->c(Landroidx/recyclerview/widget/RecyclerView;II)V", 8, 0x9a,
                    new int[]{4,2,5}, 0x9a, Opcode.INVOKE_VIRTUAL, new int[]{4,2,5},
                    "holdNativeVisibility(Ljava/lang/Object;I)Z", new int[]{4,2}, 1, 0x9d);
            dex.refreshFull();
            try (var stream = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(stream);
            }
        }
    }

    private static void guard(DexFile dex, String signature, int registers, int callPc, int[] originalRegisters,
            int insertionPc, Opcode opcode, int[] anchorRegisters, String hookSignature, int[] hookRegisters,
            int scratch, int returnPc) throws IOException {
        MethodKey hook = MethodKey.parse(OWNER + hookSignature);
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(hook::equals).hasNext()) {
            throw new IllegalStateException("Unexpected or already patched lyrics owner");
        }
        DexInstruction original = at(method, callPc, Opcode.INVOKE_VIRTUAL, originalRegisters);
        if (!ANIMATE.equals(original.getKeyAsMethod())) throw new IllegalStateException("Native animator mismatch");
        at(method, returnPc, Opcode.RETURN_VOID);
        at(method, insertionPc, opcode, anchorRegisters);
        String marker = insertionPc == callPc ? "    invoke-virtual {p0, v2, p1}, " + ANIMATE + "\n"
                : "    const/4 v0, 0x0\n";
        String callRegisters = hookRegisters.length == 1 ? "p0" : "p0, v2";
        String body = method.toSmaliString();
        String end = "    return-void";
        if (body.indexOf(marker) < 0 || body.indexOf(marker) != body.lastIndexOf(marker)
                || body.indexOf(end) < 0 || body.indexOf(end) != body.lastIndexOf(end)) {
            throw new IllegalStateException("Native lyrics guard anchor changed");
        }
        body = body.replace(end, "    :tv_lyrics_return\n" + end).replace(marker,
                "    invoke-static {" + callRegisters + "}, " + hook + "\n"
                + "    move-result v" + scratch + "\n"
                + "    if-nez v" + scratch + ", :tv_lyrics_return\n" + marker);
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(body)).clearDebug();
    }

    private static DexInstruction at(DexMethod method, int pc, Opcode opcode, int... registers) {
        var it = method.getInstructions();
        while (it.hasNext()) {
            DexInstruction ins = it.next();
            if (ins.getAddress() == pc && ins.is(opcode) && (registers.length == 0 || Arrays.equals(ins.getRegisters(), registers))) return ins;
        }
        throw new IllegalStateException("Expected original lyrics instruction at " + pc);
    }
}
