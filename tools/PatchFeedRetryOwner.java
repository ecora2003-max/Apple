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

/** Binds native New/Radio error actions where the original renderer actually draws Retry. */
class PatchFeedRetryOwner {
    private static final String BRIDGE = "Ltv/applemusic/navigation/feed/FeedRetryOwner;";
    private static final String INVOKE = "->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
    private static final String FRAGMENT = "Lcom/apple/android/music/";
    private static final MethodKey NEW_MODEL = MethodKey.parse(FRAGMENT + "newtab/NewTabFragment$a;" + INVOKE);
    private static final MethodKey RADIO_MODEL = MethodKey.parse(FRAGMENT + "radio3/RadioFragment$a;" + INVOKE);
    private static final MethodKey RETRY = MethodKey.parse("LRb/c1;->a(LO0/i;Ljava/lang/String;Ljava/lang/String;Lpi/a;Lz0/m;I)V");
    private static final MethodKey MODEL = MethodKey.parse(BRIDGE + "->model(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey DECORATE = MethodKey.parse(BRIDGE
            + "->decorate(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("Usage: input2.dex output2.dex input3.dex output3.dex");
        try (DexFile second = DexFile.read(Files.readAllBytes(Path.of(args[0])));
             DexFile third = DexFile.read(Files.readAllBytes(Path.of(args[2])))) {
            addModelHook(second, NEW_MODEL, 0x102,
                    FRAGMENT + "newtab/e;->a(" + FRAGMENT
                            + "newtab/f;Lpi/p;Lpi/q;Lpi/q;Lpi/a;Lpi/a;LYb/g;Lz0/m;I)V");
            addModelHook(third, RADIO_MODEL, 0x103,
                    FRAGMENT + "radio3/f;->a(" + FRAGMENT
                            + "radio3/g;Lpi/a;Lpi/p;Lpi/q;Lpi/q;Lpi/a;LYb/g;Lz0/m;I)V");
            DexInstruction button = checkedCall(third, RETRY, 38, 0x221,
                    "Lw0/N;->a(Lpi/a;LO0/i;ZLV0/g0;Lw0/D;Lw0/H;LK/K;LS/K0;LQ/k;Lpi/q;Lz0/m;II)V",
                    new int[]{2,3,4,5,6,7,8,9,10,11,12,13,14});
            DexInstruction hook = insert(button, DECORATE, new int[]{3,2,12});
            DexInstruction move = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
            move.setRegister(3);
            DexInstruction cast = move.createNext(Opcode.CHECK_CAST);
            cast.setRegister(3);
            cast.setKey(TypeKey.parse("LO0/i;"));
            write(second, Path.of(args[1]));
            write(third, Path.of(args[3]));
        }
    }

    private static void addModelHook(DexFile dex, MethodKey owner, int address, String nativeCall) {
        DexInstruction anchor = checkedCall(dex, owner, 19, address, nativeCall, new int[]{0,1,2,3,4,5,6,7,8});
        insert(anchor, MODEL, new int[]{10,0,5});
    }

    private static DexInstruction checkedCall(DexFile dex, MethodKey key, int registers, int pc,
            String expectedCall, int[] expectedRegisters) {
        DexMethod method = dex.getDeclaredMethod(key);
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(MODEL::equals).hasNext()
                || method.getInstructionsIfMethodKey(DECORATE::equals).hasNext()) {
            throw new IllegalStateException("Unexpected native Feed Retry method: " + key);
        }
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction call = it.next();
            if (call.getAddress() == pc && call.is(Opcode.INVOKE_STATIC_RANGE)
                    && MethodKey.parse(expectedCall).equals(call.getKeyAsMethod())
                    && Arrays.equals(expectedRegisters, call.getRegisters())) return call;
        }
        throw new IllegalStateException("Unexpected native Feed Retry call: " + key);
    }

    private static DexInstruction insert(DexInstruction anchor, MethodKey bridge, int[] registers) {
        DexInstruction call = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        call.setKey(bridge);
        call.setRegisters(registers);
        return call;
    }

    private static void write(DexFile dex, Path path) throws Exception {
        dex.refreshFull();
        try (OutputStream output = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW)) {
            dex.write(output);
        }
    }
}
