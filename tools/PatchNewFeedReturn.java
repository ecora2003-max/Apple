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

/** Captures the native New card origin before the original delegated action. */
class PatchNewFeedReturn {
    private static final MethodKey CLICK = MethodKey.parse("LO9/d;->invoke()Ljava/lang/Object;");
    private static final MethodKey HOOK = MethodKey.parse(
            "Ltv/applemusic/navigation/feed/NewEditorialShelfOwner;->beforeCardAction(Ljava/lang/Object;)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input2.dex output2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod action = dex.getDeclaredMethod(CLICK);
            if (action == null || action.getRegistersCount() != 4
                    || action.getInstructionsIfMethodKey(HOOK::equals).hasNext()
                    || !action.getInstructions().hasNext()) {
                throw new IllegalStateException("Unexpected native New card callback");
            }
            DexInstruction anchor = action.getInstructions().next();
            if (anchor.getAddress() != 0 || !anchor.is(Opcode.IGET)
                    || !FieldKey.parse("LO9/d;->b:I").equals(anchor.getKey())
                    || !Arrays.equals(anchor.getRegisters(), new int[]{0, 3})) {
                throw new IllegalStateException("Native New card callback changed");
            }
            DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
            hook.setKey(HOOK);
            hook.setRegisters(new int[]{3});
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }
}
