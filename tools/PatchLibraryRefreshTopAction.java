import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.ins.Ins21t;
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

/** Rebind the Library action and remove only its native TV pull gesture at the two U22 sites. */
class PatchLibraryRefreshTopAction {
    private static final String LIB = "Lcom/apple/android/music/library3/LibraryComposeContentFragment;->";
    private static final String TOP = "Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;->";
    private static final String OBJ = "Ljava/lang/Object;";
    private static final String LIST = "Ljava/util/List;";
    private static final String APPEND = "Ltv/applemusic/navigation/library/LibraryRefreshAction;->append(" + OBJ + LIST + ")" + LIST;
    private static final MethodKey RENDER = MethodKey.parse(TOP + "libraryRefresh(" + OBJ.repeat(4) + LIST + ")" + LIST);
    private static final MethodKey PULL = MethodKey.parse(TOP + "libraryPullModifier(" + OBJ.repeat(3) + ")" + OBJ);
    private static final MethodKey SHOW_CONTENT = MethodKey.parse(TOP + "libraryContentIndicator(" + OBJ + ")Z");
    private static final String SIDE_BUTTON = "LAa/C;->f(LO0/i;LS/I0;Ljava/lang/String;Lb1/d;LV0/z;Lpi/a;Lz0/m;II)V";
    private static final String OVERFLOW = "LAa/C;->o(LO0/i;LS/I0;Ljava/util/List;Lz0/m;II)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input2.dex output2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod menu = dex.getDeclaredMethod(MethodKey.parse(LIB + "v1(Ljava/util/List;Lz0/m;I)V"));
            DexMethod body = dex.getDeclaredMethod(MethodKey.parse(LIB + "w1(Lz0/m;I)V"));
            if (menu == null || menu.getRegistersCount() != 31 || body == null || body.getRegistersCount() != 42) {
                throw new IllegalStateException("Unsupported Library methods");
            }
            call(menu, 0x27e, Opcode.INVOKE_STATIC, "Lu1/f;->b(ILz0/m;I)Lb1/d;", 12,11,13);
            call(menu, 0x2b7, Opcode.INVOKE_VIRTUAL_RANGE, SIDE_BUTTON, 4,5,6,7,8,9,10,11,12,13);
            DexInstruction append = call(menu, 0x41b, Opcode.INVOKE_STATIC, APPEND, 0,7);
            check(at(menu, 0x41e), Opcode.MOVE_RESULT_OBJECT, 7);
            call(menu, 0x41f, Opcode.INVOKE_STATIC, TOP + "libraryMenu(" + OBJ + OBJ + ")V", 0,7);
            call(menu, 0x422, Opcode.INVOKE_VIRTUAL_RANGE, OVERFLOW, 4,5,6,7,8,9,10);
            call(body, 0x259, Opcode.INVOKE_STATIC, "LNc/b;->h(ZLpi/a;Lz0/m;)Lu0/l;", 0,11,1);
            DexInstruction empty = at(body, 0x3d7);
            check(empty, Opcode.SGET_OBJECT, 8);
            if (!"LO0/i$a;->a:LO0/i$a;".equals(String.valueOf(empty.getKey()))) {
                throw new IllegalStateException("Missing empty native modifier");
            }
            call(body, 0x3d9, Opcode.INVOKE_STATIC, "LCf/d;->l(Lu0/l;Z)LO0/i;", 0,7);
            check(at(body, 0x3dc), Opcode.MOVE_RESULT_OBJECT, 7);
            DexInstruction anchor = at(body, 0x3dd);
            check(anchor, Opcode.MOVE_OBJECT_FROM16, 30,0);
            check(at(body, 0x560), Opcode.MOVE_OBJECT, 0,4);
            check(at(body, 0x594), Opcode.MOVE_RESULT, 2);
            DexInstruction indicator = call(body, 0x59d, Opcode.INVOKE_STATIC_RANGE, "Lu0/g;->b(ZLu0/l;LO0/i;JJLz0/m;I)V", 2,3,4,5,6,7,8,9,10);

            DexInstruction afterIndicator = call(body, 0x5a0, Opcode.INVOKE_VIRTUAL, "Lz0/o;->Y(Z)V", 9,11);
            DexInstruction show = indicator.createPrevious(false, Opcode.INVOKE_STATIC);
            show.setRegisters(new int[]{0});
            show.setKey(SHOW_CONTENT);
            DexInstruction visible = show.createNext(Opcode.MOVE_RESULT);
            visible.setRegister(1);
            // APKEditor resolves branches when inserting. Supply the target before attachment.
            Ins21t skip = Opcode.IF_EQZ.newInstance();
            skip.setRegister(0, 1);
            skip.setTargetInstruction(afterIndicator.getIns());
            indicator.getIns().getInstructionList().add(false, indicator.getIndex(), skip);

            append.setKey(RENDER);
            append.setRegisters(new int[]{0,4,6,8,7});
            DexInstruction select = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
            select.setRegisters(new int[]{3,7,8});
            select.setKey(PULL);
            DexInstruction result = select.createNext(Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(7);
            DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
            cast.setRegister(7);
            cast.setKey(TypeKey.parse("LO0/i;"));
            dex.refreshFull();
            try (OutputStream stream = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(stream);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int pc) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing Library instruction at " + Integer.toHexString(pc));
    }

    private static DexInstruction call(DexMethod method, int pc, Opcode opcode, String descriptor, int... registers) {
        DexInstruction instruction = at(method, pc);
        check(instruction, opcode, registers);
        if (!MethodKey.parse(descriptor).equals(instruction.getKeyAsMethod())) {
            throw new IllegalStateException("Unexpected Library callee at " + Integer.toHexString(pc));
        }
        return instruction;
    }

    private static void check(DexInstruction instruction, Opcode opcode, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Unexpected Library instruction at " + Integer.toHexString(instruction.getAddress()));
        }
    }
}
