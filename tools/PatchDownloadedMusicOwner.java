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

/** Tags the actual DownloadedMusic preference producer for the existing native LazyColumn owner. */
class PatchDownloadedMusicOwner {
    private static final String FRAGMENT =
            "Lcom/apple/android/music/settings2/fragment/DownloadedMusicFragment;";
    private static final String OWNER = "Ltv/applemusic/navigation/settings/SettingsListOwner;";
    private static final String COLUMN =
            "LRb/m2;->a(Ljava/util/List;Lja/E0;LO0/i;LO2/e;Ljava/lang/String;FLjava/util/List;LH0/h;LH0/h;Lz0/m;II)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: in-classes3.dex out-classes3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod page = method(dex, FRAGMENT + "->PageContent(Lz0/m;I)V", 27);
            DexInstruction fragment = at(page, 0x1c4);
            check(fragment, Opcode.MOVE_OBJECT_FROM16, null, 14,24);
            DexInstruction render = at(page, 0x1c6);
            check(render, Opcode.INVOKE_STATIC_RANGE, MethodKey.parse(COLUMN), 0,1,2,3,4,5,6,7,8,9,10,11);
            hook(render, "model(Ljava/lang/Object;Ljava/lang/Object;)V", 14,0);

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]),
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String descriptor, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(descriptor));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected downloaded music register contract: " + descriptor);
        }
        method.getDefinition().getOrCreateCodeItem();
        return method;
    }

    private static DexInstruction at(DexMethod method, int address) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing downloaded music anchor at " + Integer.toHexString(address));
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        int[] actual = instruction.getRegisters();
        if (!instruction.is(opcode)
                || !Arrays.equals(actual == null ? new int[0] : actual, registers)
                || (key != null && !key.equals(instruction.getKey()))) {
            throw new IllegalStateException("Unexpected native downloaded music opcode at " + instruction.getAddress());
        }
    }

    private static void hook(DexInstruction instruction, String descriptor, int... registers) {
        DexInstruction result = instruction.createPrevious(false, Opcode.INVOKE_STATIC);
        result.setRegisters(registers);
        result.setKey(MethodKey.parse(OWNER + "->" + descriptor));
    }
}
