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

/** Bind only the two original account/restrictions list producers to the Settings owner. */
class PatchAccountSettingsListOwner {
    private static final String PACKAGE = "Lcom/apple/android/music/settings2/";
    private static final String PAGE = "->PageContent(Lz0/m;I)V";
    private static final TypeKey LIST = TypeKey.parse("Ljava/util/List;");
    private static final MethodKey COLUMN = MethodKey.parse(
            "LRb/m2;->a(Ljava/util/List;Lja/E0;LO0/i;LO2/e;Ljava/lang/String;FLjava/util/List;LH0/h;LH0/h;Lz0/m;II)V");
    private static final MethodKey MODEL = MethodKey.parse(
            "Ltv/applemusic/navigation/settings/SettingsListOwner;->model(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey ACCOUNT_PREFERENCES = MethodKey.parse(
            PACKAGE + "model/AccountSettingsViewModel;->getPreferenceItems("
                    + "Lpi/a;".repeat(12) + "Lpi/l;Lpi/l;Lpi/a;Lpi/a;)Ljava/util/List;");
    private static final MethodKey RESTRICTIONS_PREFERENCES = MethodKey.parse(
            PACKAGE + "model/RestrictionsSettingsViewModel;->getPreferenceItems(Lpi/a;Lpi/l;)Ljava/util/List;");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod account = source(dex, "AccountSettingsFragment", 35);
            DexInstruction accountThis = at(account, 0);
            check(accountThis, Opcode.MOVE_OBJECT_FROM16, null, 0, 32);
            check(at(account, 0xe6), Opcode.INVOKE_VIRTUAL_RANGE, ACCOUNT_PREFERENCES,
                    15,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30,31);
            check(at(account, 0xee), Opcode.CHECK_CAST, LIST, 1);
            DexInstruction accountList = at(account, 0x113);
            check(accountList, Opcode.INVOKE_STATIC_RANGE, COLUMN, 1,2,3,4,5,6,7,8,9,10,11,12);

            DexMethod restrictions = source(dex, "RestrictionsSettingsFragment", 15);
            check(at(restrictions, 0x3a), Opcode.INVOKE_VIRTUAL, RESTRICTIONS_PREFERENCES, 2,3,0);
            check(at(restrictions, 0x42), Opcode.CHECK_CAST, LIST, 0);
            DexInstruction restrictionsList = at(restrictions, 0x62);
            check(restrictionsList, Opcode.INVOKE_STATIC_RANGE, COLUMN, 0,1,2,3,4,5,6,7,8,9,10,11);

            mark(accountList, 0, 1);
            mark(restrictionsList, 12, 0);
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod source(DexFile dex, String fragment, int registers) {
        DexMethod result = dex.getDeclaredMethod(MethodKey.parse(PACKAGE + "fragment/" + fragment + ";" + PAGE));
        if (result == null || result.getRegistersCount() != registers
                || result.getInstructionsIfMethodKey(MODEL::equals).hasNext()) {
            throw new IllegalStateException("Unexpected native settings producer " + fragment);
        }
        return result;
    }

    private static DexInstruction at(DexMethod method, int address) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing settings producer anchor " + Integer.toHexString(address));
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || key != null && !key.equals(instruction.getKey())) {
            throw new IllegalStateException("Original settings producer shifted at " + instruction.getAddress());
        }
    }

    private static void mark(DexInstruction original, int fragment, int preferences) {
        DexInstruction hook = original.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setKey(MODEL);
        hook.setRegisters(new int[] {fragment, preferences});
    }
}
