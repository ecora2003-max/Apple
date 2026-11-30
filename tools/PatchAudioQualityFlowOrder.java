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

/** Observe the original Material button groups once their normal measurement has finished. */
class PatchAudioQualityFlowOrder {
    private static final String FLOW = "Lw0/j;";
    private static final MethodKey MEASURED = MethodKey.parse(
            "Ltv/applemusic/navigation/settings/AudioQualityConfirmationOwner;->measured("
                    + "Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey FLUSH = MethodKey.parse(FLOW + "->a("
            + "Ljava/util/ArrayList;Lkotlin/jvm/internal/D;Lm1/d0;Ljava/util/ArrayList;Ljava/util/ArrayList;"
            + "Lkotlin/jvm/internal/D;Ljava/util/ArrayList;Lkotlin/jvm/internal/D;Lkotlin/jvm/internal/D;)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod measure = dex.getDeclaredMethod(
                    MethodKey.parse(FLOW + "->h(Lm1/d0;Ljava/util/List;J)Lm1/b0;"));
            if (measure == null || measure.getRegistersCount() != 22
                    || measure.getInstructionsIfMethodKey(MEASURED::equals).hasNext())
                throw new IllegalStateException("Unexpected native dialog FlowRow measure");
            DexMethod flush = dex.getDeclaredMethod(FLUSH);
            check(at(flush, 0x16), Opcode.INVOKE_VIRTUAL,
                    MethodKey.parse("Ljava/util/ArrayList;->add(ILjava/lang/Object;)V"), 2,0,4);
            check(at(measure, 0x3e), Opcode.INVOKE_INTERFACE, MethodKey.parse("Lm1/Z;->z(J)Lm1/y0;"), 12,13,14);
            check(at(measure, 0x9a), Opcode.INVOKE_STATIC_RANGE, FLUSH, 0,1,2,3,4,5,6,7,8);
            DexInstruction placement = at(measure, 0xb1);
            check(placement, Opcode.NEW_INSTANCE, TypeKey.parse("Lw0/i;"), 4);
            check(at(measure, 0xb5), Opcode.INVOKE_DIRECT,
                    MethodKey.parse("Lw0/i;-><init>(Ljava/util/ArrayList;Lm1/d0;ILjava/util/ArrayList;)V"), 4,0,2,3,6);
            // The original row-height accumulator in v5 has finished and is overwritten at 0xb3.
            DexInstruction copy = placement.createPrevious(false, Opcode.MOVE_OBJECT_FROM16);
            copy.setRegisters(new int[] {5,19});
            DexInstruction hook = copy.createNext(Opcode.INVOKE_STATIC);
            hook.setRegisters(new int[] {2,5,0});
            hook.setKey(MEASURED);
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int address) {
        if (method != null) {
            for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
                DexInstruction current = it.next();
                if (current.getAddress() == address) return current;
            }
        }
        throw new IllegalStateException("Missing native dialog FlowRow anchor");
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || !key.equals(instruction.getKey())) {
            throw new IllegalStateException("Native dialog FlowRow measure shifted");
        }
    }
}
