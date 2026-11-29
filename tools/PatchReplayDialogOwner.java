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

/** Binds the native Replay close button and the original, already-parented Replay WebView. */
class PatchReplayDialogOwner {
    private static final String FRAGMENT = "Lcom/apple/android/music/replay/ReplayFragment;";
    private static final MethodKey CREATE = MethodKey.parse(FRAGMENT
            + "->onCreateView(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;");
    private static final MethodKey ATTACH = MethodKey.parse("Ltv/applemusic/navigation/replay/ReplayDialogOwner;"
            + "->attach(Ljava/lang/Object;Landroid/view/View;Landroid/webkit/WebView;)V");
    private static final FieldKey WEB = FieldKey.parse(FRAGMENT + "->b:Lcom/apple/android/music/replay/c;");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod create = dex.getDeclaredMethod(CREATE);
            if (create == null || create.getRegistersCount() != 8
                    || create.getInstructionsIfMethodKey(ATTACH::equals).hasNext()) {
                throw new IllegalStateException("Unexpected Replay creation method");
            }
            check(at(create, 0x72), Opcode.IGET_OBJECT, WEB, 7, 4);
            check(at(create, 0x7a), Opcode.INVOKE_VIRTUAL, MethodKey.parse(
                    "Landroid/view/ViewGroup;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V"),
                    6, 7, 0);
            check(at(create, 0x7d), Opcode.IGET_OBJECT,
                    FieldKey.parse("Lq8/Vb;->Z:Landroid/widget/FrameLayout;"), 6, 5);
            DexInstruction close = at(create, 0x85);
            check(close, Opcode.INVOKE_VIRTUAL, MethodKey.parse(
                    "Landroid/view/View;->setOnClickListener(Landroid/view/View$OnClickListener;)V"), 6, 7);
            check(close.getNext(), Opcode.INVOKE_VIRTUAL, MethodKey.parse(
                    "Landroidx/fragment/app/n;->getArguments()Landroid/os/Bundle;"), 4);
            // v1's previous layout-size value is dead at this point. Its next read is preceded by a write.
            DexInstruction web = close.createNext(Opcode.IGET_OBJECT);
            web.setRegisters(new int[]{1, 4});
            web.setKey(WEB);
            DexInstruction attach = web.createNext(Opcode.INVOKE_STATIC);
            attach.setRegisters(new int[]{4, 6, 1});
            attach.setKey(ATTACH);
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
        throw new IllegalStateException("Missing Replay creation anchor");
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !key.equals(instruction.getKey())
                || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Replay creation changed at " + instruction.getAddress());
        }
    }
}
