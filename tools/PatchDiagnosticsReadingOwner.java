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

/** Bind the existing native vertical diagnostics ScrollState and modifier. */
class PatchDiagnosticsReadingOwner {
    private static final String FRAGMENT = "Lcom/apple/android/music/settings2/fragment/DiagnosticsFragment;";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final MethodKey DECORATE = MethodKey.parse(
            "Ltv/applemusic/navigation/settings/DiagnosticsReadingOwner;->decorate(" + OBJECT.repeat(4) + ")" + OBJECT);

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod page = dex.getDeclaredMethod(MethodKey.parse(FRAGMENT + "->PageContent(Lz0/m;I)V"));
            if (page == null || page.getRegistersCount() != 32 || page.getInstructionsIfMethodKey(DECORATE::equals).hasNext())
                throw new IllegalStateException("Unexpected native diagnostics page");
            check(at(page, 0), Opcode.MOVE_OBJECT_FROM16, null, 0,29);
            check(at(page, 0x6a), Opcode.INVOKE_STATIC, MethodKey.parse("LK/e1;->b(Lz0/m;)LK/j1;"), 3);
            check(at(page, 0x6d), Opcode.MOVE_RESULT_OBJECT, null, 4);
            DexInstruction modifier = at(page, 0x6f);
            check(modifier, Opcode.INVOKE_STATIC, MethodKey.parse("LK/e1;->c(LO0/i;LK/j1;ZZ)LO0/i;"), 1,4,8,8);
            DexInstruction hook = modifier.createPrevious(false, Opcode.INVOKE_STATIC);
            hook.setRegisters(new int[] {1,0,4,3});
            hook.setKey(DECORATE);
            DexInstruction result = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(1);
            DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
            cast.setRegister(1);
            cast.setKey(TypeKey.parse("LO0/i;"));
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int address) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction current = it.next();
            if (current.getAddress() == address) return current;
        }
        throw new IllegalStateException("Missing diagnostics anchor");
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || key != null && !key.equals(instruction.getKey()))
            throw new IllegalStateException("Native diagnostics contract shifted");
    }
}
