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

/** Transfers a shared-top leading tag to the actual native clickable's remembered wrapper. */
class PatchTopLeadingAction {
    private static final MethodKey DISMISS = MethodKey.parse("LAa/C;->c(LO0/i;LS/I0;Lb1/d;Lpi/a;Lz0/m;I)V");
    private static final String TOP = "Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;->";
    private static final MethodKey TRANSFER = MethodKey.parse(TOP + "wrapLeading(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey LEADING = MethodKey.parse("LAa/w;->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
    private static final MethodKey BUTTON = MethodKey.parse("LAa/C;->e(LO0/i;LS/I0;Lpi/a;LV0/z;LH0/h;Lz0/m;II)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            checkCall(at(dex.getDeclaredMethod(LEADING), 0x4c), Opcode.INVOKE_STATIC,
                    TOP + "leading(Ljava/lang/Object;Ljava/lang/Object;)V", 7,4);
            checkCall(at(dex.getDeclaredMethod(BUTTON), 0x26f), Opcode.INVOKE_STATIC,
                    TOP + "decorateSide(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", 4,9,13);
            DexMethod method = dex.getDeclaredMethod(DISMISS);
            if (method == null || method.getRegistersCount() != 23
                    || method.getInstructionsIfMethodKey(TRANSFER::equals).hasNext()) {
                throw new IllegalStateException("Unexpected original toolbar method");
            }
            checkCall(at(method, 0x8a), Opcode.INVOKE_DIRECT,
                    "LAa/u;-><init>(Ljava/lang/Object;ILjava/lang/Object;)V", 7,5,6,1);
            DexInstruction wrapper = at(method, 0x91);
            if (!wrapper.is(Opcode.CHECK_CAST) || !"Lpi/a;".equals(String.valueOf(wrapper.getKey()))
                    || !Arrays.equals(wrapper.getRegisters(), new int[]{12})) {
                throw new IllegalStateException("Native toolbar callback wrapper changed");
            }
            DexInstruction anchor = at(method, 0x93);
            checkCall(anchor, Opcode.INVOKE_VIRTUAL, "Lz0/o;->Y(Z)V", 13,8);
            DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
            hook.setRegisters(new int[]{5,12});
            hook.setKey(TRANSFER);
            dex.refreshFull();
            try (OutputStream stream = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(stream);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int address) {
        if (method == null) throw new IllegalStateException("Missing native shared-toolbar method");
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing original toolbar instruction at " + address);
    }

    private static void checkCall(DexInstruction instruction, Opcode opcode, String reference, int... registers) {
        if (!instruction.is(opcode) || !MethodKey.parse(reference).equals(instruction.getKeyAsMethod())
                || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Native toolbar callback contract changed at " + instruction.getAddress());
        }
    }
}
