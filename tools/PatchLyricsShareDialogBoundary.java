import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.smali.SmaliReader;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/** Observes the verified native Lyrics Share root without replacing its window or key listeners. */
class PatchLyricsShareDialogBoundary {
    private static final String FRAGMENT = "Lcom/apple/android/music/common/actionsheet/lyrics/ShareLyricsActionSheetFragment;";
    private static final String CREATE =
            "->onCreateView(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;";
    private static final String OBSERVER = "Landroid/view/View;->getViewTreeObserver()Landroid/view/ViewTreeObserver;";
    private static final String OBSERVE = "    invoke-virtual {v1}, " + OBSERVER + "\n";
    private static final String HOOK = "    invoke-static {v0, v1}, "
            + "Ltv/applemusic/navigation/player/LyricsShareDialogBoundary;->attach(Ljava/lang/Object;Landroid/view/View;)V\n";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Preceding classes2.dex and new output required");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(MethodKey.parse(FRAGMENT + CREATE));
            if (method == null || method.getRegistersCount() != 20)
                throw new IllegalStateException("Unexpected Lyrics Share factory");
            require(method, 0x23e, Opcode.IGET_OBJECT, FRAGMENT + "->M:Lq8/w5;", 1, 0);
            require(method, 0x242, Opcode.IGET_OBJECT, "Landroidx/databinding/ViewDataBinding;->d:Landroid/view/View;", 1, 1);
            require(method, 0x244, Opcode.INVOKE_VIRTUAL, OBSERVER, 1);
            String original = method.toSmaliString();
            int position = original.indexOf(OBSERVE);
            if (position < 0 || position != original.lastIndexOf(OBSERVE))
                throw new IllegalStateException("Missing or ambiguous Lyrics Share root observer");
            DexClass owner = method.getDexClass();
            method.removeSelf();
            owner.parseMethod(SmaliReader.of(original.substring(0, position) + HOOK + original.substring(position)))
                    .clearDebug();
            dex.refreshFull();
            try (OutputStream out = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(out);
            }
        }
    }

    private static void require(DexMethod method, int pc, Opcode<?> opcode, String reference, int... registers) {
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc && instruction.is(opcode)
                    && reference.equals(instruction.getKey().toString())
                    && Arrays.equals(instruction.getRegisters(), registers)) return;
        }
        throw new IllegalStateException("Unexpected Lyrics Share instruction at " + pc);
    }
}
