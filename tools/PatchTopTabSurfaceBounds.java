import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.key.TypeKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Observe the real text button surface after the hit-target sizing and native shape modifier. */
class PatchTopTabSurfaceBounds {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input1.dex output1.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(MethodKey.parse("Lw0/l5;->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
            if (method == null || method.getRegistersCount() != 23) throw new IllegalStateException("Expected original button");
            check(method, 0x43, Opcode.INVOKE_STATIC_RANGE, "Lw0/k5;->d(LO0/i;LV0/g0;JLK/K;F)LO0/i;", 7,8,9,10,11,12);
            check(method, 0x57, Opcode.IGET_OBJECT, "Lw0/l5;->h:Lpi/a;", 3,0);
            DexInstruction anchor = check(method, 0x5d, Opcode.INVOKE_STATIC_RANGE,
                    "LK/S;->b(LO0/i;LQ/k;LK/F0;ZLw1/l;Lpi/a;I)LO0/i;", 13,14,15,16,17,18,19);
            DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
            hook.setRegisters(new int[]{13,3,1});
            hook.setKey(MethodKey.parse("Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;"
                    + "->tabSurface(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"));
            DexInstruction result = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(13);
            DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
            cast.setRegister(13);
            cast.setKey(TypeKey.parse("LO0/i;"));
            dex.refreshFull();
            try (OutputStream stream = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(stream);
            }
        }
    }

    private static DexInstruction check(DexMethod method, int pc, Opcode opcode, String reference, int... registers) {
        DexInstruction ins = at(method, pc);
        if (ins == null || !ins.is(opcode) || !reference.equals(String.valueOf(ins.getKey()))
                || !Arrays.equals(ins.getRegisters(), registers)) throw new IllegalStateException("Unexpected surface at " + pc);
        return ins;
    }

    private static DexInstruction at(DexMethod method, int pc) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction ins = it.next();
            if (ins.getAddress() == pc) return ins;
        }
        throw new IllegalStateException("Missing instruction at " + Integer.toHexString(pc));
    }
}
