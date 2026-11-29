import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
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

/** Bind the actual legacy preference view after its adapter has been assigned. */
class PatchAtmosPreferenceOwner {
    private static final String BASE = "Lcom/apple/android/music/settings/fragment/BasePreferenceFragment;";
    private static final String LIFECYCLE = "onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final MethodKey ATTACH = MethodKey.parse(
            "Ltv/applemusic/navigation/settings/AtmosPreferenceOwner;->attach(Ljava/lang/Object;Landroid/view/View;)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(MethodKey.parse(BASE + "->" + LIFECYCLE));
            if (method == null || method.getRegistersCount() != 7
                    || method.getInstructionsIfMethodKey(ATTACH::equals).hasNext()) {
                throw new IllegalStateException("Unexpected Atmos preference parent lifecycle");
            }
            check(at(method, 5), Opcode.INVOKE_SUPER, MethodKey.parse("Landroidx/preference/b;->" + LIFECYCLE), 4,5,6);
            DexInstruction anchor = at(method, 8);
            check(anchor, Opcode.IGET_OBJECT, FieldKey.parse(BASE + "->j:Landroidx/lifecycle/e0;"), 6,4);
            DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
            hook.setKey(ATTACH);
            hook.setRegisters(new int[] {4,5});
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int address) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing Atmos preference lifecycle anchor");
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || !key.equals(instruction.getKey())) {
            throw new IllegalStateException("Original Atmos preference lifecycle changed");
        }
    }
}
