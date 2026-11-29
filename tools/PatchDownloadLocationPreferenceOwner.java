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

/** Tag the original download location choices at their native list producer. */
class PatchDownloadLocationPreferenceOwner {
    private static final String FRAGMENT = "Lcom/apple/android/music/settings2/fragment/DownloadLocationSettingsFragment;";
    private static final String VIEW_MODEL = "Lcom/apple/android/music/settings2/model/DownloadLocationSettingsViewModel";
    private static final String LIST = "Ljava/util/List;";
    private static final MethodKey MODEL = MethodKey.parse(
            "Ltv/applemusic/navigation/settings/SettingsListOwner;->model(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey COLUMN = MethodKey.parse(
            "LRb/m2;->a(Ljava/util/List;Lja/E0;LO0/i;LO2/e;Ljava/lang/String;FLjava/util/List;LH0/h;LH0/h;Lz0/m;II)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod page = dex.getDeclaredMethod(MethodKey.parse(FRAGMENT + "->PageContent(Lz0/m;I)V"));
            if (page == null || page.getRegistersCount() != 19 || page.getInstructionsIfMethodKey(MODEL::equals).hasNext())
                throw new IllegalStateException("Unexpected native download location page");
            check(at(page, 0), Opcode.MOVE_OBJECT_FROM16, null, 0,16);
            check(at(page, 0x53), Opcode.INVOKE_VIRTUAL,
                    MethodKey.parse(VIEW_MODEL + ";->getPreferenceItems(" + VIEW_MODEL + "$b;)" + LIST), 1,14);
            check(at(page, 0x5b), Opcode.CHECK_CAST, TypeKey.parse(LIST), 1);
            DexInstruction renderer = at(page, 0x80);
            check(renderer, Opcode.INVOKE_STATIC_RANGE, COLUMN, 1,2,3,4,5,6,7,8,9,10,11,12);
            DexInstruction hook = renderer.createPrevious(false, Opcode.INVOKE_STATIC);
            hook.setRegisters(new int[] {0,1});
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
        throw new IllegalStateException("Missing download location anchor");
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || key != null && !key.equals(instruction.getKey()))
            throw new IllegalStateException("Native download location contract shifted");
    }
}
