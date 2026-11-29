import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.key.TypeKey;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.smali.SmaliReader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Bind the native playlist title and defer its stock keyboard-capable field until activation. */
class PatchPlaylistTitleOwner {
    private static final String OWNER = "Ltv/applemusic/navigation/library/PlaylistTitleOwner;";
    private static final MethodKey MODIFIER = MethodKey.parse(
            OWNER + "->modifier(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
    private static final MethodKey ENABLE = MethodKey.parse(OWNER + "->editingEnabled(Ljava/lang/Object;Z)Z");
    private static final MethodKey PENDING_BACK = MethodKey.parse(OWNER + "->pendingBack(Ljava/lang/Object;)Z");
    private static final String BACK = "Lcom/apple/android/music/collection/mediaapi/fragment/PlaylistEditFragment;->onBackPressed()Z";
    private static final String TITLE = "Lw7/w;->c(LH0/h;ILpi/l;LH0/h;Lpi/l;ZLz0/m;I)V";
    private static final String NATIVE_FOCUS = "LT0/e;->a(LO0/i;Lpi/l;)LO0/i;";
    private static final String EDITOR = "LWb/n;->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
    private static final String NATIVE_EDITOR = "Lb0/J;->b(Ljava/lang/String;Lpi/l;LO0/i;ZLz1/X;Lb0/Q0;Lb0/P0;ZII"
            + "LE1/a0;Lpi/l;LQ/k;LV0/j0;LH0/h;Lz0/m;III)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 3 || !args[0].equals("title") && !args[0].equals("editor")) {
            throw new IllegalArgumentException("Usage: title|editor input.dex output.dex");
        }
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[1])))) {
            if (args[0].equals("title")) {
                DexInstruction observer = anchor(dex, TITLE, 37, 0x170, Opcode.INVOKE_STATIC,
                        NATIVE_FOCUS, MODIFIER, 5, 6);
                hook(observer, MODIFIER, Opcode.MOVE_RESULT_OBJECT, 5, 5, 3, 0);
                DexInstruction cast = observer.createPrevious(false, Opcode.CHECK_CAST);
                cast.setRegister(5);
                cast.setKey(TypeKey.parse("LO0/i;"));
                protectPendingBack(dex);
            } else {
                DexInstruction renderer = anchor(dex, EDITOR, 36, 0x150, Opcode.INVOKE_STATIC_RANGE,
                        NATIVE_EDITOR, ENABLE, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18);
                hook(renderer, ENABLE, Opcode.MOVE_RESULT, 3, 1, 3);
            }
            dex.refreshFull();
            try (var output = Files.newOutputStream(Path.of(args[2]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void protectPendingBack(DexFile dex) throws Exception {
        anchor(dex, BACK, 7, 0, Opcode.INVOKE_SUPER,
                "Lcom/apple/android/music/common/BaseActivityFragment;->onBackPressed()Z", PENDING_BACK, 6);
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(BACK));
        String original = method.toSmaliString();
        String header = "    .locals 6";
        int index = original.indexOf(header);
        if (index < 0 || original.indexOf(header, index + 1) >= 0 || original.contains(":tv_original_back")) {
            throw new IllegalStateException("Unexpected playlist Back structure");
        }
        int insertion = index + header.length();
        String guard = "\n    invoke-static {p0}, " + PENDING_BACK
                + "\n    move-result v0\n    if-eqz v0, :tv_original_back\n    return v0\n    :tv_original_back\n";
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(original.substring(0, insertion) + guard + original.substring(insertion)))
                .clearDebug();
    }

    private static DexInstruction anchor(DexFile dex, String methodKey, int registers, int address, Opcode opcode,
            String nativeCall, MethodKey inserted, int... nativeRegisters) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(methodKey));
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(inserted::equals).hasNext()) {
            throw new IllegalStateException("Unexpected original playlist title method " + methodKey);
        }
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address && instruction.is(opcode)
                    && MethodKey.parse(nativeCall).equals(instruction.getKey())
                    && Arrays.equals(instruction.getRegisters(), nativeRegisters)) return instruction;
        }
        throw new IllegalStateException("Original playlist title renderer changed in " + methodKey);
    }

    private static void hook(DexInstruction anchor, MethodKey method, Opcode resultType, int result, int... registers) {
        DexInstruction call = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        call.setKey(method);
        call.setRegisters(registers);
        call.createNext(resultType).setRegister(result);
    }
}
