import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.key.TypeKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/** Binds the native album track overflow at its existing clickable. */
class PatchComposeAlbumOptions {
    private static final MethodKey RENDERER = MethodKey.parse(
            "LRb/h6;->a(LO0/i;JLjava/lang/String;Lpi/a;Lz0/m;I)V");
    private static final MethodKey STOCK_CLICK = MethodKey.parse(
            "LK/S;->b(LO0/i;LQ/k;LK/F0;ZLw1/l;Lpi/a;I)LO0/i;");
    private static final MethodKey WRAPPER = MethodKey.parse("LI/p0;-><init>(Ljava/lang/Object;I)V");
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final MethodKey BRIDGE = MethodKey.parse(
            "Ltv/applemusic/navigation/compose/AlbumComposeOwner;->trackOptions(" + OBJECT.repeat(4) + ")" + OBJECT);

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(RENDERER);
            if (method == null || method.getRegistersCount() != 30) {
                throw new IllegalStateException("Unexpected track overflow renderer: " + RENDERER);
            }
            anchor(method, 0xa1, Opcode.INVOKE_DIRECT, WRAPPER, 6, 5, 2);
            DexInstruction clickable = anchor(method, 0xb4, Opcode.INVOKE_STATIC_RANGE, STOCK_CLICK,
                    12, 13, 14, 15, 16, 17, 18);
            DexInstruction decorate = clickable.createPrevious(false, Opcode.INVOKE_STATIC);
            decorate.setRegisters(new int[]{12, 5, 6, 11});
            decorate.setKey(BRIDGE);
            DexInstruction result = decorate.createNext(Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(12);
            DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
            cast.setRegister(12);
            cast.setKey(TypeKey.parse("LO0/i;"));

            dex.refreshFull();
            try (var output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexInstruction anchor(DexMethod method, int pc, Opcode opcode,
            MethodKey called, int... registers) {
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction current = instructions.next();
            if (current.getAddress() == pc && current.is(opcode) && called.equals(current.getKeyAsMethod())
                    && Arrays.equals(registers, current.getRegisters())) return current;
        }
        throw new IllegalStateException("Unexpected overflow anchor in " + RENDERER + " at " + Integer.toHexString(pc));
    }
}
