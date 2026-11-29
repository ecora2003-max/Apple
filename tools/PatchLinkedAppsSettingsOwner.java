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

/** Connect the original selectable SDK-linked app rows to the settings list. */
class PatchLinkedAppsSettingsOwner {
    private static final String FRAGMENT = "Lcom/apple/android/music/settings2/fragment/SDKLinkedAppsSettingsFragment;";
    private static final String VIEW_MODEL = "Lcom/apple/android/music/settings2/model/SDKLinkedAppsSettingsViewModel;";
    private static final String LIST = "Ljava/util/List;";
    private static final MethodKey MODEL = MethodKey.parse(
            "Ltv/applemusic/navigation/settings/SettingsListOwner;->model(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey COLUMN = MethodKey.parse(
            "LRb/m2;->a(Ljava/util/List;Lja/E0;LO0/i;LO2/e;Ljava/lang/String;FLjava/util/List;LH0/h;LH0/h;Lz0/m;II)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod page = dex.getDeclaredMethod(MethodKey.parse(FRAGMENT + "->PageContent(Lz0/m;I)V"));
            if (page == null || page.getRegistersCount() != 24 || page.getInstructionsIfMethodKey(MODEL::equals).hasNext())
                throw new IllegalStateException("Unexpected SDK linked-apps settings page");
            check(at(page, 0), Opcode.MOVE_OBJECT_FROM16, null, 2,21);
            check(at(page, 0xa0), Opcode.INVOKE_VIRTUAL,
                    MethodKey.parse(VIEW_MODEL + "->getPreferenceItems(" + LIST + "ZLjava/util/Set;Lpi/p;)" + LIST), 3,1,4,5,10);
            check(at(page, 0xa8), Opcode.CHECK_CAST, TypeKey.parse(LIST), 8);
            check(at(page, 0x1c3), Opcode.INVOKE_STATIC_RANGE, COLUMN, 0,1,2,3,4,5,6,7,8,9,10,11);
            DexInstruction ready = at(page, 0xaa);
            check(ready, Opcode.INVOKE_INTERFACE, MethodKey.parse("Lz0/m;->J()V"), 9);
            DexInstruction hook = ready.createPrevious(false, Opcode.INVOKE_STATIC);
            hook.setRegisters(new int[] {2,8});
            hook.setKey(MODEL);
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
        throw new IllegalStateException("Missing SDK linked-apps settings anchor");
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || key != null && !key.equals(instruction.getKey()))
            throw new IllegalStateException("Native SDK linked-apps settings contract shifted");
    }
}
