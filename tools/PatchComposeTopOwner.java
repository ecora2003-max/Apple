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
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Iterator;

/** Pinned native shared top-Compose owner hooks; inputs are the existing dispatch and refresh DEX outputs. */
class PatchComposeTopOwner {
    private static final String DISPATCH_SHA = "f0cb686a42984083475f243aea1693e76b19fae5102aa440173396b83c207b1b";
    private static final String REFRESH_SHA = "a04cceab189f20021c048577c45cc700a78a1844cf5e33568b30a6c427e54f18";
    private static final String BRIDGE = "Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;";
    private static final String FRAGMENT = "Lcom/apple/android/music/common/fragment/MusicContentFragment;";
    private static final MethodKey TAG_MENU = MethodKey.parse(BRIDGE + "->tagMenu(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey TAG_TAB = MethodKey.parse(BRIDGE + "->tagTab(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey MODEL = MethodKey.parse(BRIDGE + "->model(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey DECORATE = MethodKey.parse(BRIDGE + "->decorate(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;");
    private static final MethodKey MENU = MethodKey.parse(FRAGMENT + "->f1(Lz0/m;I)V");
    private static final MethodKey TAB = MethodKey.parse(FRAGMENT + "->g1(Lcom/apple/android/music/common/A;JLpi/l;Lz0/m;I)V");
    private static final MethodKey ROW = MethodKey.parse("Lcom/apple/android/music/common/fragment/j;->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
    private static final MethodKey ICON = MethodKey.parse("Lw0/Q1;->c(LO0/i;Lpi/a;ZLV0/g0;Lw0/K1;LH0/h;Lz0/m;I)V");
    private static final MethodKey BUTTON = MethodKey.parse("Lw0/k5;->c(Lpi/a;LO0/i;ZLV0/g0;JJFLK/K;LQ/k;LH0/h;Lz0/m;II)V");
    private static final TypeKey MODIFIER = TypeKey.parse("LO0/i;");

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("Usage: dispatch.dex refresh.dex output1.dex output2.dex");
        try (DexFile first = readPinned(Path.of(args[0]), DISPATCH_SHA);
             DexFile second = readPinned(Path.of(args[1]), REFRESH_SHA)) {
            // k5.c: prepares the real button lambda with its modifier v4, original action v12,
            // composer v0 and enabled v11. Its lambda then attaches original LK/S clickable.
            DexMethod button = method(first, BUTTON, 30);
            DexInstruction ctor = at(button, 0x6a);
            check(ctor, Opcode.INVOKE_DIRECT_RANGE,
                    "Lw0/l5;-><init>(LO0/i;LV0/g0;JFLK/K;LQ/k;ZLpi/a;FLH0/h;)V",
                    new int[]{3,4,5,6,7,8,9,10,11,12,13,14});
            decorateBefore(ctor, new int[]{4,12,0,11}, 4);
            // Q1.c: existing icon modifier before the original LK/S clickable and layout.
            DexMethod icon = method(first, ICON, 25);
            DexInstruction background = at(icon, 0xd3);
            check(background, Opcode.INVOKE_STATIC, "LK/v;->b(LO0/i;JLV0/g0;)LO0/i;",
                    new int[]{4,5,6,0});
            DexInstruction result = at(icon, 0xd6);
            if (!result.is(Opcode.MOVE_RESULT_OBJECT) || !Arrays.equals(result.getRegisters(), new int[]{4}))
                throw new IllegalStateException("Icon native modifier result changed");
            decorateBefore(at(icon, 0xd7), new int[]{4,7,13,3}, 4);

            DexMethod menu = method(second, MENU, 13);
            DexInstruction menuCall = at(menu, 0x4f);
            check(menuCall, Opcode.INVOKE_STATIC_RANGE,
                    "Lw0/Q1;->b(Lpi/a;LO0/i;ZLw0/K1;LV0/g0;LH0/h;Lz0/m;II)V",
                    new int[]{1,2,3,4,5,6,7,8,9});
            before(menuCall, TAG_MENU, new int[]{10,1});
            DexMethod tab = method(second, TAB, 23);
            DexInstruction text = at(tab, 0x117);
            check(text, Opcode.INVOKE_STATIC_RANGE,
                    "LRb/i1;->a(ZJLpi/a;LO0/i$a;ZLS/K0;LH0/h;Lz0/m;I)V",
                    new int[]{6,7,8,9,10,11,12,13,14,15});
            before(text, TAG_TAB, new int[]{1,2,9});
            DexInstruction search = at(tab, 0xb4);
            check(search, Opcode.INVOKE_STATIC_RANGE,
                    "LRb/g1;->a(ZJLpi/a;LO0/i$a;ZLH0/h;Lz0/m;I)V",
                    new int[]{6,7,8,9,10,11,12,13,14});
            before(search, TAG_TAB, new int[]{1,2,9});
            DexMethod row = method(second, ROW, 21);
            DexInstruction cast = at(row, 0x176);
            if (!cast.is(Opcode.CHECK_CAST) || !Arrays.equals(cast.getRegisters(), new int[]{0})
                    || !TypeKey.parse("Ljava/util/List;").equals(cast.getKey()))
                throw new IllegalStateException("Native top model cast changed");
            DexInstruction snapshot = cast.createNext(Opcode.INVOKE_STATIC);
            snapshot.setRegisters(new int[]{6,0});
            snapshot.setKey(MODEL);
            first.refreshFull();
            second.refreshFull();
            verifyCount(first, ICON, DECORATE, 1);
            verifyCount(first, BUTTON, DECORATE, 1);
            verifyCount(second, MENU, TAG_MENU, 1);
            verifyCount(second, TAB, TAG_TAB, 2);
            verifyCount(second, ROW, MODEL, 1);
            write(first, Path.of(args[2]));
            write(second, Path.of(args[3]));
        }
    }

    private static DexFile readPinned(Path path, String sha) throws Exception {
        byte[] bytes = Files.readAllBytes(path);
        if (!sha.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))))
            throw new IllegalStateException("Unpinned Compose input " + path.getFileName());
        return DexFile.read(bytes);
    }

    private static DexMethod method(DexFile dex, MethodKey key, int registers) {
        DexMethod method = dex.getDeclaredMethod(key);
        if (method == null || method.getRegistersCount() != registers)
            throw new IllegalStateException("Native method register contract changed: " + key);
        return method;
    }

    private static DexInstruction at(DexMethod method, int address) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing pinned address: " + address);
    }

