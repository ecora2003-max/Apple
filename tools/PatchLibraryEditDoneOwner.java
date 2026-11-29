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

/** Registers the two original Library edit-mode Done buttons in the existing shared top row. */
class PatchLibraryEditDoneOwner {
    private static final MethodKey TOOLBAR = MethodKey.parse(
            "Lcom/apple/android/music/library3/LibraryComposeContentFragment;->v1(Ljava/util/List;Lz0/m;I)V");
    private static final MethodKey BUTTON = MethodKey.parse(
            "LAa/C;->f(LO0/i;LS/I0;Ljava/lang/String;Lb1/d;LV0/z;Lpi/a;Lz0/m;II)V");
    private static final MethodKey TAG_DONE = MethodKey.parse("Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;"
            + "->libraryEditDone(Ljava/lang/Object;Ljava/lang/Object;)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input2.dex output2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod toolbar = dex.getDeclaredMethod(TOOLBAR);
            if (toolbar == null || toolbar.getRegistersCount() != 31
                    || toolbar.getInstructionsIfMethodKey(TAG_DONE::equals).hasNext()) {
                throw new IllegalStateException("Unexpected native Library edit toolbar");
            }
            DexInstruction categories = anchor(toolbar, 0x193);
            DexInstruction pins = anchor(toolbar, 0x1ef);
            tag(categories);
            tag(pins);
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexInstruction anchor(DexMethod method, int pc) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == pc && instruction.is(Opcode.INVOKE_VIRTUAL_RANGE)
                    && BUTTON.equals(instruction.getKeyAsMethod())
                    && Arrays.equals(instruction.getRegisters(), new int[]{4, 5, 6, 7, 8, 9, 10, 11, 12, 13})) {
                return instruction;
            }
        }
        throw new IllegalStateException("Missing native Library Done anchor at " + Integer.toHexString(pc));
    }

    private static void tag(DexInstruction button) {
        DexInstruction hook = button.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setKey(TAG_DONE);
        hook.setRegisters(new int[]{0, 10});
    }
}
