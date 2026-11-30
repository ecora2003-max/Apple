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

/** Attach the already built native toolbar model to the matching SDK settings list. */
class PatchLinkedAppsToolbarOwner {
    private static final String FRAGMENT =
            "Lcom/apple/android/music/settings2/fragment/SDKLinkedAppsSettingsFragment;";
    private static final String OWNER = "Ltv/applemusic/navigation/settings/SettingsListOwner;";
    private static final MethodKey MODEL = MethodKey.parse(OWNER + "->model(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey TOOLBAR = MethodKey.parse(
            OWNER + "->linkedAppsToolbar(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey COLUMN = MethodKey.parse(
            "LRb/m2;->a(Ljava/util/List;Lja/E0;LO0/i;LO2/e;Ljava/lang/String;FLjava/util/List;LH0/h;LH0/h;Lz0/m;II)V");
    private static final MethodKey ACTION = MethodKey.parse(
            "LAa/C$d;-><init>(Ljava/lang/String;ILV0/z;Lpi/l;Lpi/a;I)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod page = dex.getDeclaredMethod(MethodKey.parse(FRAGMENT + "->PageContent(Lz0/m;I)V"));
            if (page == null || page.getRegistersCount() != 24 || page.getInstructionsIfMethodKey(TOOLBAR::equals).hasNext())
                throw new IllegalStateException("Unexpected SDK linked-apps toolbar page");
            check(at(page, 0), Opcode.MOVE_OBJECT_FROM16, null, 2,21);
            check(at(page, 0xaa), Opcode.INVOKE_STATIC, MODEL, 2,8);
            check(at(page, 0x10a), Opcode.INVOKE_DIRECT_RANGE, ACTION, 12,13,14,15,16,17,18);
            check(at(page, 0x15b), Opcode.INVOKE_DIRECT_RANGE, ACTION, 13,14,15,16,17,18,19);
            check(at(page, 0x199), Opcode.INVOKE_DIRECT_RANGE, ACTION, 14,15,16,17,18,19,20);
            DexInstruction renderer = at(page, 0x1c6);
            check(renderer, Opcode.INVOKE_STATIC_RANGE, COLUMN, 0,1,2,3,4,5,6,7,8,9,10,11);
            // v12 is dead by the final renderer call, which uses v0 through v11.
            DexInstruction fragment = renderer.createPrevious(false, Opcode.MOVE_OBJECT_FROM16);
            fragment.setRegisters(new int[] {12,21});
            DexInstruction hook = fragment.createNext(Opcode.INVOKE_STATIC);
            hook.setKey(TOOLBAR);
            hook.setRegisters(new int[] {12,0,6});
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
        throw new IllegalStateException("Missing SDK linked-apps toolbar anchor");
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || key != null && !key.equals(instruction.getKey()))
            throw new IllegalStateException("Native SDK linked-apps toolbar contract shifted");
    }
}
