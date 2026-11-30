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
import java.util.Arrays;

class PatchCastChooserOwner {
    private static final String FACTORY = "Lcom/apple/android/music/player/mediarouter/cast/"
            + "CustomMediaRouteButton$ThemeableMediaRouterChooserDialogFragment;"
            + "->onCreateChooserDialog(Landroid/content/Context;Landroid/os/Bundle;)Landroidx/mediarouter/app/e;";
    private static final String CONSTRUCTOR = "Landroidx/mediarouter/app/e;-><init>(Landroid/content/Context;I)V";
    private static final String RETURN = "    return-object p0\n";
    private static final String HOOK = "    invoke-static {p0, p1}, "
            + "Ltv/applemusic/navigation/player/CastChooserOwner;->attach(Landroid/app/Dialog;Landroid/content/Context;)V\n";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(MethodKey.parse(FACTORY));
            if (method == null || method.getRegistersCount() != 3) {
                throw new IllegalStateException("Unexpected Cast chooser factory");
            }
            require(method, 5, Opcode.INVOKE_DIRECT, CONSTRUCTOR, 0, 1, 2);
            require(method, 8, Opcode.RETURN_OBJECT, null, 0);
            String original = method.toSmaliString();
            int offset = original.indexOf(RETURN);
            if (offset < 0 || offset != original.lastIndexOf(RETURN)) {
                throw new IllegalStateException("Unexpected original Cast chooser return");
            }
            DexClass owner = method.getDexClass();
            method.removeSelf();
            owner.parseMethod(SmaliReader.of(original.substring(0, offset) + HOOK + original.substring(offset)))
                    .clearDebug();
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void require(DexMethod method, int pc, Opcode<?> opcode, String reference, int... registers) {
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc && instruction.is(opcode)
                    && Arrays.equals(instruction.getRegisters(), registers)
                    && (reference == null || reference.equals(instruction.getKey().toString()))) return;
        }
        throw new IllegalStateException("Unexpected Cast chooser factory instruction at " + pc);
    }
}