    private static void check(DexInstruction call, Opcode opcode, String target, int[] registers) {
        if (!call.is(opcode) || !MethodKey.parse(target).equals(call.getKeyAsMethod())
                || !Arrays.equals(call.getRegisters(), registers))
            throw new IllegalStateException("Pinned native call changed: " + target);
    }

    private static DexInstruction before(DexInstruction anchor, MethodKey target, int[] registers) {
        DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setRegisters(registers);
        hook.setKey(target);
        return hook;
    }

    private static void decorateBefore(DexInstruction anchor, int[] registers, int resultRegister) {
        DexInstruction hook = before(anchor, DECORATE, registers);
        DexInstruction result = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
        result.setRegister(resultRegister);
        DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
        cast.setRegister(resultRegister);
        cast.setKey(MODIFIER);
    }

    private static void verifyCount(DexFile dex, MethodKey owner, MethodKey hook, int expected) {
        Iterator<DexInstruction> iterator = dex.getDeclaredMethod(owner).getInstructionsIfMethodKey(hook::equals);
        int count = 0;
        while (iterator.hasNext()) { iterator.next(); count++; }
        if (count != expected) throw new IllegalStateException("Unexpected Compose hook count");
    }

    private static void write(DexFile dex, Path path) throws Exception {
        try (OutputStream target = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            dex.write(target);
        }
    }
}
