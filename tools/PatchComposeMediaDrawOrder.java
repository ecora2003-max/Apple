import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/** Modify only the array consumed by the original InnerNodeCoordinator draw loop. */
final class PatchComposeMediaDrawOrder {
    static final MethodKey DRAW = MethodKey.parse("Lo1/v;->Q1(LV0/x;LY0/e;)V");
    static final MethodKey BRIDGE = MethodKey.parse("Ltv/applemusic/navigation/compose/ComposeMediaStack;"
            + "->drawOrder([Ljava/lang/Object;ILjava/lang/Object;)[Ljava/lang/Object;");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(DRAW);
            if (method == null || method.getRegistersCount() != 11 || method.getInstructionsIfMethodKey(BRIDGE::equals).hasNext())
                throw new IllegalStateException("Unexpected or already patched native draw method");
            method.getDefinition().getOrCreateCodeItem();
            at(method, 0x6, Opcode.INVOKE_VIRTUAL, "Lo1/C;->J()LB0/c;", 0);
            at(method, 0x9, Opcode.MOVE_RESULT_OBJECT, null, 0);
            at(method, 0xa, Opcode.IGET_OBJECT, "LB0/c;->a:[Ljava/lang/Object;", 2, 0);
            DexInstruction size = at(method, 0xc, Opcode.IGET, "LB0/c;->c:I", 0, 0);
            at(method, 0xf, Opcode.IF_GE, null, 3, 0);
            at(method, 0x11, Opcode.AGET_OBJECT, null, 4, 2, 3);
            at(method, 0x15, Opcode.INVOKE_VIRTUAL, "Lo1/C;->h()Z", 4);
            at(method, 0x1b, Opcode.INVOKE_VIRTUAL, "Lo1/C;->s(LV0/x;LY0/e;)V", 4, 9, 10);
            DexInstruction hook = size.createNext(false, Opcode.INVOKE_STATIC);
            hook.setKey(BRIDGE);
            hook.setRegisters(new int[]{2, 0, 8});
            hook.createNext(false, Opcode.MOVE_RESULT_OBJECT).setRegister(2);
            dex.refreshFull();
            try (var out = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) { dex.write(out); }
        }
    }

    private static DexInstruction at(DexMethod method, int pc, Opcode opcode, String key, int... regs) {
        for (var it = method.getInstructions(); it.hasNext();) {
            DexInstruction ins = it.next();
            if (ins.getAddress() == pc && ins.is(opcode) && Arrays.equals(regs, ins.getRegisters())
                    && (key == null || key.equals(ins.getKey().toString()))) return ins;
        }
        throw new IllegalStateException("Unexpected native draw instruction at " + Integer.toHexString(pc));
    }
}
