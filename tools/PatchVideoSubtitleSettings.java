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

class PatchVideoSubtitleSettings {
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String ROW =
            "Lcom/apple/android/music/player2/s;->invoke(" + OBJECT.repeat(4) + ")" + OBJECT;
    private static final String CLICK = "    invoke-static/range {v16 .. v21}, "
            + "LK/S;->c(LO0/i;ZLjava/lang/String;Lw1/l;Lpi/a;I)LO0/i;\n";
    private static final String DRAW = "    sget-object v4, LS/d;->a:LS/d$k;\n";
    private static final String BRIDGE = "    invoke-static {v0, v2, v5, v9, v4}, "
            + "Ltv/applemusic/navigation/compose/VideoTrackSheetOwner;->setting(" + OBJECT.repeat(5) + ")" + OBJECT
            + "\n    move-result-object v0\n    check-cast v0, LO0/i;\n";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(MethodKey.parse(ROW));
            if (method == null || method.getRegistersCount() != 43) {
                throw new IllegalStateException("Unexpected subtitle settings renderer");
            }
            require(method, 0x96, Opcode.INVOKE_STATIC_RANGE);
            require(method, 0x9a, Opcode.SGET_OBJECT);
            String original = method.toSmaliString();
            int click = unique(original, CLICK);
            int draw = unique(original, DRAW);
            if (draw <= click) throw new IllegalStateException("Unexpected native subtitle settings callback");
            String patched = original.substring(0, click) + "    move-object/from16 v4, p0\n"
                    + original.substring(click, draw) + BRIDGE + original.substring(draw);
            DexClass owner = method.getDexClass();
            method.removeSelf();
            owner.parseMethod(SmaliReader.of(patched)).clearDebug();
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static int unique(String source, String marker) {
        int offset = source.indexOf(marker);
        if (offset < 0 || offset != source.lastIndexOf(marker)) {
            throw new IllegalStateException("Unexpected subtitle settings code anchor");
        }
        return offset;
    }

    private static void require(DexMethod method, int pc, Opcode opcode) {
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc && instruction.is(opcode)) return;
        }
        throw new IllegalStateException("Unexpected subtitle settings instruction at " + pc);
    }
}
