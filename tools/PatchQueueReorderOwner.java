import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.smali.SmaliReader;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Lets an active TV preview release the original list before each native writer proceeds. */
class PatchQueueReorderOwner {
    private static final String BRIDGE = "Ltv/applemusic/navigation/player/QueuePanelOwner;";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            insert(dex, "Lea/a;->x(Ljava/util/List;)V", 7, 0, Opcode.IF_NEZ,
                    "    if-nez p1, :cond_4\n", "p0", "beforeQueueSubmission(Ljava/lang/Object;)V");
            insert(dex, "Lcom/apple/android/music/player/x0;->s(Landroidx/recyclerview/widget/RecyclerView$D;I)V",
                    4, 3, Opcode.IF_EQZ, "    if-eqz p1, :cond_e\n", "p0",
                    "beforeNativeQueueDrag(Ljava/lang/Object;)V");
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void insert(DexFile dex, String signature, int registers, int pc, Opcode anchorOpcode,
            String anchor, String arguments, String callback) throws Exception {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected queue writer " + signature);
        }
        DexInstruction instructionAtPc = null;
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc) {
                instructionAtPc = instruction;
                break;
            }
        }
        String smali = method.toSmaliString();
        int entry = smali.indexOf(anchor);
        if (instructionAtPc == null || !instructionAtPc.is(anchorOpcode)
                || entry < 0 || entry != smali.lastIndexOf(anchor)) {
            throw new IllegalStateException("Unexpected queue entry " + signature);
        }
        String instruction = "    invoke-static {" + arguments + "}, " + BRIDGE + "->" + callback + "\n\n";
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(smali.substring(0, entry) + instruction + smali.substring(entry))).clearDebug();
    }
}
