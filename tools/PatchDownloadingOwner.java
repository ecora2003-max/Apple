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

/** Binds the native download dialog after its RecyclerView adapter is installed. */
class PatchDownloadingOwner {
    private static final String FRAGMENT =
            "Lcom/apple/android/music/download/fragment/DownloadingFragment;";
    private static final String BASE = "Lcom/apple/android/music/common/BaseActivityFragment;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/library/DownloadingOwner;";
    private static final String LOADED = "->loadDownloadingData()V";
    private static final String DESTROYED = "->onDestroyView()V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: in-classes2.dex out-classes2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod loaded = method(dex, FRAGMENT + LOADED, 6);
            check(at(loaded, 0x1d), Opcode.INVOKE_VIRTUAL, MethodKey.parse(
                    "Landroidx/recyclerview/widget/RecyclerView;->setAdapter(Landroidx/recyclerview/widget/RecyclerView$f;)V"),
                    2,3);
            DexInstruction next = at(loaded, 0x20);
            check(next, Opcode.NEW_INSTANCE, TypeKey.parse("Lf8/a;"), 2);
            hook(next, "attached(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V", 5,2,3);

            DexInstruction destroy = at(method(dex, FRAGMENT + DESTROYED, 3), 0);
            check(destroy, Opcode.INVOKE_SUPER, MethodKey.parse(BASE + DESTROYED), 2);
            hook(destroy, "detach(Ljava/lang/Object;)V", 2);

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
            throw new IllegalStateException("Unexpected download dialog register contract: " + descriptor);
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
        throw new IllegalStateException("Missing download dialog anchor at " + Integer.toHexString(address));
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        int[] actual = instruction.getRegisters();
        if (!instruction.is(opcode)
                || !Arrays.equals(actual == null ? new int[0] : actual, registers)
                || (key != null && !key.equals(instruction.getKey()))) {
            throw new IllegalStateException("Unexpected native download dialog opcode at " + instruction.getAddress());
        }
    }

    private static void hook(DexInstruction instruction, String descriptor, int... registers) {
        DexInstruction result = instruction.createPrevious(false, Opcode.INVOKE_STATIC);
        result.setRegisters(registers);
        result.setKey(MethodKey.parse(BRIDGE + "->" + descriptor));
    }
}
