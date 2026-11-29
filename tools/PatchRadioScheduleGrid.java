import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Tags the actual native click continuation of the Radio schedule's grid variant. */
class PatchRadioScheduleGrid {
    private static final MethodKey PRODUCER = MethodKey.parse("Loa/i;->invoke(Ljava/lang/Object;)Ljava/lang/Object;");
    private static final MethodKey GRID = MethodKey.parse(
            "LRb/G3;->a(LU/H;LO0/i;ILjava/util/List;Ljava/lang/String;Lpi/q;Lpi/p;I)V");
    private static final MethodKey HOOK = MethodKey.parse("Ltv/applemusic/navigation/feed/RadioScheduleOwner;"
            + "->gridClick(Ljava/lang/Object;Ljava/lang/Object;)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(PRODUCER);
            if (method == null || method.getRegistersCount() != 12
                    || method.getInstructionsIfMethodKey(HOOK::equals).hasNext()) {
                throw new IllegalStateException("Unexpected native schedule grid model method");
            }
            for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
                DexInstruction call = it.next();
                if (call.getAddress() == 0x38 && call.is(Opcode.INVOKE_STATIC_RANGE)
                        && GRID.equals(call.getKeyAsMethod())
                        && Arrays.equals(call.getRegisters(), new int[]{1, 2, 3, 4, 5, 6, 7, 8})) {
                    DexInstruction hook = call.createPrevious(false, Opcode.INVOKE_STATIC);
                    hook.setKey(HOOK);
                    hook.setRegisters(new int[]{10, 6});
                    dex.refreshFull();
                    try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                        dex.write(output);
                    }
                    return;
                }
            }
            throw new IllegalStateException("Missing native schedule grid callback");
        }
    }
}
