import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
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

/** Pins legacy library lifecycle, exact Recycler bindings and data source commits in 1614 classes2. */
class PatchLibraryListOwner {
    private static final String LIBRARY = "Lcom/apple/android/music/library/fragments/";
    private static final String DETAILS = LIBRARY + "LibraryDetailsPageFragment;";
    private static final String RECENT = LIBRARY + "LibraryRecentlyAddedFragment;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/library/LibraryListOwner;";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String CREATED = "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final String DESTROYED = "->onDestroyView()V";
    private static final String RECYCLER = "Lcom/apple/android/music/common/recyclerview/SafeRecyclerView;";
    private static final String HOLDER = "Landroidx/recyclerview/widget/RecyclerView$D;";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: in-classes2.dex out-classes2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            lifecycle(dex, DETAILS, 6, 3, "L");
            lifecycle(dex, RECENT, 3, 0, "x");

            DexMethod binding = method(dex, "LZ6/d;->l(" + HOLDER + "I)V", 3);
            DexInstruction stockBind = at(binding, 2);
            check(stockBind, Opcode.INVOKE_VIRTUAL, MethodKey.parse("LZ6/d;->y(LZ6/d$b;I)V"), 0,1,2);
            DexInstruction bound = at(binding, 5);
            check(bound, Opcode.RETURN_VOID, null);
            hook(bound, "bound(" + OBJECT + OBJECT + "I)V", 0,1,2);

            DexMethod source = method(dex, "LZ6/d;->A(LZ6/f;)V", 3);
            check(at(source, 0xc), Opcode.IPUT_OBJECT, FieldKey.parse("LZ6/d;->d:LZ6/f;"), 2,1);
            DexInstruction changed = at(source, 0xe);
            check(changed, Opcode.RETURN_VOID, null);
            hook(changed, "changed(" + OBJECT + ")V", 1);

            DexInstruction recycle = at(method(dex, "LZ6/d;->s(" + HOLDER + ")V", 3), 0);
            check(recycle, Opcode.CHECK_CAST, TypeKey.parse("LZ6/d$b;"), 2);
            hook(recycle, "recycled(" + OBJECT + OBJECT + ")V", 1,2);

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]),
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                dex.write(output);
            }
        }
    }

    private static void lifecycle(DexFile dex, String owner, int createdRegisters, int fragment, String recyclerField) {
        DexMethod created = method(dex, owner + CREATED, createdRegisters);
        check(at(created, 0), Opcode.INVOKE_SUPER,
                MethodKey.parse("Lcom/apple/android/music/common/BaseActivityFragment;" + CREATED),
                fragment, fragment + 1, fragment + 2);
        DexInstruction afterSuper = at(created, 3);
        hook(afterSuper, "attach(" + OBJECT + ")V", fragment);

        DexInstruction destroy = at(method(dex, owner + DESTROYED, 4), 0);
        check(destroy, Opcode.IGET_OBJECT, FieldKey.parse(owner + "->" + recyclerField + ":" + RECYCLER), 0,3);
        hook(destroy, "detach(" + OBJECT + ")V", 3);
    }

    private static DexMethod method(DexFile dex, String descriptor, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(descriptor));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected Library list register contract: " + descriptor);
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
        throw new IllegalStateException("Missing Library list anchor at " + Integer.toHexString(address));
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        int[] actual = instruction.getRegisters();
        if (!instruction.is(opcode)
                || !Arrays.equals(actual == null ? new int[0] : actual, registers)
                || (key != null && !key.equals(instruction.getKey()))) {
            throw new IllegalStateException("Unexpected native Library list opcode at " + instruction.getAddress());
        }
    }

    private static void hook(DexInstruction instruction, String descriptor, int... registers) {
        DexInstruction result = instruction.createPrevious(false, Opcode.INVOKE_STATIC);
        result.setRegisters(registers);
        result.setKey(MethodKey.parse(BRIDGE + "->" + descriptor));
    }
}
