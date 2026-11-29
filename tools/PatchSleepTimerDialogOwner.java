import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.smali.SmaliReader;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Installs the stable native Sleep Timer option owner and option provenance hooks. */
class PatchSleepTimerDialogOwner {
    private static final String PACKAGE = "Lcom/apple/android/music/common/actionsheet/";
    private static final String OWNER = PACKAGE + "b0;";
    private static final String CONTROLLER = PACKAGE + "SleepTimerEpoxyController;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/player/SleepTimerDialogOwner;";
    private static final String CREATE =
            "->onCreateView(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;";
    private static final String SET_CONTROLLER = "Lcom/airbnb/epoxy/EpoxyRecyclerView;->setController(Lcom/airbnb/epoxy/r;)V";
    private static final String SET_DATA = CONTROLLER + "->setData([" + PACKAGE + "b0$a;)V";
    private static final String ADD = "Lcom/airbnb/epoxy/Y;->add(Lcom/airbnb/epoxy/w;)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod create = method(dex, OWNER + CREATE, 8);
            check(at(create, 0x62), Opcode.INVOKE_VIRTUAL, SET_CONTROLLER, 6, 1);
            check(at(create, 0x65), Opcode.INVOKE_VIRTUAL, SET_DATA, 1, 0);
            insertAfter(create, "    invoke-virtual {p2, v1}, " + SET_CONTROLLER,
                    "    invoke-static {p0, p2, v1}, " + BRIDGE
                            + "->attach(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V\n");

            DexMethod build = method(dex, CONTROLLER + "->buildModels()V", 12);
            check(at(build, 0xf9), Opcode.INVOKE_DIRECT,
                    "LM5/m;-><init>(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V", 10, 8, 1, 11);
            check(at(build, 0x101), Opcode.INVOKE_INTERFACE, ADD, 11, 9);
            insertAfter(build, "    invoke-interface {p0, v9}, " + ADD,
                    "    invoke-static {p0, v8, v9}, " + BRIDGE
                            + "->tagOption(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V\n");

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void insertAfter(DexMethod method, String anchor, String hook) throws IOException {
        String marker = anchor + "\n";
        String smali = method.toSmaliString();
        int position = smali.indexOf(marker);
        if (position < 0 || smali.indexOf(marker, position + marker.length()) >= 0) {
            throw new IllegalStateException("Unexpected original Timer model body " + method.getKey());
        }
        position += marker.length();
        String rewritten = smali.substring(0, position) + hook + smali.substring(position);
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(rewritten)).clearDebug();
    }

    private static DexMethod method(DexFile dex, String key, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(key));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected native Timer owner method " + key);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int pc) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing native Timer instruction at " + pc);
    }

    private static void check(DexInstruction instruction, Opcode opcode, String key, int... registers) {
        if (!instruction.is(opcode) || !MethodKey.parse(key).equals(instruction.getKey())
                || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Unexpected original Timer instruction " + instruction);
        }
    }
}
