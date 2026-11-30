import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.Key;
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

/** Add the TV input modifier to the stock Cover editor description. */
class PatchPlaylistDescriptionOwner {
    private static final String OWNER = "Ltv/applemusic/navigation/library/PlaylistTitleOwner;";
    private static final String FRAGMENT =
            "Lcom/apple/android/music/collection/mediaapi/fragment/PlaylistEditCoverFragment;";
    private static final MethodKey DESCRIPTION = MethodKey.parse(
            FRAGMENT + "->v1(LO0/i;Ljava/lang/String;Lpi/l;Lz0/m;I)V");
    private static final MethodKey BACK = MethodKey.parse(FRAGMENT + "->onBackPressed()Z");
    private static final MethodKey MODIFIER = MethodKey.parse(OWNER + "->descriptionModifier("
            + "Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;");
    private static final MethodKey PENDING_BACK = MethodKey.parse(OWNER + "->pendingBack(Ljava/lang/Object;)Z");
    private static final MethodKey NATIVE_FIELD = MethodKey.parse("LWb/o;->a("
            + "LO0/i;Ljava/lang/String;Lpi/l;Lz1/X;ILjava/lang/String;LH0/h;ZZZIILpi/a;Lpi/p;Lw0/s5;Lz0/m;III)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod description = originalMethod(dex, DESCRIPTION, MODIFIER, 46);
            anchor(description, 0x21a, Opcode.INVOKE_DIRECT, MethodKey.parse("LS/u0;-><init>(Lpi/l;I)V"), 11, 7, 2);
            anchor(description, 0x220, Opcode.MOVE_OBJECT, null, 2, 11);
            anchor(description, 0x234, Opcode.MOVE_OBJECT, null, 0, 9);
            anchor(description, 0x236, Opcode.MOVE, null, 7, 10);
            DexInstruction renderer = anchor(description, 0x23f, Opcode.INVOKE_STATIC_RANGE, NATIVE_FIELD,
                    0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18);
            // The existing locals v19..v23 are dead from this call through the only remaining return.
            for (Iterator<DexInstruction> it = description.getInstructions(); it.hasNext();) {
                DexInstruction instruction = it.next();
                if (instruction.getAddress() <= renderer.getAddress()) continue;
                int[] registers = instruction.getRegisters();
                if (registers == null) continue;
                for (int register : registers) {
                    if (register >= 19 && register <= 23)
                        throw new IllegalStateException("Playlist description scratch register is live");
                }
            }
            copy(renderer, Opcode.MOVE_OBJECT_FROM16, 19, 40);
            copy(renderer, Opcode.MOVE_OBJECT_FROM16, 20, 0);
            copy(renderer, Opcode.MOVE_OBJECT_FROM16, 21, 2);
            copy(renderer, Opcode.MOVE_OBJECT_FROM16, 22, 15);
            copy(renderer, Opcode.MOVE_FROM16, 23, 7);
            DexInstruction call = renderer.createPrevious(false, Opcode.INVOKE_STATIC_RANGE);
            call.setKey(MODIFIER);
            call.setRegisters(new int[]{19, 20, 21, 22, 23});
            renderer.createPrevious(false, Opcode.MOVE_RESULT_OBJECT).setRegister(0);
            DexInstruction cast = renderer.createPrevious(false, Opcode.CHECK_CAST);
            cast.setRegister(0);
            cast.setKey(TypeKey.parse("LO0/i;"));
            protectPendingBack(dex);
            dex.refreshFull();
            try (var output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void protectPendingBack(DexFile dex) throws Exception {
        DexMethod method = originalMethod(dex, BACK, PENDING_BACK, 2);
        anchor(method, 0x01, Opcode.INVOKE_VIRTUAL, MethodKey.parse(FRAGMENT + "->y1(Ljava/lang/Boolean;)V"), 1, 0);
        String original = method.toSmaliString();
        String header = "    .locals 1";
        int index = original.indexOf(header);
        if (index < 0 || original.indexOf(header, index + 1) >= 0 || original.contains(":tv_original_cover_back")) {
            throw new IllegalStateException("Unexpected playlist Cover Back structure");
        }
        int insertion = index + header.length();
        String guard = "\n    invoke-static {p0}, " + PENDING_BACK
                + "\n    move-result v0\n    if-eqz v0, :tv_original_cover_back\n    return v0\n    :tv_original_cover_back\n";
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(original.substring(0, insertion) + guard + original.substring(insertion)))
                .clearDebug();
    }

    private static DexMethod originalMethod(DexFile dex, MethodKey key, MethodKey inserted, int registers) {
        DexMethod method = dex.getDeclaredMethod(key);
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(inserted::equals).hasNext()) {
            throw new IllegalStateException("Unexpected original playlist Cover method " + key);
        }
        return method;
    }

    private static DexInstruction anchor(DexMethod method, int address, Opcode opcode, Key key, int... registers) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address && instruction.is(opcode)
                    && (key == null || key.equals(instruction.getKey()))
                    && Arrays.equals(instruction.getRegisters(), registers)) return instruction;
        }
        throw new IllegalStateException("Original playlist Cover instruction changed at " + address);
    }

    private static void copy(DexInstruction anchor, Opcode opcode, int destination, int source) {
        anchor.createPrevious(false, opcode).setRegisters(new int[]{destination, source});
    }
}
