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

/** Change only the two top-tab container color arguments, after the native model and callbacks exist. */
class PatchTopTabContainerColor {
    private static final String OWNER = "Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;->";
    private static final MethodKey HOOK = MethodKey.parse(OWNER + "tabContainerColor(JLjava/lang/Object;)J");
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input2.dex output2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(MethodKey.parse("Lcom/apple/android/music/common/fragment/"
                    + "MusicContentFragment;->g1(Lcom/apple/android/music/common/A;JLpi/l;Lz0/m;I)V"));
            if (method == null || method.getRegistersCount() != 23) throw new IllegalStateException("Expected top tabs");
            add(method, 0x11d, 0x120, "LRb/i1;->a(ZJLpi/a;LO0/i$a;ZLS/K0;LH0/h;Lz0/m;I)V",
                    new int[]{6,7,8,9,10,11,12,13,14,15});
            add(method, 0xb7, 0xba, "LRb/g1;->a(ZJLpi/a;LO0/i$a;ZLH0/h;Lz0/m;I)V",
                    new int[]{6,7,8,9,10,11,12,13,14});
            dex.refreshFull();
            try (OutputStream stream = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(stream);
            }
        }
    }

    private static void add(DexMethod method, int tagPc, int pc, String name, int[] registers) {
        DexInstruction tag = at(method, tagPc);
        DexInstruction anchor = at(method, pc);
        if (tag == null || !tag.is(Opcode.INVOKE_STATIC) || !Arrays.equals(tag.getRegisters(), new int[]{1,2,9})
                || !MethodKey.parse(OWNER + "tagTab(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V")
                        .equals(tag.getKeyAsMethod())
                || anchor == null || !anchor.is(Opcode.INVOKE_STATIC_RANGE)
                || !Arrays.equals(registers, anchor.getRegisters()) || !MethodKey.parse(name).equals(anchor.getKeyAsMethod())) {
            throw new IllegalStateException("Unexpected native toolbar at " + Integer.toHexString(pc));
        }
        DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setRegisters(new int[]{7,8,9});
        hook.setKey(HOOK);
        hook.createNext(Opcode.MOVE_RESULT_WIDE).setRegister(7);
    }

    private static DexInstruction at(DexMethod method, int pc) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction ins = it.next();
            if (ins.getAddress() == pc) return ins;
        }
        throw new IllegalStateException("Missing instruction at " + Integer.toHexString(pc));
    }
}
