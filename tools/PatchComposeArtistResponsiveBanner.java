import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.stream.IntStream;

/** Captures the existing banner callback in the three responsive Artist identity renderers. */
class PatchComposeArtistResponsiveBanner {
    private static final MethodKey BANNER = MethodKey.parse(
            "Lla/A0;->c(LO0/i$a;Ljava/lang/String;Lnh/w;Lpi/a;Lz0/m;I)V");
    private static final MethodKey OWNER = MethodKey.parse(
            "Ltv/applemusic/navigation/compose/ArtistContentOwner;->alternateHeaderBanner(Ljava/lang/Object;Ljava/lang/Object;)V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input2.dex output2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            patch(dex, "Lla/I0;->d(Lla/C0;Lnh/w;LO0/i$a;Lz0/m;I)V", 41, 0xcc, 1, 0);
            patch(dex, "Lla/I0;->f(Lla/C0;Lnh/w;FLz0/m;I)V", 43, 0xec, 1, 0);
            patch(dex, "Lla/X0;->h(Lnh/w;Lla/C0;FLla/o2;Lz0/m;I)V", 31, 0x121, 5, 2);
            dex.refreshFull();
            try (var out = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(out);
            }
        }
    }

    private static void patch(DexFile dex, String signature, int registers, int position, int first, int model) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected responsive Artist renderer: " + signature);
        }
        int[] arguments = IntStream.range(first, first + 6).toArray();
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() != position) continue;
            if (!instruction.is(Opcode.INVOKE_STATIC_RANGE) || !BANNER.equals(instruction.getKeyAsMethod())
                    || !Arrays.equals(arguments, instruction.getRegisters())) break;
            DexInstruction capture = instruction.createPrevious(false, Opcode.INVOKE_STATIC);
            capture.setRegisters(new int[]{model, first + 3});
            capture.setKey(OWNER);
            return;
        }
        throw new IllegalStateException("Unexpected responsive Artist banner at " + signature + " @" + Integer.toHexString(position));
    }
}
