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

class PatchVideoTrackSheet {
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String OWNER = "Ltv/applemusic/navigation/compose/VideoTrackSheetOwner;";
    private static final String DIALOG = "Lw0/T2;->a(Lpi/a;JLw0/P2;LI/c;LH0/h;Lz0/m;I)V";
    private static final String ROW = "Lcom/apple/android/music/player2/y;->invoke(" + OBJECT.repeat(4) + ")" + OBJECT;
    private static final String LIST =
            "Lcom/apple/android/music/ui/modal/w0;->invoke(" + OBJECT.repeat(3) + ")" + OBJECT;
    private static final String LAZY_COLUMN =
            "LU/d;->a(LO0/i;LU/P;LS/K0;LS/d$m;LO0/e$a;LO/C;ZLK/V0;Lpi/l;Lz0/m;II)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Usage: stage input.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[1])))) {
            switch (args[0]) {
                case "dialog" -> insert(dex, DIALOG, 28, 0x109, Opcode.MOVE_OBJECT, "    move-object v8, v6\n",
                        invocation("v0, v14", "dialog", 2, "V"));
                case "row" -> insert(dex, ROW, 33, 0xb3, Opcode.SGET_OBJECT,
                        "    sget-object v4, LS/d;->a:LS/d$k;\n",
                        invocation("v0, v2, v6, v9", "row", 4, OBJECT)
                                + "    move-result-object v0\n    check-cast v0, LO0/i;\n");
                case "layout" -> insert(dex, LIST, 16, 0x79, Opcode.INVOKE_STATIC_RANGE,
                        "    invoke-static/range {v0 .. v11}, " + LAZY_COLUMN + "\n",
                        invocation("v1, v9", "layout", 2, "V"));
                default -> throw new IllegalArgumentException("Unknown track-sheet stage " + args[0]);
            }
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[2]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static String invocation(String registers, String name, int arguments, String result) {
        return "    invoke-static {" + registers + "}, " + OWNER + "->" + name + "("
                + OBJECT.repeat(arguments) + ")" + result + "\n";
    }

    private static void insert(DexFile dex, String signature, int registers, int pc,
            Opcode opcode, String marker, String hook) throws Exception {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected track-sheet target " + signature);
        }
        DexInstruction anchor = null;
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc) {
                anchor = instruction;
                break;
            }
        }
        String smali = method.toSmaliString();
        int offset = smali.indexOf(marker);
        if (anchor == null || !anchor.is(opcode) || offset < 0 || offset != smali.lastIndexOf(marker)) {
            throw new IllegalStateException("Unexpected original track-sheet anchor " + signature);
        }
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(smali.substring(0, offset) + hook + smali.substring(offset))).clearDebug();
    }
}
