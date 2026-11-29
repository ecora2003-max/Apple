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

/** The original Radio schedule's stacked-list v1 branch. */
class PatchRadioScheduleOwner {
    private static final String BRIDGE = "Ltv/applemusic/navigation/feed/RadioScheduleOwner;";
    private static final MethodKey MODEL = MethodKey.parse(BRIDGE
            + "->model(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey LIST = MethodKey.parse(BRIDGE
            + "->list(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey ROW = MethodKey.parse(BRIDGE
            + "->decorate(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
    private static final String MODEL_OWNER = "Lcom/apple/android/music/radio3/RadioScheduleFragment;->v1(Ljava/util/List;Lz0/m;I)V";
    private static final String ROW_OWNER = "Loa/n;->a(LO0/i;ILjava/util/List;LW8/d;ZLjava/lang/String;Lpi/q;Lpi/p;ZLz0/m;I)V";
    private static final String LIST_OWNER = "LU/d;->a(LO0/i;LU/P;LS/K0;LS/d$m;LO0/e$a;LO/C;ZLK/V0;Lpi/l;Lz0/m;II)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("Usage: input1.dex output1.dex input3.dex output3.dex");
        try (DexFile first = DexFile.read(Files.readAllBytes(Path.of(args[0])));
                DexFile third = DexFile.read(Files.readAllBytes(Path.of(args[2])))) {
            DexMethod list = method(first, LIST_OWNER, 39, LIST);
            DexInstruction anchor = at(list, 0x162);
            if (!anchor.is(Opcode.AND_INT_LIT8) || !Arrays.equals(anchor.getRegisters(), new int[]{2,1})) {
                throw new IllegalStateException("Unexpected native LazyColumn state anchor");
            }
            insert(anchor, LIST, new int[]{12,3,0});
            DexMethod model = method(third, MODEL_OWNER, 18, MODEL);
            DexInstruction producer = at(model, 0xc8);
            requireCall(producer, "LRb/K3;->a(LO0/i;Ljava/util/List;Lpi/l;Ljava/lang/String;ZZLpi/q;Lpi/p;ZLS/K0;Lz0/m;II)V",
                    new int[]{0,1,2,3,4,5,6,7,8,9,10,11,12});
            insert(producer, MODEL, new int[]{14,1,6,3});
            DexMethod row = method(third, ROW_OWNER, 45, ROW);
            DexInstruction click = at(row, 0x178);
            requireCall(click, "LK/S;->d(LO0/i;LQ/k;Lw0/G3;ZLpi/a;Lpi/a;I)LO0/i;",
                    new int[]{1,2,3,4,5,6,7});
            DexInstruction hook = insert(click, ROW, new int[]{1,6,15});
            DexInstruction move = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
            move.setRegister(1);
            DexInstruction cast = move.createNext(Opcode.CHECK_CAST);
            cast.setRegister(1);
            cast.setKey(TypeKey.parse("LO0/i;"));
            write(first, Path.of(args[1]));
            write(third, Path.of(args[3]));
        }
    }

    private static DexMethod method(DexFile dex, String descriptor, int registers, MethodKey hook) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(descriptor));
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(hook::equals).hasNext()) {
            throw new IllegalStateException("Unexpected pinned schedule method: " + descriptor);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int address) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing schedule address " + address);
    }

    private static void requireCall(DexInstruction call, String target, int[] operands) {
        if (!call.is(Opcode.INVOKE_STATIC_RANGE) || !MethodKey.parse(target).equals(call.getKeyAsMethod())
                || !Arrays.equals(operands, call.getRegisters())) {
            throw new IllegalStateException("Unexpected schedule native call: " + target);
        }
    }

    private static DexInstruction insert(DexInstruction target, MethodKey hook, int[] operands) {
        DexInstruction call = target.createPrevious(false, Opcode.INVOKE_STATIC);
        call.setRegisters(operands);
        call.setKey(hook);
        return call;
    }

    private static void write(DexFile dex, Path path) throws Exception {
        dex.refreshFull();
        try (OutputStream output = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW)) {
            dex.write(output);
        }
    }
}
