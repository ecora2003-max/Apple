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

/** Reads the original New LazyColumn renderer and state before its children are composed. */
class PatchNewEditorialPage {
    private static final String NEW_TAB = "Lcom/apple/android/music/newtab/";
    private static final MethodKey PAGE = MethodKey.parse(NEW_TAB
            + "e;->a(" + NEW_TAB + "f;Lpi/p;Lpi/q;Lpi/q;Lpi/a;Lpi/a;LYb/g;Lz0/m;I)V");
    private static final MethodKey END = MethodKey.parse("Lz0/o;->Y(Z)V");
    private static final MethodKey LAZY_COLUMN = MethodKey.parse(
            "LU/d;->a(LO0/i;LU/P;LS/K0;LS/d$m;LO0/e$a;LO/C;ZLK/V0;Lpi/l;Lz0/m;II)V");
    private static final MethodKey HOOK = MethodKey.parse("Ltv/applemusic/navigation/feed/NewEditorialShelfOwner;"
            + "->page(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input2.dex output2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod page = dex.getDeclaredMethod(PAGE);
            if (page == null || page.getRegistersCount() != 33 || page.getInstructionsIfMethodKey(HOOK::equals).hasNext()) {
                throw new IllegalStateException("Unexpected native New page method");
            }
            DexInstruction renderer = at(page, 0x1f0);
            DexInstruction before = at(page, 0x1f3);
            DexInstruction column = at(page, 0x20a);
            if (!renderer.is(Opcode.CHECK_CAST) || !TypeKey.parse("Lpi/l;").equals(renderer.getKey())
                    || !Arrays.equals(renderer.getRegisters(), new int[]{6})
                    || !before.is(Opcode.INVOKE_VIRTUAL) || !END.equals(before.getKeyAsMethod())
                    || !Arrays.equals(before.getRegisters(), new int[]{11, 0})
                    || !column.is(Opcode.INVOKE_STATIC_RANGE) || !LAZY_COLUMN.equals(column.getKeyAsMethod())
                    || !Arrays.equals(column.getRegisters(), new int[]{11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22})) {
                throw new IllegalStateException("Missing original New LazyColumn binding");
            }
            DexInstruction hook = before.createPrevious(false, Opcode.INVOKE_STATIC);
            hook.setKey(HOOK);
            hook.setRegisters(new int[]{6, 12, 11});
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int pc) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing native New LazyColumn anchor " + Integer.toHexString(pc));
    }
}
