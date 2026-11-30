import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/** Observe the original photo-source list after the platform AlertDialog has been shown. */
class PatchPlaylistPhotoSource {
    private static final MethodKey SHOW = MethodKey.parse("LRb/q1;->b(Ljava/lang/String;Ljava/lang/Integer;)V");
    private static final MethodKey BRIDGE = MethodKey.parse("Ltv/applemusic/navigation/library/PlaylistPhotoSource;"
            + "->shown(Ljava/lang/Object;Landroid/app/AlertDialog;[Ljava/lang/String;)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod show = dex.getDeclaredMethod(SHOW);
            if (show == null || show.getRegistersCount() != 11 || show.getInstructionsIfMethodKey(BRIDGE::equals).hasNext()) {
                throw new IllegalStateException("Unexpected native photo-source builder");
            }
            anchor(show, 0x44, Opcode.INVOKE_VIRTUAL, "Landroid/content/res/Resources;->getStringArray(I)[Ljava/lang/String;", 9, 10);
            anchor(show, 0x47, Opcode.MOVE_RESULT_OBJECT, null, 1);
            anchor(show, 0x4d, Opcode.MOVE_OBJECT, null, 9, 1);
            anchor(show, 0x5a, Opcode.INVOKE_DIRECT_RANGE, "LRb/l1;-><init>([Ljava/lang/String;"
                    + "Lkotlin/jvm/internal/F;Lpi/a;Lpi/a;Landroidx/fragment/app/n;Lkotlin/jvm/internal/F;)V",
                    0, 1, 2, 3, 4, 5, 6);
            anchor(show, 0x5d, Opcode.INVOKE_VIRTUAL, "Landroid/app/AlertDialog$Builder;->setItems("
                    + "[Ljava/lang/CharSequence;Landroid/content/DialogInterface$OnClickListener;)Landroid/app/AlertDialog$Builder;",
                    7, 9, 0);
            anchor(show, 0x60, Opcode.INVOKE_VIRTUAL, "Landroid/app/AlertDialog$Builder;->create()Landroid/app/AlertDialog;", 7);
            anchor(show, 0x63, Opcode.MOVE_RESULT_OBJECT, null, 8);
            anchor(show, 0x64, Opcode.INVOKE_VIRTUAL, "Landroid/app/Dialog;->show()V", 8);
            DexInstruction end = anchor(show, 0x67, Opcode.RETURN_VOID, null);
            DexInstruction call = end.createPrevious(false, Opcode.INVOKE_STATIC);
            call.setKey(BRIDGE);
            call.setRegisters(new int[]{5, 8, 1});
            dex.refreshFull();
            try (var output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexInstruction anchor(DexMethod method, int pc, Opcode opcode, String target, int... registers) {
        for (var it = method.getInstructions(); it.hasNext();) {
            DexInstruction ins = it.next();
            if (ins.getAddress() == pc && ins.is(opcode)
                    && (ins.getRegisters() == null ? registers.length == 0 : Arrays.equals(ins.getRegisters(), registers))
                    && (target == null || MethodKey.parse(target).equals(ins.getKey()))) return ins;
        }
        throw new IllegalStateException("Unexpected stock photo-source instruction at " + Integer.toHexString(pc));
    }
}
